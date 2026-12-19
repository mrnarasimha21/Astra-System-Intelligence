package com.astra.local.a12

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
    var shared by remember { mutableStateOf(false) }
    var manager by remember { mutableStateOf(false) }
    var folderFilter by remember { mutableStateOf<String?>(null) }
    var cache by remember { mutableStateOf(DigestProgress()) }
    var resumable by remember { mutableStateOf(false) }
    val limits=listOf(10,50,100,500)
    var large by remember { mutableIntStateOf(50) }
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
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        manager=Build.VERSION.SDK_INT>=30 && Environment.isExternalStorageManager()
        if(shared && !manager) {
            job?.cancel()
            report=null
            comparison=null
            cache=DigestProgress()
            selected=emptySet()
            filter=null
            shared=false
            status="Shared storage access is off. Use the media scan or choose files."
        }
    }
    suspend fun compare(scan:FolderReport) {
        checked=0
        task="Matching file contents"
        resumable=true
        val activeCache=cache
        val result=withContext(Dispatchers.IO) { store.compare(scan.files,media,activeCache) { checked=it } }
        comparison=result
        resumable=result.deferred>0
    }
    fun resumeCheck(scan:FolderReport) {
        if(busy) return
        status=""
        task="Matching file contents"
        job=scope.launch {
            try {
                scroll.scrollToItem(0)
                compare(scan)
            } catch(e:CancellationException) {
                status="Duplicate check paused."
                throw e
            } catch(_:Exception) { status="Check access and scan again." }
            finally { task="" }
        }
    }
    fun start(useMedia:Boolean,whole:Boolean=false,load:suspend ()->FolderReport) {
        if(task.isNotEmpty()) return
        media=useMedia
        shared=whole
        cache=DigestProgress()
        resumable=false
        folderFilter=null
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
                compare(scan)
            } catch(e:CancellationException) {
                status=if(resumable) "Duplicate check paused." else "Scan stopped."
                throw e
            } catch(_:Exception) {
                status="Could not finish this scan. Check access or pick a local subfolder."
            } finally { task="" }
        }
    }
    fun scanMedia() {
        if(Build.VERSION.SDK_INT>=30) start(true) { MediaReview(ctx.contentResolver).scan() }
    }
    val settings=rememberLauncherForActivityResult(StartActivityForResult()) {
        manager=Build.VERSION.SDK_INT>=30 && Environment.isExternalStorageManager()
        status=if(manager) "All Files Access is on. Tap Scan shared storage to begin."
            else "All Files Access is off. Media and picker scans are still available."
    }
    fun manage() {
        if(Build.VERSION.SDK_INT>=30) {
            runCatching {
                settings.launch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:${ctx.packageName}")))
            }.onFailure {
                runCatching { settings.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                    .onFailure { status="Open Special app access in Android settings." }
            }
        }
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
    fun go(next:Bucket?,path:String?=null) {
        folderFilter=path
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
            cache=DigestProgress()
            resumable=false
            status="Android accepted the trash request. Space may stay in use until trash is emptied. Scan again to update copies."
            go(null)
        } else status="Trash request cancelled."
    }
    val files=report.orEmptyFiles()
    val groups=comparison?.groups.orEmpty()
    val chosen=remember(files,selected) { files.filter { it.id in selected } }
    val amount=size(chosen.sumOf { it.size.coerceAtLeast(0) })
    val valid=remember(files,selected,groups,comparison) { comparison!=null && safeSelection(files,selected,groups) }
    var base by remember(files,media,shared) { mutableStateOf<Map<Bucket,List<ReviewFile>>>(emptyMap()) }
    LaunchedEffect(files,media,shared) {
        if(files.isNotEmpty()) base=withContext(Dispatchers.Default) {
            Bucket.entries.filter { !media || shared || it in listOf(Bucket.LARGE,Bucket.SHOTS,Bucket.DUPES,Bucket.ALL,Bucket.CHATS) }
                .associateWith { b ->
                    when(b) {
                        Bucket.LARGE,Bucket.DUPES -> emptyList()
                        Bucket.ALL -> files
                        else -> files.filter { b.shows(it,emptyMap()) }
                    }
                }
        }
    }
    val buckets=remember(base,files,groups,large) {
        if(base.isEmpty()) emptyMap() else base+mapOf(
            Bucket.LARGE to files.filter { Bucket.LARGE.shows(it,groups,large) },
            Bucket.DUPES to files.filter { it.id in groups }.sortedBy { groups[it.id] })
    }
    val shown=remember(buckets,filter,query,folderFilter) {
        buckets[filter].orEmpty().filter { (folderFilter==null || it.folder()==folderFilter) && it.path().contains(query.trim(),true) }
    }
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
                                if(manager || ctx.hasMedia()) scanMedia() else permission.launch(mediaPermissions())
                            }
                            Note("Large photos, videos, screenshots and exact copies. Nothing is removed automatically.")
                            if(manager) Action("Scan shared storage",!busy) {
                                if(Environment.isExternalStorageManager()) start(true,true) { MediaReview(ctx.contentResolver).scan(true) }
                                else manage()
                            }
                        }
                    }
                }
                if(busy) item {
                    UnitCard {
                        Note(if(pending.isNotEmpty()) "Waiting for Android" else task+if(checked>0) " · $checked checked" else "",Mint)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        if(task.isNotEmpty() && task!="Deleting" && task!="Checking selection") Action(if(task=="Matching file contents") "Pause duplicate check" else "Stop scan") { job?.cancel() }
                    }
                }
                if(status.isNotEmpty()) item {
                    Note(status,Amber)
                    if(!manager && !ctx.hasMedia() && Build.VERSION.SDK_INT>=30) TextButton(onClick={d.open("app:${ctx.packageName}")}) { Text("App settings") }
                }
                if(Build.VERSION.SDK_INT>=30 && !busy && (report==null || !manager)) item {
                    UnitCard {
                        TitleIcon(R.drawable.ic_search,"Shared storage",Sky)
                        Note("Include indexed downloads, PDFs, installers, archives and shared chat media. Android’s optional All Files Access grants broad read and write access. Astra scans locally and asks before removal.")
                        Action(if(manager) "Manage All Files Access" else "Set up shared scan") { manage() }
                    }
                }
                report?.let { scan ->
                    item {
                        Section(if(shared) "Shared storage results" else if(media) "Media results" else "File results")
                        Spacer(Modifier.height(10.dp))
                        Note("Large file threshold · MiB")
                        Options(limits.map { it.toString() },limits.indexOf(large)) { large=limits[it] }
                    }
                    if(resumable && !busy) item { UnitCard {
                        Note("Duplicate check incomplete. Continue with up to 2 GiB of additional reads. Completed checks stay in memory on this tab.",Amber)
                        Action("Continue duplicate check") { resumeCheck(scan) }
                    } }
                    if(files.isNotEmpty() && buckets.isEmpty()) item { Note("Grouping files…",Mint) }
                    if(buckets.isNotEmpty()) item { UnitCard {
                        buckets.forEach { (bucket,rows) ->
                            if(rows.isEmpty() && bucket !in listOf(Bucket.LARGE,Bucket.SHOTS,Bucket.DUPES,Bucket.ALL)) return@forEach
                            val bytes=if(bucket==Bucket.DUPES) extraBytes(rows,groups) else rows.sumOf { it.size.coerceAtLeast(0) }
                            val info=when {
                                bucket==Bucket.DUPES && comparison==null -> if(busy) "Checking…" else if(resumable) "Paused" else "Rescan to compare"
                                bucket==Bucket.DUPES -> groups.values.distinct().size.let { count ->
                                    "$count "+(if(count==1) "group" else "groups")+" · ${size(bytes)} extra copies"
                                }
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
                        if(shared) {
                            Note("Only indexed files are shown. Unindexed items and private app folders are outside this scan.")
                            TextButton(onClick={manage()},enabled=!busy) { Text("Manage All Files Access") }
                        }
                        if(media && !shared && !manager && Build.VERSION.SDK_INT>=33 && mediaPermissions().take(2).any { ctx.checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED }) {
                            Note("Limited photo or video access. Results cover accessible items only.",Amber)
                            TextButton(onClick={ d.open("app:${ctx.packageName}") }) { Text("Manage access") }
                        }
                        if(scan.reasons.isNotEmpty()) {
                            Note("Scan details · ${scan.skipped} skipped",Amber)
                            scan.reasons.forEach { (reason,count) -> Metric(reason.reason,count.toString()) }
                        } else if(scan.truncated || scan.skipped>0) Note("Picker scan · ${scan.skipped} unavailable or unsupported"+if(scan.truncated) " · entry limit reached" else "",Amber)
                        if(files.isEmpty()) Note("No readable files found. Check access or try a different folder.",Amber)
                        Note("Categories overlap. Duplicates require a complete SHA-256 match.")
                        comparison?.let { match ->
                            if(match.deferred>0) Note("${match.deferred} candidates pending",Amber)
                            if(match.oversized>0) Note("${match.oversized} candidates above the 2 GiB per-file limit",Amber)
                            val unreadable=match.skipped-match.deferred-match.oversized
                            if(unreadable>0) Note("$unreadable candidates changed or could not be read",Amber)
                        }
                    }
                    if(shared) item { StorageGrowth(files) }
                    item { FolderChart(files) { go(Bucket.ALL,it) } }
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
                    Heading(folderFilter ?: filter?.title.orEmpty())
                    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Find by name or folder")})
                    Note("${shown.size} shown · selections carry across categories")
                    if(filter==Bucket.DUPES) Note("Keep at least one copy per group.",Sky)
                    if(filter==Bucket.OLD || filter==Bucket.PARTIAL) Note("Age and file extensions are hints. Keep needed backups and active downloads.",Amber)
                    if(filter==Bucket.TEMP) Note("These names can include important backups or unfinished downloads. Check each file.",Amber)
                    if(filter==Bucket.SHOTS) Note("Identified by filename or folder. Review before removal.")
                    if(status.isNotEmpty()) Note(status,Amber)
                    if(busy) Note("$task…",Mint)
                    else if(comparison==null) Note("Finish the duplicate check or rescan before selecting files.",Amber)
                }
                items(shown,key={it.id}) { file ->
                    val active=file.id in selected
                    val enabled=file.canDelete && !busy && comparison!=null && (active || selected.size<50)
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
                    cache=DigestProgress()
                    resumable=false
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
