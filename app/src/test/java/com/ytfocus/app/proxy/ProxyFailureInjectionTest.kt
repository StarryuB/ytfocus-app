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
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * Failure injection against the buffered HTTP/1.1 relay: a fake TLS origin misbehaves in one way per
 * connection. What the user sees must be a complete HTTP answer (the real one, or a clean 502 page)
 * within a bounded time, a non-idempotent request must never be sent twice, and the next request must work.
 */
class ProxyFailureInjectionTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private class Req(val method: String, val path: String, val body: ByteArray)
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val hits = AtomicInteger()
    private val script = ConcurrentLinkedQueue<(SSLSocket, Req) -> Unit>()
    @Volatile private var running = true
    /** Held by the origin of the stall test until the test lets go (never before the relay has returned). Released in down(). */
    private val stallGate = CountDownLatch(1)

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
                            val body = ByteArray(len); var got = 0
                            while (got < len) { val r = inp.read(body, got, len - got); if (r < 0) break; got += r }
                            hits.incrementAndGet()
                            val req = Req(line.substringBefore(' '), line.substringAfter(' ').substringBefore(' '), body)
                            if (behavior == null) ok(ssl) else { behavior(ssl, req); break }
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { stallGate.countDown(); ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool(trustFake: Boolean = true, recheckAfterMs: Long = 1_000) = TrackedPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { if (trustFake) clientCtx.socketFactory else SSLSocketFactory.getDefault() as SSLSocketFactory },
        readTimeoutMs = 600,
        recheckAfterMs = recheckAfterMs
    )
    private val identity = HtmlProcessor { h, _, _ -> h }

    private class Out(val bytes: ByteArray, val ms: Long, val threw: Throwable?) {
        val text get() = String(bytes, Charsets.ISO_8859_1)
        val status get() = text.substringBefore("\r\n")
        val body get() = String(clientBody(bytes), Charsets.ISO_8859_1)
    }
    private fun relay(pool: OriginPool, req: String): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val t0 = System.currentTimeMillis()
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool, identity) } catch (e: Throwable) { err = e } }
        th.join(20_000)
        assertFalse("relay must end in bounded time", th.isAlive)
        return Out(out.toByteArray(), System.currentTimeMillis() - t0, err)
    }
    private val get = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
    private fun post(body: String) = "POST /youtubei/v1/comment/create_comment HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${body.length}\r\n\r\n$body"

    private fun assertCleanBadGateway(o: Out, what: String) {
        assertEquals("$what: the client must get a complete 502, got: ${o.status.take(80)} (threw=${o.threw})", "HTTP/1.1 502 Bad Gateway", o.status)
        assertTrue("$what: 502 carries a readable page", o.body.contains("Reload"))
        assertNull("$what: relay must not throw into the connection handler", o.threw)
    }
    private fun assertStillServes(p: OriginPool) {
        val o = relay(p, get)
        assertEquals("HTTP/1.1 200 OK", o.status); assertEquals("ok", o.body)
    }

    @Test fun postIsNotReplayedWhenTheOriginDropsAfterReceivingIt() {
        script.add { s, _ -> s.close() }
        script.add { s, _ -> s.close() }
        val p = pool()
        val o = relay(p, post("text=hello"))
        assertEquals("a comment POST must reach the origin exactly once", 1, hits.get())
        assertCleanBadGateway(o, "dropped POST")
        assertStillServes(p)
    }
    @Test fun getIsRetriedOnceThenAClean502() {
        script.add { s, _ -> s.close() }
        script.add { s, _ -> s.close() }
        val p = pool()
        val o = relay(p, get)
        assertEquals(2, hits.get())
        assertCleanBadGateway(o, "dropped GET")
        assertStillServes(p)
    }
    @Test fun getRecoversWhenOnlyTheFirstConnectionBreaks() {
        script.add { s, _ -> s.close() }
        val p = pool()
        val o = relay(p, get)
        assertEquals("HTTP/1.1 200 OK", o.status); assertEquals("ok", o.body)
        assertEquals(2, hits.get())
    }
    @Test fun truncatedBodyIsA502NotAHalfPage() {
        repeat(2) { script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 1000\r\n\r\n${"x".repeat(100)}".toByteArray()); s.outputStream.flush(); s.close() } }
        val p = pool(); val o = relay(p, get)
        assertCleanBadGateway(o, "truncated body"); assertStillServes(p)
    }
    @Test fun garbageStatusLineIsNotForwardedToTheBrowser() {
        repeat(2) { script.add { s, _ -> s.outputStream.write("THIS IS NOT HTTP\r\n\r\n".toByteArray()); s.outputStream.flush(); s.close() } }
        val p = pool(); val o = relay(p, get)
        assertCleanBadGateway(o, "garbage status"); assertStillServes(p)
    }
    @Test fun stalledNoLengthBodyIsNotPresentedAsComplete() {
        repeat(2) { script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n\r\n<html><body>half".toByteArray()); s.outputStream.flush(); stallGate.await(60, TimeUnit.SECONDS); s.close() } }
        val p = pool(); val o = relay(p, get)
        /* the origin is still holding the connection: the body ended by the relay's own read timeout (600 ms here), not because the origin closed */
        assertEquals("the relay gave up on its own", 1L, stallGate.count)
        assertCleanBadGateway(o, "stalled body")
        stallGate.countDown(); assertStillServes(p)
    }
    /* HTML and /youtubei JSON are rewritten, so they are held back and a cut or broken body is a complete 502 (the two tests above).
       Scripts, stylesheets, images and media are never rewritten: they stream as they arrive (time to first byte), so the head is
       already with the browser when the origin breaks. The relay then just closes the connection: the browser sees a truncated
       body and reports its own network error, as with any plain proxy. Nothing throws, no half page is dressed up as complete. */
    @Test fun truncatedSubresourceStreamsThenClosesInsteadOfA502() {
        repeat(1) { script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: application/javascript\r\nContent-Length: 1000\r\n\r\n${"x".repeat(100)}".toByteArray()); s.outputStream.flush(); s.close() } }
        val p = pool(); val o = relay(p, get)
        assertNull("relay must not throw", o.threw)
        assertTrue("head forwarded: ${o.status}", o.status.startsWith("HTTP/1.1 200"))
        assertEquals("x".repeat(100), o.body)
        assertFalse("no 502 page after the head went out", o.text.contains("Reload"))
        assertStillServes(p)
    }
    @Test fun brokenChunkedSubresourceStreamsThenClosesInsteadOfA502() {
        repeat(1) { script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\nabc\r\n".toByteArray()); s.outputStream.flush(); s.close() } }
        val p = pool(); val o = relay(p, get)
        assertNull("relay must not throw", o.threw)
        assertTrue("head forwarded: ${o.status}", o.status.startsWith("HTTP/1.1 200"))
        assertFalse("no 502 page after the head went out", o.text.contains("Reload"))
        assertStillServes(p)
    }

    @Test fun oversizeHeaderLineIsA502() {
        repeat(2) { script.add { s, _ -> s.outputStream.write(("HTTP/1.1 200 OK\r\nX-Big: " + "a".repeat(70000) + "\r\n\r\n").toByteArray()); s.outputStream.flush(); s.close() } }
        val p = pool(); val o = relay(p, get)
        assertCleanBadGateway(o, "huge header"); assertStillServes(p)
    }
    @Test fun brokenChunkedEncodingIsA502() {
        repeat(2) { script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\nabc\r\n".toByteArray()); s.outputStream.flush(); s.close() } }
        val p = pool(); val o = relay(p, get)
        assertCleanBadGateway(o, "bad chunk size"); assertStillServes(p)
    }
    /* Non-page bodies are streamed (relay-limits), so a lying length is only noticed after the head went out: the client
       gets the head and the 3 bytes, the connection is closed (its framing sees a truncated body), nothing throws, the next request works. */
    @Test fun lyingHugeContentLengthEndsTheStreamWithoutThrowing() {
        repeat(1) { script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Length: 99999999999\r\n\r\nabc".toByteArray()); s.outputStream.flush(); s.close() } }
        val p = pool(); val o = relay(p, get)
        assertNull("relay must not throw", o.threw)
        assertTrue("head forwarded: ${o.status}", o.status.startsWith("HTTP/1.1 200"))
        assertEquals("abc", o.body); assertStillServes(p)
    }
    @Test fun originCertificateNotTrustedIsA502AndNothingIsSent() {
        val p = pool(trustFake = false)
        val o = relay(p, get)
        assertCleanBadGateway(o, "untrusted certificate")
        assertEquals("no request may be sent over a connection whose certificate failed", 0, hits.get())
    }
    @Test fun anOriginErrorStatusPassesThroughUntouched() {
        script.add { s, _ -> s.outputStream.write("HTTP/1.1 503 Service Unavailable\r\nContent-Length: 4\r\n\r\nbusy".toByteArray()); s.outputStream.flush() }
        val p = pool(); val o = relay(p, get)
        assertEquals("HTTP/1.1 503 Service Unavailable", o.status); assertEquals("busy", o.body)
        assertEquals("a real 5xx is not retried or replaced", 1, hits.get())
    }
    @Test fun aStalePooledSocketDoesNotLoseAPost() {
        val serverClosed = CountDownLatch(1)
        script.add { s, _ -> ok(s); s.close(); serverClosed.countDown() }    // first connection: answers once, then goes away while pooled
        val p = pool(recheckAfterMs = 0)   /* an idle socket is probed for a hang-up on every reuse */
        assertEquals("HTTP/1.1 200 OK", relay(p, get).status)
        assertTrue("the origin closed the pooled connection", serverClosed.await(com.ytfocus.app.Slow.ms(10_000), TimeUnit.MILLISECONDS))
        /* no fixed sleep: take the pooled socket, read until it reports the hang-up (EOF), put it back. If the pool already noticed, it gave us a fresh one: close that. */
        val (idleSock, reused) = p.borrow("www.youtube.com", 443)
        if (reused) {
            idleSock.soTimeout = 50
            val t0 = System.nanoTime()
            while (true) {
                val r = try { idleSock.inputStream.read() } catch (_: java.net.SocketTimeoutException) { assertTrue("the hang-up was not seen in 10 s (the bound scales with the machine)", System.nanoTime() - t0 < com.ytfocus.app.Slow.ms(10_000) * 1_000_000L); continue }
                assertEquals("only EOF is expected on the idle socket", -1, r); break
            }
            p.giveBack("www.youtube.com", idleSock)
        } else { try { idleSock.close() } catch (_: Exception) {} }
        val o = relay(p, post("text=hi"))
        assertEquals("HTTP/1.1 200 OK", o.status)
        assertEquals("stale socket failed before any response byte: the POST goes out once on a fresh connection", 2, hits.get())
    }
}
