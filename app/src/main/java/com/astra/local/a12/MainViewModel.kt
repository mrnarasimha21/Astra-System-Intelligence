package com.astra.local.a12

import android.app.Application
import android.os.Build
import com.astra.core.HistoryRead
import com.astra.core.SensorHistory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(app: Application): AndroidViewModel(app) {
    private val monitor = HardwareMonitor(app)
    val currentCpu=MutableStateFlow<Double?>(null)
    val frames=MutableStateFlow<com.astra.core.FrameReport?>(null)
    val runs=MutableStateFlow<List<com.astra.core.FrameRun>>(emptyList())
    val renderer=MutableStateFlow<String?>(null)
    val graphics=MutableStateFlow<GraphicsInfo?>(null)
    fun detectGpu() {
        if(renderer.value!=null) return
        renderer.value="Reading…"
        viewModelScope.launch(Dispatchers.IO) {
            graphics.value=readGraphics(getApplication())
            renderer.value=graphics.value?.renderer ?: "Unavailable"
        }
    }
    private val picker = AppPicker(app)
    private val backup = BackupManager(app)
    private val access=ShellAccess.acquire(app)
    private val log=access.log
    private val bridge=access.bridge
    private val sessions = SessionStore(app)
    private val prefs = app.getSharedPreferences("astra",0)
    private val commands = PerfCommands({ args ->
        bridge.execute(args).also { log.append(args,it) }
    }, backup, picker::state)

    val diagnostics=Diagnostics(app,bridge,log)
    fun sampleLoad() {
        if(canEdit) diagnostics.start(viewModelScope,busy)
    }
    fun captureGpu()=operate("Perfetto · 5 second GPU trace") { diagnostics.capture() }
    fun inspectProcesses()=operate("Reading process activity") { diagnostics.processSnapshot() }
    fun readPower()=operate("Reading Android battery estimates") { diagnostics.estimates() }

    val status = bridge.status
    val events = log.events
    val hardware = MutableStateFlow<HardwareState?>(null)
    val trace = MutableStateFlow<List<HardwareState>>(emptyList())
    val history = MutableStateFlow(History())
    val apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val extras = MutableStateFlow<Map<String,String>>(emptyMap())
    val cpu = MutableStateFlow<CpuSample?>(null)
    val busy = MutableStateFlow(false)
    val working = MutableStateFlow("")
    val message = MutableStateFlow("")
    val saved = MutableStateFlow<Map<String,String?>>(emptyMap())
    val probe = MutableStateFlow<Probe?>(null)
    val last = MutableStateFlow(prefs.getString("last","").orEmpty())
    val confirmed = MutableStateFlow(DeviceGate.canConnect && prefs.getString("firmware","") == Build.FINGERPRINT)
    val artFailed = MutableStateFlow(prefs.getStringSet("rejectedArt", emptySet()).orEmpty().toSet())
    val historyReady = MutableStateFlow(false)
    val canEdit get() = DeviceGate.canConnect && confirmed.value && status.value == "Connected"
    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { log.load() }.onFailure { message.value = "Unable to read Log. Clear the log to start again." }
            refreshBackups()
            GameJournal.load(app)
            runCatching { history.value = sessions.load(); historyReady.value = true }
                .onFailure { message.value = "Saved tests could not be read" }
        }
        viewModelScope.launch {
            combine(status,confirmed) { s,c -> c && s=="Connected" }.distinctUntilChanged().collect {
                probe.value = null
                appOpsReport.value=null
                timeline.value=null
                if (it) checkAccess() else diagnostics.clear()
            }
        }
    }
    fun confirm() {
        if (DeviceGate.canConnect) {
            prefs.edit().putString("firmware",Build.FINGERPRINT).apply()
            confirmed.value = true
        }
    }
    fun connect(request:Boolean = false) = bridge.refresh(request)
    fun refreshApps() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                extras.value = CommandPolicy.optionalApps.mapNotNull { p -> picker.state(p)?.let { p to it } }.toMap()
                apps.value = picker.list()
            }.onFailure { message.value = "The launcher list could not be loaded" }
        }
    }
    private fun refreshBackups() {
        runCatching { saved.value = backup.entries() }
            .onFailure { message.value = "Backup unavailable. Changes that require a backup are blocked." }
    }
    // Called only while the Activity is started. Do not wake the device for samples.
    suspend fun watch() = withContext(Dispatchers.IO) {
        var previous:com.astra.core.ProcessSample?=null
        while (true) {
            try {
                val h = monitor.read()
                hardware.value = h
                val next=com.astra.core.ProcessSample(h.elapsed,android.os.Process.getElapsedCpuTime())
                currentCpu.value=next.usageSince(previous)
                previous=next
                trace.value = (trace.value.filter { h.elapsed - it.elapsed <= 5 * 60000 } + h).takeLast(100)
            } catch(e: Exception) {
                if (e is CancellationException) throw e
                hardware.value = null
            }
            delay(4000)
        }
    }
    fun updateTests(transform:(History,HardwareState)->History) {
        if (!historyReady.value || !busy.compareAndSet(false,true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val sample = monitor.read()
                hardware.value = sample
                history.value = sessions.save(transform(history.value,sample))
            } catch(e: Exception) { message.value = e.message ?: "Test could not be updated" }
            finally { busy.value = false }
        }
    }
    fun start(kind:TestKind) = updateTests { history,h ->
        check(history.running == null)
        require(h.powerSource != null) { "Power connection unavailable" }
        require((kind == TestKind.CHARGE) == (h.powerSource != "Unplugged")) {
            if (kind == TestKind.CHARGE) "Connect the charger first" else "Unplug the charger first"
        }
        history.copy(running=Session(kind,Mark.from(h)))
    }
    fun finish() = updateTests { history,h ->
        val s = requireNotNull(history.running)
        History(null, (listOf(s.copy(end=Mark.from(h))) + history.past).take(40))
    }
    private fun operate(label:String, block: suspend PerfCommands.() -> String) {
        if (!canEdit) { message.value = "Check device access under Tools"; return }
        if (!busy.compareAndSet(false,true)) return
        working.value = label
        message.value = ""
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val feedback = commands.block()
                if (feedback.isNotEmpty()) message.value = feedback
            } catch(e: Exception) {
                if (e is CancellationException) throw e
                message.value = e.message?.take(440) ?: "Operation interrupted"
            } finally {
                refreshBackups()
                working.value = ""
                busy.value = false
            }
        }
    }
    fun checkAccess() = operate("Checking readable settings") {
        val report = probe()
        if (canEdit) this@MainViewModel.probe.value = report
        if(report.profiles) "" else "Some settings are unreadable. Profiles are locked for safety."
    }
    fun refreshSensors() {
        if (probe.value == null) return checkAccess()
        operate("Reading battery and GPU sensors") {
            val report = readSensors()
            if (canEdit) this@MainViewModel.probe.update { it?.copy(sensors=report) }
            ""
        }
    }
    private fun mark(value: String) {
        prefs.edit().putString("last",value).apply()
        last.value = value
    }
    fun applyProfile(choice:Choice) = operate("Applying ${choice.profile.label}") {
        check(this@MainViewModel.probe.value?.profiles == true)
        profile(choice).also { mark(choice.profile.label) }
    }
    fun restore(keys: Set<String>) = operate("Restoring settings") {
        val msg = restore { it in keys }
        if(keys.any { it in PerfCommands.settings }) mark("")
        refreshApps()
        msg
    }
    val timeline=MutableStateFlow<HistoryRead?>(null)
    fun sensorTimeline() = operate("Reading sensor history") {
        timeline.value=null
        val reports=mutableListOf<HistoryRead>()
        for(args in CommandPolicy.historyReads) {
            if(!canEdit) break
            val r=bridge.execute(args)
            val parsed=SensorHistory.parse(r.stdout,args[3],System.currentTimeMillis())
            reports.add(parsed.copy(partial=parsed.partial || !r.ok))
            log.append(args,r.copy(stdout="[Private AppOps report omitted · ${parsed.events.size} records]",stderr=if(r.stderr.isEmpty()) "" else "[Private diagnostics omitted]"))
            if(r.code in 124..126) break
        }
        if(canEdit) timeline.value=HistoryRead(reports.flatMap { it.events }.sortedByDescending { it.at },
            reports.size!=CommandPolicy.historyReads.size || reports.any { it.partial })
        ""
    }
    val appOpsReport=MutableStateFlow<Pair<String,List<String>>?>(null)
    fun inspectAccess(pkg:String) = operate("Checking sensor operations") {
        require(CommandPolicy.auditTarget(pkg))
        appOpsReport.value=null
        val details=mutableListOf<String>()
        for(op in CommandPolicy.auditOps) {
            if(!canEdit) break
            val args=CommandPolicy.auditArgs(pkg,op)
            val result=bridge.execute(args)
            log.append(args,result)
            val answer=if(!result.ok || result.stdout.isBlank()) "No report available" else result.stdout.trim().take(400)
            details.add("$op · $answer")
            if(result.code in 124..126) break
        }
        if(canEdit) appOpsReport.value=pkg to details
        ""
    }
    fun sampleCpu() = operate("Reading CPU report") {
        this@MainViewModel.cpu.value = cpu()
        "CPU snapshot updated."
    }
    fun setFixed(on: Boolean) = operate("Requesting fixed mode") {
        if(on) {
            val h = monitor.read()
            check(!h.hot && h.temp != null && !h.saver && (h.percent ?: 0) >= 20) {
                "Test unavailable while warm, on Battery Saver, below 20%, or without a temperature reading."
            }
        }
        fixed(on)
    }
    fun trimCached() = operate("Trimming cached processes") { trim() }
    fun forceStop(p: String) = operate("Stopping one app") {
        require(picker.list().any { it.pkg == p && it.canStop }) { "Protected or unavailable app" }
        stop(p)
    }
    fun disable(p: String) = operate("Disabling optional app") {
        try { disableOptional(p) } finally { refreshApps() }
    }
    private fun requireApp(p:String) {
        check(picker.list().any { it.pkg == p }) { "App no longer available" }
    }
    fun optimizeGame(p:String,f:String) = operate("Verifying overlay and applying Game Mode") {
        requireApp(p); optimize(p,f)
    }
    fun changeMode(p:String,m:String) = operate("Changing Game Mode") { requireApp(p); gameMode(p,m) }
    fun removeOverlay(p:String) = operate("Removing overlay") { requireApp(p); overlay(p,null) }
    fun art(p:String,speed:Boolean) = operate("Compiling managed code · allow up to 120 seconds") {
        requireApp(p)
        try { compile(p,speed) } catch(e: IllegalStateException) {
            if (e.message?.contains("exit 1)") == true) {
                val updated = artFailed.value + p
                prefs.edit().putStringSet("rejectedArt",updated).apply()
                artFailed.value = updated
            }
            throw e
        }
    }
    fun resetChecks() {
        prefs.edit().remove("rejectedArt").apply()
        artFailed.value = emptySet()
        if (canEdit) checkAccess()
    }
    fun clipboard(data: () -> String, copy: (String)->Unit) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) { data() }
                require(text.length in 1..200000) { "Selection is empty or too large. Copy smaller entries." }
                copy(text)
                message.value = "Copied to clipboard."
            } catch(e: Exception) { message.value = "Copy failed. ${e.message.orEmpty()}" }
        }
    }
    fun copyLog(copy:(String)->Unit) = clipboard(log::all,copy)
    fun clearLog() { viewModelScope.launch(Dispatchers.IO) {
        runCatching { log.clear() }.onFailure { message.value = "Could not clear log" }
    } }
    fun recovery(useAdb:Boolean,copy:(String)->Unit) = clipboard({
        backup.entries().entries.sortedBy { PerfCommands.order(it.key) }.joinToString("\n") {
            val a = PerfCommands.edit(it.key,it.value)
            if(useAdb) CommandPolicy.adb(a) else CommandPolicy.shell(a)
        }
    },copy)

    override fun onCleared() { ShellAccess.release(access); super.onCleared() }
}
