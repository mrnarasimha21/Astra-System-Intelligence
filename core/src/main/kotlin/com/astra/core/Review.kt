package com.astra.core

import java.io.InputStream
import java.security.MessageDigest

/** Only accept canonical paths on the local external-storage documents provider. */
object LocalPath {
    fun allowed(id: String): Boolean {
        val path=id.substringAfter(':',"")
        if(!id.substringBefore(':').matches(Regex("[A-Za-z0-9_-]+")) || path.isBlank()) return false
        if(path.any { it.isISOControl() || it=='\\' || it==':' }) return false
        val parts=path.split('/')
        return parts.none { it.isBlank() || it=="." || it==".." } &&
            !parts.first().equals("Android",true) && !parts.first().equals(".Trash",true)
    }

    fun child(parent:String,id:String) = allowed(parent) && allowed(id) && id.substringBeforeLast('/',"")==parent
}

data class ReviewFile(val id:String,val label:String,val size:Long,val modified:Long,val writable:Boolean,val directory:String="") {
    val canDelete get()=writable && modified>0 && size>=0
    val category get()=when {
        label.endsWith(".apk",true) || label.endsWith(".apks",true) || label.endsWith(".xapk",true) -> "Installers"
        label.substringAfterLast('.',"").lowercase() in setOf("tmp","temp","bak","log","part","crdownload") -> "Leftovers"
        else -> "Other"
    }
    fun unchanged(other:ReviewFile?) = canDelete && this==other
}

data class DuplicateScan(val groups:Map<String,Int>,val skipped:Int)

/** Files of the same size are candidates only. Count duplicates after a full equal digest. */
fun duplicates(files:List<ReviewFile>, budget:Long, check:()->Unit, open:(String)->InputStream?):DuplicateScan {
    var remaining=budget
    var skipped=0
    val results=mutableMapOf<String,Int>()
    var group=0
    val buffer=ByteArray(65536)
    files.distinctBy { it.id }.filter { it.size>0 }.groupBy { it.size }.filterValues { it.size>1 }
        .toSortedMap().forEach { (size,items) ->
            val byHash=mutableMapOf<List<Byte>,MutableList<String>>()
            for(item in items) {
                check()
                if(size>remaining) { skipped++; continue }
                remaining-=size
                val digest=MessageDigest.getInstance("SHA-256")
                val valid=try {
                    open(item.id)?.use { stream ->
                        var read=0L
                        while(read<size) {
                            check()
                            val n=stream.read(buffer,0,minOf(size-read,buffer.size.toLong()).toInt())
                            if(n<=0) break
                            digest.update(buffer,0,n)
                            read+=n
                        }
                        read==size && stream.read()==-1
                    }==true
                } catch(e:java.util.concurrent.CancellationException) { throw e }
                catch(_:Exception) { false }
                if(valid) byHash.getOrPut(digest.digest().toList()) { mutableListOf() }.add(item.id)
                else skipped++
            }
            for(ids in byHash.values) if(ids.size>1) {
                group++
                ids.forEach { results[it]=group }
            }
        }
    return DuplicateScan(results,skipped)
}

fun safeSelection(files:List<ReviewFile>,selected:Set<String>,groups:Map<String,Int>):Boolean {
    if(selected.size !in 1..50 || files.count { it.id in selected && it.canDelete }!=selected.size) return false
    return groups.entries.groupBy { it.value }.values.none { entries -> entries.all { it.key in selected } }
}

fun grantStatus(flag:Boolean?,check:Boolean?):Boolean? = when {
    flag==null -> check
    check==null || check==flag -> flag
    else -> null
}
fun versionString(packed:Int):String? {
    if(packed<=0) return null
    return "${packed ushr 22}.${(packed ushr 12) and 1023}.${packed and 4095}"
}
