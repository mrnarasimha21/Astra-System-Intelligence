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

@Composable fun AppsScreen(d:Desk) {
    val vm=d.vm
    var report by rememberSaveable { mutableStateOf(false) }
    if(report) {
        BackHandler { report=false }
        Insights(d,"apps") { report=false }
        return
    }
    var privacy by rememberSaveable { mutableStateOf(false) }
    if(privacy) {
        PrivacyScreen(d) { privacy=false }
        return
    }
    val apps=vm.apps.live()
    val ready=d.ready()
    val cpu=vm.cpu.live()
    var selected by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var trim by remember { mutableStateOf(false) }
    var showCpu by rememberSaveable { mutableStateOf(false) }
    val app=apps.firstOrNull { it.pkg==selected }
    if(app!=null) {
        BackHandler { selected="" }
        key(app.pkg) { AppOptions(d,app) { selected="" } }
        return
    }
    val results=apps.filter { (filter==0 || (filter==1 && it.isGame) || (filter==2 && it.preloaded)) &&
        (it.pkg.contains(query,true) || it.label.contains(query,true)) }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(17.dp,6.dp,17.dp,24.dp),
        verticalArrangement=Arrangement.spacedBy(11.dp)) {
        item { Heading("Apps & processes") }
        item { UnitCard {
            if(DeviceGate.canConnect) {
                Entry(R.drawable.ic_pulse,"Processes & battery","CPU, resident memory and estimated mAh",Mint) { report=true }
                HorizontalDivider(color=Line)
            }
            Entry(R.drawable.ic_shield,"Privacy & activity","Mic & camera history, permissions and app activity",Sky) { privacy=true }
        } }
        if(DeviceGate.canConnect) item { NeedsAccess(d) }
        if(DeviceGate.canConnect) item {
            UnitCard {
                Entry(R.drawable.ic_cpu,"CPU snapshot",cpu?.let { "${whenLocal(it.at)} · ${it.total?.let { v -> num(v)+"% total" } ?: "Per-process sample"}" }
                    ?: "Read Android’s CPU report",Sky) { showCpu=!showCpu }
                if(showCpu) {
                    if(cpu!=null) {
                        cpu.rows.forEach { row -> Metric(row.process,"${num(row.percent)}%") }
                        cpu.window?.let { Note(it) }
                        Note("Android supplies a cached sample. A busy process alone cannot identify a battery problem.")
                    }
                    Note("Process names are saved in your local command log.")
                    Action("Read CPU report",ready) { vm.sampleCpu() }
                }
                HorizontalDivider(color=Line)
                Action("Trim cached processes",ready) { trim=true }
                Note("Android chooses which cached processes to close. Avoid frequent trims since apps may have to reload.")
            }
        }
        item {
            Section("Installed apps")
            Spacer(Modifier.height(9.dp))
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(16.dp),
                leadingIcon={Glyph(R.drawable.ic_search,Muted)},placeholder={Text("Search name or package")},trailingIcon={
                    if(query.isNotEmpty()) IconButton(onClick={query=""}) { Icon(painterResource(R.drawable.ic_cross),"Clear search") }
                })
            Spacer(Modifier.height(8.dp))
            Options(listOf("All","Games","System"),filter) {filter=it}
        }
        if(results.isEmpty()) item { Note("No matching launcher apps.") }
        items(results,key={it.pkg}) { a ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Panel).clickable { selected=a.pkg }
                .padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Glyph(if(a.isGame) R.drawable.ic_game else if(a.preloaded) R.drawable.ic_phone else R.drawable.ic_apps,
                    if(a.isGame) Lime else Sky,21)
                Column(Modifier.weight(1f)) {
                    Text(a.label,fontWeight=FontWeight.Medium,fontSize=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(a.pkg,color=Muted,fontSize=12.sp,lineHeight=17.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                Glyph(R.drawable.ic_arrow,Muted,18)
            }
        }
    }
    if(trim) Confirm("Trim cached processes?","This runs Android’s cached-process trim once. It has no per-app exclusions and may also close cached monitoring apps.","Trim once",ready,{trim=false}) {vm.trimCached()}
}

@Composable private fun AppOptions(d:Desk,app:InstalledApp,back:()->Unit) = Page {
    val vm=d.vm
    val p=app.pkg
    val ready=d.ready()
    val saved=vm.saved.live().keys.filter { it.endsWith(":$p") && !it.startsWith("optional:") }.toSet()
    val artRejected=p in vm.artFailed.live()
    var index by rememberSaveable { mutableIntStateOf(1) }
    var prompt by remember { mutableStateOf("") }
    var art by rememberSaveable { mutableStateOf(false) }
    val factor=PerfCommands.factors[index]
    TextButton(onClick=back) { Glyph(R.drawable.ic_back); Spacer(Modifier.width(8.dp)); Text("All apps") }
    UnitCard {
        Section(app.label)
        Note(p)
        Action("Open Android app info") { d.open("app:$p") }
        if(DeviceGate.canConnect && app.canStop) Action("Force-stop this app",ready) { prompt="stop" }
        else Note("Protected from direct force-stop.",Lime)
    }
    AppFootprint(d,p)
    if(!DeviceGate.canConnect) return@Page
    NeedsAccess(d)
    UnitCard {
        TitleIcon(R.drawable.ic_game,"Game Mode",Lime)
        Note("Only compatible apps respond to Android 12 Game Mode. Choose a linear resolution scale first.")
        Options(listOf("90%","85%","80%","75%"),index) { index=it }
        Note("Performance ${(factor.toDouble()*100).toInt()}% · Battery 75%. This replaces the app’s system overlay until restored. Play Services may reset it.")
        Action("Apply overlay + Performance",ready,true) {prompt="game"}
        Action("Request Performance only",ready) {vm.changeMode(p,"performance")}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { Action("Battery",ready) {vm.changeMode(p,"battery")} }
            Box(Modifier.weight(1f)) { Action("Standard",ready) {vm.changeMode(p,"standard")} }
        }
        Action("Delete overlay",ready) {prompt="delete"}
        if(saved.isNotEmpty()) Action("Restore this app",ready) {prompt="appRestore"}
        Note("Restart the game manually after any change. The log verifies the stored value. The game decides what it renders.")
    }
    UnitCard {
        Entry(R.drawable.ic_tool,"ART compilation","Managed code only · optional",Sky) {art=!art}
        if(art) {
            if(artRejected) Note("ART rejected this app. Further attempts are paused. Reset checks under Tools after a firmware or app update.",Amber)
            else {
                Note("F.25 has rejected speed compilation for some apps. Allow 15–90 seconds and extra storage. Native graphics are unaffected.")
                Action("Compile speed",ready) {prompt="compile"}
                Action("Use speed-profile",ready) {prompt="revert"}
            }
        }
    }
    when(prompt) {
        "stop" -> Confirm("Stop ${app.label}?","Notifications, transfers and background jobs may stop until you open the app again. Do this only for a nonessential app.","Stop",ready,{prompt=""}) {vm.forceStop(p)}
        "game" -> Confirm("Set an overlay for ${app.label}?","Astra will save the original overlay, write the selected factors, check the stored value and request Performance mode. Mode recovery uses Standard.","Apply",ready,{prompt=""}) {vm.optimizeGame(p,factor)}
        "delete" -> Confirm("Remove the current overlay?","The first saved value will stay available for Restore.","Remove",ready,{prompt=""}) {vm.removeOverlay(p)}
        "appRestore" -> Confirm("Restore ${app.label}?","This restores the saved overlay and, if touched, requests Standard and speed-profile. ART can take 120 seconds.","Restore",ready,{prompt=""}) {vm.restore(saved)}
        "compile","revert" -> {
            val speed=prompt=="compile"
            Confirm("Compile ${app.label}?","Close the app first. This requests ${if(speed) "speed" else "speed-profile"}. Allow up to two minutes. Original ART artifacts cannot be reconstructed.","Compile",ready,{prompt=""}) {vm.art(p,speed)}
        }
    }
}
