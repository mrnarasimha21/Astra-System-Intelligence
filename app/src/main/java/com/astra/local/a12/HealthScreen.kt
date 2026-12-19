package com.astra.local.a12

import android.Manifest
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.NotificationManager
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.astra.core.*
import kotlinx.coroutines.*

@Composable fun HealthScreen(d:Desk) {
    val ctx=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<HealthLog?>(null) }
    var scheduled by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var confirm by remember { mutableIntStateOf(0) }
    val hardware=d.vm.hardware.live()
    val live=hardware?.let { HealthJournal.sample(it) }
    val saved=d.vm.saved.live()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reload++ }
    LaunchedEffect(reload) {
        data=withContext(Dispatchers.IO) { HealthJournal.read(ctx) }
        scheduled=withContext(Dispatchers.IO) { HealthJournal.active(ctx) }
    }
    fun edit(action:()->Unit) {
        if(working) return
        working=true
        scope.launch {
            try { withContext(Dispatchers.IO) { action() } }
            catch(e:CancellationException) { throw e }
            catch(_:Exception) { d.vm.message.value="Android could not save this change. Check available space and permissions." }
            finally { working=false; reload++ }
        }
    }
    Page {
        Heading("Device health")
        Options(listOf("Today","Timeline","Rules","System"),tab) { tab=it }
        val log=data ?: return@Page
        val rows=log.rows
        when(tab) {
            0 -> {
                UnitCard(color=androidx.compose.ui.graphics.Color(0xff142939)) {
                    TitleIcon(R.drawable.ic_pulse,"Current conditions",Aqua)
                    if(live!=null) {
                        Metric("Battery",pct(live.battery)+" · "+temperature(hardware.temp),tempColor(hardware))
                        Metric("Free RAM",pct(live.memory))
                        Metric("Free storage",pct(live.disk))
                        Metric("Thermal status",hardware.thermalName)
                        val flags=log.limits.check(live)+HealthRules.anomalies(live,rows)
                        if(flags.isEmpty()) Note("No active threshold warning in available readings.",Mint)
                        flags.forEach { Note(it,Amber) }
                        if(log.baseline!=null) {
                            Note("Compared with "+whenLocal(log.baseline.at),Sky)
                            val diff=HealthRules.compare(live,log.baseline)
                            if(diff.isEmpty()) Note("No major change on the available measures.")
                            diff.forEach { Note(it) }
                        }
                        Action("Save check",!working,true) { edit { HealthJournal.add(ctx,hardware) } }
                        Action(if(log.baseline==null) "Use as baseline" else "Replace baseline",!working) {
                            if(log.baseline!=null) confirm=1 else edit { HealthJournal.add(ctx,hardware,true) }
                        }
                    } else Note("Reading hardware…")
                    Note("${rows.size} checks saved · "+if(scheduled) "Periodic checks enabled" else "Manual only")
                }
                UnitCard {
                    TitleIcon(R.drawable.ic_chart,"What changed?",Sky)
                    Note("With eight earlier checks on similar power settings Astra looks for unusual heat and low memory using the median and median absolute deviation. These are clues, not a diagnosis.")
                    Entry(R.drawable.ic_cpu,"Performance","Run separate CPU and GPU tests") { d.nav(Tab.PERFORMANCE) }
                    Entry(R.drawable.ic_apps,"Review apps","Processes, network and permissions") { d.nav(Tab.APPS) }
                    Entry(R.drawable.ic_storage,"Review storage","Inspect large files and duplicates") { d.nav(Tab.STORAGE) }
                    if(DeviceGate.canConnect) Entry(R.drawable.ic_sliders,"System profiles","Review suggested settings before applying") { d.nav(Tab.PROFILES) }
                }
            }
            1 -> {
                UnitCard {
                    TitleIcon(R.drawable.ic_history,"Check history",Iris)
                    Note("Up to 192 saved checks. Charts run oldest to newest and show sample order. Intervals can vary.")
                    if(rows.isEmpty()) Note("Use Save check or enable a schedule.")
                    else {
                        if(rows.size>1) {
                            Note("Battery temperature",Mint)
                            Trend(rows.map { it.temp },Mint," °C")
                            Note("Available memory",Sky)
                            Trend(rows.map { it.memory },Sky,"%",0f,100f)
                        }
                        Action("Copy checks as CSV") { d.copy(HealthRules.HEADER+"\n"+rows.joinToString("\n") { it.csv() }) }
                        Action("Clear history & stop checks",!working) { confirm=2 }
                    }
                }
                if(rows.isNotEmpty()) UnitCard {
                    var limit by remember { mutableIntStateOf(12) }
                    rows.asReversed().take(limit).forEach { p ->
                        Metric(whenLocal(p.at),"${pct(p.battery)} · ${p.temp?.let { num(it)+" °C" } ?: "—"}",Sky)
                        Note("Free RAM ${pct(p.memory)} · free storage ${pct(p.disk)}")
                        HorizontalDivider(color=Line)
                    }
                    if(rows.size>limit) Action("Show earlier checks") { limit+=20 }
                }
            }
            2 -> HealthSettings(d,log,scheduled,working) { interval,limits,alerts ->
                edit { HealthJournal.configure(ctx,interval,limits,alerts) }
            }
            else -> {
                SystemHistory()
                UnitCard {
                    TitleIcon(R.drawable.ic_tool,"Pause & recover",Amber)
                    Note("Stop scheduled checks, the DNS filter and active gaming capture. This also turns off automatic list refresh. Saved settings require separate restoration.")
                    Action("Stop Astra background tasks",!working) { confirm=3 }
                    if(saved.isNotEmpty()) Entry(R.drawable.ic_history,"System recovery","${saved.size} stored settings. Review in Tools.") { d.nav(Tab.TOOLS) }
                    else Note("No saved system changes listed.")
                }
            }
        }
    }
    if(confirm>0) {
        val action=confirm
        val title=when(action) { 1 -> "Replace baseline?"; 2 -> "Clear checks?"; else -> "Pause background tasks?" }
        val body=when(action) {
            1 -> "The latest reading becomes the comparison point."
            2 -> "Erase stored checks, thresholds and baseline and cancel scheduled checks."
            else -> "Save any gaming session, turn off list refresh, stop DNS filtering and cancel the health schedule."
        }
        Confirm(title,body,"Confirm",!working,{confirm=0}) {
            when(action) {
                1 -> if(hardware!=null) edit { HealthJournal.add(ctx,hardware,true) }
                2 -> edit { HealthJournal.clear(ctx) }
                3 -> {
                    ctx.stopService(Intent(ctx,ShieldService::class.java))
                    if(GameJournal.live.value!=null)
                        runCatching { ctx.startService(Intent(ctx,GameRecorder::class.java).setAction(GameRecorder.STOP)) }
                    ctx.getSharedPreferences("links",0).edit().putBoolean("daily",false).apply()
                    edit { HealthJournal.configure(ctx,0,data?.limits ?: Limits(),false) }
                }
            }
        }
    }
}

@Composable private fun HealthSettings(d:Desk,log:HealthLog,scheduled:Boolean,working:Boolean,save:(Int,Limits,Boolean)->Unit) {
    val ctx=LocalContext.current
    var interval by remember(log.minutes,scheduled) { mutableIntStateOf(if(scheduled) log.minutes else 0) }
    var alerts by remember(log.notify) { mutableStateOf(log.notify) }
    var limits by remember(log.limits) { mutableStateOf(log.limits) }
    var raw by remember { mutableStateOf("") }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        alerts=granted
        if(!granted) d.vm.message.value="Notifications are off. You can still save checks."
    }
    UnitCard {
        TitleIcon(R.drawable.ic_clock,"Automatic checks")
        val values=listOf(0,30,60,360)
        Options(listOf("Off","30 min","1 hour","6 hours"),values.indexOf(interval)) { interval=values[it] }
        Note("Android chooses the exact time and may delay checks. Re-enable after reboot. These checks save local device readings without changing settings or launching any app.")
        if(interval>0) Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Notify on warnings",Modifier.weight(1f))
            Switch(alerts,onCheckedChange={ yes ->
                when {
                    !yes -> alerts=false
                    ctx.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled()==true -> alerts=true
                    Build.VERSION.SDK_INT>=33 -> request.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else -> d.vm.message.value="Allow notifications in Android Settings."
                }
            })
        }
        @Composable fun threshold(name:String,v:Int,range:IntRange,change:(Int)->Unit) {
            Metric(name,v.toString())
            Slider(v.toFloat(),{ change(kotlin.math.round(it).toInt()) },valueRange=range.first.toFloat()..range.last.toFloat(),steps=range.last-range.first-1)
        }
        threshold("Battery heat · °C",limits.heat,35..45) { limits=limits.copy(heat=it) }
        threshold("Low battery · %",limits.battery,5..50) { limits=limits.copy(battery=it) }
        threshold("Low free RAM · %",limits.ram,5..35) { limits=limits.copy(ram=it) }
        threshold("Low free storage · %",limits.disk,5..30) { limits=limits.copy(disk=it) }
        Note("These thresholds control advice only. Thermal protection stays under Android control.")
        Action("Save schedule & rules",!working,true) { save(interval,limits,alerts) }
        Note(if(scheduled) "Scheduled · approximately every ${log.minutes} minutes" else "No active schedule",Sky)
    }
    UnitCard {
        TitleIcon(R.drawable.ic_sliders,"Share a rule preset",Iris)
        Note("A preset contains four thresholds. Review them above before saving. No scripts or commands are accepted.")
        Action("Copy current preset") { d.copy(limits.pack()) }
        OutlinedTextField(raw,{raw=it.take(90)},label={Text("Paste a preset")},singleLine=true)
        val candidate=runCatching { Limits.parse(raw) }.getOrNull()
        Action("Preview preset",candidate!=null) { candidate?.let { limits=it } }
        if(raw.isNotEmpty() && candidate==null) Note("Invalid or unsupported preset.",Amber)
    }
}

@Composable private fun SystemHistory() {
    val ctx=LocalContext.current.applicationContext
    val sensors by produceState<List<String>?>(null) {
        value=withContext(Dispatchers.IO) { runCatching {
            ctx.getSystemService(SensorManager::class.java)?.getSensorList(Sensor.TYPE_ALL)
                ?.map { it.name.take(70) }?.distinct()?.sorted().orEmpty()
        }.getOrDefault(emptyList()) }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_phone,"Sensor inventory",Aqua)
        Note("Names reported by Android. No sensor readings are collected here.")
        val entries=sensors.orEmpty()
        Metric("Unique names",entries.size.toString())
        var expanded by remember { mutableStateOf(false) }
        entries.take(if(expanded) 100 else 5).forEach { Note(it,Sky) }
        if(entries.size>5) Action(if(expanded) "Collapse" else "Show up to 100") { expanded=!expanded }
    }
    if(Build.VERSION.SDK_INT>=30) {
        val reports by produceState<List<Pair<Long,String>>?>(null) {
            value=withContext(Dispatchers.IO) { runCatching {
                ctx.getSystemService(ActivityManager::class.java)?.getHistoricalProcessExitReasons(ctx.packageName,0,10)?.map {
                    val why=when(it.reason) {
                        ApplicationExitInfo.REASON_CRASH -> "Crash"
                        ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash"
                        ApplicationExitInfo.REASON_ANR -> "Unresponsive"
                        ApplicationExitInfo.REASON_LOW_MEMORY -> "Low memory"
                        ApplicationExitInfo.REASON_USER_REQUESTED -> "User request"
                        else -> "Android code ${it.reason}"
                    }
                    it.timestamp to why
                }.orEmpty()
            }.getOrDefault(emptyList()) }
        }
        UnitCard {
            TitleIcon(R.drawable.ic_log,"Astra process exits")
            if(reports.isNullOrEmpty()) Note("No exit records returned.")
            reports.orEmpty().forEach { Metric(whenLocal(it.first),it.second) }
        }
    }
}
