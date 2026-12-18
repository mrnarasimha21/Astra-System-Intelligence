package com.astra.core

enum class Skip(val reason:String) {
    METADATA("Missing name, volume or folder"),
    SIZE("Empty or unknown size"),
    PRIVATE("Protected folder or trash"),
    INVALID("Unsupported path or filename"),
    PROVIDER("Storage source unavailable"),
    LIMIT("Beyond the entry limit")
}

/** Only public entries returned by MediaStore. Keep document tree rules separate. */
fun excluded(volume:String?,folder:String?,name:String?,size:Long):Skip? {
    if(volume.isNullOrBlank() || folder==null || name.isNullOrBlank()) return Skip.METADATA
    if(size<=0) return Skip.SIZE
    if('/' in name || folder.isNotEmpty() && !folder.endsWith('/')) return Skip.INVALID
    val path=folder+name
    val android=path.substringBefore('/').equals("Android",true)
    if(android && !folder.startsWith("Android/media/",true) ||
        path.substringBefore('/').equals(".Trash",true)) return Skip.PRIVATE
    if(path.any { it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }) return Skip.INVALID
    val validated=if(android) path.substringAfter('/') else path
    return if(LocalPath.allowed("$volume:$validated")) null else Skip.INVALID
}

private val archives=setOf("zip","rar","7z","gz","bz2","tar","xz","tgz","zst")
private val documents=setOf("doc","docx","odt","ppt","pptx","xls","xlsx","csv","rtf","txt","md","epub","ods","odp")
fun ReviewFile.archive()=label.substringAfterLast('.',"").lowercase() in archives
fun ReviewFile.document()=label.substringAfterLast('.',"").lowercase() in documents
fun ReviewFile.folder()=directory.trimEnd('/').ifBlank { "Top level" }
data class SpaceGroup(val title:String,val bytes:Long,val count:Int)
fun folderSizes(files:List<ReviewFile>)=files.groupBy { it.folder() }.map { (path,list) ->
    SpaceGroup(path,list.sumOf { it.size.coerceAtLeast(0) },list.size)
}.sortedByDescending { it.bytes }
