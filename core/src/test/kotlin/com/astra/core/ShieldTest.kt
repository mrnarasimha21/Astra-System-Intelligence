package com.astra.core

import org.junit.Assert.*
import org.junit.Test
import java.io.*

class ShieldTest {
    @Test fun publicDomainsOnly() {
        assertEquals("example.com",ShieldPolicy.networkHost("https://EXAMPLE.com:443/a?key=value"))
        for(h in listOf("example.com:8080","example.com:80","evil@site.com","127.0.0.1","0x7f.0.0.0x1",
            "[::1]","10.0.2.2","example.local","test","corp.internal","a..test","bücher.org"))
            assertNull(h,ShieldPolicy.networkHost("https://$h/"))
    }
    @Test fun onlyDeliberatePaths() {
        assertEquals("/abc-12",ShieldPolicy.previewPath("https://example.org/abc-12"))
        for(s in listOf("http://example.org/","https://example.org/#secret","https://example.org/a?key=s",
            "https://example.org/%61","https://example.org//x","https://user@example.org/","https://example.org:1234/x"))
            assertNull(s,ShieldPolicy.previewPath(s))
    }
    @Test fun redirectIsData() {
        val start="https://example.org/a"
        assertEquals("https://example.org/next",ShieldPolicy.redirect(start,"/next"))
        assertNull(ShieldPolicy.redirect(start,"javascript:alert(1)"))
        assertNull(ShieldPolicy.redirect(start,"/unsafe\r\nheader: bad"))
    }
    @Test fun duplicatePaymentFields() {
        val link="upi://pay?pa=a%40bank&am=12.50&cu=INR&pn=Demo%20User"
        assertEquals(ShieldPolicy.Payment("a@bank","Demo User","12.50"),ShieldPolicy.payment(link))
        for(bad in listOf("&PA=b@bank","&am=50","&tn=%E2%80%AE","&cu=USD","#fragment"))
            assertTrue(runCatching { ShieldPolicy.payment(link+bad) }.isFailure)
    }
    @Test fun rejectAmbiguousPayments() {
        for(s in listOf("upi://pay?pa=x","upi://pay?pa=x@y&am=-1","upi://pay?pa=x@y&cu=USD",
            "upi://pay?pa=x@y&am=1.333","upi://evil?pa=x@y","upi://pay?pa=x@y&pn=a%0Db"))
            assertTrue(runCatching { ShieldPolicy.payment(s) }.isFailure)
    }
    @Test fun messagesAndLookalikes() {
        val links=ShieldPolicy.extract("KYC: https://sbi.bank.in.fake.example/path and upi://pay?pa=x@y")
        assertEquals(2,links.size)
        assertTrue(ShieldPolicy.warnings("","sbi.bank.in.fake.example").isNotEmpty())
        assertTrue(ShieldPolicy.warnings("","onlinesbi.sbi.bank.in").isEmpty())
        assertTrue(ShieldPolicy.warnings("OTP expires now",null).isNotEmpty())
    }
    @Test fun digestAndLimits() {
        val data="abc".toByteArray()
        val hash="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(hash,ShieldPolicy.digest(data))
        assertEquals("Exact match",ShieldPolicy.comparison(hash.uppercase(),hash))
        assertEquals("Different file",ShieldPolicy.comparison("0".repeat(64),hash))
        assertArrayEquals(data,ShieldPolicy.readLimited(data.inputStream(),3))
        assertTrue(runCatching { ShieldPolicy.readLimited(data.inputStream(),2) }.isFailure)
    }
    @Test fun indexRoundTrip() {
        val raw=(1..2000).joinToString("\n") { "host$it.example" }+"\nHOST42.EXAMPLE\n# ignore"
        val index=ThreatIndex.parse(raw.reader(),100)
        val bytes=ByteArrayOutputStream()
        index.write(DataOutputStream(bytes))
        val copy=ThreatIndex.read(DataInputStream(bytes.toByteArray().inputStream()))
        assertEquals(2000,copy.size)
        assertTrue(copy.contains("host42.example"))
        assertFalse(copy.contains("other.host42.example"))
        assertFalse(copy.contains("host0.example"))
        assertEquals(100L,copy.updated)
    }
    @Test fun badListsFail() {
        for(raw in listOf("", "<html>not a list</html>", "a".repeat(5000), "one.example\n".repeat(2000)))
            assertTrue(runCatching { ThreatIndex.parse(raw.reader(),100) }.isFailure)
        assertTrue(runCatching { ThreatIndex.read(DataInputStream(ByteArray(20).inputStream())) }.isFailure)
    }
}
