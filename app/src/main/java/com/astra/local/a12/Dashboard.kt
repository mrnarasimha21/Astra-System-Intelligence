package com.astra.local.a12

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.*

@Composable private fun BatteryGauge(h:HardwareState?) {
    val percent = h?.percent
    val tone = if((percent ?: 100) <= 15 && h?.powerSource=="Unplugged") Amber else Mint
    Box(Modifier.fillMaxWidth().height(176.dp),contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(180.dp)) {
            val radius = size.minDimension/2 - 9.dp.toPx()
            val origin = Offset(size.width/2, size.height/2+5.dp.toPx())
            val rect = Offset(origin.x-radius,origin.y-radius)
            val area = Size(radius*2,radius*2)
            val start=140f
            val sweep=260f
            val thickness=11.dp.toPx()
            drawArc(Color(0xFF31444B),start,sweep,false,rect,area,style=Stroke(thickness,cap=StrokeCap.Round))
            val end=sweep*(percent ?: 0)/100f
            if(end>0) {
                drawArc(Brush.horizontalGradient(listOf(tone,if(tone==Mint) Lime else Red)),start,end,false,rect,area,
                    style=Stroke(thickness,cap=StrokeCap.Round))
            }
            for(i in 0..40) {
                rotate(start+sweep*i/40f,origin) {
                    val r=radius-13.dp.toPx()
                    val length=if(i%5==0) 5.dp.toPx() else 2.dp.toPx()
                    drawLine(if(i*2.5f<=(percent ?: -1)) tone.copy(.7f) else Muted.copy(.33f),
                        Offset(origin.x+r,origin.y),Offset(origin.x+r-length,origin.y),1.dp.toPx(),StrokeCap.Round)
                }
            }
        }
        Column(Modifier.padding(top=15.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("BATTERY",fontSize=10.sp,letterSpacing=1.9.sp,fontWeight=FontWeight.SemiBold,color=Muted)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(percent?.toString() ?: "—",fontSize=47.sp,letterSpacing=(-2).sp,lineHeight=51.sp,fontWeight=FontWeight.SemiBold)
                if(percent!=null) Text("%",fontSize=20.sp,color=tone,fontWeight=FontWeight.Medium,modifier=Modifier.padding(start=3.dp))
            }
            Text(h?.charging ?: "Reading…", color=tone,fontSize=12.sp,fontWeight=FontWeight.Medium)
        }
    }
}

@Composable private fun Stat(icon:Int,label:String,value:String,tint:Color=Mint,color:Color=White) {
    Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Glyph(icon,tint,17)
        Text(value,color=color,fontSize=15.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold)
        Text(label,fontSize=11.sp,color=Muted,lineHeight=15.sp)
    }
}

@Composable fun Home(d:Desk) = Page {
    val h=d.vm.hardware.live()
    val tests=d.vm.history.live()
    val last=d.vm.last.live()
    val probe=d.vm.probe.live()
    val cpu=d.vm.cpu.live()
    val saved=d.vm.saved.live()
    val profile=when {
        h==null -> "Reading sensors"
        h.hot -> "Device is warm"
        h.saver -> "Battery Saver is on"
        (h.percent ?: 100)<20 && h.powerSource=="Unplugged" -> "Battery is low"
        else -> "Device overview"
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(profile,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,fontSize=21.sp,lineHeight=27.sp,letterSpacing=(-.45).sp)
        Text(if(DeviceGate.compatible) "Realme 7 Pro" else "Android ${Build.VERSION.RELEASE}",color=Muted,fontSize=12.sp)
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(Color(0xff18363A),Color(0xff15272F),Color(0xff13202A))))
        .padding(horizontal=14.dp,vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        BatteryGauge(h)
        Row(Modifier.fillMaxWidth().padding(bottom=5.dp),horizontalArrangement=Arrangement.SpaceEvenly,
            verticalAlignment=Alignment.CenterVertically) {
            Stat(R.drawable.ic_temp,"Battery temp",temperature(h?.temp),Amber,tempColor(h))
            VerticalDivider(Modifier.height(33.dp),color=White.copy(.12f))
            Stat(R.drawable.ic_bolt,"Voltage",h?.mv?.let { "$it mV" } ?: "—",Lime)
            VerticalDivider(Modifier.height(33.dp),color=White.copy(.12f))
            Stat(R.drawable.ic_cell,h?.current?.kind?.label ?: "Net current",
                h?.current?.display() ?: "—", Sky,
                if (h?.current?.kind == CurrentKind.NONE) Amber else White)
        }
    }
    if(h!=null && h.current.kind!=CurrentKind.NOW)
        Entry(R.drawable.ic_cell,"Battery current",h.current.detail,if(h.current.ua==null) Amber else Sky) { d.nav(Tab.BATTERY) }
    if(h?.hot==true) UnitCard(color=Color(0xFF362D25)) {
        TitleIcon(R.drawable.ic_temp,"Reduce load",Amber)
        Note("Thermal status is ${h.thermalName.lowercase()}. Pause heavy tasks and let the phone cool. Fixed mode can increase heat.",Amber)
        if("fixed:power" in saved) Action("Turn fixed mode off",d.ready()) { d.vm.setFixed(false) }
    }
    if ("fixed:power" in saved && h?.hot!=true) {
        UnitCard { Entry(R.drawable.ic_bolt,"Fixed mode request pending","Tap to review and switch it off.",Amber) { d.nav(Tab.PROFILES) } }
    }
    UnitCard {
        Row(verticalAlignment=Alignment.CenterVertically) {
            TitleIcon(R.drawable.ic_ram,"Available memory",Sky)
            Spacer(Modifier.weight(1f))
            Text(if(h!=null && h.total>0) "${num(100.0*h.available/h.total,0)}%" else "—",color=Sky,fontWeight=FontWeight.SemiBold)
        }
        LinearProgressIndicator(progress={ if(h!=null && h.total>0) (h.available.toFloat()/h.total).coerceIn(0f,1f) else 0f },
            Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),color=Sky,trackColor=Line)
        Note(if(h!=null && h.total>0) "${num(h.available/1073741824.0,2)} GiB available of ${num(h.total/1073741824.0,2)} GiB" else "Waiting for system memory")
        if (h?.lowMemory==true) Note("Android reports low memory.",Amber)
    }
    UnitCard {
        val current=tests.running
        val recent=tests.past.firstOrNull()
        Entry(R.drawable.ic_moon,if(current==null) "Battery tests" else "${current.kind.label} test in progress",
            when {
                current!=null -> "Started at ${current.start.pct}% · ${whenLocal(current.start.wall)}"
                recent!=null -> "${recent.kind.label} · ${recent.delta.signed()} pp in ${duration(recent.duration)}"
                else -> "Compare overnight drain or charging speed"
            },Lime) { d.nav(Tab.BATTERY) }
        HorizontalDivider(color=Line)
        if(!DeviceGate.canConnect) Entry(R.drawable.ic_pulse,"Performance","Frame timing, memory and CPU diagnostics") { d.nav(Tab.PERFORMANCE) }
        else Entry(R.drawable.ic_sliders,"System profiles",
            if(last.isBlank()) "Battery, Balanced, Responsive or Custom" else "Last applied · $last") { d.nav(Tab.PROFILES) }
        if(saved.isNotEmpty()) {
            HorizontalDivider(color=Line)
            Entry(R.drawable.ic_history,"Restore settings","${saved.size} saved items",Amber) { d.nav(Tab.TOOLS) }
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_pulse,"Hardware")
        Metric("Thermal status",h?.thermalName ?: "—",if(h?.hot==true) Amber else White)
        Metric("Headroom · 10 s",h?.headroom?.let { num(it,2) } ?: "N/A on this ROM")
        Note("Near 1.0 indicates the severe throttling threshold. Battery temperature comes from a separate sensor.")
        HorizontalDivider(color=Line)
        if(!DeviceGate.canConnect) {
            Entry(R.drawable.ic_cpu,"Device and performance","View hardware and run a local frame test",Sky) { d.nav(Tab.PERFORMANCE) }
            return@UnitCard
        }
        Metric("GPU clock",probe?.sensors?.gpuText ?: "Unchecked")
        Note(probe?.sensors?.note ?: "Connect Shizuku in Tools to check GPU sensors.")
        if(probe!=null) Action("Refresh sensor snapshot",d.ready()) { d.vm.refreshSensors() }
        Metric("CPU snapshot",cpu?.total?.let { "${num(it)}%" } ?: "No reading")
        Entry(R.drawable.ic_cpu,"View processes","Read a CPU snapshot with Shizuku",Sky) { d.nav(Tab.APPS) }
    }
}

@Composable private fun Trace(samples: List<HardwareState>) {
    val data=samples.mapNotNull { s -> s.currentMa?.let { s.elapsed to it } }
    if(data.size<2) { Note("Keep this screen open for a few seconds to collect readings."); return }
    val high=max(10,data.maxOf { it.second })
    val low=min(-10,data.minOf { it.second })
    val first=data.first().first
    val span=(data.last().first-first).coerceAtLeast(1L)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Note("${data.minOf { it.second }.signed()} to ${data.maxOf { it.second }.signed()} mA")
        Note("${span/1000} s")
    }
    Canvas(Modifier.fillMaxWidth().height(92.dp)) {
        fun y(v: Int)=size.height*(high-v)/(high-low).toFloat()
        drawLine(Line,Offset(0f,y(0)),Offset(size.width,y(0)),1.dp.toPx())
        val p=Path()
        data.forEachIndexed { i,(t,v) ->
            val x=(t-first).toFloat()/span*size.width
            if(i==0 || t-data[i-1].first>9500L) p.moveTo(x,y(v)) else p.lineTo(x,y(v))
        }
        drawPath(p,Mint,style=Stroke(2.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
        drawCircle(Mint,3.dp.toPx(),Offset(size.width-2.dp.toPx(),y(data.last().second)))
    }
}

@Composable fun BatteryScreen(d:Desk) = Page {
    val vm=d.vm
    val h=vm.hardware.live()
    val hist=vm.history.live()
    val trace=vm.trace.live()
    val test=hist.running
    var kind by rememberSaveable { mutableStateOf(TestKind.IDLE) }
    var clear by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf(false) }
    val enabled=vm.historyReady.live() && !vm.busy.live() && h?.percent!=null
    Heading("Battery")
    UnitCard {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            TitleIcon(R.drawable.ic_cell,pct(h?.percent))
            Spacer(Modifier.weight(1f))
            Note(h?.let { "${it.charging} · ${it.plugLabel}" } ?: "Reading")
        }
        Metric("Battery temperature",temperature(h?.temp),tempColor(h))
        Metric("Voltage",h?.mv?.let { "$it mV" } ?: "—")
        val sample = h?.current
        if(sample!=null) {
            Metric(sample.kind.label,sample.display(),if(sample.ua==null) Amber else Mint)
            Note(sample.detail,if(sample.ua==null) Amber else Muted)
            if (sample.ua!=null && abs(sample.ua)>=1000)
                Trace(trace.filter { it.current.kind==sample.kind && abs(it.current.ua ?: 0)>=1000 })
            Note("Battery current can change with screen use. It cannot verify charger wattage.")
        }
    }
    var show by rememberSaveable { mutableStateOf(false) }
    UnitCard {
        Entry(R.drawable.ic_pulse,if(show) "Hide sensor diagnostics" else "Sensor diagnostics",
            "Raw current, charge counter and GPU access",Sky) { show=!show }
    }
    if(show) SensorDetails(d)
    UnitCard {
        TitleIcon(R.drawable.ic_clock,test?.let { "${it.kind.label} test" } ?: "Measure battery change", Lime)
        if(test==null) {
            Options(TestKind.entries.map { it.label },kind.ordinal) { kind=TestKind.entries[it] }
            Note(when(kind) {
                TestKind.IDLE -> "Unplug, start the test and lock your phone. Return in the morning and tap Finish. Keep your network settings unchanged."
                TestKind.ACTIVE -> "Unplug and start a test before using your phone. Return after at least 10 minutes. Compare the same task at the same brightness."
                TestKind.CHARGE -> "Plug in before starting. Finish while still connected to compare percentage gain per hour."
            })
            val eligible = h?.powerSource!=null && ((kind==TestKind.CHARGE)==(h.powerSource!="Unplugged"))
            Action("Start ${kind.label.lowercase()} test",enabled && eligible,true) { vm.start(kind) }
            if(!eligible) Note(if(kind==TestKind.CHARGE) "Connect your charger first." else "Disconnect the charger first.",Amber)
        } else {
            val s=test.start
            Metric("Started",whenLocal(s.wall))
            Metric("Level","${s.pct}%  →  ${pct(h?.percent)}")
            Metric("Time elapsed",duration((h?.elapsed ?: s.elapsed)-s.elapsed))
            Note("Finish under the same power conditions. Only the first and last readings are saved.")
            Action("Finish and save",enabled,true) { vm.finish() }
            Action("Discard test",enabled) { cancel=true }
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_chart,"Test history",Sky)
        if(hist.past.isEmpty()) Note("Completed tests will appear here. No background service runs during a test.")
        else {
            Note("Rates use percentage points per hour (pp/h). A smaller loss over a similar time indicates less drain.")
            val usable = hist.past.filter { it.kind==TestKind.IDLE && it.rate!=null && it.duration>=3_600_000L }
            val air = usable.filter { it.start.airplane == true }
            val normal = usable.filter { it.start.airplane == false }
            if(air.isNotEmpty() && normal.isNotEmpty()) {
                Metric("Airplane mode · ${air.size}",fmtRate(air.mapNotNull { it.rate }.average()),Lime)
                Metric("Airplane mode off · ${normal.size}",fmtRate(normal.mapNotNull { it.rate }.average()),Sky)
                Note("Mean standby rates for tests of at least one hour. Other differences can affect the comparison.")
            }
            hist.past.take(40).forEach { s ->
                HorizontalDivider(color=Line)
                Metric(s.kind.label,"${s.start.pct}% → ${pct(s.end?.pct)}")
                Note("${whenLocal(s.start.wall)} · ${duration(s.duration)} · ${s.delta.signed()} pp")
                Note("${temperature(s.start.temp)} → ${temperature(s.end?.temp)} · ${if(s.start.airplane==true) "Airplane mode" else s.start.source.orEmpty()}${if(s.start.saver) " · Saver" else ""}")
                s.rate?.let { Note(fmtRate(it),Mint) } ?: Note(s.issue.orEmpty(),Amber)
            }
            Action("Copy test history") {
                vm.clipboard({ hist.past.joinToString("\n") { s ->
                    "${s.kind.label} | ${whenLocal(s.start.wall)} | ${s.start.pct}% to ${pct(s.end?.pct)} | ${duration(s.duration)} | ${s.rate?.let { fmtRate(it) } ?: s.issue} | flight=${s.start.airplane} | saver=${s.start.saver}"
                } }, d.copy)
            }
            TextButton(onClick={ clear=true }) { Text("Clear history",color=Red) }
        }
    }
    UnitCard {
        Metric("Battery Saver",if(h==null) "—" else if(h.saver) "On" else "Off",if(h?.saver==true) Lime else White)
        Metric("Screen timeout",h?.screenTimeout?.let { "${it/1000} s" } ?: "Unknown")
        Entry(R.drawable.ic_leaf,"Battery Saver settings","Review power options on Realme UI",Lime) { d.open(Settings.ACTION_BATTERY_SAVER_SETTINGS) }
        Entry(R.drawable.ic_phone,"Display settings","Adjust brightness and sleep timeout",Sky) { d.open(Settings.ACTION_DISPLAY_SETTINGS) }
    }
    if(clear) Confirm("Clear battery tests?","This deletes completed tests from this phone. A running test stays in place.","Clear",!vm.busy.live(),{clear=false}) {
        vm.updateTests { old,_ -> old.copy(past=emptyList()) }
    }
    if(cancel) Confirm("Discard this test?","The current starting reading will be removed.","Discard",enabled,{cancel=false}) {
        vm.updateTests { old,_ -> old.copy(running=null) }
    }
}
