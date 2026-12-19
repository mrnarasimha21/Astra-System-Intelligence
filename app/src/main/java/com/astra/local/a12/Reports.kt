package com.astra.local.a12

import android.text.format.Formatter
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.astra.core.*
import org.json.JSONObject
import kotlin.math.abs

internal fun Session.suspendPercent():Double? {
    if(issue!=null || start.boot==null || start.boot!=end?.boot) return null
    val awakeMs=(end?.awake ?: return null)-(start.awake ?: return null)
    if(awakeMs !in 0..duration) return null
    return 100.0*(duration-awakeMs)/duration
}

internal fun Session.capacity():Double? {
    if(issue!=null || kind!=TestKind.CHARGE || delta<20) return null
    val change=(end?.charge ?: return null)-(start.charge ?: return null)
    return (change/10.0/delta).takeIf { it in 100.0..20000.0 }
}

@Composable fun BatteryTrends(hist:History) {
    var open by remember { mutableStateOf(false) }
    UnitCard {
        Entry(R.drawable.ic_chart,"Battery trends","Charging, standby and sleep estimates") { open=!open }
        if(open) {
            val valid=hist.past.filter { it.rate!=null }
            for(kind in TestKind.entries) {
                val rates=valid.filter { it.kind==kind }.mapNotNull { it.rate }.take(10)
                if(rates.isEmpty()) continue
                Metric(kind.label+" · "+rates.size+" tests",num(rates.average())+" pp/h")
                if(rates.size>1) Trend(rates.reversed(),Sky,"pp/h")
            }
            Note("Mean percentage points per hour across recent valid tests. Charts run oldest to newest.")
            valid.firstOrNull()?.let { ScreenTime(it) }
            val idle=valid.firstOrNull { it.kind==TestKind.IDLE }
            Metric("Latest standby asleep",idle?.suspendPercent()?.let { num(it)+"%" } ?: "Unavailable")
            Note("Elapsed time minus system uptime estimates suspend time. The screen can be off while the CPU is awake.")
            val values=valid.mapNotNull { it.capacity() }.take(5).sorted()
            if(values.isNotEmpty()) {
                val midpoint=(values[values.lastIndex/2]+values[values.size/2])/2
                Metric("Counter estimate",num(midpoint,0)+" mAh",Mint)
                val consistent=values.size>=3 && values.all { abs(it-midpoint)<=midpoint*.1 }
                Note(if(consistent) "Consistent across ${values.size} tests" else "Low confidence · ${values.size} qualifying tests",if(consistent) Mint else Amber)
            }
            Note("Use charging tests of 10+ minutes gaining at least 20 points. Estimates extrapolate the Android counter. Dual-cell scaling can vary and health remains unverified.")
        }
    }
}

@Composable fun PermissionChanges(view:AuditSnapshot) {
    val prefs=LocalContext.current.getSharedPreferences("privacy_changes",0)
    var raw by remember { mutableStateOf(prefs.getString("baseline",null)) }
    val baseline=remember(raw) { raw?.let { runCatching { JSONObject(it) }.getOrNull() } }
    val current=remember(view) {
        JSONObject().apply {
            view.rows.filter { it.complete && it.unknown.isEmpty() }.forEach { row ->
                put(row.pkg,JSONObject().put("update",view.updates[row.pkg]).put("access",row.granted.map { it.label }.sorted().joinToString().ifBlank { "None" }))
            }
        }
    }
    val changes=remember(view,baseline) {
        val old=baseline?.optJSONObject("apps")
        if(old==null) emptyList() else buildList {
            for(pkg in (old.keys().asSequence().toSet()+current.keys().asSequence().toSet()).sorted()) {
                val a=old.optJSONObject(pkg)
                val b=current.optJSONObject(pkg)
                when {
                    b==null -> add("$pkg · no longer visible or incomplete")
                    a==null -> add("$pkg · newly visible · "+b.optString("access"))
                    else -> {
                        if(a.optString("access")!=b.optString("access")) add("$pkg · "+a.optString("access")+" → "+b.optString("access"))
                        if(a.has("update") && b.optLong("update")>a.optLong("update")) add("$pkg · updated "+whenLocal(b.optLong("update")))
                    }
                }
            }
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_shield,"Permission changes")
        Note("Compare on opening Permissions. Saves visible package names, last update times and known sensitive grants privately on this phone.")
        if(baseline!=null) {
            Metric("Since "+whenLocal(baseline.optLong("at")),"${changes.size} changes",Sky)
            var limit by remember(view) { mutableIntStateOf(8) }
            changes.take(limit).forEach { Note(it) }
            if(changes.size>limit) Action("Show more") { limit+=20 }
            Action("Erase baseline") { prefs.edit().clear().apply(); raw=null }
        }
        Action(if(baseline==null) "Save baseline" else "Replace with current grants",current.length()>0 && !view.incomplete) {
            raw=JSONObject().put("at",view.at).put("apps",current).toString()
            prefs.edit().putString("baseline",raw).apply()
        }
    }
}

@Composable fun StorageGrowth(files:List<ReviewFile>) {
    val ctx=LocalContext.current
    val prefs=ctx.getSharedPreferences("growth",0)
    var saved by remember { mutableStateOf(prefs.getLong("at",0)) }
    val total=remember(files) { files.sumOf { it.size.coerceAtLeast(0) } }
    UnitCard {
        TitleIcon(R.drawable.ic_storage,"Storage growth")
        Note("Compares indexed shared files only. Access or scan limits may change totals. Only totals and date are saved.")
        if(saved>0) {
            val delta=total-prefs.getLong("total",0)
            Metric("Since "+whenLocal(saved),(if(delta<0) "−" else "+")+Formatter.formatFileSize(ctx,abs(delta)))
            Metric("Change in file count",(files.size-prefs.getInt("count",0)).toString())
            Action("Forget totals") { prefs.edit().clear().apply(); saved=0 }
        }
        Action(if(saved==0L) "Save scan totals" else "Replace saved totals",files.isNotEmpty()) {
            saved=System.currentTimeMillis()
            prefs.edit().putLong("at",saved).putLong("total",total).putInt("count",files.size).apply()
        }
    }
}

@Composable private fun ScreenTime(session:Session) {
    if(android.os.Build.VERSION.SDK_INT<28) return
    val ctx=LocalContext.current.applicationContext
    var result by remember(session) { mutableStateOf("Checking…") }
    LaunchedEffect(session) {
        result=withContext(Dispatchers.IO) {
            runCatching {
                val audit=ActivityAudit(ctx)
                if(!audit.allowed()) return@runCatching "Requires Usage Access"
                val start=session.start.wall
                val end=requireNotNull(session.end).wall
                require(end>start && end-start<=86400000L)
                val cursor=requireNotNull(ctx.getSystemService(UsageStatsManager::class.java)?.queryEvents(start,end))
                val e=UsageEvents.Event()
                var since:Long?=null
                var off=0L
                var count=0
                while(cursor.hasNextEvent()) {
                    require(++count<=100000 && cursor.getNextEvent(e))
                    when(e.eventType) {
                        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> if(since==null) since=e.timeStamp
                        UsageEvents.Event.SCREEN_INTERACTIVE -> {
                            since?.let { off+=e.timeStamp-it }
                            since=null
                        }
                    }
                }
                require(audit.allowed() && off in 1L..(end-start) && since==null)
                duration(end-start-off)+" on · "+duration(off)+" off"
            }.getOrDefault("Insufficient events")
        }
    }
    Note("Latest valid test · $result. Estimates use reported screen transitions for tests up to 24 hours. Missing events can skew totals.")
}
