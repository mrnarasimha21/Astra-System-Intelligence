package com.astra.local.a12

import org.junit.Assert.*
import org.junit.Test

class Alpha6Test {
    private val wire="0,5,267000,430000,267000,430000,360000,267000,330000,267000|267000:500000000,330000:20000000,360000:1000000000,430000:250000000"
    private val clock=requireNotNull(GpuChange.read(wire))
    private val gpu=GpuSample(GpuState.OBSERVED,clock)
    private fun point(i:Int,sample:GpuSample=gpu)=GamePoint(i*15000L,65,34f+i,1,3080,false,576,1804-i*5,sample)

    @Test fun traceWireRoundTrip() {
        assertEquals(wire,clock.encode())
        assertEquals(267000,clock.latest)
        assertEquals(1_770_000_000L,clock.durations.values.sum())
        assertTrue(GpuChange.read(wire.substringBefore('|'))!!.durations.isEmpty())
    }
    @Test fun rejectBadNumericSummary() {
        val first=wire.substringBefore('|')
        for(s in listOf("267000:7000000000","267000:0","330000:-4","600000:11","123:8",
            "267000:1,267000:2","267000:3500000000,330000:3500000000","430000:1|330000:5","invalid"))
            assertNull(GpuChange.read("$first|$s"))
        assertNull(GpuChange.read("0,1,267000,267000,267000,267000|267000:1"))
        assertNull(GpuChange.read("0,1,430000,267000,267000,267000"))
        assertNull(GpuChange.read("0,1,267000,430000,267000,430000"))
        assertNull(GpuChange.read(wire.repeat(50)))
    }
    @Test fun measuredTimeNeverSpansTwoCaptures() {
        val p=listOf(point(0),point(1,GpuSample(GpuState.QUIET)),point(120))
        val session=GameRun(200L,"com.krafton.bgmilite",p)
        assertTrue(session.hasGap)
        val sum=session.clocks.distribution()
        assertEquals(3_540_000_000L,sum.values.sum())
        assertEquals(1_000_000_000L,sum[267000])
    }
    @Test fun retainHistoryAcrossUpgrade() {
        val old="""{"at":17,"pkg":"com.example.app","end":"Saved","samples":[{"ms":15000,"ram":1024,"hi":1500}]}"""
        val run=GameRun.decode(old)
        assertTrue(run.clocks.isEmpty())
        assertEquals(GpuState.OFF,run.points.single().gpu.state)
        assertEquals(1500,run.points.single().highest)
        assertNull(run.peakTemp)
        assertNull(run.peakThermal)
        assertNull(run.phases())
        assertEquals(run,GameRun.decode(run.encode()))
    }
    @Test fun savedSamplesAndGapsRoundTrip() {
        val run=GameRun(351L,"com.krafton.bgmilite",listOf(point(0),point(1,GpuSample(GpuState.LOCKED)),
            point(2,GpuSample(GpuState.DISCONNECTED)),point(3)),"Saved")
        assertEquals(run,GameRun.decode(run.encode()))
        assertTrue(GameRun.decode(run.encode().replace("267000:500000000","267000:-1")).clocks.isEmpty())
    }
    @Test fun emptyDeniedMalformedAndAlternateGpu() {
        fun sample(out:String,err:String="",code:Int=0)=traceSample(ShellResult(code,out,err,5148))
        assertEquals(gpu,sample(wire,"[I] finished trace"))
        assertEquals(GpuState.QUIET,sample("").state)
        assertEquals(GpuState.QUIET,sample("1"+wire.drop(1)).state)
        assertEquals(GpuState.ERROR,sample(wire,"failed",1).state)
        assertEquals(GpuState.ERROR,sample("Invalid trace").state)
        assertEquals(GpuState.ERROR,sample(wire,"Permission denied").state)
        assertEquals(GpuState.ERROR,sample(wire+"\n[output truncated]").state)
    }
    @Test fun phaseAveragesAndMissingGpu() {
        val run=GameRun(44L,"",(0..6).map { if(it<3) point(it,GpuSample(GpuState.QUIET)) else point(it) })
        val (first,last)=run.phases()!!
        assertEquals(35.0,first.batteryC!!,0.001)
        assertEquals(39.0,last.batteryC!!,0.001)
        assertNull(first.gpuMHz)
        assertEquals(267.0,last.gpuMHz!!,0.001)
        assertEquals(1779.0,last.cpuMHz!!,0.001)
        assertNull(run.copy(points=run.points.dropLast(4)).phases())
        assertEquals(1,run.peakThermal)
    }
    @Test fun monitorMarksStaleValues() {
        assertTrue(badgeText(point(1),1200,0).contains("GPU last   267 MHz"))
        assertFalse(badgeText(point(1),1200,30000).contains("267 MHz"))
        assertFalse(badgeText(point(1,GpuSample()),null,0).contains("GPU"))
        assertTrue(badgeText(point(1,GpuSample(GpuState.QUIET)),null,0).contains("GPU last   —"))
    }

    @Test fun hideBadgeWhileAnyAstraWindowIsVisible() {
        val app=ActivityPresence()
        assertFalse(app.state.value)
        app.started()
        assertTrue(app.state.value)
        app.started()
        app.stopped()
        assertTrue(app.state.value)
        app.stopped()
        assertFalse(app.state.value)
        app.stopped()
        app.started()
        assertTrue(app.state.value)
    }
}
