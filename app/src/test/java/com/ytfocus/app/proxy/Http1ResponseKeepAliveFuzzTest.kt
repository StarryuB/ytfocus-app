package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.util.Random
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket

/**
 * lane/fuzz-resp (from d99dcb9). Keep-alive DESYNC fuzz of the response side of Http1.relay. Http1SeedFuzzTest (lane/fuzz-http1-r5) checks that one
 * answer is well formed; it does NOT check the thing that hurts the next request: an origin socket put back in the pool with bytes still unread
 * (the next client request would be answered with the stale tail), or a client keep-alive answer that is not exactly one complete message.
 * Pure JVM, SYNTHETIC input, in-memory origin (FakeSsl, whose available() reports the unread bytes like a real socket). Written, NOT compiled,
 * NOT run (gradle/kotlinc paused). -Dytf.fuzz.cases=N (default 30000), -Dytf.fuzz.seed=S; one case reproduces from (seed, index).
 *
 * Shapes added over r5: 1xx then 200 (incl. 101), 204/304 with Content-Length and with a body, HEAD answer with Content-Length, trailers after
 * the last chunk, chunk size overflow/garbage, TE+CL, duplicate/different CL, HTTP/1.0, Connection: close, a SECOND complete answer or junk
 * right after the first (pipelined/smuggled response), stray CRLF after the message, origin cut at a random byte.
 * Invariants: (1) only IOException, < 2 s; (2) if the origin socket went back to the pool, the independent reference parser (RFC 9112 6.3, written
 * apart from Http1) says the answer was delimited and reusable AND ended exactly at the last byte the origin sent; (3) if relay returned true (client
 * connection kept), the bytes written to the client are exactly one complete message by the same reference; (4) bytes written to the client never
 * contain a complete message followed by more bytes.
 * Not covered: the request side (lane/fuzz-http1), body rewriting correctness, memory peak, real TLS/sockets, retry/replay on stale pooled sockets.
 */
class Http1ResponseKeepAliveFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class FakeSsl(private val data: ByteArray, private val stall: Boolean, seed: Long) : SSLSocket() {
        val sent = ByteArrayOutputStream()
        @Volatile private var closed = false
        private val rnd = Random(seed)
        private val ins = object : InputStream() {
            var p = 0
            private fun end(): Int = if (stall) throw SocketTimeoutException("fake stall") else -1
            override fun available(): Int = if (stall) 0 else data.size - p
            override fun read(): Int = if (p < data.size) data[p++].toInt() and 0xFF else end()
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (p >= data.size) return end()
                val n = minOf(len, data.size - p, 1 + rnd.nextInt(4096))
                System.arraycopy(data, p, b, off, n); p += n; return n
            }
        }
        override fun getInputStream(): InputStream = ins
        override fun getOutputStream(): OutputStream = sent
        override fun close() { closed = true }
        override fun isClosed(): Boolean = closed
        override fun isInputShutdown(): Boolean = false
        override fun isOutputShutdown(): Boolean = false
        override fun setSoTimeout(timeout: Int) {}
        override fun getSoTimeout(): Int = 0
        override fun getSupportedCipherSuites(): Array<String> = arrayOf()
        override fun getEnabledCipherSuites(): Array<String> = arrayOf()
        override fun setEnabledCipherSuites(suites: Array<String>?) {}
        override fun getSupportedProtocols(): Array<String> = arrayOf()
        override fun getEnabledProtocols(): Array<String> = arrayOf()
        override fun setEnabledProtocols(protocols: Array<String>?) {}
        override fun getSession(): SSLSession = throw UnsupportedOperationException()
        override fun addHandshakeCompletedListener(listener: HandshakeCompletedListener?) {}
        override fun removeHandshakeCompletedListener(listener: HandshakeCompletedListener?) {}
        override fun startHandshake() {}
        override fun setUseClientMode(mode: Boolean) {}
        override fun getUseClientMode(): Boolean = true
        override fun setNeedClientAuth(need: Boolean) {}
        override fun getNeedClientAuth(): Boolean = false
        override fun setWantClientAuth(want: Boolean) {}
        override fun getWantClientAuth(): Boolean = false
        override fun setEnableSessionCreation(flag: Boolean) {}
        override fun getEnableSessionCreation(): Boolean = true
    }

    private val L = Charsets.ISO_8859_1
    private fun ByteArrayOutputStream.a(s: String) = write(s.toByteArray(L))
    private fun <T> Random.pick(l: List<T>): T = l[nextInt(l.size)]
    private fun Random.chance(n: Int) = nextInt(n) == 0
    private val injecting = HtmlProcessor { h, _, _ -> h.replace("</head>", "<!--INJ--></head>") }

    private class Case(val method: String, val request: ByteArray, val response: ByteArray, val stall: Boolean, val desc: String)

    private fun chunks(r: Random, body: ByteArray, bad: Int): String {
        val sb = StringBuilder(); var p = 0
        while (p < body.size) {
            val n = minOf(body.size - p, 1 + r.nextInt(40))
            sb.append(Integer.toHexString(n)).append(if (r.chance(7)) ";x=1" else "").append("\r\n").append(String(body, p, n, L)).append("\r\n"); p += n
        }
        when (bad) {
            1 -> sb.append("ffffffffffffffff\r\n"); 2 -> sb.append("zz\r\n"); 3 -> sb.append("-1\r\n"); 4 -> sb.append("7fffffffffffffff\r\nx\r\n")
            5 -> return sb.append("0\r\n").toString()                                   // no final CRLF
            6 -> sb.append("5\r\nabc")                                                  // cut inside a chunk
        }
        sb.append("0\r\n")
        when (r.nextInt(5)) { 0 -> sb.append("X-Trailer: v\r\n"); 1 -> for (k in 0 until 130) sb.append("X-T$k: v\r\n"); 2 -> sb.append("Content-Length: 3\r\n"); else -> {} }
        return sb.append("\r\n").toString()
    }

    private fun genCase(seed: Long, idx: Int): Case {
        val r = Random(seed * 1_000_003L + idx)
        val method = r.pick(listOf("GET", "GET", "HEAD", "POST"))
        val path = r.pick(listOf("/watch?v=abc", "/youtubei/v1/next", "/s/player/a/base.js", "/api/x"))
        val rq = "$method $path HTTP/1.1\r\nHost: www.youtube.com\r\n" + (if (method == "POST") "Content-Length: 2\r\n\r\n{}" else "\r\n")
        val body = if (r.chance(3)) "<!doctype html><html><head><title>t</title></head><body>${"x".repeat(r.nextInt(300))}</body></html>".toByteArray(L) else ByteArray(r.nextInt(120)) { ('a'.code + r.nextInt(26)).toByte() }
        val ctype = r.pick(listOf("text/html; charset=utf-8", "application/json", "application/octet-stream"))
        val o = ByteArrayOutputStream(); val d = StringBuilder("method=$method")
        for (i in 0 until if (r.chance(3)) 1 + r.nextInt(3) else 0) { o.a(r.pick(listOf("HTTP/1.1 100 Continue", "HTTP/1.1 103 Early Hints", "HTTP/1.1 102 Processing", "HTTP/1.1 100 Continue", "HTTP/1.1 101 Switching Protocols")) + "\r\n\r\n"); d.append(" interim") }
        val code = r.pick(listOf(200, 200, 200, 200, 204, 304, 404, 206, 301, 500))
        val ver = if (r.chance(8)) "HTTP/1.0" else "HTTP/1.1"
        o.a("$ver $code X\r\nContent-Type: $ctype\r\n")
        if (r.chance(6)) o.a("Connection: close\r\n") else if (r.chance(10)) o.a("Connection: keep-alive\r\n")
        val framing = r.nextInt(14); d.append(" code=$code ver=$ver framing=$framing")
        var wire = String(body, L)
        when (framing) {
            0, 1, 2 -> o.a("Content-Length: ${body.size}\r\n")
            3 -> o.a("Content-Length: ${body.size}\r\nContent-Length: ${body.size}\r\n")
            4 -> o.a("Content-Length: ${body.size}\r\nContent-Length: ${body.size + 1 + r.nextInt(3)}\r\n")
            5 -> o.a("Content-Length: ${body.size}, ${body.size + 2}\r\n")
            6 -> o.a("Content-Length: " + r.pick(listOf("-1", "abc", "+5", "5 5", "", "99999999999999999999", "0x5")) + "\r\n")
            7, 8 -> { o.a("Transfer-Encoding: chunked\r\n"); wire = chunks(r, body, 0) }
            9 -> { o.a("Transfer-Encoding: chunked\r\n"); wire = chunks(r, body, 1 + r.nextInt(6)) }
            10 -> { o.a("Content-Length: ${r.nextInt(8)}\r\nTransfer-Encoding: chunked\r\n"); wire = chunks(r, body, 0) }
            11 -> { o.a("Transfer-Encoding: " + r.pick(listOf("gzip", "identity", "chunked, gzip", "gzip, chunked", "xchunked")) + "\r\n"); wire = chunks(r, body, 0) }
            12 -> o.a("Content-Length: ${body.size}\r\n")                                                       // + tail below
            else -> {}                                                                                            // close-delimited
        }
        o.a("\r\n"); o.a(wire)
        val tailKind = r.nextInt(8)
        when (tailKind) {
            0 -> o.a("HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nEVIL")      // a second complete answer right behind the first
            1 -> o.a("\r\n")
            2 -> o.write(ByteArray(1 + r.nextInt(50)).also { r.nextBytes(it) })
            3 -> o.a("HTTP/1.1 ")
            else -> {}
        }
        if (tailKind in 0..3) d.append(" tail=$tailKind")
        var all = o.toByteArray()
        if (r.chance(10)) { all = all.copyOf(r.nextInt(all.size + 1)); d.append(" cut") }
        return Case(method, rq.toByteArray(L), all, r.chance(8), d.toString())
    }

    // ------------------------------------------------------------------ reference: where does the message end, and may the connection carry another one?
    /** Index just past the first final message in [data], or null when the message is not delimited, is incomplete, or the connection may not be reused. */
    private fun reusableEnd(data: ByteArray, method: String): Int? {
        val s = String(data, L); var p = 0
        fun line(): String? { val e = s.indexOf('\n', p); if (e < 0) return null; val l = s.substring(p, e).replace("\r", ""); p = e + 1; return l }
        var code: Int; var ver: String
        while (true) {
            val sl = line() ?: return null
            val m = Regex("(HTTP/1\\.[01]) ([0-9]{3})( .*)?").matchEntire(sl) ?: return null
            ver = m.groupValues[1]; code = m.groupValues[2].toInt()
            val names = ArrayList<String>(); val vals = ArrayList<String>()
            while (true) {
                val l = line() ?: return null
                if (l.isEmpty()) break
                if (l[0] == ' ' || l[0] == '\t') { if (names.isEmpty()) return null; vals[vals.size - 1] = vals.last() + " " + l.trim(); continue }
                val c = l.indexOf(':'); if (c <= 0) return null
                names.add(l.substring(0, c).trim().lowercase()); vals.add(l.substring(c + 1).trim())
            }
            if (code in 100..199) { if (code == 101) return null; continue }
            /* HTTP/1.0 closes unless it says keep-alive (RFC 9112 9.3); Http1 pools such an origin only then */
            if (ver == "HTTP/1.0" && !names.indices.any { names[it] == "connection" && vals[it].lowercase().split(',').map { t -> t.trim() }.contains("keep-alive") }) return null
            if (names.indices.any { names[it] == "connection" && vals[it].lowercase().split(',').map { t -> t.trim() }.contains("close") }) return null
            if (method == "HEAD" || code == 204 || code == 304) return p
            val te = names.indices.filter { names[it] == "transfer-encoding" }.flatMap { vals[it].split(',') }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            val cls = names.indices.filter { names[it] == "content-length" }.flatMap { vals[it].split(',') }.map { it.trim() }
            if (te.isNotEmpty()) {
                if (te.last() != "chunked" || cls.isNotEmpty() || te.size != 1) return null
                while (true) {
                    val sz = line() ?: return null
                    val t = sz.substringBefore(';').trim(); if (!Regex("[0-9A-Fa-f]{1,15}").matches(t)) return null
                    val n = t.toLong(16)
                    if (n == 0L) { while (true) { val tl = line() ?: return null; if (tl.isEmpty()) return p } }
                    if (p + n > s.length) return null
                    p += n.toInt(); if (line() != "") return null
                }
            }
            if (cls.isEmpty()) return null
            if (cls.any { it.isEmpty() || it.length > 18 || !it.all { c -> c in '0'..'9' } } || cls.distinct().size > 1) return null
            val n = cls[0].toLong(); return if (p + n > data.size) null else p + n.toInt()
        }
    }
    private fun esc(b: ByteArray, max: Int = 300): String { val sb = StringBuilder(); for (x in b.take(max)) { val c = x.toInt() and 0xFF; if (c in 32..126) sb.append(c.toChar()) else if (c == 13) sb.append("\\r") else if (c == 10) sb.append("\\n") else sb.append("\\x%02x".format(c)) }; return sb.toString() }

    @Test(timeout = 1_200_000) fun seededAnswersNeverLeaveTheNextRequestDesynced() {
        val n = Integer.getInteger("ytf.fuzz.cases", 30_000); val seed = java.lang.Long.getLong("ytf.fuzz.seed", 20261207L)
        val body0 = BodyBudget.inUse(); val tail0 = TailBudget.inUse()
        val kinds = java.util.TreeMap<String, Int>(); val samples = ArrayList<String>(); var maxMs = 0L
        for (i in 0 until n) {
            val c = genCase(seed, i)
            val fakes = ArrayList<FakeSsl>()
            val pool = object : OriginPool(protect = { }) { override fun connect(host: String, port: Int): SSLSocket = FakeSsl(c.response, c.stall, seed + i).also { fakes.add(it) } }
            val out = ByteArrayOutputStream(); var thrown: Throwable? = null; var keep = false
            val t0 = System.currentTimeMillis()
            try { keep = Http1.relay(BufferedInputStream(c.request.inputStream()), out, "www.youtube.com", pool, injecting) } catch (e: Throwable) { thrown = e }
            val ms = System.currentTimeMillis() - t0; if (ms > maxMs) maxMs = ms
            var why: String? = null
            if (thrown != null && thrown !is java.io.IOException) why = "relay threw $thrown"
            else if (ms > com.ytfocus.app.Slow.ms(2000)) why = "took $ms ms"
            else {
                val first = fakes.firstOrNull()
                val pooled = first != null && pool.borrow("www.youtube.com", 443, false).let { it.second && it.first === first }
                val end = reusableEnd(c.response, c.method)
                if (pooled && end == null) why = "origin socket pooled although the answer is not delimited/reusable by the reference"
                else if (pooled && end != c.response.size) why = "origin socket pooled with ${c.response.size - end!!} unread bytes after the answer (next request gets the stale tail)"
                else {
                    val o = out.toByteArray(); val oe = if (o.isEmpty()) null else reusableEnd(o, c.method)
                    if (keep && oe == null && !(o.isEmpty())) why = "client connection kept but the bytes sent are not one complete reusable message"
                    else if (keep && o.isEmpty()) why = "client connection kept but nothing was answered"
                    else if (oe != null && oe != o.size) why = "client got ${o.size - oe} bytes after a complete message"
                }
            }
            BodyBudget.release(BodyBudget.inUse() - body0); TailBudget.release(TailBudget.inUse() - tail0)
            if (why != null) {
                val k = c.desc.substringAfter(' ').replace(Regex("code=\\d+ "), "").take(40) + " | " + why.take(60); kinds.merge(k, 1, Int::plus)
                if (kinds[k] == 1) samples.add("seed=$seed idx=$i ${c.desc} stall=${c.stall} | $why | response=" + esc(c.response))
            }
        }
        assertTrue("${kinds.values.sum()} violating case(s) of $n in ${kinds.size} kind(s), slowest $maxMs ms:\n" + kinds.entries.joinToString("\n") { "${it.value} x ${it.key}" } + "\n--- first sample of each ---\n" + samples.joinToString("\n"), kinds.isEmpty())
    }

    /* ------------------------------------------------------------------ deterministic enumeration (no seed): 1xx interim answers x HTTP version x Connection x framing x status x method x tail.
       Same invariants as the seeded fuzz; the failure lists EVERY violating combination with its wire bytes, so one run names the rare ones. */
    private fun violationOf(method: String, response: ByteArray, stall: Boolean, fseed: Long): String? {
        val request = ("$method /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\n" + (if (method == "POST") "Content-Length: 2\r\n\r\n{}" else "\r\n")).toByteArray(L)
        val body0 = BodyBudget.inUse(); val tail0 = TailBudget.inUse()
        val fakes = ArrayList<FakeSsl>()
        val pool = object : OriginPool(protect = { }) { override fun connect(host: String, port: Int): SSLSocket = FakeSsl(response, stall, fseed).also { fakes.add(it) } }
        val out = ByteArrayOutputStream(); var thrown: Throwable? = null; var keep = false
        try { keep = Http1.relay(BufferedInputStream(request.inputStream()), out, "www.youtube.com", pool, injecting) } catch (e: Throwable) { thrown = e }
        var why: String? = null
        if (thrown != null && thrown !is java.io.IOException) why = "relay threw $thrown"
        else {
            val first = fakes.firstOrNull()
            val pooled = first != null && pool.borrow("www.youtube.com", 443, false).let { it.second && it.first === first }
            val end = reusableEnd(response, method)
            if (pooled && end == null) why = "pooled although the answer is not delimited/reusable by the reference"
            else if (pooled && end != response.size) why = "pooled with ${response.size - end!!} unread bytes after the answer"
            else {
                val o = out.toByteArray(); val oe = if (o.isEmpty()) null else reusableEnd(o, method)
                if (keep && oe == null && o.isNotEmpty()) why = "client kept but the bytes sent are not one complete reusable message"
                else if (keep && o.isEmpty()) why = "client kept but nothing was answered"
                else if (oe != null && oe != o.size) why = "client got ${o.size - oe} bytes after a complete message"
            }
        }
        BodyBudget.release(BodyBudget.inUse() - body0); TailBudget.release(TailBudget.inUse() - tail0)
        return why
    }

    @Test fun interimAnswersAndHttp10KeepAliveEnumerated() {
        val interims = listOf("HTTP/1.1 100 Continue", "HTTP/1.1 102 Processing", "HTTP/1.1 103 Early Hints", "HTTP/1.1 101 Switching Protocols")
        val seqs = ArrayList<List<String>>(); seqs.add(emptyList())
        for (a in interims) { seqs.add(listOf(a)); for (b in interims) { seqs.add(listOf(a, b)); for (c in interims) seqs.add(listOf(a, b, c)) } }
        val bodyText = "<!doctype html><html><head><title>t</title></head><body>hello</body></html>"
        val framings = listOf("cl", "chunked", "close-delimited")
        val bad = ArrayList<String>(); var n = 0
        for (seq in seqs) for (ver in listOf("HTTP/1.1", "HTTP/1.0")) for (conn in listOf("", "Connection: close\r\n", "Connection: keep-alive\r\n", "Connection: Keep-Alive, close\r\n"))
          for (fr in framings) for (code in listOf(200, 204, 304, 404)) for (method in listOf("GET", "HEAD")) for (tail in listOf("", "\r\n", "HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nEVIL")) {
            val o = ByteArrayOutputStream()
            for (i in seq) o.a("$i\r\n\r\n")
            o.a("$ver $code X\r\nContent-Type: text/html; charset=utf-8\r\n$conn")
            val wire = when (fr) {
                "cl" -> { o.a("Content-Length: ${bodyText.length}\r\n"); bodyText }
                "chunked" -> { o.a("Transfer-Encoding: chunked\r\n"); Integer.toHexString(bodyText.length) + "\r\n" + bodyText + "\r\n0\r\n\r\n" }
                else -> bodyText
            }
            o.a("\r\n"); o.a(wire); o.a(tail)
            val resp = o.toByteArray(); n++
            val why = violationOf(method, resp, false, n.toLong())
            if (why != null) bad.add("${seq.joinToString("+") { it.substring(9, 12) }.ifEmpty { "-" }} $ver ${conn.trim().ifEmpty { "-" }} $fr code=$code $method tail=${tail.length} | $why | " + esc(resp, 200))
        }
        assertTrue("${bad.size} of $n combinations violate:\n" + bad.take(60).joinToString("\n"), bad.isEmpty())
    }

    /** Three interim answers (no 101: that one throws by design), then a final answer, the origin cut at EVERY byte offset, with and without a read stall after the cut.
     *  Same invariants as the enumeration above. Kept small (~12k relays, a few seconds): the combinations left out do not change the result. */
    @Test fun threeInterimAnswersCutAtEveryOffsetAndStalled() {
        val seqs = listOf(listOf("100", "100", "100"), listOf("103", "102", "100"), listOf("102", "103", "103"))
        val text = "Hello, world!"
        val bad = ArrayList<String>(); var n = 0
        for (seq in seqs) for (ver in listOf("HTTP/1.1", "HTTP/1.0")) for (conn in listOf("", "Connection: keep-alive\r\n")) for (fr in listOf("cl", "chunked", "close-delimited")) {
            val o = ByteArrayOutputStream()
            for (c in seq) o.a("HTTP/1.1 $c X\r\n\r\n")
            o.a("$ver 200 OK\r\nContent-Type: application/octet-stream\r\n$conn")
            val wire = when (fr) {
                "cl" -> { o.a("Content-Length: ${text.length}\r\n"); text }
                "chunked" -> { o.a("Transfer-Encoding: chunked\r\n"); Integer.toHexString(text.length) + "\r\n" + text + "\r\n0\r\n\r\n" }
                else -> text
            }
            o.a("\r\n"); o.a(wire)
            val full = o.toByteArray()
            for (cut in 0..full.size) for (stall in listOf(false, true)) {
                val resp = full.copyOf(cut); n++
                val why = violationOf("GET", resp, stall, n.toLong())
                if (why != null) bad.add("${seq.joinToString("+")} $ver ${conn.trim().ifEmpty { "-" }} $fr cut=$cut/${full.size} stall=$stall | $why | " + esc(resp, 200))
            }
        }
        assertTrue("${bad.size} of $n cut/stall cases violate:\n" + bad.take(60).joinToString("\n"), bad.isEmpty())
    }
}
