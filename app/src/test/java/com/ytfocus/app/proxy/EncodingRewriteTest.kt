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
import java.util.zip.GZIPOutputStream
import javax.net.ssl.*
import kotlin.concurrent.thread

/* Content-Encoding and charset through the rewrite (lane/rewrite-enc, not yet run).
   RED: a gzip body of two concatenated members must decode and arrive whole (GZIPInputStream stops after the
   first member, so today the page is served TRUNCATED with a fresh 200 and no warning).
   Guards (expected green): chunked+gzip is decoded and re-framed to identity with one fresh Content-Length;
   a declared or sniffed non-UTF-8 page and a corrupt gzip stream pass through byte for byte. */
class EncodingRewriteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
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
                        while (true) { if (readHead(inp) == null) break; ssl.outputStream.write(respond()); ssl.outputStream.flush() }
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
    private fun relayOrError(req: String): Pair<ByteArray, Throwable?> {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, host, pool(), injector) } catch (e: Throwable) { err = e } }
        th.join(com.ytfocus.app.Slow.ms(20_000)); assertFalse("relay ends", th.isAlive)
        return out.toByteArray() to err
    }
    private fun req(path: String) = "GET $path HTTP/1.1\r\nHost: $host\r\nSec-Fetch-Dest: document\r\nAccept-Encoding: gzip, deflate, br, zstd\r\n\r\n"
    private fun text(b: ByteArray) = String(b, Charsets.ISO_8859_1)
    private fun headOf(r: ByteArray) = text(r).substringBefore("\r\n\r\n")
    private fun bodyOf(r: ByteArray): ByteArray { val s = text(r); return s.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1) }

    private fun gz(s: String): ByteArray { val b = ByteArrayOutputStream(); GZIPOutputStream(b).use { it.write(s.toByteArray(Charsets.UTF_8)) }; return b.toByteArray() }
    private fun clResponse(ctype: String, ce: String?, body: ByteArray): ByteArray {
        val sb = StringBuilder("HTTP/1.1 200 OK\r\nContent-Type: $ctype\r\n")
        if (ce != null) sb.append("Content-Encoding: $ce\r\n")
        sb.append("Content-Length: ${body.size}\r\n\r\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1) + body
    }
    private fun chunkedResponse(ctype: String, ce: String?, body: ByteArray): ByteArray {
        val sb = StringBuilder("HTTP/1.1 200 OK\r\nContent-Type: $ctype\r\n")
        if (ce != null) sb.append("Content-Encoding: $ce\r\n")
        sb.append("Transfer-Encoding: chunked\r\n\r\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1) +
            (Integer.toHexString(body.size) + "\r\n").toByteArray(Charsets.US_ASCII) + body + "\r\n0\r\n\r\n".toByteArray(Charsets.US_ASCII)   /* chunk-data is followed by CRLF (RFC 9112 7.1): the relay refuses it without (endOfChunk, strictCr) */
    }

    /* ---------- RED: multi-member gzip ---------- */
    private val part1 = "<!doctype html><html><head><title>t</title></head><body><p>member-one "
    private val part2 = "</p><p>member-two-tail</p></body></html>"

    @Test fun twoMemberGzipDecodesInFull() {
        val both = gz(part1) + gz(part2)
        assertArrayEquals("both members decode", (part1 + part2).toByteArray(Charsets.UTF_8), Http1.decodeForRewrite("gzip", both))
    }

    @Test fun twoMemberGzipPageIsServedWholeAndFiltered() {
        val both = gz(part1) + gz(part2)
        respond = { clResponse("text/html; charset=utf-8", "gzip", both) }
        val body = text(bodyOf(relay(req("/results?search_query=a"))))
        assertTrue("injected: $body", body.contains("<!--INJ-->"))
        assertTrue("second member survives: $body", body.contains("member-two-tail"))
    }

    /* ---------- guards: framing after a chunked+gzip rewrite ---------- */
    @Test fun chunkedGzipBufferedRewriteIsReframedIdentityWithOneFreshLength() {
        /* ytInitialData in the head sends the stream path down the buffered fallback, where Content-Length is rebuilt */
        val page = "<!doctype html><html><head><script>var ytInitialData = {\"a\":1};</script><title>t</title></head><body><p>hi</p></body></html>"
        respond = { chunkedResponse("text/html; charset=utf-8", "gzip", gz(page)) }
        /* DIAG: capture what the relay logs before it answers 502, so a red run says why */
        val logs = java.util.concurrent.CopyOnWriteArrayList<String>()
        ProxyLog.sink = { logs.add(it) }
        val r = try { relay(req("/results?search_query=a")) } finally { ProxyLog.sink = null }
        val h = headOf(r); val body = bodyOf(r)
        val expect = page.replace("</head>", "<!--INJ--></head>").toByteArray(Charsets.UTF_8)
        assertArrayEquals("rewritten body; relay log: $logs; head: ${h.take(200)}", expect, body)
        assertTrue("identity", h.lines().any { it.equals("Content-Encoding: identity", true) })
        assertEquals("one Content-Length", 1, h.lines().count { it.startsWith("Content-Length:", true) })
        assertEquals("fresh Content-Length", expect.size.toString(), h.lines().first { it.startsWith("Content-Length:", true) }.substringAfter(':').trim())
        assertFalse("no Transfer-Encoding left", h.lines().any { it.startsWith("Transfer-Encoding:", true) })
    }

    /* ---------- guards: what must pass through byte for byte ---------- */
    private fun assertByteIdentical(originBody: ByteArray, r: ByteArray) {
        assertArrayEquals("body byte for byte", originBody, bodyOf(r))
        assertFalse(text(r).contains("<!--INJ-->"))
    }

    @Test fun declaredLatin1PagePassesThroughByteIdentical() {
        val body = "<html><head><title>café</title></head><body><p>naïve façade</p></body></html>".toByteArray(charset("windows-1252"))
        respond = { clResponse("text/html; charset=windows-1252", null, body) }
        assertByteIdentical(body, relay(req("/watch?v=x")))
    }

    @Test fun metaOnlyLatin1HeadBytesPassThroughByteIdentical() {
        /* no header charset; a 0xE9 byte in the head: neither the stream prefix check nor the whole-body check may rewrite it */
        val body = "<html><head><meta charset=\"windows-1252\"><title>café</title></head><body><p>x</p></body></html>".toByteArray(charset("windows-1252"))
        respond = { clResponse("text/html", null, body) }
        assertByteIdentical(body, relay(req("/watch?v=x")))
    }

    /* Commit 2 of this lane changed what a gzip label over a plain body means, and this test used to pin the old rule
       ("keep the label, pass the bytes"). The new rule is pinned here, and the old case is split in two because they
       are two different failures:
       - the body does not start with a gzip header (0x1f 0x8b): it was never compressed. Keeping the gzip label only
         gives the browser a decode error and a blank page, so the bytes are served as identity and the page renders
         (and is filtered). The magic check is the proof that it is not gzip: no gzip member starts any other way.
       - the body does start with a gzip header and will not decode (crc, size, truncation): it WAS compressed and the
         damage is in the stream. The plain text cannot be recovered, so the bytes and the label go through untouched
         and the browser shows its own error. */
    @Test fun plainBodyUnderAGzipLabelIsServedAsIdentity() {
        val page = "<!doctype html><html><head><title>t</title></head><body><p>never compressed</p></body></html>"
        respond = { clResponse("text/html; charset=utf-8", "gzip", page.toByteArray(Charsets.UTF_8)) }
        val r = relay(req("/watch?v=x"))
        val h = headOf(r)
        assertTrue("the label is rewritten: $h", h.lines().any { it.equals("Content-Encoding: identity", true) })
        assertFalse("no gzip label left: $h", h.lines().any { it.equals("Content-Encoding: gzip", true) })
        assertTrue("the page renders and is filtered", text(bodyOf(r)).contains("<!--INJ-->"))
    }

    @Test fun corruptGzipPassesThroughUnchanged() {
        /* a real member that cannot be read: the magic and the framing are gzip, the compression method byte is not, so
           the stream fails on its first byte. The plain text cannot be recovered, so the bytes and the label both go
           through and the browser shows its own error. */
        val full = gz("<!doctype html><html><head><title>t</title></head><body><p>damaged</p></body></html>")
        val body = full.copyOf().also { it[2] = 0x07 }   /* CM = 7: no such gzip compression method */
        assertTrue("still starts like a gzip member", body[0] == 0x1f.toByte() && body[1] == 0x8b.toByte())
        assertNull("and it does not decode", Http1.decodeForRewrite("gzip", body))
        respond = { clResponse("text/html; charset=utf-8", "gzip", body) }
        val r = relay(req("/watch?v=x"))
        assertEquals("status; head=" + headOf(r).replace("\r\n", " | "), "HTTP/1.1 200 OK", text(r).lineSequence().first())
        assertByteIdentical(body, r)
        assertTrue("original Content-Encoding kept", headOf(r).lines().any { it.equals("Content-Encoding: gzip", true) })
    }

    /* ---------- the fix's edge cases ---------- */
    @Test fun singleMemberGzipStillDecodes() {
        val page = "<!doctype html><html><head><title>t</title></head><body><p>one member</p></body></html>"
        assertArrayEquals(page.toByteArray(Charsets.UTF_8), Http1.decodeForRewrite("gzip", gz(page)))
    }

    @Test fun gzipWithTrailingJunkIsRefused() {
        val body = gz("junk-tail check") + "JUNK".toByteArray(Charsets.US_ASCII)
        assertNull("junk after the last member: refuse, pass the original bytes through", Http1.decodeForRewrite("gzip", body))
    }

    @Test fun gzipWithBadCrcIsRefused() {
        val bad = gz("crc check body")
        bad[bad.size - 8] = (bad[bad.size - 8].toInt() xor 0xff).toByte()
        assertNull("crc mismatch: refuse, not a cut page", Http1.decodeForRewrite("gzip", bad))
    }

    @Test fun twoMemberGzipWithBadSecondCrcIsRefused() {
        val m2 = gz("second")
        m2[m2.size - 8] = (m2[m2.size - 8].toInt() xor 0xff).toByte()
        assertNull(Http1.decodeForRewrite("gzip", gz("first") + m2))
    }

    /* ---------- stream path: multi-member ---------- */
    @Test fun headSplitAcrossTwoMembersIsServedWhole() {
        val m1 = gz("<!doctype html><html><head><title>t</title></he")
        val m2 = gz("ad><body><p>split-across-members</p></body></html>")
        respond = { clResponse("text/html; charset=utf-8", "gzip", m1 + m2) }
        val body = text(bodyOf(relay(req("/results?search_query=a"))))
        assertTrue(body, body.contains("<!--INJ-->"))
        assertTrue(body, body.contains("split-across-members"))
    }

    @Test fun corruptSecondMemberAfterTheHeadClosesCleanly() {
        /* head is already with the client when member two turns out to be junk: the relay must close without a
           terminal chunk (a trailing "0\r\n\r\n" would frame the cut page as complete), without a 502, without garbage */
        val m1 = gz("<!doctype html><html><head><title>t</title></head><body><p>member-one ")
        val junk = "this-is-not-a-gzip-member".toByteArray(Charsets.US_ASCII)
        respond = { clResponse("text/html; charset=utf-8", "gzip", m1 + junk) }
        val (r, err) = relayOrError(req("/results?search_query=a"))
        val s = text(r)
        assertTrue("head went out: $s", s.contains("<!--INJ-->"))
        assertFalse("no terminal chunk after the failure", s.endsWith("0\r\n\r\n"))
    }
}
