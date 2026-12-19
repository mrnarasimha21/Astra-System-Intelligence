package com.astra.local.a12

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import com.astra.core.ShieldDns
import com.astra.core.ShieldPolicy
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore

data class ShieldStats(val active:Boolean=false,val starting:Boolean=false,val local:Int=0,
                       val remote:Int=0,val forwarded:Int=0,val errors:Int=0,val message:String="")

/** A split DNS route. Does not receive normal application traffic or install a CA. */
class ShieldService:VpnService() {
    companion object {
        const val START="com.astra.local.a12.START_DNS"
        const val STOP="com.astra.local.a12.STOP_DNS"
        const val PAGE="com.astra.local.a12.SHIELD"
        private const val CHANNEL="dns_filter"
        val stats=MutableStateFlow(ShieldStats())
        fun notifications(ctx:Context):Boolean {
            val m=ctx.getSystemService(NotificationManager::class.java) ?: return false
            m.createNotificationChannel(NotificationChannel(CHANNEL,"DNS filter",NotificationManager.IMPORTANCE_LOW))
            return m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
        }
    }
    private var tun:ParcelFileDescriptor?=null
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var running=false
    private val failures=AtomicInteger()
    private val slots=Semaphore(12)
    private val outputLock=Any()
    private fun notice():Notification {
        val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val view=PendingIntent.getActivity(this,15,Intent(this,MainActivity::class.java).setAction(PAGE),flags)
        val stop=PendingIntent.getService(this,16,Intent(this,ShieldService::class.java).setAction(STOP),flags)
        return Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("Astra · DNS filter").setContentIntent(view).setOngoing(true)
            .setContentText("Local rules and Cloudflare malware filtering")
            .addAction(Notification.Action.Builder(Icon.createWithResource(this,R.drawable.ic_cross),"Stop",stop).build()).build()
    }

    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action!=START) {
            finishFilter("Filter stopped")
            return START_NOT_STICKY
        }
        if(running) return START_NOT_STICKY
        running=true
        stats.value=ShieldStats(starting=true)
        try {
            check(prepare(this)==null && notifications(this))
            val n=notice()
            if(Build.VERSION.SDK_INT>=34) startForeground(7150,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(7150,n)
        } catch(_:Exception) {
            finishFilter("Android did not allow the VPN or its notification.")
            return START_NOT_STICKY
        }
        scope.launch {
            try {
                ThreatStore.load(applicationContext)
                withContext(Dispatchers.IO) {
                    val test=SecurityNetwork.lookup("example.com")
                    check(test.status==0 && test.addresses.isNotEmpty() && !test.sinkhole)
                }
                ensureActive()
                check(prepare(this@ShieldService)==null)
                val config=Builder().setSession("Astra DNS").setMtu(4096)
                    .addAddress("192.0.2.1",32).addRoute(ShieldDns.resolver,32)
                    .addDnsServer(ShieldDns.resolver).allowFamily(OsConstants.AF_INET6)
                    .addDisallowedApplication(packageName).setBlocking(true).setConfigureIntent(
                        PendingIntent.getActivity(this@ShieldService,15,
                            Intent(this@ShieldService,MainActivity::class.java).setAction(PAGE),PendingIntent.FLAG_IMMUTABLE))
                if(Build.VERSION.SDK_INT>=29) config.setMetered(false)
                val file=requireNotNull(config.establish())
                tun=file
                stats.value=ShieldStats(active=true)
                withContext(Dispatchers.IO) { readPackets(file) }
                finishFilter("DNS interface closed")
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { finishFilter("DNS unavailable. Check Internet access and VPN settings. Normal routing restored.") }
        }
        return START_NOT_STICKY
    }
    private suspend fun readPackets(file:ParcelFileDescriptor) {
        val input=FileInputStream(file.fileDescriptor)
        val out=FileOutputStream(file.fileDescriptor)
        val buf=ByteArray(4096)
        val prefs=getSharedPreferences("links",0)
        while(currentCoroutineContext().isActive) {
            val count=input.read(buf)
            if(count<0) break
            val frame=ShieldDns.unpack(buf,count) ?: continue
            if(!slots.tryAcquire()) {
                stats.update { it.copy(errors=it.errors+1) }
                send(out,frame,ShieldDns.error(frame.wire,frame.q,2))
                continue
            }
            scope.launch(Dispatchers.IO) {
                try {
                    val host=frame.q.name
                    val rules=prefs.getStringSet("hosts",emptySet()).orEmpty()
                    val blocked=ShieldPolicy.matches(host,rules) || ThreatStore.index.value.contains(host)
                    val local=host.substringAfterLast('.') in setOf("lan","local","localhost","home","internal","corp","arpa")
                    val answer=when {
                        blocked -> {
                            stats.update { it.copy(local=it.local+1) }
                            ShieldDns.error(frame.wire,frame.q,3)
                        }
                        local -> ShieldDns.error(frame.wire,frame.q,3)
                        else -> {
                            val (data,answers)=SecurityNetwork.resolve(frame.wire,frame.q)
                            ensureActive()
                            failures.set(0)
                            stats.update { it.copy(remote=it.remote+if(answers.sinkhole) 1 else 0,forwarded=it.forwarded+1) }
                            data
                        }
                    }
                    ensureActive()
                    send(out,frame,answer)
                } catch(e:CancellationException) { throw e }
                catch(_:Exception) {
                    ensureActive()
                    stats.update { it.copy(errors=it.errors+1) }
                    runCatching { send(out,frame,ShieldDns.error(frame.wire,frame.q,2)) }
                    if(failures.incrementAndGet()>=4) scope.launch {
                        finishFilter("Repeated resolver errors. Filter stopped and normal DNS restored.")
                    }
                } finally { slots.release() }
            }
        }
    }
    private fun send(out:FileOutputStream,frame:ShieldDns.Datagram,bytes:ByteArray) {
        val response=ShieldDns.reply(frame,bytes)
        synchronized(outputLock) { out.write(response) }
    }
    private fun finishFilter(reason:String) {
        running=false
        stats.update { it.copy(active=false,starting=false,message=reason) }
        scope.coroutineContext.cancelChildren()
        runCatching { tun?.close() }
        tun=null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onRevoke() { scope.launch { finishFilter("VPN permission withdrawn") } }
    override fun onDestroy() {
        scope.cancel()
        runCatching { tun?.close() }
        stats.update { it.copy(active=false,starting=false) }
        super.onDestroy()
    }
}
