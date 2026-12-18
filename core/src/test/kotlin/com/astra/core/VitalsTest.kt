package com.astra.core

import org.junit.Assert.*
import org.junit.Test

class VitalsTest {
    @Test fun busyInterval() {
        assertEquals(25.0,busyPercent("  25  100\n")!!,0.01)
        assertEquals(0.0,busyPercent("0 101")!!,0.01)
        for(s in listOf("1 0","0 0","-1 2","100 80","8%","1 2 3","Permission denied")) assertNull(busyPercent(s))
    }
    @Test fun devfreqOnlyMarkedRowIsActive() {
        val table="From : To\n  180000000: 5 3\n * 430000000: 2 1\n 720000000: 1 7"
        assertEquals(430000000L,activeClock(table))
        assertNull(activeClock(table.replace("*","")))
        assertNull(activeClock(table+"\n*720000000: 4 0"))
        assertNull(activeClock("*300: 123"))
    }
    @Test fun invalidGpuCannotCreateChart() {
        val s=summarize(List(8) { FrameSample(8_000_000,0,16_666_667) }+FrameSample(100,400,-1),2,77)
        assertNull(s.gpu)
        assertEquals(9,s.chart.size)
        assertEquals(8,s.deadlines)
        assertEquals(2,s.dropped)
    }
    @Test fun gpuAndFrameTimesRemainDistinct() {
        val r=summarize((1..100).map { FrameSample(10_000_000,it*10000L,9_000_000) },0,1)
        assertEquals(100,r.missed)
        assertEquals(10.0,r.frames!!.median,0.001)
        assertEquals(.5,r.gpu!!.median,.001)
        assertEquals(.95,r.gpu!!.p95,.001)
        assertEquals(64,r.chart.size)
        assertEquals(1f,r.chart.last())
    }
    @Test fun rejectSentinelsAndInsufficientData() {
        assertNull(timing(listOf(Double.NaN,Double.POSITIVE_INFINITY,-1.0,0.0,6500.0,2.5)))
        assertNull(summarize(listOf(FrameSample(-1,0,0)),1,0).frames)
    }
    private fun image(name:String,dir:String="DCIM/Camera/")=ReviewFile(name,name,1024,1,true,dir)
    @Test fun realmeScreenshotsAndFalsePositives() {
        assertTrue(image("Screenshot_2026-12-18-10-00.jpg").screenshot())
        assertTrue(image("renamed.PNG","Pictures/Screenshots/").screenshot())
        assertFalse(image("screenshot.mp4").screenshot())
        assertFalse(image("vacation.jpeg").screenshot())
    }
    @Test fun avoidDoubleCountingRetainedCopies() {
        val items=listOf("a","b","c","d","e","f").map { image(it) }
        val groups=mapOf("a" to 1,"b" to 1,"c" to 1,"d" to 2,"e" to 2)
        assertEquals(3072L,extraBytes(items,groups))
        assertTrue(Bucket.DUPES.shows(items.first(),groups))
        assertFalse(Bucket.DUPES.shows(items.last(),groups))
    }
    @Test fun exactThresholdAndMetadataRecheck() {
        val item=image("screenshot.png").copy(size=50L*1024*1024)
        assertTrue(Bucket.LARGE.shows(item,emptyMap()))
        assertFalse(Bucket.LARGE.shows(item.copy(size=item.size-1),emptyMap()))
        assertFalse(item.unchanged(item.copy(directory="Pictures/")))
    }
}
