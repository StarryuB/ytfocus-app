package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * Failure injection against the buffered HTTP/1.1 relay: a fake TLS origin misbehaves in one way per
 * connection. What the user sees must be a complete HTTP answer (the real one, or a clean 502 page)
 * within a bounded time, a non-idempotent request must never be sent twice, and the next request must work.
 */
class RelayLimitsTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private class Req(val method: String, val path: String, val body: ByteArray, val inp: java.io.InputStream? = null, val len: Int = 0, val head: String = "", val cut: Boolean = false)
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val hits = AtomicInteger()
    private val script = ConcurrentLinkedQueue<(SSLSocket, Req) -> Unit>()
    @Volatile private var running = true

    private fun ctxFor(san: String): Pair<SSLContext, SSLContext> {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$san")
        val now = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now), Date(now - 60000), Date(now + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private))
            .let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        val srv = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        val cli = SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
        return srv to cli
    }

    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }
    private fun ok(s: SSLSocket, text: String = "ok", keep: Boolean = true) {
        val o = s.outputStream
        o.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${text.length}\r\n${if (keep) "" else "Connection: close\r\n"}\r\n$text".toByteArray()); o.flush()
    }

    @Before fun up() {
        val (s, c) = ctxFor("www.youtube.com"); serverCtx = s; clientCtx = c
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream)
                        val behavior = script.poll()
                        while (true) {
                            val head = readHead(inp) ?: break
                            val line = head.substringBefore("\r\n")
                            val len = Regex("(?i)content-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                            val big = len > 4 * 1024 * 1024; val cu = Regex("(?i)\\r\\ntransfer-encoding:\\s*chunked").containsMatchIn(head); var body = ByteArray(if (big || cu) 0 else len); var got = 0; var cut = false
                            while (!big && !cu && got < len) { val r = inp.read(body, got, len - got); if (r < 0) break; got += r }
                            if (!big && !cu && got < len) { cut = true; body = body.copyOf(got) }   /* a cut upload: keep what arrived and say it was cut */
                            if (cu) body = dechunkUp(inp) { cut = true }
                            hits.incrementAndGet()
                            val req = Req(line.substringBefore(' '), line.substringAfter(' ').substringBefore(' '), body, if (big) inp else null, len, head, cut)
                            if (behavior == null) { val m = "script exhausted: more origin requests than scripted behaviors"; w(ssl, "HTTP/1.1 500 Internal Server Error\r\nContent-Type: text/plain\r\nContent-Length: ${m.length}\r\nConnection: close\r\n\r\n$m"); break } else { behavior(ssl, req); break }
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    /** The fake origin reads a chunked request body (the relay now sends one when a chunked upload found no budget room). */
    private fun dechunkUp(inp: java.io.InputStream, onCut: () -> Unit): ByteArray {
        val o = java.io.ByteArrayOutputStream()
        fun line(): String? { val sb = StringBuilder(); while (true) { val c = inp.read(); if (c < 0) return null; if (c == '\n'.code) return sb.toString(); if (c != '\r'.code) sb.append(c.toChar()) } }
        while (true) {
            val ln = line(); if (ln == null) { onCut(); return o.toByteArray() }
            val n = ln.substringBefore(';').trim().toInt(16)
            if (n == 0) { while (true) { val l = line(); if (l == null) { onCut(); break }; if (l.isEmpty()) break }; return o.toByteArray() }
            val bb = ByteArray(n); var g = 0
            while (g < n) { val r = inp.read(bb, g, n - g); if (r < 0) { onCut(); return o.toByteArray() }; g += r }
            o.write(bb); line()
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    /* 10 s, not the relay default 600 ms: on a loaded or cold test JVM a fake-origin read can gap past 600 ms; the relay then retries on a fresh connection, the extra accept burns a scripted behavior, and late flows get the harness default. The totals (HEAD 15 s, BODY/STREAM 120 s) and the test joins still bound everything. */
    private fun pool(trustFake: Boolean = true, rt: Int = 10_000) = TrackedPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { if (trustFake) clientCtx.socketFactory else SSLSocketFactory.getDefault() as SSLSocketFactory },
        readTimeoutMs = rt
    )
    private val injected = AtomicInteger()
    private val injecting = HtmlProcessor { h, _, _ -> injected.incrementAndGet(); h.replace("</head>", "<!--INJ--></head>").replace("CARDMARK", "CARDREWRITTEN") }

    private class Out(val bytes: ByteArray, val ms: Long, val threw: Throwable?) {
        val text get() = String(bytes, Charsets.ISO_8859_1)
        val status get() = text.substringBefore("\r\n")
        val body get() = String(clientBody(bytes), Charsets.ISO_8859_1)
    }
    private fun relay(pool: OriginPool, req: String): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val t0 = System.currentTimeMillis()
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool, injecting) } catch (e: Throwable) { err = e } }
        th.join(com.ytfocus.app.Slow.ms(20_000))
        assertFalse("relay must end in bounded time", th.isAlive)
        return Out(out.toByteArray(), System.currentTimeMillis() - t0, err)
    }
    private val get = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
    private fun post(body: String) = "POST /youtubei/v1/comment/create_comment HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${body.length}\r\n\r\n$body"


    private val PAGE = "<!doctype html><html><head><title>t</title></head><body>hello</body></html>"
    private fun count(s: String, n: String) = s.windowed(n.length).count { it == n }
    private fun hdr(o: Out, name: String): String? = o.text.substringBefore("\r\n\r\n").split("\r\n").drop(1).firstOrNull { it.startsWith("$name:", true) }?.substringAfter(':')?.trim()
    /** A complete answer: either a clean 502 page, or a status line plus a body exactly as long as its Content-Length. */
    private fun assertWellFormed(o: Out, what: String) {
        assertTrue("$what: well-formed status line, got '${o.status.take(60)}'", Regex("HTTP/1\\.1 [1-5]\\d\\d( .*)?").matches(o.status))
        if (!clientIsChunked(o.bytes)) {
        val cl = hdr(o, "Content-Length")?.toIntOrNull()
        assertNotNull("$what: Content-Length present", cl)
        assertEquals("$what: body length equals Content-Length", cl, o.body.toByteArray(Charsets.ISO_8859_1).size)
        }
        assertNull("$what: relay must not throw", o.threw)
    }
    private fun w(s: SSLSocket, text: String) { s.outputStream.write(text.toByteArray(Charsets.ISO_8859_1)); s.outputStream.flush() }
    private fun htmlResp(extra: String = "", body: String = PAGE) = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n${extra}Content-Length: ${body.toByteArray().size}\r\n\r\n$body"
    private fun gz(b: ByteArray) = java.io.ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { it.write(b) } }.toByteArray()

    private val rt = Runtime.getRuntime()
    private fun used() = rt.totalMemory() - rt.freeMemory()
    private open class Counting : java.io.OutputStream() {
        var n = 0L; val crc = java.util.zip.CRC32(); val head = java.io.ByteArrayOutputStream()
        private val keep = java.io.ByteArrayOutputStream()   /* capped capture: enough to hold a whole budget-skipped passthrough (compressed page + head) for validation */
        override fun write(b: Int) { crc.update(b); n++; if (head.size() < 1024) head.write(b); if (keep.size() < KEEP_CAP) keep.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { crc.update(b, off, len); n += len; if (head.size() < 1024) head.write(b, off, minOf(len, 1024 - head.size())); if (keep.size() < KEEP_CAP) keep.write(b, off, minOf(len, KEEP_CAP - keep.size())) }
        val headText get() = String(head.toByteArray(), Charsets.ISO_8859_1)
        /** The captured bytes after the head; complete only when the whole answer fit under KEEP_CAP (a rewritten page does not, a budget-skipped passthrough does). */
        fun capturedBody(): ByteArray { val b = keep.toByteArray(); val s = String(b, Charsets.ISO_8859_1); val i = s.indexOf("\r\n\r\n"); return if (i < 0) ByteArray(0) else b.copyOfRange(i + 4, b.size) }
        companion object { const val KEEP_CAP = 150_000 }
    }
    /** Runs [n] relays in parallel into counting sinks; returns (peak heap growth in MB, sinks, errors incl. OOM). */
    private fun parallel(n: Int, req: String, p: OriginPool = pool(), inj: HtmlProcessor = injecting): Triple<Long, List<Counting>, List<Throwable>> {
        System.gc(); Thread.sleep(200)
        val base = used(); val peak = java.util.concurrent.atomic.AtomicLong(base); val run = java.util.concurrent.atomic.AtomicBoolean(true)
        val sampler = thread(isDaemon = true) { while (run.get()) { System.gc(); peak.set(maxOf(peak.get(), used())); Thread.sleep(100) } }   /* gc first: the budget is about the live set, not churn between collections */
        val sinks = List(n) { Counting() }; val errs = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val ths = sinks.map { s -> thread { try { Http1.relay(BufferedInputStream(req.toByteArray().inputStream()), s, "www.youtube.com", p, inj) } catch (t: Throwable) { errs.add(t) } } }
        ths.forEach { it.join(120_000) }
        run.set(false); sampler.join(60_000)
        return Triple((peak.get() - base) / (1 shl 20), sinks, errs)
    }
    private fun gzOfBigHtml(mb: Int): ByteArray {
        val o = java.io.ByteArrayOutputStream(); val z = java.util.zip.GZIPOutputStream(o)
        z.write("<!doctype html><html><head><title>big</title></head><body>".toByteArray())
        val blk = ("<p>" + "lorem ipsum dolor sit amet ".repeat(40) + "</p>\n").toByteArray()
        repeat(mb * 1024 * 1024 / blk.size) { z.write(blk) }
        z.write("</body></html>".toByteArray()); z.close(); return o.toByteArray()
    }
    private fun sendBig(s: SSLSocket, head: String, total: Long, fill: Byte = 'a'.code.toByte()) {
        val o = s.outputStream; o.write(head.toByteArray(Charsets.ISO_8859_1))
        val blk = ByteArray(64 * 1024) { fill }; var left = total
        while (left > 0) { val k = minOf(left, blk.size.toLong()).toInt(); o.write(blk, 0, k); left -= k }
        o.flush()
    }

    @Test fun fortyMbGzipHtmlTimesEightStaysInMemoryBudgetAndPassesThroughUntouched() {
        val z = gzOfBigHtml(40)
        repeat(8) { script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Encoding: gzip\r\nContent-Length: ${z.size}\r\n\r\n".toByteArray() + z); s.outputStream.flush() } }
        val (mb, sinks, errs) = parallel(8, get)
        println("gz40x8: gzip ${z.size} B, peak heap growth $mb MB, max heap ${rt.maxMemory() shr 20} MB, errors ${errs.map { it.javaClass.simpleName }}")
        assertTrue("no OutOfMemoryError or exception: $errs", errs.isEmpty())
        assertTrue("8 x 40 MB decompressed HTML must not need ${mb} MB of heap (budget 150)", mb < 150)
        for ((i, s) in sinks.withIndex()) { val d = "sink $i: head=${s.headText.take(80).replace("\r\n", "|")} n=${s.n} gz=${z.size}"; assertTrue("status $d", s.headText.startsWith("HTTP/1.1 200 OK")); assertTrue("a page over the rewrite cap keeps flowing (head injected, rest streamed as is); $d", s.headText.contains("Content-Encoding", true)); assertTrue("body size $d", s.n > z.size) }
    }
    @Test fun bigNonHtmlBodiesAreStreamedNotBuffered() {
        val total = 30L * 1024 * 1024
        repeat(4) { script.add { s, _ -> sendBig(s, "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: $total\r\n\r\n", total) } }
        val (mb, sinks, errs) = parallel(4, get)
        println("stream30x4: peak heap growth $mb MB, errors $errs")
        assertTrue(errs.isEmpty())
        for (s in sinks) assertTrue("client got every byte: ${s.n}", s.n > total && s.n < total + 400)
        assertTrue("4 x 30 MB must be streamed (heap growth $mb MB, budget 120)", mb < 120)
    }
    @Test fun bigChunkedNonHtmlIsStreamedAndStaysValidChunkedFraming() {
        val chunks = 160; val per = 64 * 1024
        repeat(2) { script.add { s, _ ->
            val o = s.outputStream; o.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp4\r\nTransfer-Encoding: chunked\r\n\r\n".toByteArray())
            val blk = ByteArray(per) { 'c'.code.toByte() }
            repeat(chunks) { o.write("${per.toString(16)}\r\n".toByteArray()); o.write(blk); o.write("\r\n".toByteArray()) }
            o.write("0\r\n\r\n".toByteArray()); o.flush() } }
        System.gc(); Thread.sleep(200); val base = used(); val peak = java.util.concurrent.atomic.AtomicLong(base); val run = java.util.concurrent.atomic.AtomicBoolean(true)
        val sampler = thread(isDaemon = true) { while (run.get()) { System.gc(); peak.set(maxOf(peak.get(), used())); Thread.sleep(100) } }   /* gc first: the budget is about the live set, not churn between collections */
        val out = ByteArrayOutputStream(); val p = pool()
        Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), out, "www.youtube.com", p, injecting)
        run.set(false); sampler.join(60_000)
        val bytes = out.toByteArray(); val txt = String(bytes, 0, minOf(bytes.size, 400), Charsets.ISO_8859_1)
        assertTrue(txt.startsWith("HTTP/1.1 200 OK")); assertFalse("no Content-Length on a chunked stream", txt.substringBefore("\r\n\r\n").contains("Content-Length", true))
        val hdrEnd = String(bytes, Charsets.ISO_8859_1).indexOf("\r\n\r\n") + 4
        val body = Http1.readChunked(BufferedInputStream(bytes.copyOfRange(hdrEnd, bytes.size).inputStream()))
        assertEquals("de-chunked size", (chunks * per).toLong(), body.size.toLong())
        val mb = (peak.get() - base) / (1 shl 20); println("chunked10MB: peak heap growth $mb MB (the test holds the 10 MB result itself)")
        assertTrue("streamed: growth $mb MB", mb < 120)
    }
    @Test fun endlessBodyWithoutLengthIsStreamedNotBufferedToExhaustion() {
        val total = 80L * 1024 * 1024
        script.add { s, _ -> sendBig(s, "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n\r\n", total); s.close() }
        val (mb, sinks, errs) = parallel(1, get)
        println("eof80: peak heap growth $mb MB, got ${sinks[0].n} B, errors $errs")
        assertTrue(errs.isEmpty()); assertTrue("client got all 80 MB: ${sinks[0].n}", sinks[0].n >= total)
        assertTrue("an 80 MB close-delimited body must not be held in memory (growth $mb MB, budget 120)", mb < 120)
    }
    @Test fun smallHtmlStillInjectedOnceAndLargeChunkedHtmlOverTheCapPassesThrough() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${PAGE.length}\r\n\r\n$PAGE") }
        val o = relay(pool(), get); assertEquals(1, count(o.body, "<!--INJ-->"))
        val big = 9L * 1024 * 1024
        script.add { s, _ -> sendBig(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: $big\r\n\r\n", big, 'h'.code.toByte()) }
        val (_, sinks, errs) = parallel(1, get)
        assertTrue(errs.isEmpty()); assertTrue("9 MB page is passed through whole: ${sinks[0].n}", sinks[0].n >= big)
        assertFalse("a page over the 6 MB rewrite cap is not injected", sinks[0].headText.contains("INJ"))
    }
    /* ytf-mem5: 7 MiB is over the new 6 MiB cap (it was held and injected under the old 8 MiB cap): passed through whole, not injected. RED on mem4 by reading, not run. */
    @Test fun sevenMiBHtmlPageIsOverTheSixMiBCapAndPassesThroughUninjected() {
        val big = 7L * 1024 * 1024
        script.add { s, _ -> sendBig(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: $big\r\n\r\n", big, 'h'.code.toByte()) }
        val (_, sinks, errs) = parallel(1, get)
        assertTrue(errs.isEmpty()); assertTrue("7 MB page is passed through whole: ${sinks[0].n}", sinks[0].n >= big)
        assertFalse("not injected", sinks[0].headText.contains("INJ"))
    }

    // ---------- client goes away in the middle of its request ----------
    private fun halfClose(name: String, raw: String) {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(raw.toByteArray().inputStream()), out, "www.youtube.com", pool(), injecting) } catch (e: Throwable) { err = e } }
        th.join(com.ytfocus.app.Slow.ms(10_000)); assertFalse("$name: bounded", th.isAlive)
        assertEquals("$name: a request that never completed must not reach the origin", 0, hits.get())
        println("halfclose $name: threw=${err?.javaClass?.simpleName} wrote=${out.size()} B")
        assertNull("$name: relay returns quietly when the client is gone, got $err", err)
    }
    @Test fun clientHalfClosesInTheMiddleOfItsHead() = halfClose("head", "GET /feed HTTP/1.1\r\nHost: www.youtu")
    @Test fun clientHalfClosesInTheMiddleOfItsBody() = halfClose("body", "POST /x HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 100\r\n\r\n0123456789")
    @Test fun clientHalfClosesInTheMiddleOfAChunk() = halfClose("chunk", "POST /x HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n20\r\nabc")
    @Test fun clientHalfClosesRightAfterTheRequestLine() = halfClose("line", "GET /feed HTTP/1.1\r\n")

    // ---------- origin TLS: a bad certificate must end in a clean 502, never a hang or a page from a wrong server ----------
    private class Issued(val key: java.security.PrivateKey, val cert: java.security.cert.X509Certificate)
    private fun issue(cn: String, issuer: Issued?, ca: Boolean, notBefore: Long, notAfter: Long, san: String? = null): Issued {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val subj = org.bouncycastle.asn1.x500.X500Name("CN=$cn")
        val b = JcaX509v3CertificateBuilder(issuer?.let { org.bouncycastle.asn1.x500.X500Name(it.cert.subjectX500Principal.name) } ?: subj,
            BigInteger.valueOf(System.nanoTime()), Date(notBefore), Date(notAfter), subj, kp.public)
            .addExtension(Extension.basicConstraints, true, BasicConstraints(ca))
        if (san != null) b.addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
        val c = JcaX509CertificateConverter().getCertificate(b.build(JcaContentSignerBuilder("SHA256withRSA").build((issuer?.key ?: kp.private))))
        return Issued(kp.private, c)
    }
    private fun useChain(chain: List<Issued>, root: Issued) {
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", chain[0].key, charArrayOf(), chain.map { it.cert }.toTypedArray()) }
        serverCtx = SSLContext.getInstance("TLS").apply { init(KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("r", root.cert) }
        clientCtx = SSLContext.getInstance("TLS").apply { init(null, TrustManagerFactory.getInstance("PKIX").apply { init(ts) }.trustManagers, null) }
    }
    private fun expectBadGateway(what: String) {
        val o = relay(pool(), get)
        assertEquals("$what: clean 502 page", "HTTP/1.1 502 Bad Gateway", o.status); assertNull(o.threw)
        assertTrue("$what: fails fast (${o.ms} ms)", o.ms < com.ytfocus.app.Slow.ms(10_000)); assertEquals("$what: no HTTP request reached the untrusted server", 0, hits.get())
    }
    @Test fun expiredOriginCertificateIsA502() {
        val now = System.currentTimeMillis(); val root = issue("Root", null, true, now - 864000000, now + 864000000)
        val leaf = issue("leaf", root, false, now - 172800000, now - 86400000, "www.youtube.com")
        useChain(listOf(leaf), root); expectBadGateway("expired leaf")
    }
    @Test fun chainMissingItsIntermediateIsA502() {
        val now = System.currentTimeMillis(); val root = issue("Root", null, true, now - 864000000, now + 864000000)
        val inter = issue("Inter", root, true, now - 864000000, now + 864000000)
        val leaf = issue("leaf", inter, false, now - 86400000, now + 86400000, "www.youtube.com")
        useChain(listOf(leaf), root); expectBadGateway("missing intermediate")
    }
    @Test fun chainWithItsIntermediateIsAccepted() {
        val now = System.currentTimeMillis(); val root = issue("Root", null, true, now - 864000000, now + 864000000)
        val inter = issue("Inter", root, true, now - 864000000, now + 864000000)
        val leaf = issue("leaf", inter, false, now - 86400000, now + 86400000, "www.youtube.com")
        useChain(listOf(leaf, inter), root)
        script.add { s, _ -> ok(s) }   /* was the harness default: the script queue is loud when empty now */
        val o = relay(pool(), get); assertEquals("HTTP/1.1 200 OK", o.status); assertEquals(1, hits.get())
    }
    @Test fun certificateForAnotherHostnameIsA502() {
        val now = System.currentTimeMillis(); val root = issue("Root", null, true, now - 864000000, now + 864000000)
        val leaf = issue("leaf", root, false, now - 86400000, now + 86400000, "evil.example")
        useChain(listOf(leaf), root); expectBadGateway("wrong hostname")
    }
    @Test fun originThatNeverAnswersTheTlsHandshakeEndsInBoundedTime() {
        val dead = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        try {
            val p = TrackedPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", dead.localPort) }, sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 600)
            val o = relay(p, get)
            assertEquals("HTTP/1.1 502 Bad Gateway", o.status); assertTrue("bounded: ${o.ms} ms", o.ms < com.ytfocus.app.Slow.ms(15_000))
        } finally { dead.close() }
    }

    /* ---- lane/tail-budget: chunked HTML tails, 8 flows, tail budget shared by the whole proxy ---- */
    private fun chunkedHtml(s: SSLSocket, tailMb: Int) {
        val o = s.outputStream
        o.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nTransfer-Encoding: chunked\r\n\r\n".toByteArray())
        fun ch(b: ByteArray) { o.write("${b.size.toString(16)}\r\n".toByteArray()); o.write(b); o.write("\r\n".toByteArray()) }
        ch("<!doctype html><html><head><title>t</title></head><body><script>window.ytInitialData = {\"a\":\"CARDMARK-first\"};</script>".toByteArray())
        val blk = ByteArray(64 * 1024) { 'x'.code.toByte() }
        repeat(tailMb * 16) { ch(blk) }
        ch("CARDMARK-last</body></html>".toByteArray())
        o.write("0\r\n\r\n".toByteArray()); o.flush()
    }
    private fun dechunk(o: Out): String {
        val t = o.text; val hdrEnd = t.indexOf("\r\n\r\n") + 4
        return String(Http1.readChunked(BufferedInputStream(o.bytes.copyOfRange(hdrEnd, o.bytes.size).inputStream())), Charsets.ISO_8859_1)
    }
    @Test fun tailUnderCapIsRewrittenAndBudgetIsReleased() {
        script.add { s, _ -> chunkedHtml(s, 2) }
        val bt = dechunk(relay(pool(), get))
        assertEquals("head injected once", 1, count(bt, "<!--INJ-->"))
        assertEquals("tail rewritten (first and last marker)", 2, count(bt, "CARDREWRITTEN"))
        assertEquals("no budget left held", 0L, TailBudget.inUse())
    }
    @Test fun tailOverCapIsStreamedWholeAndBudgetIsReleased() {
        script.add { s, _ -> chunkedHtml(s, 6) }
        val bt = dechunk(relay(pool(), get))
        assertEquals(1, count(bt, "<!--INJ-->")); assertEquals(0, count(bt, "CARDREWRITTEN")); assertEquals(2, count(bt, "CARDMARK"))
        assertTrue("every byte arrives: ${bt.length}", bt.length >= 6 * 1024 * 1024)
        assertEquals(0L, TailBudget.inUse())
    }
    @Test fun exhaustedBudgetStreamsUnrewrittenAndNothingIsLost() {
        val old = TailBudget.LIMIT
        try {
            TailBudget.LIMIT = 256 * 1024
            script.add { s, _ -> chunkedHtml(s, 2) }
            val bt = dechunk(relay(pool(), get))
            assertEquals("head still injected once", 1, count(bt, "<!--INJ-->"))
            assertEquals("tail not rewritten when the budget is gone", 0, count(bt, "CARDREWRITTEN"))
            assertTrue("every byte arrives: ${bt.length}", bt.length >= 2 * 1024 * 1024)
            assertEquals(0L, TailBudget.inUse())
        } finally { TailBudget.LIMIT = old }
    }
    @Test fun tail6MbTimesEightStaysUnderTheSharedBudget() {
        repeat(8) { script.add { s, _ -> chunkedHtml(s, 6) } }
        val (mb, sinks, errs) = parallel(8, get)
        println("tailbudget 6MBx8: peak heap growth $mb MB, errors ${errs.map { it.javaClass.simpleName }}, lowest sink ${sinks.minOf { it.n }}")
        assertTrue("no error: $errs", errs.isEmpty())
        for (s in sinks) { assertTrue("each client gets every byte: ${s.n}", s.n >= 6L * 1024 * 1024); assertEquals("head injected once", 1, count(s.headText, "<!--INJ-->")) }
        assertEquals(0L, TailBudget.inUse())
    }
    /** Same 8 x 6 MB scenario in a child JVM with -Xmx64m (the unit-test JVM has a much bigger heap). */
    @Test fun tail6MbTimesEightSurvivesA64MbHeap() {
        val java = System.getProperty("java.home") + "/bin/java"
        val p = ProcessBuilder(java, "-Xmx64m", "-cp", System.getProperty("java.class.path"), "com.ytfocus.app.proxy.LowHeapMain", "tail6MbTimesEightStaysUnderTheSharedBudget")
            .redirectErrorStream(true).start()
        val txt = p.inputStream.bufferedReader().readText()
        val code = p.waitFor()
        println("child -Xmx64m: exit $code ${txt.lines().filter { it.contains("tailbudget") || it.contains("FAIL") }.joinToString(" | ")}")
        assertEquals("child JVM with -Xmx64m: $txt", 0, code)
    }

    /* ---- lane/mem-realdoc: the real 517 KB search document, 20 flows at once, real rewrite (JsonFilter + payload) ---- */
    private fun realDocGz(): ByteArray = RelayLimitsTest::class.java.getResourceAsStream("/real-search-m.html.gz")!!.readBytes()
    /** The decoded origin document: what a budget-skipped passthrough must still carry, byte for byte. */
    private fun realDocRaw(): ByteArray = java.util.zip.GZIPInputStream(realDocGz().inputStream()).readBytes()
    /** Size of the unrewritten answer: the decoded document plus the payload that goes in at </head> (a page the gate skipped is exactly this big; a rewritten one is smaller). */
    private fun realUnrewrittenSize(): Int = realDocRaw().size + realPayload.toByteArray(Charsets.UTF_8).size
    private val realPayload = "<style id=\"ytf-css\">" + "x".repeat(9000) + "</style><script id=\"ytf-js\">" + "y".repeat(40000) + "</script>\n"
    private val realInjector = HtmlProcessor { h, _, _ ->
        com.ytfocus.app.inject.PageInjector.splice(com.ytfocus.app.inject.EmbeddedJson.rewriteVar(h, "ytInitialData") { com.ytfocus.app.inject.JsonFilter.processInitialData(it) }, realPayload)
    }
    /** GC time (ms) and count so far; (0, 0) when java.lang.management is not on the test classpath. */
    private fun gcInfo(): Pair<Long, Long> = try {
        val beans = Class.forName("java.lang.management.ManagementFactory").getMethod("getGarbageCollectorMXBeans").invoke(null) as List<*>
        val ci = Class.forName("java.lang.management.GarbageCollectorMXBean")
        val tm = ci.getMethod("getCollectionTime"); val cm = ci.getMethod("getCollectionCount")
        Pair(beans.sumOf { maxOf(0L, tm.invoke(it) as Long) }, beans.sumOf { maxOf(0L, cm.invoke(it) as Long) })
    } catch (_: Throwable) { Pair(0L, 0L) }
    @Test fun realDocTimesTwentyStaysUnderTheBudget() {
        val oldCfg = com.ytfocus.app.inject.FilterConfig.current
        com.ytfocus.app.inject.FilterConfig.update(com.ytfocus.app.inject.Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = listOf("freecodecamp")))
        val z = realDocGz()
        try {
        repeat(20) { script.add { s, _ -> s.outputStream.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip\r\nContent-Length: ${z.size}\r\n\r\n").toByteArray() + z); s.outputStream.flush() } }
        val (gc0, gn0) = gcInfo()
        val t0 = System.nanoTime()
        val (mb, sinks, errs) = parallel(20, get, pool(), realInjector)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("realdoc20: maxHeap ${rt.maxMemory() shr 20} MB, peak heap growth $mb MB, gc ${gcInfo().first - gc0} ms in ${gcInfo().second - gn0} runs, wall $ms ms, errors ${errs.map { it.javaClass.simpleName }}, sink bytes min/max ${sinks.minOf { it.n }}/${sinks.maxOf { it.n }}, skips ${BodyBudget.skips.get()}")
        assertTrue("no OutOfMemoryError or exception: $errs", errs.isEmpty())
        /* a flow the body budget refuses sends the page as it came: gzip, every byte, still a working page (the designed
           skip, BodyBudget.skips). A big heap must never refuse (strict); the 64 MB child may (a GC pause can outlast the
           150 ms budget wait), and then each short sink is validated as a complete passthrough instead. */
        val allowSkips = System.getProperty("ytf.allowBudgetSkips") == "1"
        for ((i, k) in sinks.withIndex()) {
            assertTrue("sink $i status ${k.headText.take(60)} LAST=${Http1.lastFailure}", k.headText.startsWith("HTTP/1.1 200 OK"))
            if (k.n > 300_000) continue
            assertTrue("sink $i got a short page (${k.n} bytes) and no skip is allowed here LAST=${Http1.lastFailure}", allowSkips)
            assertTrue("sink $i skipped page keeps Content-Encoding: gzip LAST=${Http1.lastFailure}", k.headText.contains("Content-Encoding: gzip"))
            val dec = java.util.zip.GZIPInputStream(k.capturedBody().inputStream()).readBytes()
            assertEquals("sink $i passthrough decodes to the whole document LAST=${Http1.lastFailure}", realDocRaw().size, dec.size)
            assertTrue("sink $i passthrough is byte-identical to the origin document LAST=${Http1.lastFailure}", dec.contentEquals(realDocRaw()))
        }
        if (!allowSkips) assertEquals("no budget skips on a big heap", 0L, BodyBudget.skips.get())
        assertEquals(0L, TailBudget.inUse()); assertEquals(0L, BodyBudget.inUse())
        } finally { com.ytfocus.app.inject.FilterConfig.update(oldCfg) }
    }
    /** The same 20 x real document in a child JVM with -Xmx64m. */
    @Test fun realDocTimesTwentySurvivesA64MbHeap() {
        val java = System.getProperty("java.home") + "/bin/java"
        /* a GC pause on 64 MB can outlast the 150 ms budget wait: the child may skip (the designed passthrough), the parent may not */
        val p = ProcessBuilder(java, "-Xmx64m", "-Dytf.allowBudgetSkips=1", "-cp", System.getProperty("java.class.path"), "com.ytfocus.app.proxy.LowHeapMain", "realDocTimesTwentyStaysUnderTheBudget")
            .redirectErrorStream(true).start()
        val txt = p.inputStream.bufferedReader().readText()
        val code = p.waitFor()
        println("child -Xmx64m realdoc20: exit $code ${txt.lines().filter { it.contains("realdoc20") || it.contains("FAIL") }.joinToString(" | ")}")
        assertEquals("child JVM with -Xmx64m: $txt", 0, code)
    }

    /* ---- rewrite gate: at most RewriteGate.LIMIT rewrites at once; the others get their page as it is, at once ---- */
    private val getIframe = "GET /results?search_query=a HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: iframe\r\n\r\n"
    private val getDoc = "GET /results?search_query=a HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n"
    @Test fun realDocTimesTwentyAtMostSixRewriteAtOnce() {
        val oldCfg = com.ytfocus.app.inject.FilterConfig.current
        com.ytfocus.app.inject.FilterConfig.update(com.ytfocus.app.inject.Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = listOf("freecodecamp")))
        val z = realDocGz()
        repeat(20) { script.add { s, _ -> s.outputStream.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip\r\nContent-Length: ${z.size}\r\n\r\n").toByteArray() + z); s.outputStream.flush() } }
        val entered = AtomicInteger(); val maxSeen = AtomicInteger()
        val oldHook = RewriteGate.onEnter; val oldLimit = RewriteGate.LIMIT
        com.ytfocus.app.inject.InjectEvidence.tracker.reset()
        try {
            RewriteGate.LIMIT = 6
            /* the hook runs with the place taken: holding it for a second makes the 20 flows overlap */
            RewriteGate.onEnter = { n -> entered.incrementAndGet(); maxSeen.updateAndGet { m -> maxOf(m, n) }; Thread.sleep(1000) }
            val t0 = System.currentTimeMillis()
            val (_, sinks, errs) = parallel(20, getIframe, pool(), realInjector)
            val ms = System.currentTimeMillis() - t0
            val full = realUnrewrittenSize()
            val skippedSinks = sinks.count { it.n >= full }
            val snap = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis())
            println("rewritegate20: entered ${entered.get()} max at once ${maxSeen.get()} skippedSinks $skippedSinks pageSkipped ${snap.pageSkipped} wall $ms ms errors ${errs.map { it.javaClass.simpleName }}")
            assertTrue("no error: $errs", errs.isEmpty())
            assertTrue("never more than 6 rewrites at once: ${maxSeen.get()}", maxSeen.get() <= 6)
            assertTrue("the gate was used", entered.get() >= 1)
            assertTrue("with 20 overlapping flows some must be skipped: entered ${entered.get()}", entered.get() < 20)
            /* an iframe is never a counted page (only an explicit document is): the skips are seen in the sinks, the tracker stays 0 */
            assertEquals("every flow either rewrote or was skipped (a skipped one got the whole unrewritten page)", 20, entered.get() + skippedSinks)
            assertEquals("an iframe skip is not counted as a skipped page", 0, snap.pageSkipped)
            for ((i, k) in sinks.withIndex()) { assertTrue("sink $i status ${k.headText.take(60)} LAST=${Http1.lastFailure}", k.headText.startsWith("HTTP/1.1 200 OK")); assertTrue("sink $i complete page ${k.n} LAST=${Http1.lastFailure}", k.n > 400_000) }
            assertEquals(0, RewriteGate.running()); assertEquals(0L, TailBudget.inUse()); assertEquals(0L, BodyBudget.inUse())
        } finally { RewriteGate.onEnter = oldHook; RewriteGate.LIMIT = oldLimit; com.ytfocus.app.inject.FilterConfig.update(oldCfg) }
    }

    @Test fun twentyTopLevelDocumentsAreAllRewrittenEvenWithAFullGate() {
        val oldCfg = com.ytfocus.app.inject.FilterConfig.current
        com.ytfocus.app.inject.FilterConfig.update(com.ytfocus.app.inject.Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = listOf("freecodecamp")))
        val z = realDocGz()
        repeat(20) { script.add { s, _ -> s.outputStream.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip\r\nContent-Length: ${z.size}\r\n\r\n").toByteArray() + z); s.outputStream.flush() } }
        val entered = AtomicInteger(); val oldHook = RewriteGate.onEnter; val oldLimit = RewriteGate.LIMIT
        com.ytfocus.app.inject.InjectEvidence.tracker.reset()
        try {
            RewriteGate.LIMIT = 0   /* no place at all: top-level documents are counted, never refused */
            RewriteGate.onEnter = { entered.incrementAndGet() }
            val (mb, sinks, errs) = parallel(20, getDoc, pool(), realInjector)
            val snap = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis())
            println("toplevel20: entered ${entered.get()} pageSkipped ${snap.pageSkipped} peak heap growth $mb MB maxHeap ${rt.maxMemory() shr 20} MB errors ${errs.map { it.javaClass.simpleName }}")
            assertTrue("no error: $errs", errs.isEmpty())
            assertEquals(20, entered.get()); assertEquals(0, snap.pageSkipped)
            for ((i, k) in sinks.withIndex()) { assertTrue("sink $i status LAST=${Http1.lastFailure}", k.headText.startsWith("HTTP/1.1 200 OK")); assertTrue("sink $i rewritten page is smaller than the unrewritten one: ${k.n} LAST=${Http1.lastFailure}", k.n in 400_001 until realUnrewrittenSize()) }
            assertEquals(0, RewriteGate.running()); assertEquals(0L, TailBudget.inUse()); assertEquals(0L, BodyBudget.inUse())
        } finally { RewriteGate.onEnter = oldHook; RewriteGate.LIMIT = oldLimit; com.ytfocus.app.inject.FilterConfig.update(oldCfg) }
    }

    /* ---- rewrite gate vs small JSON: a scroll's youtubei answers must never be refused by the gate ---- */
    @Test fun smallJsonIsFilteredEvenWhenTheGateIsFull() = withJsonFilter {
        val old = RewriteGate.LIMIT; val oldHook = RewriteGate.onEnter; val entered = AtomicInteger()
        try {
            RewriteGate.LIMIT = 0; RewriteGate.onEnter = { entered.incrementAndGet() }
            script.add { s, _ -> w(s, jsonResp("""{"contents":[${vr("badword")},${vr("fine")}]}""")) }
            val o = relay(pool(), ytiGet)
            assertFalse("filtered although the gate has no place", o.body.contains("badword")); assertTrue(o.body.contains("fine"))
            val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
            assertEquals(1, s.jsons); assertEquals(0, s.skipped); assertEquals(0, entered.get())
        } finally { RewriteGate.LIMIT = old; RewriteGate.onEnter = oldHook }
    }
    @Test fun tenSmallJsonAtOnceAreAllFilteredWithTheDefaultGate() = withJsonFilter {
        val old = RewriteGate.LIMIT
        try {
            RewriteGate.LIMIT = 6
            repeat(10) { script.add { s, _ -> w(s, jsonResp("""{"contents":[${vr("badword")},${vr("fine")}]}""")) } }
            val p = pool(); val outs = java.util.Collections.synchronizedList(mutableListOf<Out>())
            val ths = List(10) { thread { outs.add(relay(p, ytiGet)) } }
            ths.forEach { it.join(30_000) }
            assertEquals(10, outs.size)
            for (o in outs) { assertFalse(o.body.contains("badword")); assertTrue(o.body.contains("fine")) }
            val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
            assertEquals(10, s.jsons); assertEquals(0, s.skipped); assertEquals(0, RewriteGate.running())
        } finally { RewriteGate.LIMIT = old }
    }
    @Test fun bigJsonStillUsesTheGateAndIsSentUntouchedWhenItIsFull() = withJsonFilter {
        val old = RewriteGate.LIMIT
        try {
            RewriteGate.LIMIT = 0
            val body = """{"contents":[${vr("badword")}],"pad":"${"x".repeat(300 * 1024)}"}"""
            script.add { s, _ -> w(s, jsonResp(body)) }
            val o = relay(pool(), ytiGet)
            assertTrue("big JSON over a full gate is sent as it is", o.body.contains("badword"))
            val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
            assertEquals(0, s.jsons); assertEquals(1, s.skipped); assertEquals(0, RewriteGate.running()); assertEquals(0L, BodyBudget.inUse())
        } finally { RewriteGate.LIMIT = old }
    }

    /* ---- lane/lowmem-audit: whole-body buffering (fallback pages) is bounded by BodyBudget ---- */
    private fun fallbackPage(mb: Int): String {
        /* ytInitialData in the head forces the buffered path instead of the head-first stream */
        val sb = StringBuilder("<!doctype html><html><head><title>t</title><script>var ytInitialData = {};</script></head><body>CARDMARK")
        val blk = "z".repeat(1024)
        repeat(mb * 1024) { sb.append(blk) }
        return sb.append("</body></html>").toString()
    }
    @Test fun smallFallbackPageIsStillRewritten() {
        script.add { s, _ -> w(s, htmlResp(body = fallbackPage(0))) }
        val o = relay(pool(), get)
        assertEquals(1, count(o.body, "<!--INJ-->")); assertEquals(1, count(o.body, "CARDREWRITTEN"))
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun fallbackPagesTimesEightStayUnderTheBodyBudget() {
        val body = fallbackPage(3)
        val resp = htmlResp(body = body).toByteArray(Charsets.ISO_8859_1)   /* built once: the fake origins must not cost more heap than the relay under test */
        repeat(8) { script.add { s, _ -> var p = 0; while (p < resp.size) { val k = minOf(16 * 1024, resp.size - p); s.outputStream.write(resp, p, k); p += k }; s.outputStream.flush() } }
        val (mb, sinks, errs) = parallel(8, get)
        println("bodybudget 3MBx8: peak heap growth $mb MB, errors ${errs.map { it.javaClass.simpleName }}, lowest sink ${sinks.minOf { it.n }}")
        assertTrue("no error: $errs", errs.isEmpty())
        for (s in sinks) assertTrue("each client gets the whole page: ${s.n} LAST=${Http1.lastFailure}", s.n >= body.length)
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun exhaustedBodyBudgetSendsThePageUnrewritten() {
        val old = BodyBudget.LIMIT
        try {
            BodyBudget.LIMIT = 100 * 1024
            val body = fallbackPage(1)
            script.add { s, _ -> w(s, htmlResp(body = body)) }
            val other = BodyHold(); other.force(100L * 1024)   /* a flow that is alone is always served, so another holder fills the budget */
            val o = try { relay(pool(), get) } finally { other.all() }
            assertEquals(0, count(o.body, "<!--INJ-->")); assertEquals(1, count(o.body, "CARDMARK")); assertEquals(body.length, o.body.length)
            assertEquals(0L, BodyBudget.inUse())
        } finally { BodyBudget.LIMIT = old }
    }
    @Test fun binaryBodiesOverTheBudgetAreStreamedNotBuffered() {
        val total = 3L * 1024 * 1024
        repeat(8) { script.add { s, _ -> sendBig(s, "HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: $total\r\n\r\n", total) } }
        val (mb, sinks, errs) = parallel(8, get)
        println("stream3x8: peak heap growth $mb MB, errors $errs")
        assertTrue(errs.isEmpty()); for (s in sinks) assertTrue("client got every byte: ${s.n}", s.n > total && s.n < total + 400)
    }
    @Test fun fallbackPagesSurviveA96MbHeap() {
        val java = System.getProperty("java.home") + "/bin/java"
        val p = ProcessBuilder(java, "-Xmx96m", "-cp", System.getProperty("java.class.path"), "com.ytfocus.app.proxy.LowHeapMain", "fallbackPagesTimesEightStayUnderTheBodyBudget")
            .redirectErrorStream(true).start()
        val txt = p.inputStream.bufferedReader().readText(); val code = p.waitFor()
        println("child -Xmx96m fallback: exit $code ${txt.lines().filter { it.contains("bodybudget") || it.contains("FAIL") }.joinToString(" | ")}")
        assertEquals("child JVM with -Xmx96m: $txt", 0, code)
    }

    /* ---- review fixes: the budget is charged before anything is read, a lone big page is rewritten ---- */
    private fun rawResp(head: String, body: ByteArray) = head.toByteArray(Charsets.ISO_8859_1) + body
    private fun withLimit(limit: Long, f: () -> Unit) { val old = BodyBudget.LIMIT; try { BodyBudget.LIMIT = limit; f() } finally { BodyBudget.LIMIT = old } }

    @Test fun eightFallbackFlowsWithASmallLimitNeverHoldMuchMoreThanTheLimit() = withLimit(12L shl 20) {
        val body = fallbackPage(1)
        val resp = htmlResp(body = body).toByteArray(Charsets.ISO_8859_1)
        repeat(8) { script.add { s, _ -> var p = 0; while (p < resp.size) { val k = minOf(16 * 1024, resp.size - p); s.outputStream.write(resp, p, k); p += k }; s.outputStream.flush() } }
        val peak = java.util.concurrent.atomic.AtomicLong(); val run = java.util.concurrent.atomic.AtomicBoolean(true)
        val sampler = thread(isDaemon = true) { while (run.get()) { peak.set(maxOf(peak.get(), BodyBudget.inUse())); Thread.sleep(2) } }
        val (_, sinks, errs) = parallel(8, get, pool(rt = 10_000))   /* flows wait for budget and the machine is shared: the 600 ms origin timeout of the other tests would be noise here */
        run.set(false); sampler.join(60_000)
        println("budget12MBx8 fallback 1MB: peak inUse ${peak.get() shr 20} MB, errors $errs")
        assertTrue("no error: $errs", errs.isEmpty())
        for (s in sinks) assertTrue("whole page: ${s.n} ${s.headText.take(60)} LAST=${Http1.lastFailure}", s.n >= body.length)
        /* only a flow that is alone may exceed the limit, and only by its own need (8 x the body) */
        assertTrue("peak ${peak.get()} stays near the limit", peak.get() <= (12L shl 20) + 9L * body.length)
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun fallbackBodyIsChargedBeforeItIsReadNotAfter() {
        val body = fallbackPage(3)
        val resp = htmlResp(body = body).toByteArray(Charsets.ISO_8859_1)
        val half = resp.size / 2
        val stalled = java.util.concurrent.CountDownLatch(1); val go = java.util.concurrent.CountDownLatch(1)
        script.add { s, _ -> s.outputStream.write(resp, 0, half); s.outputStream.flush(); stalled.countDown(); go.await(10, java.util.concurrent.TimeUnit.SECONDS); s.outputStream.write(resp, half, resp.size - half); s.outputStream.flush() }
        val out = ByteArrayOutputStream(); val p = pool()
        val th = thread { try { Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), out, "www.youtube.com", p, injecting) } catch (_: Throwable) {} }
        assertTrue(stalled.await(10, java.util.concurrent.TimeUnit.SECONDS))
        Thread.sleep(500)
        val during = BodyBudget.inUse()
        go.countDown(); th.join(20_000)
        println("charged while the body is half read: ${during shr 10} KB of ${body.length shr 10} KB")
        assertTrue("the body is charged before it is read: $during", during >= body.length - 4096)
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun aLoneFiveMbFallbackPageIsRewritten() {   /* just under MAX_REWRITE (6 MiB): a body over it is streamed untouched */
        script.add { s, _ -> w(s, htmlResp(body = fallbackPage(5))) }
        val o = relay(pool(), get)
        assertEquals(1, count(o.body, "<!--INJ-->")); assertEquals(1, count(o.body, "CARDREWRITTEN")); assertEquals(0, count(o.body, "CARDMARK"))
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun clientThatLeavesMidResponseLeavesNothingCharged() {
        script.add { s, _ -> w(s, htmlResp(body = fallbackPage(3))) }
        val p = pool()
        val sink = object : java.io.OutputStream() {
            var n = 0
            override fun write(b: Int) { if (++n > 100) throw java.io.IOException("client gone") }
            override fun write(b: ByteArray, off: Int, len: Int) { n += len; if (n > 100) throw java.io.IOException("client gone") }
        }
        val th = thread { try { Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), sink, "www.youtube.com", p, injecting) } catch (_: Throwable) {} }
        th.join(com.ytfocus.app.Slow.ms(20_000)); assertFalse(th.isAlive)
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun gzipWithRatio100IsRewrittenAloneAndPassedThroughIntactWhenTheBudgetIsSmall() {
        val raw = fallbackPage(4).toByteArray(Charsets.ISO_8859_1)
        val z = gz(raw)
        assertTrue("ratio over 100: ${raw.size / z.size}", raw.size / z.size > 100)
        val head = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip\r\nContent-Length: ${z.size}\r\n\r\n"
        script.add { s, _ -> s.outputStream.write(rawResp(head, z)); s.outputStream.flush() }
        val o = relay(pool(), get)
        assertEquals(1, count(o.body, "<!--INJ-->")); assertEquals(1, count(o.body, "CARDREWRITTEN"))
        assertEquals(0L, BodyBudget.inUse())
        withLimit(1L shl 20) {
            BodyBudget.skips.set(0)
            /* the lone-flow rule forces a flow that is alone, so occupy the budget from another holder first */
            val other = BodyHold(); other.force(1L shl 20)
            try {
                script.add { s, _ -> s.outputStream.write(rawResp(head, z)); s.outputStream.flush() }
                val o2 = relay(pool(), get)
                assertEquals(0, count(o2.body, "<!--INJ-->")); assertEquals(z.size, o2.body.length)
                assertTrue("a skip is counted", BodyBudget.skips.get() > 0)
            } finally { other.all() }
        }
        assertEquals(0L, BodyBudget.inUse())
    }

    @Test fun sixPagesStalledInTheHeadPhaseAreAllRewrittenWithinAnEightMbFreeBudget() = withLimit(12L shl 20) {
        val resp = htmlResp(body = fallbackPage(0)).toByteArray(Charsets.ISO_8859_1)
        val cut = String(resp, Charsets.ISO_8859_1).indexOf("\r\n\r\n") + 4 + 8
        val go = java.util.concurrent.CountDownLatch(1)
        repeat(6) { script.add { s, _ -> s.outputStream.write(resp, 0, cut); s.outputStream.flush(); go.await(10, java.util.concurrent.TimeUnit.SECONDS); s.outputStream.write(resp, cut, resp.size - cut); s.outputStream.flush() } }
        val p = pool(rt = 10_000)
        val outs = java.util.Collections.synchronizedList(mutableListOf<String>())
        val ths = List(6) { thread { val o = ByteArrayOutputStream(); try { Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), o, "www.youtube.com", p, injecting) } catch (_: Throwable) {}; outs.add(String(o.toByteArray(), Charsets.ISO_8859_1)) } }
        Thread.sleep(com.ytfocus.app.Slow.ms(600))   /* every flow is now holding its head-phase reserve; a flow that cannot get one gives up after 150 ms */
        go.countDown(); ths.forEach { it.join(30_000) }
        println("head-phase 6 flows: rewritten ${outs.count { it.contains("CARDREWRITTEN") }} of ${outs.size}, skips ${BodyBudget.skips.get()}")
        assertEquals(6, outs.size)
        for (o in outs) assertTrue("page rewritten: ${o.take(300)}", o.contains("CARDREWRITTEN") && o.contains("<!--INJ-->"))
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun uploadOver64MbIsAcceptedAndStreamedWholeToTheOrigin() {
        val total = java.util.concurrent.atomic.AtomicLong()
        script.add(countingOrigin(total))
        val o = ByteArrayOutputStream(); val p = pool(rt = 20_000)
        val th = thread { Http1.relay(BufferedInputStream(bigPost(70)), o, "www.youtube.com", p, injecting) }
        th.join(120_000); assertFalse(th.isAlive)
        assertEquals("every byte reaches the origin", 70L * 1024 * 1024, total.get())
        assertTrue(String(o.toByteArray(), Charsets.ISO_8859_1).startsWith("HTTP/1.1 200"))
    }

    /* ---- big pass-through: 30 MB HTML in three framings, 8 flows, client or origin leaving midway; both budgets must end at 0 ---- */
    private val htmlHeadBig = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n"
    private fun bigShape(shape: String, mb: Int, cutAfterMb: Int = -1): (SSLSocket, Req) -> Unit = { s, _ ->
        val total = mb.toLong() * 1024 * 1024
        val o = s.outputStream
        val blk = ByteArray(64 * 1024) { 'x'.code.toByte() }
        fun limit(l: Long) = if (cutAfterMb >= 0) minOf(l, cutAfterMb.toLong() * 1024 * 1024) else l
        when (shape) {
            "length" -> { o.write("${htmlHeadBig}Content-Length: $total\r\n\r\n<!doctype html><html><head><title>t</title></head><body>".toByteArray()); var left = limit(total); while (left > 0) { val k = minOf(left, blk.size.toLong()).toInt(); o.write(blk, 0, k); left -= k } }
            "chunked" -> {
                o.write("${htmlHeadBig}Transfer-Encoding: chunked\r\n\r\n".toByteArray())
                fun ch(b: ByteArray) { o.write("${b.size.toString(16)}\r\n".toByteArray()); o.write(b); o.write("\r\n".toByteArray()) }
                ch("<!doctype html><html><head><title>t</title><script>var ytInitialData = {};</script></head><body>CARDMARK".toByteArray())
                var left = limit(total); while (left > 0) { ch(blk); left -= blk.size }
                if (cutAfterMb < 0) { ch("</body></html>".toByteArray()); o.write("0\r\n\r\n".toByteArray()) }
            }
            else -> { o.write("${htmlHeadBig}Connection: close\r\n\r\n<!doctype html><html><head><title>t</title></head><body>".toByteArray()); var left = limit(total); while (left > 0) { val k = minOf(left, blk.size.toLong()).toInt(); o.write(blk, 0, k); left -= k } }
        }
        o.flush()
    }
    private fun bigPassCase(shape: String, flows: Int, mb: Int = 30, origCutMb: Int = -1, clientLeavesAfter: Long = -1): List<Counting> {
        repeat(flows) { script.add(bigShape(shape, mb, origCutMb)) }
        val peakBody = java.util.concurrent.atomic.AtomicLong(); val peakTail = java.util.concurrent.atomic.AtomicLong(); val run = java.util.concurrent.atomic.AtomicBoolean(true)
        val sampler = thread(isDaemon = true) { while (run.get()) { peakBody.set(maxOf(peakBody.get(), BodyBudget.inUse())); peakTail.set(maxOf(peakTail.get(), TailBudget.inUse())); Thread.sleep(5) } }
        val p = pool(rt = 15_000)
        val sinks = List(flows) { object : Counting() {
            override fun write(b: ByteArray, off: Int, len: Int) { super.write(b, off, len); if (clientLeavesAfter in 0L until n) throw java.io.IOException("client gone") }
        } }
        val ths = sinks.map { sk -> thread { try { Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), sk, "www.youtube.com", p, injecting) } catch (_: Throwable) {} } }
        ths.forEach { it.join(120_000); assertFalse("relay ends in bounded time ($shape)", it.isAlive) }
        run.set(false); sampler.join(60_000)
        println("bigpass $shape x$flows ${mb}MB cut=$origCutMb leave=$clientLeavesAfter: peak BodyBudget ${peakBody.get() shr 20} MB, TailBudget ${peakTail.get() shr 20} MB, bytes ${sinks.map { it.n shr 20 }}")
        assertEquals("BodyBudget back to 0 ($shape)", 0L, BodyBudget.inUse())
        assertEquals("TailBudget back to 0 ($shape)", 0L, TailBudget.inUse())
        lastPeakBody = peakBody.get()
        /* lane/ytf-mem2: one lone flow is charged up to (JSON_MEM_FACTOR + 1) x MAX_REWRITE (was 9 x with a hard-coded 8 MiB); the constants now come from Http1 */
        assertTrue("BodyBudget peak ${peakBody.get()} within its limit plus one lone flow", peakBody.get() <= BodyBudget.LIMIT + maxOf((Http1.HTML_MEM_FACTOR + 1) * MAX_REWRITE_FOR_TEST, (Http1.JSON_MEM_FACTOR + 1) * Http1.MAX_REWRITE_JSON))
        return sinks
    }
    private val MAX_REWRITE_FOR_TEST = Http1.MAX_REWRITE.toLong()
    @Volatile private var lastPeakBody = 0L

    /* ---- lane/ytf-mem2 (RED first when gradle opens): a chunked body grows its buffer in 1 MiB steps; each step is charged, not forced ---- */
    @Test fun sixChunkedPagesOverASmallBudgetDoNotGrowPastIt() {
        val old = BodyBudget.LIMIT
        try {
            BodyBudget.LIMIT = 8L * 1024 * 1024
            val sinks = bigPassCase("chunked", 6, mb = 20)
            assertAllGotAll(sinks, 20, framed = true)   /* refused growth must still deliver every byte (streamed untouched) */
            assertTrue("peak ${lastPeakBody shr 20} MiB over the 8 MiB budget + 3 MiB (reserve of a lone flow, small bodies)", lastPeakBody <= BodyBudget.LIMIT + 3L * 1024 * 1024)
        } finally { BodyBudget.LIMIT = old }
    }
    private fun assertAllGotAll(sinks: List<Counting>, mb: Int, framed: Boolean = false) {
        for (k in sinks) assertTrue("every client gets the whole page: ${k.n}", k.n >= mb.toLong() * 1024 * 1024)
        if (framed) {
            /* a chunked answer is re-chunked per read (the head part where growth stopped differs per flow), so bytes and CRC include the framing and may differ; the framing is a few bytes per read, far under 16 KiB in total */
            val lo = sinks.minOf { it.n }; val hi = sinks.maxOf { it.n }
            assertTrue("framing overhead differs by less than 16 KiB across flows: $lo..$hi", hi - lo < 16 * 1024)
            return
        }
        /* test-reliability8: every flow got the same origin bytes, so the byte count and the CRC32 must agree across sinks (a truncated or damaged body with enough bytes differs) */
        for (k in sinks) { assertEquals("same byte count on every flow", sinks[0].n, k.n); assertEquals("same CRC32 on every flow", sinks[0].crc.value, k.crc.value) }
    }

    @Test fun html30MbWithLengthTimes8PassesThrough() = assertAllGotAll(bigPassCase("length", 8), 30)
    /* framed: a chunked answer is re-chunked per read, so the byte count includes framing that differs per flow when 8 flows share the body budget (same reason as sixChunkedPagesOverASmallBudget...); CI saw 31472125 vs 31473341 */
    @Test fun html30MbChunkedTimes8PassesThrough() = assertAllGotAll(bigPassCase("chunked", 8), 30, framed = true)
    @Test fun html30MbWithoutLengthOrChunksTimes8PassesThrough() = assertAllGotAll(bigPassCase("close", 8), 30)
    @Test fun clientLeavingMidwayOnBigLengthPageFreesTheBudgets() { bigPassCase("length", 8, clientLeavesAfter = 1L shl 20) }
    @Test fun clientLeavingMidwayOnBigChunkedPageFreesTheBudgets() { bigPassCase("chunked", 8, clientLeavesAfter = 1L shl 20) }
    @Test fun clientLeavingMidwayOnBigCloseDelimitedPageFreesTheBudgets() { bigPassCase("close", 8, clientLeavesAfter = 1L shl 20) }
    @Test fun originCuttingTheBigLengthPageMidwayFreesTheBudgets() { bigPassCase("length", 8, origCutMb = 5) }
    @Test fun originCuttingTheBigChunkedPageMidwayFreesTheBudgets() { bigPassCase("chunked", 8, origCutMb = 5) }

    /* ---- a retry after a stale pooled socket must open a new connection, not take the next (equally dead) pooled one ---- */
    @Test fun retryAfterAStalePooledSocketOpensAFreshConnectionEvenWhenSeveralIdleOnesAreDead() {
        val arrived = java.util.concurrent.CountDownLatch(2)
        val page = htmlResp(body = "<html><head></head><body>CARDMARK</body></html>")
        repeat(2) { script.add { s, _ -> arrived.countDown(); arrived.await(10, java.util.concurrent.TimeUnit.SECONDS); w(s, page) } }   /* answers, then the harness closes this connection */
        script.add { s, _ -> w(s, page) }
        val p = pool(rt = 10_000)
        val outs = java.util.Collections.synchronizedList(mutableListOf<String>())
        val ths = List(2) { thread { val o = ByteArrayOutputStream(); Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), o, "www.youtube.com", p, injecting); outs.add(String(o.toByteArray(), Charsets.ISO_8859_1)) } }
        ths.forEach { it.join(20_000) }
        assertEquals(2, outs.size); for (o in outs) assertTrue(o.startsWith("HTTP/1.1 200"))
        Thread.sleep(com.ytfocus.app.Slow.ms(300))   /* the origin closed both idle connections; the pool still holds them (younger than its 1 s probe age) */
        val o3 = ByteArrayOutputStream()
        Http1.lastFailure = ""
        Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), o3, "www.youtube.com", p, injecting)
        val t = String(o3.toByteArray(), Charsets.ISO_8859_1)
        assertTrue("third request answered on a fresh connection, not 502: ${t.take(40)} LAST=${Http1.lastFailure}", t.startsWith("HTTP/1.1 200"))
    }

    /* ---- encodings and body-less answers on big pages ---- */
    private fun runFlows(flows: Int, req: String = get, keep: (Counting) -> Unit = {}): List<Counting> {
        val p = pool(rt = 15_000)
        val sinks = List(flows) { Counting() }
        val ths = sinks.map { sk -> thread { try { Http1.relay(BufferedInputStream(req.toByteArray().inputStream()), sk, "www.youtube.com", p, injecting) } catch (_: Throwable) {} } }
        ths.forEach { it.join(120_000); assertFalse("relay ends in bounded time", it.isAlive) }
        sinks.forEach(keep)
        assertEquals(0L, BodyBudget.inUse()); assertEquals(0L, TailBudget.inUse())
        return sinks
    }
    private fun writeInPieces(s: SSLSocket, head: String, body: ByteArray) {
        val o = s.outputStream; o.write(head.toByteArray(Charsets.ISO_8859_1))
        var p = 0; while (p < body.size) { val k = minOf(16 * 1024, body.size - p); o.write(body, p, k); p += k }
        o.flush()
    }
    @Test fun gzipPageThatInflatesTo40MbIsPassedThroughIntactTimes8() {
        val raw = ByteArray(40 * 1024 * 1024) { 'a'.code.toByte() }
        val z = gz(raw)
        val head = "${htmlHeadBig}Content-Encoding: gzip\r\nContent-Length: ${z.size}\r\n\r\n"
        repeat(8) { script.add { s, _ -> writeInPieces(s, head, z) } }
        val sinks = runFlows(8)
        for (k in sinks) { assertTrue("whole compressed body arrives: ${k.n}", k.n >= z.size); assertTrue("not inflated: ${k.n}", k.n < z.size + 600) }
    }
    @Test fun unknownEncodingBrPageIsPassedThroughUntouchedTimes8() {
        val body = ByteArray(6 * 1024 * 1024) { (it * 31).toByte() }
        val head = "${htmlHeadBig}Content-Encoding: br\r\nContent-Length: ${body.size}\r\n\r\n"
        repeat(8) { script.add { s, _ -> writeInPieces(s, head, body) } }
        val sinks = runFlows(8)
        for (k in sinks) { assertTrue("whole body: ${k.n}", k.n >= body.size); assertTrue("untouched: ${k.n}", k.n < body.size + 600) }
        assertEquals(0, injected.get())
    }
    @Test fun headAnswerForABigPageHasNoBodyAndFreesTheBudgets() {
        script.add { s, _ -> w(s, "${htmlHeadBig}Content-Length: ${30L * 1024 * 1024}\r\n\r\n") }
        val sinks = runFlows(1, "HEAD /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n")
        assertTrue("headers only: ${sinks[0].n}", sinks[0].n in 1..1000)
    }
    @Test fun notModifiedAnswerPassesAndFreesTheBudgets() {
        script.add { s, _ -> w(s, "HTTP/1.1 304 Not Modified\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 0\r\n\r\n") }
        val sinks = runFlows(1, "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nIf-None-Match: x\r\n\r\n")
        assertTrue("answer arrives: ${sinks[0].headText.take(40)}", sinks[0].headText.startsWith("HTTP/1.1 304"))
    }

    /* ---- big uploads are streamed to the origin, not held in the heap ---- */
    /** [id] tags the request path so the fake origin can attribute a connection to the flow that opened it; -1 leaves the
        request exactly as it was. */
    private fun bigPost(mb: Int, send: Int = mb, id: Int = -1): java.io.InputStream {
        val head = "POST /youtubei/v1/upload${if (id >= 0) "?f=$id" else ""} HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${mb * 1024 * 1024}\r\n\r\n".toByteArray()
        val gen = object : java.io.InputStream() {
            var left = send.toLong() * 1024 * 1024
            override fun read(): Int { if (left <= 0) return -1; left--; return 'u'.code }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (left <= 0) return -1
                val n = minOf(len.toLong(), left).toInt(); java.util.Arrays.fill(b, off, off + n, 'u'.code.toByte()); left -= n; return n
            }
        }
        return java.io.SequenceInputStream(java.io.ByteArrayInputStream(head), gen)
    }
    private fun countingOrigin(total: java.util.concurrent.atomic.AtomicLong, perFlow: List<java.util.concurrent.atomic.AtomicLong>? = null): (SSLSocket, Req) -> Unit = { s, r ->
        val flow = Regex("[?&]f=(\\d+)").find(r.path)?.groupValues?.get(1)?.toIntOrNull()
        val inp = r.inp!!; val b = ByteArray(64 * 1024); var left = r.len
        while (left > 0) {
            val k = inp.read(b, 0, minOf(b.size, left)); if (k < 0) break
            total.addAndGet(k.toLong()); if (flow != null && perFlow != null && flow in perFlow.indices) perFlow[flow].addAndGet(k.toLong()); left -= k
        }
        ok(s)
    }
    @Test fun uploadsTimes8Stream() {
        val total = java.util.concurrent.atomic.AtomicLong()
        val perFlow = List(8) { java.util.concurrent.atomic.AtomicLong() }
        repeat(8) { script.add(countingOrigin(total, perFlow)) }
        System.gc(); Thread.sleep(200)
        val base = used(); val peak = java.util.concurrent.atomic.AtomicLong(base); val run = java.util.concurrent.atomic.AtomicBoolean(true)
        val sampler = thread(isDaemon = true) { while (run.get()) { System.gc(); peak.set(maxOf(peak.get(), used())); Thread.sleep(100) } }   /* gc first: the budget is about the live set, not churn between collections */
        val outs = java.util.Collections.synchronizedList(mutableListOf<String>()); val errs = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val p = pool()
        val ths = List(8) { k -> thread { try { val o = ByteArrayOutputStream(); Http1.relay(BufferedInputStream(bigPost(12, id = k)), o, "www.youtube.com", p, injecting); outs.add(String(o.toByteArray(), Charsets.ISO_8859_1).substringBefore("\r\n")) } catch (t: Throwable) { errs.add(t) } } }
        ths.forEach { it.join(120_000) }
        run.set(false); sampler.join(60_000)
        val mb = (peak.get() - base) / (1 shl 20)
        println("upload12x8: origin got ${total.get()} B per flow ${perFlow.map { it.get() }}, statuses ${outs.distinct()}, peak heap growth $mb MB, errors ${errs.map { it.javaClass.simpleName }}")
        /* a flow still uploading is not "bytes lost": say which flow and how far it got. Only a finished run can be compared
           byte for byte, so this assert comes first and its message names the flow and its count. */
        val stuck = ths.indices.filter { ths[it].isAlive }
        assertTrue("upload still running when the join gave up: " + stuck.map { "flow $it sent ${perFlow[it].get()} of " + (12 * 1024 * 1024) + " B" } + " (the total would read as loss, so it is not compared until every flow has ended)", stuck.isEmpty())
        assertTrue("no error: $errs", errs.isEmpty())
        assertEquals("every byte reaches the origin, per flow ${perFlow.map { it.get() }}", 8L * 12 * 1024 * 1024, total.get())
        for (k in 0 until 8) assertEquals("flow $k sent its whole body", 12L * 1024 * 1024, perFlow[k].get())
        assertEquals(listOf("HTTP/1.1 200 OK"), outs.distinct())
    }
    @Test fun uploadsTimes8SurviveA64MbHeap() {
        val java = System.getProperty("java.home") + "/bin/java"
        val p = ProcessBuilder(java, "-Xmx64m", "-cp", System.getProperty("java.class.path"), "com.ytfocus.app.proxy.LowHeapMain", "uploadsTimes8Stream")
            .redirectErrorStream(true).start()
        val txt = p.inputStream.bufferedReader().readText(); val code = p.waitFor()
        println("child -Xmx64m uploads: exit $code ${txt.lines().filter { it.contains("upload12x8") || it.contains("FAIL") }.joinToString(" | ")}")
        assertEquals("child JVM with -Xmx64m: $txt", 0, code)
    }
    @Test fun clientThatLeavesMidUploadEndsQuietly() {
        script.add { s, r -> val inp = r.inp!!; val b = ByteArray(64 * 1024); while (inp.read(b) >= 0) { } ; try { s.close() } catch (_: Exception) {} }
        val o = ByteArrayOutputStream()
        val keep = Http1.relay(BufferedInputStream(bigPost(6, send = 2)), o, "www.youtube.com", pool(), injecting)
        assertFalse("connection is closed", keep)
        assertFalse("no answer is invented for a half upload: ${String(o.toByteArray(), Charsets.ISO_8859_1).take(40)}", String(o.toByteArray(), Charsets.ISO_8859_1).startsWith("HTTP/1.1 200"))
    }
    @Test fun smallPostStillBufferedAndReplayableShape() {
        script.add { s, r -> ok(s, "n=" + r.body.size) }
        val o = relay(pool(), post("a=1&b=2"))
        assertEquals("HTTP/1.1 200 OK", o.status); assertTrue(o.body.contains("n=7"))
    }

    /* ---- lane/outcome-filtered: unfiltered youtubei JSON is counted (InjectEvidence skipped), filtered JSON is counted as jsons ---- */
    private val ytiGet = "GET /youtubei/v1/browse?prettyPrint=false HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
    private fun jsonResp(body: String, extra: String = "") = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=UTF-8\r\n${extra}Content-Length: ${body.toByteArray().size}\r\n\r\n$body"
    private fun vr(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun withJsonFilter(f: () -> Unit) {
        val oldCfg = com.ytfocus.app.inject.FilterConfig.current
        try { com.ytfocus.app.inject.FilterConfig.update(com.ytfocus.app.inject.Config(keywords = listOf("badword"))); com.ytfocus.app.inject.InjectEvidence.tracker.reset(); f() }
        finally { com.ytfocus.app.inject.FilterConfig.update(oldCfg); com.ytfocus.app.inject.InjectEvidence.tracker.reset() }
    }
    @Test fun filteredJsonCountsAsFilteredNotSkipped() = withJsonFilter {
        val body = """{"contents":[${vr("badword")},${vr("fine")}]}"""
        script.add { s, _ -> w(s, jsonResp(body)) }
        val o = relay(pool(), ytiGet)
        assertFalse(o.body.contains("badword")); assertTrue(o.body.contains("fine"))
        val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
        assertEquals(1, s.jsons); assertEquals(0, s.skipped)
    }
    @Test fun jsonOverTheExhaustedBodyBudgetIsCountedAsSkippedAndSentUntouched() = withJsonFilter {
        val old = BodyBudget.LIMIT
        try {
            BodyBudget.LIMIT = 100 * 1024
            val body = """{"contents":[${vr("badword")}],"pad":"${"x".repeat(300 * 1024)}"}"""
            script.add { s, _ -> w(s, jsonResp(body)) }
            val other = BodyHold(); other.force(100L * 1024)
            val o = try { relay(pool(), ytiGet) } finally { other.all() }
            assertTrue("sent untouched", o.body.contains("badword"))
            val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
            assertEquals(0, s.jsons); assertEquals(1, s.skipped)
            assertEquals(0L, BodyBudget.inUse())
        } finally { BodyBudget.LIMIT = old }
    }
    @Test fun brotliJsonIsCountedAsSkipped() = withJsonFilter {
        val raw = "not really brotli, but the label says so Renderer"
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Encoding: br\r\nContent-Length: ${raw.length}\r\n\r\n$raw") }
        val o = relay(pool(), ytiGet)
        assertTrue(o.body.contains("not really brotli"))
        val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
        assertEquals(0, s.jsons); assertEquals(1, s.skipped)
    }
    @Test fun jsonTooDeepOrBrokenIsCountedAsSkipped() = withJsonFilter {
        val deep = "{\"w\":".repeat(250) + """{"contents":[${vr("badword")}]}""" + "}".repeat(250)
        script.add { s, _ -> w(s, jsonResp(deep)) }; script.add { s, _ -> w(s, jsonResp("""{"contents":[{"videoRenderer":{"title":""")) }
        relay(pool(), ytiGet); relay(pool(), ytiGet)
        val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
        assertEquals(0, s.jsons); assertEquals(2, s.skipped)
    }

    /* ---- lane/outcome-filtered: HTML pages that go through unfiltered are counted (InjectEvidence pageSkipped) ---- */
    private fun withTracker(f: () -> Unit) { com.ytfocus.app.inject.InjectEvidence.tracker.reset(); try { f() } finally { com.ytfocus.app.inject.InjectEvidence.tracker.reset() } }
    @Test fun injectedPageCountsAsPageNotSkipped() = withTracker {
        script.add { s, _ -> w(s, htmlResp(body = PAGE)) }
        relay(pool(), getDoc)
        val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
        assertEquals(1, s.pages); assertEquals(0, s.pageSkipped)
    }
    @Test fun brotliPageIsCountedAsSkippedPage() = withTracker {
        val raw = "<html><head></head><body>not really brotli</body></html>"
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: br\r\nContent-Length: ${raw.length}\r\n\r\n$raw") }
        relay(pool(), getDoc)
        val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
        assertEquals(0, s.pages); assertEquals(1, s.pageSkipped)
    }
    @Test fun exhaustedBodyBudgetPageIsCountedAsSkippedPage() = withTracker {
        val old = BodyBudget.LIMIT
        try {
            BodyBudget.LIMIT = 100 * 1024
            val body = fallbackPage(1)
            script.add { s, _ -> w(s, htmlResp(body = body)) }
            val other = BodyHold(); other.force(100L * 1024)
            val o = try { relay(pool(), getDoc) } finally { other.all() }
            val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
            /* diagnostic for the lap: what the relay answered, its error, and the budget counters */
            val diag = "pages=${s.pages} pageSkipped=${s.pageSkipped} skipped=${s.skipped} jsons=${s.jsons} threw=${o.threw} bytes=${o.bytes.size} head=${o.text.take(160).replace("\r\n", "|")} budgetInUse=${BodyBudget.inUse()} budgetSkips=${BodyBudget.skips.get()} gate=${RewriteGate.running()}"
            assertEquals(diag, 0, s.pages); assertEquals(diag, 1, s.pageSkipped)
        } finally { BodyBudget.LIMIT = old }
    }

    /* ---- lane/outcome-filtered: keep-alive framing after the body was rewritten ---- */
    private class KResp(val status: String, val headers: List<String>, val body: ByteArray) {
        fun h(n: String) = headers.filter { it.startsWith("$n:", true) }
    }
    /** Parses back-to-back HTTP/1.1 answers. noBody[i]: the i-th answer is for a HEAD. Fails on both Content-Length and chunked, on no framing, and reports leftover bytes. */
    private fun parseAnswers(bytes: ByteArray, noBody: List<Boolean> = emptyList()): Pair<List<KResp>, Int> {
        val out = ArrayList<KResp>(); var pos = 0
        while (pos < bytes.size) {
            val txt = String(bytes, pos, minOf(bytes.size - pos, 300_000), Charsets.ISO_8859_1)
            val e = txt.indexOf("\r\n\r\n"); assertTrue("answer ${out.size}: a complete head at $pos (got ${txt.take(80).replace("\r\n", "|")})", e >= 0)
            val lines = txt.substring(0, e).split("\r\n"); val code = lines[0].split(' ')[1].toInt()
            val hs = lines.drop(1); pos += e + 4
            val cl = hs.filter { it.startsWith("Content-Length:", true) }; val te = hs.filter { it.startsWith("Transfer-Encoding:", true) }
            assertTrue("answer ${out.size}: never Content-Length and Transfer-Encoding together: $hs", cl.isEmpty() || te.isEmpty())
            assertTrue("answer ${out.size}: at most one Content-Length: $cl", cl.size <= 1)
            val none = noBody.getOrElse(out.size) { false } || code == 204 || code == 304 || code in 100..199
            val body: ByteArray
            if (none) body = ByteArray(0)
            else if (te.isNotEmpty()) {
                val b = ByteArrayOutputStream()
                while (true) {
                    var i = pos; while (!(bytes[i] == '\r'.code.toByte() && bytes[i + 1] == '\n'.code.toByte())) i++
                    val n = String(bytes, pos, i - pos, Charsets.ISO_8859_1).trim().toInt(16); pos = i + 2
                    if (n == 0) { pos += 2; break }
                    b.write(bytes, pos, n); pos += n + 2
                }
                body = b.toByteArray()
            } else if (cl.isNotEmpty()) {
                val n = cl[0].substringAfter(':').trim().toInt(); assertTrue("answer ${out.size}: body of $n bytes present", pos + n <= bytes.size)
                body = bytes.copyOfRange(pos, pos + n); pos += n
            } else { fail("answer ${out.size} has a body but no framing"); return out to 0 }
            out.add(KResp(lines[0], hs, body))
        }
        return out to (bytes.size - pos)
    }
    private fun relayAll(req: String, n: Int, rt: Int = 10_000): Pair<ByteArray, List<Boolean>> {
        val out = ByteArrayOutputStream(); val inp = BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream())
        val p = pool(rt = rt); val res = ArrayList<Boolean>(); var err: Throwable? = null
        val th = thread { try { var i = 0; while (i < n) { val k = Http1.relay(inp, out, "www.youtube.com", p, injecting); res.add(k); if (!k) break; i++ } } catch (e: Throwable) { err = e } }
        th.join(com.ytfocus.app.Slow.ms(30_000)); assertFalse("relay ends", th.isAlive); assertNull("no exception: $err", err)
        return out.toByteArray() to res
    }
    private fun chunkedOf(s: String) = Integer.toHexString(s.length) + "\r\n" + s + "\r\n0\r\n\r\n"
    private val get2 = get + get.replace("/feed", "/second")

    @Test fun gzipHtmlRewrittenThenSecondPipelinedRequestIsAnswered() {
        val head = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip\r\n"
        val g = gz(PAGE.toByteArray())
        script.add { s, _ -> s.outputStream.write((head + "Content-Length: ${g.size}\r\n\r\n").toByteArray(Charsets.ISO_8859_1) + g); s.outputStream.flush() }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get2, 2)
        val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertTrue(String(a[0].body).contains("<!--INJ-->")); assertTrue(a[0].h("Content-Encoding").none { it.contains("gzip", true) })
        assertEquals("second", String(a[1].body))
    }
    @Test fun chunkedOriginHtmlGetsOneFramingAndTheNextAnswerIsIntact() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nTransfer-Encoding: chunked\r\n\r\n" + chunkedOf(PAGE)) }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get2, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertTrue(String(a[0].body).contains("<!--INJ-->")); assertEquals("second", String(a[1].body))
    }
    @Test fun originSendingBothContentLengthAndChunkedIsAnsweredWithOneFraming() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 5\r\nTransfer-Encoding: chunked\r\n\r\n" + chunkedOf(PAGE)) }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, _) = relayAll(get2, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(2, a.size); assertTrue(String(a[0].body).contains("hello")); assertEquals("second", String(a[1].body))
    }
    @Test fun chunkedFilteredJsonKeepsFramingAndTheNextAnswer() = withJsonFilter {
        val body = """{"contents":[${vr("badword")},${vr("fine")}]}"""
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nTransfer-Encoding: chunked\r\n\r\n" + chunkedOf(body)) }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(ytiGet + ytiGet.replace("browse", "next"), 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertFalse(String(a[0].body).contains("badword")); assertTrue(String(a[0].body).contains("fine")); assertEquals("second", String(a[1].body))
    }
    @Test fun headAnswerHasNoBodyAndKeepsTheOriginsContentLength() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 1234\r\n\r\n") }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get.replace("GET", "HEAD") + get.replace("/feed", "/second"), 2); val (a, left) = parseAnswers(bytes, listOf(true, false))
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertEquals(0, a[0].body.size); assertEquals(listOf("Content-Length: 1234"), a[0].h("Content-Length").map { it.trim() })
        assertEquals("second", String(a[1].body))
    }
    @Test fun noContentAndNotModifiedCarryNoBodyAndNothingStraysIntoTheNextAnswer() {
        script.add { s, _ -> w(s, "HTTP/1.1 204 No Content\r\n\r\n") }
        script.add { s, _ -> w(s, "HTTP/1.1 304 Not Modified\r\nETag: \"x\"\r\n\r\n") }
        script.add { s, _ -> ok(s, "third") }
        val (bytes, res) = relayAll(get + get.replace("/feed", "/b") + get.replace("/feed", "/c"), 3); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true, true), res); assertEquals(0, left); assertEquals(3, a.size)
        assertEquals(0, a[0].body.size); assertEquals(0, a[1].body.size); assertEquals("third", String(a[2].body))
        assertTrue(a[0].status.contains("204")); assertTrue(a[1].status.contains("304"))
    }
    @Test fun connectionCloseFromTheClientEndsTheConversationAfterOneAnswer() {
        script.add { s, _ -> ok(s, "first") }
        script.add { s, _ -> ok(s, "second") }
        val closeGet = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nConnection: close\r\n\r\n"
        val (bytes, res) = relayAll(closeGet + get.replace("/feed", "/second"), 2); val (a, left) = parseAnswers(bytes)
        assertEquals("relay says: close", listOf(false), res); assertEquals(0, left); assertEquals("only one answer", 1, a.size)
        assertEquals("first", String(a[0].body)); assertEquals("the pipelined request was never sent upstream", 1, hits.get())
    }
    @Test fun originConnectionCloseDoesNotCloseTheClientAndTheNextRequestGetsAFreshOrigin() {
        script.add { s, _ -> ok(s, "first", keep = false) }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get2, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertEquals("first", String(a[0].body)); assertEquals("second", String(a[1].body))
        assertTrue("origin's Connection: close is not forwarded", a[0].h("Connection").isEmpty())
    }

    /* ---- lane/outcome-filtered: Connection: close answer, and request bodies (POST, Content-Length, chunked, Expect) ---- */
    private val seen = java.util.concurrent.CopyOnWriteArrayList<Req>()
    private fun record(text: String = "ok") { script.add { s, r -> seen.add(r); ok(s, text) } }
    private val closeGet = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nConnection: close\r\n\r\n"
    private fun headOf(r: Req) = r.head
    private fun bodyLen(head: String) = Regex("(?i)\r\ncontent-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toInt()

    @Test fun clientConnectionCloseGetsConnectionCloseInAPlainAnswer() {
        script.add { s, _ -> ok(s, "x") }
        val (bytes, res) = relayAll(closeGet, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(false), res); assertEquals(0, left)
        assertEquals("RFC 9112 9.6: the answer must say it closes", listOf("Connection: close"), a[0].h("Connection").map { it.trim() })
    }
    @Test fun clientConnectionCloseGetsConnectionCloseInARewrittenHtmlAnswer() {
        script.add { s, _ -> w(s, htmlResp()) }
        val (bytes, _) = relayAll(closeGet, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(listOf("Connection: close"), a[0].h("Connection").map { it.trim() })
    }
    @Test fun clientConnectionCloseGetsConnectionCloseInAFilteredJsonAnswer() = withJsonFilter {
        script.add { s, _ -> w(s, jsonResp("""{"contents":[${vr("badword")},${vr("fine")}]}""")) }
        val (bytes, _) = relayAll(ytiGet.replace("\r\n\r\n", "\r\nConnection: close\r\n\r\n"), 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(listOf("Connection: close"), a[0].h("Connection").map { it.trim() })
    }
    @Test fun keepAliveClientIsNotToldToClose() {
        script.add { s, _ -> ok(s, "x") }
        val (bytes, _) = relayAll(get, 1); val (a, _) = parseAnswers(bytes)
        assertTrue(a[0].h("Connection").none { it.contains("close", true) })
    }

    @Test fun postWithEmptyBodyKeepsAContentLengthOfZeroUpstream() {
        record()
        val (bytes, res) = relayAll("POST /youtubei/v1/log_event HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 0\r\n\r\n", 1)
        assertEquals(listOf(true), res); assertEquals(1, parseAnswers(bytes).first.size)
        assertEquals("an empty POST body is still framed upstream (many origins answer 411 otherwise)", 0, bodyLen(seen[0].head))
    }
    @Test fun postWithEmptyChunkedBodyIsFramedUpstream() {
        record()
        relayAll("POST /youtubei/v1/log_event HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n", 1)
        val h = seen[0].head; assertEquals(0, bodyLen(h)); assertFalse(h.contains("chunked", true))
    }
    @Test fun chunkedRequestBodyIsSentUpstreamWithOneContentLengthAndTheNextRequestIsAnswered() {
        record(); record("second")
        val req = "POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n" +
            "5\r\nhello\r\n6\r\n world\r\n0\r\nX-T: 1\r\n\r\n" + get
        val (bytes, res) = relayAll(req, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertEquals("hello world", String(seen[0].body, Charsets.UTF_8)); assertEquals(11, bodyLen(seen[0].head))
        assertFalse(seen[0].head.contains("Transfer-Encoding", true)); assertEquals(1, Regex("(?i)content-length:").findAll(seen[0].head).count())
    }
    @Test fun contentLengthAndChunkedTogetherUsesChunkedAndSendsOneFraming() {
        record(); record("second")
        val req = "POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 3\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\n\r\n" + get
        val (bytes, res) = relayAll(req, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertEquals("hello", String(seen[0].body)); assertEquals(5, bodyLen(seen[0].head)); assertFalse(seen[0].head.contains("Transfer-Encoding", true))
    }
    @Test fun expectContinueGets100ThenTheAnswerAndTheBodyArrivesWholeWithoutExpectUpstream() {
        record()
        val req = "POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nExpect: 100-continue\r\nContent-Length: 5\r\n\r\nhello"
        val (bytes, res) = relayAll(req, 1)
        val s = String(bytes, Charsets.ISO_8859_1)
        assertTrue("100 Continue first: " + s.take(40), s.startsWith("HTTP/1.1 100 Continue\r\n\r\nHTTP/1.1 200"))
        assertEquals(listOf(true), res); assertEquals("hello", String(seen[0].body)); assertFalse(seen[0].head.contains("Expect", true))
        assertEquals(1, parseAnswers(bytes).first.count { it.status.contains("200") })
    }
    @Test fun bigContentLengthRequestIsStreamedWholeAndTheNextRequestIsAnswered() {
        record(); record("second")
        val n = 3 * 1024 * 1024; val body = ByteArray(n) { (it % 251).toByte() }
        val head = "POST /upload HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: $n\r\n\r\n"
        val (bytes, res) = relayAll(String(head.toByteArray(Charsets.ISO_8859_1) + body + get.toByteArray(), Charsets.ISO_8859_1), 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertArrayEquals(body, seen[0].body); assertEquals(n, bodyLen(seen[0].head))
    }
    @Test fun expectContinueWithAStreamedUploadGets100FirstThenTheWholeBodyArrives() {
        record()
        val n = 3 * 1024 * 1024; val body = ByteArray(n) { (it % 251).toByte() }
        val head = "POST /upload HTTP/1.1\r\nHost: www.youtube.com\r\nExpect: 100-continue\r\nContent-Length: $n\r\n\r\n"
        val (bytes, res) = relayAll(String(head.toByteArray(Charsets.ISO_8859_1) + body, Charsets.ISO_8859_1), 1)
        val s = String(bytes, Charsets.ISO_8859_1)
        assertTrue("100 Continue before anything else: " + s.take(40), s.startsWith("HTTP/1.1 100 Continue\r\n\r\nHTTP/1.1 200"))
        assertEquals(listOf(true), res)
        assertArrayEquals(body, seen[0].body); assertEquals(n, bodyLen(seen[0].head))
        assertFalse("Expect never goes upstream", seen[0].head.contains("Expect", true))
    }
    @Test fun shortBodyThenEofEndsTheRelayWithoutHangingOrAnAnswer() {
        record()
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 100\r\n\r\nonly ten b", 1)
        assertEquals(listOf(false), res); assertEquals(0, bytes.size); assertEquals("nothing was sent upstream", 0, seen.size)
    }
    @Test fun shortBigBodyThenEofEndsTheRelayWithoutHanging() {
        script.add { s, _ -> try { Thread.sleep(200) } catch (_: Exception) {}; s.close() }
        val (_, res) = relayAll("POST /upload HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${3 * 1024 * 1024}\r\n\r\nshort", 1)
        assertEquals(listOf(false), res)
    }
    @Test fun garbageContentLengthIsAnswered400WithCloseAndNothingGoesUpstream() {
        record()
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: abc\r\n\r\nhello" + get, 2)
        assertEquals(listOf(false), res); val s = String(bytes, Charsets.ISO_8859_1)
        assertTrue(s, s.startsWith("HTTP/1.1 400")); assertTrue(s.contains("Connection: close")); assertEquals(0, seen.size)
    }
    /* since 0561a247/106051cb a chunked upload is never refused 413 for its size alone: one chunk over the buffered cap
       spills and streams like a big Content-Length; this pin was the old refuse-without-buffering behavior */
    @Test fun aChunkOverTheBufferedCapSpillsAndStreamsUntilTheClientVanishes() {
        record()
        val start = "x".repeat(1000)
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n${java.lang.Long.toHexString(Http1.MAX_BODY + 1)}\r\n$start", 1)
        assertEquals(listOf(false), res)
        assertFalse(String(bytes, Charsets.ISO_8859_1).take(60), is413(bytes))
        com.ytfocus.app.Eventually.waitUntil { seen.size >= 1 }   /* same race as aSingleChunkOver16MiB... */
        assertEquals("the request starts upstream (spilled and streamed), it is not refused for its size", 1, seen.size)
        assertTrue("the client vanished mid-chunk: the origin flags the cut stream", seen[0].cut)
        assertTrue(String(seen[0].body, Charsets.ISO_8859_1).endsWith(start))
    }

    /* ---- lane/outcome-filtered: buffered request bodies are charged to BodyBudget; a Content-Length body over budget and not streamed is 413 + close; chunked is never 413 for size since 0561a247 ---- */
    private fun withBudget(limit: Long, f: () -> Unit) { val old = BodyBudget.LIMIT; try { BodyBudget.LIMIT = limit; f() } finally { BodyBudget.LIMIT = old } }
    private fun is413(bytes: ByteArray): Boolean { val s = String(bytes, Charsets.ISO_8859_1); return s.startsWith("HTTP/1.1 413") && s.contains("Connection: close") }
    @Test fun contentLengthPostOver64KiBAndOverTheBodyBudgetIs413AndNothingGoesUpstream() = withBudget(1000) {
        record()
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 100000\r\n\r\n" + "x".repeat(100000), 1)
        assertEquals(listOf(false), res); assertTrue(String(bytes, Charsets.ISO_8859_1).take(60), is413(bytes)); assertEquals(0, seen.size)
        assertEquals("nothing stays charged", 0L, BodyBudget.inUse())
    }
    /* lane/chunked-req-413: was a 413; a chunked POST over the body budget is now sent up as it comes, every byte, and nothing stays charged */
    @Test fun chunkedPostOver64KiBAndOverTheBodyBudgetIsStreamedUpNotRefused() = withBudget(1000) {
        record()
        val c = "x".repeat(40000)
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n9c40\r\n$c\r\n9c40\r\n$c\r\n0\r\n\r\n", 1)
        assertFalse(is413(bytes)); assertEquals(listOf(true), res); assertEquals(1, seen.size); assertEquals(c + c, String(seen[0].body, Charsets.ISO_8859_1)); assertEquals(0L, BodyBudget.inUse())
    }
    /* lane/chunked-large-stream (0561a247): a chunked body over 16 MiB is spilled and streamed like a big
       Content-Length, never refused 413 for its size (the two pins below were the old 413 behavior) */
    @Test fun aSingleChunkOver16MiBSpillsAndStreamsLikeABigContentLength() {
        record()
        val start = "x".repeat(1000)
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n1000001\r\n$start", 1)
        assertFalse(String(bytes, Charsets.ISO_8859_1).take(60), is413(bytes))
        com.ytfocus.app.Eventually.waitUntil { seen.size >= 1 }   /* relayAll can return before the origin thread has recorded the request (slow 2-core runner: expected 1 was 0) */
        assertEquals(1, seen.size)   /* the upload reached the origin (the old 413 never sent a byte) */
        assertTrue("the client vanished mid-chunk: the origin flags the cut stream", seen[0].cut)
        assertTrue(String(seen[0].body, Charsets.ISO_8859_1).endsWith(start))
    }
    @Test fun chunkedPostSplitIntoSmallChunksPast16MiBSpillsAndStreamsWhole() {
        record()
        val chunk = "x".repeat(1024 * 1024); val sb = StringBuilder("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n")
        repeat(17) { sb.append("100000\r\n").append(chunk).append("\r\n") }; sb.append("0\r\n\r\n")
        val (bytes, res) = relayAll(sb.toString(), 1)
        assertFalse(is413(bytes)); assertEquals(1, seen.size)
        assertEquals(chunk.repeat(17), String(seen[0].body, Charsets.ISO_8859_1))   /* every byte, whole */
        assertEquals(0L, BodyBudget.inUse())   /* the buffered 16 MiB charge is given back once the body is through */
    }
    @Test fun requestBodyChargeIsGivenBackAfterTheAnswer() {
        record()
        val (_, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\n\r\n", 1)
        assertEquals(listOf(true), res); assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun requestBodyWithinTheBudgetIsStillRelayed() = withBudget(1000) {
        record()
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 500\r\n\r\n" + "y".repeat(500), 1)
        assertEquals(listOf(true), res); assertEquals(500, seen[0].body.size); assertEquals(1, parseAnswers(bytes).first.size)
    }

    /* ---- lane/outcome-filtered-r7: the streamed HTML path counts pages whose tail went through unrewritten ---- */
    private fun bigTail(mb: Int) = "<!doctype html><html><head><title>t</title></head><body>" + "x".repeat(mb * 1024 * 1024) + "</body></html>"
    @Test fun streamedPageWithATailOverTheTailCapIsCountedAsSkippedPage() = withTracker {
        script.add { s, _ -> w(s, htmlResp(body = bigTail(5))) }
        relay(pool(), getDoc)
        val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
        assertEquals("one skipped page, counted once", 1, s.pageSkipped)
    }
    @Test fun streamedPageWithTheTailBudgetExhaustedIsCountedAsSkippedPage() = withTracker {
        val old = TailBudget.LIMIT
        try {
            TailBudget.LIMIT = 64 * 1024
            script.add { s, _ -> w(s, htmlResp(body = bigTail(1))) }
            relay(pool(), getDoc)
            assertEquals(1, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).pageSkipped)
        } finally { TailBudget.LIMIT = old }
    }
    @Test fun streamedPageWithinTheCapIsNotCountedAsSkipped() = withTracker {
        script.add { s, _ -> w(s, htmlResp(body = bigTail(1))) }
        relay(pool(), getDoc)
        assertEquals(0, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).pageSkipped)
    }

    /* ---- lane/outcome-filtered-r7: small request bodies are exempt from the budget; response head audit ---- */
    @Test fun smallContentLengthPostIsRelayedEvenWithTheBudgetExhausted() = withBudget(10) {
        record()
        val other = BodyHold(); other.force(1000)
        try {
            val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 5000\r\n\r\n" + "x".repeat(5000), 1)
            assertEquals(listOf(true), res); assertEquals(5000, seen[0].body.size); assertEquals(1, parseAnswers(bytes).first.size)
        } finally { other.all() }
        assertEquals(0L, BodyBudget.inUse())
    }
    /* ---- lane/post-relay-test: a 512 KiB Content-Length POST while other flows hold the whole budget is relayed (streamed up), not 413; NOT COMPILED, NOT RUN ---- */
    private fun post512(): String { val b = StringBuilder(512 * 1024); for (i in 0 until 512 * 1024) b.append(('a' + (i * 7 + i / 251) % 26)); return b.toString() }
    @Test fun midSizePostWhileTheBudgetIsHeldIsStreamedNotRefused() = withBudget(2L * 1024 * 1024) {
        record()
        val body = post512()
        val other = BodyHold(); other.force(2L * 1024 * 1024 - 100 * 1024)   /* another flow holds all but 100 KiB: take(512 KiB) would fail */
        try {
            val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${body.length}\r\n\r\n" + body, 1)
            assertFalse("not a 413: ${String(bytes, Charsets.ISO_8859_1).take(60)}", is413(bytes))
            assertEquals("the origin saw the request once", 1, seen.size)
            assertEquals("every byte, in order", body, String(seen[0].body, Charsets.ISO_8859_1))
            assertEquals(1, parseAnswers(bytes).first.size)
            assertEquals("the request body was read to its end, so the connection goes on", listOf(true), res)
        } finally { other.all() }
        assertEquals("nothing stays charged", 0L, BodyBudget.inUse())
    }
    @Test fun midSizePostWithRoomInTheBudgetIsStillBufferedAndKeepsTheConnection() = withBudget(2L * 1024 * 1024) {
        record()
        val body = post512()
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${body.length}\r\n\r\n" + body, 1)
        assertFalse(is413(bytes)); assertEquals(listOf(true), res)
        assertEquals(body, String(seen[0].body, Charsets.ISO_8859_1)); assertEquals(0L, BodyBudget.inUse())
    }
    /* ---- lane/chunked-req-413: a chunked POST past the first 32 KiB with no budget room goes up as it comes (chunked), not 413; NOT COMPILED, NOT RUN ---- */
    private fun chunkedBody(body: String, piece: Int): String { val sb = StringBuilder(); var p = 0; while (p < body.length) { val k = minOf(piece, body.length - p); sb.append(Integer.toHexString(k)).append("\r\n").append(body, p, p + k).append("\r\n"); p += k }; return sb.append("0\r\n\r\n").toString() }
    private fun chunkedPostHeld(piece: Int) = withBudget(2L * 1024 * 1024) {
        record()
        val body = post512()
        val other = BodyHold(); other.force(2L * 1024 * 1024 - 100 * 1024)
        try {
            val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n" + chunkedBody(body, piece), 1)
            assertFalse("not a 413: ${String(bytes, Charsets.ISO_8859_1).take(60)}", is413(bytes))
            assertEquals(1, seen.size)
            assertEquals("every byte, in order (piece $piece)", body, String(seen[0].body, Charsets.ISO_8859_1))
            assertEquals(1, parseAnswers(bytes).first.size); assertEquals(listOf(true), res)
        } finally { other.all() }
        assertEquals("nothing stays charged", 0L, BodyBudget.inUse())
    }
    @Test fun chunkedMidSizePostWhileTheBudgetIsHeldIsStreamedWith64KiBChunks() = chunkedPostHeld(64 * 1024)
    @Test fun chunkedMidSizePostWhileTheBudgetIsHeldIsStreamedAfterABufferedStartWith16KiBChunks() = chunkedPostHeld(16 * 1024)
    @Test fun chunkedMidSizePostWithRoomIsStillBufferedAndSentWithItsLength() = withBudget(2L * 1024 * 1024) {
        record()
        val body = post512()
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n" + chunkedBody(body, 64 * 1024), 1)
        assertFalse(is413(bytes)); assertEquals(listOf(true), res)
        assertEquals(body, String(seen[0].body, Charsets.ISO_8859_1)); assertFalse("framed by length, not chunked", seen[0].head.contains("ransfer-"))
        assertEquals(0L, BodyBudget.inUse())
    }
    /* ---- lane/chunked-req-hostile: a chunked POST that spills (no budget room) with a bad or cut body: never a hang, nothing charged, and the origin never gets a COMPLETE request made of a cut body; NOT COMPILED, NOT RUN ---- */
    private val P64 = "p".repeat(64 * 1024)
    private fun hostile(chunks: String, expectBody: String?) = withBudget(2L * 1024 * 1024) {
        record()
        val other = BodyHold(); other.force(2L * 1024 * 1024 - 100 * 1024)
        try {
            val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n" + chunks, 1)
            Thread.sleep(com.ytfocus.app.Slow.ms(300))   /* the fake origin notes a cut request after it sees the socket close */
            val txt = String(bytes, Charsets.ISO_8859_1)
            assertFalse("never a 413 here: ${txt.take(40)}", is413(bytes))
            if (expectBody != null) {
                assertEquals(listOf(true), res); assertEquals(1, seen.size); assertFalse(seen[0].cut)
                assertEquals(expectBody, String(seen[0].body, Charsets.ISO_8859_1))
            } else {
                assertEquals("the connection ends", listOf(false), res)
                assertTrue("a cut body is never a complete request upstream: ${seen.map { it.cut }}", seen.all { it.cut })
                assertFalse("no success answer for a cut upload: ${txt.take(40)}", txt.startsWith("HTTP/1.1 200"))
            }
        } finally { other.all() }
        assertEquals("nothing stays charged", 0L, BodyBudget.inUse())
    }
    private fun c64() = "10000\r\n" + P64 + "\r\n"
    @Test fun spilledChunkSizeExtensionsAreIgnoredAndTheBodyIsWhole() = hostile("10000;name=value\r\n" + P64 + "\r\n5;x\r\nhello\r\n0;last=1\r\n\r\n", P64 + "hello")
    @Test fun spilledEarlyZeroChunkIsAShortButCompleteBody() = hostile(c64() + "0\r\n\r\n", P64)
    @Test fun spilledEmptyChunkSizeLineIsRefused() = hostile(c64() + "\r\n", null)
    @Test fun spilledHugeHexChunkSizeIsRefused() = hostile(c64() + "ffffffffffffffffff\r\n", null)
    @Test fun spilledNegativeChunkSizeIsRefused() = hostile(c64() + "-5\r\nhello\r\n0\r\n\r\n", null)
    @Test fun spilledNonHexChunkSizeIsRefused() = hostile(c64() + "zz\r\nhello\r\n0\r\n\r\n", null)
    @Test fun spilledMissingCrlfAfterChunkDataIsRefused() = hostile("10000\r\n" + P64 + "XX5\r\nhello\r\n0\r\n\r\n", null)
    @Test fun spilledClientClosingInTheMiddleOfAChunkEndsTheUpload() = hostile("10000\r\n" + "p".repeat(1000), null)
    @Test fun spilledClientClosingBeforeTheLastChunkEndsTheUpload() = hostile(c64(), null)
    @Test fun spilledTooManyTrailerLinesAreRefusedAndNotRelayedAsComplete() = hostile(c64() + "0\r\n" + "X-T: 1\r\n".repeat(300) + "\r\n", null)
    @Test fun spilledChunkedBodyOfASingleHugeAnnouncedChunkThatNeverArrivesEndsTheUpload() = hostile("fffff\r\n" + "p".repeat(5000), null)
    /* ---- lane/upload-idle-timeout-test: the client goes silent in the middle of a streamed upload; its socket read times out (SocketTimeoutException). NOT COMPILED, NOT RUN ---- */
    /** Serves [data], then every read throws what a socket with a read timeout throws when the peer says nothing. */
    private class SilentAfter(private val data: ByteArray) : java.io.InputStream() {
        private var p = 0
        override fun read(): Int { if (p >= data.size) throw java.net.SocketTimeoutException("idle"); return data[p++].toInt() and 0xff }
        override fun read(b: ByteArray, off: Int, len: Int): Int { if (p >= data.size) throw java.net.SocketTimeoutException("idle"); val n = minOf(len, data.size - p); System.arraycopy(data, p, b, off, n); p += n; return n }
    }
    private fun silentClient(wire: String): Triple<ByteArray, Boolean?, List<Int?>> {
        val out = ByteArrayOutputStream(); val timeouts = java.util.concurrent.CopyOnWriteArrayList<Int?>()
        val inp = BufferedInputStream(SilentAfter(wire.toByteArray(Charsets.ISO_8859_1)))
        val p = pool(); var res: Boolean? = null; var err: Throwable? = null
        val th = thread { try { res = Http1.relay(inp, out, "www.youtube.com", p, injecting, Http1.Limits(uploadIdleMs = 5000), { timeouts.add(it) }) } catch (e: Throwable) { err = e } }
        th.join(30_000); assertFalse("relay ends instead of waiting for the silent client", th.isAlive); assertNull("no exception: $err", err)
        Thread.sleep(com.ytfocus.app.Slow.ms(300))   /* the fake origin notes the cut request after it sees the socket close */
        return Triple(out.toByteArray(), res, timeouts.toList())
    }
    @Test fun silentClientDuringAContentLengthUploadClosesTheOriginAndHoldsNothing() {
        record()
        val total = 2 * 1024 * 1024
        val (bytes, res, timeouts) = silentClient("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: $total\r\n\r\n" + "p".repeat(100 * 1024))
        assertEquals("the upload timeout is set to uploadIdleMs, then given back", listOf<Int?>(5000, null), timeouts)
        assertEquals(false, res)
        assertTrue("the origin saw the cut: ${seen.map { it.body.size }}", seen.all { it.body.size < total })
        assertFalse("no success for a cut upload", String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 200"))
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun silentClientDuringASpilledChunkedUploadClosesTheOriginAndHoldsNothing() = withBudget(2L * 1024 * 1024) {
        record()
        val other = BodyHold(); other.force(2L * 1024 * 1024 - 100 * 1024)
        try {
            val (bytes, res, timeouts) = silentClient("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n10000\r\n" + "p".repeat(64 * 1024) + "\r\n10000\r\n" + "p".repeat(1000))
            assertEquals(listOf<Int?>(5000, null), timeouts)
            assertEquals(false, res)
            assertTrue("the origin never saw a complete request: ${seen.map { it.cut }}", seen.all { it.cut })
            assertFalse(String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 200"))
        } finally { other.all() }
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun silentClientBeforeTheRequestBodyStartsOfABufferedPostIsNotAnUploadTimeout() {
        record()
        val (_, res, timeouts) = silentClient("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 20000\r\n\r\n" + "p".repeat(100))
        assertEquals("a small body is buffered under the session timeout: the upload timeout is not set", emptyList<Int?>(), timeouts)
        assertEquals(false, res); assertTrue("nothing complete upstream", seen.isEmpty()); assertEquals(0L, BodyBudget.inUse())
    }
    /* ---- lane/stallguard-out-test: an origin that stops reading while a streamed upload is sent: the write blocks, StallGuardOut closes the origin socket after uploadIdleMs. NOT COMPILED, NOT RUN ---- */
    private class Zeros(var left: Long) : java.io.InputStream() {
        override fun read(): Int = if (left-- > 0) 0 else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int { if (left <= 0) return -1; val n = minOf(len.toLong(), left).toInt(); java.util.Arrays.fill(b, off, off + n, 0); left -= n; return n }
    }
    @Test fun anOriginThatStopsReadingAnUploadIsCutOffAfterTheIdleTime() {
        val total = 40L * 1024 * 1024   /* far more than the socket buffers of a loopback pair hold */
        script.add { s, r -> Thread.sleep(25_000) }   /* reads nothing of the body: the relay's write blocks once the buffers are full */
        val head = "POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: $total\r\n\r\n"
        val inp = BufferedInputStream(java.io.SequenceInputStream(head.toByteArray(Charsets.ISO_8859_1).inputStream(), Zeros(total)))
        val out = ByteArrayOutputStream(); val p = pool(); var res: Boolean? = null; var err: Throwable? = null
        val t0 = System.nanoTime()
        val th = thread { try { res = Http1.relay(inp, out, "www.youtube.com", p, injecting, Http1.Limits(uploadIdleMs = 1000)) } catch (e: Throwable) { err = e } }
        th.join(20_000)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertFalse("the relay ends long before the origin would have read anything (origin sleeps 25 s): $ms ms", th.isAlive); assertNull("no exception: $err", err)
        assertEquals(false, res)
        assertTrue("the client got an error page, not a success: ${String(out.toByteArray(), Charsets.ISO_8859_1).take(40)}", String(out.toByteArray(), Charsets.ISO_8859_1).startsWith("HTTP/1.1 502"))
        assertTrue("cut off after about uploadIdleMs plus the sweep, well under 20 s: $ms ms", ms < com.ytfocus.app.Slow.ms(15_000))
        assertEquals(0L, BodyBudget.inUse())
    }
    /* strict-CR parity: the buffered path (readChunked) and the response path (ChunkedIn) read a chunk-size line with strictCr = true; the spilled loop in relay read it without, so a bare CR was a space there.
       Expected to FAIL until that call is strict too; written from the source, not run. */
    @Test fun spilledBareCrInsideAChunkSizeLineIsRefusedLikeTheBufferedPath() = hostile(c64() + "5;x\ry\r\nhello\r\n0\r\n\r\n", null)
    @Test fun spilledDoubleCrBeforeTheLineFeedOfAChunkSizeLineIsRefusedLikeTheBufferedPath() = hostile(c64() + "5\r\r\nhello\r\n0\r\n\r\n", null)
    @Test fun smallChunkedPostIsRelayedEvenWithTheBudgetExhausted() = withBudget(10) {
        record()
        val other = BodyHold(); other.force(1000)
        try {
            val (_, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n6\r\n world\r\n0\r\n\r\n", 1)
            assertEquals(listOf(true), res); assertEquals("hello world", String(seen[0].body))
        } finally { other.all() }
    }
    @Test fun requestBodyJustOver64KiBStillCountsAgainstTheBudget() = withBudget(1000) {
        record()
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 65537\r\n\r\n" + "x".repeat(65537), 1)
        assertEquals(listOf(false), res); assertTrue(is413(bytes)); assertEquals(0, seen.size)
    }

    private fun answerWith(extra: String, html: Boolean = false): KResp {
        script.add { s, _ -> w(s, if (html) htmlResp(extra) else "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\n${extra}Content-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); return parseAnswers(bytes).first[0]
    }
    @Test fun manySetCookieHeadersArriveSeparateAndInOrder() {
        val cookies = (1..6).map { "Set-Cookie: c$it=v$it; Path=/; Secure" }
        for (html in listOf(false, true)) {
            val a = answerWith(cookies.joinToString("") { it + "\r\n" }, html)
            assertEquals("html=$html", cookies, a.h("Set-Cookie").map { it.trim() })
        }
    }
    @Test fun headOver16KiBArrivesIntact() {
        val cookies = (1..10).map { "Set-Cookie: big$it=" + "a".repeat(2000) + "; Path=/" }
        val a = answerWith(cookies.joinToString("") { it + "\r\n" })
        assertEquals(cookies, a.h("Set-Cookie").map { it.trim() })
    }
    @Test fun emptyValuedHeaderIsKept() {
        val a = answerWith("X-Empty:\r\nX-Empty2: \r\n")
        assertEquals(1, a.h("X-Empty").size); assertEquals("", a.h("X-Empty")[0].substringAfter(':').trim()); assertEquals(1, a.h("X-Empty2").size)
    }
    @Test fun obsFoldIsJoinedIntoOneHeaderLineAndStraysNowhere() {
        val a = answerWith("X-Fold: one\r\n two\r\n\tthree\r\nX-After: y\r\n")
        assertEquals(listOf("X-Fold: one two three"), a.h("X-Fold").map { it.trim() })
        assertEquals(1, a.h("X-After").size); assertTrue("no header line starts with a blank", a.headers.none { it.startsWith(" ") || it.startsWith("\t") })
    }
    @Test fun originAnswerWith150HeadersIsRelayedNotRefused() {
        val a = answerWith((1..150).joinToString("") { "X-H$it: v$it\r\n" })
        assertEquals("v150", a.h("X-H150")[0].substringAfter(':').trim()); assertEquals(1, a.h("X-H1").size)
    }
    @Test fun originHeadOf90KiBIsRelayedNotRefused() {
        val a = answerWith((1..45).joinToString("") { "X-Pad$it: " + "p".repeat(2000) + "\r\n" })
        assertEquals(45, a.headers.count { it.startsWith("X-Pad") })
    }
    @Test fun originHeadOver256KiBIsAnswered502AndCloseWithoutHanging() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\n" + (1..150).joinToString("") { "X-Pad$it: " + "p".repeat(2000) + "\r\n" } + "Content-Length: 2\r\n\r\nok") }
        val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 0\r\n\r\n", 1)
        assertEquals(listOf(false), res); val s = String(bytes, Charsets.ISO_8859_1)
        assertTrue(s.take(40), s.startsWith("HTTP/1.1 502")); assertTrue(s.contains("Connection: close"))
    }
    @Test fun statusLineWithoutReasonPhraseIsRelayed() {
        script.add { s, _ -> w(s, "HTTP/1.1 200\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); assertEquals("ok", String(parseAnswers(bytes).first[0].body))
    }

    /* ---- lane/outcome-filtered-r7, critique E7: a page is "skipped" only for an explicit top-level document ---- */
    private val getDocFeed = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n"
    private fun relayWith(proc: HtmlProcessor, req: String): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool(), proc) } catch (e: Throwable) { err = e } }
        th.join(20_000); assertFalse(th.isAlive); return Out(out.toByteArray(), 0, err)
    }
    private val brRaw = "<html><head></head><body>not really brotli</body></html>"
    private fun brResp() = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: br\r\nContent-Length: ${brRaw.length}\r\n\r\n$brRaw"
    @Test fun brotliPageWithoutSecFetchDestIsNotCountedAsSkippedPage() = withTracker {
        script.add { s, _ -> w(s, brResp()) }
        relay(pool(), get)
        assertEquals("no Sec-Fetch-Dest: not known to be a document, so no skip alarm", 0, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).pageSkipped)
    }
    @Test fun brotliPageForAnIframeIsNotCountedAsSkippedPage() = withTracker {
        script.add { s, _ -> w(s, brResp()) }
        relay(pool(), getDocFeed.replace("document", "iframe"))
        assertEquals(0, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).pageSkipped)
    }
    @Test fun brotliPageForADocumentIsCountedAsSkippedPage() = withTracker {
        script.add { s, _ -> w(s, brResp()) }
        relay(pool(), getDocFeed)
        assertEquals(1, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).pageSkipped)
    }
    @Test fun injectedPageWithoutSecFetchDestStillCountsAsPage() = withTracker {
        script.add { s, _ -> w(s, htmlResp(body = PAGE)) }
        relay(pool(), get)
        val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0); assertEquals(1, s.pages); assertEquals(0, s.pageSkipped)
    }
    @Test fun pageWithoutAClosingHeadTagIsInjectedNotSkipped() = withTracker {
        val real = HtmlProcessor { h, _, _ -> com.ytfocus.app.inject.PageInjector.splice(h, "<!--P-->") }
        script.add { s, _ -> w(s, htmlResp(body = "<html><body>no head close</body></html>")) }
        val o = relayWith(real, getDocFeed)
        val s = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0)
        assertTrue(o.body.contains("<!--P-->")); assertEquals(1, s.pages); assertEquals(0, s.pageSkipped)
    }
    @Test fun streamedTailOverCapWithoutSecFetchDestIsNotCountedAsSkipped() = withTracker {
        script.add { s, _ -> w(s, htmlResp(body = bigTail(5))) }
        relay(pool(), get)
        assertEquals(0, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).pageSkipped)
    }

    /* ---- lane/outcome-filtered-r7: origin answer audit (1xx, 101, HTTP/1.0, lying Content-Length, 206, chunk extensions/trailers, nested encodings) ---- */
    private fun post0(path: String = "/youtubei/v1/x") = "POST $path HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 0\r\n\r\n"
    @Test fun interimAnswersFrom100To103AreSwallowedAndOneFinalAnswerIsSent() {
        script.add { s, _ -> w(s, "HTTP/1.1 100 Continue\r\n\r\nHTTP/1.1 103 Early Hints\r\nLink: </a.css>; rel=preload\r\n\r\nHTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, res) = relayAll(get, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true), res); assertEquals(0, left); assertEquals(1, a.size); assertTrue(a[0].status.contains("200")); assertEquals("ok", String(a[0].body))
    }
    @Test fun originSwitchingProtocols101IsAnswered502NotRelayed() {
        script.add { s, _ -> w(s, "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n\r\n") }
        val (bytes, res) = relayAll(post0(), 1)
        assertEquals(listOf(false), res); assertTrue(String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 502"))
    }
    @Test fun http10OriginWithoutLengthGetsAnHttp11AnswerWithOneFraming() {
        script.add { s, _ -> w(s, "HTTP/1.0 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n\r\n$PAGE") }
        val (bytes, _) = relayAll(getDocFeed, 1)
        assertTrue("never an HTTP/1.0 status line together with chunked/Content-Length framing", String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 200"))
        val (a, left) = parseAnswers(bytes); assertEquals(0, left); assertTrue(String(a[0].body).contains("<!--INJ-->"))
    }
    @Test fun http10OriginPlainAnswerIsAnHttp11AnswerToo() {
        script.add { s, _ -> w(s, "HTTP/1.0 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); assertTrue(String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 200"))
    }
    @Test fun contentLengthSmallerThanTheBodyDoesNotPoisonTheNextAnswer() {
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 5\r\n\r\nhelloEXTRA")
            try { readHead(s.inputStream); ok(s, "second") } catch (_: Exception) {}
        }
        script.add { s, _ -> ok(s, "second") }   /* the 5 surplus bytes make the pooled socket unusable, so the next request opens a fresh connection: that accept needs its own scripted answer */
        val (bytes, res) = relayAll(get + post0(), 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertEquals("hello", String(a[0].body)); assertTrue("second answer is a clean 200, not a parse failure: " + a[1].status, a[1].status.contains("200"))
    }
    @Test fun contentLengthLargerThanTheBodyEndsWithAClosedConnectionNotAHang() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 100\r\n\r\nshort"); s.close() }
        val (_, res) = relayAll(get + get, 2)
        assertEquals("the client must see the connection close, not a silently complete answer", listOf(false), res)
    }
    @Test fun contentLengthLargerThanAnHtmlBodyEndsWithAClosedConnection() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 5000\r\n\r\n$PAGE"); s.close() }
        val (_, res) = relayAll(getDocFeed + getDocFeed, 2)
        assertEquals(listOf(false), res)
    }
    @Test fun partialContentHtmlIsRelayedUntouchedWithItsContentRange() = withTracker {
        val part = "<html><head></head><body>partial bytes</body></html>"
        script.add { s, _ -> w(s, "HTTP/1.1 206 Partial Content\r\nContent-Type: text/html; charset=utf-8\r\nContent-Range: bytes 0-${part.length - 1}/9999\r\nContent-Length: ${part.length}\r\n\r\n$part") }
        val (bytes, _) = relayAll("GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nRange: bytes=0-${part.length - 1}\r\nSec-Fetch-Dest: document\r\n\r\n", 1)
        val (a, left) = parseAnswers(bytes); assertEquals(0, left)
        assertTrue(a[0].status.contains("206")); assertEquals(part, String(a[0].body)); assertEquals(1, a[0].h("Content-Range").size)
        assertEquals("a range of a page is not a page: not injected, not counted", 0, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).pageSkipped)
    }
    @Test fun partialContentJsonIsRelayedUntouched() = withJsonFilter {
        val part = """{"contents":[${vr("badword")}]}"""
        script.add { s, _ -> w(s, "HTTP/1.1 206 Partial Content\r\nContent-Type: application/json\r\nContent-Range: bytes 0-${part.length - 1}/9999\r\nContent-Length: ${part.length}\r\n\r\n$part") }
        val (bytes, _) = relayAll(ytiGet, 1); val (a, _) = parseAnswers(bytes)
        assertEquals(part, String(a[0].body))
    }
    @Test fun chunkExtensionsAndTrailersOnAnHtmlAnswerAreConsumedAndTheNextAnswerIsIntact() {
        val chunked = "${Integer.toHexString(PAGE.length)};name=value\r\n$PAGE\r\n0;last\r\nX-Trailer: 1\r\nX-Other: 2\r\n\r\n"
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nTransfer-Encoding: chunked\r\nTrailer: X-Trailer\r\n\r\n$chunked") }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(getDocFeed + getDocFeed, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertTrue(String(a[0].body).contains("<!--INJ-->")); assertTrue("trailers are not forwarded as headers", a[0].h("X-Trailer").isEmpty()); assertEquals("second", String(a[1].body))
    }
    @Test fun chunkExtensionsAndUpperCaseHexOnAPlainAnswerAreRelayed() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nTransfer-Encoding: chunked\r\n\r\nA;x=1\r\n0123456789\r\n0\r\n\r\n") }
        val (bytes, _) = relayAll(get, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals("0123456789", String(a[0].body))
    }
    @Test fun badChunkSizeFromTheOriginEndsInAnAnswerNotAHang() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\nabc\r\n0\r\n\r\n") }
        val (bytes, res) = relayAll(post0(), 1)
        assertEquals(listOf(false), res); assertTrue(String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 502"))
    }
    @Test fun nestedContentEncodingGoesThroughUntouchedWithMatchingLength() {
        val raw = ByteArray(300) { (it * 7).toByte() }
        script.add { s, _ -> s.outputStream.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip, br\r\nContent-Length: ${raw.size}\r\n\r\n").toByteArray() + raw); s.outputStream.flush() }
        val (bytes, _) = relayAll(getDocFeed, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertArrayEquals(raw, a[0].body); assertEquals(listOf("Content-Encoding: gzip, br"), a[0].h("Content-Encoding").map { it.trim() })
    }

    /* ---- lane/outcome-filtered-r7: POST replay on a stale pooled socket, and request-side refusals ---- */
    private fun postOf(path: String, body: String = "") = "POST $path HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${body.length}\r\n\r\n$body"
    @Test fun postOnAPooledSocketThatTimesOutWaitingForTheAnswerIsNotSentTwice() {
        val posts = AtomicInteger()
        script.add { s, _ ->
            ok(s, "first")
            try { val h = readHead(s.inputStream); if (h != null && h.startsWith("POST")) posts.incrementAndGet(); Thread.sleep(3000) } catch (_: Exception) {}
        }
        script.add { s, r -> if (r.method == "POST") posts.incrementAndGet(); ok(s, "retried") }
        val (bytes, _) = relayAll(get + postOf("/youtubei/v1/log_event", "payload"), 2, rt = 600)   /* the origin stays silent for 3 s: this test needs the read to time out, so a short rt of its own */
        assertEquals("a slow origin is not a stale socket: the POST reached it once and must not be replayed", 1, posts.get())
        assertTrue(String(bytes, Charsets.ISO_8859_1).contains("HTTP/1.1 502"))
    }
    @Test fun postAfterTheOriginClosedThePooledSocketGetsAClean502AndIsNotResent() {
        val posts = AtomicInteger()
        script.add { s, _ -> ok(s, "first") }   /* the harness closes the origin side after the behavior: the pooled socket the POST below reuses is dead */
        script.add { s, r -> if (r.method == "POST") posts.incrementAndGet(); ok(s, "fresh") }
        val out = ByteArrayOutputStream(); val p = pool()
        val inp1 = BufferedInputStream(get.toByteArray().inputStream()); Http1.relay(inp1, out, "www.youtube.com", p, injecting)
        val inp2 = BufferedInputStream(postOf("/youtubei/v1/log_event", "payload").toByteArray().inputStream()); val k = Http1.relay(inp2, out, "www.youtube.com", p, injecting)
        val (a, left) = parseAnswers(out.toByteArray())
        assertFalse("a 502 ends the client connection", k); assertEquals(0, left); assertEquals(2, a.size)
        assertTrue("a dead pooled socket is a clean 502 for a mutating POST: ${a[1].status}", a[1].status.startsWith("HTTP/1.1 502"))
        assertEquals("no origin ever saw the POST: a retry cannot tell 'origin closed first' from 'origin processed it'", 0, posts.get())
        assertEquals("no second origin connection was opened for a retry", 1, hits.get())
    }
    @Test fun http10OriginThatClosesAfterTheAnswerDoesNotBreakTheNextPost() {
        val posts = AtomicInteger()
        script.add { s, _ -> w(s, "HTTP/1.0 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 5\r\n\r\nfirst"); s.close() }
        script.add { s, r -> if (r.method == "POST") posts.incrementAndGet(); ok(s, "fresh") }
        val out = ByteArrayOutputStream(); val p = pool()
        Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), out, "www.youtube.com", p, injecting)
        Thread.sleep(com.ytfocus.app.Slow.ms(300))
        Http1.relay(BufferedInputStream(postOf("/youtubei/v1/log_event", "payload").toByteArray().inputStream()), out, "www.youtube.com", p, injecting)
        val (a, _) = parseAnswers(out.toByteArray())
        assertEquals("fresh", String(a[1].body)); assertEquals(1, posts.get())
    }

    @Test fun transferEncodingOtherThanChunkedIs501AndNothingGoesUpstream() {
        for (te in listOf("gzip", "chunked, gzip", "identity", "xchunked")) {
            seen.clear(); record()
            val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: $te\r\nContent-Length: 5\r\n\r\nhello", 1)
            val s = String(bytes, Charsets.ISO_8859_1)
            assertEquals(te, listOf(false), res); assertTrue("$te: " + s.take(40), s.startsWith("HTTP/1.1 501")); assertEquals(te, 0, seen.size)
        }
    }
    @Test fun requestSmugglingAttemptInAChunkIsOneUpstreamRequestWithTheTextAsBody() {
        record(); record("second")
        val inner = "GET /evil HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
        val req = "POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 4\r\nTransfer-Encoding: chunked\r\n\r\n${Integer.toHexString(inner.length)}\r\n$inner\r\n0\r\n\r\n"
        val (bytes, res) = relayAll(req, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true), res); assertEquals(0, left); assertEquals(1, a.size)
        assertEquals("one request upstream", 1, seen.size); assertEquals(inner, String(seen[0].body)); assertEquals("/youtubei/v1/next", seen[0].path)
    }
    @Test fun bareCarriageReturnInAHeaderValueNeverReachesTheOriginAsACarriageReturnOrANewHeader() {
        record()
        relayAll("GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nX-Bad: a\rInjected: 1\r\n\r\n", 1)
        val h = seen[0].head
        assertFalse("no bare CR upstream", Regex("\r(?!\n)").containsMatchIn(h)); assertFalse("no header was born from the CR", h.contains("\r\nInjected:"))
    }
    @Test fun connectInsideTheTunnelIs501AndNothingGoesUpstream() {
        record()
        val (bytes, res) = relayAll("CONNECT evil.example:443 HTTP/1.1\r\nHost: evil.example:443\r\n\r\n", 1)
        assertEquals(listOf(false), res); assertTrue(String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 501")); assertEquals(0, seen.size)
    }
    @Test fun websocketUpgradeIs501AndNothingGoesUpstream() {
        record()
        val (bytes, res) = relayAll("GET /ws HTTP/1.1\r\nHost: www.youtube.com\r\nConnection: keep-alive, Upgrade\r\nUpgrade: websocket\r\n\r\n", 1)
        assertEquals(listOf(false), res); assertTrue(String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 501")); assertEquals(0, seen.size)
    }
    @Test fun upgradeInsecureRequestsIsNotAnUpgrade() {
        record()
        val (bytes, res) = relayAll("GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nUpgrade-Insecure-Requests: 1\r\n\r\n", 1)
        assertEquals(listOf(true), res); assertTrue(String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 200")); assertEquals(1, seen.size)
    }
    @Test fun absoluteFormRequestTargetIsRelayedOnlyToTheTunnelHost() {
        record()
        val (bytes, res) = relayAll("GET http://other.example/feed HTTP/1.1\r\nHost: other.example\r\n\r\n", 1)
        assertEquals(listOf(true), res); assertEquals(1, parseAnswers(bytes).first.size); assertEquals("only the pool's route (the tunnel host) is contacted", 1, hits.get())
    }

    /* ---- lane/outcome-filtered-r7: streaming answers (SSE / long-poll) and the origin read timeout ---- */
    /** Runs one relay with a client stream that stamps when each piece arrives. */
    private class Stamped : java.io.OutputStream() {
        val t0 = System.nanoTime(); val log = java.util.concurrent.CopyOnWriteArrayList<Pair<Long, String>>(); val all = ByteArrayOutputStream()
        @Synchronized override fun write(b: Int) { all.write(b); log.add(((System.nanoTime() - t0) / 1_000_000) to b.toChar().toString()) }
        @Synchronized override fun write(b: ByteArray, off: Int, len: Int) { all.write(b, off, len); log.add(((System.nanoTime() - t0) / 1_000_000) to String(b, off, len, Charsets.ISO_8859_1)) }
        fun firstMsOf(s: String): Long = log.firstOrNull { it.second.contains(s) }?.first ?: -1L
    }
    private fun relayStamped(req: String, rt: Int = 30_000): Stamped {
        val out = Stamped(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool(rt = rt), injecting) } catch (e: Throwable) { err = e } }
        th.join(com.ytfocus.app.Slow.ms(20_000)); assertFalse(th.isAlive); assertNull(err); return out
    }
    @Test fun unframedEventStreamIsForwardedAsItArrivesNotAfterTheOriginCloses() {
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-cache\r\n\r\ndata: 1\n\n")
            Thread.sleep(com.ytfocus.app.Slow.ms(1_500)); w(s, "data: 2\n\n")
        }
        val o = relayStamped(get)
        assertTrue("both events arrive", String(o.all.toByteArray()).contains("data: 2"))
        val first = o.firstMsOf("data: 1")
        assertTrue("first event reaches the client at ${first} ms, long before the origin's 2nd event at ${com.ytfocus.app.Slow.ms(1_500)} ms", first in 0..com.ytfocus.app.Slow.ms(1_000))
        assertTrue(String(o.all.toByteArray(), Charsets.ISO_8859_1).contains("Connection: close"))
    }
    @Test fun chunkedEventStreamIsForwardedAsItArrives() {
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nTransfer-Encoding: chunked\r\n\r\n9\r\ndata: 1\n\n\r\n")
            Thread.sleep(com.ytfocus.app.Slow.ms(1_500)); w(s, "9\r\ndata: 2\n\n\r\n0\r\n\r\n")
        }
        val o = relayStamped(get)
        val first = o.firstMsOf("data: 1"); assertTrue("first event at $first ms", first in 0..com.ytfocus.app.Slow.ms(1_000))
        assertTrue(String(o.all.toByteArray()).contains("data: 2"))
    }
    @Test fun aSteadyStreamIsNotCutByTheIdleReadTimeout() {
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nTransfer-Encoding: chunked\r\n\r\n")
            repeat(6) { w(s, "9\r\ndata: $it\n\n\r\n"); Thread.sleep(com.ytfocus.app.Slow.ms(300)) }   /* 1.8 s in total, each gap well under the 1.5 s read timeout (both scaled: on a slow box a 300 ms gap can stretch past a fixed 600 ms timeout and cut the stream) */
            w(s, "0\r\n\r\n")
        }
        val o = relayStamped(get, rt = 1_500)
        assertTrue(String(o.all.toByteArray()).contains("data: 5"))
    }
    @Test fun aSilentOriginBecomesA502AtTheReadTimeoutNotAHang() {
        script.add { s, _ -> Thread.sleep(com.ytfocus.app.Slow.ms(4_000)); try { s.close() } catch (_: Exception) {} }
        val t0 = System.currentTimeMillis()
        val o = relayStamped("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 0\r\n\r\n", rt = 600)
        val ms = System.currentTimeMillis() - t0
        assertTrue(String(o.all.toByteArray(), Charsets.ISO_8859_1).startsWith("HTTP/1.1 502")); assertTrue("502 after the read timeout (600 ms), got $ms ms", ms in 500..com.ytfocus.app.Slow.ms(2_500))
    }
    @Test fun jsonOverTheBodyBudgetFromASlowOriginIsStreamedNotHeldBack() = withJsonFilter {
        val old = BodyBudget.LIMIT
        try {
            BodyBudget.LIMIT = 100 * 1024
            val body = """{"contents":[${vr("badword")}],"pad":"${"x".repeat(300 * 1024)}"}"""
            script.add { s, _ -> w(s, jsonResp(body)) }
            /* another flow holds the whole budget: a lone flow always gets what it asks, so without a holder this body would be rewritten */
            val other = BodyHold(); other.force(100L * 1024)
            val o = try { relayStamped(ytiGet) } finally { other.all() }
            assertTrue(String(o.all.toByteArray(), Charsets.ISO_8859_1).contains("badword"))   /* over budget: sent unrewritten (skipped), as designed */
        } finally { BodyBudget.LIMIT = old }
    }

    /* ---- lane/outcome-filtered-r7: Content-Encoding on the HTML path (labels, truncation, bombs). Most are guards: predicted GREEN. ---- */
    private fun rawSend(s: SSLSocket, type: String, enc: String?, bytes: ByteArray, clOverride: Long? = null) {
        val head = "HTTP/1.1 200 OK\r\nContent-Type: $type\r\n" + (if (enc != null) "Content-Encoding: $enc\r\n" else "") + "Content-Length: ${clOverride ?: bytes.size.toLong()}\r\n\r\n"
        s.outputStream.write(head.toByteArray(Charsets.ISO_8859_1) + bytes); s.outputStream.flush()
    }
    private val html11 = getDocFeed
    private val html10 = getDocFeed.replace("HTTP/1.1", "HTTP/1.0")   /* HTTP/1.0 request line: the head-first stream is off, so this is the buffered path */
    private fun passedThrough(req: String, enc: String, raw: ByteArray, label: String) {
        seen.clear(); script.clear()
        script.add { s, _ -> rawSend(s, "text/html; charset=utf-8", enc, raw) }
        val (bytes, _) = relayAll(req, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(label, 0, left); assertArrayEquals("$label: body untouched", raw, a[0].body)
        assertEquals("$label: label kept", listOf("Content-Encoding: $enc"), a[0].h("Content-Encoding").map { it.trim() })
        assertEquals("$label: framing matches", raw.size, bodyLen(String(bytes, 0, minOf(bytes.size, 2000), Charsets.ISO_8859_1).let { "\r\n" + it.substringAfter("\r\n") }))
    }
    @Test fun unsupportedOrNestedEncodingsOfAnHtmlPageGoThroughUntouched() {
        val raw = gz(PAGE.toByteArray())
        for (enc in listOf("zstd", "gzip, gzip", "x-gzip", "br, gzip", "compress")) for (req in listOf(html11, html10)) passedThrough(req, enc, raw, "$enc ${req.substringAfter("HTTP/").take(3)}")
    }
    @Test fun aPlainBodyLabelledGzipIsRewrittenAsIdentityNotRelayedWithTheLabel() {
        /* the label used to travel with the plain bytes: the browser then fails to decode the page and shows nothing.
           A body that does not start with the gzip header was never compressed, so it is served as identity, and that makes
           it a page the filter can and must rewrite: the bytes are the page with the payload spliced in, not the origin's
           bytes untouched. Untouched bytes would render the page UNFILTERED, the silent pass this lane closes
           (EncodingRewriteTest.aPageLabelledGzipThatIsNotCompressedReachesTheBrowserIntact pins the same rule). */
        val raw = PAGE.toByteArray()
        val expect = String(raw, Charsets.UTF_8).replace("</head>", "<!--INJ--></head>").toByteArray(Charsets.UTF_8)
        for (req in listOf(html11, html10)) {
            seen.clear(); script.clear()
            script.add { s, _ -> rawSend(s, "text/html; charset=utf-8", "gzip", raw) }
            val (bytes, _) = relayAll(req, 1); val (a, left) = parseAnswers(bytes)
            assertEquals("mislabelled: one answer", 0, left)
            assertEquals("mislabelled: identity", listOf("Content-Encoding: identity"), a[0].h("Content-Encoding").map { it.trim() })
            assertArrayEquals("mislabelled: served as identity it is a page the filter rewrites, so the bytes carry the payload and a fresh Content-Length", expect, a[0].body)
        }
    }
    @Test fun anEmptyBodyLabelledGzipIsRelayedAsIs() {
        for (req in listOf(html11, html10)) passedThrough(req, "gzip", ByteArray(0), "empty gzip ${req.substringAfter("HTTP/").take(3)}")
    }
    @Test fun aGzipCutShortButProperlyFramedIsRelayedUntouchedWhenItBreaksBeforeTheHead() {
        val cut = gz(PAGE.toByteArray()).copyOf(24)
        for (req in listOf(html11, html10)) passedThrough(req, "gzip", cut, "cut gzip ${req.substringAfter("HTTP/").take(3)}")
    }
    private fun looksComplete(bytes: ByteArray): Boolean = try { val (a, left) = parseAnswers(bytes); left == 0 && a.size == 1 && a[0].status.contains("200") } catch (_: Throwable) { false }
    @Test fun aBigGzipCutLateDoesNotLookLikeACompleteAnswer() {
        val big = gz(bigTail(1).toByteArray()); val cut = big.copyOf(big.size * 6 / 10 + 1)
        script.add { s, _ -> rawSend(s, "text/html; charset=utf-8", "gzip", cut) }
        val (bytes, res) = relayAll(html11, 1)
        assertFalse("a truncated page must not be presented as a finished chunked/CL answer", looksComplete(bytes) && String(bytes, Charsets.ISO_8859_1).contains("</html>"))
        assertEquals(listOf(false), res.take(1))
    }
    @Test fun originThatClosesBeforeTheAnnouncedContentLengthOnGzipHtmlDoesNotLookComplete() {
        val g = gz(PAGE.toByteArray())
        for (i in 0..1) script.add { s, _ -> rawSend(s, "text/html; charset=utf-8", "gzip", g, clOverride = g.size + 500L); s.close() }
        val (bytes, res) = relayAll(html11, 1)
        assertFalse(looksComplete(bytes) && String(bytes, Charsets.ISO_8859_1).contains("<!--INJ-->")); assertEquals(listOf(false), res.take(1))
    }

    private fun bombPage(mb: Int) = ("<html><head></head><body>" + "a".repeat(mb * 1024 * 1024) + "</body></html>").toByteArray()
    @Test fun gzipBombWithAnHonestTrailerOnTheBufferedPathIsPassedThroughCompressed() = withTracker {
        val bomb = gz(bombPage(30)); assertTrue("fixture compresses well", bomb.size < 200_000)
        script.add { s, _ -> rawSend(s, "text/html; charset=utf-8", "gzip", bomb) }
        val (bytes, _) = relayAll(html10, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertArrayEquals(bomb, a[0].body); assertEquals(1, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).pageSkipped)
    }
    @Test fun gzipBombWithALyingTrailerOnTheBufferedPathIsPassedThroughCompressed() {
        val bomb = gz(bombPage(30)); val n = bomb.size
        bomb[n - 4] = (1000 and 0xff).toByte(); bomb[n - 3] = 3; bomb[n - 2] = 0; bomb[n - 1] = 0   /* ISIZE says 1000 */
        script.add { s, _ -> rawSend(s, "text/html; charset=utf-8", "gzip", bomb) }
        val (bytes, _) = relayAll(html10, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertArrayEquals(bomb, a[0].body)
        assertEquals("nothing stays charged", 0L, BodyBudget.inUse())
    }
    @Test fun gzipBombOnTheStreamedPathCompletesWithoutHoldingItAndLeavesNoCharge() {
        val bomb = gz(bombPage(30))
        script.add { s, _ -> rawSend(s, "text/html; charset=utf-8", "gzip", bomb) }
        val (bytes, res) = relayAll(html11, 1)
        assertEquals(listOf(true), res); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals("the page, decoded, streamed past the tail cap", bombPage(30).size, a[0].body.size - "<!--INJ-->".length)
        assertEquals(0L, BodyBudget.inUse()); assertEquals(0L, TailBudgetInUse())
    }
    private fun TailBudgetInUse(): Long = TailBudget.inUse()

    /* ---- lane/outcome-filtered-r7, critique 10: replay-on-timeout only for read APIs; one body limit; every Transfer-Encoding line counts ---- */
    private fun staleTimeout(path: String): Pair<Int, String> {
        seen.clear(); script.clear()
        val posts = AtomicInteger()
        script.add { s, _ -> ok(s, "first"); try { val h = readHead(s.inputStream); if (h != null && h.startsWith("POST")) posts.incrementAndGet(); Thread.sleep(3000) } catch (_: Exception) {} }
        script.add { s, r -> if (r.method == "POST") posts.incrementAndGet(); ok(s, "retried") }
        val (bytes, _) = relayAll(get + postOf(path, "x"), 2, rt = 600)   /* the origin stays silent for 3 s: the read must time out, so a short rt of its own */
        val answers = String(bytes, Charsets.ISO_8859_1)
        return posts.get() to answers.substring(answers.lastIndexOf("HTTP/1.1 "), minOf(answers.length, answers.lastIndexOf("HTTP/1.1 ") + 12))
    }
    @Test fun readOnlyApiPostsAreReplayedOnAFreshSocketAfterAPooledTimeout() {
        for (p in listOf("/youtubei/v1/browse", "/youtubei/v1/next?prettyPrint=false", "/youtubei/v1/player", "/youtubei/v1/search", "/youtubei/v1/guide", "/youtubei/v1/get_watch", "/youtubei/v1/att/get")) {
            val (posts, status) = staleTimeout(p)
            assertEquals("$p: sent to the stale socket, then once more to a fresh one", 2, posts); assertEquals(p, "HTTP/1.1 200", status.trim())
        }
    }
    @Test fun mutatingApiPostsAreNeverReplayedAfterATimeout() {
        for (p in listOf("/youtubei/v1/log_event", "/youtubei/v1/comment/create_comment", "/youtubei/v1/like/like", "/youtubei/v1/subscription/subscribe", "/youtubei/v1/browse/edit_playlist", "/youtubei/v1/playlist/create", "/youtubei/v1/notification/record_interactions")) {
            val (posts, status) = staleTimeout(p)
            assertEquals("$p: exactly one send", 1, posts); assertEquals(p, "HTTP/1.1 502", status.trim())
        }
    }
    /* ---- lane/post-replay-guard: a mutating POST is never replayed unless a READ api saw a literal read timeout ----
       A cut connection (RST), a clean EOF or a provider-wrapped timeout (SSLException("Read timed out")) cannot be told
       apart from "the origin processed the request and the connection died on the way back", so they are a clean 502. */
    @Test fun mutatingPostOnAPooledSocketCutMidAnswerWaitIsNotSentTwice() {
        val posts = AtomicInteger()
        script.add { s, _ ->
            ok(s, "first")
            try { val h = readHead(s.inputStream); if (h != null && h.startsWith("POST")) { posts.incrementAndGet(); s.setSoLinger(true, 0); s.close() } } catch (_: Exception) {}
        }
        script.add { s, r -> if (r.method == "POST") posts.incrementAndGet(); ok(s, "retried") }
        val (bytes, _) = relayAll(get + postOf("/youtubei/v1/log_event", "payload"), 2)
        val answers = String(bytes, Charsets.ISO_8859_1)
        assertEquals("the POST reached the origin once and must never be sent again", 1, posts.get())
        assertEquals("no second origin connection was opened for a retry", 1, hits.get())
        assertTrue("a cut pooled socket on a mutating POST is a clean 502: " + answers.take(100), answers.contains("HTTP/1.1 502"))
    }
    @Test fun mutatingPostOnAPooledSocketWithAProviderWrappedTimeoutIsNotSentTwice() {
        val posts = AtomicInteger(); val armed = AtomicBoolean()
        script.add { s, _ ->
            ok(s, "first")
            try { val h = readHead(s.inputStream); if (h != null && h.startsWith("POST")) { posts.incrementAndGet(); Thread.sleep(com.ytfocus.app.Slow.ms(30_000)) } } catch (_: Exception) {}
        }
        script.add { s, r -> if (r.method == "POST") posts.incrementAndGet(); ok(s, "retried") }
        val out = ByteArrayOutputStream(); val p = wrappingTimeoutPool(armed)
        Http1.relay(BufferedInputStream(get.toByteArray().inputStream()), out, "www.youtube.com", p, injecting)
        armed.set(true)
        val k = Http1.relay(BufferedInputStream(postOf("/youtubei/v1/log_event", "payload").toByteArray().inputStream()), out, "www.youtube.com", p, injecting)
        val answers = String(out.toByteArray(), Charsets.ISO_8859_1)
        assertFalse("a 502 ends the client connection", k)
        assertEquals("the POST reached the origin once and must never be sent again", 1, posts.get())
        assertEquals("no second origin connection was opened for a retry", 1, hits.get())
        assertTrue("an SSLException that only wraps a timeout is not a literal SocketTimeoutException: clean 502, no replay: " + answers.take(100), answers.contains("HTTP/1.1 502"))
    }
    /* A pool whose sockets throw SSLException("Read timed out") on the first read after the first write once armed: some
       providers wrap a read timeout instead of throwing SocketTimeoutException, and the relay must not take that as a
       safe-to-replay signal. The wrote flag keeps the pool's own stale probe (a read before any write) deterministic. */
    private fun wrappingTimeoutPool(armed: AtomicBoolean): TrackedPool {
        val inner = clientCtx.socketFactory
        fun wrap(d: SSLSocket): SSLSocket = object : SSLSocket() {
            val wrote = AtomicBoolean()
            override fun getInputStream(): InputStream = object : InputStream() {
                override fun read(): Int = if (armed.get() && wrote.get()) throw SSLException("Read timed out") else d.inputStream.read()
                override fun read(b: ByteArray, off: Int, len: Int): Int = if (armed.get() && wrote.get()) throw SSLException("Read timed out") else d.inputStream.read(b, off, len)
                override fun available(): Int = d.inputStream.available()
                override fun close() = d.inputStream.close()
            }
            override fun getOutputStream(): java.io.OutputStream = object : java.io.FilterOutputStream(d.outputStream) {
                override fun write(b: Int) { if (armed.get()) wrote.set(true); super.write(b) }
                override fun write(b: ByteArray, off: Int, len: Int) { if (armed.get()) wrote.set(true); super.write(b, off, len) }
            }
            override fun getSupportedCipherSuites(): Array<String> = d.supportedCipherSuites
            override fun getEnabledCipherSuites(): Array<String> = d.enabledCipherSuites
            override fun setEnabledCipherSuites(suites: Array<String>) { d.enabledCipherSuites = suites }
            override fun getSupportedProtocols(): Array<String> = d.supportedProtocols
            override fun getEnabledProtocols(): Array<String> = d.enabledProtocols
            override fun setEnabledProtocols(protocols: Array<String>) { d.enabledProtocols = protocols }
            override fun getSession(): SSLSession = d.session
            override fun getHandshakeSession(): SSLSession = d.handshakeSession ?: d.session
            override fun getSSLParameters(): SSLParameters = d.sslParameters
            override fun setSSLParameters(p: SSLParameters) { d.sslParameters = p }
            override fun addHandshakeCompletedListener(l: HandshakeCompletedListener) = d.addHandshakeCompletedListener(l)
            override fun removeHandshakeCompletedListener(l: HandshakeCompletedListener) = d.removeHandshakeCompletedListener(l)
            override fun startHandshake() = d.startHandshake()
            override fun setUseClientMode(mode: Boolean) { d.useClientMode = mode }
            override fun getUseClientMode(): Boolean = d.useClientMode
            override fun setNeedClientAuth(need: Boolean) { d.needClientAuth = need }
            override fun getNeedClientAuth(): Boolean = d.needClientAuth
            override fun setWantClientAuth(want: Boolean) { d.wantClientAuth = want }
            override fun getWantClientAuth(): Boolean = d.wantClientAuth
            override fun setEnableSessionCreation(flag: Boolean) { d.enableSessionCreation = flag }
            override fun getEnableSessionCreation(): Boolean = d.enableSessionCreation
            override fun close() = d.close()
            override fun isClosed(): Boolean = d.isClosed
            override fun isConnected(): Boolean = d.isConnected
            override fun isBound(): Boolean = d.isBound
            override fun isInputShutdown(): Boolean = d.isInputShutdown
            override fun isOutputShutdown(): Boolean = d.isOutputShutdown
            override fun shutdownInput() = d.shutdownInput()
            override fun shutdownOutput() = d.shutdownOutput()
            override fun getInetAddress(): InetAddress = d.inetAddress
            override fun getLocalAddress(): InetAddress = d.localAddress
            override fun getPort(): Int = d.port
            override fun getLocalPort(): Int = d.localPort
            override fun getRemoteSocketAddress(): java.net.SocketAddress = d.remoteSocketAddress
            override fun getLocalSocketAddress(): java.net.SocketAddress = d.localSocketAddress
            override fun setSoTimeout(t: Int) { d.soTimeout = t }
            override fun getSoTimeout(): Int = d.soTimeout
            override fun setSoLinger(on: Boolean, linger: Int) { d.setSoLinger(on, linger) }
            override fun getSoLinger(): Int = d.soLinger
            override fun setTcpNoDelay(on: Boolean) { d.tcpNoDelay = on }
            override fun getTcpNoDelay(): Boolean = d.tcpNoDelay
            override fun setKeepAlive(on: Boolean) { d.keepAlive = on }
            override fun getKeepAlive(): Boolean = d.keepAlive
            override fun setReceiveBufferSize(size: Int) { d.receiveBufferSize = size }
            override fun getReceiveBufferSize(): Int = d.receiveBufferSize
            override fun setSendBufferSize(size: Int) { d.sendBufferSize = size }
            override fun getSendBufferSize(): Int = d.sendBufferSize
            override fun setReuseAddress(on: Boolean) { d.reuseAddress = on }
            override fun getReuseAddress(): Boolean = d.reuseAddress
            override fun toString(): String = d.toString()
        }
        val f = object : SSLSocketFactory() {
            override fun getDefaultCipherSuites(): Array<String> = inner.defaultCipherSuites
            override fun getSupportedCipherSuites(): Array<String> = inner.supportedCipherSuites
            override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket = wrap(inner.createSocket(s, host, port, autoClose) as SSLSocket)
            override fun createSocket(host: String, port: Int): Socket = wrap(inner.createSocket(host, port) as SSLSocket)
            override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket = wrap(inner.createSocket(host, port, localHost, localPort) as SSLSocket)
            override fun createSocket(address: InetAddress, port: Int): Socket = wrap(inner.createSocket(address, port) as SSLSocket)
            override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket = wrap(inner.createSocket(address, port, localAddress, localPort) as SSLSocket)
        }
        return TrackedPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) }, sslFactory = { f }, readTimeoutMs = 10_000)
    }
    @Test fun readOnlyApiClassifierIsExact() {
        for (p in listOf("/youtubei/v1/browse", "/youtubei/v1/next", "/youtubei/v1/player", "/youtubei/v1/search?x=1", "/youtubei/v1/guide", "/youtubei/v1/get_transcript", "/youtubei/v1/att/get")) assertTrue(p, Http1.isReadOnlyApi(p))
        for (p in listOf("/youtubei/v1/browse/edit_playlist", "/youtubei/v1/log_event", "/youtubei/v1/nextfoo", "/youtubei/v1/get_x/y", "/youtubei/v2/browse", "/feed", "/youtubei/v1/", "/xyoutubei/v1/browse")) assertFalse(p, Http1.isReadOnlyApi(p))
    }

    @Test fun listFormContentLengthIsOneValueAndAnUploadOverTheStreamMinimumIsNotBuffered() {
        /* a repeated list value is one length; over STREAM_REQ_MIN the body is streamed to the origin, so the 16 MiB buffered cap (readRequestBody) does not apply to it */
        assertEquals(20_000_000L, Http1.requestContentLength(listOf("Content-Length: 20000000, 20000000")))
        assertTrue(20_000_000L > Http1.STREAM_REQ_MIN)
    }
    @Test fun readRequestBodyRefusesAContentLengthOver16MiBLikeTheChunkedCap() {
        try { Http1.readRequestBody(listOf("Content-Length: 17000000"), BufferedInputStream("abc".byteInputStream())); fail("expected BodyTooLarge") } catch (e: Http1.BodyTooLarge) { }
    }
    @Test fun twoTransferEncodingLinesAreAllChecked() {
        for (lines in listOf("Transfer-Encoding: identity\r\nTransfer-Encoding: chunked\r\n", "Transfer-Encoding: chunked\r\nTransfer-Encoding: gzip\r\n", "Transfer-Encoding: gzip\r\nTransfer-Encoding: chunked\r\n")) {
            seen.clear(); script.clear(); record()
            val (bytes, res) = relayAll("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\n${lines}Content-Length: 4\r\n\r\n0\r\n\r\n", 1)
            assertEquals(lines, listOf(false), res); assertTrue(lines + String(bytes, Charsets.ISO_8859_1).take(30), String(bytes, Charsets.ISO_8859_1).startsWith("HTTP/1.1 501")); assertEquals(lines, 0, seen.size)
        }
    }
    @Test fun readRequestBodyFindsChunkedOnAnyTransferEncodingLine() {
        val body = Http1.readRequestBody(listOf("Transfer-Encoding: identity", "Transfer-Encoding: chunked"), BufferedInputStream("5\r\nhello\r\n0\r\n\r\n".byteInputStream()))
        assertEquals("hello", String(body))
    }

    /* ---- lane/proxy-framing RED: the announced Trailer header must not survive re-framing ---- */

    @Test fun announcedTrailerHeaderIsNotForwardedOnABufferedAnswer() {
        val chunked = Integer.toHexString(PAGE.length) + "\r\n" + PAGE + "\r\n0\r\nX-T: 1\r\n\r\n"
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nTransfer-Encoding: chunked\r\nTrailer: X-T\r\n\r\n" + chunked) }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get2, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertTrue("we consume and drop trailers, so we must not announce them: " + a[0].h("Trailer"), a[0].h("Trailer").isEmpty())
        assertTrue("trailer fields never become headers", a[0].h("X-T").isEmpty())
        assertEquals("second", String(a[1].body))
    }

    @Test fun announcedTrailerHeaderIsNotForwardedOnAStreamedAnswer() {
        val big = "x".repeat(200_000)
        val chunked = Integer.toHexString(big.length) + "\r\n" + big + "\r\n0\r\nX-T: 1\r\n\r\n"
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nTransfer-Encoding: chunked\r\nTrailer: X-T\r\n\r\n" + chunked) }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get2, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertTrue("we consume and drop trailers, so we must not announce them: " + a[0].h("Trailer"), a[0].h("Trailer").isEmpty())
        assertTrue("trailer fields never become headers", a[0].h("X-T").isEmpty())
        assertEquals("second", String(a[1].body))
    }

    /* ---- lane/proxy-framing: pins for branches the earlier audits did not reach ---- */

    @Test fun lyingOriginHeadAnswerWithBodyBytesDoesNotPoisonTheNextAnswer() {
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 5\r\n\r\nxxxxx")
            try { readHead(s.inputStream); ok(s, "second") } catch (_: Exception) {}
        }
        script.add { s, _ -> ok(s, "second") }   /* the relay does not pool a socket with unread bytes: the next request opens a fresh one */
        val (bytes, res) = relayAll(get.replace("GET", "HEAD") + get.replace("/feed", "/second"), 2)
        val (a, left) = parseAnswers(bytes, listOf(true, false))
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertEquals(0, a[0].body.size)
        assertTrue("second answer is a clean 200, not the lying bytes: " + a[1].status, a[1].status.contains("200"))
        assertEquals("second", String(a[1].body))
    }

    @Test fun noContent204WithAContentLengthDropsItAndTheNextAnswerParses() {
        script.add { s, _ -> w(s, "HTTP/1.1 204 No Content\r\nContent-Length: 5\r\n\r\n") }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get2, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertTrue("a 204 must not carry a Content-Length: " + a[0].h("Content-Length"), a[0].h("Content-Length").isEmpty())
        assertEquals("second", String(a[1].body))
    }

    @Test fun notModified304KeepsTheOriginContentLengthWithoutABody() {
        script.add { s, _ -> w(s, "HTTP/1.1 304 Not Modified\r\nETag: \"x\"\r\nContent-Length: 5\r\n\r\n") }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get2, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertEquals(0, a[0].body.size)
        assertEquals("the validator answer keeps its own length (a HEAD must describe its GET)", listOf("Content-Length: 5"), a[0].h("Content-Length").map { it.trim() })
        assertEquals("second", String(a[1].body))
    }

    @Test fun headAnsweredChunkedKeepsKeepAliveWithoutAnyFramingHeader() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nTransfer-Encoding: chunked\r\n\r\n") }
        script.add { s, _ -> ok(s, "second") }
        val (bytes, res) = relayAll(get.replace("GET", "HEAD") + get.replace("/feed", "/second"), 2)
        val (a, left) = parseAnswers(bytes, listOf(true, false))
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertTrue("no framing headers on a bodiless answer: " + a[0].headers, a[0].h("Content-Length").isEmpty() && a[0].h("Transfer-Encoding").isEmpty())
        assertEquals("second", String(a[1].body))
    }

    @Test fun moreThanEightInterimAnswersIsAClean502() {
        val interims = "HTTP/1.1 103 Early Hints\r\nLink: </a>\r\n\r\n".repeat(9)
        script.add { s, _ -> w(s, interims + "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok") }
        script.add { s, _ -> w(s, interims + "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(1, a.size); assertTrue("an interim flood is a 502, not a hang: " + a[0].status, a[0].status.contains("502"))
    }

    @Test fun anInterimAnswersContentLengthDoesNotShapeTheFinalAnswer() {
        script.add { s, _ -> w(s, "HTTP/1.1 103 Early Hints\r\nContent-Length: 999\r\n\r\nHTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(1, a.size); assertEquals("ok", String(a[0].body))
        assertEquals(listOf("Content-Length: 2"), a[0].h("Content-Length").map { it.trim() })
    }

    @Test fun expect100ContinueIsAnsweredLocallyAndNeverReachesTheOrigin() {
        record()
        val post = "POST /feed HTTP/1.1\r\nHost: www.youtube.com\r\nExpect: 100-continue\r\nContent-Length: 5\r\n\r\nhello"
        val (bytes, res) = relayAll(post, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true), res); assertEquals(0, left)
        assertTrue("the 100 comes before the final answer: " + a[0].status, a[0].status.contains("100"))
        assertEquals(1, seen.size); assertEquals("hello", String(seen[0].body))
        assertFalse("Expect is a hop-by-hop ask to us, never sent upstream: " + seen[0].head, seen[0].head.lowercase().contains("expect"))
    }

    @Test fun requestTrailersAreConsumedAndTheNextPipelinedRequestParses() {
        record()
        script.add { s, _ -> ok(s, "second") }
        val post = "POST /feed HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\nX-T: 1\r\n\r\n"
        val (bytes, res) = relayAll(post + get.replace("/feed", "/second"), 2); val (a, left) = parseAnswers(bytes)
        assertEquals(listOf(true, true), res); assertEquals(0, left); assertEquals(2, a.size)
        assertEquals("hello", String(seen[0].body)); assertEquals("second", String(a[1].body))
    }

    /* ---- lane/proxy-hop RED: hop-by-hop fields (RFC 9110 7.6.1) must not cross the proxy ---- */

    @Test fun requestHeaderNamedByTheConnectionTokenIsDropped() {
        record()
        val req = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nConnection: keep-alive, X-Hop\r\nX-Hop: 1\r\n\r\n"
        val (_, res) = relayAll(req, 1)
        assertEquals(listOf(true), res); assertEquals(1, seen.size)
        assertFalse("a header named by Connection: is hop-by-hop and never reaches the origin: " + seen[0].head, seen[0].head.lowercase().contains("x-hop"))
        /* the relay sends its own single "Connection: keep-alive" to the origin; the client's token list never crosses */
        assertEquals(listOf("connection: keep-alive"), Regex("(?im)^connection:.*$").findAll(seen[0].head).map { it.value.trim().lowercase() }.toList())
    }

    @Test fun responseHeaderNamedByTheConnectionTokenIsDropped() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nConnection: X-Hop\r\nX-Hop: 1\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(1, a.size); assertEquals("ok", String(a[0].body))
        assertTrue("a header named by Connection: is hop-by-hop and never reaches the client: " + a[0].headers, a[0].h("X-Hop").isEmpty())
        assertTrue(a[0].h("Connection").isEmpty())
    }

    @Test fun requestKeepAliveAndTeAreHopByHopAndDropped() {
        record()
        val req = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nKeep-Alive: timeout=5\r\nTE: trailers\r\n\r\n"
        val (_, res) = relayAll(req, 1)
        assertEquals(listOf(true), res); assertEquals(1, seen.size)
        assertFalse("Keep-Alive is hop-by-hop: " + seen[0].head, Regex("(?im)^keep-alive:").containsMatchIn(seen[0].head))
        assertFalse("TE is hop-by-hop: " + seen[0].head, Regex("(?im)^te:").containsMatchIn(seen[0].head))
    }

    @Test fun originProxyConnectionIsDropped() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nProxy-Connection: keep-alive\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(1, a.size)
        assertTrue("Proxy-Connection never reaches the client: " + a[0].headers, a[0].h("Proxy-Connection").isEmpty())
    }

    @Test fun non101AnswerWithAnUpgradeHeaderDropsIt() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nUpgrade: h2c\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(1, a.size)
        assertTrue("an Upgrade header means nothing without a 101 and is hop-by-hop: " + a[0].headers, a[0].h("Upgrade").isEmpty())
    }

    /* ---- lane/proxy-hop: what hop-by-hop filtering must NOT drop ---- */

    @Test fun endToEndRequestHeadersReachTheOrigin() {
        record()
        val req = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nCookie: a=b\r\nAuthorization: Bearer t\r\nUser-Agent: Test\r\nSec-Fetch-Dest: document\r\nReferer: https://www.youtube.com/\r\nX-Custom: keep\r\n\r\n"
        val (_, res) = relayAll(req, 1)
        assertEquals(listOf(true), res); assertEquals(1, seen.size)
        val h = seen[0].head.lowercase()
        for (n in listOf("cookie: a=b", "authorization: bearer t", "user-agent: test", "sec-fetch-dest: document", "referer:", "x-custom: keep")) assertTrue("kept: $n", h.contains(n))
    }

    @Test fun endToEndResponseHeadersReachTheClient() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nETag: \"v1\"\r\nSet-Cookie: a=b\r\nCache-Control: max-age=60\r\nX-Custom: keep\r\nContent-Length: 2\r\n\r\nok") }
        val (bytes, _) = relayAll(get, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(1, a.size); assertEquals("ok", String(a[0].body))
        assertEquals(listOf("ETag: \"v1\""), a[0].h("ETag")); assertEquals(listOf("Set-Cookie: a=b"), a[0].h("Set-Cookie"))
        assertEquals(1, a[0].h("Content-Type").size); assertEquals(1, a[0].h("Cache-Control").size); assertEquals(listOf("X-Custom: keep"), a[0].h("X-Custom"))
        assertEquals(listOf("Content-Length: 2"), a[0].h("Content-Length").map { it.trim() })
    }

    /* ---- lane/proxy-slow4: youtubei JSON over MAX_REWRITE (8 MiB), by framing, encoding and boundary ---- */
    private val CAP = Http1.MAX_REWRITE_JSON   /* youtubei JSON is buffered up to this; HTML has its own cap, MAX_REWRITE */
    /** valid JSON of exactly [size] bytes that still has a filterable renderer inside */
    private fun jsonOfSize(size: Int): String {
        val pre = """{"contents":[${vr("badword")}],"pad":""""; val post = "\"}"
        return pre + "x".repeat(size - pre.length - post.length) + post
    }
    private fun skipped() = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).skipped
    private fun jsons() = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(0).jsons
    @Test fun bigJsonWithLengthIsPassedWholeAndCountedAsSkipped() = withJsonFilter {
        val body = jsonOfSize(CAP + 1024 * 1024)
        script.add { s, _ -> w(s, jsonResp(body)) }
        val (bytes, res) = relayAll(ytiGet, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertArrayEquals("whole body, not cut", body.toByteArray(), a[0].body)
        assertEquals(listOf(true), res)
        assertEquals("a youtubei JSON that goes through unfiltered is counted", 1, skipped()); assertEquals(0, jsons())
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun bigChunkedJsonIsPassedWholeCountedAsSkippedAndNextAnswerIsIntact() = withJsonFilter {
        val body = jsonOfSize(CAP + 1024 * 1024); val small = """{"contents":[${vr("badword")},${vr("fine")}]}"""
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nTransfer-Encoding: chunked\r\n\r\n" + chunkedOf(body)) }
        script.add { s, _ -> w(s, jsonResp(small)) }
        val (bytes, res) = relayAll(ytiGet + ytiGet, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertEquals(2, a.size); assertArrayEquals(body.toByteArray(), a[0].body)
        assertFalse(String(a[1].body).contains("badword")); assertTrue(String(a[1].body).contains("fine"))
        assertEquals(listOf(true, true), res); assertEquals(1, skipped()); assertEquals(1, jsons())
    }
    @Test fun bigCloseDelimitedJsonIsPassedWholeCountedAsSkippedAndConnectionEnds() = withJsonFilter {
        val body = jsonOfSize(CAP + 1024 * 1024)
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\n\r\n" + body) }
        val (bytes, res) = relayAll(ytiGet, 1)
        /* a close-delimited answer has no length or chunking for parseAnswers: the head says Connection: close and the body runs to the end */
        var e = 0; while (!(bytes[e] == 13.toByte() && bytes[e + 1] == 10.toByte() && bytes[e + 2] == 13.toByte() && bytes[e + 3] == 10.toByte())) e++
        assertTrue(String(bytes, 0, e, Charsets.ISO_8859_1).contains("Connection: close", true))
        assertArrayEquals(body.toByteArray(), bytes.copyOfRange(e + 4, bytes.size)); assertEquals(1, skipped()); assertEquals(0L, BodyBudget.inUse())
        assertFalse("close-delimited: the client connection ends too", res.single())
    }
    @Test fun jsonOfExactlyTheCapIsFilteredAndOneByteMoreIsNot() = withJsonFilter {
        val exact = jsonOfSize(CAP); val over = jsonOfSize(CAP + 1)
        script.add { s, _ -> w(s, jsonResp(exact)) }; script.add { s, _ -> w(s, jsonResp(over)) }
        val (bytes, _) = relayAll(ytiGet + ytiGet, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertFalse("at the cap: filtered", String(a[0].body, Charsets.ISO_8859_1).contains("badword"))
        assertArrayEquals("one byte over: untouched", over.toByteArray(), a[1].body)
        assertEquals(1, jsons()); assertEquals(1, skipped())
    }
    @Test fun chunkedJsonOfExactlyTheCapIsFiltered() = withJsonFilter {
        val exact = jsonOfSize(CAP)
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nTransfer-Encoding: chunked\r\n\r\n" + chunkedOf(exact)) }
        val (bytes, _) = relayAll(ytiGet, 1); val (a, _) = parseAnswers(bytes)
        assertFalse(String(a[0].body, Charsets.ISO_8859_1).contains("badword")); assertEquals(1, jsons()); assertEquals(0, skipped())
    }
    @Test fun gzipJsonThatInflatesPastTheCapIsPassedCompressedAndCountedAsSkipped() = withJsonFilter {
        val raw = gz(jsonOfSize(CAP + 1024 * 1024).toByteArray())
        script.add { s, _ -> s.outputStream.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Encoding: gzip\r\nContent-Length: ${raw.size}\r\n\r\n").toByteArray() + raw); s.outputStream.flush() }
        val (bytes, _) = relayAll(ytiGet, 1); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); assertArrayEquals("the compressed bytes, not cut", raw, a[0].body)
        assertEquals(listOf("Content-Encoding: gzip"), a[0].h("Content-Encoding").map { it.trim() }); assertEquals(1, skipped()); assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun gzipJsonIsFilteredAndLabelledIdentityAndUppercaseGzipToo() = withJsonFilter {
        val body = """{"contents":[${vr("badword")},${vr("fine")}]}"""
        for (label in listOf("gzip", "GZIP")) {
            script.add { s, _ -> val raw = gz(body.toByteArray()); s.outputStream.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Encoding: $label\r\nContent-Length: ${raw.size}\r\n\r\n").toByteArray() + raw); s.outputStream.flush() }
        }
        val (bytes, _) = relayAll(ytiGet + ytiGet, 2); val (a, left) = parseAnswers(bytes)
        assertEquals(0, left); for (k in a) { assertFalse(String(k.body).contains("badword")); assertTrue(String(k.body).contains("fine")); assertEquals(listOf("Content-Encoding: identity"), k.h("Content-Encoding").map { it.trim() }) }
        assertEquals(2, jsons()); assertEquals(0, skipped())
    }
    @Test fun originCuttingABigJsonMidwayEndsTheConnectionAndFreesTheBudget() = withJsonFilter {
        val body = jsonOfSize(CAP + 1024 * 1024).toByteArray()
        script.add { s, _ -> s.outputStream.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\n\r\n").toByteArray()); s.outputStream.write(body, 0, CAP / 2); s.outputStream.flush(); try { s.close() } catch (_: Exception) {} }
        val (bytes, res) = relayAll(ytiGet, 1)
        assertFalse("never keep-alive after a cut body", res.single()); assertEquals(0L, BodyBudget.inUse()); assertEquals(0L, TailBudget.inUse())
        assertTrue("it is not answered as a complete 200 with a short body", bytes.size < body.size)
    }
    @Test fun decodeForRewriteUnderstandsGzipIdentityAndDeflate() {
        val raw = gz("{}".toByteArray())
        for (e in listOf("br", "zstd", "gzip, br", "br, gzip", "compress")) assertNull(e, Http1.decodeForRewrite(e, raw))
        assertArrayEquals("deflate decodes too", "{}".toByteArray(), Http1.decodeForRewrite("deflate", java.io.ByteArrayOutputStream().also { o -> java.util.zip.DeflaterOutputStream(o).use { it.write("{}".toByteArray()) } }.toByteArray()))
        assertNull("corrupt gzip", Http1.decodeForRewrite("gzip", raw.copyOf(raw.size - 6)))
        assertArrayEquals("{}".toByteArray(), Http1.decodeForRewrite(" GZip ", raw)); assertSame(raw, Http1.decodeForRewrite(null, raw)); assertSame(raw, Http1.decodeForRewrite("identity", raw))
    }
}
