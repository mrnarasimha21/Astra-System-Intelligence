package com.astra.local.a12

import android.Manifest.permission
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns as M
import androidx.annotation.RequiresApi
import com.astra.core.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

fun mediaPermissions()=when {
    Build.VERSION.SDK_INT>=34 -> arrayOf(permission.READ_MEDIA_IMAGES,permission.READ_MEDIA_VIDEO,
        permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT>=33 -> arrayOf(permission.READ_MEDIA_IMAGES,permission.READ_MEDIA_VIDEO)
    else -> arrayOf(permission.READ_EXTERNAL_STORAGE)
}
fun Context.hasMedia()=mediaPermissions().any { checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED }

@RequiresApi(30)
class MediaReview(private val resolver:ContentResolver) {
    private val columns=arrayOf(M._ID,M.DISPLAY_NAME,M.SIZE,M.DATE_MODIFIED,M.RELATIVE_PATH,M.VOLUME_NAME)
    private fun root(kind:String,volume:String):Uri = when(kind) {
        "video" -> MediaStore.Video.Media.getContentUri(volume)
        "images" -> MediaStore.Images.Media.getContentUri(volume)
        "file" -> MediaStore.Files.getContentUri(volume)
        else -> error("Unknown collection")
    }
    private fun entry(c:Cursor,kind:String,skip:(Skip)->Unit={}):ReviewFile? {
        val name=c.getString(1)
        val relative=c.getString(4)
        val volume=c.getString(5)
        val reason=excluded(volume,relative,name,c.getLong(2))
        if(reason!=null) { skip(reason); return null }
        val uri=ContentUris.withAppendedId(root(kind,volume),c.getLong(0))
        return ReviewFile(uri.toString(),name,c.getLong(2),c.getLong(3)*1000,true,relative)
    }
    suspend fun scan(shared:Boolean=false):FolderReport {
        if(shared) check(android.os.Environment.isExternalStorageManager())
        val context=currentCoroutineContext()
        val found=linkedMapOf<String,ReviewFile>()
        val reasons=mutableMapOf<Skip,Int>()
        fun skip(reason:Skip,count:Int=1) { reasons[reason]=(reasons[reason] ?: 0)+count }
        val cap=if(shared) 50000 else 15000
        val kinds=if(shared) listOf("file") else listOf("video","images")
        for(kind in kinds) {
            try {
                val base=root(kind,MediaStore.VOLUME_EXTERNAL)
                val where="${M.IS_PENDING}=0 AND ${M.IS_TRASHED}=0"+
                    if(shared) " AND ${M.MIME_TYPE} IS NOT NULL" else ""
                requireNotNull(resolver.query(base,columns,where,null,"${M.SIZE} DESC")).use { c ->
                    var count=0
                    while(c.moveToNext()) {
                        context.ensureActive()
                        if(++count>cap) { skip(Skip.LIMIT,c.count-cap); break }
                        val file=entry(c,kind) { skip(it) }
                        if(file!=null) found[file.id]=file
                    }
                }
            } catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(_:Exception) { skip(Skip.PROVIDER) }
        }
        check(found.isNotEmpty() || reasons[Skip.PROVIDER]!=kinds.size)
        return FolderReport(found.values.sortedByDescending { it.size },
            reasons.filterKeys { it!=Skip.PROVIDER }.values.sum(),
            Skip.LIMIT in reasons || Skip.PROVIDER in reasons,reasons)
    }
    private fun read(file:ReviewFile):ReviewFile? {
        val uri=Uri.parse(file.id)
        if(uri.authority!=MediaStore.AUTHORITY || uri.scheme!="content") return null
        return resolver.query(uri,columns,"${M.IS_PENDING}=0 AND ${M.IS_TRASHED}=0",null,null)?.use {
            if(it.moveToFirst()) entry(it,uri.pathSegments.getOrNull(1).orEmpty()) else null
        }
    }
    fun trash(files:List<ReviewFile>,ids:Set<String>,copies:Map<String,Int>):PendingIntent {
        require(safeSelection(files,ids,copies))
        val protected=ids.mapNotNull { copies[it] }.toSet()
        val keepers=files.filter { it.id !in ids && copies[it.id] in protected }.groupBy { copies[it.id] }
        require(protected.all { n -> keepers[n].orEmpty().any { it.unchanged(read(it)) } })
        val uris=files.filter { it.id in ids }.map {
            require(it.unchanged(read(it)))
            Uri.parse(it.id)
        }
        return MediaStore.createTrashRequest(resolver,uris,true)
    }
}
