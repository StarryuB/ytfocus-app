package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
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
 * lane/real-upload-and-large-body-model: the real upload path (POST bodies to *.youtube.com through the MITM
 * relay; isTarget covers every youtube.com subdomain, so upload.youtube.com and Studio resumable PUTs come here).
 * Pins what the origin receives for each request shape.
 *
 * RED: a chunked request that announces a Trailer header has its trailer VALUES consumed and dropped by the relay
 * (readChunked/readHeaders: read, never forwarded), yet the Trailer HEADER rode along to the origin (it is not in
 * SKIP_REQ): the origin is promised trailer fields that never come. An upload endpoint that validates an announced
 * checksum/signature trailer fails the upload; a strict one sees a protocol violation. The relay re-frames every
 * body (Content-Length or its own chunked), so the announcement must be stripped with the other framing headers.
 * Both the buffered and the spilled (budget-exhausted) path announce it.
 */
class Http1UploadModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = ProxyStateRule()

    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val originHeads = ConcurrentLinkedQueue<String>()
    private val originBodies = ConcurrentLinkedQueue<ByteArray>()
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

    private fun line(i: InputStream): String {
        val sb = StringBuilder()
        while (true) { val c = i.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) sb.append(c.toChar()) }
        return sb.toString()
    }

    private fun dechunk(i: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val size = line(i).substringBefore(';').trim().toInt(16)
            if (size == 0) { while (line(i).isNotEmpty()) { }; break }
            var left = size
            val buf = ByteArray(8192)
            while (left > 0) { val r = i.read(buf, 0, minOf(buf.size, left)); if (r < 0) break; out.write(buf, 0, r); left -= r }
            line(i)
        }
        return out.toByteArray()
    }

    private fun readN(i: InputStream, n: Long): ByteArray {
        val out = ByteArrayOutputStream(); var left = n; val buf = ByteArray(8192)
        while (left > 0) { val r = i.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (r < 0) break; out.write(buf, 0, r); left -= r }
        return out.toByteArray()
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
                        val head = readHead(inp)
                        if (head != null) {
                            originHeads.add(head)
                            val cl = Regex("(?i)content-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toLong()
                            val chunked = head.contains("transfer-encoding: chunked", true)
                            originBodies.add(if (chunked) dechunk(inp) else if (cl != null) readN(inp, cl) else ByteArray(0))
                        }
                        ssl.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray()); ssl.outputStream.flush()
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool() = TrackedPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory },
        readTimeoutMs = 600
    )
    private val injecting = HtmlProcessor { h, _, _ -> h.replace("</head>", "<!--INJ--></head>") }

    private fun relay(req: String): String {
        val out = ByteArrayOutputStream()
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool(), injecting) } catch (_: Throwable) {} }
        th.join(20_000); assertFalse("relay must end in bounded time", th.isAlive)
        return String(out.toByteArray(), Charsets.ISO_8859_1)
    }

    private fun headerLine(head: String, name: String): String? =
        head.substringBefore("\r\n\r\n").split("\r\n").drop(1).firstOrNull { it.startsWith("$name:", true) }

    @Test fun aBufferedChunkedPostDoesNotAnnounceTrailerFieldsItNeverSends() {
        val req = "POST /upload/youtubei/v1/uploads HTTP/1.1\r\nHost: upload.youtube.com\r\nTransfer-Encoding: chunked\r\nTrailer: X-Checksum\r\n\r\n" +
            "5\r\nhello\r\n0\r\nX-Checksum: abc123\r\n\r\n"
        val answer = relay(req)
        assertTrue(answer.contains("HTTP/1.1 200 OK"))
        assertEquals("one request reached the origin", 1, originHeads.size)
        val head = originHeads.peek()
        assertEquals("the buffered body is re-framed by length", "Content-Length: 5", headerLine(head, "Content-Length"))
        assertNull("the relay drops the trailer VALUES, so it must not announce the Trailer header (RED)", headerLine(head, "Trailer"))
        assertNull("trailer fields are consumed, never forwarded as headers", headerLine(head, "X-Checksum"))
        assertEquals("the whole body arrived", "hello", String(originBodies.peek(), Charsets.ISO_8859_1))
    }

    @Test fun aSpilledChunkedPostDoesNotAnnounceTrailerFieldsItNeverSends() {
        val old = BodyBudget.LIMIT; BodyBudget.LIMIT = 1
        try {
            val payload = "a".repeat(40000)
            val req = "POST /upload/youtubei/v1/uploads HTTP/1.1\r\nHost: upload.youtube.com\r\nTransfer-Encoding: chunked\r\nTrailer: X-Checksum\r\n\r\n" +
                "4e20\r\n" + payload.substring(0, 20000) + "\r\n4e20\r\n" + payload.substring(20000) + "\r\n0\r\nX-Checksum: abc123\r\n\r\n"
            val answer = relay(req)
            assertTrue(answer.contains("HTTP/1.1 200 OK"))
            assertEquals("one request reached the origin", 1, originHeads.size)
            val head = originHeads.peek()
            assertNotNull("a spilled body streams as chunked", headerLine(head, "Transfer-Encoding"))
            assertNull("the relay drops the trailer VALUES, so it must not announce the Trailer header (RED)", headerLine(head, "Trailer"))
            assertNull("trailer fields are consumed, never forwarded as headers", headerLine(head, "X-Checksum"))
            assertEquals("the whole spilled body arrived", payload, String(originBodies.peek(), Charsets.ISO_8859_1))
        } finally { BodyBudget.LIMIT = old }
    }

    @Test fun aChunkedUploadOverTheOldBufferedCapStreamsWholeToTheOrigin() {   /* RED: was a hard 413; a legitimate upload must stream like a big Content-Length */
        val payload = "a".repeat(20 * 1024 * 1024)
        val req = "POST /upload/youtubei/v1/uploads HTTP/1.1\r\nHost: upload.youtube.com\r\nTransfer-Encoding: chunked\r\nTrailer: X-Checksum\r\n\r\n" +
            "1400000\r\n" + payload + "\r\n0\r\nX-Checksum: abc123\r\n\r\n"
        val answer = relay(req)
        assertTrue("a 20 MB chunked upload is streamed, not refused: $answer", answer.contains("HTTP/1.1 200 OK"))
        assertEquals("one request reached the origin", 1, originHeads.size)
        assertNull("trailer values are dropped, so no Trailer announcement", headerLine(originHeads.peek(), "Trailer"))
        assertEquals("the whole 20 MB arrived", payload, String(originBodies.peek(), Charsets.ISO_8859_1))
    }

    @Test fun aChunkedUploadHasNoTotalSizeCapLikeContentLength() {   /* RED: the spill loop ended a chunked upload over 64 MB mid-stream; Content-Length has no such cap */
        val payload = "b".repeat(65 * 1024 * 1024 + 7)
        val req = "POST /upload/youtubei/v1/uploads HTTP/1.1\r\nHost: upload.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n" +
            "4100007\r\n" + payload + "\r\n0\r\n\r\n"
        val answer = relay(req)
        assertTrue("a chunked upload over 64 MB completes like a Content-Length one: ${answer.take(80)}", answer.contains("HTTP/1.1 200 OK"))
        assertEquals("the whole body arrived", payload.length, originBodies.peek().size)
    }

    @Test fun aPlainChunkedPostIsReframedByLengthWithItsBodyWhole() {
        val req = "POST /youtubei/v1/comment/create_comment HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n0\r\n\r\n"
        val answer = relay(req)
        assertTrue(answer.contains("HTTP/1.1 200 OK"))
        assertEquals("Content-Length: 5", headerLine(originHeads.peek(), "Content-Length"))
        assertNull(headerLine(originHeads.peek(), "Trailer"))
        assertEquals("hello", String(originBodies.peek(), Charsets.ISO_8859_1))
    }
}
