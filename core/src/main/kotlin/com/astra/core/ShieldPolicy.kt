package com.astra.core

import java.net.IDN
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import java.security.MessageDigest
import java.io.InputStream
import java.io.ByteArrayOutputStream

/** All parsing here is local. A successful parse never authorizes an outbound connection. */
object ShieldPolicy {
    private val hidden=Regex("""[\p{Cc}\p{Cf}]""")
    private val domainLabel=Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
    private val reserved=setOf("localhost","test","invalid","example","internal","local","lan","home","arpa","onion","corp","alt")
    private val links=Regex("""(?i)\b(?:https?://|upi://)[^\s<>"']+""")
    fun extract(text:String)=links.findAll(text).map { it.value.trimEnd('.',',',';',')',']','!') }
        .distinct().take(6).toList()

    fun within(host:String,zone:String)=host==zone || host.endsWith(".$zone")
    fun matches(host:String,list:Set<String>):Boolean {
        var name=host
        while(name.isNotEmpty()) {
            if(name in list) return true
            name=name.substringAfter('.',"")
        }
        return false
    }
    fun publicName(name:String):Boolean {
        if(name.length !in 3..253 || '.' !in name) return false
        val top=name.substringAfterLast('.')
        return top !in reserved && top.any { it in 'a'..'z' } && !top.matches(Regex("0x[0-9a-f]+")) &&
            name.split('.').all { domainLabel.matches(it) }
    }

    /** Reject ambiguous authorities. Online inspection accepts only literal ASCII DNS names. */
    fun networkHost(input:String):String?=runCatching {
        val text=input.trim()
        val r=LinkCheck.inspect(text)
        val u=URI(text)
        require(publicName(r.host))
        require(u.rawAuthority.equals(r.host,true) || u.rawAuthority.equals(r.host+if(u.scheme.equals("https",true)) ":443" else ":80",true))
        require(u.host.equals(r.host,true))
        r.host
    }.getOrNull()

    fun previewPath(input:String):String? {
        if(networkHost(input)==null) return null
        val u=URI(input.trim())
        if(!u.scheme.equals("https",true) || u.rawQuery!=null || u.rawFragment!=null) return null
        return u.rawPath.ifEmpty { "/" }.takeIf { it.length<=512 && it.matches(Regex("[A-Za-z0-9/._~-]+")) && !it.startsWith("//") }
    }
    fun redirect(input:String,location:String):String?=runCatching {
        require(location.length in 1..2048 && location.none { it.code !in 33..126 })
        val next=URI(input.trim()).resolve(location).toString()
        LinkCheck.inspect(next)
        next
    }.getOrNull()

    fun warnings(text:String,host:String?):List<String> = buildList {
        val copy=text.lowercase(Locale.ROOT)
        if(hidden.containsMatchIn(text.replace("\n","").replace("\r",""))) add("Invisible formatting can disguise a link or payee.")
        if(host!=null) {
            val plain=IDN.toUnicode(host).lowercase(Locale.ROOT)
                .replace('ѕ','s').replace('і','i').replace('с','c').replace('а','a')
                .replace('о','o').replace('е','e').replace('р','p').replace('1','i').replace('0','o')
                .filter { it in 'a'..'z' }
            for((word,zone) in listOf("sbi" to "sbi.bank.in","hdfc" to "hdfc.bank.in","phonepe" to "phonepe.com","paytm" to "paytm.com")) {
                if(word in plain && !within(host,zone)) add("Possible ${word.uppercase(Locale.ROOT)} lookalike. The host is outside $zone. Verify through the official app.")
            }
        }
        if(listOf("kyc","electricity","parcel","courier","customs","refund","lottery","prize","cashback","account blocked","disconnected").any { it in copy })
            add("Payment or delivery lure. Check the request directly with the provider.")
        if(listOf("otp","cvv","upi pin","remote access","screen share","anydesk","password").any { it in copy })
            add("Sensitive access request. Keep codes, PINs and your screen private.")
        if("upi://" in copy && !copy.trim().startsWith("upi://pay?")) add("Payment link inside a message. Inspect the recipient separately.")
    }

    data class Payment(val id:String,val label:String?,val amount:String?)
    fun payment(input:String):Payment {
        require(input.length in 1..8192)
        val u=URI(input.trim())
        require(u.scheme.equals("upi",true) && u.rawAuthority.equals("pay",true) && u.rawPath.isNullOrEmpty() && u.fragment==null)
        val params=mutableMapOf<String,String>()
        fun decode(v:String)=URLDecoder.decode(v,"UTF-8").also { require(!hidden.containsMatchIn(it) && '\uFFFD' !in it) }
        requireNotNull(u.rawQuery).split('&').forEach {
            val key=decode(it.substringBefore('=')).lowercase(Locale.ROOT)
            require(key !in params && '=' in it)
            params[key]=decode(it.substringAfter('='))
        }
        val id=requireNotNull(params["pa"])
        require(id.matches(Regex("""[a-zA-Z0-9._-]{1,128}@[a-zA-Z0-9.-]{1,64}""")))
        require((params["cu"] ?: "INR")=="INR")
        val am=params["am"]
        if(am!=null) require(am.matches(Regex("""[0-9]{1,12}(?:\.[0-9]{1,2})?""")))
        val label=params["pn"]
        require((label?.length ?: 0)<=100)
        return Payment(id,label,am)
    }

    fun hex(b:ByteArray):String {
        val digits="0123456789abcdef"
        return buildString { for(byte in b) { append(digits[(byte.toInt() and 255) ushr 4]); append(digits[byte.toInt() and 15]) } }
    }

    fun digest(data:ByteArray)=hex(MessageDigest.getInstance("SHA-256").digest(data))
    fun comparison(expected:String,observed:String):String {
        val e=expected.trim().lowercase(Locale.ROOT)
        return when {
            !e.matches(Regex("[0-9a-f]{64}")) -> "Enter all 64 hex digits"
            e==observed -> "Exact match"
            else -> "Different file"
        }
    }

    fun readLimited(stream:InputStream,limit:Int):ByteArray {
        val buffer=ByteArray(8192)
        val out=ByteArrayOutputStream()
        while(true) {
            val n=stream.read(buffer)
            if(n<0) break
            require(n>0 && out.size()+n<=limit)
            out.write(buffer,0,n)
        }
        return out.toByteArray()
    }
}
