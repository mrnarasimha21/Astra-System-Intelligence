package com.astra.local.a12

import kotlinx.coroutines.CancellationException

/** Times only span adjacent changes within one capture, in nanoseconds indexed by kHz. */
data class GpuChange(
    val id:Int, val count:Int, val low:Int, val peak:Int, val latest:Int,
    val recent:List<Int>, val durations:Map<Int,Long> = emptyMap()
) {
    fun encode():String {
        val header=(listOf(id,count,low,peak,latest)+recent).joinToString(",")
        return header+if(durations.isEmpty()) "" else
            durations.entries.joinToString(",",prefix="|") { "${it.key}:${it.value}" }
    }
    companion object {
        fun read(line:String):GpuChange? {
            if(line.length !in 1..2200) return null
            val fields=line.substringBefore('|').split(',').map { it.toIntOrNull() ?: return null }
            if(fields.size !in 6..53 || fields[0] !in 0..63 || fields[1] !in 1..65536) return null
            val low=fields[2]
            val peak=fields[3]
            val recent=fields.drop(5)
            if(low !in 1000..2_000_000 || peak !in low..2_000_000 ||
                recent.size>fields[1] || recent.last()!=fields[4] || recent.any { it !in low..peak }) return null
            val times=mutableMapOf<Int,Long>()
            if('|' in line) {
                val tokens=line.substringAfter('|').split(',')
                if(tokens.size>64 || tokens.size>=fields[1]) return null
                for(token in tokens) {
                    val key=token.substringBefore(':').toIntOrNull() ?: return null
                    val time=token.substringAfter(':',"").toLongOrNull() ?: return null
                    if(key !in low..peak || key in times || time !in 1..5_500_000_000L) return null
                    times[key]=time
                }
                if(times.values.sum()>5_500_000_000L) return null
            }
            return GpuChange(fields[0],fields[1],low,peak,fields[4],recent,times)
        }
    }
}

internal fun ShellResult.validTrace()=code==0 && !stdout.contains("[output truncated]") &&
    !stderr.contains("failed",true) && !stderr.contains("permission denied",true) &&
    !stderr.contains("SecurityException",true) && !stderr.contains("incomplete",true)

enum class GpuState(val message:String) {
    OFF("Off"), READY("Waiting for a capture"), OBSERVED("Clock changes recorded"),
    QUIET("No GPU 0 events in the last capture"), LOCKED("Paused while screen is locked or off"),
    BUSY("Skipped while another command was running"), DISCONNECTED("Shizuku disconnected or permission unavailable"),
    ERROR("Trace unavailable. Check Tools → Command log.")
}

data class GpuSample(val state:GpuState=GpuState.OFF,val clock:GpuChange?=null)

internal fun traceSample(result:ShellResult):GpuSample {
    if(!result.validTrace()) return GpuSample(GpuState.ERROR)
    if(result.stdout.isBlank()) return GpuSample(GpuState.QUIET)
    val clocks=result.stdout.trim().lines().map { GpuChange.read(it) ?: return GpuSample(GpuState.ERROR) }
    val gpu=clocks.singleOrNull { it.id==0 } ?: return GpuSample(GpuState.QUIET)
    return GpuSample(GpuState.OBSERVED,gpu)
}

internal suspend fun ShellAccess.sessionTrace():GpuSample {
    if(bridge.status.value!="Connected") return GpuSample(GpuState.DISCONNECTED)
    return try {
        val result=bridge.tryTrace() ?: return GpuSample(GpuState.BUSY)
        log.append(CommandPolicy.frequencyTrace,result.copy(stdout=result.stdout.take(4096)))
        traceSample(result)
    } catch(e:CancellationException) { throw e }
    catch(_:Exception) { GpuSample(GpuState.ERROR) }
}

internal fun List<GpuChange>.distribution():Map<Int,Long> {
    val times=sortedMapOf<Int,Long>()
    for(clock in this) for((key,ns) in clock.durations) times[key]=(times[key] ?: 0L)+ns
    return times
}

internal data class Phase(val batteryC:Double?,val cpuMHz:Double?,val gpuMHz:Double?)
internal fun phase(points:List<GamePoint>):Phase {
    fun average(values:List<Number>)=values.map { it.toDouble() }.average().takeIf { it.isFinite() }
    return Phase(average(points.mapNotNull { it.temp }), average(points.mapNotNull { it.highest }),
        average(points.mapNotNull { it.gpu.clock?.latest })?.div(1000))
}
internal fun GameRun.phases():Pair<Phase,Phase>? {
    if(elapsed<60_000 || points.size<6) return null
    val left=points.filter { it.ms<=elapsed/3 }
    val right=points.filter { it.ms>=elapsed-elapsed/3 }
    return if(left.size>=2 && right.size>=2) phase(left) to phase(right) else null
}
internal val GameRun.clocks get()=points.mapNotNull { it.gpu.clock }
internal val GameRun.peakThermal get()=points.mapNotNull { it.thermal }.maxOrNull()
internal val GameRun.peakTemp get()=points.mapNotNull { it.temp }.maxOrNull()
internal fun thermalLabel(value:Int?)=listOf("None","Light","Moderate","Severe","Critical","Emergency","Shutdown")
    .getOrNull(value ?: -1) ?: "—"
