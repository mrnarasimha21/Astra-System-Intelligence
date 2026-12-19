package com.astra.local.a12

import android.app.*
import android.app.job.*
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs
import com.astra.core.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal data class HealthLog(val rows:List<Checkpoint>,val baseline:Checkpoint?,val limits:Limits,val minutes:Int,val notify:Boolean)

internal object HealthJournal {
    const val ID=1621
    const val CHANNEL="astra_health"
    private fun prefs(ctx:Context)=ctx.getSharedPreferences("health_journal",0)
    fun sample(h:HardwareState):Checkpoint {
        val storage=runCatching { StatFs(Environment.getDataDirectory().path).let { (it.availableBytes*100/it.totalBytes).toInt() } }.getOrNull()
        return Checkpoint(h.at,h.percent,h.powerSource?.let { it!="Unplugged" },h.temp?.toDouble()?.takeIf { it in -50.0..120.0 },
            h.thermal,if(h.total>0) (100*h.available/h.total).toInt().coerceIn(0,100) else null,storage,h.saver)
    }
    private fun encoded(p:Checkpoint)=JSONObject().put("at",p.at).put("level",p.battery).put("plug",p.charging)
        .put("temp",p.temp).put("heat",p.thermal).put("ram",p.memory).put("disk",p.disk).put("saver",p.saver)
    private fun decode(j:JSONObject):Checkpoint {
        fun number(k:String)=(j.opt(k) as? Number)?.toInt()
        return Checkpoint(j.getLong("at"),number("level"),j.opt("plug") as? Boolean,(j.opt("temp") as? Number)?.toDouble(),
            number("heat"),number("ram"),number("disk"),j.getBoolean("saver"))
    }
    @Synchronized fun read(ctx:Context):HealthLog {
        val p=prefs(ctx)
        val array=runCatching { JSONArray(p.getString("rows","[]")) }.getOrElse { JSONArray() }
        val rows=(0 until minOf(192,array.length())).mapNotNull { runCatching { decode(array.getJSONObject(it)) }.getOrNull() }
        val baseline=runCatching { decode(JSONObject(p.getString("baseline","{}")!!)) }.getOrNull()
        val limits=runCatching { Limits.parse(p.getString("limits","")!!) }.getOrElse { Limits() }
        return HealthLog(rows,baseline,limits,p.getInt("minutes",0),p.getBoolean("notify",false))
    }
    @Synchronized fun add(ctx:Context,h:HardwareState,baseline:Boolean=false,scheduled:Boolean=false):HealthLog {
        val previous=read(ctx)
        if(scheduled && previous.minutes==0) return previous
        val point=sample(h)
        val rows=(previous.rows.filter { it.at!=point.at }+point).takeLast(192)
        val edit=prefs(ctx).edit().putString("rows",JSONArray().apply { rows.forEach { put(encoded(it)) } }.toString())
        if(baseline) edit.putString("baseline",encoded(point).toString())
        check(edit.commit())
        return read(ctx)
    }
    @Synchronized fun configure(ctx:Context,minutes:Int,limits:Limits,notify:Boolean) {
        require(minutes in listOf(0,30,60,360))
        val scheduler=requireNotNull(ctx.getSystemService(JobScheduler::class.java))
        if(minutes==0) scheduler.cancel(ID)
        else {
            val component=android.content.ComponentName(ctx,HealthJob::class.java)
            val job=JobInfo.Builder(ID,component).setPeriodic(minutes*60000L).build()
            check(scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS)
        }
        val ok=prefs(ctx).edit().putInt("minutes",minutes).putString("limits",limits.pack()).putBoolean("notify",notify && minutes!=0).commit()
        if(!ok) scheduler.cancel(ID)
        check(ok)
        if(!notify || minutes==0) ctx.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }
    @Synchronized fun clear(ctx:Context) {
        configure(ctx,0,Limits(),false)
        check(prefs(ctx).edit().clear().commit())
    }
    fun active(ctx:Context)=ctx.getSystemService(JobScheduler::class.java)?.getPendingJob(ID)!=null
    @Synchronized fun alert(ctx:Context,log:HealthLog) {
        val now=log.rows.lastOrNull() ?: return
        if(!log.notify || !prefs(ctx).getBoolean("notify",false)) return
        val alerts=log.limits.check(now)+HealthRules.anomalies(now,log.rows)
        val manager=ctx.getSystemService(NotificationManager::class.java) ?: return
        if(alerts.isEmpty()) { manager.cancel(ID); return }
        if(!manager.areNotificationsEnabled()) return
        if(android.os.Build.VERSION.SDK_INT>=33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL,"Device checks",NotificationManager.IMPORTANCE_LOW))
        val intent=PendingIntent.getActivity(ctx,ID,Intent(ctx,MainActivity::class.java).setAction("com.astra.local.a12.HEALTH"),PendingIntent.FLAG_IMMUTABLE)
        val notification=Notification.Builder(ctx,CHANNEL).setSmallIcon(R.drawable.ic_pulse).setContentTitle("Astra · Device check")
            .setContentText(alerts.first()).setContentIntent(intent).setAutoCancel(true).setOnlyAlertOnce(true).build()
        manager.notify(ID,notification)
    }
}

class HealthJob:JobService() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private var job:Job?=null
    override fun onStartJob(params:JobParameters):Boolean {
        job=scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val hardware=HardwareMonitor(applicationContext).read()
                    val log=HealthJournal.add(applicationContext,hardware,scheduled=true)
                    HealthJournal.alert(applicationContext,log)
                }
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { /* A later periodic run can retry without waking the phone now. */ }
            jobFinished(params,false)
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean { job?.cancel(); return false }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
