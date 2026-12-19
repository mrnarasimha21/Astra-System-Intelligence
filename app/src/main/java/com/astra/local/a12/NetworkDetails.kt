package com.astra.local.a12

import android.net.TrafficStats
import android.os.SystemClock
import android.text.format.Formatter
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.astra.core.ShieldPolicy
import kotlinx.coroutines.*
import java.util.Date
import java.text.DateFormat
import java.time.Instant
import org.json.JSONObject

internal fun registrationZone(name:String):String? {
    if(!ShieldPolicy.publicName(name) || name.substringAfterLast('.') !in setOf("com","net")) return null
    return name.split('.').takeLast(2).joinToString(".")
}

internal fun registrationDate(data:String,zone:String):Long? {
    val record=JSONObject(data)
    require(record.getString("ldhName").equals(zone,true))
    val history=record.getJSONArray("events")
    for(i in 0 until history.length()) {
        val event=history.getJSONObject(i)
        if(event.optString("eventAction")=="registration")
            return Instant.parse(event.getString("eventDate")).toEpochMilli().takeIf { it in 1L..System.currentTimeMillis() }
    }
    return null
}

@Composable internal fun RegistryPanel(host:String) {
    val zone=registrationZone(host) ?: return
    var date by remember(zone) { mutableStateOf<Long?>(null) }
    var asked by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    UnitCard {
        TitleIcon(R.drawable.ic_history,"Domain registration",Iris)
        Note("Registry record for $zone. A subdomain or its owner can be much newer.")
        date?.let {
            Metric("Registered",DateFormat.getDateInstance().format(Date(it)))
            val days=(System.currentTimeMillis()-it)/86400000L
            Metric("Age","$days days",if(days<30) Amber else White)
            Note("Registration age alone cannot establish who runs the site.")
        } ?: if(asked && !loading) Note("Registry unavailable or no registration date returned.",Amber) else Unit
        Action(if(loading) "Checking…" else "Look up registration",!loading) { confirm=true }
    }
    if(confirm) Confirm("Ask the registry?","Verisign receives $zone and your IP address. Astra will not contact the website.","Look up",true,{confirm=false}) {
        scope.launch {
            loading=true
            asked=true
            try {
                date=withContext(Dispatchers.IO) { SecurityNetwork.registration(zone) }
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { date=null }
            finally { loading=false }
        }
    }
}

private data class Counters(val time:Long,val rx:Long,val tx:Long)
private fun counters()=Counters(SystemClock.elapsedRealtime(),TrafficStats.getTotalRxBytes(),TrafficStats.getTotalTxBytes())

@Composable internal fun TrafficPanel() {
    val ctx=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var samples by remember { mutableStateOf(emptyList<Pair<Long,Long>>()) }
    var unavailable by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            samples=emptyList()
            var old=counters()
            while(isActive) {
                delay(2000)
                val next=counters()
                val dt=next.time-old.time
                unavailable=old.rx<0 || old.tx<0 || old.rx>next.rx || old.tx>next.tx || dt<=0
                if(!unavailable) samples=(samples+((next.rx-old.rx)*1000/dt to (next.tx-old.tx)*1000/dt)).takeLast(30)
                else samples=emptyList()
                old=next
            }
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_pulse,"Network activity",Mint)
        val last=samples.lastOrNull()
        if(last==null) Note(if(unavailable) "Counters unavailable" else "Taking a two-second sample…")
        else {
            Metric("Download",Formatter.formatShortFileSize(ctx,last.first)+"/s",Mint)
            Metric("Upload",Formatter.formatShortFileSize(ctx,last.second)+"/s",Sky)
            if(samples.size>1) {
                Note("Combined transfer · latest ${samples.size} samples")
                Trend(samples.map { (it.first+it.second)/1024.0 },Mint," KiB/s",floor=0f,
                    ceiling=maxOf(1f,samples.maxOf { it.first+it.second }/1024f))
            }
        }
        Note("Android device counters across interfaces. VPN overhead may be included. No speed test or traffic upload.")
    }
}
