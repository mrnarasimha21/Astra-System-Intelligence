package com.astra.local.a12

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.astra.core.clockMHz
import kotlinx.coroutines.*
import java.io.File

internal fun readClocks(count:Int)=List(count) { index ->
    runCatching {
        val path="/sys/devices/system/cpu/cpu$index/cpufreq/scaling_cur_freq"
        clockMHz(File(path).bufferedReader().use { it.readLine() })
    }.getOrNull()
}

@Composable fun CoreClocks(testing:Boolean) {
    var active by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(emptyList<List<Int?>>()) }
    val cores=remember { Runtime.getRuntime().availableProcessors().coerceIn(1,32) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { active=false }
    LaunchedEffect(active,testing) {
        if(testing) active=false
        if(!active) return@LaunchedEffect
        history=emptyList()
        repeat(30) {
            val next=withContext(Dispatchers.IO) { readClocks(cores) }
            history=history+listOf(next)
            if(next.all { it==null }) { active=false; return@LaunchedEffect }
            delay(2000)
        }
        active=false
    }
    UnitCard {
        TitleIcon(R.drawable.ic_pulse,"CPU clock history",Lime)
        Note("Sample reported CPU frequencies every 2 seconds for up to a minute. Cores can share a clock. Sampling stops when you leave Perf or start a graphics test.")
        val peak=history.flatten().filterNotNull().maxOrNull()
        if(peak!=null) {
            Metric("Highest observed","$peak MHz",Mint)
            val last=history.last()
            last.forEachIndexed { index,current ->
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Note("CPU $index")
                    Canvas(Modifier.weight(1f).height(18.dp)) {
                        val step=size.width/30f
                        drawLine(Line,Offset(0f,size.height),Offset(size.width,size.height),1.dp.toPx())
                        history.forEachIndexed point@{ i,values ->
                            val mhz=values[index] ?: return@point
                            val x=(i+0.5f)*step
                            drawLine(if(index%2==0) Mint else Sky,Offset(x,size.height),
                                Offset(x,size.height*(1f-mhz.toFloat()/peak)),step*0.65f)
                        }
                    }
                    Box(Modifier.width(85.dp)) { Note(current?.let { "$it MHz" } ?: "No data",Sky) }
                }
            }
            Note("${history.size} / 30 samples · scaling_cur_freq · gaps indicate unavailable readings")
        } else if(history.isNotEmpty()) Note("Android did not expose the per-core clock files. CPU snapshots remain separate.",Amber)
        Action(if(active) "Stop sampling" else "Sample CPU clocks",!testing) { active=!active }
    }
}
