package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Ignore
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
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.*
import kotlin.concurrent.thread

/* lane/r1-dest-gate-red: NOT MERGED, decision pending (rig measurement on z15, anon, 7 steps: 8 HTML, document 4 / empty 4, all empty ones /establish_zw 204; see docs/DEST_GATE_EVIDENCE.md).
   Question: may a page script read the user's keywords by fetching a YouTube HTML page (fetch("/")), which the proxy injects like a document?
   With Http1.DEST_GATE on, an HTML answer is injected only for Sec-Fetch-Dest document, iframe, frame or no header. Off (default): as before.
   The tests below that set the gate are RED until the gate is implemented; the "off" guards are green now. */
class DestGateRedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val heads = CopyOnWriteArrayList<String>()
    @Volatile private var respond: () -> ByteArray = { ByteArray(0) }
    @Volatile private var running = false
    private val host = "www.youtube.com"

    @Before fun up() {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=$host")
        val t = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(t), Date(t - 60000), Date(t + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, host)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        serverCtx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        clientCtx = SSLContext.getInstance("TLS").apply { init(null, TrustManagerFactory.getInstance("PKIX").apply { init(ts) }.trustManagers, null) }
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")); running = true
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream)
                        while (true) {
                            val h = readHead(inp) ?: break; heads += h
                            val len = Regex("(?i)content-length:\\s*(\\d+)").find(h)?.groupValues?.get(1)?.toInt() ?: 0
                            var got = 0; val b = ByteArray(len); while (got < len) { val r = inp.read(b, got, len - got); if (r < 0) break; got += r }
                            ssl.outputStream.write(respond()); ssl.outputStream.flush()
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }
    private fun pool() = TrackedPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 2000, recheckAfterMs = 1000)
    private val injector = HtmlProcessor { h, _, _ -> h.replace("</head>", "<!--INJ--></head>") }
    private fun relay(req: String): ByteArray {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, host, pool(), injector) } catch (e: Throwable) { err = e } }
        th.join(com.ytfocus.app.Slow.ms(20_000)); assertFalse("relay ends", th.isAlive); assertNull(err)
        return out.toByteArray()
    }
    private fun req(line: String, vararg h: String) = line + "\r\nHost: $host\r\n" + h.joinToString("") { it + "\r\n" } + "\r\n"
    private fun text(b: ByteArray) = String(b, Charsets.ISO_8859_1)
    private fun headOf(r: ByteArray) = text(r).substringBefore("\r\n\r\n")
    private fun hdr(head: String, n: String) = head.lines().firstOrNull { it.startsWith("$n:", true) }
    private fun pageResponse(extra: List<String>, body: String): ByteArray {
        val b = body.toByteArray(Charsets.UTF_8)
        return ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.size}\r\n" +
            extra.joinToString("") { it + "\r\n" } + "\r\n").toByteArray(Charsets.ISO_8859_1) + b
    }
    private val page = "<html><head><title>t</title></head><body><p>x</p></body></html>"
    private val bufferedPage = "<html><head><script>var ytInitialData = {\"a\":1};</script></head><body>x</body></html>"
    private val originCache = listOf("Cache-Control: private, max-age=3600", "ETag: \"v1\"")
    private var gateBefore = false
    @Before fun saveGate() { gateBefore = Http1.DEST_GATE }
    @After fun restoreGate() { Http1.DEST_GATE = gateBefore }

    private fun get(dest: String?, body: String): String {
        respond = { pageResponse(originCache, body) }
        val hs = if (dest == null) arrayOf<String>() else arrayOf("Sec-Fetch-Dest: $dest")
        return text(relay(req("GET /results?search_query=a HTTP/1.1", *hs)))
    }

    /* ---------- RED with the gate on: a script's own fetch is not a page ---------- */
    @Ignore("RED until r51c implements the DEST_GATE behavior; decision pending the rig Sec-Fetch-Dest measurement") @Test fun gateOnFetchOfAStreamedHtmlPageIsNotInjected() { Http1.DEST_GATE = true; val r = get("empty", page); assertFalse(r, r.contains("<!--INJ-->")) }
    @Ignore("RED until r51c implements the DEST_GATE behavior; decision pending the rig Sec-Fetch-Dest measurement") @Test fun gateOnFetchOfABufferedHtmlPageIsNotInjected() { Http1.DEST_GATE = true; val r = get("empty", bufferedPage); assertFalse(r, r.contains("<!--INJ-->")) }
    @Ignore("RED until r51c implements the DEST_GATE behavior; decision pending the rig Sec-Fetch-Dest measurement") @Test fun gateOnAnUninjectedFetchKeepsTheOriginCacheHeaders() {
        Http1.DEST_GATE = true
        val h = get("empty", page).substringBefore("\r\n\r\n")
        assertNotNull(h, hdr(h, "ETag")); assertEquals("Cache-Control: private, max-age=3600", hdr(h, "Cache-Control"))
    }
    @Ignore("RED until r51c implements the DEST_GATE behavior; decision pending the rig Sec-Fetch-Dest measurement") @Test fun gateOnEveryOtherNonNavigationDestIsNotInjected() {
        Http1.DEST_GATE = true
        for (d in listOf("empty", "object", "embed", "report", "serviceworker", "sharedworker", "worker", "manifest", "xslt")) { val r = get(d, page); assertFalse("dest $d", r.contains("<!--INJ-->")) }
    }

    /* ---------- guards that hold with the gate on or off: navigations are injected ---------- */
    private fun assertNavigationsInjected() {
        for (d in listOf("document", "iframe", "frame", null)) { val r = get(d, page); assertTrue("dest $d: $r", r.contains("<!--INJ-->")) }
        assertTrue(get("document", bufferedPage).contains("<!--INJ-->"))
    }
    @Test fun gateOnNavigationsAreStillInjected() { Http1.DEST_GATE = true; assertNavigationsInjected() }
    @Test fun gateOffNavigationsAreInjected() { Http1.DEST_GATE = false; assertNavigationsInjected() }

    /* ---------- guard, green now: gate off (default) keeps today's behaviour, fetch included ---------- */
    @Test fun gateOffIsTheDefault() = assertFalse(gateBefore)
    @Test fun gateOffAFetchedHtmlPageIsInjectedAsBefore() { Http1.DEST_GATE = false; val r = get("empty", page); assertTrue(r, r.contains("<!--INJ-->")) }
}
