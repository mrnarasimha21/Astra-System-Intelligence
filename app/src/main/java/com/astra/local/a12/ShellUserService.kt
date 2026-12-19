package com.astra.local.a12

import com.astra.core.GpuTrace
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
    private fun trace(stream:InputStream):String {
        val buffer=ByteArray(8192)
        val out=java.io.ByteArrayOutputStream()
        var overflow=false
        stream.use {
            while(true) {
                val n=it.read(buffer)
                if(n<0) break
                if(out.size()+n>GpuTrace.MAX_BYTES) overflow=true
                else if(!overflow) out.write(buffer,0,n)
            }
        }
        if(overflow) return "[output truncated]"
        if(out.size()==0) return "No trace data"
        return runCatching { GpuTrace.summary(out.toByteArray()) }.getOrElse { "Invalid trace" }
    }
    private fun diagnostic(input:InputStream,cmd:List<String>):String = when(cmd) {
        CommandPolicy.frequencyTrace -> trace(input)
        CommandPolicy.powerRead -> {
            // Only forward charged-window per-UID rows. Full reports can include long histories.
            val out=StringBuilder()
            var incomplete=false
            input.bufferedReader().useLines { lines ->
                for(line in lines) {
                    if(line.contains("DUMP TIMEOUT",true) || line.contains("Permission Denial",true))
                        incomplete=true
                    if(line.contains(",pwi,uid,") || line.contains("SecurityException",true)) {
                        if(out.length+line.length<120000) out.appendLine(line) else incomplete=true
                    }
                }
            }
            if(incomplete) out.appendLine("[output truncated]")
            out.toString()
        }
        CommandPolicy.processStates,CommandPolicy.statRead -> {
            val raw=drain(input,524288)
            val kept=raw.lineSequence().filter { line ->
                line.contains("SecurityException",true) || line.contains("Permission Denial",true) ||
                    line.contains("[output truncated]") || when(cmd) {
                        CommandPolicy.statRead -> line.startsWith("cpu")
                        else -> line.contains("Proc #") || line.contains("PERS #")
                    }
            }.joinToString("\n")
            if(kept.length>120000) kept.take(120000)+"\n[output truncated]" else kept
        }
        else -> drain(input,if(cmd in CommandPolicy.historyReads) 131072 else 32768)
    }
    @Synchronized override fun execute(args: Array<String>): String {
        val start = SystemClock.elapsedRealtime()
        fun result(code: Int, out: String = "", err: String = "") = ShellResult(code, out, err, SystemClock.elapsedRealtime() - start).json()
        if (Process.myUid() != 2000 || !DeviceGate.compatible) return result(126, err = "Only ADB-shell UID on target device is allowed")
        if (!CommandPolicy.allowed(args.toList())) return result(126, err = "Command rejected by allowlist")
        var child: java.lang.Process? = null
        return try {
            val p = ProcessBuilder(listOf("/system/bin/" + args[0]) + args.drop(1)).start(); child = p; active.add(p)
            val cmd=args.toList()
            val out = readers.submit<String> { diagnostic(p.inputStream,cmd) }
            val err = readers.submit<String> { drain(p.errorStream) }
            p.outputStream.use { if(cmd==CommandPolicy.frequencyTrace) it.write(GpuTrace.CONFIG.toByteArray()) }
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
