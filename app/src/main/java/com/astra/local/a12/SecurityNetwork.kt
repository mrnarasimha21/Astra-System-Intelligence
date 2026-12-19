package com.astra.local.a12

import android.content.Context
import android.util.AtomicFile
import com.astra.core.ShieldDns
import com.astra.core.ShieldPolicy
import com.astra.core.ThreatIndex
import java.io.*
import java.net.*
import java.security.cert.X509Certificate
import javax.net.ssl.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object SecurityNetwork {
    private const val DNS="https://security.cloudflare-dns.com/dns-query"
    const val FEED="https://phish.co.za/latest/phishing-domains-ACTIVE.txt"
    private fun open(url:String)= (URL(url).openConnection() as HttpsURLConnection).apply {
        connectTimeout=5000
        readTimeout=7000
        instanceFollowRedirects=false
        useCaches=false
        setRequestProperty("User-Agent","Astra/2")
        setRequestProperty("Cache-Control","no-store")
    }
    fun resolve(packet:ByteArray,q:ShieldDns.Question):Pair<ByteArray,ShieldDns.Answers> {
        val req=ShieldDns.minimal(packet,q)
        val conn=open(DNS)
        try {
            conn.requestMethod="POST"
            conn.doOutput=true
            conn.setFixedLengthStreamingMode(req.size)
            conn.setRequestProperty("Content-Type","application/dns-message")
            conn.setRequestProperty("Accept","application/dns-message")
            conn.outputStream.use { it.write(req) }
            check(conn.responseCode==200 && conn.contentType?.substringBefore(';')=="application/dns-message")
            val bytes=conn.inputStream.use { ShieldPolicy.readLimited(it,4068) }
            val result=ShieldDns.answers(bytes,q)
            check(!result.truncated)
            return bytes to result
        } finally { conn.disconnect() }
    }
    fun lookup(host:String):ShieldDns.Answers {
        require(ShieldPolicy.publicName(host))
        val req=ShieldDns.query(host,java.util.concurrent.ThreadLocalRandom.current().nextInt(65536))
        return resolve(req,requireNotNull(ShieldDns.question(req))).second
    }
    fun registration(zone:String):Long? {
        require(registrationZone(zone)==zone)
        val tld=zone.substringAfterLast('.')
        val conn=open("https://rdap.verisign.com/$tld/v1/domain/$zone")
        try {
            conn.setRequestProperty("Accept","application/rdap+json, application/json")
            check(conn.responseCode==200)
            val json=conn.inputStream.use { ShieldPolicy.readLimited(it,524288) }
            return registrationDate(String(json,Charsets.UTF_8),zone)
        } finally { conn.disconnect() }
    }
    suspend fun download():ThreatIndex {
        val job=currentCoroutineContext()
        val conn=open(FEED)
        try {
            conn.readTimeout=15000
            check(conn.responseCode==200 && conn.contentType?.startsWith("text/plain")==true)
            check(conn.contentLengthLong<=24L*1024*1024)
            val started=System.nanoTime()
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { stream ->
                ThreatIndex.parse(stream,System.currentTimeMillis()) {
                    job.ensureActive()
                    check(System.nanoTime()-started<120_000_000_000L)
                }
            }
        } finally { conn.disconnect() }
    }
    data class Preview(val response:Int,val tls:String,val issuer:String,val expiry:Long,
                       val redirect:String?,val hsts:Boolean,val type:String?)

    /** One explicit HTTPS HEAD. The validated address is used directly, with SNI and hostname checks.
     * Never connect to IP literals, local addresses, nonstandard ports, or auto-follow a redirect. */
    fun preview(input:String):Preview {
        val host=requireNotNull(ShieldPolicy.networkHost(input))
        val path=requireNotNull(ShieldPolicy.previewPath(input))
        val result=lookup(host)
        check(result.status==0 && result.addresses.isNotEmpty() && result.addresses.all(ShieldDns::routableV4))
        val address=InetAddress.getByAddress(result.addresses.first())
        Socket().use { raw ->
            raw.connect(InetSocketAddress(address,443),5000)
            raw.soTimeout=5000
            val factory=SSLSocketFactory.getDefault() as SSLSocketFactory
            (factory.createSocket(raw,host,443,true) as SSLSocket).use { tls ->
                tls.soTimeout=5000
                tls.sslParameters=tls.sslParameters.apply {
                    endpointIdentificationAlgorithm="HTTPS"
                    serverNames=listOf(SNIHostName(host))
                }
                tls.startHandshake()
                val session=tls.session
                check(HttpsURLConnection.getDefaultHostnameVerifier().verify(host,session))
                val leaf=session.peerCertificates.first() as X509Certificate
                leaf.checkValidity()
                val request="HEAD $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: Astra/2\r\nConnection: close\r\n\r\n"
                tls.outputStream.apply { write(request.toByteArray(Charsets.US_ASCII)); flush() }
                val reader=tls.inputStream.buffered()
                val bytes=ByteArrayOutputStream()
                val started=System.nanoTime()
                var end=0
                while(end!=0x0d0a0d0a) {
                    check(bytes.size()<32768 && System.nanoTime()-started<8_000_000_000L)
                    val n=reader.read()
                    check(n>=0)
                    end=(end shl 8) or n
                    bytes.write(n)
                }
                val lines=bytes.toString("ISO-8859-1").split("\r\n")
                val status=lines.first().split(" ")
                check(status.first() in listOf("HTTP/1.1","HTTP/1.0"))
                val code=status[1].toInt()
                require(code in 100..599)
                fun header(name:String)=lines.drop(1).singleOrNull { it.startsWith("$name:",true) }
                    ?.substringAfter(':')?.trim()?.takeIf { value -> value.all { it.code in 32..126 } }
                val next=if(code in 300..399) header("Location")?.let { ShieldPolicy.redirect(input,it) } else null
                return Preview(code,session.protocol,leaf.issuerX500Principal.name.take(180),leaf.notAfter.time,
                    next,header("Strict-Transport-Security")!=null,header("Content-Type")?.substringBefore(';')?.take(80))
            }
        }
    }
}

internal object ThreatStore {
    val index=MutableStateFlow(ThreatIndex.empty)
    val busy=MutableStateFlow(false)
    val message=MutableStateFlow("")
    private val lock=Mutex()
    @Volatile private var loaded=false
    private fun file(ctx:Context)=AtomicFile(File(ctx.filesDir,"shield.index"))
    suspend fun load(ctx:Context)=withContext(Dispatchers.IO) {
        lock.withLock {
            if(!loaded) {
                try {
                    index.value=file(ctx).openRead().buffered().let { DataInputStream(it) }.use(ThreatIndex::read)
                } catch(_:FileNotFoundException) {
                    index.value=ThreatIndex.empty
                } catch(_:Exception) { message.value="Saved list unreadable. Download a fresh copy." }
                loaded=true
            }
        }
    }
    suspend fun update(ctx:Context,automatic:Boolean=false)=withContext(Dispatchers.IO) {
        if(!busy.compareAndSet(false,true)) return@withContext
        val prefs=ctx.getSharedPreferences("links",0)
        try {
            message.value=""
            prefs.edit().putLong("attempt",System.currentTimeMillis()).apply()
            val fresh=SecurityNetwork.download()
            ensureActive()
            lock.withLock {
                if(automatic && !prefs.getBoolean("daily",false)) return@withLock
                val f=file(ctx)
                val out=f.startWrite()
                try {
                    fresh.write(DataOutputStream(out.buffered()))
                    f.finishWrite(out)
                } catch(e:Exception) { f.failWrite(out); throw e }
                index.value=fresh
                loaded=true
                message.value="Domain list updated"
            }
        } catch(e:CancellationException) { throw e }
        catch(_:Exception) { message.value="Update failed. Your previous list is unchanged." }
        finally { busy.value=false }
    }
    suspend fun erase(ctx:Context)=withContext(Dispatchers.IO) {
        lock.withLock {
            ctx.getSharedPreferences("links",0).edit().remove("daily").remove("attempt").apply()
            file(ctx).delete()
            index.value=ThreatIndex.empty
            loaded=true
            message.value="Downloaded list erased"
        }
    }
}
