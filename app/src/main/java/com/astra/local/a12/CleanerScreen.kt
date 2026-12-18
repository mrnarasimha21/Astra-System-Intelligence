package com.astra.local.a12

import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.astra.core.*
import kotlinx.coroutines.*

private fun ReviewFile.path():String {
    val key=DocumentsContract.getDocumentId(Uri.parse(id))
    return if(key.contains('/')) key else "Downloads / $label · $key"
}

@Composable fun CleanerScreen(close:()->Unit) {
    val ctx=LocalContext.current.applicationContext
    val store=remember { StorageReview(ctx.contentResolver) }
    val scope=rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var report by remember { mutableStateOf<FolderReport?>(null) }
    var comparison by remember { mutableStateOf<DuplicateScan?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var filter by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var task by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    fun size(n:Long)=if(n<0) "Size unknown" else Formatter.formatFileSize(ctx,n)
    val busy=task.isNotEmpty()
    fun work(title:String,block:suspend ()->Unit) {
        if(task.isNotEmpty()) return
        task=title
        status=""
        job=scope.launch {
            try { block() }
            catch(e:CancellationException) { status="Operation stopped."; throw e }
            catch(_:Exception) { status="Could not read this selection. Choose a local subfolder or individual files and retry." }
            finally { task="" }
        }
    }
    fun load(block:suspend ()->FolderReport) = work("Scanning") {
        report=null
        comparison=null
        selected=emptySet()
        query=""
        filter=0
        report=withContext(Dispatchers.IO) { block() }
    }
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if(tree!=null) load { store.scan(tree) }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if(uris.isNotEmpty()) load { store.picks(uris) }
    }
    val files=report?.files.orEmpty()
    val groups=comparison?.groups.orEmpty()
    val chosen=remember(files,selected) { files.filter { it.id in selected } }
    val amount=size(chosen.sumOf { it.size })
    val valid=safeSelection(files,selected,groups)
    val shown=remember(files,filter,query,groups) {
        files.filter { f -> f.label.contains(query.trim(),true) && when(filter) {
            1 -> f.size>=50L*1024*1024
            2 -> f.category=="Installers"
            3 -> f.category=="Leftovers"
            4 -> f.id in groups
            else -> true
        } }.let { if(filter==4) it.sortedBy { f -> groups[f.id] } else it }
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(17.dp,6.dp,17.dp,16.dp),
            verticalArrangement=Arrangement.spacedBy(11.dp)) {
            item {
                TextButton(onClick=close) { Text("‹  Tools") }
                Heading("Storage cleaner")
            }
            item { UnitCard {
                TitleIcon(R.drawable.ic_search,"Review local files")
                Note("Scan one folder and its subfolders, or pick individual files in Downloads. Android may block selecting the entire Downloads folder.")
                Action("Choose folder",!busy,true) {
                    runCatching { folder.launch(null) }.onFailure { status="No folder picker available." }
                }
                Action("Choose files",!busy) {
                    runCatching { picker.launch(arrayOf("*/*")) }.onFailure { status="No file picker available." }
                }
                Note("Nothing is selected for deletion automatically. Temporary files and installers may still be useful.")
                if(busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Note("$task…",Mint)
                    if(task!="Deleting") Action("Stop") { job?.cancel() }
                }
                if(status.isNotEmpty()) Note(status,Amber)
            } }
            report?.let { result ->
                item { UnitCard {
                    Metric("${files.size} files",size(files.sumOf { it.size.coerceAtLeast(0L) }))
                    Note("Known sizes only · ${result.skipped} unreadable or unsupported")
                    if(result.truncated) Note("Partial scan. Choose a smaller folder or fewer files.",Amber)
                    if(files.isEmpty()) Note("No supported files found. Try a subfolder in internal storage.")
                    if(files.size>1) {
                        Action("Check duplicates",!busy) {
                            work("Comparing file contents") {
                                comparison=withContext(Dispatchers.IO) { store.compare(files) }
                                filter=4
                                query=""
                            }
                        }
                        Note("Reads up to 512 MiB per check. Matches require the same size and SHA-256 hash.")
                        comparison?.let { Note("${groups.values.distinct().size} matching groups · ${it.skipped} candidates skipped") }
                    }
                } }
                item {
                    Options(listOf("All","Large","APK","Temp","Copies"),filter) { filter=it }
                    if(filter==1) Note("Files at least 50 MiB")
                    if(filter==4) Note(if(comparison==null) "Tap Check duplicates above." else "Keep at least one file in each group.")
                    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={ Text("Search filenames") })
                    Note("${shown.size} shown · selections carry across filters")
                }
                items(shown,key={it.id}) { file ->
                    UnitCard {
                        Text(file.label)
                        Note(file.path())
                        Metric(file.category,size(file.size),Sky)
                        groups[file.id]?.let { Note("Identical group $it",Mint) }
                        if(file.modified>0) Note(whenLocal(file.modified))
                        if(file.canDelete) {
                            val checked=file.id in selected
                            Action(if(checked) "Deselect" else "Select",!busy && (checked || selected.size<50),checked) {
                                selected=if(checked) selected-file.id else selected+file.id
                            }
                        } else Note("Read only or incomplete metadata",Amber)
                    }
                }
            }
        }
        if(chosen.isNotEmpty()) Column(Modifier.padding(horizontal=17.dp,vertical=6.dp)) {
            if(!valid) Note("Keep one copy of each duplicate group.",Amber)
            Action("Review ${chosen.size} files · $amount",valid && !busy,true) { confirm=true }
            TextButton(onClick={selected=emptySet()},enabled=!busy) { Text("Clear selection") }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},containerColor=Panel,
        title={Section("Permanently delete ${chosen.size} files?")},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Note("$amount selected. Deletion may be permanent. Astra cannot restore these files.",Amber)
            chosen.forEach { Text(it.path()+"\n"+size(it.size)) }
        }},
        dismissButton={TextButton(onClick={confirm=false}) { Text("Cancel") }},
        confirmButton={Button(enabled=valid && !busy,onClick={
            confirm=false
            val ids=selected
            work("Deleting") {
                val result=withContext(Dispatchers.IO) { store.remove(files,ids,groups) }
                val bytes=files.filter { it.id in result.removed }.sumOf { it.size }
                report=report?.copy(files=files.filterNot { it.id in result.removed })
                comparison=null
                selected=emptySet()
                filter=0
                status="Deleted ${result.removed.size} (${size(bytes)}). Skipped or failed ${result.failed}. Scan again to refresh."
            }
        }) { Text("Delete files") }})
}
