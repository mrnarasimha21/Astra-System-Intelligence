package com.astra.local.a12

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class TestKind(val label: String) {
    IDLE("Standby"), ACTIVE("In use"), CHARGE("Charging")
}

data class Mark(
    val wall: Long, val elapsed: Long, val boot: Int?, val pct: Int, val temp: Float?,
    val source: String?, val airplane: Boolean?, val saver: Boolean, val charge:Int?=null, val awake:Long?=null
) {
    fun json(): JSONObject = JSONObject().put("at", wall).put("elapsed", elapsed).put("boot", boot)
        .put("level", pct).put("temp", temp).put("source", source).put("air", airplane).put("saver", saver).put("charge",charge).put("awake",awake)
    companion object {
        fun from(h: HardwareState) = Mark(h.at, h.elapsed, h.boot, requireNotNull(h.percent) { "Battery level unavailable" },
            h.temp, h.powerSource, h.airplane, h.saver,h.current.counterUah,android.os.SystemClock.uptimeMillis())
        fun parse(j: JSONObject) = Mark(j.getLong("at"), j.getLong("elapsed"), j.optInt("boot", -1).takeIf { it >= 0 },
            j.getInt("level"), j.optDouble("temp").toFloat().takeIf { it.isFinite() },
            j.opt("source") as? String, j.opt("air") as? Boolean, j.getBoolean("saver"),j.optInt("charge").takeIf { it>0 },j.optLong("awake").takeIf { it>0 })
    }
}

data class Session(val kind: TestKind, val start: Mark, val end: Mark? = null) {
    val duration get() = (end?.elapsed ?: start.elapsed) - start.elapsed
    val delta get() = (end?.pct ?: start.pct) - start.pct
    val issue: String? get() {
        val b = end ?: return null
        return when {
            duration <= 0L || (start.boot != null && b.boot != null && start.boot != b.boot) ||
                abs((b.wall - start.wall) - duration) > 120_000L -> "Restart or clock change detected"
            start.source == null || b.source == null -> "Power source unavailable"
            start.source != b.source -> "Power source changed"
            start.airplane != b.airplane -> "Airplane mode changed"
            start.saver != b.saver -> "Battery Saver changed"
            kind != TestKind.CHARGE && (delta > 0 || start.source != "Unplugged") -> "Power was connected"
            kind == TestKind.CHARGE && start.source == "Unplugged" -> "No charger connected"
            duration < 600000L -> "Allow 10 minutes for a rate"
            else -> null
        }
    }
    val rate get() = if (end == null || issue != null) null else delta * 3_600_000.0 / duration
    fun json() = JSONObject().put("kind",kind.name).put("start",start.json()).put("end",end?.json())
    companion object {
        fun parse(obj: JSONObject) = Session(TestKind.valueOf(obj.getString("kind")), Mark.parse(obj.getJSONObject("start")),
            obj.optJSONObject("end")?.let { Mark.parse(it) })
    }
}

data class History(val running: Session? = null, val past: List<Session> = emptyList()) {
    fun encode(): String = JSONObject().put("running", running?.json())
        .put("past", JSONArray().apply { past.take(40).forEach { put(it.json()) } }).toString()
    companion object {
        fun decode(raw: String): History {
            val j = JSONObject(raw)
            val array = j.optJSONArray("past") ?: JSONArray()
            return History(j.optJSONObject("running")?.let { Session.parse(it) },
                (0 until minOf(40, array.length())).map { Session.parse(array.getJSONObject(it)) })
        }
    }
}

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("sessions", Context.MODE_PRIVATE)
    fun load() = History.decode(prefs.getString("history", "{}") ?: "{}")
    fun save(h: History): History {
        check(prefs.edit().putString("history", h.encode()).commit()) { "Could not save the battery test" }
        return h
    }
}
