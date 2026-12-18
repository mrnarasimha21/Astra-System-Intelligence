package com.astra.core

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private val phone=DeviceProfile("realme","RMX2170L1",31,true,true,"RMX2170_11_F.25","")
    @Test fun matchesTarget() {
        assertTrue(phone.f25)
        assertTrue(phone.eligible)
        assertTrue(phone.copy(model="rmx2170",manufacturer="Realme").eligible)
        assertFalse(phone.copy(model="RMX21700").eligible)
    }
    @Test fun otherBuildsCannotWrite() {
        for(p in listOf(phone.copy(sdk=26),phone.copy(sdk=32),phone.copy(manufacturer="Other"),
            phone.copy(releaseBuild=false),phone.copy(ownerApp=false))) {
            assertFalse(p.eligible)
            assertEquals("Restricted",p.access(true,true,true).last().status)
        }
    }
    @Test fun requiresAllAuthorizations() {
        for(i in 0..7) assertEquals(i==7,phone.access(i and 1!=0,i and 2!=0,i and 4!=0).last().status=="Ready")
    }
    @Test fun thermalGuard() {
        assertEquals("Needs Android 10",phone.copy(sdk=26).access(false,false,false)[1].status)
        assertEquals("Needs Android 11",phone.copy(sdk=29).access(false,false,false)[2].status)
    }
    @Test fun frameStatistics() {
        val r=FrameRun.from(List(92){16_666_667L}+List(8){33_333_334L},60f)!!
        assertEquals(16.67,r.medianMs,.01)
        assertEquals(33.33,r.p95Ms,.01)
        assertEquals(8.0,r.latePercent,.01)
        assertEquals(0,FrameRun.from(List(30){25_000_000L},60f)!!.slow)
    }
    @Test fun missingFrameData() {
        assertNull(FrameRun.from(listOf(1L),60f))
        assertNull(FrameRun.from(List(20){1L},Float.NaN))
        assertNull(FrameRun.from(List(20){0L},60f))
    }
    @Test fun processCpu() {
        val one=ProcessSample(4000,2000)
        assertNull(one.usageSince(null))
        assertEquals(150.0,ProcessSample(8000,8000).usageSince(one)!!,.001)
        assertNull(ProcessSample(24000,9000).usageSince(one))
        assertNull(ProcessSample(8000,1000).usageSince(one))
    }
    @Test fun activityBoundaries() {
        val events=ActivityHistory(100,200,2)
        listOf(91L,100L,125L,125L,200L,202L).forEach { events.record("a.b",it,ActivityKind.RESUMED) }
        events.record(null,180L,ActivityKind.STOPPED)
        assertEquals(listOf(200L,125L), events.recent().map { it.at })
    }
    @Test fun permissionRequestsAreDistinctFromGrants() {
        val row=AuditRow("com.sample.app","Example",setOf(Access.MIC),setOf(Access.CAMERA,Access.MIC))
        assertTrue(row.matches(Access.MIC,"EXAMPLE"))
        assertFalse(row.matches(Access.CAMERA,"sample"))
        assertFalse(row.matches(null,"absent"))
    }
}
