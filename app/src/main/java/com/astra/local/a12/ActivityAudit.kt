package com.astra.local.a12

import android.Manifest.permission
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.astra.core.*

data class AuditSnapshot(val rows:List<AuditRow>, val missed:Int, val at:Long,val incomplete:Boolean,val updates:Map<String,Long> = emptyMap())
data class RecentActivity(val events:List<ObservedEvent>,val at:Long)

class ActivityAudit(private val context:Context) {
    private val pm=context.packageManager
    private val ops=context.getSystemService(AppOpsManager::class.java)
    private val usage=context.getSystemService(UsageStatsManager::class.java)

    @Suppress("DEPRECATION")
    fun allowed() = runCatching {
        val op=AppOpsManager.OPSTR_GET_USAGE_STATS
        val uid=Process.myUid()
        val pkg=context.packageName
        val mode=if(Build.VERSION.SDK_INT>=29) ops?.unsafeCheckOpNoThrow(op,uid,pkg)
            else ops?.checkOpNoThrow(op,uid,pkg)
        mode==AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    fun scan(previous:List<InstalledApp>):AuditSnapshot {
        val sensitive=linkedMapOf(permission.CAMERA to Access.CAMERA, permission.RECORD_AUDIO to Access.MIC,
            permission.ACCESS_COARSE_LOCATION to Access.LOCATION,permission.ACCESS_FINE_LOCATION to Access.LOCATION)
        if(Build.VERSION.SDK_INT>=29) sensitive[permission.ACCESS_BACKGROUND_LOCATION]=Access.BACKGROUND
        val labels=linkedMapOf<String,String>()
        var incomplete=false
        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching { pm.queryIntentActivities(intent,0) }.onFailure { incomplete=true }.getOrNull().orEmpty().forEach {
            val pkg=it.activityInfo?.packageName ?: return@forEach
            labels[pkg]=runCatching { it.loadLabel(pm).toString().take(90) }.getOrDefault(pkg)
        }
        if(labels.isEmpty()) {
            incomplete=true
            previous.forEach { labels[it.pkg]=it.label }
        }
        // Package visibility still applies. Keep launchable apps even on partial inventory failures.
        val packages=runCatching { pm.getInstalledPackages(PackageManager.GET_PERMISSIONS).associateBy { it.packageName } }
            .onFailure { incomplete=true }.getOrNull().orEmpty()
        packages.forEach { (pkg,info) ->
            if(pkg !in labels) labels[pkg]=runCatching { info.applicationInfo?.loadLabel(pm)?.toString()?.take(90) }.getOrNull() ?: pkg
        }
        var missed=0
        val rows=labels.map { (pkg,label) ->
            val info=packages[pkg] ?: runCatching { pm.getPackageInfo(pkg,PackageManager.GET_PERMISSIONS) }.getOrNull()
            val requests=info?.requestedPermissions.orEmpty()
            val granted=mutableSetOf<Access>()
            val requested=mutableSetOf<Access>()
            val unknown=mutableSetOf<Access>()
            sensitive.forEach { (perm,kind) ->
                val index=requests.indexOf(perm)
                if(index>=0) requested.add(kind)
                val flag=if(index<0) null else info?.requestedPermissionsFlags?.getOrNull(index)?.let {
                    it and android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
                }
                if(index>=0 || info==null || requests.isEmpty()) {
                    val checked=runCatching { pm.checkPermission(perm,pkg)==PackageManager.PERMISSION_GRANTED }.getOrNull()
                    when(grantStatus(flag,checked)) {
                        true -> granted.add(kind)
                        null -> unknown.add(kind)
                        false -> Unit
                    }
                }
            }
            unknown.removeAll(granted)
            if(info==null || unknown.isNotEmpty()) missed++
            AuditRow(pkg,label,granted,requested,unknown,info!=null)
        }.sortedWith(compareByDescending<AuditRow> { it.granted.size }.thenByDescending { it.requested.size }.thenBy { it.label.lowercase() })
        return AuditSnapshot(rows,missed,System.currentTimeMillis(),incomplete,packages.mapValues { it.value.lastUpdateTime })
    }

    @Suppress("DEPRECATION")
    fun read():RecentActivity {
        check(allowed())
        val end=System.currentTimeMillis()
        val start=end-86_400_000L
        val buffer=ActivityHistory(start,end)
        val cursor=requireNotNull(usage?.queryEvents(start,end))
        val e=UsageEvents.Event()
        while(cursor.hasNextEvent() && cursor.getNextEvent(e)) {
            val kind=when(e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> ActivityKind.RESUMED
                UsageEvents.Event.FOREGROUND_SERVICE_START -> ActivityKind.STARTED
                UsageEvents.Event.FOREGROUND_SERVICE_STOP -> ActivityKind.STOPPED
                else -> continue
            }
            buffer.record(e.packageName,e.timeStamp,kind)
        }
        check(allowed())
        return RecentActivity(buffer.recent(),end)
    }
}
