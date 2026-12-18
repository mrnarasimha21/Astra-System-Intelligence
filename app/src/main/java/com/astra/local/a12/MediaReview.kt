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
    private fun root(video:Boolean,volume:String):Uri = if(video) MediaStore.Video.Media.getContentUri(volume)
        else MediaStore.Images.Media.getContentUri(volume)
    private fun entry(c:Cursor,video:Boolean):ReviewFile? {
        val name=c.getString(1) ?: return null
        val relative=c.getString(4) ?: return null
        val volume=c.getString(5) ?: return null
        if(!LocalPath.allowed("$volume:$relative$name") || name.contains('/') || c.getLong(2)<=0) return null
        val uri=ContentUris.withAppendedId(root(video,volume),c.getLong(0))
        return ReviewFile(uri.toString(),name,c.getLong(2),c.getLong(3)*1000,true,relative)
    }
    suspend fun scan():FolderReport {
        val context=currentCoroutineContext()
        val found=linkedMapOf<String,ReviewFile>()
        var skipped=0
        var limited=false
        var sources=0
        for(video in listOf(true,false)) {
            try {
                val base=root(video,MediaStore.VOLUME_EXTERNAL)
                requireNotNull(resolver.query(base,columns,"${M.IS_PENDING}=0 AND ${M.IS_TRASHED}=0",null,"${M.SIZE} DESC")).use { c ->
                    sources++
                    var count=0
                    while(c.moveToNext()) {
                        context.ensureActive()
                        if(++count>15000) { limited=true; break }
                        val file=entry(c,video)
                        if(file!=null) found[file.id]=file else skipped++
                    }
                }
            } catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(_:Exception) { limited=true }
        }
        check(sources>0)
        return FolderReport(found.values.sortedByDescending { it.size },skipped,limited)
    }
    private fun read(file:ReviewFile):ReviewFile? {
        val uri=Uri.parse(file.id)
        if(uri.authority!=MediaStore.AUTHORITY || uri.scheme!="content") return null
        return resolver.query(uri,columns,"${M.IS_PENDING}=0 AND ${M.IS_TRASHED}=0",null,null)?.use {
            if(it.moveToFirst()) entry(it,uri.pathSegments.getOrNull(1)=="video") else null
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
