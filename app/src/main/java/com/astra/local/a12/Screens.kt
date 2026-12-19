package com.astra.local.a12

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val Ink=Color(0xFF090E1A)
val Panel=Color(0xFF131A29)
val Panel2=Color(0xFF212D45)
val Line=Color(0xFF303D56)
val Mint=Color(0xFF7BF2D3)
val Lime=Color(0xFFC1F282)
val Sky=Color(0xFFADBCFF)
val Muted=Color(0xFFB1BFD5)
val White=Color(0xFFF5F6FC)
val Amber=Color(0xFFFFCF79)
val Red=Color(0xFFFF9590)
val Colors=darkColorScheme(primary=Mint,onPrimary=Ink,secondary=Sky,background=Ink,surface=Panel,
    surfaceVariant=Panel2, onBackground=White, onSurface=White, onSurfaceVariant=Muted,
    inverseSurface=Color(0xFFDAE8EA),inverseOnSurface=Ink,error=Red)
fun tempColor(h:HardwareState?) = when {
    (h?.temp ?: 0f) > 42 -> Red
    (h?.temp ?: 0f) > 40 -> Amber
    else -> White
}
fun num(n:Number,digits:Int=1) = String.format(Locale.US,"%.${digits}f",n.toDouble())
fun whenLocal(t:Long):String = DateTimeFormatter.ofPattern("d MMM, HH:mm",Locale.ENGLISH)
    .format(Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()))
fun duration(elapsed:Long):String {
    val minutes=elapsed.coerceAtLeast(0)/60000
    return if(minutes<1) "<1 min" else if(minutes<60) "$minutes min" else "${minutes/60} h ${minutes%60} min"
}
fun pct(n:Int?) = n?.let { "$it%" } ?: "—"
fun temperature(n:Float?) = n?.let { "${num(it)} °C" } ?: "—"
fun Int.signed() = if(this>0) "+$this" else "$this"
fun fmtRate(n:Double) = (if(n>0) "+" else "") + num(n,2) + " pp/h"

@Composable fun Glyph(id:Int,color:Color=Mint,size:Int=22) {
    Icon(painterResource(id),null,Modifier.size(size.dp),tint=color)
}
@Composable fun Page(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start=17.dp,end=17.dp,top=6.dp,bottom=24.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp),content=content)
}
@Composable fun Heading(text:String) {
    Text(text,fontSize=29.sp,letterSpacing=(-1.1).sp,lineHeight=37.sp,fontWeight=FontWeight.Bold)
}
@Composable fun Section(text:String) {
    Text(text,fontSize=18.sp,fontWeight=FontWeight.SemiBold,lineHeight=23.sp,letterSpacing=(-.3).sp)
}
@Composable fun Note(text:String,color:Color=Muted) {
    Text(text,fontSize=13.sp,color=color,lineHeight=19.sp)
}
@Composable fun UnitCard(modifier:Modifier=Modifier, color:Color=Panel, content:@Composable ColumnScope.()->Unit) {
    val shape=RoundedCornerShape(24.dp)
    val edge=Brush.linearGradient(listOf(Sky.copy(.2f),White.copy(.035f),Mint.copy(.09f)))
    val surface=Brush.linearGradient(listOf(lerp(color,Sky,.054f),color,lerp(color,Mint,.017f)))
    Column(modifier.fillMaxWidth().clip(shape).background(surface).border(1.dp,edge,shape).padding(17.dp),
        verticalArrangement=Arrangement.spacedBy(11.dp),content=content)
}
@Composable fun TitleIcon(icon:Int,title:String, tint:Color=Mint) {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(35.dp).background(tint.copy(.11f),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) { Glyph(icon,tint,19) }
        Text(title,Modifier.weight(1f,fill=false),fontWeight=FontWeight.SemiBold,fontSize=17.sp,lineHeight=22.sp)
    }
}
@Composable fun Metric(name:String,value:String,tint:Color=White) {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(name,Modifier.weight(1f),fontSize=14.sp,color=Muted,lineHeight=19.sp)
        Text(value,Modifier.widthIn(max=190.dp),fontWeight=FontWeight.Medium,color=tint,fontSize=14.sp,lineHeight=20.sp)
    }
}
@Composable fun Action(text:String,enabled:Boolean=true,solid:Boolean=false,click:()->Unit) {
    Button(onClick=click,enabled=enabled,
        colors=ButtonDefaults.buttonColors(containerColor=if(solid) Mint else Panel2,contentColor=if(solid) Ink else Mint),
        modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),
        contentPadding=PaddingValues(horizontal=13.dp,vertical=10.dp),shape=RoundedCornerShape(17.dp)) {
        Text(text, fontSize=14.sp,fontWeight=FontWeight.SemiBold)
    }
}
@Composable fun Entry(icon:Int,text:String,sub:String="",color:Color=Mint,click:()->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick=click)
        .padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(43.dp).background(color.copy(.12f),RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center) {
            Glyph(icon,color,20)
        }
        Column(Modifier.weight(1f)) {
            Text(text,fontWeight=FontWeight.Medium,fontSize=15.sp,lineHeight=20.sp)
            if(sub.isNotEmpty()) Note(sub)
        }
        Glyph(R.drawable.ic_arrow,Muted,18)
    }
}
@Composable fun Options(labels:List<String>, chosen:Int, click:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().background(Ink,RoundedCornerShape(15.dp)).padding(4.dp),
        horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically) {
        labels.forEachIndexed { i,label ->
            val active=i==chosen
            Box(Modifier.weight(1f).heightIn(min=43.dp).clip(RoundedCornerShape(12.dp))
                .background(if(active) Panel2 else Color.Transparent)
                .clickable { click(i) }.padding(horizontal=2.dp,vertical=7.dp),contentAlignment=Alignment.Center) {
                Text(label,color=if(active) Mint else Muted,fontSize=13.sp,lineHeight=17.sp,
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center,fontWeight=if(active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}
@Composable fun Confirm(title:String,body:String,label:String,enabled:Boolean=true, close:()->Unit, action:()->Unit) {
    AlertDialog(onDismissRequest=close,containerColor=Panel,title={ Section(title) },
        text={ Column(Modifier.verticalScroll(rememberScrollState())) { Text(body,color=Muted,lineHeight=22.sp) } },
        confirmButton={ Button(enabled=enabled,onClick={ close(); action() }) { Text(label) } },
        dismissButton={ TextButton(onClick=close) { Text("Cancel") } })
}
@Composable fun NeedsAccess(d:Desk) {
    if(!d.vm.confirmed.live() || d.vm.status.live()!="Connected") {
        UnitCard {
            Entry(R.drawable.ic_link,"Check device access","Shizuku is needed to change system settings.",Amber) { d.nav(Tab.TOOLS) }
        }
    }
}

@Composable fun Eyebrow(text:String,tint:Color=Muted) {
    Text(text.uppercase(Locale.ROOT),color=tint,fontSize=11.sp,lineHeight=15.sp,letterSpacing=1.25.sp,fontWeight=FontWeight.Bold)
}
@Composable fun Meter(fraction:Float,tint:Color) {
    Canvas(Modifier.fillMaxWidth().height(9.dp)) {
        val n=38
        val step=size.width/n
        for(i in 0 until n) {
            val x=step*(i+.5f)
            drawLine(if((i+.5f)/n<=fraction) tint else White.copy(.12f),
                androidx.compose.ui.geometry.Offset(x,1.dp.toPx()),androidx.compose.ui.geometry.Offset(x,size.height-1.dp.toPx()),step*.63f,StrokeCap.Round)
        }
    }
}
