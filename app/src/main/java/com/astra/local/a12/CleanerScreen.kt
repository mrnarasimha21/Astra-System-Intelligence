package com.astra.local.a12

import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astra.core.*
import kotlinx.coroutines.*

data class Space(val total:Long,val free:Long) {
    val used get()=(total-free).coerceAtLeast(0)
    val fraction get()=if(total>0) (used.toFloat()/total).coerceIn(0f,1f) else 0f
}
@Composable fun space(refresh:Any?=Unit):Space? {
    var disk by remember { mutableStateOf<Space?>(null) }
    LaunchedEffect(refresh) {
        disk=withContext(Dispatchers.IO) {
            runCatching { StatFs(Environment.getDataDirectory().absolutePath).let { Space(it.totalBytes,it.availableBytes) } }.getOrNull()
        }
    }
    return disk
}
@Composable private fun Preview(file:ReviewFile,media:Boolean) {
    val ctx=LocalContext.current.applicationContext
    var bitmap by remember(file.id,file.modified) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file.id,file.modified,media) {
        if(media && Build.VERSION.SDK_INT>=30) bitmap=withContext(Dispatchers.IO) {
            runCatching { ctx.contentResolver.loadThumbnail(Uri.parse(file.id),android.util.Size(136,136),null) }.getOrNull()
        }
    }
    Box(Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)).background(Panel2),contentAlignment=Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) }
            ?: Text(file.label.substringAfterLast('.',"FILE").take(4).uppercase(),color=Sky,fontSize=11.sp,fontWeight=FontWeight.Bold)
    }
}
private fun ReviewFile.path()=directory+label

@Composable fun CleanerScreen(d:Desk) {
    val ctx=LocalContext.current.applicationContext
    val store=remember { StorageReview(ctx.contentResolver) }
    val scope=rememberCoroutineScope()
    val scroll=rememberLazyListState()
    var report by remember { mutableStateOf<FolderReport?>(null) }
    var comparison by remember { mutableStateOf<DuplicateScan?>(null) }
    var media by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var filter by remember { mutableStateOf<Bucket?>(null) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var task by remember { mutableStateOf("") }
    var checked by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(setOf<String>()) }
    val busy=task.isNotEmpty() || pending.isNotEmpty()
    val disk=space(report)
    fun size(n:Long)=if(n<0) "Unknown" else Formatter.formatFileSize(ctx,n)
    fun start(useMedia:Boolean,load:suspend ()->FolderReport) {
        if(task.isNotEmpty()) return
        media=useMedia
        report=null
        comparison=null
        selected=emptySet()
        filter=null
        status=""
        query=""
        checked=0
        task="Reading file details"
        job=scope.launch {
            try {
                scroll.scrollToItem(0)
                val scan=withContext(Dispatchers.IO) { load() }
                report=scan
                task="Matching file contents"
                comparison=withContext(Dispatchers.IO) { store.compare(scan.files,useMedia) { checked=it } }
            } catch(e:CancellationException) {
                status="Scan stopped. Duplicate checking is incomplete."
                throw e
            } catch(_:Exception) {
                status="Could not finish this scan. Check access or pick a local subfolder."
            } finally { task="" }
        }
    }
    fun scanMedia() {
        if(Build.VERSION.SDK_INT>=30) start(true) { MediaReview(ctx.contentResolver).scan() }
    }
    val permission=rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        if(ctx.hasMedia()) scanMedia()
        else status="Media permission is off. Use the pickers below or allow photos and videos in app settings."
    }
    val folder=rememberLauncherForActivityResult(OpenDocumentTree()) { tree ->
        if(tree!=null) start(false) { store.scan(tree) }
    }
    val picker=rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        if(uris.isNotEmpty()) start(false) { store.picks(uris) }
    }
    fun go(next:Bucket?) {
        filter=next
        query=""
        scope.launch { scroll.scrollToItem(0) }
    }
    val trash=rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        val ids=pending
        pending=emptySet()
        if(result.resultCode==Activity.RESULT_OK) {
            report=report?.copy(files=report.orEmptyFiles().filterNot { it.id in ids })
            selected=emptySet()
            comparison=null
            status="Android accepted the trash request. Space may stay in use until trash is emptied. Scan again to update copies."
            go(null)
        } else status="Trash request cancelled."
    }
    val files=report.orEmptyFiles()
    val groups=comparison?.groups.orEmpty()
    val chosen=remember(files,selected) { files.filter { it.id in selected } }
    val amount=size(chosen.sumOf { it.size.coerceAtLeast(0) })
    val valid=remember(files,selected,groups) { safeSelection(files,selected,groups) }
    val buckets=remember(files,groups,media) {
        Bucket.entries.filter { !media || (it!=Bucket.PACKAGES && it!=Bucket.TEMP) }.associateWith { b ->
            files.filter { b.shows(it,groups) }.let { if(b==Bucket.DUPES) it.sortedBy { f -> groups[f.id] } else it }
        }
    }
    val shown=remember(buckets,filter,query) { buckets[filter].orEmpty().filter { it.label.contains(query.trim(),true) } }
    BackHandler(filter!=null) { go(null) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=scroll,contentPadding=PaddingValues(17.dp,6.dp,17.dp,20.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(filter==null) {
                item { Heading("Storage cleaner") }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(27.dp))
                        .background(Brush.linearGradient(listOf(Color(0xff272851),Panel))).padding(19.dp),
                        verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Eyebrow("Internal storage",Sky)
                        Text(disk?.let { "${size(it.free)} free" } ?: "Reading…",fontSize=30.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-1).sp)
                        Meter(disk?.fraction ?: 0f,Sky)
                        if(disk!=null) Note("${size(disk.used)} used of ${size(disk.total)} · data partition")
                        if(Build.VERSION.SDK_INT>=30) {
                            Action(if(busy) "Working…" else "Scan photos & videos",!busy,true) {
                                if(ctx.hasMedia()) scanMedia() else permission.launch(mediaPermissions())
                            }
                            Note("Find large files, screenshots and exact copies in accessible media. The first scan asks for access. Nothing is removed automatically.")
                        }
                    }
                }
                if(busy) item {
                    UnitCard {
                        Note(if(pending.isNotEmpty()) "Waiting for Android" else task+if(checked>0) " · $checked checked" else "",Mint)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        if(task.isNotEmpty() && task!="Deleting" && task!="Checking selection") Action("Stop scan") { job?.cancel() }
                    }
                }
                if(status.isNotEmpty()) item {
                    Note(status,Amber)
                    if(!ctx.hasMedia() && Build.VERSION.SDK_INT>=30) TextButton(onClick={d.open("app:${ctx.packageName}")}) { Text("App settings") }
                }
                report?.let { scan ->
                    item { Section(if(media) "Media results" else "File results") }
                    item { UnitCard {
                        buckets.forEach { (bucket,rows) ->
                            val bytes=if(bucket==Bucket.DUPES) extraBytes(rows,groups) else rows.sumOf { it.size.coerceAtLeast(0) }
                            val info=when {
                                bucket==Bucket.DUPES && comparison==null -> if(busy) "Checking…" else "Rescan to compare"
                                bucket==Bucket.DUPES -> "${groups.values.distinct().size} groups · ${size(bytes)} extra copies"
                                else -> "${rows.size} files · ${size(bytes)}"
                            }
                            val icon=when(bucket) {
                                Bucket.LARGE -> R.drawable.ic_storage
                                Bucket.SHOTS -> R.drawable.ic_phone
                                Bucket.DUPES -> R.drawable.ic_apps
                                else -> R.drawable.ic_search
                            }
                            Entry(icon,bucket.title,info,if(bucket==Bucket.SHOTS) Sky else Mint) { go(bucket) }
                            if(bucket!=buckets.keys.last()) HorizontalDivider(color=Line)
                        }
                    } }
                    item {
                        if(media && Build.VERSION.SDK_INT>=33 && mediaPermissions().take(2).any { ctx.checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED }) {
                            Note("Limited photo or video access. Results cover accessible items only.",Amber)
                            TextButton(onClick={ d.open("app:${ctx.packageName}") }) { Text("Manage access") }
                        }
                        if(scan.truncated || scan.skipped>0) Note("Limited scan · ${scan.skipped} entries skipped. Some items may be outside the scan limit or inaccessible.",Amber)
                        if(files.isEmpty()) Note("No readable files found. Check access or try a different folder.",Amber)
                        Note("Categories overlap. Large starts at 50 MiB. Identical copies require a full SHA-256 match. Up to 2 GiB read per check · ${comparison?.skipped ?: 0} candidates skipped.")
                    }
                }
                item { UnitCard {
                    TitleIcon(R.drawable.ic_storage,"Documents & downloads",Sky)
                    Note("Scan a local folder or select individual files in Downloads for APKs, archives and documents. Each new scan replaces the current list.")
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { Action("Scan folder",!busy) {
                            runCatching { folder.launch(null) }.onFailure { status="No folder picker available." }
                        } }
                        Box(Modifier.weight(1f)) { Action("Pick files",!busy) {
                            runCatching { picker.launch(arrayOf("*/*")) }.onFailure { status="No file picker available." }
                        } }
                    }
                } }
            } else {
                item {
                    TextButton(onClick={ go(null) }) { Text("‹  Storage") }
                    Heading(filter?.title.orEmpty())
                    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Find by name")})
                    Note("${shown.size} shown · selections carry across categories")
                    if(filter==Bucket.DUPES) Note("Keep at least one copy per group.",Sky)
                    if(filter==Bucket.SHOTS) Note("Identified by filename or folder. Review before removal.")
                    if(status.isNotEmpty()) Note(status,Amber)
                    if(busy) Note("$task…",Mint)
                }
                items(shown,key={it.id}) { file ->
                    val active=file.id in selected
                    val enabled=file.canDelete && !busy && (active || selected.size<50)
                    val toggle={ selected=if(active) selected-file.id else selected+file.id }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(if(active) Panel2 else Panel)
                        .clickable(enabled=enabled) { toggle() }.padding(start=12.dp,top=12.dp,bottom=12.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Preview(file,media)
                        Column(Modifier.weight(1f)) {
                            groups[file.id]?.let { Note("Group $it",Mint) }
                            Text(file.label,fontSize=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Note(file.directory,Muted)
                            Note(size(file.size)+" · "+if(file.modified>0) whenLocal(file.modified) else "Unknown date",Sky)
                            if(!file.canDelete) Note("Read only or limited details",Amber)
                        }
                        Checkbox(active,{toggle()},enabled=enabled)
                    }
                }
            }
        }
        if(chosen.isNotEmpty()) Row(Modifier.fillMaxWidth().background(Panel).padding(12.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if(!valid) Note("Keep one file per duplicate group.",Amber)
                Action("Review ${chosen.size} · $amount",valid && !busy,true) { confirm=true }
            }
            TextButton(onClick={selected=emptySet()},enabled=!busy) { Text("Clear") }
        }
    }
    if(confirm) Confirm(if(media) "Move ${chosen.size} to trash?" else "Delete ${chosen.size} permanently?",
        (if(media) "Android will ask for confirmation. Trashed items may be removed automatically later." else
            "Astra cannot restore deleted documents. Check your backups.")+
        "\n\n"+chosen.joinToString("\n\n") { it.path()+"\n"+size(it.size) },
        if(media) "Continue" else "Delete",valid && !busy,{confirm=false}) {
        val ids=selected
        task="Checking selection"
        status=""
        scope.launch {
            try {
                if(media && Build.VERSION.SDK_INT>=30) {
                    val request=withContext(Dispatchers.IO) { MediaReview(ctx.contentResolver).trash(files,ids,groups) }
                    pending=ids
                    trash.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } else {
                    task="Deleting"
                    val result=withContext(Dispatchers.IO) { store.remove(files,ids,groups) }
                    report=report?.copy(files=files.filterNot { it.id in result.removed })
                    comparison=null
                    selected=emptySet()
                    status="Deleted ${result.removed.size} · ${result.failed} skipped or failed. Scan again to refresh."
                    go(null)
                }
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) {
                pending=emptySet()
                status="Could not verify the selection or get permission. Scan again before retrying."
            } finally { task="" }
        }
    }
}
private fun FolderReport?.orEmptyFiles()=this?.files.orEmpty()
