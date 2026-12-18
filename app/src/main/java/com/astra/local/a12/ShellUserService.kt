package com.astra.local.a12

import android.os.Process
import android.os.SystemClock
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap

class ShellUserService : IShellService.Stub() {
    private val active = ConcurrentHashMap.newKeySet<java.lang.Process>()
    private val readers = Executors.newCachedThreadPool()
    private fun drain(input: InputStream,limit:Int=32768): String = input.use { stream ->
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(4096); var truncated = false
        while (true) { val n = stream.read(buf); if (n < 0) break; val room = limit - out.size(); if (room > 0) out.write(buf, 0, minOf(room, n)); if (n > room) truncated = true }
        out.toString("UTF-8") + if (truncated) "\n[output truncated]" else ""
    }
    @Synchronized override fun execute(args: Array<String>): String {
        val start = SystemClock.elapsedRealtime()
        fun result(code: Int, out: String = "", err: String = "") = ShellResult(code, out, err, SystemClock.elapsedRealtime() - start).json()
        if (Process.myUid() != 2000 || !DeviceGate.compatible) return result(126, err = "Only ADB-shell UID on target device is allowed")
        if (!CommandPolicy.allowed(args.toList())) return result(126, err = "Command rejected by allowlist")
        var child: java.lang.Process? = null
        return try {
            val p = ProcessBuilder(listOf("/system/bin/" + args[0]) + args.drop(1)).start(); child = p; active.add(p); p.outputStream.close()
            val out = readers.submit<String> { drain(p.inputStream,if(args.toList() in CommandPolicy.historyReads) 131072 else 32768) }; val err = readers.submit<String> { drain(p.errorStream) }
            val finished = p.waitFor(CommandPolicy.timeout(args.toList()), TimeUnit.SECONDS)
            if (!finished) { p.destroyForcibly(); p.waitFor(1, TimeUnit.SECONDS) }
            fun read(f: java.util.concurrent.Future<String>): String = try { f.get(1, TimeUnit.SECONDS) } catch (_: Exception) { f.cancel(true); "[stream collection incomplete]" }
            val o = read(out); val e = read(err)
            result(if (finished) p.exitValue() else 124, o, e + if (!finished) "\nTimed out; system operation may still be running" else "")
        } catch (e: Exception) { result(125, err = e.toString()) }
        finally { child?.let { if (it.isAlive) it.destroyForcibly(); active.remove(it); runCatching { it.inputStream.close() }; runCatching { it.errorStream.close() } } }
    }
    override fun destroy() { active.forEach { it.destroyForcibly() }; readers.shutdownNow(); System.exit(0) }
}
