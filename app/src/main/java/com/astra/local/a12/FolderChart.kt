package com.astra.local.a12

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astra.core.*
import kotlinx.coroutines.*

@Composable fun FolderChart(files:List<ReviewFile>,open:(String)->Unit) {
    val ctx=LocalContext.current
    var folders by remember(files) { mutableStateOf(emptyList<SpaceGroup>()) }
    LaunchedEffect(files) {
        folders=withContext(Dispatchers.Default) { folderSizes(files) }
    }
    val sum=remember(folders) { folders.sumOf { it.bytes } }
    if(sum<=0L) return
    val colors=listOf(Mint,Sky,Lime,Amber)
    val top=folders.take(4)
    UnitCard {
        TitleIcon(R.drawable.ic_chart,"Largest folders",Sky)
        Note("Tap a folder to review its scanned files. Sizes exclude subfolders.")
        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(8.dp)),
            horizontalArrangement=Arrangement.spacedBy(2.dp)) {
            top.forEachIndexed { i,folder ->
                if(folder.bytes>0) Box(Modifier.weight(folder.bytes.toFloat()/sum).fillMaxHeight().background(colors[i]))
            }
            val rest=sum-top.sumOf { it.bytes }
            if(rest>0) Box(Modifier.weight(rest.toFloat()/sum).fillMaxHeight().background(Muted))
        }
        top.forEachIndexed { i,folder ->
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable { open(folder.title) },
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(10.dp).background(colors[i],RoundedCornerShape(3.dp)))
                Column(Modifier.weight(1f)) {
                    Text(folder.title.substringAfterLast('/'),fontSize=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Note(if('/' in folder.title) folder.title.substringBeforeLast('/') else "${folder.count} files")
                }
                Note(Formatter.formatFileSize(ctx,folder.bytes),colors[i])
                Glyph(R.drawable.ic_arrow,Muted,16)
            }
        }
        if(folders.size>4) Metric("Other folders",Formatter.formatFileSize(ctx,sum-top.sumOf { it.bytes }))
    }
}
