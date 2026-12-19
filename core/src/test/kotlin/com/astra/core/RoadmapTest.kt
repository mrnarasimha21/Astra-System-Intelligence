package com.astra.core

import org.junit.Assert.*
import org.junit.Test

class RoadmapTest {
    private val sample=Checkpoint(1L,70,false,32.0,0,55,36,false)

    @Test fun cpuDeterministic() {
        val seed=CpuWork.batch(.6)
        assertTrue(seed in 0.0..2.0)
        assertEquals(seed,CpuWork.batch(.6),0.0)
        assertNotEquals(seed,CpuWork.batch(.1),0.0)
    }
    @Test fun rateAndMedian() {
        assertEquals(16.384,CpuWork.rate(1000,1000000000),.00001)
        assertEquals(3.0,CpuWork.median(listOf(8.0,1.0,3.0)),0.0)
        assertEquals(2.0,CpuWork.median(listOf(1.0,3.0)),0.0)
        assertTrue(runCatching { CpuWork.rate(1,0) }.isFailure)
    }
    @Test fun rulesAreDataOnly() {
        val policy=Limits(38,30,18,6)
        assertEquals(policy,Limits.parse(policy.pack()))
        for(s in listOf("","astra-rules-v1,41,30,10,8,other","astra-rules-v1,46,20,10,6","astra-rules-v1,-1,1,1,1","https://example.com"))
            assertTrue(runCatching { Limits.parse(s) }.isFailure)
    }
    @Test fun unavailableIsUnknown() {
        assertTrue(Limits().check(sample.copy(battery=null,charging=null,temp=null,thermal=null,memory=null,disk=null)).isEmpty())
        assertTrue(Limits().check(sample.copy(battery=15,charging=true)).isEmpty())
        assertEquals(5,Limits().check(sample.copy(battery=15,temp=41.0,thermal=2,memory=4,disk=2)).size)
    }
    @Test fun baselineAndCsv() {
        assertEquals(3,HealthRules.compare(sample.copy(temp=37.0,memory=30,disk=27),sample).size)
        assertEquals(8,sample.csv().split(',').size)
        assertEquals(8,HealthRules.HEADER.split(',').size)
    }
    @Test fun outliersNeedComparablePowerSamples() {
        val recent=(1L..8L).map { sample.copy(at=it) }
        val current=sample.copy(at=12,temp=39.0,memory=10)
        assertTrue(HealthRules.anomalies(current,recent.drop(1)).isEmpty())
        assertTrue(HealthRules.anomalies(current.copy(charging=true),recent).isEmpty())
        assertEquals(2,HealthRules.anomalies(current,recent).size)
        assertTrue(HealthRules.anomalies(current.copy(at=1),recent).isEmpty())
    }
}
