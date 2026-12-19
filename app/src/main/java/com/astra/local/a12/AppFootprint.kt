package com.astra.local.a12

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.*

private data class Traffic(val down:Long,val up:Long)
private data class Footprint(val wifi:Traffic?,val mobile:Traffic?,val code:Long?,val data:Long?,val cache:Long?,val shared:Boolean)

@Suppress("DEPRECATION")
private fun footprint(ctx:Context,pkg:String,days:Int):Footprint {
    val audit=ActivityAudit(ctx)
    check(audit.allowed())
    val pm=ctx.packageManager
    val app=pm.getApplicationInfo(pkg,0)
    val shared=(pm.getPackagesForUid(app.uid)?.size ?: 0)>1
    val stats=runCatching {
        ctx.getSystemService(StorageStatsManager::class.java)?.queryStatsForPackage(app.storageUuid,pkg,Process.myUserHandle())
    }.getOrNull()
    val end=System.currentTimeMillis()
    val ns=ctx.getSystemService(NetworkStatsManager::class.java)
    fun read(type:Int)=runCatching {
        val report=requireNotNull(ns?.querySummary(type,null,end-days*86_400_000L,end))
        try {
            val row=NetworkStats.Bucket()
            var up=0L
            var down=0L
            var seen=false
            while(report.hasNextBucket() && report.getNextBucket(row)) {
                if(row.uid!=app.uid) continue
                seen=true
                up+=row.txBytes
                down+=row.rxBytes
            }
            if(seen) Traffic(down,up) else null
        } finally { report.close() }
    }.getOrNull()
    val wifi=read(ConnectivityManager.TYPE_WIFI)
    val mobile=read(ConnectivityManager.TYPE_MOBILE)
    check(audit.allowed())
    return Footprint(wifi,mobile,stats?.appBytes,stats?.dataBytes,stats?.cacheBytes,shared)
}

@Composable internal fun AppFootprint(d:Desk,pkg:String) {
    val ctx=LocalContext.current.applicationContext
    var requested by remember { mutableIntStateOf(0) }
    var days by remember { mutableIntStateOf(1) }
    var result by remember { mutableStateOf<Footprint?>(null) }
    var loading by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { requested=0; result=null; denied=false }
    LaunchedEffect(requested) {
        if(requested==0) return@LaunchedEffect
        loading=true
        result=null
        try {
            result=withContext(Dispatchers.IO) { footprint(ctx,pkg,days) }
            denied=false
        } catch(e:CancellationException) { throw e }
        catch(_:Exception) { denied=true }
        finally { loading=false }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_storage,"Storage & network",Aqua)
        Note("Optional Usage Access lets Android return approximate byte totals. Reports stay on this page.")
        if(!loading) Options(listOf("24 hours","7 days","30 days"),listOf(1,7,30).indexOf(days)) {
            days=listOf(1,7,30)[it]
            result=null
        }
        Action(if(loading) "Reading…" else "Read app usage",!loading) { requested++ }
        if(denied) {
            Note("Usage Access is off or the app is unavailable.",Amber)
            Action("Open Usage Access") { d.open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        }
        result?.let { report ->
            fun bytes(n:Long?)=n?.let { Formatter.formatFileSize(ctx,it) } ?: "No reading"
            Metric("App size now",bytes(report.code))
            Metric("Data including cache",bytes(report.data))
            Metric("Cache",bytes(report.cache))
            for((name,v) in listOf("Wi-Fi" to report.wifi,"Mobile" to report.mobile)) {
                Metric(name,if(v==null) "No reading" else "↓ ${bytes(v.down)}  ↑ ${bytes(v.up)}",Sky)
            }
            if(report.shared) Note("Several apps share this UID. Network totals can include all of them.",Amber)
            Note("Android groups traffic by UID and time buckets. Mobile can include both SIMs. Gaps are possible.")
        }
    }
}
