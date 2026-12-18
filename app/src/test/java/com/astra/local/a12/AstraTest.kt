package com.astra.local.a12

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AstraTest {
    private val p = "com.krafton.bgmilite"
    private val key = "game_overlay:$p"
    private val ok = ShellResult(0,"","",10)
    private class Memory : Ledger {
        var old = mapOf<String,String?>()
        var broken = false
        override fun entries() = old
        override fun remember(data:Map<String,String?>) {
            check(!broken)
            old = data + old
        }
        override fun remove(key:String) { old = old - key }
    }
    private val ledger = Memory()
    private val before = mapOf<String,String?>(
        "global:disable_window_blurs" to null, "system:screen_off_timeout" to "60000",
        "global:animator_duration_scale" to "1.0", "global:window_animation_scale" to "1.0",
        "global:transition_animation_scale" to "1.0", "game_overlay:$p" to null
    )
    private val state = before.toMutableMap()
    private val calls = mutableListOf<List<String>>()
    private var failOnce: (List<String>) -> Boolean = { false }
    private var appState = "default-state"
    private val ops = PerfCommands({ args ->
        calls += args
        check(CommandPolicy.allowed(args))
        if(failOnce(args)) {
            failOnce={false}
            ShellResult(255,"Error: refused","",4)
        } else when(args.first()) {
            "settings","device_config" -> {
                val k = args[2]+":"+args[3]
                when(args[1]) {
                    "get" -> ok.copy(stdout=(state[k] ?: "null")+"\n")
                    "put" -> { check(k in ledger.old); state[k]=args[4]; ok }
                    "delete" -> { check(k in ledger.old); state[k]=null; ok }
                    else -> error("unexpected setting command")
                }
            }
            "pm" -> { check(ledger.old.containsKey("optional:"+args.last())); appState=args[1]; ok }
            else -> ok
        }
    },ledger,{ appState })

    @Test fun originalValueSurvivesProfileChangesAndFullRecovery() = runBlocking {
        ops.profile(Choice(Profile.BATTERY))
        assertEquals("30000",state["system:screen_off_timeout"])
        assertEquals("1",state["global:disable_window_blurs"])
        assertTrue(calls.take(5).all { it[1]=="get" })
        ops.profile(Choice(Profile.BALANCED))
        assertEquals("60000",state["system:screen_off_timeout"])
        assertNull(state["global:disable_window_blurs"])
        ops.profile(Choice(Profile.CUSTOM,"0.0","0",15))
        ops.restore()
        assertEquals(before,state)
        assertTrue(ledger.old.isEmpty())
    }

    @Test fun batteryNeverLengthensShortTimeout() {
        val x=Choice(Profile.BATTERY).targets(before + ("system:screen_off_timeout" to "15000"))
        assertEquals("15000",x["system:screen_off_timeout"])
    }
    @Test fun rollbackAndRetry() = runBlocking {
        failOnce = { it[1]=="put" && it[3]=="transition_animation_scale" }
        assertTrue(runCatching { ops.profile(Choice(Profile.FAST)) }.isFailure)
        assertEquals(before,state)
        assertNotEquals(0,ledger.old.size)
        failOnce = { it[1]=="delete" }
        ops.restore()
        assertEquals(setOf("global:disable_window_blurs"),ledger.old.keys)
        ops.restore()
        assertTrue(ledger.old.isEmpty())
    }
    @Test fun noMutationWithoutSafeReads() = runBlocking {
        failOnce = { it[3]=="screen_off_timeout" }
        assertTrue(runCatching { ops.profile(Choice(Profile.BATTERY)) }.isFailure)
        assertTrue(calls.all { it[1]=="get" })
        ledger.broken=true
        assertTrue(runCatching { ops.profile(Choice(Profile.FAST)) }.isFailure)
        assertTrue(calls.all { it[1]=="get" })
        assertEquals(before,state)
    }
    @Test fun truncatedAndDeniedReadCannotBecomeBackup() = runBlocking {
        for (r in listOf(ok.copy(stdout=""),ok.copy(stdout="[output truncated]\n"),
            ok.copy(stdout="null\n",stderr="Permission denied"),ok.copy(stdout="null\nError\n"))) {
            val attempts = mutableListOf<List<String>>()
            val cmd = PerfCommands({a -> attempts+=a; r}, ledger)
            assertTrue(runCatching { cmd.overlay(p,"0.8") }.isFailure)
            assertEquals(1,attempts.size)
            assertTrue(ledger.old.isEmpty())
        }
    }
    @Test fun applyOverlayThenMode() = runBlocking {
        ops.optimize(p,"0.85")
        assertEquals(listOf("get","put","get","game"),calls.map {it[1]})
        assertEquals("mode=2,downscaleFactor=0.85:mode=3,downscaleFactor=0.75",state[key])
        ops.overlay(p,"0.75")
        ops.restore()
        assertTrue(calls.contains(listOf("device_config","delete","game_overlay",p)))
        assertTrue(ledger.old.isEmpty())
    }
    @Test fun restoreExistingOverlayExactly() = runBlocking {
        val original = "mode=2,downscaleFactor=0.9:mode=3,downscaleFactor=0.8"
        state[key]=original
        ops.overlay(p,null)
        ops.overlay(p,"0.75")
        ops.restore()
        assertEquals(original,state[key])
    }
    @Test fun rejectDangerousOrUnknownCommands() {
        for (q in listOf("android","com.android.systemui","com.whatsapp","com.azure.authenticator",
            "org.telegram.messenger","com.cloudflare.onedotonedotonedotone","app.olauncher",
            "net.one97.paytm","com.digibites.accubattery","com.sbi.lotusintouch","com.termux","com.localperf.a12"))
            assertFalse(CommandPolicy.allowed(listOf("am","force-stop",q)))
        assertFalse(CommandPolicy.allowed(listOf("pm","disable-user","--user","0",p)))
        assertFalse(CommandPolicy.allowed(listOf("pm","disable-user","--user","10","com.realmestore.app")))
        assertFalse(CommandPolicy.allowed(listOf("settings","put","global","window_animation_scale","NaN")))
        assertFalse(CommandPolicy.allowed(listOf("settings","put","system","screen_off_timeout","x;id")))
        assertFalse(CommandPolicy.allowed(listOf("cat","/etc/passwd")))
        assertFalse(CommandPolicy.allowed(listOf("su","-c","id")))
        assertEquals("adb shell settings get global window_animation_scale",
            CommandPolicy.adb(listOf("settings","get","global","window_animation_scale")))
    }
    @Test fun optionalAppIsReversible() = runBlocking {
        ops.disableOptional("com.realmestore.app")
        assertEquals("disable-user",appState)
        ops.restore()
        assertEquals("default-state",appState)
        assertTrue(ledger.old.isEmpty())
    }
    @Test fun modeAndArtErrorDetection() = runBlocking {
        assertFalse(ok.copy(stdout="Game mode: performance not supported by $p").ok)
        assertFalse(ok.copy(stdout="Error: Failed to cpmpile !").ok)
        assertFalse(ok.copy(stderr="java.lang.SecurityException").ok)
        assertEquals(120L,CommandPolicy.timeout(PerfCommands.compileCommand(p,true)))
        assertEquals(10L,CommandPolicy.timeout(PerfCommands.fixedCommand(false)))
        val bad = PerfCommands({ ShellResult(1,"Error: Failed to cpmpile !","",103) },ledger)
        assertTrue(runCatching { bad.compile(p,true) }.isFailure)
        assertTrue(ledger.old.isEmpty())
    }
    @Test fun fixedRecoveryOnlyIfTouched() = runBlocking {
        ops.restore()
        assertTrue(calls.isEmpty())
        ops.fixed(true)
        assertEquals("false",ledger.old["fixed:power"])
        ops.restore()
        assertEquals(listOf("true","false"),calls.map { it.last() })
    }
    @Test fun cpuReportParsing() {
        val s=CpuSample.parse("Load: 1\n  2.5% 171/com.app.foo: 2% user\n  9% 51/a:b: 2% kernel\n45% TOTAL: 30% kernel")
        assertEquals(45f,s.total)
        assertEquals("a:b",s.rows.first().process)
        assertEquals(2.5f,s.rows.last().percent)
    }
    private fun mark(time:Long, percent:Int) = Mark(time,time,27,percent,32.5f,"Unplugged",false,true)
    @Test fun screenOffDrainAndReboot() {
        val s = Session(TestKind.IDLE,mark(0,100),mark(8*3600000L,92))
        assertEquals(-1.0,s.rate!!,0.0001)
        val end = requireNotNull(s.end)
        assertNull(s.copy(end=end.copy(boot=28)).rate)
        assertNull(s.copy(end=end.copy(source="AC")).rate)
        assertNull(s.copy(end=end.copy(airplane=true)).rate)
        assertNull(s.copy(end=mark(300000,98)).rate)
        assertNull(s.copy(end=end.copy(wall=end.wall+400000)).rate)
    }
    @Test fun savedHistoryAndCharge() {
        val a=Session(TestKind.CHARGE,mark(0,30).copy(source="AC"),mark(3600000L,65).copy(source="AC"))
        assertEquals(35.0,a.rate!!,0.001)
        val hist=History(a.copy(end=null),List(47) { a })
        val decoded=History.decode(hist.encode())
        assertEquals(hist.running,decoded.running)
        assertEquals(40,decoded.past.size)
        assertEquals(a,decoded.past.last())
    }
    @Test fun detectsContradictoryBatteryCurrent() {
        assertTrue(currentIsConflicting("Unplugged","Discharging",900))
        assertFalse(currentIsConflicting("Unplugged","Discharging",-83))
        assertFalse(currentIsConflicting("AC","Charging",2400))
        assertFalse(currentIsConflicting(null,"Unknown",null))
    }

    @Test fun blockedGpuReadStillPermitsSafeProfiles() = runBlocking {
        val ops = PerfCommands({ a ->
            if(a==CommandPolicy.gpuRead) ShellResult(1,"","Permission denied",102)
            else ok.copy(stdout="null\n")
        },ledger)
        val result = ops.probe()
        assertNull(result.gpuHz)
        assertTrue(result.profiles)
        assertTrue(ledger.old.isEmpty())
    }

    @Test fun originalAbsentRemainsAbsentAfterSecondWrite() = runBlocking {
        ops.overlay(p,"0.9")
        ops.overlay(p,"0.85")
        assertTrue(key in ledger.old)
        assertNull(ledger.old[key])
        ops.restore()
        assertNull(state[key])
    }
}
