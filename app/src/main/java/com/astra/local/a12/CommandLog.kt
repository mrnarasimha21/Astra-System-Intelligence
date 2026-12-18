package com.astra.local.a12

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Event(val whenUtc: String, val command: String, val code: Int, val ms: Long, val out: String, val err: String) {
    fun format() = "$whenUtc · $ms ms · exit $code\n$command\nstdout: $out\nstderr: $err"
    fun json() = JSONObject().put("at",whenUtc).put("cmd",command).put("code",code).put("ms",ms)
        .put("out",out).put("err",err)
    companion object {
        fun parse(j: JSONObject) = Event(j.getString("at"),j.getString("cmd"),j.getInt("code"),
            j.getLong("ms"),j.getString("out"),j.getString("err"))
    }
}
class CommandLog(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "commands.json"))
    private val _events = MutableStateFlow<List<Event>>(emptyList())
    val events = _events.asStateFlow()
    private var loaded = false
    @Synchronized fun load() {
        if (loaded) return
        if (file.baseFile.exists()) {
            val a = JSONArray(file.openRead().bufferedReader().use { it.readText() })
            _events.value = (0 until a.length()).map { Event.parse(a.getJSONObject(it)) }
        }
        loaded = true
    }
    private fun persist(events: List<Event>) {
        val raw = JSONArray().apply { events.forEach { put(it.json()) } }.toString()
        val stream = file.startWrite()
        try {
            stream.write(raw.toByteArray())
            file.finishWrite(stream)
        } catch(e: Exception) { file.failWrite(stream); throw e }
        _events.value = events
        loaded = true
    }
    @Synchronized fun append(cmd: List<String>, r: ShellResult) {
        load()
        val e = Event(Instant.now().toString(), CommandPolicy.adb(cmd), r.code,r.ms,r.stdout.trimEnd(),r.stderr.trimEnd())
        // Limit the plain-text log to a size Android's clipboard can accept.
        var n = 0
        persist((listOf(e) + _events.value).take(200).takeWhile { n += it.format().length + 4; n < 175000 })
    }
    @Synchronized fun clear() = persist(emptyList())
    fun all() = events.value.asReversed().joinToString("\n\n") { it.format() }
}
