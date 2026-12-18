package com.astra.local.a12

import kotlin.math.abs
import kotlin.math.roundToInt

enum class CurrentKind(val label: String) {
    NOW("Net current"), AVERAGE("Gauge avg."), ESTIMATE("Est. avg."), NONE("Net current")
}

data class CurrentReading(
    val nowUa: Int?, val averageUa: Int?, val counterUah: Int?,
    val ua: Int?, val kind: CurrentKind, val detail: String,
    val unchangedSeconds: Long, val windowSeconds: Long, val deltaUah: Int? = null
) {
    val ma get() = ua?.let { (it / 1000.0).roundToInt() }
    fun display() = ua?.let { v ->
        if (abs(v) < 1000) "${v.signed()} µA" else "${requireNotNull(ma).signed()} mA"
    } ?: if (counterUah != null && windowSeconds < 60) "Sampling" else "No data"
}

// Android specifies µA for both current properties and µAh for the charge counter.
// Keep raw data separate from the chosen reading. Never infer capacity from a percentage.
class CurrentMonitor {
    private data class Point(val at: Long, val charge: Int)
    private val points = ArrayDeque<Point>()
    private var lastAt: Long? = null
    private var lastSource: String? = null
    private var lastStatus = ""
    private var lastNow: Int? = null
    private var lastAverage: Int? = null
    private var sameSince = 0L
    private var avgSince = 0L

    fun sample(at:Long, source:String?, status:String, nowUa:Int?, averageUa:Int?, counterUah:Int?): CurrentReading {
        val reset = lastAt?.let { at - it !in 0L..12_000L } != false ||
            source != lastSource || status != lastStatus
        if (reset) points.clear()
        if (reset || lastNow != nowUa) sameSince = at
        if (reset || lastAverage != averageUa) avgSince = at
        lastSource = source
        lastStatus = status
        lastAt = at
        lastNow = nowUa
        lastAverage = averageUa
        val unchanged = (at - sameSince) / 1000
        val counter = counterUah?.takeIf { it in 1..10_000_000 }
        if (counter == null || source == null) points.clear()
        else {
            if (points.lastOrNull()?.at != at) points.addLast(Point(at,counter))
            while (points.size > 100 || at - points.first().at > 180_000L) points.removeFirst()
        }
        val interval = points.firstOrNull()?.let { at - it.at } ?: 0L
        fun usable(v:Int?) = v != null && v != 0 && v in -20_000_000..20_000_000 &&
            !currentIsConflicting(source,status,v)
        fun result(value:Int?, kind:CurrentKind, reason:String) =
            CurrentReading(nowUa,averageUa,counter,value,kind,reason,unchanged,interval/1000,
                if (points.size > 1) points.last().charge - points.first().charge else null)
        val conflict = currentIsConflicting(source,status,nowUa)
        val reason = when {
            nowUa == null -> "Android did not report instantaneous current."
            nowUa == 0 -> "Android reported zero. This alone cannot confirm zero drain."
            conflict -> "Raw reading ${nowUa.signed()} µA conflicts with the power state. Sign and scale are unverified."
            !usable(nowUa) -> "The reported current is outside the expected range."
            unchanged >= 32 -> "The instantaneous reading has stayed identical for ${unchanged} s."
            else -> return result(nowUa,CurrentKind.NOW,"Live reading from Android. Positive means net charge into the battery.")
        }
        if (usable(averageUa) && at - avgSince < 32_000L)
            return result(averageUa,CurrentKind.AVERAGE,"$reason Showing the fuel gauge average.")
        if (interval >= 60_000L && counter != null) {
            val delta = counter.toLong() - points.first().charge
            // One µAh over one hour corresponds to one µA. Discard jumps and stale counters.
            val estimate = delta * 3_600_000.0 / interval
            val recentChange = points.any { at - it.at <= 60_000L && it.charge != counter }
            if (recentChange && abs(estimate) in 1.0..20_000_000.0 && usable(estimate.roundToInt()))
                return result(estimate.roundToInt(), CurrentKind.ESTIMATE,
                    "$reason Estimated from charge change over ${interval/1000} s. A coarse counter can skew this average.")
        }
        val waiting = when {
            counter == null || source == null -> "A usable charge counter is missing."
            interval < 60_000L -> "Keep Astra open for ${(60_000L - interval + 999)/1000} s to check the charge counter."
            else -> "Waiting for a reliable charge change. You can also run a timed test."
        }
        return result(null,CurrentKind.NONE,"$reason $waiting")
    }
}
