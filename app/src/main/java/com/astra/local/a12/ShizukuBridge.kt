package com.astra.local.a12

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// The foreground recorder may outlive the activity. Both use one Binder and one log writer.
class ShellAccess private constructor(context:Context) {
    val bridge=ShizukuBridge(context.applicationContext)
    val log=CommandLog(context.applicationContext)
    private var clients=0
    companion object {
        private var current:ShellAccess?=null
        @Synchronized fun acquire(ctx:Context):ShellAccess {
            val access=current ?: ShellAccess(ctx).also { current=it }
            access.clients++
            return access
        }
        @Synchronized fun release(access:ShellAccess) {
            if(current===access && --access.clients==0) {
                current=null
                access.bridge.close()
            }
        }
    }
}

class ShizukuBridge(private val context: Context) {
    private val _status = MutableStateFlow("Stopped")
    val status = _status.asStateFlow()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var remote: IShellService? = null
    @Volatile private var closed = false
    private var bound = false
    private var failed = false
    private val args = Shizuku.UserServiceArgs(ComponentName(context, ShellUserService::class.java))
        .tag("astra-local-a12-v2").processNameSuffix("astra_shell").daemon(false).version(17)
    private val connection = object: ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (closed || !bound || !service.isBinderAlive) return
            remote = IShellService.Stub.asInterface(service)
            _status.value = "Connected"
        }
        override fun onServiceDisconnected(name: ComponentName) {
            remote = null
            bound = false
            if (!closed && !failed) _status.value = "Stopped"
        }
    }
    private fun disconnect(label: String, latch: Boolean = false) {
        remote = null
        val hadService = bound
        bound = false
        failed = latch
        _status.value = label
        if (hadService) runCatching { Shizuku.unbindUserService(args,connection,true) }
    }
    private val received = Shizuku.OnBinderReceivedListener { refresh() }
    private val dead = Shizuku.OnBinderDeadListener { bound=false; disconnect("Stopped") }
    private val permission = Shizuku.OnRequestPermissionResultListener { _,_ -> refresh() }
    init {
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(permission)
        refresh()
    }
    fun refresh(request: Boolean = false) {
        if (closed || (failed && !request)) return
        if (request) failed = false
        try {
            when {
                !DeviceGate.canConnect -> disconnect("Monitor only")
                runCatching { context.packageManager.getPackageInfo("moe.shizuku.privileged.api",0) }.isFailure ->
                    disconnect("Not installed")
                !Shizuku.pingBinder() -> disconnect("Stopped")
                Shizuku.isPreV11() -> disconnect("Update Shizuku")
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> {
                    disconnect("Permission needed")
                    if (request) {
                        if (Shizuku.shouldShowRequestPermissionRationale()) _status.value = "Grant in Shizuku"
                        else Shizuku.requestPermission(31)
                    }
                }
                Shizuku.getUid() != 2000 -> disconnect("Shell mode required")
                remote?.asBinder()?.isBinderAlive == true -> _status.value = "Connected"
                !bound -> {
                    _status.value = "Connecting"
                    bound = true
                    Shizuku.bindUserService(args, connection)
                    main.postDelayed({
                        if (!closed && bound && remote == null) disconnect("Retry connection", true)
                    },12000)
                }
            }
        } catch(e: Exception) { disconnect("Access denied",true) }
    }
    private val gate=Mutex()
    suspend fun execute(command: List<String>): ShellResult = gate.withLock { executeLocked(command) }

    // A periodic sample must never queue behind a lengthy maintenance operation.
    suspend fun tryTrace():ShellResult? {
        if(!gate.tryLock()) return null
        return try { executeLocked(CommandPolicy.frequencyTrace) } finally { gate.unlock() }
    }
    private suspend fun executeLocked(command: List<String>): ShellResult = withContext(Dispatchers.IO) {
        val start = SystemClock.elapsedRealtime()
        try {
            require(CommandPolicy.allowed(command))
            check(DeviceGate.canConnect && Shizuku.pingBinder() && Shizuku.getUid() == 2000 &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) { "Shizuku shell unavailable" }
            val service = remote ?: error("Disconnected")
            val r = ShellResult.parse(service.execute(command.toTypedArray()))
            if (r.output.contains("SecurityException", true)) {
                remote = null
                main.post { disconnect("Access denied",true) }
            }
            r
        } catch(e: Exception) {
            remote = null
            main.post { disconnect("Retry connection",true) }
            ShellResult(125,"",e.toString(),SystemClock.elapsedRealtime()-start)
        }
    }
    fun close() {
        closed = true
        Shizuku.removeBinderReceivedListener(received)
        Shizuku.removeBinderDeadListener(dead)
        Shizuku.removeRequestPermissionResultListener(permission)
        main.removeCallbacksAndMessages(null)
        disconnect("Stopped")
    }
}
