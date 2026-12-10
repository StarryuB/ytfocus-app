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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * Resource leaks in the buffered HTTP/1.1 relay: 1000 relays in a row per scenario (keep-alive reuse, origin closes mid-body,
 * origin RST, client aborts while the answer streams, client aborts mid-request) against a fake TLS origin. After each
 * scenario the pool is cleared and fds, threads and heap must be back at the baseline, and fds must not pile up while it runs.
 */
class RelayLeakTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    @Volatile private var running = true
    @Volatile private var mode = "ok"
    private val accepted = AtomicInteger()

    private fun ctxFor(san: String): Pair<SSLContext, SSLContext> {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$san"); val now = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now), Date(now - 60000), Date(now + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        val srv = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        return srv to SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
    }
    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }

    @Before fun up() {
        val (s, c) = ctxFor("www.youtube.com"); serverCtx = s; clientCtx = c
        server = ServerSocket(0, 200, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (e: Exception) { break }
                accepted.incrementAndGet()
                thread(isDaemon = true) {
                    try {
                        raw.soTimeout = 20_000
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream); val o = ssl.outputStream
                        while (true) {
                            readHead(inp) ?: break
                            when (mode) {
                                "ok" -> { o.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nok".toByteArray()); o.flush() }
                                "short-text", "short-html" -> {
                                    val ct = if (mode == "short-html") "text/html" else "application/octet-stream"
                                    o.write("HTTP/1.1 200 OK\r\nContent-Type: $ct\r\nContent-Length: 100000\r\n\r\n".toByteArray()); o.write(ByteArray(10_000) { 'a'.code.toByte() }); o.flush()
                                    ssl.close(); break
                                }
                                "rst" -> { raw.setSoLinger(true, 0); raw.close(); break }
                                "big" -> {
                                    o.write("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: 4194304\r\n\r\n".toByteArray())
                                    val blk = ByteArray(64 * 1024) { 'b'.code.toByte() }; repeat(64) { o.write(blk) }; o.flush()
                                }
                            }
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool() = TrackedPool(protect = {}, route = { _, _ -> java.net.InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 3000)
    private val injector = HtmlProcessor { h, _, _ -> h }
    private val rt = Runtime.getRuntime()
    private fun used(): Long { System.gc(); System.gc(); Thread.sleep(100); return rt.totalMemory() - rt.freeMemory() }
    private fun fds() = File("/proc/self/fd").list()?.size ?: -1
    private fun threads() = File("/proc/self/status").readLines().first { it.startsWith("Threads:") }.substringAfter(":").trim().toInt()
    private fun until(ms: Long, c: () -> Boolean): Boolean { val e = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < e) { if (c()) return true; Thread.sleep(20) }; return c() }

    private class AbortAfter(val limit: Int) : OutputStream() {
        var n = 0
        override fun write(b: Int) { write(byteArrayOf(b.toByte()), 0, 1) }
        override fun write(b: ByteArray, off: Int, len: Int) { if (n >= limit) throw IOException("client gone"); n += len; if (n > limit) throw IOException("client gone") }
    }
    private val get = "GET /x HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"

    /** Runs [n] relays; [client] makes the client output, [req] the request bytes. Returns a one-line summary after asserting no leak. */
    private fun scenario(name: String, m: String, n: Int, req: () -> ByteArray = { get.toByteArray() }, client: () -> OutputStream = { ByteArrayOutputStream() }, expectOrigin: Boolean = true, fdSlack: Int = 4) {
        mode = m
        val p = pool()
        // warm up: classes, TLS, pool; then take the baseline
        run { val o = client(); try { Http1.relay(BufferedInputStream(ByteArrayInputStream(req())), o, "www.youtube.com", p, injector) } catch (_: Throwable) {} }
        p.clear(); until(3000) { false.also { Thread.sleep(300) } }
        val fd0 = fds(); val th0 = threads(); val heap0 = used(); val acc0 = accepted.get()
        var peakFd = fd0; var ret = 0; var threw = 0; var slowest = 0L
        for (i in 1..n) {
            val t0 = System.currentTimeMillis()
            try { if (Http1.relay(BufferedInputStream(ByteArrayInputStream(req())), client(), "www.youtube.com", p, injector)) ret++ } catch (_: Throwable) { threw++ }
            slowest = maxOf(slowest, System.currentTimeMillis() - t0)
            if (i % 25 == 0) peakFd = maxOf(peakFd, fds())
        }
        p.clear()
        val settled = until(10_000) { fds() <= fd0 + fdSlack }
        val fd1 = fds(); val th1 = threads(); val heap1 = used(); val conns = accepted.get() - acc0
        println("LEAK $name: n=$n origin conns=$conns relay returned true=$ret threw=$threw slowest=${slowest}ms | fds $fd0 -> $fd1 (peak $peakFd) threads $th0 -> $th1 heap ${heap0 shr 20} -> ${heap1 shr 20} MB")
        assertTrue("$name: fds $fd0 -> $fd1 (peak $peakFd) did not return to baseline", settled)
        assertTrue("$name: fd count piled up during the run: peak $peakFd vs baseline $fd0", peakFd <= fd0 + 40)
        assertTrue("$name: threads $th0 -> $th1", th1 <= th0 + 10)
        assertTrue("$name: heap grew ${(heap1 - heap0) shr 20} MB (budget 40)", heap1 - heap0 < 40L * 1024 * 1024)
        assertTrue("$name: a relay took ${slowest}ms", slowest < com.ytfocus.app.Slow.ms(10_000))
        if (!expectOrigin) assertEquals("$name: no origin connection should be opened", 0, conns)
    }

    @Test fun keepAliveReuse1000() = scenario("keepalive x1000", "ok", 1000)
    @Test fun originClosesMidBodyOctetStream1000() = scenario("origin closes mid-body (streamed) x1000", "short-text", 1000)
    @Test fun originClosesMidBodyHtmlBuffered1000() = scenario("origin closes mid-body (buffered html) x1000", "short-html", 1000)
    @Test fun upstreamReset1000() = scenario("upstream RST x1000", "rst", 1000)
    @Test fun clientAbortsWhileAnswerStreams1000() = scenario("client aborts mid-answer x1000", "big", 1000, client = { AbortAfter(5000) })
    @Test fun clientGoneBeforeAnyAnswerByte1000() = scenario("client gone at first write x1000", "ok", 1000, client = { AbortAfter(0) })
    @Test fun clientLeavesMidRequestBody1000() = scenario("client EOF mid-request-body x1000", "ok", 1000,
        req = { "POST /x HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 5000\r\n\r\nabc".toByteArray() }, expectOrigin = false)
}
