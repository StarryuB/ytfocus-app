package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import com.ytfocus.app.vpn.TcpBridge
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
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
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

/**
 * The heap-scaled limits against the REAL heap (no test seam): the child96* methods spawn a child JVM
 * with -Xmx96m (through LowHeapMain) where these run. In any bigger heap they still pass and act as a
 * smoke run; under 96 MiB they prove the low-heap values and that 32 flows at their worst case plus a
 * real 1.5 MiB rewrite fit without an OOM. NOT COMPILED, NOT RUN here; the coordinator runs them.
 */
class HeapScaleRealTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024

    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val script = ConcurrentLinkedQueue<(SSLSocket) -> Unit>()
    @Volatile private var running = true

    private fun ctxFor(san: String): Pair<SSLContext, SSLContext> {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=$san")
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
                        val head = readHead(inp) ?: return@thread
                        val len = Regex("(?i)content-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                        var got = 0; val reqBody = ByteArray(len)
                        while (got < len) { val r = inp.read(reqBody, got, len - got); if (r < 0) break; got += r }
                        (script.poll() ?: { s: SSLSocket -> val t = "ok"; s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${t.length}\r\n\r\n$t".toByteArray()); s.outputStream.flush() })(ssl)
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { running = false; try { server.close() } catch (_: Exception) {}; ProxyTestPools.closeAll() }

    private fun pool() = TrackedPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory },
        readTimeoutMs = 600
    )
    private val injected = java.util.concurrent.atomic.AtomicInteger()
    /* the buffered path probes the processor with a bare "</head>" tag (same rule as the stream path): count only real page rewrites */
    private val injecting = HtmlProcessor { h, _, _ -> if (h != "</head>") injected.incrementAndGet(); h.replace("</head>", "<!--INJ--></head>").replace("CARDMARK", "CARDREWRITTEN") }

    private class Out(val bytes: ByteArray, val threw: Throwable?) {
        val body get() = String(clientBody(bytes), Charsets.ISO_8859_1)
    }
    private fun relay(req: String): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool(), injecting) } catch (e: Throwable) { err = e } }
        th.join(20_000)
        assertFalse("relay must end in bounded time", th.isAlive)
        return Out(out.toByteArray(), err)
    }
    private val get = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"

    private fun bigPage(kb: Int): String {
        /* ytInitialData in the head forces the buffered path: the whole body is held and rewritten */
        val sb = StringBuilder("<!doctype html><html><head><title>t</title><script>var ytInitialData = {};</script></head><body>CARDMARK")
        val blk = "z".repeat(1024)
        repeat(kb) { sb.append(blk) }
        return sb.append("</body></html>").toString()
    }

    @Test fun scaledLimitsComeFromTheRealHeap() {
        val heap = Runtime.getRuntime().maxMemory()
        assertEquals("flowLimit reads the real heap", TcpBridge.flowLimit(heap), TcpBridge.flowLimit())
        assertEquals("upWindow reads the real heap", TcpBridge.upWindow(heap), TcpBridge.upWindow())
        assertEquals("firstFlight reads the real heap", TcpBridge.firstFlight(heap), TcpBridge.firstFlight())
        assertEquals("readBuffer reads the real heap", TcpBridge.readBuffer(heap), TcpBridge.readBuffer())
        assertEquals("tails track the real heap", minOf(16L * MiB, maxOf(4L * MiB, heap / 16)), TailBudget.limit())
        assertEquals("body budget tracks the real heap", minOf(40L * MiB, maxOf(8L * MiB, heap / 5)), BodyBudget.limit())
        assertEquals("html rewrite cap tracks the real heap", HeapCap.cap(Http1.MAX_REWRITE, Http1.HTML_MEM_FACTOR + 1, heap), Http1.rewriteCapHtml())
        val mb = heap shr 20
        if (mb in 88..104) {   /* the -Xmx96m child: the exact 96 MiB values */
            assertEquals(32, TcpBridge.flowLimit())
            assertEquals(24576, TcpBridge.upWindow())
            assertEquals(24576, TcpBridge.firstFlight())
            assertEquals(12288, TcpBridge.readBuffer())
            assertEquals(6L * MiB, TailBudget.limit())
            assertEquals(heap / 5, BodyBudget.limit())
            val cap = Http1.rewriteCapHtml()
            assertTrue("html rewrite cap at 96 MiB is about 1.8 MiB: $cap", cap in (MiB + MiB / 2).toInt()..(2 * MiB).toInt())
            assertTrue("a 1.5 MiB page is still rewritten at 96 MiB: $cap", cap > 1536 * 1024)
        }
        println("heapreal limits: maxHeapMb=$mb flows=${TcpBridge.flowLimit()} window=${TcpBridge.upWindow()} tails=${TailBudget.limit() / MiB}MiB body=${BodyBudget.limit() / MiB}MiB htmlCap=${Http1.rewriteCapHtml()}")
    }

    @Test fun flowsAtTheLimitAndALargeRewriteDoNotOom() {
        val heap = Runtime.getRuntime().maxMemory()
        val flows = TcpBridge.flowLimit(heap)
        val held = ArrayList<ByteArray>(flows * 4)
        for (i in 1..flows) {   /* what one flow holds at its worst: full upload queue, first flight with its copy, read buffer */
            val q = ByteArray(TcpBridge.upWindow(heap))
            val ff = ByteArray(TcpBridge.firstFlight(heap)); val cp = ff.copyOf()
            val rb = ByteArray(TcpBridge.readBuffer(heap))
            for (b in listOf(q, ff, cp, rb)) { var p = 0; while (p < b.size) { b[p] = 1; p += 4096 } }
            held.add(q); held.add(ff); held.add(cp); held.add(rb)
        }
        val body = bigPage(1536)   /* 1.5 MiB: under the 96 MiB rewrite cap of about 1.8 MiB */
        val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body".toByteArray(Charsets.ISO_8859_1)
        script.add { s -> var p = 0; while (p < resp.size) { val k = minOf(16 * 1024, resp.size - p); s.outputStream.write(resp, p, k); p += k }; s.outputStream.flush() }
        val out = relay(get)
        assertNull("relay failed: ${out.threw}", out.threw)
        assertEquals("the page was really rewritten", 1, injected.get())
        assertTrue("injection marker", out.body.contains("<!--INJ-->"))
        assertTrue("card rewritten", out.body.contains("CARDREWRITTEN"))
        assertTrue("whole body arrived: ${out.body.length} < ${body.length}", out.body.length >= body.length)
        assertEquals("body budget given back", 0L, BodyBudget.inUse())
        assertEquals("tail budget given back", 0L, TailBudget.inUse())
        var sum = 0L; for (b in held) sum += b.size
        assertEquals("fake flows still hold their worst case", flows * (TcpBridge.upWindow(heap) + 2L * TcpBridge.firstFlight(heap) + TcpBridge.readBuffer(heap)), sum)
        println("heapreal load: maxHeapMb=${heap shr 20} flows=$flows heldBytes=$sum rewriteIn=${body.length} rewriteOut=${out.body.length}")
    }

    /* The proof runs in a child JVM with -Xmx96m; the unit-test JVM has a much bigger heap. */
    private fun childJvm96(name: String) {
        val java = System.getProperty("java.home") + "/bin/java"
        /* scrub the parent's JVM env: JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS would make the child print "Picked up ..."
           into the output the assertion reads and inherit a build tmpdir the 96 MiB heap test never asked for */
        val pb = ProcessBuilder(java, "-Xmx96m", "-cp", System.getProperty("java.class.path"), "com.ytfocus.app.proxy.LowHeapMain", HeapScaleRealTest::class.java.name, name)
            .redirectErrorStream(true)
        pb.environment().remove("JAVA_TOOL_OPTIONS"); pb.environment().remove("JDK_JAVA_OPTIONS")
        val p = pb.start()
        val txt = p.inputStream.bufferedReader().readText(); val code = p.waitFor()
        println("child -Xmx96m $name: exit $code " + txt.lines().filter { it.contains("heapreal") || it.contains("FAIL") }.joinToString(" | "))
        assertEquals("child JVM with -Xmx96m: $txt", 0, code)
    }
    @Test fun child96ScaledLimitsComeFromTheRealHeap() = childJvm96("scaledLimitsComeFromTheRealHeap")
    @Test fun child96FlowsAtTheLimitAndALargeRewriteDoNotOom() = childJvm96("flowsAtTheLimitAndALargeRewriteDoNotOom")
}
