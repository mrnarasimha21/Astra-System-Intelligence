package com.astra.local.a12

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract as Docs
import android.provider.DocumentsContract.Document as D
import com.astra.core.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class FolderReport(val files:List<ReviewFile>,val skipped:Int,val truncated:Boolean,val reasons:Map<Skip,Int> = emptyMap())
data class Removal(val removed:Set<String>,val failed:Int)

class StorageReview(private val resolver:ContentResolver) {
    private val columns=arrayOf(D.COLUMN_DOCUMENT_ID,D.COLUMN_DISPLAY_NAME,D.COLUMN_MIME_TYPE,
        D.COLUMN_SIZE,D.COLUMN_LAST_MODIFIED,D.COLUMN_FLAGS)
    private val local="com.android.externalstorage.documents"
    private val downloads="com.android.providers.downloads.documents"
    private fun moved(uri:Uri,id:String)=if(Docs.isTreeUri(uri)) Docs.buildDocumentUriUsingTree(uri,id)
        else Docs.buildDocumentUri(uri.authority!!,id)
    private fun allowed(uri:Uri):Boolean {
        if(uri.scheme!="content") return false
        val id=Docs.getDocumentId(uri)
        return when(uri.authority) {
            local -> LocalPath.allowed(id) && (!Docs.isTreeUri(uri) ||
                (LocalPath.allowed(Docs.getTreeDocumentId(uri)) && id.startsWith(Docs.getTreeDocumentId(uri)+"/")))
            downloads -> !Docs.isTreeUri(uri) && (id.matches(Regex("(msf:)?[0-9]+")) ||
                (id.startsWith("raw:/storage/emulated/0/Download/") &&
                    LocalPath.allowed("primary:"+id.removePrefix("raw:/storage/emulated/0/"))))
            else -> false
        }
    }
    private fun entry(c:Cursor,uri:Uri):ReviewFile? {
        if(c.isNull(2) || c.getString(2)==D.MIME_TYPE_DIR || c.getString(0)!=Docs.getDocumentId(uri) || !allowed(uri)) return null
        val name=c.getString(1)?.takeUnless { it.isBlank() || it.any { ch -> ch.isISOControl() || ch in '\u202a'..'\u202e' } } ?: return null
        val flags=c.getInt(5)
        if(flags and D.FLAG_VIRTUAL_DOCUMENT!=0) return null
        return ReviewFile(uri.toString(),name,if(c.isNull(3)) -1 else c.getLong(3),
            c.getLong(4),flags and D.FLAG_SUPPORTS_DELETE!=0,Docs.getDocumentId(uri).substringBeforeLast('/',"").substringAfter(':')+"/")
    }
    private fun read(uri:Uri):ReviewFile? {
        if(!allowed(uri)) return null
        return resolver.query(uri,columns,null,null,null)?.use { if(it.moveToFirst()) entry(it,uri) else null }
    }
    suspend fun picks(uris:List<Uri>):FolderReport {
        val context=currentCoroutineContext()
        val unique=uris.distinct().take(500)
        val files=unique.mapNotNull { uri ->
            context.ensureActive()
            runCatching { read(uri) }.getOrNull()
        }
        return FolderReport(files,unique.size-files.size,uris.size>500)
    }
    suspend fun scan(tree:Uri):FolderReport {
        require(tree.scheme=="content" && tree.authority==local && Docs.isTreeUri(tree))
        val root=Docs.getTreeDocumentId(tree)
        require(LocalPath.allowed(root))
        val todo=ArrayDeque<String>()
        todo.add(root)
        val seen=mutableSetOf<String>()
        val files=mutableListOf<ReviewFile>()
        val ctx=currentCoroutineContext()
        var skipped=0
        var visits=0
        while(todo.isNotEmpty()) {
            ctx.ensureActive()
            val parent=todo.removeFirst()
            try {
                val uri=Docs.buildChildDocumentsUriUsingTree(tree,parent)
                requireNotNull(resolver.query(uri,columns,null,null,null)).use { c ->
                    while(c.moveToNext()) {
                        ctx.ensureActive()
                        if(++visits>10000) return FolderReport(files,skipped,true)
                        val id=c.getString(0)
                        if(id==null || !LocalPath.child(parent,id) || !seen.add(id)) { skipped++; continue }
                        if(c.getString(2)==D.MIME_TYPE_DIR) todo.add(id)
                        else entry(c,moved(tree,id))?.let { files.add(it) } ?: run { skipped++ }
                    }
                }
            } catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(e:Exception) { if(parent==root) throw e else skipped++ }
        }
        return FolderReport(files.sortedByDescending { it.size },skipped,false)
    }
    suspend fun compare(files:List<ReviewFile>,media:Boolean=false,cache:DigestProgress=DigestProgress(),progress:(Int)->Unit={}):DuplicateScan {
        val ctx=currentCoroutineContext()
        var n=0
        return duplicates(files,2048L*1024*1024,{ ctx.ensureActive() },cache) { id ->
            val uri=Uri.parse(id)
            if(media) require(uri.scheme=="content" && uri.authority=="media") else require(allowed(uri))
            n++
            if(n%10==0 || n==1) progress(n)
            resolver.openInputStream(uri)
        }
    }
    suspend fun remove(files:List<ReviewFile>,selected:Set<String>,groups:Map<String,Int>):Removal {
        require(safeSelection(files,selected,groups))
        val removed=mutableSetOf<String>()
        for(file in files.filter { it.id in selected }) {
            currentCoroutineContext().ensureActive()
            val uri=Uri.parse(file.id)
            val ok=runCatching {
                val group=groups[file.id]
                val kept=group==null || files.any { other ->
                    other.id !in selected && groups[other.id]==group && other==read(Uri.parse(other.id))
                }
                kept && file.unchanged(read(uri)) && Docs.deleteDocument(resolver,uri)
            }.getOrDefault(false)
            if(ok) removed.add(file.id)
        }
        return Removal(removed,selected.size-removed.size)
    }
}
