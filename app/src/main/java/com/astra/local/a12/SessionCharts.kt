package com.astra.local.a12

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun elapsedLabel(ms:Long):String {
    val seconds=ms.coerceAtLeast(0)/1000
    return if(seconds<60) "$seconds s" else "${seconds/60}m ${seconds%60}s"
}
internal fun mhz(khz:Int?)=khz?.let { "${num(it/1000.0)} MHz" } ?: "—"
private fun timeLabel(ns:Long)=when {
    ns<1_000_000 -> "<1 ms"
    ns<1_000_000_000 -> "${num(ns/1_000_000.0)} ms"
    else -> "${num(ns/1_000_000_000.0,2)} s"
}

@Composable internal fun ClockDistribution(times:Map<Int,Long>) {
    HorizontalDivider(color=Line)
    Eyebrow("GPU time by clock",Mint)
    val total=times.values.sum()
    if(total==0L) {
        Note("No timed intervals. Each capture needs at least two reliable changes on the same GPU.")
        return
    }
    val ordered=times.entries.sortedByDescending { it.value }
    var expanded by remember { mutableStateOf(false) }
    for((khz,ns) in ordered.take(if(expanded) ordered.size else 6)) {
        Metric(mhz(khz),"${timeLabel(ns)}  ·  ${num(ns*100.0/total)}%")
        LinearProgressIndicator(progress={ ns.toFloat()/total },modifier=Modifier.fillMaxWidth().height(5.dp),
            color=Mint,trackColor=Line,strokeCap=StrokeCap.Round)
    }
    if(ordered.size>6) TextButton(onClick={ expanded=!expanded }) {
        Text(if(expanded) "Show top six" else "Show all ${ordered.size} clocks")
    }
    Note("${timeLabel(total)} covered. Each interval is credited to the preceding clock. Unobserved time before, after and between traces is excluded.")
}

@Composable internal fun SessionClocks(run:GameRun) {
    val clocks=run.clocks
    val points=run.points
    val windows=points.count { it.gpu.state in listOf(GpuState.OBSERVED,GpuState.QUIET) }
    UnitCard(color=Color(0xff182239)) {
        TitleIcon(R.drawable.ic_chart,"CPU & GPU clocks",Mint)
        if(clocks.isEmpty()) {
            val state=points.lastOrNull { it.gpu.state!=GpuState.OFF }?.gpu?.state
            Note(state?.message ?: "No GPU readings",Amber)
            Note("CPU clocks remain available under Session readings.")
        } else {
            val min=clocks.minOf { it.low }
            val peak=clocks.maxOf { it.peak }
            LargeValue("Observed GPU range","${num(min/1000.0,0)} – ${mhz(peak)}")
            var zoom by rememberSaveable(run.start) { mutableIntStateOf(0) }
            if(run.elapsed>60000L) Options(listOf("Full run","Last 5 min","Last min"),zoom) { zoom=it }
            val begin=when(zoom) { 1 -> run.elapsed-300000; 2 -> run.elapsed-60000; else -> 0L }.coerceAtLeast(0L)
            val visible=points.filter { it.ms>=begin }
            var layer by rememberSaveable { mutableIntStateOf(0) }
            Options(listOf("Together","CPU","GPU"),layer) { layer=it }
            val maxClock=maxOf(if(layer==2) 0 else visible.mapNotNull { it.highest }.maxOrNull() ?: 0,
                if(layer==1) 0 else (visible.mapNotNull { it.gpu.clock?.peak }.maxOrNull() ?: 0)/1000)
            val ceiling=((maxClock/250+1)*250).toFloat()
            if(layer!=2) Note("CPU · highest sampled core",Sky)
            if(layer!=1) Note("GPU 0 · range and last change",Mint)
            val spanMs=(run.elapsed-begin).coerceAtLeast(1)
            Note("${ceiling.toInt()} MHz")
            Canvas(Modifier.fillMaxWidth().height(150.dp).background(Ink,RoundedCornerShape(15.dp)).padding(10.dp)) {
                for(i in 0..4) drawLine(Line,Offset(0f,size.height*i/4),Offset(size.width,size.height*i/4))
                var prev:Offset?=null
                var time=0L
                for(p in visible) {
                    val x=size.width*((p.ms-begin).toDouble()/spanMs).toFloat()
                    fun y(mhz:Float)=size.height*(1-mhz/ceiling)
                    val next=p.highest?.let { Offset(x,y(it.toFloat())) }
                    if(layer!=2 && next!=null) {
                        if(p.ms-time<=30000) prev?.let { drawLine(Sky,it,next,1.7.dp.toPx()) }
                        drawCircle(Sky,2.dp.toPx(),next)
                    }
                    prev=next
                    time=p.ms
                    if(layer!=1) p.gpu.clock?.let { gpu ->
                        drawLine(Mint.copy(.45f),Offset(x,y(gpu.low/1000f)),Offset(x,y(gpu.peak/1000f)),
                            3.dp.toPx(),StrokeCap.Round)
                        drawCircle(Mint,2.5.dp.toPx(),Offset(x,y(gpu.latest/1000f)))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Note(elapsedLabel(begin))
                Note("0 MHz")
                Note(elapsedLabel(run.elapsed))
            }
            Note("Each GPU mark is a five-second window plotted at completion. CPU uses that sample’s reading. Gaps are unmeasured.")
            Metric("Captures with events","${clocks.size} of $windows")
            Metric("GPU changes","${clocks.sumOf { it.count }}")
            val skipped=points.count { it.gpu.state in listOf(GpuState.DISCONNECTED,GpuState.BUSY,GpuState.LOCKED,GpuState.ERROR) }
            if(skipped>0) Note("$skipped skipped or failed. Results below cover the full session.",Amber)
            if(zoom>0) Note("The range, counts and distribution cover the entire session.")
            val timed=clocks.distribution().values.sum()/1e9
            if(run.elapsed>0) Metric("Timed share of full run",num(100000.0*timed/run.elapsed)+"%",Mint)
            Note("Only intervals between changes in the same capture count. A peak can have no timed interval. This is sampling coverage, not GPU load.")
            var detail by rememberSaveable(run.start) { mutableStateOf(false) }
            Action(if(detail) "Hide timeline" else "Capture timeline") { detail=!detail }
            if(detail) {
                Note("Last 20 captures in view · completion time and MHz range")
                visible.filter { it.gpu.clock!=null }.takeLast(20).forEach { p ->
                    val g=requireNotNull(p.gpu.clock)
                    Metric(elapsedLabel(p.ms),"${g.low/1000}–${g.peak/1000} MHz · ${g.count} events")
                }
            }
            ClockDistribution(clocks.distribution())
        }
    }
}

@Composable internal fun ThermalReview(run:GameRun) {
    val peak=run.peakThermal
    val parts=run.phases()
    UnitCard {
        TitleIcon(R.drawable.ic_pulse,"Thermal review",if((peak ?: 0)>=2) Amber else Lime)
        Metric("Peak battery temperature",temperature(run.peakTemp))
        Metric("Highest Android status",thermalLabel(peak),when {
            peak==null -> Muted
            peak>=3 -> Red
            peak>=1 -> Amber
            else -> Mint
        })
        val raised=run.points.count { (it.thermal ?: 0)>0 }
        val known=run.points.count { it.thermal!=null }
        if(known>0) Note("Android reported thermal limits at $raised of $known sampled points.")
        else Note("Android thermal status is unavailable.")
        if(parts!=null) {
            val (early,late)=parts
            HorizontalDivider(color=Line)
            Eyebrow("First third → final third",Sky)
            fun pair(a:Double?,b:Double?,unit:String):String {
                fun format(v:Double?)=v?.let { num(it)+unit } ?: "—"
                return "${format(a)} → ${format(b)}"
            }
            Metric("Battery",pair(early.batteryC,late.batteryC," °C"))
            Metric("CPU high",pair(early.cpuMHz,late.cpuMHz," MHz"))
            if(run.clocks.isNotEmpty()) Metric("GPU last",pair(early.gpuMHz,late.gpuMHz," MHz"))
            Note("Sample averages use the highest readable CPU core and the last GPU change in each window.")
            if(peak!=null && peak>0 && early.gpuMHz!=null && late.gpuMHz!=null && late.gpuMHz<early.gpuMHz)
                Note("Average GPU readings fell during a run with thermal limits. Changes in workload can also lower clocks.",Amber)
        } else Note("Record at least one minute to compare early and late clock and temperature samples.")
        Note("Battery temperature differs from chip temperature. Clock changes alone cannot establish throttling.")
    }
}

@Composable private fun ComparisonLine(label:String,a:String,b:String) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(label,Modifier.weight(1.25f),fontSize=13.sp,lineHeight=18.sp,color=Muted)
        Text(a,Modifier.weight(1f),fontSize=14.sp,lineHeight=19.sp,color=Mint,textAlign=TextAlign.End,fontWeight=FontWeight.Medium)
        Text(b,Modifier.weight(1f),fontSize=14.sp,lineHeight=19.sp,color=Sky,textAlign=TextAlign.End,fontWeight=FontWeight.Medium)
    }
}

@Composable private fun PickRun(label:String,run:GameRun,options:List<GameRun>,color:Color,choose:(Long)->Unit) {
    var open by remember { mutableStateOf(false) }
    Entry(R.drawable.ic_history,"$label · ${run.pkg.ifBlank { "Any game" }}",
        "${whenLocal(run.start)} · ${elapsedLabel(run.elapsed)}",color) { open=!open }
    if(open) {
        options.forEach { other ->
            TextButton(onClick={ open=false; choose(other.start) }) {
                Text("${other.pkg.ifBlank { "Any game" }}\n${whenLocal(other.start)} · ${elapsedLabel(other.elapsed)}",color=color)
            }
        }
    }
}

@Composable internal fun CompareSessions(saved:List<GameRun>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var aId by rememberSaveable { mutableLongStateOf(0L) }
    var bId by rememberSaveable { mutableLongStateOf(0L) }
    val a=saved.find { it.start==aId } ?: saved.first()
    val others=saved.filterNot { it.start==a.start }
    val b=others.find { it.start==bId } ?: others.find { it.pkg==a.pkg } ?: others.firstOrNull() ?: return
    UnitCard {
        Entry(R.drawable.ic_chart,"Compare sessions",if(expanded) "Close comparison" else "Choose two saved runs",Lime) { expanded=!expanded }
        if(expanded) {
            PickRun("A",a,saved.filterNot { it.start==a.start },Mint) {
                if(it==b.start) bId=a.start
                aId=it
            }
            PickRun("B",b,others.filterNot { it.start==b.start },Sky) { bId=it }
            HorizontalDivider(color=Line)
            ComparisonLine("Device","Run A","Run B")
            fun value(v:Number?)=v?.let { num(it) } ?: "—"
            @Composable fun line(label:String,f:(GameRun)->String)=ComparisonLine(label,f(a),f(b))
            line("Duration") { elapsedLabel(it.elapsed) }
            line("Battery · pp") { it.delta?.signed() ?: "—" }
            line("Drain · pp/h") { value(it.hourly) }
            line("Peak °C") { value(it.peakTemp) }
            line("Thermal") { thermalLabel(it.peakThermal) }
            line("CPU peak MHz") { it.points.mapNotNull { p -> p.highest }.maxOrNull()?.toString() ?: "—" }
            line("GPU peak MHz") { value(it.clocks.maxOfOrNull { g -> g.peak }?.div(1000.0)) }
            line("GPU timed") { it.clocks.distribution().values.sum().takeIf { n -> n>0 }?.let(::timeLabel) ?: "—" }
            line("Free RAM low · GiB") { value(it.points.minOfOrNull { p -> p.freeMiB }?.div(1024.0)) }
            if(a.pkg!=b.pkg) Note("These labels differ. Compare the same game and similar conditions for a fair test.",Amber)
            if(a.end=="Interrupted" || b.end=="Interrupted") Note("One or both recordings were interrupted.",Amber)
            Note("pp means battery percentage points. Timed GPU coverage applies only to intervals between events. Measurements include the entire phone.")
        }
    }
}
