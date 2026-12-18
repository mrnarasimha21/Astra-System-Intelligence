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

data class AuditSnapshot(val rows:List<AuditRow>, val missed:Int, val at:Long)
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
    fun scan():AuditSnapshot {
        val sensitive=mutableMapOf(permission.CAMERA to Access.CAMERA, permission.RECORD_AUDIO to Access.MIC,
            permission.ACCESS_COARSE_LOCATION to Access.LOCATION,
            permission.ACCESS_FINE_LOCATION to Access.LOCATION)
        if(Build.VERSION.SDK_INT >= 29) sensitive[permission.ACCESS_BACKGROUND_LOCATION]=Access.BACKGROUND
        var missed=0
        val visible=pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
        val rows=visible.distinctBy { it.activityInfo.packageName }.mapNotNull { item ->
            runCatching {
                val pkg=item.activityInfo.packageName
                val names=pm.getPackageInfo(pkg,PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
                val entries=names.mapNotNull { p -> sensitive[p]?.let { p to it } }
                val granted=entries.filter { pm.checkPermission(it.first,pkg)==PackageManager.PERMISSION_GRANTED }
                AuditRow(pkg,item.activityInfo.applicationInfo.loadLabel(pm).toString().take(90),
                    granted.map { it.second }.toSet(), entries.map { it.second }.toSet())
            }.getOrElse { missed++; null }
        }.sortedWith(compareByDescending<AuditRow> { it.granted.size }.thenBy { it.label.lowercase() })
        return AuditSnapshot(rows,missed,System.currentTimeMillis())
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
