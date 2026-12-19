package com.astra.local.a12

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.astra.core.LinkCheck
import com.astra.core.ShieldPolicy
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

internal fun localPicker(type:String)=Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
    addCategory(Intent.CATEGORY_OPENABLE)
    this.type=type
    putExtra(Intent.EXTRA_LOCAL_ONLY,true)
}

@Composable fun LinkInspector(d:Desk,shared:String?,dnsPage:Boolean,forget:()->Unit) {
    val ctx=LocalContext.current.applicationContext
    var tab by rememberSaveable { mutableIntStateOf(if(dnsPage) 2 else 0) }
    var input by remember { mutableStateOf(shared.orEmpty()) }
    var daily by remember { mutableStateOf(ctx.getSharedPreferences("links",0).getBoolean("daily",false)) }
    LaunchedEffect(Unit) {
        ThreatStore.load(ctx)
        val prefs=ctx.getSharedPreferences("links",0)
        if(daily && System.currentTimeMillis()-prefs.getLong("attempt",0)>=86400000L)
            ThreatStore.update(ctx,true)
    }
    key(tab) {
        Page {
            ShieldBanner()
            ShieldTabs(tab) { tab=it }
            when(tab) {
                0 -> LinkReview(d,input) { input=it; forget() }
                1 -> FilePanel(d)
                2 -> DnsPanel()
                3 -> ListPanel(daily) { daily=it }
            }
        }
    }
}

@Composable private fun LinkReview(d:Desk,input:String,change:(String)->Unit) {
    val ctx=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri=r.data?.data
        if(r.resultCode==android.app.Activity.RESULT_OK && uri!=null) scope.launch {
            loading=true
            try {
                val text=LocalInspector.readQr(ctx,uri)
                change(text)
                note="QR decoded on this device"
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { note="No readable QR. Try a clear, cropped image under 12 MiB." }
            finally { loading=false }
        }
    }
    val scan=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val value=runCatching { it.data?.getStringExtra("SCAN_RESULT") }.getOrNull()
        if(it.resultCode==android.app.Activity.RESULT_OK && value!=null && value.length<=8192) change(value)
    }
    UnitCard {
        TitleIcon(R.drawable.ic_link,"Link inspector")
        OutlinedTextField(input,{ if(it.length<=8192) { change(it); note="" } else note="Limit 8,192 characters" },
            Modifier.fillMaxWidth(),maxLines=4,minLines=2,enabled=!loading,
            label={ Text("Website, UPI link or message") },
            keyboardOptions=KeyboardOptions(autoCorrectEnabled=false,keyboardType=KeyboardType.Uri))
        if(input.isNotEmpty()) TextButton(onClick={ change(""); note="" },enabled=!loading) { Text("Clear input") }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Action(if(loading) "Decoding…" else "QR image",!loading,true) {
                    runCatching { pick.launch(localPicker("image/*")) }.onFailure { note="File picker unavailable" }
                }
            }
            Box(Modifier.weight(1f)) {
                Action("QR camera",!loading) {
                    runCatching { scan.launch(Intent("com.google.zxing.client.android.SCAN").putExtra("SCAN_MODE","QR_CODE_MODE")) }
                        .onFailure { note="No compatible external scanner. Select a screenshot with QR image." }
                }
            }
        }
        Note("Images stay local. Camera uses a separate scanner. Links never open by themselves.")
        if(note.isNotEmpty()) Note(note,Sky)
    }
    if(input.isBlank()) {
        UnitCard {
            TitleIcon(R.drawable.ic_shield,"Try a local check",Sky)
            Note("See what a disguised domain looks like. These examples stay on your phone.")
            Entry(R.drawable.ic_link,"Example bank message","A fake KYC deadline") {
                change("Urgent KYC update required! https://sbi.bank.in.verify.example/update.apk?utm_source=sms")
            }
            HorizontalDivider(color=Line)
            Entry(R.drawable.ic_apps,"Example payment","Inspect the recipient and amount") {
                change("upi://pay?pa=demo%40example&pn=Sample&am=250&cu=INR")
            }
        }
        return
    }
    val content=input.trim()
    if(content.startsWith("upi://",true)) {
        val payment=remember(input) { runCatching { ShieldPolicy.payment(content) }.getOrNull() }
        UnitCard {
            TitleIcon(R.drawable.ic_shield,"UPI payment request",Amber)
            if(payment==null) Note("Unsupported or ambiguous payment. Do not rely on the displayed sender name.",Amber)
            else {
                Note("Recipient ID")
                SelectionContainer { Text(payment.id,color=White) }
                Metric("Claimed name",payment.label ?: "Unspecified")
                Metric("Requested amount",payment.amount?.let { "₹$it" } ?: "Open amount",Amber)
                Note("This is a request to pay. Check the recipient inside your payment app. No payment has been authorized.",Amber)
            }
            Note("Local only. Astra cannot confirm ownership, initiate a transfer or validate a payment signature.")
        }
        return
    }
    val prefs=ctx.getSharedPreferences("links",0)
    val rules=remember { prefs.getStringSet("hosts",emptySet()).orEmpty() }
    val feed=ThreatStore.index.live()
    val report=remember(content) { runCatching { LinkCheck.inspect(content,rules) }.getOrNull() }
    val warnings=remember(input) { ShieldPolicy.warnings(input,report?.host) }
    if(report==null) {
        val links=remember(content) { ShieldPolicy.extract(content) }
        UnitCard {
            TitleIcon(R.drawable.ic_log,"Message review",Iris)
            warnings.forEach { Note(it,Amber) }
            Note(if(links.isEmpty()) "No full HTTP, HTTPS or UPI payment link recognized. Include the scheme." else "Choose an address for local inspection. Up to six candidates are shown.")
            links.forEach { link ->
                Entry(R.drawable.ic_link,link.take(160),if(link.length>160) "Truncated preview" else "Inspect locally") { change(link) }
            }
        }
        return
    }
    val listed=feed.contains(report.host)
    val blocked=listed || ShieldPolicy.matches(report.host,rules)
    val alerts=(report.warnings+warnings).distinct()
    UnitCard {
        Eyebrow("Destination host",Aqua)
        SelectionContainer { Section(report.host) }
        if(listed) Note("Listed in the downloaded phishing data. Avoid opening it.",Red)
        if(alerts.isEmpty() && !listed) Note("No local warning matched. This does not establish safety.")
        alerts.forEach { Note("• $it",Amber) }
        Note(if(feed.size==0) "No downloaded phishing list. Add one in Lists." else "Phishing list downloaded ${whenLocal(feed.updated)}")
        report.cleaned?.let { text ->
            HorizontalDivider(color=Line)
            Eyebrow("Tracking parameters removed",Mint)
            SelectionContainer { Note(text,Sky) }
            Note("Other identifiers may remain. Editing a signed link may break it.")
            Action("Copy cleaned link") { d.copy(text) }
        }
    }
    key(content,blocked) { OnlineReview(content,blocked,change) }
}

@Composable private fun OnlineReview(url:String,blocked:Boolean,change:(String)->Unit) {
    val host=ShieldPolicy.networkHost(url)
    val path=ShieldPolicy.previewPath(url)
    val scope=rememberCoroutineScope()
    var confirm by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var caution by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<SecurityNetwork.Preview?>(null) }
    UnitCard {
        TitleIcon(R.drawable.ic_pulse,"Online checks",Aqua)
        if(host==null) {
            Note("Use a full public ASCII domain without credentials, custom ports or an IP address. Online lookup disabled.",Amber)
            return@UnitCard
        }
        if(blocked) {
            Note("Direct visits disabled by a local match.",Red)
            return@UnitCard
        }
        Note("A domain check sends only the hostname to Cloudflare’s malware-filtering DNS. No link path or query is shared.")
        Action("Check domain online",!loading,true) { confirm=1 }
        if(path!=null) Action("Review HTTPS & redirect",!loading && !caution) { confirm=2 }
        else Note("Direct checks are limited to HTTPS links with a simple path and no query or fragment.")
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(result.isNotEmpty()) Note(result,if(caution) Amber else Sky)
        preview?.let { p ->
            HorizontalDivider(color=Line)
            Metric("Response","HTTP ${p.response} · ${p.tls}")
            Metric("Certificate expires",DateFormat.getDateInstance().format(Date(p.expiry)))
            Note("Issuer · ${p.issuer}")
            Metric("HSTS header",if(p.hsts) "Present" else "Not observed")
            p.type?.let { Metric("Content type",it) }
            if(p.redirect!=null) {
                Note("Redirect returned. Astra did not follow it.",Amber)
                SelectionContainer { Note(p.redirect,Sky) }
                Action("Inspect next link locally") { change(p.redirect) }
            } else if(p.response in 300..399) Note("No readable web destination returned.",Amber)
        }
        Note("A valid certificate or an unblocked answer cannot prove that the website is trustworthy.")
    }
    if(host!=null && !blocked) RegistryPanel(host)
    if(confirm!=0 && host!=null) {
        val direct=confirm==2
        Confirm(if(direct) "Contact this website?" else "Send hostname?",
            if(direct) "Astra asks Cloudflare for $host. If permitted, the website receives your IP address and one HTTPS HEAD request for $path. Even a single visit may reveal a unique link or trigger an action. Avoid personal or one-time links."
            else "Cloudflare receives $host and your IP address. Astra will not visit the website.",
            if(direct) "Contact site" else "Check domain",!loading,{confirm=0}) {
            scope.launch {
                loading=true
                result=""
                preview=null
                try {
                    if(direct) {
                        preview=withContext(Dispatchers.IO) { SecurityNetwork.preview(url) }
                        result="HTTPS identity checked for $host"
                    } else {
                        val a=withContext(Dispatchers.IO) { SecurityNetwork.lookup(host) }
                        caution=a.sinkhole
                        result=when {
                            a.sinkhole -> "Cloudflare returned a blocking address. Avoid this link."
                            a.status==3 -> "Domain not found. This can also reflect a DNS policy."
                            a.status!=0 || a.addresses.isEmpty() -> "No conclusive IPv4 answer."
                            else -> "No blocking address in this DNS answer."
                        }
                    }
                } catch(e:CancellationException) { throw e }
                catch(_:Exception) {
                    result=if(direct) "No verified preview. The address may be blocked, unreachable or unsupported. No redirect was followed."
                        else "Lookup unavailable. Check your connection and retry. No verdict."
                } finally { loading=false }
            }
        }
    }
}
