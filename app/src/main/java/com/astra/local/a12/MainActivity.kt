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

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MainActivity: ComponentActivity() {
    private val vm by viewModels<MainViewModel>()
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { vm.watch() }
        }
        val healthPage=intent.action=="com.astra.local.a12.HEALTH"
        val dnsPage=intent.action==ShieldService.PAGE
        val incoming=if(intent.action==Intent.ACTION_SEND) runCatching { intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.length<=8192 } }.getOrNull() else null
        if(intent.action==Intent.ACTION_SEND) setIntent(Intent(this,MainActivity::class.java))
        setContent { MaterialTheme(colorScheme = Colors) {
            AstraApp(vm,::copy,::open,incoming,dnsPage,healthPage)
        } }
    }
    override fun onStart() {
        super.onStart()
        astraPresence.started()
    }
    override fun onStop() {
        astraPresence.stopped()
        super.onStop()
    }
    override fun onResume() {
        super.onResume()
        vm.connect()
        vm.refreshApps()
    }
    private fun copy(text: String) {
        requireNotNull(getSystemService(ClipboardManager::class.java)).setPrimaryClip(ClipData.newPlainText("Astra",text))
    }
    private fun open(action: String) {
        val intent = when {
            action.startsWith("app:") -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package",action.removePrefix("app:"),null))
            action == "shizuku" -> packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            else -> Intent(action)
        }
        runCatching { startActivity(requireNotNull(intent)) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                .onFailure { vm.message.value = "Settings are unavailable" }
        }
    }
}

enum class Tab(val title:String,val icon:Int) {
    HEALTH("Health",R.drawable.ic_pulse), LINK("Shield",R.drawable.ic_shield), HOME("Home",R.drawable.ic_overview), BATTERY("Battery",R.drawable.ic_cell),
    PERFORMANCE("Perf",R.drawable.ic_pulse), STORAGE("Files",R.drawable.ic_storage), PROFILES("Profiles",R.drawable.ic_sliders), APPS("Apps",R.drawable.ic_apps), TOOLS("Tools",R.drawable.ic_tool)
}

@Composable fun <T> StateFlow<T>.live() = collectAsStateWithLifecycle().value
class Desk(val vm:MainViewModel, val copy:(String)->Unit, val open:(String)->Unit, val nav:(Tab)->Unit) {
    @Composable fun ready() = vm.status.live()=="Connected" && vm.confirmed.live() && !vm.busy.live()
}

@Composable fun AstraApp(vm:MainViewModel, copy:(String)->Unit, open:(String)->Unit,shared:String?=null,dnsPage:Boolean=false,healthPage:Boolean=false) {
    var tab by rememberSaveable { mutableStateOf(if(healthPage) Tab.HEALTH else if(shared==null && !dnsPage) Tab.HOME else Tab.LINK) }
    var initialDns by remember { mutableStateOf(dnsPage) }
    var initialLink by remember { mutableStateOf(shared) }
    LaunchedEffect(tab) { if(tab!=Tab.LINK) { initialLink=null; initialDns=false } }
    val desk = remember(vm) { Desk(vm,copy,open) { tab = it } }
    val status = vm.status.live()
    val working = vm.working.live()
    val message = vm.message.live()
    BackHandler(tab != Tab.HOME) { tab = Tab.HOME }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        if (message.isNotBlank()) {
            snack.showSnackbar(message, withDismissAction=true, duration=SnackbarDuration.Long)
            vm.message.compareAndSet(message,"")
        }
    }
    Scaffold(containerColor = Ink,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xff151d30),Color(0xff0d1120))))) {
                HorizontalDivider(color=Line)
                Row(Modifier.fillMaxWidth().padding(vertical=6.dp), verticalAlignment=Alignment.CenterVertically) {
                    listOf(Tab.HOME,Tab.PERFORMANCE,Tab.LINK,Tab.STORAGE,Tab.APPS).forEach { t ->
                        val selected=tab==t || (tab==Tab.BATTERY && t==Tab.HOME)
                        val activeColor=if(t==Tab.LINK) Aqua else Mint
                        val color=if(selected) activeColor else Muted
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .clickable { tab=t }.padding(vertical=6.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                            Box(Modifier.size(50.dp,31.dp).clip(CircleShape)
                                .background(if(selected) activeColor else if(t==Tab.LINK) Aqua.copy(.12f) else Color.Transparent), contentAlignment=Alignment.Center) {
                                Glyph(t.icon,if(selected) Ink else if(t==Tab.LINK) Aqua else color,20)
                            }
                            Text(t.title,fontSize=11.sp,lineHeight=16.sp,color=color,fontWeight=FontWeight.Medium)
                        }
                    }
                }
            }
        }
    ) { insets ->
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xff10182c),Ink,Ink))).padding(insets)) {
            Row(Modifier.fillMaxWidth().padding(horizontal=17.dp,vertical=8.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.brand),null,Modifier.size(33.dp).graphicsLayer { scaleX=1.62f; scaleY=1.62f },tint=Color.Unspecified)
                Spacer(Modifier.width(7.dp))
                Text("Astra",fontSize=24.sp,letterSpacing=(-.9).sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick={tab=Tab.BATTERY},modifier=Modifier.size(45.dp)) {
                    Icon(painterResource(R.drawable.ic_cell),"Battery",Modifier.size(22.dp),tint=if(tab==Tab.BATTERY) Mint else Sky)
                }
                val label = when {
                    status=="Connected" && vm.confirmed.live() -> "Shizuku"
                    status=="Connecting" -> "Connecting"
                    else -> "Monitor only"
                }
                Row(Modifier.clip(CircleShape).clickable { tab=Tab.TOOLS }.background(Panel).border(1.dp,Line,CircleShape)
                    .padding(horizontal=12.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                    Glyph(R.drawable.ic_tool,if(tab==Tab.TOOLS) Mint else Sky,16)
                    Box(Modifier.size(7.dp).background(if(label=="Shizuku") Mint else Amber,CircleShape))
                    Text(label, fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.Medium)
                }
            }
            if(working.isNotEmpty()) {
                Text(working, Modifier.padding(horizontal=20.dp,vertical=5.dp), fontSize=13.sp,color=Mint)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Box(Modifier.weight(1f)) {
                key(tab) {
                    when(tab) {
                        Tab.LINK -> LinkInspector(desk,initialLink,initialDns) { initialLink=null }
                        Tab.HEALTH -> HealthScreen(desk)
                        Tab.HOME -> Home(desk)
                        Tab.BATTERY -> BatteryScreen(desk)
                        Tab.STORAGE -> CleanerScreen(desk)
                        Tab.PERFORMANCE -> PerformanceScreen(desk)
                        Tab.PROFILES -> ProfilesScreen(desk)
                        Tab.APPS -> AppsScreen(desk)
                        Tab.TOOLS -> ToolsScreen(desk)
                    }
                }
            }
        }
    }
}
