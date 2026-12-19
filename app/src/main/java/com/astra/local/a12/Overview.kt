package com.astra.local.a12

import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

@Composable fun Overview(d:Desk,h:HardwareState?,profile:String) {
    val disk=space()
    val ctx=LocalContext.current
    val gpu=d.vm.graphics.live()
    LaunchedEffect(Unit) { d.vm.detectGpu() }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Eyebrow("${if(DeviceGate.compatible) "Realme 7 Pro" else Build.MODEL}   /   Android ${Build.VERSION.RELEASE}",Sky)
            Heading(if(profile=="Device overview") "Overview" else profile)
        }
        Glyph(R.drawable.ic_overview,Muted,24)
    }
    val battery=h?.percent
    val color=if((battery ?: 100)<20) Amber else Mint
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(29.dp)).background(
        Brush.linearGradient(listOf(Color(0xff18504F),Color(0xff132e40),Color(0xff332c5c))))
        .clickable { d.nav(Tab.BATTERY) }) {
        Canvas(Modifier.matchParentSize()) {
            val center=Offset(size.width*.94f,size.height*.2f)
            for(i in 1..10) drawCircle(Sky.copy(.065f),size.width*(.12f+i*.048f),center,style=Stroke(1.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=19.dp,vertical=20.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Eyebrow("Battery",color)
                Text(pct(battery),fontWeight=FontWeight.SemiBold,fontSize=45.sp,lineHeight=50.sp,letterSpacing=(-2).sp)
                Text(h?.charging ?: "Checking…",color=color,fontWeight=FontWeight.Medium,fontSize=14.sp)
                Note("${temperature(h?.temp)}  ·  ${h?.mv?.let { "$it mV" } ?: "—"}",tempColor(h))
            }
            Canvas(Modifier.size(112.dp)) {
                val c=center
                drawCircle(Brush.radialGradient(listOf(color.copy(.21f),Color.Transparent),c,size.minDimension/2),size.minDimension/2,c)
                val r=size.minDimension*.43f
                for(i in 0 until 60) {
                    val a=(i*6-90)*PI/180
                    val v=Offset(cos(a).toFloat(),sin(a).toFloat())
                    drawLine(if(i*100 < (battery ?: 0)*60) color else White.copy(.13f),c+v*(r-8.dp.toPx()),c+v*r,2.2.dp.toPx(),StrokeCap.Round)
                }
                drawCircle(color.copy(.09f),r*.66f,c)
                val w=r*.38f
                val bolt=Path().apply {
                    moveTo(c.x+w*.25f,c.y-w)
                    lineTo(c.x-w*.65f,c.y+w*.12f)
                    lineTo(c.x,c.y+w*.12f)
                    lineTo(c.x-w*.22f,c.y+w)
                    lineTo(c.x+w*.65f,c.y-w*.13f)
                    lineTo(c.x,c.y-w*.13f)
                    close()
                }
                drawPath(bolt,color)
            }
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        val ratio=if(h!=null && h.total>0) h.available.toFloat()/h.total else 0f
        QuickTile(Modifier.weight(1f),R.drawable.ic_ram,"RAM free",h?.let { Formatter.formatShortFileSize(ctx,it.available) } ?: "—",
            h?.let { "of "+Formatter.formatShortFileSize(ctx,it.total) } ?: "Reading",ratio,Sky) { d.nav(Tab.PERFORMANCE) }
        QuickTile(Modifier.weight(1f),R.drawable.ic_storage,"Storage",disk?.let { Formatter.formatShortFileSize(ctx,it.free) } ?: "—",
            "Free · Scan files",disk?.let { 1-it.fraction } ?: 0f,Mint) { d.nav(Tab.STORAGE) }
    }
    ShieldBanner(compact=true) { d.nav(Tab.LINK) }
    UnitCard {
        Entry(R.drawable.ic_chart,"GPU & performance",gpu?.renderer ?: "View graphics and frame times",Sky) { d.nav(Tab.PERFORMANCE) }
        androidx.compose.material3.HorizontalDivider(color=Line)
        Entry(R.drawable.ic_shield,"Privacy & apps","Mic, camera, location and app activity",Mint) { d.nav(Tab.APPS) }
    }

}

@Composable private fun QuickTile(modifier:Modifier,icon:Int,title:String,value:String,caption:String,
                                  fraction:Float,tone:Color,go:()->Unit) {
    Column(modifier.clip(RoundedCornerShape(23.dp)).background(Brush.linearGradient(listOf(Panel2,Panel))).border(1.dp,tone.copy(.18f),RoundedCornerShape(23.dp)).clickable(onClick=go).padding(15.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Glyph(icon,tone,17)
            Text(title,color=tone,fontSize=13.sp,fontWeight=FontWeight.Medium)
        }
        Text(value,fontSize=23.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.8).sp)
        Meter(fraction,tone)
        Note(caption)
    }
}
