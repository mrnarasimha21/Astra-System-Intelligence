package com.astra.local.a12

import androidx.compose.foundation.*
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlin.math.*

@Composable fun Insights(d:Desk,page:String,record:()->Unit={ d.nav(Tab.PERFORMANCE) },back:()->Unit)=Page {
    TextButton(onClick=back) { Glyph(R.drawable.ic_back); Text("  Back") }
    Heading(when(page) {
        "live" -> "CPU & thermal"
        "apps" -> "Processes & battery"
        "gpu" -> "GPU frequency"
        else -> "Gaming sessions"
    })
    if(page!="sessions" && DeviceGate.canConnect && (!d.vm.confirmed.live() || d.vm.status.live()!="Connected")) {
        UnitCard { Entry(R.drawable.ic_link,"Connect Shizuku","Shell readings require authorization in Tools.",Amber) { d.nav(Tab.TOOLS) } }
    }
    when(page) {
        "live" -> LiveInsights(d)
        "gpu" -> FrequencyPanel(d,record)
        "apps" -> ResourcePanel(d)
        else -> GamePanel(d)
    }
}

@Composable fun LargeValue(label:String,value:String,color:Color=Mint) {
    Eyebrow(label,color)
    Text(value,fontSize=32.sp,lineHeight=37.sp,letterSpacing=(-1).sp,fontWeight=FontWeight.SemiBold)
}

/** Samples are shown in acquisition order. Nulls break the path. */
@Composable fun Trend(values:List<Number?>,color:Color,unit:String,floor:Float?=null,ceiling:Float?=null) {
    val valid=values.mapNotNull { it?.toFloat()?.takeIf(Float::isFinite) }
    if(valid.isEmpty()) { Note("Waiting for readable samples."); return }
    val low=valid.min()
    val high=valid.max()
    val bottom=floor ?: if(low==high) low-1 else low
    val top=ceiling ?: if(low==high) high+1 else high
    Canvas(Modifier.fillMaxWidth().height(96.dp).background(Ink,RoundedCornerShape(16.dp)).padding(12.dp)) {
        for(i in 0..4) {
            val y=size.height*i/4
            drawLine(Line.copy(.7f),Offset(0f,y),Offset(size.width,y))
        }
        var prior:Offset?=null
        values.forEachIndexed { index,n ->
            val v=n?.toFloat()
            if(v==null || !v.isFinite()) prior=null
            else {
                val point=Offset(size.width*index/max(1,values.lastIndex),
                    size.height*(1f-((v-bottom)/(top-bottom)).coerceIn(0f,1f)))
                prior?.let { drawLine(color,it,point,2.dp.toPx(),StrokeCap.Round) }
                if(prior==null || index==values.lastIndex) drawCircle(color,3.dp.toPx(),point)
                prior=point
            }
        }
    }
    Note("Low ${num(low)}$unit   ·   High ${num(high)}$unit   ·   ${valid.size} readings")
}

@Composable private fun LiveInsights(d:Desk) {
    val diag=d.vm.diagnostics
    val running=diag.recording.live()
    val samples=diag.load.live()
    val latest=samples.lastOrNull()
    val series=d.vm.trace.live()
    val h=d.vm.hardware.live()
    DisposableEffect(diag) { onDispose { diag.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { diag.stop() }
    if(DeviceGate.canConnect) UnitCard(color=Color(0xff19253a)) {
        LargeValue(if(running) "Device CPU · live" else "Device CPU · last sample",
            latest?.let { "${num(it.total)}%" } ?: "—")
        if(latest!=null) {
            Trend(samples.map { it.total },Mint,"%",0f,100f)
            Note("${latest.source} · ${whenLocal(latest.at)}")
            latest.cores.entries.take(32).forEach { (core,v) ->
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Note(core.uppercase())
                    Box(Modifier.weight(1f)) { Meter(v.toFloat()/100,Sky) }
                    Box(Modifier.width(63.dp)) { Note("${num(v)}%",Sky) }
                }
            }
        }
        val note=diag.loadNote.live()
        if(note.isNotEmpty()) Note(note,Sky)
        Action(if(running) "Stop sampling" else "Sample CPU for 1 minute",running || d.ready(),true) {
            if(running) diag.stop() else d.vm.sampleLoad()
        }
        Note("Stops when you leave this page. CPU time excludes idle and I/O wait. Shell diagnostics are logged locally.")
    }
    UnitCard {
        LargeValue("Battery temperature",temperature(h?.temp),Lime)
        Trend(series.map { it.temp },Lime," °C")
        Metric("Thermal status",h?.thermalName ?: "Unavailable",tempColor(h))
        val highest=series.filter { it.thermal!=null }.maxByOrNull { it.thermal ?: -1 }
        Metric("Highest thermal status",highest?.thermalName ?: "Unavailable")
        Note("Up to five minutes of readings while Astra is visible. The temperature sensor measures the battery. Android reports thermal severity separately.")
        if(series.any { it.thermal!=null }) {
            Eyebrow("Thermal severity · 0 to 6",Sky)
            Trend(series.map { it.thermal },Sky,"",0f,6f)
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_ram,"Available RAM")
        Trend(series.map { it.available/1073741824.0 },Sky," GiB")
        Note("Points are in sample order. Time off screen is excluded.")
    }
}

@Composable private fun FrequencyPanel(d:Desk,record:()->Unit) {
    val result=d.vm.diagnostics.trace.live()
    val capturing=d.vm.working.live().startsWith("Perfetto")
    UnitCard(color=Color(0xff202342)) {
        Eyebrow("Perfetto · power/gpu_frequency",Mint)
        Section(d.vm.renderer.live() ?: "GPU clock changes")
        Note("Capture five seconds of device-wide clock changes. Scroll or use the phone normally during the trace. This reads events without setting any clock.")
        Action(if(capturing) "Capturing…" else "Trace GPU frequency",d.ready(),true) { d.vm.captureGpu() }
        Note("Only numeric results are saved. The raw trace stays in memory and is discarded after parsing.")
    }
    result?.let { report ->
        UnitCard {
            TitleIcon(R.drawable.ic_chart,"Latest trace",Sky)
            Note(whenLocal(report.at))
            report.changes.forEach { gpu ->
                LargeValue("GPU ${gpu.id} · last recorded change","${num(gpu.latest/1000.0)} MHz")
                Trend(gpu.recent.map { it/1000.0 },Mint," MHz")
                Metric("Full trace","${gpu.count} events")
                Metric("Observed range","${num(gpu.low/1000.0)} – ${num(gpu.peak/1000.0)} MHz")
                Note("Up to 48 changes in event order. Spacing here does not represent elapsed time.")
                ClockDistribution(gpu.durations)
            }
            Note(report.note,if(report.changes.isEmpty()) Amber else Sky)
        }
    }
    UnitCard {
        Entry(R.drawable.ic_game,"Record GPU history","Turn on GPU history in Gaming sessions.",Mint,record)
        HorizontalDivider(color=Line)
        TitleIcon(R.drawable.ic_pulse,"Reading the result",Lime)
        Note("Clock changes do not measure GPU utilization or FPS. For rendering time, return to Perf and run the graphics test.")
    }
}

@Composable private fun ResourcePanel(d:Desk) {
    var tab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(12) }
    val diag=d.vm.diagnostics
    val sample=diag.processes.live()
    val power=diag.power.live()
    Options(listOf("Processes","Battery estimates"),tab) { tab=it; query=""; limit=12 }
    if(tab==0) {
        UnitCard {
            TitleIcon(R.drawable.ic_cpu,"Process snapshot",Sky)
            Note("Read a short CPU interval and Android process states. One busy core equals 100%. Resident memory includes shared pages.")
            Action("Read running processes",d.ready(),true) { d.vm.inspectProcesses() }
            Note("Up to 100 processes from Android top. A later state check may miss short-lived tasks. Unclassified rows have no matching state.")
        }
        sample?.let { report ->
            val rows=report.rows.filter { it.name.contains(query.trim(),true) && when(filter) {
                1 -> it.background
                2 -> it.state=="Foreground service"
                else -> true
            } }
            Options(listOf("All","Background","FG service"),filter) { filter=it; limit=12 }
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Search process")})
            Note("${whenLocal(report.at)} · ${rows.size} matches · sorted by CPU")
            if(filter==1) Note("Includes cached apps, services, receivers, backup, home and last activity. Being cached does not imply ongoing CPU use.")
            if(rows.isEmpty()) Note("No matching rows. Android may hide process states.",Amber)
            else UnitCard {
                rows.take(limit).forEachIndexed { i,row ->
                    if(i>0) HorizontalDivider(color=Line)
                    Text(row.name,fontSize=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Metric("${row.state} · ${row.pid}","${num(row.cpu)}% CPU",Mint)
                    Note("Resident memory · ${row.resident} (top)")
                }
                if(rows.size>limit) Action("Show more") { limit+=12 }
            }
        }
    } else {
        UnitCard {
            TitleIcon(R.drawable.ic_cell,"Estimated consumption",Lime)
            Note("Android estimates since its last charge statistics reset. These totals include foreground and background use. Each estimate covers a UID. Charging or a reset can change the reporting window.")
            Action("Read battery estimates",d.ready(),true) { d.vm.readPower() }
            Note("Up to 50 app UIDs with positive estimates. Shared IDs can include several apps. Android may hide package names. Raw reports stay out of the command log.")
        }
        Action("Open Android battery usage") { d.open(Intent.ACTION_POWER_USAGE_SUMMARY) }
        power?.let { report ->
            val rows=report.rows.filter { it.name.contains(query.trim(),true) || it.packages.contains(query.trim(),true) }
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Find app or package")})
            Note("${whenLocal(report.at)} · ${rows.size} matches · bars relative to the highest estimate")
            if(rows.isEmpty()) Note("No matching estimates. This ROM may omit energy data.",Amber)
            else UnitCard {
                val max=report.rows.maxOf { it.amount }
                rows.take(limit).forEachIndexed { i,row ->
                    if(i>0) HorizontalDivider(color=Line)
                    Metric(row.name,if(row.amount<.01) "<0.01 mAh" else "${num(row.amount,2)} mAh",Lime)
                    Meter((row.amount/max).toFloat(),Lime)
                    Note("UID ${row.uid} · "+row.packages.ifBlank { "Package hidden" })
                }
                if(rows.size>limit) Action("Show more") { limit+=12 }
            }
        }
    }
}
