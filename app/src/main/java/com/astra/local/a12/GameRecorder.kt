package com.astra.local.a12

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

// Scalar readings only. App names are supplied by the user through the launcher picker.
data class GamePoint(val ms:Long,val level:Int?,val temp:Float?,val thermal:Int?,val freeMiB:Long,
                     val plugged:Boolean?,val lowest:Int?,val highest:Int?) {
    fun json()=JSONObject().put("ms",ms).put("level",level).put("temp",temp?.toDouble())
        .put("thermal",thermal).put("ram",freeMiB).put("plug",plugged).put("lo",lowest).put("hi",highest)
    companion object {
        private fun JSONObject.number(key:String)=(opt(key) as? Number)?.toInt()
        fun decode(j:JSONObject)=GamePoint(j.getLong("ms"),j.number("level"),(j.opt("temp") as? Number)?.toFloat(),
            j.number("thermal"),j.getLong("ram"),j.opt("plug") as? Boolean,j.number("lo"),j.number("hi"))
    }
}
data class GameRun(val start:Long,val pkg:String,val points:List<GamePoint>,val end:String="Interrupted") {
    val elapsed get()=points.lastOrNull()?.ms ?: 0L
    val delta:Int? get() {
        val a=points.firstOrNull()?.level ?: return null
        val b=points.lastOrNull()?.level ?: return null
        return if(points.size<2) null else b-a
    }
    val hasGap get()=points.zipWithNext().any { (a,b) -> b.ms-a.ms>30000 }
    val hourly:Double? get() {
        val change=delta ?: return null
        if(change>0 || elapsed<600000 || hasGap || points.any { it.plugged!=false }) return null
        return -change*3600000.0/elapsed
    }
    fun encode()=JSONObject().put("at",start).put("pkg",pkg).put("end",end)
        .put("samples",JSONArray().apply { points.forEach { put(it.json()) } }).toString()
    companion object {
        fun decode(raw:String):GameRun {
            val json=JSONObject(raw)
            val samples=json.getJSONArray("samples")
            require(samples.length() in 1..500)
            val data=List(samples.length()) { GamePoint.decode(samples.getJSONObject(it)) }
            require(data.zipWithNext().all { (a,b) -> b.ms>=a.ms })
            return GameRun(json.getLong("at"),json.getString("pkg"),data,json.getString("end"))
        }
    }
}

object GameJournal {
    val live=MutableStateFlow<GameRun?>(null)
    val history=MutableStateFlow<List<GameRun>>(emptyList())
    val error=MutableStateFlow("")
    private fun prefs(ctx:Context)=ctx.getSharedPreferences("play_sessions",Context.MODE_PRIVATE)

    @Synchronized fun load(ctx:Context) {
        history.value=prefs(ctx).all.values.mapNotNull { raw ->
            runCatching { GameRun.decode(raw as String) }.getOrNull()
        }.sortedByDescending { it.start }.take(10)
    }
    @Synchronized fun save(ctx:Context,run:GameRun) {
        val file=prefs(ctx)
        val key=run.start.toString()
        val edit=file.edit().putString(key,run.encode())
        (file.all.keys-key).sortedDescending().drop(9).forEach { edit.remove(it) }
        if(!edit.commit()) error.value="Could not save this session."
        load(ctx)
    }
    @Synchronized fun clear(ctx:Context) {
        if(live.value!=null) return
        if(!prefs(ctx).edit().clear().commit()) error.value="Could not clear sessions."
        load(ctx)
    }
}

class GameRecorder:Service() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val finish=CompletableDeferred<Unit>()
    private var started=false
    override fun onBind(intent:Intent?)=null
    private fun notice():Notification {
        val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),flags)
        val stop=PendingIntent.getService(this,1,Intent(this,GameRecorder::class.java).setAction(STOP),flags)
        return Notification.Builder(this,CHANNEL)
            .setSmallIcon(R.drawable.ic_game).setOngoing(true).setOnlyAlertOnce(true)
            .setContentTitle("Astra · Gaming session")
            .setContentText("Sampling every 15 seconds · stops after 2 hours")
            .setContentIntent(open).setUsesChronometer(true)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,R.drawable.ic_cross),
                "Stop & save",stop).build()).build()
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action==STOP) {
            finish.complete(Unit)
            if(!started) stopSelf()
            return START_NOT_STICKY
        }
        if(started) return START_NOT_STICKY
        val pkg=intent?.getStringExtra("package").orEmpty()
        if(intent?.action!=START || (pkg.isNotBlank() && !CommandPolicy.pkg(pkg))) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            check(canNotify(this))
            if(Build.VERSION.SDK_INT>=34) startForeground(7105,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(7105,notice())
        } catch(_:Exception) {
            GameJournal.error.value="Could not show a recording notification. Check Astra’s notification settings."
            stopSelf()
            return START_NOT_STICKY
        }
        started=true
        val start=System.currentTimeMillis()
        val origin=SystemClock.elapsedRealtime()
        GameJournal.live.value=GameRun(start,pkg,emptyList())
        scope.launch {
            try {
                val monitor=HardwareMonitor(this@GameRecorder)
                val data=ArrayList<GamePoint>()
                while(isActive) {
                    val h=monitor.read()
                    val clocks=readClocks(Runtime.getRuntime().availableProcessors().coerceIn(1,32)).filterNotNull()
                    data+=GamePoint(h.elapsed-origin,h.percent,h.temp,h.thermal,h.available/1048576,
                        h.powerSource?.let { it!="Unplugged" },clocks.minOrNull(),clocks.maxOrNull())
                    val reason=when {
                        finish.isCompleted -> "Saved"
                        h.elapsed-origin>=7200000L || data.size>=482 -> "Time limit"
                        !canNotify(this@GameRecorder) -> "Notifications off"
                        else -> ""
                    }
                    val run=GameRun(start,pkg,data.toList(),reason.ifEmpty { "Interrupted" })
                    GameJournal.live.value=run
                    if(reason.isNotEmpty() || data.size%4==1) GameJournal.save(this@GameRecorder,run)
                    if(reason.isNotEmpty()) break
                    withTimeoutOrNull(15000L) { finish.await() }
                }
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { GameJournal.error.value="Recording interrupted. Check the most recent saved samples." }
            finally { stopSelf() }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        scope.cancel()
        GameJournal.live.value=null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    companion object {
        const val START="com.astra.local.a12.RECORD"
        const val STOP="com.astra.local.a12.FINISH"
        private const val CHANNEL="game_session"
        fun canNotify(ctx:Context):Boolean {
            val manager=ctx.getSystemService(NotificationManager::class.java) ?: return false
            manager.createNotificationChannel(NotificationChannel(CHANNEL,"Gaming sessions",NotificationManager.IMPORTANCE_LOW))
            return manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
        }
    }
}
