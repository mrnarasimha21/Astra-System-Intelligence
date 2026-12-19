package com.astra.core

import org.junit.Assert.*
import org.junit.Test

class UsageTest {
    private val top="""
        Tasks: 177 total
        800%cpu 400%user 0%nice 200%sys 200%idle 0%iow
          PID USER         %CPU  RES[NAME]
         1234 u0_a12        20.0  10M first
        Tasks: 177 total
        800%cpu  41%user 5%nice 34%sys 680%idle 40%iow
          PID USER        [%CPU] RES NAME
         3210 u0_a12       108.7  60M example.a
          777 u0_a8          0.1   8M example.b:worker
          461 system         2.0 7.4M example.c
    """.trimIndent()
    private val states="""
        Proc # 5: fg     T/A/TOP  LCMN  t: 0 3210:example.a/u0a12 (top-activity)
        Proc #16: cch+65 b/ /CEM  ----  t: 0 777:example.b:worker/u0a8 (cached)
        Proc # 8: fg     F/ /SVC  ----  t: 0 461:wrong.process/u0a6 (service)
    """.trimIndent()
    @Test fun lastIntervalAndPidNameJoin() {
        val report=Usage.top(top,states,12)
        assertEquals(10.0,report.load!!,0.001)
        assertEquals(listOf("example.a","example.c","example.b:worker"),report.rows.map { it.name })
        assertEquals(108.7,report.rows.first().cpu,0.001)
        assertEquals("Top",report.rows.first().state)
        assertEquals("7.4M",report.rows[1].resident)
        assertEquals("Unclassified",report.rows[1].state)
        assertFalse(report.rows[1].background)
        assertTrue(report.rows.last().background)
    }
    @Test fun noMadeUpCpu() {
        assertNull(Usage.top("Permission denied","",1).load)
        assertTrue(Usage.top(top.substringBefore("first"),states,1).rows.isEmpty())
        assertTrue(Usage.top(top,"",10).rows.none { it.background })
        assertEquals(3,Usage.top(top.replace("[%CPU] RES NAME","%CPU RES[NAME]"),states,12).rows.size)
    }
    @Test fun deltasExcludeIdleWaitAndGuest() {
        val a=Usage.ticks("cpu 4 0 3 3 1 0 0 0 0 0\ncpu0 2 0 3 0")
        val b=Usage.ticks("cpu 5 0 4 8 4 0 0 0 30 10\ncpu0 4 0 3 0\ncpu1 100 2 1 1")
        val sample=Usage.load(a,b,4)!!
        assertEquals(20.0,sample.total,0.01)
        assertEquals(mapOf("cpu0" to 100.0),sample.cores)
        assertNull(Usage.load(b,a,5))
        assertNull(Usage.load(a,a,6))
        assertTrue(Usage.ticks("cpu 1 2 NaN 1\ncpu 4 3 -2 1\nintr 4 2 2 1").isEmpty())
    }
    @Test fun uidEnergyOnlyOnce() {
        val rows=Usage.power("""
            9,10043,l,pwi,uid,1.2,0,0,0
            9,10043,l,pwi,uid,1.2
            9,10065,l,pwi,uid,23.015,1,0,0
            9,0,l,pwi,screen,12.4
            9,999,l,pwi,uid,11.1
            9,10056,u,pwi,uid,15
            9,10057,l,pwi,uid,-10
            9,10058,l,pwi,uid,NaN
            9,10059,l,pwi,uid,Infinity
            9,110045,l,pwi,uid,30
        """)
        assertEquals(listOf(Estimate(10065,23.015),Estimate(10043,1.2)),rows)
    }

    private fun varint(n:Int):ByteArray=if(n<128) byteArrayOf(n.toByte())
        else byteArrayOf((n or 128).toByte())+varint(n ushr 7)
    private fun number(field:Int,n:Int)=varint(field*8)+varint(n)
    private fun child(field:Int,data:ByteArray)=varint(field*8+2)+varint(data.size)+data
    private fun packet(time:Int,khz:Int,tag:Int=332,id:Int=0):ByteArray {
        val evt=number(1,time)+number(2,937)+child(tag,number(1,id)+number(2,khz))
        return child(1,child(1,number(1,5)+child(2,evt)))
    }
    @Test fun gpuEventsSortedOnlyFromCorrectPath() {
        val bytes=packet(300,490000)+packet(100,345000)+packet(2,230000,tag=55)+packet(30,999999999)+
            packet(200,640000)+packet(60,222000,id=1)+child(2,packet(600,544000))
        val events=GpuTrace.parse(bytes)
        assertEquals(listOf(222000,345000,640000,490000),events.map { it.khz })
        // The malformed clock event suppresses time attribution without discarding other readings.
        val line="0,3,345000,640000,490000,345000,640000,490000"
        assertEquals(line,GpuTrace.summary(bytes).lines().last())
        assertEquals(line+"|345000:100,640000:100",
            GpuTrace.summary(packet(300,490000)+packet(100,345000)+packet(200,640000)))
    }
    @Test fun rejectMalformedOrOversizedTraces() {
        assertThrows(IllegalArgumentException::class.java) { GpuTrace.parse(byteArrayOf(10,44,2)) }
        assertThrows(IllegalArgumentException::class.java) { GpuTrace.parse(ByteArray(GpuTrace.MAX_BYTES+1)) }
        assertThrows(IllegalArgumentException::class.java) { GpuTrace.parse(ByteArray(11) { -1 }) }
        assertTrue(GpuTrace.parse(packet(25,0)).isEmpty())
        assertTrue(GpuTrace.parse(child(1,child(5,byteArrayOf(1,2)))).isEmpty())
    }

    @Test fun oneWindowHasNoAssumedHeadOrTail() {
        fun at(t:Long,k:Int=267000)=GpuTrace.Event(t,0,k)
        val e=listOf(at(100L),at(130L,430000),at(190L),at(230L,310000))
        assertEquals(mapOf(267000 to 70L,430000 to 60L),GpuTrace.intervals(e))
        assertTrue(GpuTrace.intervals(e.take(1)).isEmpty())
        assertTrue(GpuTrace.intervals(e.reversed()).isEmpty())
        assertTrue(GpuTrace.intervals(listOf(e.first(),e.last().copy(gpu=1))).isEmpty())
        assertTrue(GpuTrace.intervals(e+at(6000000000L)).isEmpty())
    }
    @Test fun lossAndZeroValuesInvalidateTiming() {
        val series=packet(900,430000)+packet(250,267000)
        val loss=child(1,child(1,number(3,1)))
        assertFalse(GpuTrace.summary(series+loss).contains("|"))
        assertFalse(GpuTrace.summary(series+packet(500,0)).contains("|"))
        assertFalse(GpuTrace.summary(packet(30,267000)).contains("|"))
        assertTrue(GpuTrace.summary(series).endsWith("|267000:650"))
    }
}
