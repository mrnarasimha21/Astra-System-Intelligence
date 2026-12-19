package com.astra.local.a12

import android.os.Build
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.astra.core.FrameRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.*

@Composable fun DeviceDetails(d:Desk) {
    val p=DeviceGate.profile
    val vm=d.vm
    val hz=LocalView.current.display?.refreshRate
    val gpu=vm.renderer.live()
    LaunchedEffect(Unit) { vm.detectGpu() }
    UnitCard {
        TitleIcon(R.drawable.ic_phone,if(p.realme7Pro) "Realme 7 Pro" else "Android device",Sky)
        Metric("Model",p.model)
        Metric("Maker",p.manufacturer)
        Metric("Software","Android ${Build.VERSION.RELEASE} · API ${p.sdk}")
        Metric("Build",p.display)
        Metric("Hardware",Build.HARDWARE)
        if (Build.VERSION.SDK_INT>=31) Metric("SoC",Build.SOC_MODEL)
        Metric("ABI",Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown")
        Metric("Display",hz?.let { "${num(it,1)} Hz" } ?: "Unknown")
        Metric("GL renderer",gpu ?: "Checking")
        Note(p.reason)
    }
    val matrix=p.access(vm.confirmed.live(),vm.status.live()=="Connected",vm.probe.live()?.profiles==true)
    UnitCard {
        TitleIcon(R.drawable.ic_shield,"Access by feature")
        matrix.forEach { Metric(it.name,it.status) }
        Note("API availability does not guarantee a working sensor. Usage history requires an optional grant in Apps. No device administrator is required.")
        Action("Copy compatibility report") {
            val report=buildString {
                appendLine("Astra 2.0.0-alpha16")
                appendLine("${p.manufacturer} ${p.model} · API ${p.sdk} · ${Build.HARDWARE}")
                appendLine("Renderer · ${gpu ?: "Unknown"}")
                matrix.forEach { appendLine("${it.name} · ${it.status}") }
            }
            vm.clipboard({report},d.copy)
        }
        Note("Includes the model, hardware, renderer and feature states. Omits identifiers and app names.")
    }
}

@Composable fun PerformanceScreen(d:Desk) {
    var page by rememberSaveable { mutableStateOf("main") }
    var panel by rememberSaveable { mutableIntStateOf(0) }
    val saved=rememberSaveableStateHolder()
    BackHandler(page!="main") { page="main" }
    if(page!="main") {
        key(page) { Insights(d,page,{ panel=2; page="main" }) { page="main" } }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal=17.dp,vertical=7.dp)) {
            Heading("Performance")
            Spacer(Modifier.height(10.dp))
            Options(listOf("CPU test","GPU test","Sessions"),panel) { panel=it }
        }
        Box(Modifier.weight(1f)) {
            saved.SaveableStateProvider(panel) {
                Page {
                    if(panel==2) GamePanel(d)
                    else MainPerformance(d,panel, { panel=2 }) { page=it }
                }
            }
        }
    }
}
@Composable private fun MainPerformance(d:Desk,panel:Int,sessions:()->Unit,open:(String)->Unit) {
    val vm=d.vm
    val h=vm.hardware.live()
    val usage=vm.currentCpu.live()
    val sample=vm.cpu.live()
    val sensors=vm.probe.live()?.sensors
    val renderer=vm.renderer.live()
    val hz=LocalView.current.display?.refreshRate
    val disk by produceState<Pair<Long,Long>?>(null) {
        value=withContext(Dispatchers.IO) {
            runCatching { StatFs(Environment.getDataDirectory().absolutePath).let { it.availableBytes to it.totalBytes } }.getOrNull()
        }
    }
    LaunchedEffect(Unit) { vm.detectGpu() }
    if(panel==1) {
        if(DeviceGate.canConnect) UnitCard {
            Entry(R.drawable.ic_chart,"GPU frequency trace","Five-second Perfetto capture",Mint) { open("gpu") }
        }
        var measuring by remember { mutableStateOf(false) }
        var rendering by remember { mutableStateOf(false) }
        FramePanel(vm,hz,measuring,rendering) { measuring=it }
        GraphicsTest(d,measuring) { rendering=it }
        UnitCard {
            TitleIcon(R.drawable.ic_chart,"Driver details",Lime)
            Metric("Renderer",renderer ?: "Checking")
            Metric("Refresh rate",hz?.let { "${num(it)} Hz" } ?: "Unknown")
            Metric("Direct GPU clock",sensors?.gpuText ?: if(DeviceGate.canConnect) "Unchecked" else "Restricted")
            if(DeviceGate.canConnect) {
                val trace=vm.diagnostics.trace.live()
                val clock=trace?.changes?.firstOrNull { it.id==0 }
                Entry(R.drawable.ic_chart,"GPU frequency trace",
                    if(clock!=null) "Last change · ${mhz(clock.latest)} · ${whenLocal(trace.at)}" else
                        "Check frequency changes with Perfetto",Mint) { open("gpu") }
            }
            Metric("KGSL busy",sensors?.busyState ?: "Unchecked")
            if(sensors?.busy!=null) Note("Driver busy interval at ${whenLocal(sensors.at)}. This is a device snapshot.")
            if(sensors?.best==null) Note("A restricted clock does not prevent frame and shader timing.",Sky)
            val info=vm.graphics.live()
            if(info!=null) {
                Metric("Vendor",info.vendor)
                Metric("GL driver",info.driver)
                Metric("Shaders",info.shading)
                Metric("Vulkan advertised",info.vulkan)
                if(info.texture>0) Metric("Max texture edge","${info.texture} px")
            }
            sensors?.let { Note(it.note) }
            if(d.ready()) Action("Refresh sensor snapshot") { vm.refreshSensors() }
        }
    } else {
        var benchmarking by remember { mutableStateOf(false) }
        CpuBenchmark(d) { benchmarking=it }
        UnitCard {
            Entry(R.drawable.ic_pulse,"Live CPU & thermal history","Device load, core activity and temperature",Sky) { open("live") }
            if(DeviceGate.canConnect) {
                HorizontalDivider(color=Line)
                Entry(R.drawable.ic_apps,"Processes & battery","App activity and Android estimates",Amber) { open("apps") }
            }
        }
        UnitCard {
            TitleIcon(R.drawable.ic_cpu,"Processor",Sky)
            Metric("Cores visible to Astra",Runtime.getRuntime().availableProcessors().toString())
            Metric("Astra CPU",usage?.let { "${num(it)}%" } ?: "Sampling…",Mint)
            Note("Astra’s own process over the last sample. One busy core equals 100%. Multiple cores can exceed 100%.")
            if(DeviceGate.canConnect) {
                Metric("Device CPU",sample?.total?.let { "${num(it)}% · snapshot" } ?: "No snapshot")
                sample?.let { r ->
                    Note("${whenLocal(r.at)} · ${r.window ?: "Cached Android sample"}")
                    r.rows.take(4).forEach { Metric(it.process.take(32),"${num(it.percent)}%") }
                }
                if(vm.confirmed.live() && vm.status.live()=="Connected") {
                    Action("Read CPU snapshot",d.ready()) { vm.sampleCpu() }
                    Note("Process names are retained in the local command log.")
                } else Entry(R.drawable.ic_link,"Connect Shizuku","Optional device and process report") { d.nav(Tab.TOOLS) }
            } else Note("Whole-device CPU usage is unavailable in standalone mode.")
        }
        CoreClocks(benchmarking)
    }
    UnitCard {
        Entry(R.drawable.ic_game,"Gaming sessions","Compare CPU, GPU, battery and heat over time",Mint,sessions)
    }
    UnitCard {
        TitleIcon(R.drawable.ic_ram,"Resource pressure")
        Metric("Available RAM",h?.let { "${num(it.available/1073741824.0,2)} GiB" } ?: "—")
        Metric("Android low memory",when(h?.lowMemory) { true -> "Yes"; false -> "No"; null -> "Unknown" })
        Metric("Free data space",disk?.let { "${num(it.first/1073741824.0)} of ${num(it.second/1073741824.0)} GiB" } ?: "—")
        Metric("Thermal status",h?.thermalName ?: "—")
        Metric("Battery temp",temperature(h?.temp),tempColor(h))
        Entry(R.drawable.ic_sliders,"Tools","Device capabilities and recovery") { d.nav(Tab.TOOLS) }
    }
}

@Composable private fun GraphicsTest(d:Desk,measuring:Boolean,rendering:(Boolean)->Unit) {
    val hardware=d.vm.hardware.live()
    val scope=rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf("") }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { job?.cancel() }
    UnitCard {
        TitleIcon(R.drawable.ic_chart,"Offscreen graphics test",Sky)
        Note("A 256 × 256 shader test. Draw time includes CPU and driver waits. GPU-only timing appears when supported.")
        Metric("Thermal status",hardware?.thermalName ?: "Unavailable")
        if(hardware?.hot==true) Note("Let the phone cool before testing.",Amber)
        if(running) Note("Drawing…",Mint) else if(result.isNotEmpty()) Note(result,Mint)
        Action(if(running) "Stop test" else "Run graphics test",running || (!measuring && hardware?.hot==false)) {
            if(running) job?.cancel() else {
                running=true
                rendering(true)
                result=""
                val initial=hardware?.thermalName
                job=scope.launch {
                    try {
                        val values=withContext(Dispatchers.Default) {
                            drawSample { isActive && d.vm.hardware.value?.hot==false }
                        }
                        val end=d.vm.hardware.value
                        result=when {
                            end?.hot==true -> "Stopped due to temperature or thermal status."
                            values?.elapsed==null -> "Insufficient reliable samples on this driver."
                            else -> buildString {
                                val elapsed=values.elapsed
                                appendLine("${elapsed.count} draws · median ${num(elapsed.median,3)} ms · p95 ${num(elapsed.p95,3)} ms")
                                values.gpu?.let {
                                    appendLine("GPU timer · median ${num(it.median,3)} ms · p95 ${num(it.p95,3)} ms")
                                } ?: appendLine("No reliable GPU-only timer returned.")
                                append("Thermal status $initial → ${end?.thermalName}")
                            }
                        }
                    } finally {
                        if(!isActive) result="Test stopped."
                        rendering(false)
                        running=false
                    }
                }
            }
        }
    }
}
