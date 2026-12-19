package com.astra.core

import org.junit.Assert.*
import org.junit.Test

class LinkCheckTest {
    @Test fun cleanPreservesQueryAndFragment() {
        assertEquals("https://example.org/a?x=%2F&x=2#ok",LinkCheck.inspect("https://example.org/a?utm_medium=s&x=%2F&x=2&fbclid=abc#ok").cleaned)
        assertEquals("https://example.org",LinkCheck.inspect("https://example.org?gclid=12").cleaned)
    }
    @Test fun credentials() {
        val r=LinkCheck.inspect("https://bank.example@evil.example/kyc")
        assertEquals("evil.example",r.host)
        assertTrue(r.warnings.size>=2)
    }
    @Test fun boundary() {
        val rules=LinkCheck.rules("# comment\nEXAMPLE.org.\n")
        assertTrue(LinkCheck.inspect("https://sub.example.org",rules).warnings.isNotEmpty())
        assertTrue(LinkCheck.inspect("https://notexample.org",rules).warnings.isEmpty())
    }
    @Test fun rejectInvalid() {
        for(url in listOf("javascript:alert(1)","http://a\\@b","file:///test","https://h:98765","https://exa\u202Emple.org","https://%62ank.org"))
            assertTrue(url,runCatching { LinkCheck.inspect(url) }.isFailure)
    }
    @Test fun encodedInstaller() {
        assertTrue(LinkCheck.inspect("https://example.org/app%2Eapk").warnings.any { "installer" in it })
    }
    @Test fun international() {
        val r=LinkCheck.inspect("https://bücher.example")
        assertTrue(r.host.startsWith("xn--"))
        assertTrue(r.warnings.isNotEmpty())
    }
    @Test fun numericAndShort() {
        for(domain in listOf("0x7f000001","127.0.0.1","[::1]","bit.ly"))
            assertTrue(LinkCheck.inspect("https://$domain").warnings.isNotEmpty())
    }
    @Test fun oldAndPartial() {
        val file=ReviewFile("id","a.part",1,1000,true,"Download/sub/")
        assertTrue(Bucket.OLD.shows(file,emptyMap()))
        assertTrue(Bucket.PARTIAL.shows(file,emptyMap()))
        assertFalse(Bucket.OLD.shows(file.copy(modified=0),emptyMap()))
    }
    @Test fun locationOp() {
        val text="AppOps Service state\nUid u0a44:\nPackage example.app:\nFINE_LOCATION:\nAccess: [fg] 2026-12-19 10:15:00.000"
        val now=java.time.Instant.parse("2026-12-19T10:16:00Z").toEpochMilli()
        assertEquals(1,SensorHistory.parse(text,"FINE_LOCATION",now,java.time.ZoneOffset.UTC).events.size)
        assertTrue(SensorHistory.parse(text,"CAMERA",now,java.time.ZoneOffset.UTC).events.isEmpty())
    }
}
