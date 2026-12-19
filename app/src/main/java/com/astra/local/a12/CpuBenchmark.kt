package com.astra.local.a12

import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.astra.core.CpuWork
import kotlinx.coroutines.*

private suspend fun trial(workers:Int,healthy:()->Boolean):Double?=coroutineScope {
    val start=SystemClock.elapsedRealtimeNanos()
    val end=start+1_000_000_000L
    val runs=List(workers) { lane ->
        async(Dispatchers.Default) {
            var seed=(lane+1)*0.083
            var batches=0L
            while(isActive && healthy() && SystemClock.elapsedRealtimeNanos()<end) {
                seed=CpuWork.batch(seed)
                batches++
            }
            if(seed.isFinite()) batches else 0L
        }
    }.awaitAll()
    val duration=SystemClock.elapsedRealtimeNanos()-start
    if(!healthy() || runs.any { it==0L } || duration>2_000_000_000L) null
    else CpuWork.rate(runs.sum(),duration)
}

@Composable internal fun CpuBenchmark(d:Desk,testing:(Boolean)->Unit) {
    val scope=rememberCoroutineScope()
    val vm=d.vm
    val hardware=vm.hardware.live()
    val maxThreads=Runtime.getRuntime().availableProcessors().coerceIn(1,8)
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var completed by rememberSaveable { mutableStateOf(doubleArrayOf()) }
    var progress by remember { mutableStateOf(doubleArrayOf()) }
    var lastSingle by rememberSaveable { mutableDoubleStateOf(0.0) }
    var lastMulti by rememberSaveable { mutableDoubleStateOf(0.0) }
    var message by rememberSaveable { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    val running=job!=null
    val scores=if(running) progress else completed
    val lanes=if(mode==0) 1 else maxThreads
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { job?.cancel() }
    UnitCard(color=androidx.compose.ui.graphics.Color(0xff18263e)) {
        TitleIcon(R.drawable.ic_cpu,"CPU benchmark",Sky)
        if(!running && maxThreads>1) Options(listOf("1 worker","$maxThreads workers"),mode) { mode=it; completed=doubleArrayOf(); message="" }
        Metric("Thermal status",hardware?.thermalName ?: "Unavailable")
        Metric("Battery temperature",temperature(hardware?.temp),tempColor(hardware))
        if(hardware?.hot==true) Note("Let the phone cool before testing.",Amber)
        if(scores.isNotEmpty()) {
            LargeValue(if(running) "${scores.size} of 5 rounds" else "Median throughput",num(CpuWork.median(scores.toList()),2)+" M steps/s",Mint)
            if(scores.size>1) Trend(scores.toList(),Sky," M steps/s")
        }
        if(lastSingle>0) Metric("Last single worker",num(lastSingle,2)+" M steps/s",Sky)
        if(lastMulti>0) Metric("Last $maxThreads workers",num(lastMulti,2)+" M steps/s",Mint)
        if(lastSingle>0 && lastMulti>0) Metric("Throughput ratio",num(lastMulti/lastSingle,2)+"×")
        if(message.isNotBlank()) Note(message,Sky)
        Action(if(running) "Stop CPU test" else "Run CPU test",running || hardware?.hot==false,true) {
            if(running) job?.cancel() else {
                completed=doubleArrayOf()
                progress=doubleArrayOf()
                message=""
                testing(true)
                job=scope.launch {
                    try {
                        repeat(5) {
                            val value=trial(lanes) { vm.hardware.value?.hot==false }
                            if(value==null) {
                                message="Interrupted by heat, a missing reading or a delayed sample."
                                progress=doubleArrayOf()
                                return@launch
                            }
                            progress=progress+value
                        }
                        completed=progress
                        val median=CpuWork.median(completed.toList())
                        if(mode==0) lastSingle=median else lastMulti=median
                        message=if(lanes==1) "Five complete rounds · 1 worker" else "Five complete rounds · $lanes workers"
                    } finally {
                        if(!isActive) { progress=doubleArrayOf(); message="Stopped" }
                        testing(false)
                        job=null
                    }
                }
            }
        }
        Note("Five one-second rounds of floating-point calculations. Compare repeated runs on the same device. This measures calculation throughput. Use the clock history below to check frequency.")
    }
}
