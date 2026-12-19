package com.astra.local.a12

import org.junit.Assert.*
import org.junit.Test

class Alpha2Test {
    @Test fun historyPolicy() {
        assertEquals(4,CommandPolicy.historyReads.size)
        for(args in CommandPolicy.historyReads) {
            assertTrue(CommandPolicy.allowed(args))
            assertFalse(CommandPolicy.allowed(args+"anything"))
            assertFalse(CommandPolicy.allowed(args.dropLast(1)+"0"))
        }
        assertFalse(CommandPolicy.allowed(listOf("dumpsys","appops")))
    }
    @Test fun inspectionCannotChangeAppOps() {
        val args=CommandPolicy.auditArgs("com.android.settings","CAMERA")
        assertTrue(CommandPolicy.allowed(args))
        assertFalse(CommandPolicy.allowed(args.map { if(it=="get") "set" else it }))
        assertFalse(CommandPolicy.allowed(args.map { if(it=="0") "10" else it }))
        assertFalse(CommandPolicy.allowed(CommandPolicy.auditArgs("x.y;id","CAMERA")))
        assertFalse(CommandPolicy.allowed(CommandPolicy.auditArgs("x.y","READ_CONTACTS")))
    }
    @Test fun realmeFourSecondsDoesNotInferMilliAmps() {
        val gauge=CurrentMonitor()
        fun point(s:Int,c:Int)=gauge.sample(s*1000L,"Unplugged","Not charging",142,null,c)
        point(0,1126000)
        val start=point(4,1126000)
        assertNull(start.ua)
        assertEquals("Sampling",start.display())
        for(i in 2..14) point(i*4,1126000)
        val changed=point(60,1124000)
        assertEquals(CurrentKind.ESTIMATE,changed.kind)
        assertEquals(-120,changed.ma)
    }
}
