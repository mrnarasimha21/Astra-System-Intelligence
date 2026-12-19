package com.astra.local.a12

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.astra.core.ShieldPolicy
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.*
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

internal data class PackageReview(
    val id:String,val version:String,val target:Int,val signatures:Set<String>,val warning:String?,
    val permissions:List<String>,val debug:Boolean
)
internal data class ArtifactReview(val name:String,val size:Long,val hash:String,val apk:PackageReview?,val note:String?)

internal object LocalInspector {
    private val sensitive=setOf("INTERNET","READ_CONTACTS","WRITE_CONTACTS","READ_SMS","RECEIVE_SMS","SEND_SMS",
        "READ_CALL_LOG","SYSTEM_ALERT_WINDOW","READ_PHONE_STATE","REQUEST_INSTALL_PACKAGES","POST_NOTIFICATIONS",
        "MANAGE_EXTERNAL_STORAGE","QUERY_ALL_PACKAGES","RECORD_AUDIO","CAMERA","ACCESS_FINE_LOCATION",
        "ACCESS_COARSE_LOCATION","ACCESS_BACKGROUND_LOCATION","PACKAGE_USAGE_STATS","RECEIVE_BOOT_COMPLETED")
    @Suppress("DEPRECATION")
    private fun signers(info:PackageInfo):Set<String> {
        val signatures=if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures.orEmpty().map { ShieldPolicy.digest(it.toByteArray()) }.toSet()
    }
    @Suppress("DEPRECATION")
    private fun inspect(ctx:Context,f:File):PackageReview {
        ZipFile(f).use {
            check(it.size()<=65000 && (it.getEntry("AndroidManifest.xml")?.size ?: 0L) in 1..4_194_304L)
        }
        val pm=ctx.packageManager
        val certs=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info=requireNotNull(pm.getPackageArchiveInfo(f.path,certs or PackageManager.GET_PERMISSIONS))
        val signed=signers(info)
        val installed=runCatching { signers(pm.getPackageInfo(info.packageName,certs)) }.getOrNull()
        val warning=when {
            signed.isEmpty() -> "No readable signing identity."
            installed.isNullOrEmpty() -> null
            signed==installed -> "Current signer matches the installed package."
            else -> "Different signer from the installed package. Verify the source and any signing key rotation before installing."
        }
        val app=requireNotNull(info.applicationInfo)
        val flags=info.requestedPermissions.orEmpty().filter { it.startsWith("android.permission.") }
            .map { it.removePrefix("android.permission.") }.filter { it in sensitive }.distinct().sorted()
        return PackageReview(info.packageName,info.versionName?.take(64) ?: "Unknown",app.targetSdkVersion,signed,warning,
            flags,app.flags and ApplicationInfo.FLAG_DEBUGGABLE!=0)
    }

    suspend fun review(ctx:Context,uri:Uri,progress:(Long)->Unit):ArtifactReview=withContext(Dispatchers.IO) {
        require(uri.scheme=="content")
        val cr=ctx.contentResolver
        val name=runCatching {
            cr.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                if(it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()?.take(200)?.replace(Regex("""[\p{Cc}\p{Cf}]"""),"�") ?: "Selected file"
        val isApk=name.endsWith(".apk",true) || cr.getType(uri)=="application/vnd.android.package-archive"
        val sha=MessageDigest.getInstance("SHA-256")
        var total=0L
        val available=android.os.StatFs(ctx.cacheDir.absolutePath).availableBytes
        val cap=minOf(384L*1024*1024,(available-100L*1024*1024).coerceAtLeast(0))
        val cache=if(isApk) runCatching { File.createTempFile("review-",".apk",ctx.cacheDir) }.getOrNull() else null
        var canParse=cache!=null
        try {
            requireNotNull(cr.openInputStream(uri)).use { input ->
                cache?.outputStream().use { copy ->
                    val buf=ByteArray(65536)
                    var next=0L
                    while(true) {
                        ensureActive()
                        val n=input.read(buf)
                        if(n<0) break
                        require(n>0)
                        total+=n
                        sha.update(buf,0,n)
                        if(canParse && total>cap) canParse=false
                        if(canParse) copy?.write(buf,0,n)
                        if(total>=next) { progress(total); next=total+4L*1024*1024 }
                    }
                }
            }
            ensureActive()
            val apk=if(canParse && cache!=null) runCatching { inspect(ctx,cache) }.getOrNull() else null
            val note=when {
                isApk && !canParse -> "Hash only. APK review needs free cache space and supports up to 384 MiB."
                isApk && apk==null -> "Android could not read a standalone APK and its signing data. Verify the file independently."
                name.endsWith(".xapk",true) || name.endsWith(".apks",true) -> "Split archives support file hashing only."
                else -> null
            }
            ArtifactReview(name,total,ShieldPolicy.hex(sha.digest()),apk,note)
        } finally { cache?.delete() }
    }

    suspend fun readQr(ctx:Context,uri:Uri):String=withContext(Dispatchers.IO) {
        require(uri.scheme=="content")
        val bytes=requireNotNull(ctx.contentResolver.openInputStream(uri)).use { ShieldPolicy.readLimited(it,12*1024*1024) }
        val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        require(opts.outWidth in 1..30000 && opts.outHeight in 1..30000)
        opts.inJustDecodeBounds=false
        opts.inSampleSize=1
        while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>1600) opts.inSampleSize*=2
        val img=requireNotNull(BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts))
        try {
            val pixels=IntArray(img.width*img.height)
            img.getPixels(pixels,0,img.width,0,0,img.width,img.height)
            val source=RGBLuminanceSource(img.width,img.height,pixels)
            decodeQr(source)
        } finally { img.recycle() }
    }
    fun decodeQr(source:LuminanceSource):String {
        fun decode(s:LuminanceSource)=QRCodeReader().decode(BinaryBitmap(HybridBinarizer(s)),mapOf(DecodeHintType.TRY_HARDER to true)).text
        val text=runCatching { decode(source) }.getOrElse { decode(source.invert()) }
        require(text.length in 1..8192)
        return text
    }
}
