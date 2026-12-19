package com.astra.local.a12

import org.junit.Assert.*
import org.junit.Test

class ReportsTest {
    private val a=Mark(1,1,2,10,null,"AC",false,false,200000,1)
    private val b=a.copy(wall=900001,elapsed=900001,pct=40,charge=800000,awake=90001)
    private val s=Session(TestKind.CHARGE,a,b)
    @Test fun counterScale() {
        assertEquals(2000.0,requireNotNull(s.capacity()),0.001)
        assertNull(s.copy(end=b.copy(pct=20)).capacity())
        assertNull(s.copy(end=b.copy(charge=100000)).capacity())
    }
    @Test fun suspendGuard() {
        assertEquals(90.0,requireNotNull(s.suspendPercent()),0.001)
        assertNull(s.copy(end=b.copy(boot=5)).suspendPercent())
        assertNull(s.copy(end=b.copy(awake=null)).suspendPercent())
    }
}
