package com.astra.local.a12

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

enum class Profile(val label: String, val scale: String, val blur: String?, val timeout: Int?) {
    BATTERY("Battery", "0.0", "1", 30),
    BALANCED("Balanced", "0.5", null, null),
    FAST("Responsive", "0.0", "1", null),
    CUSTOM("Custom", "0.5", null, null)
}
data class Choice(
    val profile: Profile, val scale: String = profile.scale,
    val blur: String? = profile.blur, val timeout: Int? = profile.timeout
) {
    init {
        require(scale in listOf("0.0","0.5","1.0"))
        require(blur == null || blur in listOf("1","0"))
        require(timeout == null || timeout in listOf(15,30,60,120))
    }
    fun targets(base: Map<String,String?>): Map<String,String?> {
        val limit = timeout?.times(1000)
        val initial = base["system:screen_off_timeout"]
        val original = initial?.toIntOrNull()
        val target = when {
            limit == null -> initial
            profile == Profile.BATTERY && original != null && original in 1..limit -> initial
            else -> limit.toString()
        }
        return CommandPolicy.scales.associate { "global:$it" to scale } +
            mapOf("global:disable_window_blurs" to (blur ?: base["global:disable_window_blurs"]),
                "system:screen_off_timeout" to target)
    }
}
data class Probe(val readable: Set<String>, val sensors: SensorReport) {
    val gpuHz get() = sensors.best?.number
    val profiles get() = readable.containsAll(PerfCommands.settings)
}
data class CpuRow(val process: String, val percent: Float)
data class CpuSample(val total: Float?, val rows: List<CpuRow>, val window: String? = null, val at: Long = System.currentTimeMillis()) {
    companion object {
        fun parse(s: String): CpuSample {
            val match = Regex("""(?m)^\s*[+-]?\s*(\d+(?:[.,]\d+)?)%\s+(?:\d+/(\S+?):\s|TOTAL[: ])""")
            val rows = mutableListOf<CpuRow>()
            var total: Float? = null
            for (m in match.findAll(s)) {
                val percent = m.groupValues[1].replace(',','.').toFloatOrNull() ?: continue
                val name = m.groupValues[2]
                if (name.isBlank()) total = percent else rows += CpuRow(name,percent)
            }
            val window = s.lineSequence().map(String::trim).firstOrNull { it.startsWith("CPU usage from",true) }
                ?.substringBefore('(')?.trim()?.take(120)
            return CpuSample(total,rows.sortedByDescending { it.percent }.take(12),window)
        }
    }
}
class PerfCommands(
    private val run: suspend (List<String>) -> ShellResult,
    private val backup: Ledger,
    private val packageState: (String) -> String? = { null }
) {
    companion object {
        val settings = CommandPolicy.keys.map { "global:$it" } + "system:screen_off_timeout"
        val factors = listOf("0.9","0.85","0.8","0.75")
        fun fixedCommand(on: Boolean) = listOf("cmd","power","set-fixed-performance-mode-enabled",on.toString())
        fun modeCommand(pkg: String, mode: String) = listOf("cmd","game","mode",mode,pkg)
        fun overlayValue(f: String): String {
            require(f in factors)
            return "mode=2,downscaleFactor=$f:mode=3,downscaleFactor=0.75"
        }
        fun compileCommand(pkg: String,speed: Boolean) =
            listOf("cmd","package","compile","-m",if(speed) "speed" else "speed-profile","-f",pkg)
        fun edit(id: String, v: String?): List<String> {
            val (ns,key) = id.split(':',limit=2)
            val op = when(ns) {
                "global","system","game_overlay" -> {
                    val tool = if(ns == "game_overlay") "device_config" else "settings"
                    if(v == null) listOf(tool,"delete",ns,key) else listOf(tool,"put",ns,key,v)
                }
                "mode" -> modeCommand(key,"standard")
                "compile" -> compileCommand(key,false)
                "fixed" -> fixedCommand(false)
                "optional" -> listOf("pm", requireNotNull(v),"--user","0",key)
                else -> error("Unknown saved item")
            }
            require(CommandPolicy.allowed(op))
            return op
        }
        fun readCommand(id:String): List<String> {
            val (ns,key) = id.split(':',limit=2)
            return listOf(if(ns=="game_overlay") "device_config" else "settings","get",ns,key)
        }
        fun order(id: String) = when {
            id.startsWith("fixed:") -> 0
            id.startsWith("mode:") -> 1
            id.startsWith("compile:") -> 3
            else -> 2
        }
    }
    private suspend fun call(a: List<String>): ShellResult {
        require(CommandPolicy.allowed(a)) { "Blocked by command policy" }
        return run(a)
    }
    private suspend fun read(id: String): String? {
        val result = call(readCommand(id)).checked()
        val v = result.stdout.removeSuffix("\n").removeSuffix("\r")
        check(v.isNotEmpty() && !v.contains('\n') && !v.contains('\r')) { "Incomplete reading for $id" }
        if (v=="null") return null
        val (ns,key) = id.split(':',limit=2)
        require(CommandPolicy.value(ns, key, v)) { "Cannot safely restore $key" }
        return v
    }
    suspend fun probe(): Probe {
        val readable = settings.filter { id ->
            try { read(id); true }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { false }
        }.toSet()
        return Probe(readable,readSensors())
    }
    suspend fun readSensors(): SensorReport {
        val rows = mutableListOf<SensorResult>()
        for (args in CommandPolicy.gpuReads + CommandPolicy.currentReads) {
            val r = call(args)
            val row = SensorResult.parse(args,r)
            rows += row
            if (row.status == ReadStatus.OFFLINE || r.output.contains("SecurityException",true)) break
        }
        var load:Double?=null
        var busyState="Unchecked"
        if(rows.none { it.status==ReadStatus.OFFLINE } && rows.size==CommandPolicy.gpuReads.size+CommandPolicy.currentReads.size) {
            if(rows.none { it.gpu && it.status==ReadStatus.VALUE }) {
                val table=call(CommandPolicy.clockTable)
                val hz=com.astra.core.activeClock(table.stdout)
                val parsed=SensorResult.parse(CommandPolicy.gpuRead,table.copy(stdout=if(table.ok) hz?.toString().orEmpty() else table.stdout))
                rows+=parsed.copy(path=CommandPolicy.clockTable[1])
                if(parsed.status==ReadStatus.OFFLINE || table.output.contains("SecurityException",true)) return SensorReport(rows)
            }
            val busy=call(CommandPolicy.gpuBusy)
            load=if(busy.ok) com.astra.core.busyPercent(busy.stdout) else null
            busyState=when {
                load!=null -> "${num(load)}%"
                busy.output.contains("denied",true) -> "Restricted"
                busy.ok -> "No valid interval"
                else -> "Unavailable"
            }
        }
        return SensorReport(rows,busy=load,busyState=busyState)
    }
    suspend fun cpu(): CpuSample {
        val r = call(CommandPolicy.cpuRead)
        check(r.code == 0 && r.stderr.isBlank()) { "CPU statistics are unavailable on this ROM" }
        val sample = CpuSample.parse(r.stdout)
        check(sample.rows.isNotEmpty() || sample.total != null) { "Unrecognized CPU report. See the log." }
        return sample
    }
    private suspend fun writeVerified(id: String, v:String?) {
        call(edit(id,v)).checked()
        check(read(id) == v) { "Read-back mismatch for ${id.substringAfter(':')}" }
    }
    suspend fun profile(choice: Choice): String {
        // Read every original before writing even the first value.
        val before = settings.associateWith { read(it) }
        val base = before + backup.entries()
        val targets = choice.targets(base)
        val changes = before.filter { (id,v) -> v != targets[id] }
        if (changes.isEmpty()) return "All five settings already match ${choice.profile.label}."
        backup.remember(changes)
        val attempted = mutableListOf<String>()
        try {
            for (key in changes.keys) {
                attempted += key
                writeVerified(key,targets[key])
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            var failed = 0
            for (id in attempted.asReversed()) {
                try { writeVerified(id,before[id]) }
                catch (ex: Exception) { if (ex is CancellationException) throw ex; failed++ }
            }
            val rollback = if (failed==0) "Previous settings recovered." else "Use Restore to retry $failed settings."
            error("${e.message}. $rollback")
        }
        return "${choice.profile.label} applied. ${changes.size} changed values verified."
    }
    suspend fun overlay(p: String,f: String?): String {
        require(CommandPolicy.pkg(p))
        val key="game_overlay:$p"
        val old = read(key)
        val target = f?.let { overlayValue(it) }
        if (old != target) {
            backup.remember(mapOf(key to old))
            writeVerified(key,target)
        }
        return if (f == null) "Overlay removed and verified." else "Overlay stored. Rendering depends on the game and ROM."
    }
    suspend fun gameMode(p: String, mode: String): String {
        val cmd = modeCommand(p, mode)
        require(CommandPolicy.allowed(cmd))
        val id = "mode:$p"
        val pending = id in backup.entries()
        if (mode != "standard") backup.remember(mapOf(id to "standard"))
        val r = call(cmd)
        if (!r.ok && r.output.contains("not supported",true)) {
            if (!pending) backup.remove(id)
            error("Performance or battery mode unavailable for this app on this ROM. Check the log.")
        }
        r.checked()
        if (mode == "standard") backup.remove(id)
        return "Game Mode accepted. Restart the game to test the result."
    }
    suspend fun optimize(p:String,f:String): String {
        overlay(p, f)
        delay(400)
        try { gameMode(p,"performance") } catch(e: Exception) {
            if (e is CancellationException) throw e
            error("Overlay saved. Game Mode failed. ${e.message} Try the mode again or restore.")
        }
        return "Overlay verified and Performance accepted. Restart the game. Actual resolution is unconfirmed."
    }
    suspend fun fixed(on: Boolean): String {
        if (on) backup.remember(mapOf("fixed:power" to "false"))
        call(fixedCommand(on)).checked()
        if(!on) backup.remove("fixed:power")
        return "Fixed mode ${if(on) "on" else "off"} requested. Realme may ignore this request."
    }
    suspend fun trim(): String {
        call(listOf("am","kill-all")).checked()
        return "Cached process trim accepted. Android chose the processes."
    }
    suspend fun stop(p: String): String {
        call(listOf("am","force-stop",p)).checked()
        return "Stop requested. Open the app again to resume its background work."
    }
    suspend fun compile(p:String,speed:Boolean): String {
        val cmd = compileCommand(p,speed)
        require(CommandPolicy.allowed(cmd))
        val key = "compile:$p"
        val wasPending = key in backup.entries()
        if (speed) backup.remember(mapOf(key to "speed-profile"))
        val r = call(cmd)
        if (r.code==1 && !wasPending && r.output.contains("failed",true)) backup.remove(key)
        check(r.ok && r.stdout.trim().equals("Success",true)) {
            "ART compilation did not confirm success (exit ${r.code}). ${r.output.take(140)}"
        }
        if(!speed) backup.remove(key)
        return "ART reported success for managed code."
    }
    suspend fun disableOptional(p: String): String {
        require(p in CommandPolicy.optionalApps)
        val old = packageState(p)
        check(old in listOf("default-state","enable")) { "No eligible enabled app selected" }
        backup.remember(mapOf("optional:$p" to old))
        call(edit("optional:$p","disable-user")).checked()
        delay(350)
        check(packageState(p) == "disable-user") { "Could not verify the disabled state. See Restore." }
        return "Disabled for this user. Original state saved."
    }
    suspend fun restore(filter: (String) -> Boolean = { true }): String {
        val saved = backup.entries().filterKeys(filter)
        var done = 0
        val failed = mutableListOf<String>()
        for ((id,v) in saved.entries.sortedBy { order(it.key) }) {
            try {
                when(id.substringBefore(':')) {
                    "global","system","game_overlay" -> writeVerified(id,v)
                    "optional" -> {
                        call(edit(id,v)).checked()
                        delay(350)
                        check(packageState(id.substringAfter(':')) == v) { "State mismatch" }
                    }
                    "compile" -> check(call(edit(id,v)).checked().stdout.trim().equals("Success",true))
                    else -> call(edit(id,v)).checked()
                }
                backup.remove(id)
                done++
            } catch(e: Exception) {
                if (e is CancellationException) throw e
                failed += id
            }
        }
        return "Restored $done of ${saved.size} items." +
            if(failed.isEmpty()) "" else " Retained for retry: ${failed.joinToString()}. See Log."
    }
}
