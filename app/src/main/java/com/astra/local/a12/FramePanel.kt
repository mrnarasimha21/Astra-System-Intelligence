package com.astra.local.a12

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.astra.core.*
import kotlinx.coroutines.isActive
import kotlin.math.*

private tailrec fun findActivity(ctx:android.content.Context):Activity? = when(ctx) {
    is Activity -> ctx
    is android.content.ContextWrapper -> findActivity(ctx.baseContext)
    else -> null
}

@Composable fun FramePanel(vm:MainViewModel,hz:Float?,testing:Boolean,rendering:Boolean,change:(Boolean)->Unit) {
    val window=findActivity(LocalView.current.context)?.window
    val last=vm.frames.live()
    val current=vm.hardware.live()
    val hot=current?.hot==true
    var progress by remember { mutableFloatStateOf(0f) }
    var live by remember { mutableStateOf<FrameReport?>(null) }
    var error by remember { mutableStateOf("") }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { change(false) }
    LaunchedEffect(testing,hot,hz) {
        if(!testing) return@LaunchedEffect
        if(hot || hz==null) { change(false); return@LaunchedEffect }
        val metrics=ArrayList<FrameSample>()
        val intervals=ArrayList<Long>()
        var dropped=0
        val listener=Window.OnFrameMetricsAvailableListener { _,m,count ->
            // Copy scalar values immediately. Android reuses the FrameMetrics instance.
            dropped+=count
            if(m.getMetric(FrameMetrics.FIRST_DRAW_FRAME)==0L) {
                val gpu=if(Build.VERSION.SDK_INT>=31) m.getMetric(FrameMetrics.GPU_DURATION) else -1L
                val limit=if(Build.VERSION.SDK_INT>=31) m.getMetric(FrameMetrics.DEADLINE) else -1L
                metrics.add(FrameSample(m.getMetric(FrameMetrics.TOTAL_DURATION),gpu,limit))
            }
        }
        val observing=window!=null && runCatching {
            window.addOnFrameMetricsAvailableListener(listener,Handler(Looper.getMainLooper()))
        }.isSuccess
        live=null
        progress=0f
        try {
            val start=withFrameNanos { it }
            var before=start
            var tick=start
            while(isActive && progress<1f) {
                val next=withFrameNanos { it }
                if(next-before>1_000_000_000L) { error="Animation interrupted. Keep Astra in view and try again."; return@LaunchedEffect }
                intervals.add(next-before)
                before=next
                progress=((next-start)/8_000_000_000.0).toFloat().coerceIn(0f,1f)
                if(next-tick>=250_000_000L) {
                    live=summarize(metrics,dropped,System.currentTimeMillis())
                    tick=next
                }
            }
            FrameRun.from(intervals,hz)?.let { vm.runs.value=(listOf(it)+vm.runs.value).take(2) }
            val result=summarize(metrics,dropped,System.currentTimeMillis())
            vm.frames.value=result
            if(result.frames==null) error="Too few Android frame timings. Try the offscreen render test below."
        } finally {
            if(observing) runCatching { window?.removeOnFrameMetricsAvailableListener(listener) }
            change(false)
        }
    }
    val data=if(testing) live else last
    val gpu=data?.gpu
    val metric=gpu ?: data?.frames
    val hue=if(gpu!=null) Mint else Sky
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(
        Brush.linearGradient(listOf(Color(0xff252C50),Panel))).padding(18.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Eyebrow(if(data==null) "Astra graphics" else if(gpu!=null) "Astra GPU time" else "Astra frame time",hue)
            Spacer(Modifier.weight(1f))
            Text(hz?.let { "${num(it,0)} Hz" } ?: "—",color=Muted,fontSize=13.sp)
        }
        Text(vm.renderer.live() ?: "Detecting renderer…",fontWeight=FontWeight.SemiBold,fontSize=20.sp,lineHeight=25.sp)
        if(metric!=null) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Column {
                    Text("${num(metric.median,2)} ms",fontSize=28.sp,fontWeight=FontWeight.Bold,color=hue)
                    Note("Median")
                }
                Column {
                    Text("${num(metric.p95,2)} ms",fontSize=22.sp,fontWeight=FontWeight.SemiBold)
                    Note("95th percentile")
                }
            }
        }
        if(testing || !data?.chart.isNullOrEmpty()) {
            val bars=data?.chart.orEmpty()
            Canvas(Modifier.fillMaxWidth().height(88.dp).background(Ink,RoundedCornerShape(15.dp)).padding(10.dp)) {
                val step=size.width/64f
                val high=bars.maxOrNull()?.coerceAtLeast(.01f) ?: 1f
                for(i in 1..3) drawLine(Line,Offset(0f,size.height*i/4),Offset(size.width,size.height*i/4))
                bars.forEachIndexed { i,v ->
                    val x=(i+.5f)*step
                    drawLine(hue,Offset(x,size.height),Offset(x,size.height*(1-v/high)),step*.68f,StrokeCap.Round)
                }
                if(testing) {
                    val x=size.width*progress
                    drawLine(White,Offset(x,0f),Offset(x,size.height),1.dp.toPx())
                }
            }
        }
        if(data==null && !testing) Note("Measure eight seconds of rendering in Astra. No Shizuku connection needed.")
        if(data!=null && metric!=null) {
            Note("${metric.count} samples · last ${data.chart.size} shown · ${data.dropped} missing callbacks")
            if(data.deadlines>0) Metric("Over budget","${data.missed} of ${data.deadlines} frames",Sky)
            if(gpu!=null) Metric("Full frame median",data.frames?.let { "${num(it.median,2)} ms" } ?: "—")
            if(gpu==null && !testing) Note("Android did not report reliable GPU durations. The chart shows total frame time.",Amber)
            if(!testing) Note("${whenLocal(data.at)} · These timings cover Astra’s window only.")
        }
        if(hot) Note("Let the phone cool before testing.",Amber)
        if(error.isNotBlank()) Note(error,Amber)
        Action(if(testing) "Stop · ${(progress*100).toInt()}%" else "Measure frame times",testing || (!hot && current!=null && hz!=null && !rendering),true) {
            error=""
            change(!testing)
        }
    }
    val runs=vm.runs.live()
    if(runs.isNotEmpty() && !testing) UnitCard {
        TitleIcon(R.drawable.ic_pulse,"Frame pacing",Sky)
        runs.forEachIndexed { index,run ->
            Metric(if(index==0) "Latest" else "Previous","${num(run.medianMs)} ms median")
            Metric("Long intervals","${run.slow} / ${run.samples} · ${num(run.latePercent)}%",Sky)
        }
        Note("Long gaps between animation callbacks exceed 1.5 refresh periods. These figures describe Astra’s own animation.")
    }
}
