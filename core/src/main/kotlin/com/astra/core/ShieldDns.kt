package com.astra.core

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.util.Locale

/** Bounded DNS wire codec for the one-question packets emitted by Android's resolver. */
object ShieldDns {
    data class Question(val id:Int,val name:String,val type:Int,val end:Int)
    data class Answers(val status:Int,val addresses:List<ByteArray>,val truncated:Boolean) {
        val sinkhole get()=addresses.any { ip -> ip.all { it==0.toByte() } }
    }

    private fun ByteArray.u(i:Int)=get(i).toInt() and 255
    private fun ByteArray.word(i:Int)=(u(i) shl 8) or u(i+1)
    private fun ByteArray.write16(i:Int,n:Int) {
        this[i]=(n ushr 8).toByte()
        this[i+1]=n.toByte()
    }

    fun query(name:String,id:Int,type:Int=1):ByteArray {
        val out=ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            require(name.length in 1..253 && type in 1..65535)
            for(n in intArrayOf(id,256,1,0,0,0)) d.writeShort(n)
            name.split('.').forEach {
                require(it.length in 1..63 && it.all { ch -> ch.code in 33..126 })
                d.writeByte(it.length)
                d.writeBytes(it)
            }
            d.writeByte(0)
            d.writeShort(type)
            d.writeShort(1)
        }
        return out.toByteArray()
    }

    private fun readQuestion(b:ByteArray,response:Boolean):Question {
        require(b.size in 17..65535 && b.word(4)==1)
        require(b.u(2) and 0xf8 == if(response) 128 else 0)
        var i=12
        val name=StringBuilder()
        while(true) {
            val n=b.u(i++)
            if(n==0) break
            require(n<=63 && i+n<=267 && i+n<=b.size)
            if(name.isNotEmpty()) name.append('.')
            repeat(n) {
                val ch=b.u(i++).toChar()
                require(ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch=='-' || ch=='_')
                name.append(ch)
            }
        }
        require(name.length in 1..253 && b.word(i+2)==1 && b.word(i)>0)
        return Question(b.word(0),name.toString().lowercase(Locale.ROOT),b.word(i),i+4)
    }

    fun question(b:ByteArray):Question?=runCatching { readQuestion(b,false) }.getOrNull()

    /** Preserve question case and ID. Strip EDNS client metadata and additional sections. */
    fun minimal(original:ByteArray,q:Question):ByteArray =
        original.copyOf(q.end).apply {
            write16(2,0x0100)
            fill(0,6,12)
        }

    fun error(original:ByteArray,q:Question,rcode:Int):ByteArray =
        minimal(original,q).apply { write16(2,0x8180 or (rcode and 15)) }

    fun answers(b:ByteArray,q:Question):Answers {
        require(readQuestion(b,true)==q)
        val count=b.word(6)
        require(count<=512)
        val ips=mutableListOf<ByteArray>()
        var i=q.end
        repeat(count) {
            // Skip a wire name without following pointers. No untrusted recursion.
            while(true) {
                val n=b.u(i++)
                if(n==0) break
                if(n>=192) {
                    require(((n and 63)*256+b.u(i++))<i-2)
                    break
                }
                require(n<=63)
                i+=n
            }
            val type=b.word(i)
            val cls=b.word(i+2)
            val len=b.word(i+8)
            i+=10
            require(i+len<=b.size)
            if(cls==1 && ((type==1 && len==4) || (type==28 && len==16))) ips+=b.copyOfRange(i,i+len)
            i+=len
        }
        return Answers(b.u(3) and 15,ips,b.u(2) and 2!=0)
    }

    fun routableV4(ip:ByteArray):Boolean {
        if(ip.size!=4) return false
        val a=ip.u(0)
        val b=ip.u(1)
        val c=ip.u(2)
        if(a==0 || a==10 || a==127 || a>=224 || a==100 && b in 64..127 ||
            a==169 && b==254 || a==172 && b in 16..31 ||
            a==192 && (b==168 || b==0 || b==88 && c==99) ||
            a==198 && (b in 18..19 || b==51 && c==100) || a==203 && b==0 && c==113) return false
        return InetAddress.getByAddress(ip).isSiteLocalAddress.not()
    }

    private fun checksum(b:ByteArray,start:Int,len:Int,seed:Int=0):Int {
        var sum=seed
        var i=start
        while(i+1<start+len) {
            sum+=b.word(i)
            i+=2
        }
        if(i<start+len) sum+=b.u(i)*256
        while(sum>65535) sum=(sum and 65535)+(sum ushr 16)
        return sum xor 65535
    }

    data class Datagram(val origin:ByteArray,val port:Int,val wire:ByteArray,val q:Question)
    const val resolver="192.0.2.2"
    private val destination=byteArrayOf(192.toByte(),0,2,2)
    fun unpack(packet:ByteArray,n:Int):Datagram? {
        if(n !in 45..minOf(packet.size,4096) || packet.u(0)!=0x45 || packet.word(2)!=n ||
            packet.word(6) and 0x3fff!=0 || packet.u(9)!=17 || packet.word(22)!=53 ||
            packet.word(20)==0 || packet.word(24)!=n-20 ||
            !packet.copyOfRange(16,20).contentEquals(destination)) return null
        val wire=packet.copyOfRange(28,n)
        val q=question(wire) ?: return null
        return Datagram(packet.copyOfRange(12,16),packet.word(20),wire,q)
    }

    /** IPv4 and UDP checksums include an odd final byte and the UDP pseudo-header. */
    fun reply(frame:Datagram,answer:ByteArray):ByteArray {
        require(answer.size in 17..4068 && frame.origin.size==4)
        val out=ByteArray(28+answer.size)
        val len=answer.size+8
        out[0]=0x45
        out[8]=64
        out[9]=17
        out.write16(2,out.size)
        destination.copyInto(out,12)
        frame.origin.copyInto(out,16)
        out.write16(10,checksum(out,0,20))
        out.write16(20,53)
        out.write16(22,frame.port)
        out.write16(24,len)
        answer.copyInto(out,28)
        val udp=checksum(out,12,len+8,17+len)
        out.write16(26,if(udp==0) 65535 else udp)
        return out
    }
}
