package com.astra.local.a12

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.net.Uri
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable fun GamePanel(d:Desk) {
    val ctx=LocalContext.current
    val app=ctx.applicationContext
    val apps=d.vm.apps.live()
    val recording=GameJournal.live.live()
    val entries=GameJournal.history.live()
    val error=GameJournal.error.live()
    var selected by rememberSaveable { mutableStateOf("") }
    var trace by rememberSaveable { mutableStateOf(false) }
    var badge by rememberSaveable { mutableStateOf(false) }
    var right by rememberSaveable { mutableStateOf(true) }
    var permitted by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        permitted=Settings.canDrawOverlays(ctx)
        if(!permitted) badge=false
    }
    val overlaySettings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permitted=Settings.canDrawOverlays(ctx)
        badge=permitted
    }
    val connected=d.vm.status.live()=="Connected" && d.vm.confirmed.live()
    var choosing by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var chosenRun by remember { mutableLongStateOf(0L) }
    var confirm by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    fun begin() {
        GameJournal.error.value=""
        if(trace && !d.vm.canEdit) {
            d.vm.message.value="Reconnect Shizuku or turn off GPU history."
            return
        }
        runCatching {
            check(GameRecorder.canNotify(ctx))
            ctx.startForegroundService(Intent(ctx,GameRecorder::class.java).setAction(GameRecorder.START)
                .putExtra("package",selected).putExtra("gpu",trace)
                .putExtra("overlay",badge && permitted).putExtra("right",right))
        }.onFailure { GameJournal.error.value="Enable Astra’s gaming session notifications and try again." }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) begin() else GameJournal.error.value="Notifications are off. Allow them for a visible Stop action."
    }
    if(error.isNotEmpty()) UnitCard {
        Note(error,Amber)
        Action("Open app settings") { d.open("app:${ctx.packageName}") }
    }
    if(recording==null) {
        UnitCard(color=Color(0xff172d34)) {
            TitleIcon(R.drawable.ic_game,"Record while you play")
            Note("Whole-device readings normally every 15 seconds for up to two hours. Choose a game to launch and compare later.")
            Entry(R.drawable.ic_apps,apps.find { it.pkg==selected }?.label ?: selected.ifBlank { "Any game" },
                if(choosing) "Close picker" else "Choose a label",Sky) { choosing=!choosing }
            if(choosing) {
                OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Name or package")})
                TextButton(onClick={ selected=""; choosing=false }) { Text("No game label") }
                apps.filter { it.label.contains(search,true) || it.pkg.contains(search,true) }.take(6).forEach { item ->
                    Entry(if(item.isGame) R.drawable.ic_game else R.drawable.ic_apps,item.label,item.pkg) {
                        selected=item.pkg
                        choosing=false
                    }
                }
            }
            HorizontalDivider(color=Line)
            if(DeviceGate.canConnect) {
                SessionSwitch("GPU history",trace,connected || trace) { trace=it }
                if(!connected) Note("Connect Shizuku in Tools for GPU tracing.",Amber)
                else if(trace) {
                    RecordingOption("Faster GPU captures","dense")
                    Note("Five-second traces normally start every 15 seconds. Faster mode retries after a one-second break for the first five minutes when events are available. Uses extra power.")
                }
            }
            if(permitted) {
                SessionSwitch("Floating monitor",badge) { badge=it }
                if(badge) {
                    Options(listOf("Top left","Top right"),if(right) 1 else 0) { right=it==1 }
                    RecordingOption("Anchor at bottom","bottom")
                    RecordingOption("Larger text","large")
                    RecordingOption("More transparent","dim")
                    Note("Appears over other apps during recording. Hide it from the notification.")
                }
            } else {
                TextButton(onClick={
                    runCatching {
                        overlaySettings.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${ctx.packageName}")))
                    }.onFailure { d.open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }
                }) { Text("Enable floating monitor") }
                Note("Optional. Allow Astra to display over other apps. It does not receive touches.")
            }
            Action("Start session",enabled=!trace || connected,solid=true) {
                if(Build.VERSION.SDK_INT>=33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else begin()
            }
            Note("Stop here or from the notification. Battery, heat, RAM and CPU clocks work without Shizuku.")
        }
    } else {
        UnitCard(color=Color(0xff172d34)) {
            LargeValue("Recording · ${recording.points.size} ${if(recording.points.size==1) "sample" else "samples"}",elapsedLabel(recording.elapsed))
            Note(recording.pkg.ifBlank { "No game label" })
            val gpu=recording.points.lastOrNull()?.gpu
            if(gpu!=null && gpu.state!=GpuState.OFF) {
                Metric("GPU 0 · last change",mhz(gpu.clock?.latest),Mint)
                Note(gpu.state.message,if(gpu.state in listOf(GpuState.ERROR,GpuState.DISCONNECTED)) Amber else Sky)
            }
            if(recording.pkg.isNotBlank()) Action("Open selected app") {
                runCatching { ctx.startActivity(requireNotNull(ctx.packageManager.getLaunchIntentForPackage(recording.pkg))) }
                    .onFailure { d.vm.message.value="Open the app manually." }
            } else Note("Switch to your game whenever you’re ready.")
            Action("Stop & save",solid=true) {
                runCatching { ctx.startService(Intent(ctx,GameRecorder::class.java).setAction(GameRecorder.STOP)) }
                    .onFailure { d.vm.message.value="Use Stop in the recording notification." }
            }
        }
        when(SessionDisplay.state.live()) {
            BadgeState.ARMED, BadgeState.VISIBLE -> UnitCard {
                Note("The monitor appears when you switch away from Astra.",Mint)
                Action("Hide floating monitor") {
                    runCatching { ctx.startService(Intent(ctx,GameRecorder::class.java).setAction(GameRecorder.HIDE)) }
                        .onFailure { d.vm.message.value="Hide from the notification." }
                }
            }
            BadgeState.BLOCKED -> Note("Floating monitor unavailable. Check Display over other apps.",Amber)
            BadgeState.OFF -> Unit
        }
        SessionTrends(recording)
    }
    val saved=entries.filterNot { it.start==recording?.start }
    if(saved.isNotEmpty()) {
        if(saved.size>1) CompareSessions(saved)
        Section("Recent sessions")
        Note("Last 10 on this device. Interrupted sessions may contain only the last checkpoint.")
        saved.forEach { run ->
            UnitCard {
                Entry(R.drawable.ic_history,run.pkg.ifEmpty { "Any game" },
                    "${whenLocal(run.start)} · ${elapsedLabel(run.elapsed)} · ${run.end}",Sky) {
                    chosenRun=if(chosenRun==run.start) 0L else run.start
                }
                Metric("Battery change",run.delta?.let { "${it.signed()} percentage points" } ?: "—")
                Metric("Peak battery temperature",temperature(run.peakTemp))
                if(run.clocks.isNotEmpty()) Metric("Peak GPU observed",mhz(run.clocks.maxOf { it.peak }),Mint)
            }
            if(chosenRun==run.start) {
                SessionTrends(run)
                Action("Copy session CSV") { d.copy(run.csv()) }
                GameActivityReview(run,apps)
            }
        }
        if(recording==null) Action("Clear gaming history") { confirm=true }
    }
    if(confirm) Confirm("Clear gaming history?","Delete all saved game session readings on this device. Battery tests and system backups are separate.","Clear",
        recording==null,{confirm=false}) { scope.launch(Dispatchers.IO) { GameJournal.clear(app) } }
}

@Composable private fun SessionTrends(run:GameRun) {
    val data=run.points
    if(data.isEmpty()) return
    if(data.any { it.gpu.state!=GpuState.OFF }) SessionClocks(run)
    ThermalReview(run)
    var tab by remember(run.start) { mutableIntStateOf(0) }
    UnitCard {
        TitleIcon(R.drawable.ic_chart,"Session readings",Sky)
        Metric("Battery","${pct(data.first().level)} → ${pct(data.last().level)}")
        Metric("Drain rate",run.hourly?.let { "${num(it)} pp/h" } ?: "Unavailable")
        if(run.hourly==null) Note("A rate needs 10 minutes of continuous unplugged samples with a stable or falling level.")
        Options(listOf("Heat","Battery","RAM","CPU"),tab) { tab=it }
        when(tab) {
            0 -> Trend(data.map { it.temp },Lime," °C")
            1 -> Trend(data.map { it.level },Mint,"%")
            2 -> Trend(data.map { it.freeMiB/1024f },Sky," GiB")
            else -> {
                Note("Highest reported core frequency at each sample",Sky)
                Trend(data.map { it.highest },Sky," MHz")
                Note("Lowest reported core frequency",Mint)
                Trend(data.map { it.lowest },Mint," MHz")
            }
        }
        Note("${data.size} samples in collection order. CPU clocks and battery readings describe the whole device. Game FPS is unavailable.")
        if(run.hasGap) Note("Sampling gaps over 30 seconds detected. Android may have suspended the recorder.",Amber)
    }
}

@Composable private fun SessionSwitch(title:String,on:Boolean,enabled:Boolean=true,change:(Boolean)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Text(title,color=if(enabled) White else Muted) }
        Switch(on,change,enabled=enabled,modifier=Modifier.semantics { contentDescription=title })
    }
}

@Composable private fun RecordingOption(label:String,key:String) {
    val prefs=LocalContext.current.getSharedPreferences("record_options",0)
    var on by remember(key) { mutableStateOf(prefs.getBoolean(key,false)) }
    SessionSwitch(label,on) {
        on=it
        prefs.edit().putBoolean(key,it).apply()
    }
}

@Composable private fun GameActivityReview(run:GameRun,apps:List<InstalledApp>) {
    val ctx=LocalContext.current.applicationContext
    var check by remember(run.start) { mutableStateOf(false) }
    if(!check) {
        Action("Check game launches with Usage Access") { check=true }
        return
    }
    var result by remember(run.start) { mutableStateOf("Reading activity…") }
    LaunchedEffect(run.start,apps) {
        result=kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                val audit=ActivityAudit(ctx)
                if(!audit.allowed()) return@runCatching "Enable Usage Access in Apps → Privacy & activity → Activity."
                val targets=apps.filter { it.isGame || it.pkg==run.pkg }.associate { it.pkg to it.label }
                val events=requireNotNull(ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)?.queryEvents(run.start,run.start+run.elapsed))
                val e=android.app.usage.UsageEvents.Event()
                val seen=linkedMapOf<String,Long>()
                var count=0
                while(events.hasNextEvent() && count++<50000 && events.getNextEvent(e)) {
                    if(e.eventType==android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND && e.packageName in targets)
                        seen.putIfAbsent(e.packageName,e.timeStamp)
                }
                kotlin.check(audit.allowed())
                seen.entries.take(10).joinToString("\n") { (pkg,at) -> whenLocal(at)+" · "+targets[pkg] }
                    .ifEmpty { "No matching foreground events returned." }
            }.getOrDefault("Activity history unavailable")
        }
    }
    UnitCard {
        Note("First foreground event for the selected app and visible games during this run. This cannot establish play time.")
        Note(result,Sky)
        Action("Close activity review") { check=false }
    }
}
