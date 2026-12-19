package com.astra.local.a12

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
    var choosing by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var chosenRun by remember { mutableLongStateOf(0L) }
    var confirm by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    fun begin() {
        GameJournal.error.value=""
        runCatching {
            check(GameRecorder.canNotify(ctx))
            ctx.startForegroundService(Intent(ctx,GameRecorder::class.java).setAction(GameRecorder.START)
                .putExtra("package",selected))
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
            Note("Device readings every 15 seconds for up to two hours. An optional game label helps compare sessions. All activity on the phone contributes to these readings.")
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
            Action("Start session",solid=true) {
                if(Build.VERSION.SDK_INT>=33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else begin()
            }
            Note("Stop from the notification or return here. Recording uses some battery. No screen capture, root or Shizuku needed.")
        }
    } else {
        UnitCard(color=Color(0xff172d34)) {
            LargeValue("Recording · ${recording.points.size} samples",duration(recording.elapsed))
            Note(recording.pkg.ifBlank { "No game label" })
            if(recording.pkg.isNotBlank()) Action("Open selected app") {
                runCatching { ctx.startActivity(requireNotNull(ctx.packageManager.getLaunchIntentForPackage(recording.pkg))) }
                    .onFailure { d.vm.message.value="Open the app manually." }
            } else Note("Switch to your game whenever you’re ready.")
            Action("Stop & save",solid=true) {
                runCatching { ctx.startService(Intent(ctx,GameRecorder::class.java).setAction(GameRecorder.STOP)) }
                    .onFailure { d.vm.message.value="Use Stop in the recording notification." }
            }
        }
        SessionTrends(recording)
    }
    val saved=entries.filterNot { it.start==recording?.start }
    if(saved.isNotEmpty()) {
        Section("Recent sessions")
        Note("Last 10 on this device. Interrupted sessions may contain only the last checkpoint.")
        saved.forEach { run ->
            UnitCard {
                Entry(R.drawable.ic_history,run.pkg.ifEmpty { "Any game" },
                    "${whenLocal(run.start)} · ${duration(run.elapsed)} · ${run.end}",Sky) {
                    chosenRun=if(chosenRun==run.start) 0L else run.start
                }
                Metric("Battery change",run.delta?.let { "${it.signed()} percentage points" } ?: "—")
                Metric("Peak battery temperature",temperature(run.points.mapNotNull { it.temp }.maxOrNull()))
            }
            if(chosenRun==run.start) SessionTrends(run)
        }
        if(recording==null) Action("Clear gaming history") { confirm=true }
    }
    if(confirm) Confirm("Clear gaming history?","Delete all saved game session readings on this device. Battery tests and system backups are separate.","Clear",
        recording==null,{confirm=false}) { scope.launch(Dispatchers.IO) { GameJournal.clear(app) } }
}

@Composable private fun SessionTrends(run:GameRun) {
    val data=run.points
    if(data.isEmpty()) return
    var tab by remember(run.start) { mutableIntStateOf(0) }
    UnitCard {
        TitleIcon(R.drawable.ic_chart,"Session readings",Sky)
        Metric("Battery","${pct(data.first().level)} → ${pct(data.last().level)}")
        Metric("Drain rate",run.hourly?.let { "${num(it)} pp/h" } ?: "Unavailable")
        if(run.hourly==null) Note("A rate needs 10 minutes of continuous unplugged samples with a stable or falling level.")
        val highest=data.mapNotNull { it.thermal }.maxOrNull()
        Metric("Highest thermal status",highest?.let { listOf("None","Light","Moderate","Severe","Critical","Emergency","Shutdown").getOrNull(it) } ?: "—")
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
