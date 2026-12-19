package com.astra.core

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.Reader
import java.security.MessageDigest
import java.util.Locale

/** Compact local lookup for the ACTIVE domains feed. Exact names only to avoid blocking sibling tenants. */
class ThreatIndex private constructor(val updated:Long,private val entries:LongArray) {
    val size get()=entries.size
    fun contains(host:String):Boolean=size>0 && entries.binarySearch(key(host,MessageDigest.getInstance("SHA-256")))>=0
    fun write(out:DataOutputStream) {
        out.writeInt(MAGIC)
        out.writeLong(updated)
        out.writeInt(entries.size)
        entries.forEach { out.writeLong(it) }
        out.flush()
    }
    companion object {
        private const val MAGIC=0x41535431
        private const val MAX=800000
        val empty=ThreatIndex(0,LongArray(0))
        private fun key(host:String,digest:MessageDigest):Long {
            val bytes=digest.digest(host.toByteArray(Charsets.US_ASCII))
            var k=0L
            for(i in 0..7) k=(k shl 8) or (bytes[i].toLong() and 255)
            return k
        }
        fun read(input:DataInputStream):ThreatIndex {
            require(input.readInt()==MAGIC)
            val at=input.readLong()
            val count=input.readInt()
            require(count in 1..MAX && at>0)
            val entries=LongArray(count) { input.readLong() }
            require(input.read()==-1)
            return ThreatIndex(at,entries)
        }
        fun parse(reader:Reader,now:Long,tick:()->Unit={}):ThreatIndex {
            val digest=MessageDigest.getInstance("SHA-256")
            var buf=LongArray(4096)
            var used=0
            var lines=0
            var total=0
            val line=StringBuilder()
            fun accept() {
                val host=line.toString().trim().lowercase(Locale.ROOT).removeSuffix(".")
                line.clear()
                if(host.isBlank() || host.startsWith('#')) return
                lines++
                if(host.length>253 || '.' !in host || host.any { it !in 'a'..'z' && it !in '0'..'9' && it!='-' && it!='.' }) return
                if(host.startsWith('.') || ".." in host || host.substringAfterLast('.').none { it in 'a'..'z' }) return
                require(used<MAX)
                if(used==buf.size) buf=buf.copyOf(minOf(MAX,buf.size*2))
                buf[used++]=key(host,digest)
            }
            val chunk=CharArray(16384)
            while(true) {
                tick()
                val n=reader.read(chunk)
                if(n<0) break
                total+=n
                require(n>0 && total<=24*1024*1024)
                for(i in 0 until n) {
                    if(chunk[i]=='\n') accept()
                    else {
                        require(line.length<4096)
                        line.append(chunk[i])
                    }
                }
            }
            if(line.isNotEmpty()) accept()
            require(used>=1000 && used>=lines*.9)
            buf.sort(0,used)
            var count=1
            for(i in 1 until used) if(buf[i]!=buf[count-1]) buf[count++]=buf[i]
            require(count>=1000)
            return ThreatIndex(now,buf.copyOf(count))
        }
    }
}
