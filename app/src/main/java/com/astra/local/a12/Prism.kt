package com.astra.local.a12

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Iris=Color(0xffc8adff)
val Aqua=Color(0xff79dafb)

@Composable fun ShieldBanner(compact:Boolean=false,open:(()->Unit)?=null) {
    val state=ShieldService.stats.live()
    val tint=if(state.active) Mint else Aqua
    val shape=RoundedCornerShape(if(compact) 23.dp else 27.dp)
    val gradient=Brush.linearGradient(listOf(Color(0xff122c3b),Color(0xff1c2246),Color(0xff312356)))
    val edge=Brush.linearGradient(listOf(tint.copy(.46f),White.copy(.08f),Iris.copy(.31f)))
    Box(Modifier.fillMaxWidth().clip(shape).background(gradient).border(1.dp,edge,shape)
        .then(if(open==null) Modifier else Modifier.clickable { open() })) {
        Canvas(Modifier.matchParentSize()) {
            val origin=Offset(size.width*.85f,size.height*.4f)
            drawCircle(Brush.radialGradient(listOf(Iris.copy(.18f),Color.Transparent),origin,170.dp.toPx()),170.dp.toPx(),origin)
            for(i in 0..6) {
                val r=(50+i*12).dp.toPx()
                drawCircle(White.copy(.054f),r,origin,style=Stroke(.8.dp.toPx()))
            }
            for(i in 0..16) {
                val x=size.width*(.25f+i*.044f)
                val dy=(i%4)*4.dp.toPx()
                drawCircle(Aqua.copy(.3f),1.dp.toPx(),Offset(x,size.height-10.dp.toPx()-dy))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=if(compact) 15.dp else 21.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.size(7.dp).background(tint,CircleShape))
                    Eyebrow(when { state.active -> "DNS filter on"; state.starting -> "Connecting"; else -> "DNS filter off" },tint)
                }
                Text("Astra Shield",fontSize=if(compact) 21.sp else 28.sp,
                    letterSpacing=(-.8).sp,lineHeight=32.sp,fontWeight=FontWeight.SemiBold,color=White)
                Note(if(state.active) "${state.local+state.remote} blocked or redirected" else
                    if(compact) "Links, QR codes & files" else "Local checks first. You choose what goes online.",Color(0xffd1dbef))
            }
            PrismShield(Modifier.size(if(compact) 64.dp else 91.dp),state.active)
            if(compact) Glyph(R.drawable.ic_arrow,Sky,16)
        }
    }
}

@Composable private fun PrismShield(modifier:Modifier,on:Boolean) {
    Canvas(modifier) {
        val scale=size.minDimension/100f
        fun point(x:Int,y:Int)=Offset(x*scale,y*scale)
        fun plate(pts:List<Offset>)=Path().apply {
            moveTo(pts.first().x,pts.first().y)
            pts.drop(1).forEach { lineTo(it.x,it.y) }
            close()
        }
        val a=point(50,4)
        val b=point(89,20)
        val c=point(83,62)
        val d=point(67,82)
        val e=point(50,94)
        val f=point(33,82)
        val g=point(17,62)
        val h=point(11,20)
        val m=point(50,40)
        val outline=plate(listOf(a,b,c,d,e,f,g,h))
        val tone=if(on) Mint else Aqua
        drawPath(outline,Brush.linearGradient(listOf(tone,Color(0xff4e7fcf),Color(0xff9973eb))))
        drawPath(plate(listOf(h,a,m)),White.copy(.42f))
        drawPath(plate(listOf(m,b,c,d,e)),Color(0xff283f99).copy(.54f))
        drawPath(plate(listOf(g,m,e,f)),Iris.copy(.48f))
        drawPath(plate(listOf(m,c,e)),Iris.copy(.25f))
        drawPath(outline,White.copy(.6f),style=Stroke(1.2f*scale))
        drawPath(plate(listOf(point(50,16),point(78,27),point(73,58),point(62,73),point(50,82),point(38,73),point(27,58),point(22,27))),
            Color(0xff0c1335).copy(.67f))
        if(on) {
            drawLine(Mint,point(36,46),point(46,56),5*scale,StrokeCap.Round)
            drawLine(Mint,point(46,56),point(65,35),5*scale,StrokeCap.Round)
        } else {
            drawPath(plate(listOf(point(50,28),point(55,42),point(68,47),point(55,51),point(50,65),point(45,51),point(32,47),point(45,42))),tone)
        }
    }
}

@Composable fun ShieldTabs(chosen:Int,select:(Int)->Unit) {
    val titles=listOf("Links","Files","DNS","Lists")
    val icons=listOf(R.drawable.ic_link,R.drawable.ic_storage,R.drawable.ic_shield,R.drawable.ic_log)
    val tones=listOf(Mint,Iris,Aqua,Lime)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        titles.forEachIndexed { i,name ->
            val selected=chosen==i
            val tone=tones[i]
            val shape=RoundedCornerShape(19.dp)
            Column(Modifier.weight(1f).clip(shape)
                .background(if(selected) tone.copy(.15f) else Panel).border(1.dp,if(selected) tone.copy(.65f) else Line,shape)
                .clickable { select(i) }.padding(vertical=11.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Glyph(icons[i],tone,21)
                Text(name,color=if(selected) tone else White,fontSize=13.sp,fontWeight=FontWeight.Medium)
            }
        }
    }
}
