package com.astra.core

import kotlin.math.ceil

data class Timing(val median:Double,val p95:Double,val count:Int)
fun timing(ms:List<Double>):Timing? {
    val valid=ms.filter { it.isFinite() && it>0 && it<5000 }.sorted()
    if(valid.size<5) return null
    return Timing(valid[(valid.size-1)/2],valid[ceil(valid.size*.95).toInt()-1],valid.size)
}
data class FrameSample(val frameNs:Long,val gpuNs:Long,val deadlineNs:Long)
data class FrameReport(val frames:Timing?,val gpu:Timing?,val missed:Int,val deadlines:Int,
    val chart:List<Float>,val dropped:Int,val at:Long)
fun summarize(samples:List<FrameSample>,dropped:Int,at:Long):FrameReport {
    val valid=samples.filter { it.frameNs in 1..4_999_999_999L }
    val measured=valid.filter { it.gpuNs in 1..it.frameNs }
    val budgets=valid.filter { it.deadlineNs in 1..1_000_000_000L }
    val gpu=timing(measured.map { it.gpuNs/1e6 })
    return FrameReport(timing(valid.map { it.frameNs/1e6 }),gpu,
        budgets.count { it.frameNs>=it.deadlineNs },budgets.size,
        (if(gpu!=null) measured.map { it.gpuNs } else valid.map { it.frameNs }).takeLast(64).map { it/1e6f },dropped,at)
}
fun busyPercent(raw:String):Double? {
    val parts=raw.trim().split(Regex("\\s+"))
    if(parts.size!=2) return null
    val busy=parts[0].toLongOrNull() ?: return null
    val total=parts[1].toLongOrNull() ?: return null
    if(total<=0 || busy !in 0..total) return null
    return 100.0*busy/total
}
fun activeClock(raw:String):Long? {
    // devfreq trans_stat prefixes its current frequency row with an asterisk.
    return raw.lineSequence().mapNotNull { Regex("""^\s*\*\s*(\d+)\s*:""").find(it)?.groupValues?.get(1)?.toLongOrNull() }
        .filter { it in 1_000_000..2_000_000_000L }.toList().singleOrNull()
}
fun ReviewFile.screenshot():Boolean {
    val filename=label.lowercase()
    val folder=directory.lowercase().replace('\\','/').split('/').any { it in setOf("screenshots","screenshot","screen shots","screen captures") }
    return filename.substringAfterLast('.',"") in setOf("png","jpg","jpeg","webp","heic","avif") &&
        (folder || Regex("^screen[ _-]?(shot|capture)").containsMatchIn(filename))
}
enum class Bucket(val title:String) {
    LARGE("Large files"), SHOTS("Screenshots"), DUPES("Duplicates"), ALL("All files"), PACKAGES("Installers"), TEMP("Temporary & backup files"),
    PDF("PDFs"), DOCS("Other documents"), ARCHIVES("Archives"), CHATS("WhatsApp & Telegram"),
    OLD("Downloads over 90 days old"), PARTIAL("Unfinished downloads");
    fun shows(file:ReviewFile,groups:Map<String,Int>,largeMiB:Int=50)=when(this) {
        LARGE -> file.size>=largeMiB.toLong()*1024*1024
        OLD -> file.directory.trim('/').substringBefore('/').lowercase() in setOf("download","downloads") &&
            file.modified in 1L..(System.currentTimeMillis()-90L*86400000)
        PARTIAL -> file.label.substringAfterLast('.',"").lowercase() in setOf("part","partial","crdownload","download")
        PDF -> file.label.endsWith(".pdf",true)
        DOCS -> file.document()
        ARCHIVES -> file.archive()
        CHATS -> file.directory.lowercase().split('/').any {
            it in setOf("whatsapp","whatsapp business","telegram","com.whatsapp","com.whatsapp.w4b","org.telegram.messenger")
        }
        SHOTS -> file.screenshot()
        DUPES -> file.id in groups
        PACKAGES -> file.category=="Installers"
        TEMP -> file.category=="Leftovers"
        ALL -> true
    }
}
fun extraBytes(files:List<ReviewFile>,groups:Map<String,Int>)=files.filter { it.id in groups }
    .groupBy { groups[it.id] }.values.sumOf { group -> group.first().size*(group.size-1) }

fun clockMHz(kHz:String?):Int? = kHz?.trim()?.toIntOrNull()?.takeIf { it in 10_000..10_000_000 }?.div(1000)
