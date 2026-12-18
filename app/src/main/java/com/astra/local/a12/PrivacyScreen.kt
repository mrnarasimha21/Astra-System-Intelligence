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
    var tab by rememberSaveable { mutableIntStateOf(0) }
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
            snap=withContext(Dispatchers.IO) { runCatching { audit.scan() }.getOrNull() }
            problem=snap==null
        } else if(granted) {
            history=withContext(Dispatchers.IO) { runCatching { audit.read() }.getOrNull() }
            problem=history==null
        }
    }
    val view=snap
    val events=history
    val filter=Access.entries.getOrNull(selected-1)
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(17.dp,6.dp,17.dp,24.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick=close) { Text("‹  All apps") }
            Heading("Privacy & activity")
            Spacer(Modifier.height(12.dp))
            Options(listOf("Permissions","Last 24 hours"),tab) { tab=it; search=""; selected=0 }
        }
        if(tab==0) {
            item {
                UnitCard {
                    TitleIcon(R.drawable.ic_shield,"Permission audit")
                    Note("These are grants for visible launcher apps. A grant does not establish actual use. Check Android privacy history for recorded access.")
                    if(view!=null) {
                        Access.entries.filter { it!=Access.BACKGROUND || Build.VERSION.SDK_INT>=29 }.forEach { a ->
                            Metric(a.label,view.rows.count { a in it.granted }.toString(),Sky)
                        }
                        Note("${view.rows.size} apps checked · ${view.missed} skipped · ${whenLocal(view.at)}")
                    }
                    Action("Open Android privacy settings") { d.open(Settings.ACTION_PRIVACY_SETTINGS) }
                    if(Build.VERSION.SDK_INT>=31) Note("Look for Privacy dashboard or Permission manager in system settings.")
                }
            }
            if(view!=null) {
                val list=view.rows.filter { it.matches(filter,search) }
                item {
                    Options(listOf("All","Mic","Cam","Loc.") + if(Build.VERSION.SDK_INT>=29) listOf("BG loc.") else emptyList(),selected) { selected=it }
                    if(filter!=null) Note("Showing apps granted ${filter.label.lowercase()} access.")
                    OutlinedTextField(search,{search=it},singleLine=true,modifier=Modifier.fillMaxWidth(),label={Text("Search apps")})
                }
                if(list.isEmpty()) item { Note("No matching launcher apps.") }
                items(list,key={it.pkg}) { row ->
                    UnitCard {
                        Entry(R.drawable.ic_apps,row.label,row.pkg,Sky) { d.open("app:${row.pkg}") }
                        Note("Granted · "+row.granted.joinToString { it.label }.ifEmpty { "None of these" },
                            if(row.granted.isEmpty()) Muted else Mint)
                        if((row.requested-row.granted).isNotEmpty())
                            Note("Requested without a grant · "+(row.requested-row.granted).joinToString { it.label })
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
