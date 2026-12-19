package com.astra.local.a12

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.astra.core.LinkCheck
import kotlinx.coroutines.*

@Composable fun LinkInspector(d:Desk,shared:String?,forget:()->Unit) = Page {
    val ctx=LocalContext.current
    val prefs=ctx.getSharedPreferences("links",0)
    val scope=rememberCoroutineScope()
    var input by remember { mutableStateOf(shared.orEmpty()) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var rules by remember { mutableStateOf(prefs.getStringSet("hosts",emptySet()).orEmpty()) }
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            loading=true
            try {
                val parsed=withContext(Dispatchers.IO) {
                    require(uri.scheme=="content")
                    requireNotNull(ctx.contentResolver.openInputStream(uri)).use { stream ->
                        val bytes=ByteArray(524289)
                        var offset=0
                        while(offset<bytes.size) {
                            val n=stream.read(bytes,offset,bytes.size-offset)
                            if(n<=0) break
                            offset+=n
                        }
                        require(offset<bytes.size)
                        LinkCheck.rules(String(bytes,0,offset,Charsets.UTF_8))
                    }
                }
                prefs.edit().putStringSet("hosts",parsed).apply()
                rules=parsed
                message="List imported"
            } catch(_:Exception) { message="Cannot import. Check the format and size." }
            finally { loading=false }
        }
    }
    val qr=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val value=runCatching { it.data?.getStringExtra("SCAN_RESULT") }.getOrNull()
        if(it.resultCode==android.app.Activity.RESULT_OK && value!=null && value.length<=8192) input=value
    }
    Heading("Link inspector")
    UnitCard {
        TitleIcon(R.drawable.ic_link,"Offline website check")
        Note("Paste one full HTTP or HTTPS address, or share plain text to Astra. No site is contacted. Links are never opened automatically.")
        OutlinedTextField(input,{ if(it.length<=8192) input=it },Modifier.fillMaxWidth(),label={ Text("Website address") },maxLines=5)
        if(input.isNotEmpty()) Action("Clear address") { input=""; forget() }
        Action("Use external QR reader") {
            runCatching { qr.launch(Intent("com.google.zxing.client.android.SCAN").putExtra("SCAN_MODE","QR_CODE_MODE")) }
                .onFailure { message="No compatible QR reader. Paste the decoded link instead." }
        }
        Note("Requires a separate compatible QR scanner. Its privacy settings apply. Astra sends no address to it.")
        if(message.isNotBlank()) Note(message,Sky)
    }
    if(input.isNotBlank()) UnitCard {
        val report=remember(input,rules) { runCatching { LinkCheck.inspect(input,rules) }.getOrNull() }
        if(report==null) Note("Unsupported or ambiguous address. Check the scheme, spaces, invisible characters and host.",Amber)
        else {
            TitleIcon(R.drawable.ic_shield,"Destination host")
            Text(report.host,color=Mint)
            report.warnings.forEach { Note("• $it",Amber) }
            if(report.warnings.isEmpty()) Note("No local warning matched. Safety is unknown.")
            Note("Offline checks cannot verify ownership, content, redirects or current reputation.")
            report.cleaned?.let { clean ->
                Note("Tracking parameters removed. Other identifiers may remain. Some signed links may stop working.")
                Text(clean,color=Sky)
                Action("Copy cleaned link") { d.copy(clean) }
            }
        }
    }
    UnitCard {
        TitleIcon(R.drawable.ic_storage,"Local blocklist")
        Note("${rules.size} domains · matches include subdomains. Warnings apply only inside Astra.")
        Note("Replace the list with a UTF-8 text file, one domain per line. Up to 10,000 domains and 512 KiB.")
        Action("Import domain list",!loading) { load.launch(arrayOf("text/plain")) }
        if(rules.isNotEmpty()) Action("Erase list",!loading) { prefs.edit().clear().apply(); rules=emptySet(); message="" }
    }
}
