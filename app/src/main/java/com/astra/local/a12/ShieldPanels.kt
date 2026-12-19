package com.astra.local.a12

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.astra.core.LinkCheck
import com.astra.core.ShieldPolicy
import kotlinx.coroutines.*

@Composable internal fun FilePanel(d:Desk) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var result by remember { mutableStateOf<ArtifactReview?>(null) }
    var message by remember { mutableStateOf("") }
    var running by remember { mutableStateOf<Job?>(null) }
    var bytes by remember { mutableLongStateOf(0) }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri=r.data?.data
        if(r.resultCode==Activity.RESULT_OK && uri!=null) {
            result=null
            bytes=0
            message=""
            running=scope.launch {
                try { result=LocalInspector.review(ctx.applicationContext,uri) { bytes=it } }
                catch(e:CancellationException) { throw e }
                catch(_:Exception) { message="Could not read the complete file. Select a local file and check free space." }
                finally { running=null }
            }
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_storage,"Download inspector",Iris)
        Note("Select one local file. Astra calculates its SHA-256 and checks standalone APK metadata without installing anything.")
        if(running==null) Action("Choose APK or file",true,true) {
            runCatching { pick.launch(localPicker("*/*")) }.onFailure { message="File picker unavailable" }
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Note("Read ${Formatter.formatFileSize(ctx,bytes)}")
            Action("Cancel review") { running?.cancel() }
        }
        if(message.isNotBlank()) Note(message,Amber)
        Note("APK inspection uses a temporary private copy up to 384 MiB. No file upload.")
    }
    result?.let { review ->
        var expected by remember(review) { mutableStateOf("") }
        var confirm by remember { mutableStateOf(false) }
        UnitCard {
            Eyebrow("File identity",Iris)
            Section(review.name)
            Note(Formatter.formatFileSize(ctx,review.size))
            Note("SHA-256")
            SelectionContainer { Note(review.hash,Sky) }
            Action("Copy SHA-256") { d.copy(review.hash) }
            OutlinedTextField(expected,{ expected=it.take(128) },Modifier.fillMaxWidth(),label={ Text("Publisher’s SHA-256") },maxLines=3)
            if(expected.isNotBlank()) {
                val label=ShieldPolicy.comparison(expected,review.hash)
                Note(label,if(label=="Exact match") Mint else Amber)
            }
            review.note?.let { Note(it,Amber) }
            Action("Look up hash on VirusTotal") { confirm=true }
            Note("Opens your browser after confirmation. A missing report or matching hash cannot guarantee safety.")
        }
        review.apk?.let { apk ->
            UnitCard {
                TitleIcon(R.drawable.ic_apps,"Android package",Mint)
                SelectionContainer { Text(apk.id,color=White) }
                Metric("Version",apk.version)
                Metric("Target SDK",apk.target.toString())
                if(apk.debug) Note("Debug build",Amber)
                apk.warning?.let { Note(it,if(it.startsWith("Current signer")) Mint else Amber) }
                    ?: Note("Installed signer unavailable. The package may be absent or hidden.")
                apk.signatures.forEach {
                    Note("Signer certificate · SHA-256")
                    SelectionContainer { Note(it,Sky) }
                }
                Note("Selected permission declarations")
                Note(apk.permissions.joinToString(" · ").ifEmpty { "No monitored permissions declared." },Aqua)
                Note("Android-reported identity and requests only. This does not verify the publisher or grant status.")
            }
        }
        Action("Clear report") { result=null }
        if(confirm) Confirm("Open external report?",
            "Your browser and VirusTotal receive the SHA-256, which may identify this file. Astra does not send the file itself.",
            "Open browser",true,{confirm=false}) {
            runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.virustotal.com/gui/file/${review.hash}")))
            }.onFailure { message="No browser available" }
        }
    }
}

@Composable internal fun DnsPanel() {
    val ctx=LocalContext.current
    val stats=ShieldService.stats.live()
    val feed=ThreatStore.index.live()
    var confirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    fun start() {
        runCatching {
            ctx.startForegroundService(Intent(ctx,ShieldService::class.java).setAction(ShieldService.START))
        }.onFailure { message="Could not start. Check VPN and notification permissions." }
    }
    val consent=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if(it.resultCode==Activity.RESULT_OK) start() else message="VPN permission declined. No filter started."
    }
    fun prepare() {
        runCatching {
            val request=VpnService.prepare(ctx)
            if(request!=null) consent.launch(request) else start()
        }.onFailure { message="Android VPN setup unavailable." }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) prepare() else message="Allow notifications to keep the Stop action available."
    }
    UnitCard {
        TitleIcon(R.drawable.ic_shield,"DNS filter",Aqua)
        Note("Applies local rules first. Other supported DNS names go to Cloudflare over HTTPS for malware filtering.")
        if(stats.active || stats.starting) {
            Action(if(stats.starting) "Cancel startup" else "Stop DNS filter",true,true) {
                ctx.stopService(Intent(ctx,ShieldService::class.java))
            }
        } else Action("Set up DNS filter",true,true) { message=""; confirm=true }
        if(message.isNotBlank() || stats.message.isNotBlank()) Note(message.ifBlank { stats.message },Amber)
        Note("Uses Android’s VPN slot and replaces another VPN. Only DNS is routed. It will not hide your IP or read web pages.")
        Note("Private DNS, browser DNS, direct IPs and cached answers can bypass filtering. Some local names may stop working. No always-on mode.")
    }
    UnitCard {
        TitleIcon(R.drawable.ic_chart,if(stats.active) "This session" else "Session counters",Sky)
        Metric("Local blocks",stats.local.toString(),Mint)
        Metric("Forwarded queries",stats.forwarded.toString())
        Metric("Blocking answers",stats.remote.toString(),Amber)
        Metric("Errors",stats.errors.toString())
        Metric("Downloaded entries",feed.size.toString())
        if(stats.forwarded+stats.local>0) Meter((stats.local+stats.remote).toFloat()/(stats.forwarded+stats.local),Aqua)
        Note("Counters cover supported UDP DNS packets only. No browsing history is stored. Zero queries may mean this network bypasses the filter.")
    }
    TrafficPanel()
    if(confirm) Confirm("Use Astra for DNS?",
        "Astra uses a local Android VPN. It checks example.com on startup, then sends unblocked DNS queries from other apps and your IP address to Cloudflare. DNS names can reveal browsing activity. Astra keeps counts only. Starting replaces another VPN. Stop from the notification or this screen.",
        "Continue",true,{confirm=false}) {
        when {
            ShieldService.notifications(ctx) -> prepare()
            Build.VERSION.SDK_INT>=33 -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> message="Enable Astra notifications in Settings."
        }
    }
}

@Composable internal fun ListPanel(daily:Boolean,setDaily:(Boolean)->Unit) {
    val ctx=LocalContext.current.applicationContext
    val prefs=remember { ctx.getSharedPreferences("links",0) }
    val scope=rememberCoroutineScope()
    val busy=ThreatStore.busy.live()
    val feed=ThreatStore.index.live()
    val message=ThreatStore.message.live()
    var working by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var confirm by remember { mutableIntStateOf(0) }
    var hosts by remember { mutableStateOf(prefs.getStringSet("hosts",emptySet()).orEmpty()) }
    var domain by remember { mutableStateOf("") }
    fun save(next:Set<String>) {
        prefs.edit().putStringSet("hosts",next).apply()
        hosts=next
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri=r.data?.data
        if(r.resultCode==Activity.RESULT_OK && uri!=null) scope.launch {
            working=true
            try {
                val list=withContext(Dispatchers.IO) {
                    require(uri.scheme=="content")
                    requireNotNull(ctx.contentResolver.openInputStream(uri)).use {
                        LinkCheck.rules(String(ShieldPolicy.readLimited(it,524288),Charsets.UTF_8))
                    }
                }
                require((hosts+list).size<=10000)
                save(hosts+list)
                note="Imported domains"
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { note="Import failed. Use up to 10,000 domains, one per line, up to 512 KiB." }
            finally { working=false }
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_shield,"Phishing list",Lime)
        Metric("Exact domains",feed.size.toString(),Lime)
        if(feed.size>0) Note("Downloaded ${whenLocal(feed.updated)}")
        Note("Phishing.Database · active domains from phish.co.za. A download shares your IP address with the feed provider. No inspected links are sent.")
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Action(if(feed.size>0) "Update list" else "Download list",!busy,true) {
            scope.launch { ThreatStore.update(ctx) }
        }
        if(message.isNotBlank()) Note(message,Sky)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Refresh on opening Shield")
                Note("Once per day at most. May use mobile data, up to 24 MiB per update.")
            }
            Switch(daily,onCheckedChange={
                prefs.edit().putBoolean("daily",it).apply()
                setDaily(it)
            },enabled=!busy)
        }
        if(feed.size>0) Action("Remove downloaded list",!busy) { confirm=1 }
        Note("Exact matches can be wrong or outdated. This feed is independent of Cloudflare.")
    }
    UnitCard {
        TitleIcon(R.drawable.ic_log,"Personal blocklist",Iris)
        Note("${hosts.size} domains. Matches include subdomains. Applies to the inspector and the active DNS filter.")
        OutlinedTextField(domain,{ domain=it.take(254); note="" },Modifier.fillMaxWidth(),singleLine=true,label={ Text("Domain, e.g. example.org") })
        val valid=runCatching { LinkCheck.rules(domain.trim()).single().takeIf { '#' !in domain } }.getOrNull()
        if(valid!=null) {
            Note("Rule · $valid",Aqua)
            Action(if(valid in hosts) "Remove this domain" else "Block this domain",!working) {
                if(valid in hosts) save(hosts-valid) else if(hosts.size<10000) save(hosts+valid)
                else note="Rule limit reached"
            }
        }
        if(hosts.isNotEmpty()) {
            val filtered=remember(hosts,domain) { hosts.asSequence().filter { it.contains(domain.trim(),true) }.take(12).toList() }
            Note("Up to 12 matches. Tap a rule to edit.")
            for(host in filtered) TextButton(onClick={ domain=host }) { Text(host) }
        }
        Action("Import local text file",!working) {
            runCatching { pick.launch(localPicker("text/plain")) }.onFailure { note="No document picker available" }
        }
        if(note.isNotEmpty()) Note(note,Sky)
        Note("One domain per line, up to 512 KiB and 10,000 rules. Imported domains are added to your list.")
        if(hosts.isNotEmpty()) Action("Erase personal list",!working) { confirm=2 }
    }
    if(confirm>0) {
        val downloaded=confirm==1
        Confirm(if(downloaded) "Remove downloaded list?" else "Erase all personal rules?",
            if(downloaded) "Automatic updates will also turn off." else "This cannot be undone. The downloaded list is separate.",
            "Erase",!busy && !working,{ confirm=0 }) {
            if(downloaded) scope.launch { ThreatStore.erase(ctx); setDaily(false) }
            else { save(emptySet()); note="" }
        }
    }
}
