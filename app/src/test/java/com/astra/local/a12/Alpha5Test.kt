package com.astra.local.a12

import com.astra.core.GpuTrace
import org.junit.Assert.*
import org.junit.Test

class Alpha5Test {
    private fun point(index:Int)=GamePoint(index*15000L,80-index/10,33.25f,1,3500,false,575,1804)
    private val game=GameRun(123L,"com.example.game",(0..40).map(::point),"Saved")
    @Test fun recorderPersistsScalarsAndNulls() {
        assertEquals(game,GameRun.decode(game.encode()))
        val missing=game.copy(points=listOf(point(0).copy(level=null,temp=null,plugged=null,lowest=null,highest=null,thermal=null)))
        assertEquals(missing,GameRun.decode(missing.encode()))
        assertNull(missing.delta)
    }
    @Test fun observedRatesOnly() {
        assertEquals(-4,game.delta)
        assertEquals(24.0,game.hourly!!,0.001)
        assertNull(game.copy(points=game.points.dropLast(1)).hourly)
        assertNull(game.copy(points=game.points.map { it.copy(plugged=true) }).hourly)
        assertNull(game.copy(points=game.points.map { it.copy(plugged=null) }).hourly)
        val gap=game.copy(points=listOf(point(0),point(40)))
        assertTrue(gap.hasGap)
        assertNull(gap.hourly)
        assertNull(game.copy(points=game.points.dropLast(1)+point(40).copy(level=85)).hourly)
    }
    @Test fun boundedDiagnosticCommands() {
        CommandPolicy.diagnosticReads.forEach {
            assertTrue(CommandPolicy.allowed(it))
            assertFalse(CommandPolicy.allowed(it+"extra"))
            assertEquals(10L,CommandPolicy.timeout(it))
        }
        assertFalse(CommandPolicy.allowed(listOf("dumpsys","batterystats","--reset")))
        assertFalse(CommandPolicy.allowed(listOf("dumpsys","batterystats","--checkin")))
        assertFalse(CommandPolicy.allowed(listOf("cat","/proc/1/status")))
        assertFalse(CommandPolicy.allowed(CommandPolicy.frequencyTrace.dropLast(1)+"/sdcard/trace"))
        assertEquals(1,Regex("ftrace_events:").findAll(GpuTrace.CONFIG).count())
        assertTrue(GpuTrace.CONFIG.contains("power/gpu_frequency"))
    }
    @Test fun numericSeriesOnly() {
        val gpu=GpuChange.read("0,3,300000,650000,330000,300000,650000,330000")!!
        assertEquals(650000,gpu.peak)
        assertEquals(3,gpu.recent.size)
        assertNull(GpuChange.read("Access denied"))
        assertNull(GpuChange.read("1,2,0,0,0,0"))
        assertNull(GpuChange.read("0,1,800000000,800000000,800000000,800000000"))
    }
}
