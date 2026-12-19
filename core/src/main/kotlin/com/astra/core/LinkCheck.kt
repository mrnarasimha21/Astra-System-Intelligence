package com.astra.core

import java.net.IDN
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

data class LinkReport(val host:String,val warnings:List<String>,val cleaned:String?)

object LinkCheck {
    private val tracking=setOf("fbclid","gclid","dclid","msclkid","igshid","mc_cid","mc_eid","ttclid")
    private val short=setOf("bit.ly","t.co","tinyurl.com","is.gd","buff.ly","rb.gy","goo.gl","cutt.ly")
    private val control=Regex("""[\p{Cc}\p{Cf}\s\\]""")
    private val numeric=Regex("""(?:0x[a-f0-9]+|[0-9]+)(?:\.(?:0x[a-f0-9]+|[0-9]+)){0,3}""")
    fun domain(raw:String):String {
        require(raw.length in 1..254 && !control.containsMatchIn(raw))
        val value=IDN.toASCII(raw.removeSuffix("."),IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
        require(value.length in 1..253 && value.split('.').all { it.isNotBlank() })
        return value
    }
    fun rules(raw:String):Set<String> {
        val set=raw.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotBlank() }
            .map { domain(it).also { name -> require('.' in name) } }.toSet()
        require(set.size in 1..10000)
        return set
    }
    fun inspect(raw:String,blocked:Set<String> = emptySet()):LinkReport {
        val text=raw.trim()
        require(text.length in 1..8192 && !control.containsMatchIn(text))
        val uri=URI(text)
        val scheme=uri.scheme?.lowercase(Locale.ROOT)
        require(scheme=="https" || scheme=="http")
        val authority=requireNotNull(uri.rawAuthority)
        val dest=authority.substringAfterLast('@')
        val ipv6=dest.startsWith("[")
        val name=if(ipv6) requireNotNull(uri.host) else dest.substringBefore(':')
        val host=if(ipv6) name.lowercase(Locale.ROOT) else domain(name)
        val port=if(ipv6) uri.port else if(':' in dest) dest.substringAfter(':').toInt() else -1
        require(port==-1 || port in 1..65535)
        val warnings=buildList {
            if('@' in authority) add("Disguised destination or embedded credentials before @")
            if(scheme=="http") add("Unencrypted HTTP")
            if(ipv6 || numeric.matches(host)) add("Numeric network address")
            if(name.any { it.code>127 } || host.split('.').any { it.startsWith("xn--") })
                add("Internationalized host. Check the ASCII spelling for lookalikes.")
            if('.' !in host && !ipv6) add("Local or single-label host")
            if(port!=-1 && port!=(if(scheme=="https") 443 else 80)) add("Unusual port $port")
            if(blocked.isNotEmpty() && host.split('.').indices.any { host.split('.').drop(it).joinToString(".") in blocked })
                add("Matches your local blocklist")
            if(short.any { host==it || host.endsWith(".$it") }) add("Short link hides the destination")
            if(host.count { it=='.' }>=4) add("Many subdomains can obscure the destination")
            val decoded=(host+uri.path.orEmpty()+"?"+uri.query.orEmpty()+"#"+uri.fragment.orEmpty()).lowercase(Locale.ROOT)
            if(Regex("""\.(apk|apks|xapk|apkm)(?:[^a-z0-9]|$)""").containsMatchIn(decoded)) add("Possible Android installer download")
            if(listOf("bank","kyc","upi","otp","paytm","phonepe","sbi","hdfc","icici","login","verify","password").any { it in decoded })
                add("Financial or sign-in wording. Verify the address in your banking app before entering credentials.")
            if("https://" in decoded || "http://" in decoded) add("Contains another URL or redirect")
        }
        val query=uri.rawQuery
        val cleaned=if(query!=null && '@' !in authority && !ipv6 && name.all { it.code<128 }) {
            val parts=query.split('&')
            val keep=parts.filterNot {
                val key=URLDecoder.decode(it.substringBefore('='),"UTF-8").lowercase(Locale.ROOT)
                key.startsWith("utm_") || key in tracking
            }
            if(parts.size==keep.size) null else text.substringBefore('?')+
                (if(keep.isEmpty()) "" else "?"+keep.joinToString("&"))+(uri.rawFragment?.let { "#$it" } ?: "")
        } else null
        return LinkReport(host,warnings,cleaned)
    }
}
