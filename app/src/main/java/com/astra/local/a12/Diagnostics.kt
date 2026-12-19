package com.astra.local.a12

import android.content.Context
import com.astra.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class GpuChange(val id:Int,val count:Int,val low:Int,val peak:Int,val latest:Int,val recent:List<Int>) {
    companion object {
        fun read(line:String):GpuChange? {
            val fields=line.split(',').map { it.toIntOrNull() ?: return null }
            if(fields.size !in 6..53 || fields[1]<1 || fields.drop(2).any { it !in 1000..2_000_000 }) return null
            return GpuChange(fields[0],fields[1],fields[2],fields[3],fields[4],fields.drop(5))
        }
    }
}
data class TraceReport(val changes:List<GpuChange>,val note:String,val at:Long)
data class AppPower(val uid:Int,val name:String,val packages:String,val amount:Double)
data class Consumption(val rows:List<AppPower>,val at:Long)

class Diagnostics(private val app:Context,private val shell:ShizukuBridge,private val log:CommandLog) {
    val trace=MutableStateFlow<TraceReport?>(null)
    val processes=MutableStateFlow<ProcessReport?>(null)
    val power=MutableStateFlow<Consumption?>(null)
    val load=MutableStateFlow<List<LoadPoint>>(emptyList())
    val loadNote=MutableStateFlow("")
    val recording=MutableStateFlow(false)
    private var job:Job?=null
    fun stop() { job?.cancel() }
    fun clear() {
        stop()
        trace.value=null
        processes.value=null
        power.value=null
        load.value=emptyList()
        loadNote.value=""
    }
    private suspend fun read(cmd:List<String>):ShellResult {
        currentCoroutineContext().ensureActive()
        check(shell.status.value=="Connected") { "Connect Shizuku in Tools." }
        val result=shell.execute(cmd)
        val safe=when(cmd) {
            CommandPolicy.frequencyTrace -> result.copy(stdout=result.stdout.take(4096))
            CommandPolicy.statRead -> result.copy(stdout=result.stdout.take(3500))
            else -> result.copy(stdout="[Private report omitted · ${result.stdout.lineSequence().count { it.isNotBlank() }} lines]",
                stderr=if(result.stderr.isBlank()) "" else "[Private diagnostics omitted]")
        }
        log.append(cmd,safe)
        currentCoroutineContext().ensureActive()
        check(shell.status.value=="Connected" && result.code !in 125..126) { "Shell disconnected. Check Tools." }
        return result
    }
    suspend fun capture():String {
        trace.value=null
        val result=read(CommandPolicy.frequencyTrace)
        val valid=result.code==0 && !result.stdout.contains("[output truncated]") && !result.stderr.contains("failed",true)
        val events=if(valid) result.stdout.lines().mapNotNull(GpuChange::read) else emptyList()
        val note=when {
            !valid -> "Trace failed · exit ${result.code}. See Tools → Command log."
            events.isNotEmpty() -> "Observed clock changes only. The last event may no longer reflect the current frequency."
            result.stdout.isNotBlank() -> "Trace data unavailable. See the command log."
            else -> "No frequency changes captured. The driver may hide the event or the clock may have stayed steady."
        }
        trace.value=TraceReport(events,note,System.currentTimeMillis())
        return ""
    }
    suspend fun processSnapshot():String {
        processes.value=null
        val top=read(CommandPolicy.processRead)
        check(top.code==0) { "Android did not provide process statistics." }
        val at=System.currentTimeMillis()
        val state=read(CommandPolicy.processStates)
        val report=Usage.top(top.stdout,if(state.code==0) state.stdout else "",at)
        processes.value=report
        return if(report.rows.isEmpty()) "No compatible process rows. Try the cached CPU report in Apps." else ""
    }
    suspend fun estimates():String {
        power.value=null
        val result=read(CommandPolicy.powerRead)
        check(result.ok) { "Battery report incomplete or denied." }
        val pm=app.packageManager
        val rows=Usage.power(result.stdout).take(50).map { item ->
            val names=runCatching { pm.getPackagesForUid(item.uid)?.sorted().orEmpty() }.getOrDefault(emptyList())
            val label=names.singleOrNull()?.let { pkg ->
                runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString().take(80) }.getOrNull() ?: pkg
            } ?: if(names.isEmpty()) "UID ${item.uid}" else "Shared UID ${item.uid}"
            AppPower(item.uid,label,names.joinToString(" · "),item.mah)
        }
        power.value=Consumption(rows,System.currentTimeMillis())
        return ""
    }
    fun start(scope:CoroutineScope,busy:MutableStateFlow<Boolean>) {
        if(job?.isActive==true || !busy.compareAndSet(false,true)) return
        recording.value=true
        load.value=emptyList()
        loadNote.value="Reading first interval…"
        job=scope.launch(Dispatchers.IO) {
            try {
                suspend fun ticks():Map<String,Tick> {
                    val raw=read(CommandPolicy.statRead)
                    return if(raw.code==0) Usage.ticks(raw.stdout) else emptyMap()
                }
                var prev=ticks()
                val useTop="cpu" !in prev
                repeat(if(useTop) 12 else 20) { index ->
                    val point=if(useTop) {
                        if(index>0) delay(3000)
                        val top=read(CommandPolicy.processRead)
                        val at=System.currentTimeMillis()
                        if(top.code==0) Usage.top(top.stdout,"",at).load?.let { LoadPoint(it,emptyMap(),"Android top",at) } else null
                    } else {
                        delay(3000)
                        val next=ticks()
                        Usage.load(prev,next,System.currentTimeMillis()).also { prev=next }
                    }
                    if(point==null) {
                        loadNote.value="No valid CPU interval was available. Try the cached snapshot."
                        return@launch
                    }
                    load.value=load.value+point
                    loadNote.value=if(useTop) "Per-core access restricted. Showing total load from Android top." else "Device and core busy time · about 3 seconds per sample"
                }
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { loadNote.value="CPU sampling stopped. Check Shizuku access." }
            finally { recording.value=false; busy.value=false }
        }
    }
}
