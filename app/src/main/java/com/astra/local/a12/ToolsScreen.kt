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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.selection.SelectionContainer

@Composable fun ToolsScreen(d:Desk) {
    val vm=d.vm
    var page by rememberSaveable { mutableStateOf("main") }
    BackHandler(page!="main") { page="main" }
    when(page) {
        "capabilities" -> Page {
            TextButton(onClick={page="main"}) { Text("‹  Tools") }
            Heading("Capabilities")
            DeviceDetails(d)
        }
        "sensors" -> Page {
            TextButton(onClick={page="main"}) { Glyph(R.drawable.ic_back); Spacer(Modifier.width(8.dp)); Text("Tools") }
            Heading("Sensor diagnostics")
            SensorDetails(d)
        }
        "log" -> LogScreen(d) { page="main" }
        "restore" -> Recovery(d) { page="main" }
        else -> Page {
            val ready=d.ready()
            val status=vm.status.live()
            val confirmed=vm.confirmed.live()
            val probe=vm.probe.live()
            val saved=vm.saved.live()
            val extras=vm.extras.live()
            var disable by remember { mutableStateOf("") }
            var confirm by remember { mutableStateOf(false) }
            Heading("Tools")
            UnitCard { Entry(R.drawable.ic_pulse,"Device health","Check history, rules and recovery",Aqua) { d.nav(Tab.HEALTH) } }
            UnitCard {
                Entry(R.drawable.ic_search,"Storage cleaner","Scan photos, videos, screenshots and duplicates",Lime) { d.nav(Tab.STORAGE) }
            }
            UnitCard {
                if(DeviceGate.canConnect) {
                    Entry(R.drawable.ic_sliders,"System profiles","Battery, Balanced, Responsive and Custom") { d.nav(Tab.PROFILES) }
                    HorizontalDivider(color=Line)
                }
                Entry(R.drawable.ic_phone,"Device capabilities","Check your Android version and available features",Sky) { page="capabilities" }
            }
            UnitCard {
                TitleIcon(R.drawable.ic_link,"Shizuku access")
                Metric("Connection",status,if(status=="Connected") Mint else Amber)
                if(!DeviceGate.canConnect) {
                    Note(DeviceGate.profile.reason)
                } else {
                    if(!confirmed) {
                        Note("Check About device for stock Realme UI 3.0. Your confirmation is saved for this firmware only.")
                        Action("Confirm stock Realme UI 3.0",!vm.busy.live(),true) {confirm=true}
                    }
                    if(status!="Connected") {
                        Note("Start Shizuku with Wireless debugging, then grant Astra access in Shizuku. Root-started sessions are refused.")
                        if(status=="Access denied" || status=="Retry connection")
                            Note("Realme may restrict shell commands through Developer options → Disable permission monitoring. This weakens an OEM safeguard. You can keep protections on and use monitoring only.",Amber)
                        if(status!="Not installed") Action("Open Shizuku") { d.open("shizuku") }
                        Action("Connect or refresh",!vm.busy.live(),confirmed) { vm.connect(true) }
                    } else if(confirmed) {
                        Metric("Readable settings",probe?.let { "${it.readable.size} / 5" } ?: "Checking")
                        Metric("GPU clock",probe?.sensors?.gpuText ?: "Checking")
                        if(probe!=null && !probe.profiles) Note("Some original values could not be read. Profiles stay locked. Check the log.",Amber)
                        Note("The initial check only reads values. Each requested change is checked separately.")
                        Action("Repeat checks",ready) { vm.resetChecks() }
                        Note("Repeating also clears paused ART attempts. It will not run compilation.")
                    }
                }
            }
            UnitCard {
                Entry(R.drawable.ic_pulse,"Sensor diagnostics","Battery current and GPU clock sources",Sky) { page="sensors" }
                HorizontalDivider(color=Line)
                Entry(R.drawable.ic_history,"Restore original defaults","${saved.size} saved items · copy recovery commands",Lime) {page="restore"}
                HorizontalDivider(color=Line)
                Entry(R.drawable.ic_log,"Command log","${vm.events.live().size} local entries",Sky) {page="log"}
            }
            if(DeviceGate.canConnect) UnitCard {
                TitleIcon(R.drawable.ic_shield,"Optional Realme apps")
                if(extras.isEmpty()) Note("Neither Realme Store nor Realme Community is available to manage on this device.")
                else {
                    Note("Only Store and Community are eligible. No app data is deleted.")
                    extras.forEach { (pkg,state) ->
                        val id="optional:$pkg"
                        HorizontalDivider(color=Line)
                        Metric(if(pkg=="com.realmestore.app") "Realme Store" else "Realme Community",
                            if(state=="disable-user") "Disabled" else "Enabled")
                        Note(pkg)
                        if(id in saved) Action("Restore original state",ready) {vm.restore(setOf(id))}
                        else if(state!="disable-user") Action("Review disabling",ready) {disable=pkg}
                        else Note("Already disabled outside Astra.")
                    }
                }
            }
            UnitCard {
                TitleIcon(R.drawable.ic_phone,"Device")
                Metric("Model",Build.MODEL)
                Metric("Build",Build.DISPLAY)
                Metric("Android","${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                Metric("Hardware",Build.HARDWARE)
                if(DeviceGate.compatible) {
                    Metric("F.25 match",if(DeviceGate.f25) "Yes" else "Unconfirmed")
                    Note("Display and model strings cannot authenticate a firmware image.")
                }
                Entry(R.drawable.ic_phone,"About phone") {d.open(Settings.ACTION_DEVICE_INFO_SETTINGS)}
                HorizontalDivider(color=Line)
                Note("Astra System Intelligence · v2.0.0-alpha16\nDevice readings, backups and command logs stay local. Shield sends information only through the online options you use. Copying moves the selected data to your clipboard. Restore changes before clearing Astra’s data.")
            }
            if(confirm) Confirm("Confirm this firmware?","Verify that About device shows a Realme 7 Pro running stock Realme UI 3.0. Shizuku access allows only the controls in this app. No settings change on confirmation.","Confirm",true,{confirm=false}) {vm.confirm()}
            if(disable.isNotEmpty()) {
                val target=disable
                Confirm("Disable this app?","$target will stop running and disappear from the launcher for this user. Updates or notifications from this app will stop. Restore it here at any time.","Disable",ready,{disable=""}) {vm.disable(target)}
            }
        }
    }
}

private fun savedName(id:String) = when(id.substringBefore(':')) {
    "global","system" -> id.substringAfter(':').replace('_',' ').replaceFirstChar { it.uppercase() }
    "fixed" -> "Fixed performance request"
    "game_overlay" -> "Game overlay · ${id.substringAfter(':')}"
    "mode" -> "Game Mode · ${id.substringAfter(':')}"
    "compile" -> "ART · ${id.substringAfter(':')}"
    "optional" -> "App · ${id.substringAfter(':')}"
    else -> id
}

@Composable private fun Recovery(d:Desk, back:()->Unit) = Page {
    val vm=d.vm
    val saved=vm.saved.live()
    val ready=d.ready()
    var ask by remember { mutableStateOf(false) }
    var omitArt by rememberSaveable { mutableStateOf(true) }
    val selected = saved.filterKeys { !omitArt || !it.startsWith("compile:") }
    TextButton(onClick=back) { Glyph(R.drawable.ic_back); Spacer(Modifier.width(8.dp)); Text("Tools") }
    Heading("Restore")
    UnitCard {
        Section("First saved values")
        if(saved.isEmpty()) Note("No changes are pending. Backups belong to Astra only. Settings previously changed by LocalPerf remain in that app’s backup.")
        else {
            Note("Settings and overlays return to these originals. Temporary mode and ART requests use the defaults shown. Restoring can overwrite later manual changes.")
            saved.forEach { (id,v) ->
                HorizontalDivider(color=Line)
                Text(savedName(id),fontSize=14.sp,fontWeight=FontWeight.Medium)
                SelectionContainer { Note(v ?: "Originally absent · delete on restore",Mint) }
            }
            if(saved.keys.any { it.startsWith("compile:") }) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(!omitArt,onCheckedChange={ omitArt=!it })
                    Text("Include speed-profile compilation",fontSize=14.sp)
                }
            }
            Action("Restore original defaults",ready && selected.isNotEmpty(),true) { ask=true }
            Note("Failed and skipped items stay saved. Force-stopped apps must be opened manually.")
        }
    }
    if(saved.isNotEmpty()) UnitCard {
        Section("Manual recovery")
        Note("These copies include all ${saved.size} saved items, including any ART requests. Review each command. Running it outside Astra will leave the backup here.")
        Action("Copy for Termux with rish") { vm.recovery(false,d.copy) }
        Action("Copy for ADB shell") { vm.recovery(true,d.copy) }
    }
    if(ask) Confirm("Restore ${selected.size} items?","Astra will replay the selected saved values. It will verify settings, app states and overlays, and retain any failures.","Restore",ready,{ask=false}) { vm.restore(selected.keys) }
}

@Composable private fun LogScreen(d:Desk,back:()->Unit) {
    val vm=d.vm
    val list=vm.events.live()
    var clear by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(17.dp,6.dp,17.dp,24.dp),verticalArrangement=Arrangement.spacedBy(11.dp)) {
        item {
            TextButton(onClick=back) { Glyph(R.drawable.ic_back); Spacer(Modifier.width(8.dp)); Text("Tools") }
            Heading("Command log")
        }
        item {
            UnitCard {
                Note("Newest first. Up to 200 entries are stored privately. Reports can contain app names. Review before sharing.")
                Action("Copy log",list.isNotEmpty(),true) { vm.copyLog(d.copy) }
                if(list.isNotEmpty()) Action("Clear log",!vm.busy.live()) {clear=true}
                else Note("No shell commands recorded.")
            }
        }
        items(list) { e ->
            UnitCard {
                Metric("Exit ${e.code}","${e.ms} ms",if(e.code==0) Mint else Amber)
                Note(e.whenUtc)
                SelectionContainer {
                    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(e.command,fontSize=12.sp,lineHeight=18.sp,fontFamily=FontFamily.Monospace)
                        Note("stdout  ${e.out.ifBlank { "—" }.take(950)}")
                        Note("stderr  ${e.err.ifBlank { "—" }.take(500)}",if(e.err.isBlank()) Muted else Amber)
                    }
                }
                if(e.out.length>950 || e.err.length>500) Note("Preview shortened. Copy to see the full saved entry.")
                TextButton(onClick={vm.clipboard(e::format,d.copy)}) { Text("Copy entry") }
            }
        }
    }
    if(clear) Confirm("Clear this log?","This leaves your backup and battery tests intact.","Clear",true,{clear=false}) {vm.clearLog()}
}
