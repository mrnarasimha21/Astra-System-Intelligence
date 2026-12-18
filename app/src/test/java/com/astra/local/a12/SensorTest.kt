package com.astra.local.a12

import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking

class SensorTest {
    private val meter = CurrentMonitor()
    private fun read(t:Int, now:Int?=0, avg:Int?=null, charge:Int?=1_200_000) =
        meter.sample(t*1000L,"Unplugged","Discharging",now,avg,charge)

    @Test fun zeroDoesNotClaimZeroDrain() {
        val v = read(0)
        assertEquals(0,v.nowUa)
        assertNull(v.ua)
        assertEquals("Sampling",v.display())
        assertEquals("No data",read(4,null,null,null).display())
    }
    @Test fun smallCurrentKeepsPrecision() {
        assertEquals("-200 µA",read(0,-200).display())
        assertEquals("-570 mA",read(4,-570_042).display())
    }
    @Test fun zeroUsesGaugeAverageWhenAvailable() {
        val v = read(0,0,-450_000)
        assertEquals(CurrentKind.AVERAGE,v.kind)
        assertEquals(-450,v.ma)
    }
    @Test fun repeatedValuesTriggerFallbackAndRecover() {
        for(i in 0..7) assertEquals(CurrentKind.NOW,read(4*i,-200_000).kind)
        val v = read(32,-200_000,-330_000)
        assertEquals(CurrentKind.AVERAGE,v.kind)
        assertEquals(32L,v.unchangedSeconds)
        assertEquals(CurrentKind.NOW,read(36,-200_001).kind)
    }
    @Test fun chargeDeltaIsSignedAndTimeWeighted() {
        for(i in 0..14) assertNull(read(4*i,charge=1_200_000-i*1000).ua)
        val result = read(60,charge=1_185_000)
        assertEquals(CurrentKind.ESTIMATE,result.kind)
        assertEquals(-900,result.ma)
        assertEquals(60L,result.windowSeconds)
        val next = read(68,charge=1_183_000)
        assertEquals(-900,next.ma)
    }
    @Test fun zeroOrStuckCounterDoesNotManufactureCurrent() {
        for(i in 0..50) assertNull(read(4*i).ua)
        assertNull(read(204,charge=0).counterUah)
        assertNull(read(208,charge=1_140_000).ua)
    }
    @Test fun unpluggedPositiveIsOnlyShownInRawReport() {
        val result = read(0,600_000,100)
        assertNull(result.ua)
        assertTrue(sensorReport(result,"Unplugged","Discharging",null).contains("600000"))
    }
    @Test fun resetOnPauseAndConnectionChange() {
        for(i in 0..14) read(4*i,charge=1_200_000-i*1000)
        assertEquals(0L,read(80,charge=1_180_000).windowSeconds)
        for(i in 1..14) read(80+4*i,charge=1_180_000-i*1000)
        val connected = meter.sample(140000,"AC","Charging",0,0,1_190_000)
        assertNull(connected.ua)
        assertEquals(0L,connected.windowSeconds)
        for(i in 1..14) meter.sample(140000+4000L*i,"AC","Charging",0,0,1_190_000+i*1000)
        val end = meter.sample(200000,"AC","Charging",0,0,1_205_000)
        assertEquals(900,end.ma)
    }
    @Test fun spikesAndWrongDirectionAreRejected() {
        for(i in 0..14) read(4*i)
        assertNull(read(60,charge=1_200_500).ua)
        assertNull(read(64,charge=75_000).ua)
    }
    private val denied = ShellResult(1,"","cat: Permission denied",103)
    private val missing = ShellResult(1,"","cat: No such file or directory",105)
    private fun ok(s:String) = ShellResult(0,s,"",10)
    private val ledger = object : Ledger {
        override fun entries()= emptyMap<String,String?>()
        override fun remember(data:Map<String,String?>) = error("read-only")
        override fun remove(key:String) = error("read-only")
    }
    @Test fun secondGpuPathWorksWithBlockedDevfreq() = runBlocking {
        val calls = mutableListOf<List<String>>()
        val r = PerfCommands({ a ->
            calls+=a
            when(a) {
                CommandPolicy.gpuReads[1] -> ok("430000000\n")
                CommandPolicy.currentReads[0] -> ok("-330000")
                else -> denied
            }
        },ledger).readSensors()
        assertEquals(CommandPolicy.gpuReads+CommandPolicy.currentReads+listOf(CommandPolicy.gpuBusy),calls)
        assertEquals("430.0 MHz",r.gpuText)
        assertEquals(-330000L,r.results[3].number)
        assertEquals(ReadStatus.DENIED,r.results.first().status)
    }
    @Test fun deniedAndMissingAreDistinct() {
        val args = CommandPolicy.gpuRead
        assertEquals(ReadStatus.DENIED,SensorResult.parse(args,denied).status)
        assertEquals(ReadStatus.MISSING,SensorResult.parse(args,missing).status)
        assertEquals(ReadStatus.ZERO,SensorResult.parse(args,ok("0")).status)
        for(s in listOf("618","-10000000","510000000\n2","3000000000","")) {
            assertEquals(ReadStatus.INVALID,SensorResult.parse(args,ok(s)).status)
        }
        assertNull(SensorReport(CommandPolicy.gpuReads.map{ SensorResult.parse(it,denied) }).best)
    }
    @Test fun checkStopsWhenBridgeIsLost() = runBlocking {
        val r = PerfCommands({ ShellResult(125,"","Disconnected",0) },ledger).readSensors()
        assertEquals(1,r.results.size)
        assertEquals("Disconnected",r.gpuText)
    }
    @Test fun strictReadOnlySensorCommands() {
        (CommandPolicy.gpuReads + CommandPolicy.currentReads).forEach { a ->
            assertTrue(CommandPolicy.allowed(a))
            assertEquals("cat",a.first())
            assertFalse(CommandPolicy.allowed(a+"anything"))
            assertFalse(CommandPolicy.allowed(listOf("cat",a[1]+"/../other")))
            assertFalse(CommandPolicy.allowed(listOf("echo","1",a[1])))
        }
        assertFalse(CommandPolicy.allowed(listOf("cat","/sys/class/kgsl/kgsl-3d0/max_gpuclk")))
    }

    @Test fun rawConflictAndCounterChangeRemainVisible() {
        for(i in 0..10) read(i*4,128,charge=1_530_000)
        val v=read(44,128,charge=1_529_000)
        assertNull(v.ua)
        assertTrue(v.detail.contains("+128"))
        assertEquals(-1000,v.deltaUah)
        assertTrue(sensorReport(v,"Unplugged","Not charging",null).contains("Counter change (µAh) = -1000"))
    }

    @Test fun readFallbackClockAndBusyCounter() = runBlocking {
        val r=PerfCommands({ a -> when(a) {
            CommandPolicy.clockTable -> ok("* 365000000: 42 2")
            CommandPolicy.gpuBusy -> ok("120 400")
            else -> denied
        } },ledger).readSensors()
        assertEquals("365.0 MHz",r.gpuText)
        assertEquals("30.0%",r.busyState)
    }
    @Test fun blockedDeveloperCountersStayUnknown() = runBlocking {
        val r=PerfCommands({ denied },ledger).readSensors()
        assertNull(r.busy)
        assertNull(r.best)
        assertEquals("Restricted",r.busyState)
        assertEquals("Access denied",r.gpuText)
    }
    @Test fun countersNeverAllowArbitraryPaths() {
        listOf(CommandPolicy.gpuBusy,CommandPolicy.clockTable).forEach {
            assertTrue(CommandPolicy.allowed(it))
            assertFalse(CommandPolicy.allowed(it+"-n"))
            assertFalse(CommandPolicy.allowed(listOf("cat",it[1]+"/../other")))
        }
    }
}
