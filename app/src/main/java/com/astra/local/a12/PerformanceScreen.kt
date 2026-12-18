package com.astra.local.a12

import android.os.Build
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
                appendLine("Astra 2.0 alpha 1")
                appendLine("${p.manufacturer} ${p.model} · API ${p.sdk} · ${Build.HARDWARE}")
                appendLine("Renderer · ${gpu ?: "Unknown"}")
                matrix.forEach { appendLine("${it.name} · ${it.status}") }
            }
            vm.clipboard({report},d.copy)
        }
        Note("Includes the model, hardware, renderer and feature states. Omits identifiers and app names.")
    }
}

@Composable fun PerformanceScreen(d:Desk) = Page {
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
    Heading("Performance")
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
    UnitCard {
        TitleIcon(R.drawable.ic_chart,"Graphics",Lime)
        Metric("Renderer",renderer ?: "Checking")
        Metric("Refresh rate",hz?.let { "${num(it)} Hz" } ?: "Unknown")
        Metric("GPU clock",sensors?.gpuText ?: if(DeviceGate.canConnect) "Unchecked" else "Restricted")
        Metric("GPU utilization","Unavailable")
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
    GraphicsTest(d)
    FrameTest(d,hz)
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

@Composable private fun FrameTest(d:Desk,hz:Float?) {
    val vm=d.vm
    val runs=vm.runs.live()
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf("") }
    val hot=vm.hardware.live()?.hot==true
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { running=false }
    LaunchedEffect(running,hz,hot) {
        if(!running || hz==null) return@LaunchedEffect
        if(hot) { running=false; return@LaunchedEffect }
        progress=0f
        val list=ArrayList<Long>(1500)
        var before=withFrameNanos { it }
        val start=before
        while(running && progress<1f) {
            val next=withFrameNanos { it }
            if(next-before>1_000_000_000L) {
                error="Timing interrupted. Keep this screen visible and retry."
                running=false
                return@LaunchedEffect
            }
            list.add(next-before)
            progress=((next-start)/8_000_000_000.0).toFloat().coerceIn(0f,1f)
            before=next
        }
        if(running) {
            val result=FrameRun.from(list,hz)
            if(result==null) error="Too few reliable intervals. Try again."
            else vm.runs.value=(listOf(result)+vm.runs.value).take(2)
            running=false
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_pulse,"Frame timing test")
        Note("Measure eight seconds of animation in Astra. This samples app frame callbacks. It cannot measure a game’s FPS or GPU load.")
        Canvas(Modifier.fillMaxWidth().height(105.dp).background(Ink,RoundedCornerShape(15.dp))) {
            val t=progress*6f*PI.toFloat()
            val unit=size.minDimension
            val center=Offset(size.width/2f,size.height/2f)
            repeat(5) { ring ->
                val radius=unit*(.105f+.08f*ring)
                val n=8+ring*6
                drawCircle(Line,radius,center,style=Stroke(1.dp.toPx()))
                repeat(n) { i ->
                    val a=2*PI.toFloat()*i/n + t*(if(ring%2==0) 1f else -1f)/(1f+ring*.55f)
                    val pos=center+Offset(cos(a)*radius,sin(a)*radius)
                    drawCircle((if(ring%2==0) Mint else Sky).copy(alpha=.28f+.7f*i/n),2.dp.toPx(),pos)
                }
            }
        }
        if(running) LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth())
        if(error.isNotBlank()) Note(error,Amber)
        if(hot) Note("Wait for the phone to cool before testing.",Amber)
        Action(if(running) "Stop test" else "Run 8-second test",running || (!hot && hz!=null),!running) {
            error=""
            running=!running
        }
        runs.forEachIndexed { i,r ->
            HorizontalDivider(color=Line)
            Metric(if(i==0) "Latest" else "Previous","${r.samples} intervals · ${num(r.refresh)} Hz",Sky)
            Metric("Median / p95","${num(r.medianMs)} / ${num(r.p95Ms)} ms")
            Metric("Long intervals","${r.slow} · ${num(r.latePercent)}%")
        }
        if(runs.isNotEmpty()) Note("Long intervals exceed 1.5 refresh periods. Compare at the same refresh rate. The last two runs stay in memory only.")
    }
}

@Composable private fun GraphicsTest(d:Desk) {
    val hardware=d.vm.hardware.live()
    val scope=rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { job?.cancel() }
    UnitCard {
        TitleIcon(R.drawable.ic_chart,"Offscreen graphics test",Sky)
        Note("Times a 256 × 256 OpenGL shader, including driver and CPU waits. This works independently of GPU clock permissions. Lower times mean faster draws here.")
        Metric("Thermal status",hardware?.thermalName ?: "Unavailable")
        if(hardware?.hot==true) Note("Let the phone cool before testing.",Amber)
        if(result.isNotEmpty()) Note(result,Mint)
        Action(if(running) "Stop test" else "Run graphics test",running || hardware?.hot==false) {
            if(running) job?.cancel() else {
                running=true
                result="Drawing…"
                val initial=hardware?.thermalName
                job=scope.launch {
                    try {
                        val values=withContext(Dispatchers.Default) {
                            drawSample { isActive && d.vm.hardware.value?.hot==false }
                        }
                        val end=d.vm.hardware.value
                        result=when {
                            end?.hot==true -> "Stopped due to temperature or thermal status."
                            values==null || values.size<5 -> "Insufficient reliable samples on this driver."
                            else -> "${values.size} draws · median ${num(values[(values.size-1)/2],3)} ms · p95 ${num(values[ceil(values.size*.95).toInt()-1],3)} ms\nThermal status $initial → ${end?.thermalName}. Timing alone cannot prove throttling."
                        }
                    } finally {
                        if(!isActive) result="Test stopped."
                        running=false
                    }
                }
            }
        }
    }
}
