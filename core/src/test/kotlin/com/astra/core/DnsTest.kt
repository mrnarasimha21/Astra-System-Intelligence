package com.astra.core

import java.net.InetAddress
import org.junit.Assert.*
import org.junit.Test

class DnsTest {
    private val req=ShieldDns.query("example.com",123)
    private val q=requireNotNull(ShieldDns.question(req))
    private fun answer(ip:ByteArray)=(ShieldDns.error(req,q,0)+byteArrayOf(0xc0.toByte(),12,0,1,0,1,0,0,0,60,0,4)+ip)
        .apply { this[7]=1 }
    @Test fun stripAdditionalFields() {
        val original=(req+byteArrayOf(0,0,41,4,0,0,0,0,0,0,0)).apply { this[11]=1 }
        assertArrayEquals(req,ShieldDns.minimal(original,q))
        assertEquals(123,q.id)
        assertEquals("example.com",q.name)
    }
    @Test fun blockingAnswers() {
        assertTrue(ShieldDns.answers(answer(ByteArray(4)),q).sinkhole)
        assertFalse(ShieldDns.answers(answer(byteArrayOf(1,2,3,4)),q).sinkhole)
        assertEquals(3,ShieldDns.answers(ShieldDns.error(req,q,3),q).status)
    }
    @Test fun mismatchAndTruncation() {
        val resp=answer(ByteArray(4))
        for(r in listOf(resp.copyOf(resp.size-1),resp.clone().apply { this[0]=1 },resp.clone().apply { this[14]=97 },
            resp.clone().apply { this[q.end+1]=127 },req))
            assertTrue(runCatching { ShieldDns.answers(r,q) }.isFailure)
        assertTrue(ShieldDns.answers(resp.clone().apply { this[2]=0x83.toByte() },q).truncated)
    }
    @Test fun malformedQuestionsRejected() {
        for(n in 0 until req.size) assertNull(ShieldDns.question(req.copyOf(n)))
        for(r in listOf(req.clone().apply { this[12]=0xc0.toByte() },req.clone().apply { this[5]=2 },
            req.clone().apply { this[13]=10 },req.clone().apply { this[2]=0x80.toByte() }))
            assertNull(ShieldDns.question(r))
    }
    @Test fun publicIpBoundary() {
        for(ip in listOf("0.0.0.1","127.0.0.1","100.64.0.1","169.254.169.254","192.0.2.1","198.18.0.1",
            "172.16.0.1","172.31.255.255","10.0.0.1","192.168.1.1","203.0.113.1","224.0.0.1","255.255.255.255","::1"))
            assertFalse(ip,ShieldDns.routableV4(InetAddress.getByName(ip).address))
        assertTrue(ShieldDns.routableV4(byteArrayOf(1,1,1,1)))
    }
    @Test fun datagramRoundtrip() {
        val buf=ByteArray(req.size+28)
        buf[0]=0x45
        buf[3]=buf.size.toByte()
        buf[9]=17
        byteArrayOf(192.toByte(),0,2,1,192.toByte(),0,2,2).copyInto(buf,12)
        buf[20]=40
        buf[23]=53
        buf[25]=(req.size+8).toByte()
        req.copyInto(buf,28)
        val datagram=requireNotNull(ShieldDns.unpack(buf,buf.size))
        val reply=ShieldDns.reply(datagram,ShieldDns.error(req,q,3))
        assertEquals(53,reply[21].toInt())
        assertEquals(40,reply[22].toInt())
        assertEquals(2,reply[15].toInt())
        assertEquals(1,reply[19].toInt())
        fun sum(bytes:ByteArray):Int {
            var value=bytes.toList().chunked(2).sumOf { (it.first().toInt() and 255)*256+((it.getOrNull(1)?.toInt() ?: 0) and 255) }
            while(value>65535) value=value%65536+value/65536
            return value
        }
        assertEquals(65535,sum(reply.copyOf(20)))
        assertEquals(65535,sum(reply.copyOfRange(12,20)+byteArrayOf(0,17,0,reply[25])+reply.copyOfRange(20,reply.size)))
        assertNull(ShieldDns.unpack(buf.clone().apply { this[19]=3 },buf.size))
        assertNull(ShieldDns.unpack(buf.clone().apply { this[9]=6 },buf.size))
    }
}
