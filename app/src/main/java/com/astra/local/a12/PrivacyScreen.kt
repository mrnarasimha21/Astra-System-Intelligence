package com.astra.local.a12

import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.astra.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun PrivacyScreen(d:Desk, close:()->Unit) {
    BackHandler { close() }
    val ctx=LocalContext.current.applicationContext
    val audit=remember { ActivityAudit(ctx) }
    var tab by rememberSaveable { mutableIntStateOf(2) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var granted by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    var snap by remember { mutableStateOf<AuditSnapshot?>(null) }
    var history by remember { mutableStateOf<RecentActivity?>(null) }
    var problem by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { history=null; granted=false }
    LaunchedEffect(version,tab) {
        problem=false
        history=null
        snap=null
        granted=withContext(Dispatchers.IO) { audit.allowed() }
        if(tab==0) {
            snap=withContext(Dispatchers.IO) { runCatching { audit.scan(d.vm.apps.value) }.getOrNull() }
            problem=snap==null
        } else if(tab==1 && granted) {
            history=withContext(Dispatchers.IO) { runCatching { audit.read() }.getOrNull() }
            problem=history==null
        }
    }
    val ready=d.ready()
    val report=d.vm.appOpsReport.live()
    var requestedOnly by rememberSaveable { mutableStateOf(false) }
    val view=snap
    val events=history
    val filter=Access.entries.getOrNull(selected-1)
    val list=remember(view,filter,search,requestedOnly) {
                view?.rows.orEmpty().filter {
                    it.matches(null,search) && if(requestedOnly) {
                        if(filter==null) it.requested.isNotEmpty() else filter in it.requested
                    } else filter==null || filter in it.granted
                }
            }
    val timeline=d.vm.timeline.live()
    val apps=d.vm.apps.live()
    val labels=remember(apps) { apps.associate { it.pkg to it.label } }
    val scrolling=androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(tab) { scrolling.scrollToItem(0) }
    LazyColumn(state=scrolling,modifier=Modifier.fillMaxSize(),contentPadding=PaddingValues(17.dp,6.dp,17.dp,24.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick=close) { Text("‹  All apps") }
            Heading("Privacy & activity")
            Spacer(Modifier.height(12.dp))
            Options(listOf("Sensors","Permissions","Activity"),(tab+1)%3) { tab=(it+2)%3; search=""; selected=0 }
        }
        if(tab==0) {
            if(view!=null) item { PermissionChanges(view) }
            item {
                UnitCard {
                    TitleIcon(R.drawable.ic_shield,"Permission audit")
                    if(view!=null) {
                        Note("${view.rows.size} visible apps · ${view.missed} partial · ${whenLocal(view.at)}",Sky)
                        if(view.rows.isEmpty() || view.incomplete) Note("Android limited the app list. Refresh or open system settings.",Amber)
                        if(view.rows.isNotEmpty()) {
                            Note(Access.entries.filter { it!=Access.BACKGROUND || Build.VERSION.SDK_INT>=29 }.joinToString("  ·  ") { a ->
                                "${a.label} ${view.rows.count { a in it.granted }}"
                            },Mint)
                        }
                    }
                    Note("Counts show reported grants. Check Android privacy history for actual access.")
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { Action("Refresh") { version++ } }
                        Box(Modifier.weight(1f)) { Action("Privacy settings") { d.open(Settings.ACTION_PRIVACY_SETTINGS) } }
                    }
                }
            }
            item {
                Options(listOf("All","Mic","Cam","Loc.") + if(Build.VERSION.SDK_INT>=29) listOf("BG loc.") else emptyList(),selected) { selected=it }
                Options(listOf("Grants","Requests"),if(requestedOnly) 1 else 0) { requestedOnly=it==1 }
                OutlinedTextField(search,{search=it},singleLine=true,modifier=Modifier.fillMaxWidth(),label={Text("Search apps or packages")})
                if(view!=null) Note("${list.size} matches · tap an app for Android settings")
                if(ready) Note("Shizuku checks are optional. Package names and operation results enter the local command log.")
            }
            if(view!=null && list.isEmpty()) item {
                Note("No matching visible apps. Try All or Requests.",Amber)
                if(ready && CommandPolicy.auditTarget(search.trim())) {
                    Action("Check this package with Shizuku") { d.vm.inspectAccess(search.trim()) }
                    if(report?.first==search.trim()) OpDetails(report.second)
                }
            }
            items(list,key={it.pkg}) { row ->
                UnitCard {
                    Entry(R.drawable.ic_apps,row.label,row.pkg,Sky) { d.open("app:${row.pkg}") }
                    Note("Granted · "+row.granted.joinToString { it.label }.ifEmpty { "None reported" },
                        if(row.granted.isEmpty()) Muted else Mint)
                    val missing=row.requested-row.granted-row.unknown
                    if(missing.isNotEmpty()) Note("Requested without a grant · "+missing.joinToString { it.label })
                    if(!row.complete) Note("Permission details limited by Android",Amber)
                    if(row.unknown.isNotEmpty()) Note("Unconfirmed · "+row.unknown.joinToString { it.label },Amber)
                    if(ready && CommandPolicy.auditTarget(row.pkg))
                        Action("Check activity with Shizuku") { d.vm.inspectAccess(row.pkg) }
                    if(report?.first==row.pkg) OpDetails(report.second)
                }
            }
        } else if(tab==2) {
            item {
                UnitCard {
                    TitleIcon(R.drawable.ic_clock,"Mic, camera & location · 24 hours",Sky)
                    Note("Android can round timestamps and retain only some accesses. Blocked attempts are listed separately.")
                    if(ready) Action("Read sensor history",true,true) { d.vm.sensorTimeline() }
                    else if(DeviceGate.canConnect) Entry(R.drawable.ic_link,"Shizuku access","Connect in Tools or use Android’s privacy dashboard.") { d.nav(Tab.TOOLS) }
                    Action("Android privacy dashboard") { d.open(Settings.ACTION_PRIVACY_SETTINGS) }
                    Note("Look for Privacy dashboard or Permission manager, then tap Camera or Microphone. Usage Access is separate.")
                }
            }
            if(timeline!=null) {
                val entries=timeline.events.filter { e ->
                    (selected==0 || (selected==1 && e.op=="RECORD_AUDIO") || (selected==2 && e.op=="CAMERA") || (selected==3 && e.op.endsWith("_LOCATION"))) &&
                        (e.pkg.contains(search.trim(),true) || labels[e.pkg]?.contains(search.trim(),true)==true)
                }
                item {
                    if(timeline.partial) Note("The system report was incomplete or unsupported. Check the Android privacy dashboard too.",Amber)
                    Options(listOf("All","Mic","Camera","Location"),selected) { selected=it }
                    OutlinedTextField(search,{search=it},singleLine=true,modifier=Modifier.fillMaxWidth(),label={Text("Search apps")})
                    Note("${entries.count { !it.blocked }} access records · ${entries.count { it.blocked }} blocked · device time")
                    if(entries.isEmpty()) Note("No matching records returned. This cannot rule out sensor use.",Amber)
                }
                items(entries) { e ->
                    UnitCard {
                        val sensor=when(e.op) { "CAMERA" -> "Camera"; "RECORD_AUDIO" -> "Microphone"; "FINE_LOCATION" -> "Fine location"; else -> "Coarse location" }
                        val time=java.time.Instant.ofEpochMilli(e.at).atZone(java.time.ZoneId.systemDefault())
                        val clock=java.time.format.DateTimeFormatter.ofPattern(if(e.rounded) "d MMM, HH:mm" else "d MMM, HH:mm:ss").format(time)
                        Metric(sensor,if(e.rounded) "≈ $clock" else clock,Sky)
                        Entry(R.drawable.ic_apps,labels[e.pkg] ?: e.pkg,if(e.blocked) "Blocked attempt" else "Access recorded",if(e.blocked) Amber else Mint) {
                            d.open("app:${e.pkg}")
                        }
                        if(e.pkg in labels) Note(e.pkg)
                    }
                }
            }
        } else {
            item {
                UnitCard {
                    TitleIcon(R.drawable.ic_clock,"Activity history",Sky)
                    Note("Optional Usage Access lets Astra read app transitions and, from Android 10, foreground service events. Events do not prove an app is running now or using a sensor.")
                    Note("Reads up to 24 hours on demand. The latest 150 events stay in memory on this page. No background monitoring.")
                    Action(if(granted) "Manage Usage Access" else "Open Usage Access") { d.open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
                    if(granted) {
                        Action("Refresh activity") { version++ }
                        if(events!=null) Note("Read ${whenLocal(events.at)} · ${events.events.size} events")
                    }
                }
            }
            if(granted && events!=null) {
                item {
                    Options(listOf("All","Apps","Services"),selected) { selected=it }
                    OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Filter packages")})
                }
                val list=events.events.filter { it.pkg.contains(search.trim(),true) &&
                    (selected==0 || (it.kind==ActivityKind.RESUMED)==(selected==1)) }
                if(list.isEmpty()) item { Note("No matching events reported.") }
                items(list) { e ->
                    UnitCard {
                        Note(whenLocal(e.at),Sky)
                        Entry(R.drawable.ic_pulse,e.kind.label,e.pkg) { d.open("app:${e.pkg}") }
                    }
                }
            }
        }
        if(problem) item { Note("Android did not provide this report. Check access and retry.",Amber) }
        else if((tab==0 && view==null) || (tab==1 && granted && events==null))
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    }
}

@Composable private fun OpDetails(lines:List<String>) {
    Note("Android AppOps snapshot · allow and foreground are policy modes. Only an access time indicates recorded use. Reject times indicate blocked attempts. Missing entries are inconclusive.",Sky)
    lines.forEach { Note(it) }
}
