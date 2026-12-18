package com.astra.core

import kotlin.math.ceil

data class FrameRun(val samples:Int,val medianMs:Double,val p95Ms:Double,val slow:Int,val refresh:Float) {
    val latePercent get() = 100.0 * slow / samples
    companion object {
        fun from(intervalsNs:List<Long>,hz:Float):FrameRun? {
            if (hz !in 10f..500f || intervalsNs.size < 20 || intervalsNs.any { it<=0L }) return null
            val ms = intervalsNs.map { it / 1_000_000.0 }.sorted()
            fun quantile(q:Double) = ms[ceil(q*ms.size).toInt()-1]
            return FrameRun(ms.size,quantile(.5),quantile(.95),ms.count { it > 1500.0/hz },hz)
        }
    }
}

data class ProcessSample(val time:Long, val cpuMs:Long) {
    fun usageSince(previous:ProcessSample?):Double? {
        previous ?: return null
        val elapsed=time-previous.time
        val delta=cpuMs-previous.cpuMs
        if(elapsed !in 500L..12_000L || delta<0) return null
        return 100.0*delta/elapsed
    }
}

enum class Access(val label:String) { MIC("Microphone"), CAMERA("Camera"), LOCATION("Location"), BACKGROUND("Background location") }
data class AuditRow(val pkg:String,val label:String,val granted:Set<Access>,val requested:Set<Access>,val unknown:Set<Access> = emptySet(),val complete:Boolean=true) {
    fun matches(filter:Access?,search:String):Boolean =
        (filter == null || filter in granted) &&
            (pkg.contains(search.trim(),true) || label.contains(search.trim(),true))
}
enum class ActivityKind(val label:String) {
    RESUMED("Activity resumed"), STARTED("Foreground service started"), STOPPED("Foreground service stopped")
}
data class ObservedEvent(val pkg:String,val at:Long,val kind:ActivityKind)
class ActivityHistory(private val start:Long,private val end:Long,private val limit:Int=150) {
    init { require(limit in 1..500 && start<=end) }
    private val events = ArrayDeque<ObservedEvent>()
    fun record(pkg:String?,time:Long,kind:ActivityKind) {
        if(pkg.isNullOrBlank() || time !in start..end) return
        val e = ObservedEvent(pkg,time,kind)
        if(events.lastOrNull()==e) return
        if(events.size==limit) events.removeFirst()
        events.addLast(e)
    }
    fun recent():List<ObservedEvent> = events.reversed()
}
