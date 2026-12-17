package com.ytfocus.app.proxy

import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.inject.JsonFilter
import com.ytfocus.app.inject.HtmlProcessor
import com.ytfocus.app.inject.PageInjector
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import javax.net.ssl.SSLSocket

/** One HTTP/1.1 request-response relay with injection. Buffers each response fully,
 *  so a failed origin attempt can be retried before anything reaches the client. */
object Http1 {

    private val CRLF = "\r\n".toByteArray(StandardCharsets.US_ASCII)

    /* headers never forwarded to the client as-is */
    private val SKIP_RESP = setOf(
        "connection", "transfer-encoding", "content-length", "keep-alive", "trailer",
        "proxy-connection", "upgrade",
        "alt-svc", "content-security-policy", "content-security-policy-report-only"
    )
    /* "trailer" too: the relay consumes and drops chunk trailers, so it must not announce them.
       Response headers for the browser. Alt-Svc is dropped and replaced by "Alt-Svc: clear" so a browser that
       cached an h3 alternative before the filter was on forgets it and stops using QUIC to this host. */
    internal fun isInjectableType(contentType: String?): Boolean = contentType?.contains("text/html", true) == true

    /** RFC 9112 5.1: a request field line is token ':' value. A space or tab before the colon, an empty or non-token name, or no colon at all is refused with 400: the relay frames the body by the names it parses exactly and forwards the other lines verbatim, so a line like "Transfer-Encoding : chunked" could reach a lenient origin as a second framing (request smuggling). */
    internal fun validRequestHeaderLine(h: String): Boolean { val i = h.indexOf(':'); return i > 0 && isToken(h.substring(0, i)) }

    /** RFC 9110 8.6 / 9112 6.3: Content-Length is 1*DIGIT (SP and HTAB around list items only) and every value in every line must agree and fit a Long.
        Anything else ("+5", "0x5", "5 5", "", overflow, a non-ASCII space, two different values) is an unrecoverable framing error: the answer is not relayed and the origin connection is not reused.
        Null = no Content-Length line. */
    internal fun responseContentLength(h: List<String>): Long? {
        val vals = h.filter { it.regionMatches(0, "content-length:", 0, 15, true) }.flatMap { it.substring(15).split(',') }.map { it.trim(' ', '\t') }
        if (vals.isEmpty()) return null
        var agreed: Long? = null
        for (v in vals) {
            if (v.length > 1 && v[0] == '-' && v.drop(1).all { it in '0'..'9' }) throw java.io.IOException("negative Content-Length")
            if (v.isEmpty() || !v.all { it in '0'..'9' }) throw java.io.IOException("origin sent an invalid Content-Length")
            val n = v.toLongOrNull() ?: throw java.io.IOException("origin sent an invalid Content-Length")
            if (agreed != null && agreed != n) throw java.io.IOException("origin sent conflicting Content-Length values")
            agreed = n
        }
        return agreed
    }
    /** RFC 9112 5.1: "Transfer-Encoding : chunked" (or a folded first line) is not recognised by the exact-name framing above, yet a lenient origin frames by it. The relay would pick Content-Length
        or read-to-close while the origin chunk-encoded: a pooled connection then carries stray bytes into the next answer. Such an answer is refused (502, origin closed). */
    internal fun responseFramingNameAmbiguous(h: List<String>): Boolean = h.any { l ->
        val n = l.substringBefore(':')
        n != n.trim(' ', '\t') && n.trim(' ', '\t').lowercase().let { it == "content-length" || it == "transfer-encoding" }
    }

    private fun isToken(n: String): Boolean = n.isNotEmpty() && n.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "!#\$%&'*+-.^_`|~" }

    internal fun clientResponseHeaders(respHeaders: List<String>, stripCsp: Boolean = true, close: Boolean = false): MutableList<String> {
        /* RFC 9110 7.6.1: Connection names the hop-by-hop fields; they are dropped with it */
        val connTokens = connectionTokens(respHeaders)
        val out = mutableListOf<String>()
        for (h in respHeaders) {
            if (h.indexOf(':') <= 0 || !isToken(h.substring(0, h.indexOf(':'))) || hasControl(h)) continue   /* a line the browser may reject the whole answer for (RFC 9110 5.1 token) */
            val name = h.substringBefore(':').lowercase()
            if (name in SKIP_RESP && (stripCsp || !name.startsWith("content-security-policy"))) continue
            if (name in connTokens) continue
            out.add(h)
        }
        out.add("Alt-Svc: clear")
        if (close) out.add("Connection: close")   /* the client asked for it: say so (RFC 9112 9.6) */
        return out
    }

    /* hop-by-hop on the request side (RFC 9110 7.6.1): also whatever Connection: names (see the relay loop).
       "upgrade" is listed for completeness: an Upgrade request is answered 501 before forwarding ever runs. */
    private val SKIP_REQ = setOf(
        "accept-encoding", "proxy-connection", "connection", "content-length", "transfer-encoding", "expect",
        "keep-alive", "te", "trailer", "upgrade"
    )

    /* Validators a rewritable request must not carry upstream: a 304 would show a page cached under a different
       filter state (or before the filter was on). Subresource requests keep them. */
    private val CONDITIONAL_REQ = setOf("if-none-match", "if-modified-since", "if-match", "if-unmodified-since", "if-range")

    /* Cache headers a rewritten document must not keep. no-cache (not no-store): reuse always revalidates, the
       revalidation is an unconditional GET (validators stripped here, conditionals stripped on the request) through
       this proxy, so the filter state is always current - and no-cache keeps the page eligible for bfcache, which
       no-store would forfeit or degrade (3-minute timeout, eviction on any no-store subresource). */
    private val CACHE_RESP = setOf("cache-control", "pragma", "expires", "etag", "last-modified")

    internal fun noStoreHeaders(h: MutableList<String>) {
        h.removeAll { it.substringBefore(':').lowercase() in CACHE_RESP }
        h.add("Cache-Control: no-cache")
    }

    /** Total-time bound for one phase (a request head, a body): it starts at the first byte and then every byte checks it. soTimeout is per read, so a byte inside each timeout would hold a thread for ever. */
    internal class Deadline(private val totalMs: Long) {
        private var start = -1L
        fun begin() { if (start < 0) start = System.nanoTime() }
        fun tick() { begin(); if ((System.nanoTime() - start) / 1_000_000 > totalMs) throw java.net.SocketTimeoutException("total deadline of $totalMs ms") }
    }
    /** A body source that ends with SocketTimeoutException once its [Deadline] has run out. */
    internal class DeadlineIn(private val inp: java.io.InputStream, private val dl: Deadline) : java.io.InputStream() {
        override fun read(): Int { val r = inp.read(); dl.tick(); return r }
        override fun read(b: ByteArray, off: Int, len: Int): Int { val r = inp.read(b, off, len); dl.tick(); return r }
    }
    class Limits(val headMs: Long = HEAD_TOTAL_MS, val bodyMs: Long = BODY_TOTAL_MS, val uploadIdleMs: Long = 60_000, val streamMs: Long = STREAM_TOTAL_MS)

    /** strictCr: a CR is only the first half of the CRLF line end. A CR anywhere else is refused instead of dropped (dropping it made "1<CR>0" the chunk size 0x10, while a stricter peer reads chunk 1). Used for chunk framing; header lines keep their tolerant read. */
    internal fun readAsciiLine(inp: BufferedInputStream, dl: Deadline? = null, strictCr: Boolean = false): String {
        val sb = StringBuilder()
        var crSeen = false   /* a CR is held back: before LF it is half of the line end, anywhere else it is a bare CR (RFC 9112 2.2): refused in chunk framing, a space elsewhere (never deleted: "a<CR>b" must not become "ab") */
        while (true) {
            val b = inp.read()
            if (b == -1) throw EOFException()
            dl?.tick()
            if (b == '\n'.code) break
            if (crSeen) { if (strictCr) throw BadRequest("bare CR in a chunk line"); sb.append(' '); crSeen = false }
            if (b == '\r'.code) { crSeen = true; continue }
            sb.append(b.toChar())
            if (sb.length > 64 * 1024) throw BadRequest("header line too long")
        }
        return sb.toString()
    }

    /* RFC 9112 5.2 robustness: a browser ignores empty lines before the status line (a buggy origin or a keep-alive
     *  stray CRLF); the relay now does too, capped like the 1xx count so a blank-line flood ends as an error inside the
     *  head deadline instead of holding the thread. (seam for relayImpl) */
    internal fun readStatusLine(inp: BufferedInputStream, dl: Deadline): String {
        var s = readAsciiLine(inp, dl)
        var blank = 0
        while (s.isEmpty()) {
            if (++blank > 8) throw java.io.IOException("origin sent only blank lines")
            s = readAsciiLine(inp, dl)
        }
        return s
    }

    private val HEX_DIGITS = Regex("[0-9A-Fa-f]+")
    /** Chunk-size line to a number: hex digits only (an extension after ';' is ignored). Anything else is an IOException, never a NumberFormatException. */
    internal fun chunkSize(line: String): Long {
        val t = line.substringBefore(';').trimEnd()   /* RFC 9112 7.1: no whitespace before the size; BWS only before the extension */
        if (!HEX_DIGITS.matches(t)) throw BadRequest("bad chunk size")
        val s = t.trimStart('0')   /* RFC 9112: leading zeros are legal; what is left must fit 15 digits (a Long, and far over any cap) */
        if (s.length > 15) throw BadRequest("bad chunk size")
        return if (s.isEmpty()) 0L else s.toLong(16)
    }
    private fun endOfChunk(inp: BufferedInputStream) { if (readAsciiLine(inp, strictCr = true).isNotEmpty()) throw BadRequest("chunk data not followed by CRLF") }

    /** A malformed or oversized message: answered with 400 on the request side. Any other IOException (timeout, reset) is the peer going away: close without a word. */
    internal class BadRequest(m: String) : java.io.IOException(m)
    /** A buffered request body over the chunked cap or the shared BodyBudget: answered 413 + close, never sent upstream. */
    internal class BodyTooLarge(m: String) : java.io.IOException(m)
    /** Largest chunked request body we buffer; a bigger one streams on like a big Content-Length (the relay always hands a spill), so an upload is never refused 413 for its size alone. */
    internal const val MAX_CHUNKED = 16L * 1024 * 1024

    internal const val MAX_HEADERS = 100
    internal const val MAX_HEAD_BYTES = 64 * 1024
    /** An origin's answer head is trusted more than a client's, but still bounded (many Set-Cookie, long CSP). */
    internal const val MAX_RESP_HEADERS = 512
    internal const val MAX_RESP_HEAD_BYTES = 256 * 1024
    /** A buffered request body up to this size is never refused for budget (a small POST waits for nothing). */
    internal const val SMALL_BODY = 32L * 1024

    private fun readHeaders(inp: BufferedInputStream, maxHeaders: Int = MAX_HEADERS, maxBytes: Int = MAX_HEAD_BYTES, dl: Deadline? = null): MutableList<String> {
        val out = mutableListOf<String>()
        var total = 0
        while (true) {
            val line = readAsciiLine(inp, dl)
            if (line.isEmpty()) return out
            /* bounded head: a browser sends about 20-40 headers and a few KB of cookies; an endless header stream must not grow a list until the deadline */
            total += line.length
            if (out.size >= maxHeaders || total > maxBytes) throw BadRequest("too many or too large headers")
            /* obs-fold: a line starting with space or tab continues the previous header; join it, so a dropped
               header's continuation cannot end up glued to another header */
            if ((line[0] == ' ' || line[0] == '\t') && out.isNotEmpty()) out[out.size - 1] = out.last() + " " + line.trim()
            else out.add(line)
        }
    }

    internal fun pathOf(url: String?): String =
        if (url == null) "" else url.substringAfter("://", "").substringAfter('/', "").let { "/" + it }

    /** Every token of every Connection line (a second line names hop-by-hop fields too), lower-cased. */
    internal fun connectionTokens(headers: List<String>): Set<String> =
        headers.filter { it.regionMatches(0, "connection:", 0, 11, true) }.flatMap { it.substring(11).split(',') }.map { it.trim(' ', '\t').lowercase() }.filter { it.isNotEmpty() }.toSet()

    /** A header line with a control character (NUL, C0 except tab, DEL): a browser may cut the head at it or refuse the answer. */
    private fun hasControl(h: String): Boolean = h.any { (it < ' ' && it != '\t') || it == '\u007f' }

    /** May the origin socket go back to the pool after its answer was relayed? Only when nothing is left to read and nothing about its state is doubtful: the framing allowed reuse ([originAlive]), the body did not end by EOF after the last chunk, and no byte is buffered or waiting ([buffered]). (seam for relayImpl) */
    internal fun mayPool(originAlive: Boolean, eofAtEnd: Boolean, buffered: Int): Boolean = originAlive && !eofAtEnd && buffered == 0

    /** How the origin answer is framed (RFC 9112 6.3) and whether its connection can carry another exchange. Pure; throws IOException for an answer that cannot be framed or is not supported. (seam for relayImpl) */
    internal class RespFraming(val noBody: Boolean, val chunked: Boolean, val contentLen: Long?, val close: Boolean) {
        /** no length and no chunking on an answer that has a body: the body ends when the origin closes */
        val untilClose: Boolean get() = !noBody && !chunked && contentLen == null
    }
    internal fun responseFraming(method: String, status: Int, h: List<String>, origin10: Boolean): RespFraming {
        val noBody = method == "HEAD" || status in 100..199 || status == 204 || status == 304
        val teResp = h.filter { it.regionMatches(0, "transfer-encoding:", 0, 18, true) }.flatMap { it.substring(18).split(',') }.map { it.trim(' ', '\t').lowercase() }.filter { it.isNotEmpty() }
        /* only a single "chunked" is understood: "gzip, chunked" would be de-chunked but stay compressed with no Content-Encoding, and a list not ending in chunked is read to close (RFC 9112 6.3), not by Content-Length */
        if (!noBody && teResp.isNotEmpty() && teResp != listOf("chunked")) throw java.io.IOException("origin sent an unsupported Transfer-Encoding: ${teResp.joinToString(",").take(60)}")
        if (responseFramingNameAmbiguous(h)) throw java.io.IOException("origin sent a framing header with whitespace before the colon")
        val chunked = teResp.lastOrNull() == "chunked"
        val contentLen = if (chunked) null else responseContentLength(h)
        val conn = connectionTokens(h)
        /* RFC 9112 6.1: Transfer-Encoding together with Content-Length "might indicate an attempt at request smuggling or response splitting and ought to be handled as an error": the answer is framed by the chunks and the connection is not reused */
        val both = chunked && h.any { it.regionMatches(0, "content-length:", 0, 15, true) }
        val close = "close" in conn || (origin10 && "keep-alive" !in conn) || both   /* an HTTP/1.0 origin closes unless it says keep-alive */
        return RespFraming(noBody, chunked, contentLen, close)
    }

    /** Does the client want the connection kept open after this request? (seam for relayImpl) */
    internal fun clientWantsKeepAlive(reqHeaders: List<String>): Boolean = "close" !in connectionTokens(reqHeaders)

    /** Every Transfer-Encoding coding of a request, lower-cased, in order; null when there is no Transfer-Encoding line. (seam for relayImpl) */
    internal fun requestTransferCodings(reqHeaders: List<String>): List<String>? =
        reqHeaders.filter { it.regionMatches(0, "transfer-encoding:", 0, 18, true) }.flatMap { it.substring(18).split(',') }.map { it.trim(' ', '\t').lowercase() }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }

    /** Only exactly one "chunked" is understood on a request; anything else is answered 501. (seam for relayImpl) */
    internal fun requestTransferCodingUnsupported(codings: List<String>?): Boolean = codings != null && (codings.any { it != "chunked" } || codings.size > 1)

    private fun header(headers: List<String>, name: String): String? {
        val p = "$name:"
        for (h in headers) if (h.regionMatches(0, p, 0, p.length, true))
            return h.substring(p.length).trim()
        return null
    }

    /** Largest body we buffer. A bigger Content-Length or chunk total is refused with IOException (never an OutOfMemoryError). */
    private val REQUEST_LINE = Regex("[A-Za-z]+ \\S+ HTTP/1\\.[01]")

    internal const val MAX_BODY = 64L * 1024 * 1024

    /** A request body with a Content-Length above this is streamed to the origin as it arrives (not buffered, so not replayable). */
    /** Last exception that ended a relay attempt (diagnostics for tests: a 502 page says nothing about its cause). */
    @JvmField @Volatile internal var lastFailure: String = ""

    internal const val STREAM_REQ_MIN = 1L * 1024 * 1024

    /** Kill switch for the head-first HTML answer (tests of the old buffered shape can turn it off). */
    @JvmField @Volatile internal var STREAM_HTML = true

    /** Largest page or JSON answer that is buffered and rewritten (raw and decoded). Anything bigger is streamed through untouched, so memory stays flat. */
    /** A HTML page is held for rewriting up to this size: (8 + 1) x 6 MiB + 16 MiB of tails = 70 MiB (mem5: was 8 MiB = 88 MiB; real YouTube pages are 1-2 MiB). A bigger page is streamed untouched and counted as skipped. */
    internal const val MAX_REWRITE = 6 * 1024 * 1024
    /** A JSON answer is held up to this size (its org.json tree is about 4x the text): (12 + 1) x 4 MiB + 16 MiB of tails = 68 MiB (mem4: was 6 MiB = 94 MiB; real YouTube JSON is about 1 MiB), under 40% of a 256 MiB heap. Bigger JSON is streamed untouched. */
    internal const val MAX_REWRITE_JSON = 4 * 1024 * 1024
    /** The caps above are for a heap of 256 MiB or more. On a smaller heap a page is not rewritten when (factor + 1) x size + the tail budget would be over 40% of the heap: it is streamed untouched and counted as skipped, like any page over the cap. At 256 MiB and above these return the constants. */
    internal fun rewriteCapHtml(): Int = HeapCap.cap(MAX_REWRITE, HTML_MEM_FACTOR + 1)
    internal fun rewriteCapJson(): Int = HeapCap.cap(MAX_REWRITE_JSON, JSON_MEM_FACTOR + 1)

    /** Heap held per body byte while a body is rewritten: decoded bytes + String + rewritten String + bytes. JSON also builds an org.json tree (about 4x the text, fuzz-json): 8 + 4. */
    internal const val HTML_MEM_FACTOR = 8L
    internal const val JSON_MEM_FACTOR = 12L
    /** What a rewrite of [size] decoded bytes charges to BodyBudget; the raw copy is charged on top unless it is the same array as the decoded one. */
    internal fun plainCharge(json: Boolean, size: Int, sameAsRaw: Boolean): Long = (if (json) JSON_MEM_FACTOR else HTML_MEM_FACTOR) * size + (if (sameAsRaw) 0L else size.toLong())

    /** Largest part of a streamed page (after the head) that is held to rewrite its embedded JSON; a YouTube page is about 1 MB. */
    internal const val TAIL_CAP = 4 * 1024 * 1024

    /** How far streamHtml looks for the end of the head before it gives up and takes the buffered path; BodyBudget is charged HEAD_RESERVE for that phase (raw copy + decoded buffer, both bounded by the cap). */
    internal const val HEAD_SCAN_CAP = 1024 * 1024
    internal const val HEAD_RESERVE = 2L * 1024 * 1024

    /** Read up to [limit] bytes; the result is longer than [limit] only when the body goes on past it (then it holds exactly limit+1 bytes). */
    internal fun readUpTo(src: java.io.InputStream, limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(64 * 1024)
        val tmp = ByteArray(32 * 1024)
        while (out.size() <= limit) {
            val r = src.read(tmp, 0, minOf(tmp.size, limit + 1 - out.size()))
            if (r == -1) break
            out.write(tmp, 0, r)
        }
        return out.toByteArray()
    }

    /** Like [readUpTo] after [prefix] (bytes already read). With a known total ([hint], the Content-Length) the result array is allocated once at that size: no doubling copies, so the heap cost is the body itself. */
    /** [grow] is asked before every allocation and may refuse (false): the read stops there, [stopped][0] is set, and the bytes read so far are returned (the rest stays unread in [src], to be streamed untouched). */
    private fun readUpToWith(prefix: ByteArray, src: java.io.InputStream, limit: Int, hint: Long?, grow: (Int) -> Boolean = { true }, stopped: BooleanArray? = null): ByteArray {
        val known = hint != null && hint >= prefix.size && hint <= limit
        val first = if (known) hint!!.toInt() else maxOf(prefix.size, 64 * 1024)
        if (!grow(first)) { stopped?.set(0, true); return prefix }
        var buf = ByteArray(first)
        System.arraycopy(prefix, 0, buf, 0, prefix.size)
        var n = prefix.size
        val cap = if (known) hint!!.toInt() else limit + 1
        while (n < cap) {
            /* unknown size: grow by 1 MB steps (not doubling), every step reported so it is charged before it is allocated */
            if (n == buf.size) { val ns = minOf(if (buf.size < (1 shl 20)) buf.size * 2 else buf.size + (1 shl 20), cap); if (!grow(ns)) { stopped?.set(0, true); break }; buf = buf.copyOf(ns) }
            val r = src.read(buf, n, buf.size - n)
            if (r == -1) break
            n += r
        }
        return if (n == buf.size) buf else buf.copyOf(n)
    }

    /** Body of exactly [n] bytes; a short body is an EOFException (never a silently truncated page). */
    internal class LimitedIn(val inp: java.io.InputStream, var left: Long) : java.io.InputStream() {
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val r = inp.read(b, off, minOf(len.toLong(), left).toInt())
            if (r == -1) throw EOFException()
            left -= r; return r
        }
    }

    internal const val TRAILER_CAP = 256 * 1024
    /** De-chunks a response body piece by piece; trailers are consumed and dropped. */
    internal class ChunkedIn(val inp: BufferedInputStream, private val onTrailerCut: () -> Unit = {}) : java.io.InputStream() {
        private var left = 0L; private var done = false
        /** true when the stream ended with "0" and then EOF: the body is complete but the origin socket is dead and must not be pooled */
        @Volatile @JvmField var eofAtEnd = false
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }
        /** Trailers after the last chunk are read and dropped. The body is complete here, so a long trailer is never an error (it used to hit MAX_HEADERS = 100 and turn a finished page into a 502):
         *  lines are read up to TRAILER_CAP bytes; past that the rest is left unread and onTrailerCut says the origin socket cannot be reused. */
        private fun skipTrailers() {
            var total = 0
            while (true) {
                val line = readAsciiLine(inp)
                if (line.isEmpty()) return
                total += line.length
                if (total > TRAILER_CAP) { onTrailerCut(); return }
            }
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (done) return -1
            if (left == 0L) {
                val size = chunkSize(readAsciiLine(inp, strictCr = true))
                if (size < 0) throw BadRequest("chunk size out of range")
                if (size == 0L) { try { skipTrailers() } catch (e: java.io.EOFException) { /* "0" then close: the body is complete, only the final CRLF is missing */ eofAtEnd = true }; done = true; return -1 }
                left = size
            }
            val r = inp.read(b, off, minOf(len.toLong(), left).toInt())
            if (r == -1) throw EOFException()
            left -= r
            if (left == 0L) endOfChunk(inp)
            return r
        }
    }

    private fun readN(inp: BufferedInputStream, n: Long, dl: Deadline? = null, exact: Boolean = false): ByteArray {
        dl?.begin()
        if (n < 0 || n > MAX_BODY) throw BadRequest("body length $n out of range")
        val total = n.toInt()
        if (exact) {
            /* the length was charged to BodyBudget before this call (and is at most MAX_CHUNKED), so the array is as big as the charge: held once, no doubling, no copy */
            val arr = ByteArray(total); var off = 0
            while (off < total) {
                val r = inp.read(arr, off, total - off)
                if (r == -1) throw EOFException()
                off += r
                dl?.tick()
            }
            return arr
        }
        /* grow as bytes really arrive: a lying Content-Length with a short body must not allocate the claimed size */
        val out = java.io.ByteArrayOutputStream(minOf(total, 64 * 1024))
        val tmp = ByteArray(64 * 1024)
        var left = total
        while (left > 0) {
            val r = inp.read(tmp, 0, minOf(tmp.size, left))
            if (r == -1) throw EOFException()
            out.write(tmp, 0, r)
            left -= r
            dl?.tick()
        }
        return out.toByteArray()
    }

    /** Undecided (lane/r1-dest-gate-red). On: an HTML answer is injected only for a navigation (Sec-Fetch-Dest document, iframe, frame, or no header), so a page script cannot read the injected config by fetching a page. Off: every rewritable HTML answer is injected. */
    @JvmField @Volatile var DEST_GATE = false

    private val PASS_THROUGH_DESTS = setOf("script", "style", "image", "font", "audio", "video", "track")

    /** Segments that are followed by a name or an id of something the user opened (a channel, a video, a playlist). */
    private val LOG_NAME_PARENTS = setOf("channel", "c", "user", "shorts", "live", "embed", "playlist")

    /**
     * The request target as a debug log line may show it: no query, no fragment, and the name or id of a channel, video or playlist replaced by a star
     * (the handle segment becomes "@" plus a star, the segment after channel, c, user, shorts, live, embed or playlist becomes a star). The endpoint kind stays:
     * /youtubei/v1/browse, /watch, /results, /feed/subscriptions.
     */
    internal fun logPath(target: String): String {
        val segs = target.substringBefore('?').substringBefore('#').split('/')
        return segs.mapIndexed { i, s ->
            when {
                s.startsWith("@") -> "@*"
                i > 0 && s.isNotEmpty() && segs[i - 1] in LOG_NAME_PARENTS -> "*"
                else -> s
            }
        }.joinToString("/")
    }

    /** Log line for an answer that went through unrewritten because of its Content-Encoding; [asked] is the Accept-Encoding we sent upstream. */
    internal fun brSkipMessage(host: String, path: String, enc: String?, ctype: String, asked: String): String =
        "br-skip: " + host + " " + path + " not rewritten, content-encoding=" + enc + " content-type=" + ctype + " asked=" + asked.ifEmpty { "<empty>" }

    /** Accept-Encoding sent upstream. Only a document or a /youtubei answer can be rewritten, and the rewrite needs gzip or identity.
     *  A script, style, image, font or media request is relayed untouched, so it keeps the browser's own list (br is ~11% smaller than gzip on the 490 KB player script). */
    /** True for the requests whose answer may be rewritten (documents, iframes, /youtubei): the same routing as
     *  [upstreamAcceptEncoding], one source for both. */
    internal fun rewritableKind(reqLine: String, reqHeaders: List<String>): Boolean {
        if (com.ytfocus.app.inject.JsonFilter.isApiPath(reqLine.substringAfter(' ').substringBefore(' '))) return true
        val dest = header(reqHeaders, "sec-fetch-dest")?.trim()?.lowercase() ?: return true
        return dest !in PASS_THROUGH_DESTS
    }

    internal fun upstreamAcceptEncoding(reqLine: String, reqHeaders: List<String>): String {
        val safe = "gzip, identity"
        if (!rewritableKind(reqLine, reqHeaders)) return header(reqHeaders, "accept-encoding")?.trim()?.takeIf { it.isNotEmpty() } ?: safe
        return safe
    }

    /** Decode a body for rewriting. Null when it cannot be decoded (unknown Content-Encoding such as br/zstd, corrupt gzip or deflate, or too large): the caller then passes the original bytes through untouched. */
    /** Whether the (already decoded) body may be rewritten as UTF-8 text. */
    private val META_CHARSET = Regex("(?i)<meta\\b[^>]*?charset\\s*=\\s*[\"']?\\s*([^\\s\"';>/]+)")
    internal fun utf8Rewritable(ctype: String, body: ByteArray): Boolean {
        val cs = Regex("(?i)charset\\s*=\\s*\"?([^\\s\";,]+)").find(ctype)?.groupValues?.get(1)?.lowercase()
        if (cs != null && cs != "utf-8" && cs != "utf8" && cs != "us-ascii" && cs != "ascii") return false
        /* no charset in the header: the browser reads the one in <meta> (the first 2 KB decide). The rewrite writes UTF-8, so a page that declares another
           charset (gbk, shift_jis, big5, euc-kr, windows-1252 ...) would decode the injected config differently, so it goes through byte for byte */
        if (cs == null) {
            val m = META_CHARSET.find(String(body, 0, minOf(body.size, 2048), Charsets.ISO_8859_1))?.groupValues?.get(1)?.lowercase()
            if (m != null && m != "utf-8" && m != "utf8" && m != "us-ascii" && m != "ascii") return false
        }
        /* the relay decodes as UTF-8 and writes UTF-8 back: anything that is not strictly valid UTF-8 (UTF-16 with or without BOM,
           Latin-1, a lying header) would come out damaged, so it goes through byte for byte instead */
        if (body.size >= 2 && ((body[0] == 0xFF.toByte() && body[1] == 0xFE.toByte()) || (body[0] == 0xFE.toByte() && body[1] == 0xFF.toByte()))) return false
        /* validated through a small window: decode(ByteBuffer) would allocate a char[] twice the body just to throw it away */
        val dec = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        val inb = java.nio.ByteBuffer.wrap(body); val win = java.nio.CharBuffer.allocate(8192)
        return try {
            while (true) {
                val r = dec.decode(inb, win, true)
                if (r.isError) r.throwException()
                win.clear()
                if (r.isUnderflow) break
            }
            while (true) { val r = dec.flush(win); if (r.isError) r.throwException(); win.clear(); if (r.isUnderflow) break }
            true
        } catch (e: java.nio.charset.CharacterCodingException) { false }
    }

    /** The types a top-level answer may carry while the browser still renders HTML out of it, and the filter cannot splice
        into: plain text (shown as source) and the XML types. A download type is not in this list on purpose. */
    internal fun isTextishNonHtml(ctype: String): Boolean {
        val t = ctype.substringBefore(';').trim().lowercase()
        return t == "text/plain" || t == "application/xhtml+xml" || t == "application/xml" || t == "text/xml"
    }

    /** A body that starts like an HTML document (a BOM and whitespace allowed). Used only for a top-level answer that carries no
        Content-Type at all, where the browser sniffs the body and may render it as a page. */
    internal fun looksLikeHtml(b: ByteArray): Boolean {
        var i = 0
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) i = 3
        while (i < b.size && (b[i] == ' '.code.toByte() || b[i] == '\n'.code.toByte() || b[i] == '\r'.code.toByte() || b[i] == '\t'.code.toByte())) i++
        val head = String(b, i, minOf(b.size - i, 32), Charsets.ISO_8859_1).lowercase()
        return head.startsWith("<!doctype html") || head.startsWith("<html")
    }

    /** True when [data] starts with the gzip member header (RFC 1952 2.3.1: ID1=0x1f, ID2=0x8b). A body that does not is not gzip whatever its Content-Encoding says. */
    internal fun hasGzipMagic(data: ByteArray): Boolean = data.size >= 2 && data[0] == 0x1f.toByte() && data[1] == 0x8b.toByte()

    internal fun decodeForRewrite(contentEncoding: String?, raw: ByteArray, onBytes: (Long) -> Unit = {}, max: Long = rewriteCapHtml().toLong()): ByteArray? {
        val enc = contentEncoding?.trim()?.lowercase().orEmpty()
        return when {
            enc.isEmpty() || enc == "identity" -> raw
            /* a body labelled gzip that does not even start with the gzip header was never compressed (a broken origin or
               cache): treating it as identity lets the page be rewritten and rendered, where keeping the label only gives the
               browser a decode error and a blank page. A real gzip member that fails to decode is still refused below. */
            enc == "gzip" -> if (!hasGzipMagic(raw)) raw else try { gunzip(raw, max, onBytes) } catch (e: Exception) { null }
            /* deflate is zlib-wrapped (RFC 9110 8.4.1.2 names the zlib format), but some servers send the raw stream instead: both are tried */
            enc == "deflate" -> try { inflate(raw, max, onBytes, nowrap = false) } catch (e: Exception) {
                try { inflate(raw, max, onBytes, nowrap = true) } catch (e2: Exception) {
                    /* neither zlib nor raw: a body that is plain UTF-8 text was never compressed (the same broken origin as the
                       gzip label above), and passing it on with the deflate label only gives the browser a decode error. A binary
                       body that fails both inflate attempts is still passed through untouched. */
                    if (utf8Rewritable("", raw)) raw else null
                }
            }
            else -> null
        }
    }

    /** Inflate a deflate body ([nowrap] = a raw deflate stream, no zlib header). A cut, corrupt or over-cap stream throws: the caller then passes the original bytes through. */
    private fun inflate(data: ByteArray, max: Long, onBytes: (Long) -> Unit, nowrap: Boolean): ByteArray {
        if (data.isEmpty()) throw java.io.IOException("empty deflate body")
        val out = java.io.ByteArrayOutputStream(minOf(maxOf(data.size * 3, 64 * 1024), 1 shl 22))
        val inf = java.util.zip.Inflater(nowrap)
        try {
            val buf = ByteArray(64 * 1024)
            var off = 0
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n > 0) {
                    out.write(buf, 0, n); onBytes(out.size().toLong())
                    if (out.size() > max) throw java.io.IOException("deflate body over the rewrite cap")
                } else if (inf.needsInput()) {
                    if (off >= data.size) throw java.io.IOException("deflate body cut short")
                    val step = minOf(8192, data.size - off)
                    inf.setInput(data, off, step); off += step
                } else if (inf.needsDictionary()) throw java.io.IOException("deflate needs a dictionary")
                else throw java.io.IOException("deflate made no progress")
            }
        } finally { inf.end() }
        return out.toByteArray()
    }

    /** The request's Content-Length: 0 when absent; BadRequest for an empty, signed or non-digit value or two values that disagree ("5, 5" is one value). */
    internal fun requestContentLength(headers: List<String>): Long {
        val lens = headers.filter { it.regionMatches(0, "content-length:", 0, 15, true) }.flatMap { it.substring(15).split(',') }.map { it.trim(' ', '\t') }
        if (lens.isEmpty()) return 0L
        if (lens.any { it.isEmpty() || it.length > 18 || !it.all { c -> c in '0'..'9' } } || lens.distinct().size > 1) throw BadRequest("bad Content-Length")
        return lens[0].toLong()
    }

    /** Request body: de-chunks Transfer-Encoding: chunked, else honours Content-Length. */
    internal fun readRequestBody(headers: List<String>, inp: BufferedInputStream, hold: BodyHold? = null, dl: Deadline? = null, spill: Array<ChunkSpill?>? = null): ByteArray {
        val chunked = headers.any { it.regionMatches(0, "transfer-encoding:", 0, 18, true) && it.contains("chunked", true) }   /* any line, not just the first */
        if (chunked) return readChunked(inp, hold, dl, spill)
        /* a Content-Length that is not one plain non-negative number (or two that disagree) cannot be framed: refuse it, do not read "no body" and parse the body as the next request */
        val lens = headers.filter { it.regionMatches(0, "content-length:", 0, 15, true) }.flatMap { it.substring(15).split(',') }.map { it.trim(' ', '\t') }   /* "5, 5" is one value repeated (RFC 9110 8.6) */
        if (lens.isEmpty()) return ByteArray(0)
        if (lens.any { it.isEmpty() || it.length > 18 || !it.all { c -> c in '0'..'9' } } || lens.distinct().size > 1) throw BadRequest("bad Content-Length")
        val len = lens[0].toLong()
        if (len > MAX_CHUNKED) throw BodyTooLarge("request body $len over the buffered cap")
        if (len > 0 && hold != null) { if (len <= SMALL_BODY) hold.force(len) else if (!hold.take(len)) throw BodyTooLarge("request body $len over the body budget") }
        return if (len > 0) readN(inp, len, dl, exact = hold != null) else ByteArray(0)
    }

    private const val CHUNK_BLOCK = 64L * 1024

    /** A chunked request body that found no room in the budget or grew past the buffered cap: the bytes read so far are the result, [leftInChunk] of the current chunk is still unread in the client stream (the rest of the body follows it). */
    internal class ChunkSpill(val leftInChunk: Long)

    /** With [spill] set, a refused charge ends the buffering (the bytes so far are returned and spill[0] says where the stream stands) instead of a 413; the caller sends the rest through as it comes. */
    internal fun readChunked(inp: BufferedInputStream, hold: BodyHold? = null, dl: Deadline? = null, spill: Array<ChunkSpill?>? = null): ByteArray {
        /* big chunks are kept as they are read and joined once at the end (held twice at the end: the charge is 2 x the chunk); small chunks are gathered in one small buffer so that many tiny chunks do not make many tiny arrays */
        val parts = ArrayList<ByteArray>()
        val small = java.io.ByteArrayOutputStream()
        var total = 0L
        fun flush() { if (small.size() > 0) { parts.add(small.toByteArray()); small.reset() } }
        fun joinedParts(): ByteArray { val o = ByteArray(total.toInt()); var q = 0; for (x in parts) { System.arraycopy(x, 0, o, q, x.size); q += x.size }; return o }
        while (true) {
            val sizeLine = readAsciiLine(inp, dl, strictCr = true)
            val size = chunkSize(sizeLine)
            if (size < 0) throw java.io.IOException("chunk size out of range")   /* a huge size falls through to BodyTooLarge (413), not a silent close */
            if (size == 0L) { readHeaders(inp, dl = dl); break }        // trailers
            /* over the buffered cap: the caller streams the rest like a big Content-Length (a hard 413 broke legitimate uploads); a caller without a spill still gets the 413 */
            if (total + size > MAX_CHUNKED) { if (spill == null) throw BodyTooLarge("chunked body over $MAX_CHUNKED"); flush(); spill[0] = ChunkSpill(size); return joinedParts() }
            /* the budget is charged for the bytes that arrive, one block at a time (2 x each), not for the size the header announces: a client that announces 16 MiB and stalls holds one block, and no array is allocated before its bytes are there */
            var left = size
            while (left > 0) {
                val blk = minOf(left, CHUNK_BLOCK)
                if (hold != null) { if (total + blk <= SMALL_BODY) hold.force(2 * blk) else if (!hold.take(2 * blk)) { if (spill == null) throw BodyTooLarge("chunked body over the body budget"); flush(); spill[0] = ChunkSpill(left); return joinedParts() } }
                val chunk = readN(inp, blk, dl, exact = hold != null)
                if (blk < 8192) { small.write(chunk); if (small.size() >= 64 * 1024) flush() } else { flush(); parts.add(chunk) }
                total += blk; left -= blk
            }
            endOfChunk(inp)                                    // trailing CRLF
        }
        flush()
        val out = ByteArray(total.toInt()); var p = 0
        for (x in parts) { System.arraycopy(x, 0, out, p, x.size); p += x.size }
        return out
    }

    /** youtubei POSTs that only READ (safe to send again after a timeout on a reused socket). Everything else (log_event, comment, like, subscribe, playlist edits...) is never replayed. */
    internal fun isReadOnlyApi(path: String): Boolean {
        val p = path.substringBefore('?')
        if (!p.startsWith("/youtubei/v1/")) return false
        val seg = p.removePrefix("/youtubei/v1/").trimEnd('/')
        return seg in READ_ONLY_API || (seg.startsWith("get_") && seg.length > 4 && !seg.contains('/'))
    }
    private val READ_ONLY_API = setOf("player", "next", "browse", "search", "guide", "att/get")

    /** WebSocket/protocol upgrades cannot be relayed by this buffered HTTP/1.1 path. */
    internal fun isUpgrade(headers: List<String>): Boolean =
        header(headers, "upgrade") != null ||
            header(headers, "connection")?.contains("upgrade", true) == true

    internal val NOT_IMPLEMENTED: ByteArray =
        "HTTP/1.1 501 Not Implemented\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            .toByteArray(StandardCharsets.US_ASCII)

    /** Reads a gzip stream of one or more concatenated members (RFC 1952): each member is a 10-byte header (plus the
     *  optional fields its flags name), a raw deflate stream, then CRC32 + ISIZE, both verified per member. Anything
     *  that is not whole members down to the last byte (truncation, junk between members, a CRC or size that
     *  disagrees, over [max]) is an IOException, never partial garbage. When the page head is already with the
     *  client the relay's catch sees clientWritten and just closes: no terminal chunk, no 502, no garbage, so a cut
     *  page is never framed as complete. GZIPInputStream stops after the first member; this does not. [onBytes]
     *  gets the decoded total after every chunk, so the caller can charge the true size as it grows. */
    private class MultiMemberGzipIn(private val src: java.io.InputStream, private val max: Long = Long.MAX_VALUE,
                                    private val onBytes: (Long) -> Unit = {}) : java.io.InputStream() {
        private var carry = ByteArray(0); private var off = 0   /* bytes pulled from src, not yet consumed */
        private var srcEof = false; private var done = false
        private var inf: java.util.zip.Inflater? = null
        private val crc = java.util.zip.CRC32(); private var memberLen = 0L; private var total = 0L

        private fun pull(): Int {   /* one more chunk from src into carry; -1 at eof */
            if (srcEof) return -1
            if (off > 0) { carry = carry.copyOfRange(off, carry.size); off = 0 }
            val tmp = ByteArray(16 * 1024)
            val r = src.read(tmp)
            if (r < 0) { srcEof = true; return -1 }
            carry = carry + tmp.copyOf(r)
            return r
        }
        private fun need(n: Int): Boolean { while (carry.size - off < n) if (pull() < 0) return false; return true }
        private fun take(n: Int): ByteArray { val r = carry.copyOfRange(off, off + n); off += n; return r }
        private fun skipZero(what: String) { while (true) { if (!need(1)) throw java.io.IOException("truncated $what"); if (take(1)[0] == 0.toByte()) break } }

        private fun startMember(): Boolean {   /* false = clean end of stream, not one more byte */
            if (!need(1)) return false
            if (!need(10)) throw java.io.IOException("truncated gzip header")
            val h = take(10)
            if ((h[0].toInt() and 0xff) != 0x1f || (h[1].toInt() and 0xff) != 0x8b || (h[2].toInt() and 0xff) != 8)
                throw java.io.IOException("bad gzip magic")
            val flg = h[3].toInt() and 0xff
            if (flg and 4 != 0) {   /* FEXTRA */
                if (!need(2)) throw java.io.IOException("truncated FEXTRA")
                val x = take(2); val xl = (x[0].toInt() and 0xff) or ((x[1].toInt() and 0xff) shl 8)
                if (!need(xl)) throw java.io.IOException("truncated FEXTRA"); take(xl)
            }
            if (flg and 8 != 0) skipZero("FNAME")
            if (flg and 16 != 0) skipZero("FCOMMENT")
            if (flg and 2 != 0) { if (!need(2)) throw java.io.IOException("truncated FHCRC"); take(2) }
            crc.reset(); memberLen = 0
            inf = java.util.zip.Inflater(true)
            return true
        }

        private fun endMember() {
            if (!need(8)) throw java.io.IOException("truncated gzip trailer")
            val t = take(8)
            fun le(k: Int) = (t[k].toLong() and 0xff) or ((t[k + 1].toLong() and 0xff) shl 8) or ((t[k + 2].toLong() and 0xff) shl 16) or ((t[k + 3].toLong() and 0xff) shl 24)
            if (le(0) != crc.value) throw java.io.IOException("gzip crc mismatch")
            if (le(4) != memberLen and 0xffffffffL) throw java.io.IOException("gzip size mismatch")
            inf?.end(); inf = null
        }

        override fun read(b: ByteArray, o: Int, len: Int): Int {
            if (len == 0) return 0
            while (true) {
                if (done) return -1
                val i = inf ?: run { if (!startMember()) { done = true; return -1 }; inf!! }
                if (i.finished()) { endMember(); continue }
                if (i.needsInput()) {
                    if (carry.size - off == 0 && pull() < 0) throw java.io.IOException("truncated gzip member")
                    i.setInput(carry, off, carry.size - off)
                }
                val before = i.remaining
                val w = try { i.inflate(b, o, len) } catch (e: java.util.zip.DataFormatException) { throw java.io.IOException("corrupt gzip member", e) }
                off += before - i.remaining
                if (w > 0) {
                    crc.update(b, o, w); memberLen += w; total += w
                    if (total > max) throw java.io.IOException("decompressed body too large")
                    onBytes(total)
                    return w
                }
                if (i.needsDictionary()) throw java.io.IOException("gzip needs a dictionary")
                if (!i.finished() && !i.needsInput()) throw java.io.IOException("corrupt gzip member")
            }
        }
        override fun read(): Int { val one = ByteArray(1); val r = read(one, 0, 1); return if (r < 0) -1 else one[0].toInt() and 0xff }
        override fun close() { done = true; inf?.end(); inf = null; try { src.close() } catch (_: Exception) {} }
    }

    /** Gunzip a body of one or more concatenated members through [MultiMemberGzipIn] (per-member CRC32 + ISIZE
     *  checks; anything not whole to the last byte throws and the caller passes the original bytes through
     *  untouched). The old exact-size shortcut read the LAST member's isize as the total and is gone. */
    private fun gunzip(data: ByteArray, max: Long = rewriteCapHtml().toLong(), onBytes: (Long) -> Unit = {}): ByteArray {
        if (data.isEmpty()) throw java.io.IOException("empty gzip body")
        val out = java.io.ByteArrayOutputStream(minOf(maxOf(data.size * 2, 64 * 1024), 1 shl 22))
        val gz = MultiMemberGzipIn(data.inputStream(), max, onBytes)
        val tmp = ByteArray(64 * 1024)
        while (true) { val r = gz.read(tmp); if (r < 0) break; out.write(tmp, 0, r) }
        return out.toByteArray()
    }

    /** Decoded size the LAST member's trailer announces (mod 2^32; a concatenated stream's true total is charged as it decodes), or -1 when there is no usable trailer. */
    internal fun gzipIsize(data: ByteArray): Long {
        if (data.size <= 18) return -1
        val n = data.size
        return (data[n - 4].toLong() and 0xff) or ((data[n - 3].toLong() and 0xff) shl 8) or ((data[n - 2].toLong() and 0xff) shl 16) or ((data[n - 1].toLong() and 0xff) shl 24)
    }

    /* ---------------- time to first byte: answer an HTML page as soon as its head is through ---------------- */

    /** Per-phase clock for one relay attempt (System.nanoTime), logged as one "TTFB" line. */
    private class Tm {
        val t0 = System.nanoTime()
        var skipEligible = false   /* Sec-Fetch-Dest was explicitly "document" */
        fun pageSkipped() { if (topLevel && skipEligible) com.ytfocus.app.inject.InjectEvidence.tracker.pageSkipped() }
        var topLevel = true   /* Sec-Fetch-Dest says document (or absent): only then does an injected page count as evidence */
        var borrowed = 0L; var pooled = false; var firstUp = 0L; var headFound = 0L; var inject = 0L; var firstWrite = 0L; var fullBody = 0L
        /* rewrite phases (ns / bytes): decode = gunzip of a buffered body, proc = injector/JsonFilter work on the held part, outB = bytes written for it */
        var decodeNs = 0L; var procNs = 0L; var inB = 0L; var outB = 0L
        fun us(ns: Long) = String.format(java.util.Locale.US, "%.1f", ns / 1e6)
        fun ms(t: Long) = if (t == 0L) "-" else String.format(java.util.Locale.US, "%.1f", (t - t0) / 1e6)
        fun log(host: String, path: String, mode: String) {
            TtfbLog.i("TTFB " + host + logPath(path).take(40) + " mode=" + mode + " pooled=" + pooled + " borrow=" + ms(borrowed) +
                "ms firstUp=" + ms(firstUp) + " headFound=" + ms(headFound) + " inject=" + ms(inject) + " firstWrite=" + ms(firstWrite) +
                " fullBody=" + ms(fullBody) + " total=" + ms(System.nanoTime()) +
                " dec=" + us(decodeNs) + " proc=" + us(procNs) + " inB=" + inB + " outB=" + outB)
        }
    }

    /** Remembers the raw bytes read from the origin (up to [cap]+1) so a decode failure can still hand the original body to the buffered path. */
    private class TeeIn(val inp: java.io.InputStream, val cap: Int) : java.io.InputStream() {
        var buf = java.io.ByteArrayOutputStream(64 * 1024)
        var srcError: Exception? = null
        private var recording = true
        /** Once the first byte went to the client a fallback is impossible: stop remembering and give the (up to MAX_REWRITE) copy back to the GC. */
        fun release() { recording = false; buf = java.io.ByteArrayOutputStream(16) }
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val room = if (recording) cap + 1 - buf.size() else 0
            val want = if (room > 0) minOf(len, room) else len
            val r = try { inp.read(b, off, want) } catch (e: Exception) { srcError = e; throw e }
            if (r > 0 && room > 0) buf.write(b, off, r)
            return r
        }
    }

    /** [done] true: the answer was fully written to the client. Otherwise [raw] is the origin body read so far in the shape readUpTo(src, MAX_REWRITE) gives. */
    private class StreamRes(val done: Boolean, val raw: ByteArray?, val partial: Boolean = false)

    private fun findHeadClose(b: ByteArray, from: Int, n: Int): Int {
        var i = maxOf(0, from)
        while (i + 6 <= n) {
            if (b[i] == '<'.code.toByte() && b[i + 1] == '/'.code.toByte() &&
                (b[i + 2].toInt() or 0x20) == 'h'.code && (b[i + 3].toInt() or 0x20) == 'e'.code &&
                (b[i + 4].toInt() or 0x20) == 'a'.code && (b[i + 5].toInt() or 0x20) == 'd'.code) return i
            i++
        }
        return -1
    }

    private fun writeChunk(out: OutputStream, d: ByteArray, off: Int = 0, len: Int = d.size) {
        if (len <= 0) return
        out.write((Integer.toHexString(len) + "\r\n").toByteArray(StandardCharsets.US_ASCII)); out.write(d, off, len); out.write(CRLF)
    }

    /**
     * Gunzips (if needed) the origin body as it arrives until the real </head>; then writes status, headers (chunked) and the page up to
     * </head> plus the injected payload at once, and finally the rest (rewritten for the embedded JSON) when it has been read. The bytes
     * the client gets are identical to the buffered result. Anything unusual before the first client write (no </head>, embedded JSON in
     * the head, invalid UTF-8, decode error) returns [StreamRes.raw] and the caller takes the buffered path.
     */
    private fun streamHtml(src: java.io.InputStream, enc: String, statusLine: String, respHeaders: List<String>, host: String,
                           injector: HtmlProcessor, exemptShow: Boolean, ctype: String, clientOut: OutputStream,
                           onWrite: () -> Unit, tm: Tm, contentLen: Long?, hold: BodyHold, close: Boolean = false): StreamRes {
        /* the head phase holds a raw copy and a decoded buffer (each up to HEAD_SCAN_CAP): charge them before reading; no budget: stream the page untouched */
        if (!hold.takeOrAlone(HEAD_RESERVE)) return StreamRes(false, ByteArray(0), partial = true)
        var gave = false
        val release = { if (!gave) { gave = true; hold.give(HEAD_RESERVE) } }
        try { return streamHtmlInner(src, enc, statusLine, respHeaders, host, injector, exemptShow, ctype, clientOut, onWrite, tm, contentLen, hold, release, close) }
        finally { release() }
    }

    private fun streamHtmlInner(src: java.io.InputStream, enc: String, statusLine: String, respHeaders: List<String>, host: String,
                           injector: HtmlProcessor, exemptShow: Boolean, ctype: String, clientOut: OutputStream,
                           onWrite: () -> Unit, tm: Tm, contentLen: Long?, hold: BodyHold, release: () -> Unit, close: Boolean = false): StreamRes {
        val tee = TeeIn(src, HEAD_SCAN_CAP)
        fun fallback(): StreamRes {
            val have = tee.buf.toByteArray()
            if (have.size > rewriteCapHtml()) return StreamRes(false, have)
            /* the rest of the body is read next: charge it first (a flow that is alone always gets it) */
            release()   /* the head phase is over: its reserve must not be held while waiting for the body charge (flows holding reserves would starve each other) */
            val est = minOf(rewriteCapHtml().toLong(), maxOf(have.size.toLong(), contentLen ?: (1L shl 20)))
            if (!hold.takeOrAlone(est)) return StreamRes(false, have, partial = true)
            var charged = est
            val stopped = BooleanArray(1)   /* growth beyond the reserve is charged, not forced: no room = what was read goes out, the rest is streamed untouched */
            val got = readUpToWith(have, src, rewriteCapHtml(), contentLen, { cap -> if (cap <= charged) true else if (hold.growOrAlone(cap - charged)) { charged = cap.toLong(); true } else false }, stopped)
            return StreamRes(false, got, partial = stopped[0])
        }
        val dec: java.io.InputStream = try { if (enc == "gzip") MultiMemberGzipIn(tee, MAX_BODY) else tee }
            catch (e: Exception) { tee.srcError?.let { throw it }; return fallback() }
        var buf = ByteArray(128 * 1024); var n = 0
        val tmp = ByteArray(32 * 1024)
        var scanFrom = 0
        var headEnd = -1
        try {
            while (headEnd < 0) {
                if (tee.buf.size() > HEAD_SCAN_CAP || n > HEAD_SCAN_CAP) return fallback()
                val r = dec.read(tmp)
                if (r == -1) break
                if (n + r > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, n + r))
                System.arraycopy(tmp, 0, buf, n, r); n += r
                while (headEnd < 0) {
                    val k = findHeadClose(buf, scanFrom, n)
                    if (k < 0) { scanFrom = maxOf(scanFrom, n - 5); break }
                    if (k + 7 > n) { scanFrom = k; break }
                    val text = String(buf, 0, n, Charsets.UTF_8)
                    val ci = PageInjector.headClose(text)
                    if (ci >= 0 && ci + 7 <= text.length) headEnd = text.substring(0, ci).toByteArray(Charsets.UTF_8).size
                    else scanFrom = k + 6
                }
            }
        } catch (e: Exception) {
            tee.srcError?.let { throw it }
            return fallback()
        }
        if (headEnd < 0) return fallback()
        tm.headFound = System.nanoTime()
        val prefix = buf.copyOfRange(0, headEnd)
        if (!utf8Rewritable(ctype, prefix)) return fallback()
        val prefixText = String(prefix, Charsets.UTF_8)
        if (prefixText.contains("ytInitialData") || prefixText.contains("ytInitialPlayerResponse")) return fallback()
        /* the processor is asked about a bare "</head>": what it puts before that tag is the payload, what follows in its answer is the page rewrite */
        val s0 = injector.process("</head>", host, exemptShow)
        if (!s0.endsWith("</head>")) return fallback()
        val payload = s0.substring(0, s0.length - 7)
        tm.inject = System.nanoTime()
        if (tm.topLevel) { if (payload.isNotEmpty()) com.ytfocus.app.inject.InjectEvidence.tracker.pageInjected(System.currentTimeMillis()) else tm.pageSkipped() }

        val hdrs = clientResponseHeaders(respHeaders, stripCsp = true, close = close)
        /* only a page that really carries the payload is marked: with the filter off (empty payload) the origin's cache behaviour stays */
        if (payload.isNotEmpty()) noStoreHeaders(hdrs)
        hdrs.removeAll { it.startsWith("Content-Encoding", true) }
        hdrs.add("Content-Encoding: identity"); hdrs.add("Transfer-Encoding: chunked")
        val first = prefix + payload.toByteArray(Charsets.UTF_8)
        clientOut.write(statusLine.toByteArray(StandardCharsets.ISO_8859_1)); clientOut.write(CRLF)
        for (h in hdrs) { clientOut.write(h.toByteArray(StandardCharsets.ISO_8859_1)); clientOut.write(CRLF) }
        clientOut.write(CRLF)
        onWrite()
        writeChunk(clientOut, first)
        clientOut.flush()
        tm.firstWrite = System.nanoTime()
        tee.release()
        release()

        /* the rest: buffered (the embedded JSON lives there) up to TAIL_CAP, else passed through as it comes.
           The tail is kept as fixed-size parts (no doubling copy) and every held byte is charged to TailBudget, a cap
           shared by all flows: a flow that cannot get budget (or goes over TAIL_CAP) streams the rest unrewritten,
           like any other big-skip. Only the embedded JSON (ytInitialData / ytInitialPlayerResponse) is ever rewritten,
           so every complete piece of the page before the script that carries it can go out now; from that script on,
           the rest is kept for the rewrite exactly as before. Cuts are made outside script bodies (after </script>
           or before a <script start tag). */
        class Tail {
            val parts = ArrayList<ByteArray>(); var len = 0
            fun add(b: ByteArray, off: Int, n: Int) { parts.add(b.copyOfRange(off, off + n)); len += n }
            fun dropFront(k: Int) {
                var d = k
                while (d > 0 && parts.isNotEmpty()) {
                    val p = parts[0]
                    if (p.size <= d) { parts.removeAt(0); len -= p.size; d -= p.size }
                    else { parts[0] = p.copyOfRange(d, p.size); len -= d; d = 0 }
                }
            }
            fun toByteArray(): ByteArray { val o = ByteArray(len); var p = 0; for (x in parts) { System.arraycopy(x, 0, o, p, x.size); p += x.size }; return o }
            fun clear() { parts.clear(); len = 0 }
        }
        val tail = Tail()
        var held = 0L /* bytes charged to TailBudget; always == tail.len while !pass */
        var heldForJson = false
        var headTagDone = false
        var pass = false
        /* bytes that go out leave the tail and give their budget back */
        fun dropFront(k: Int) { tail.dropFront(k); TailBudget.release(k.toLong()); held -= k }
        fun flushSafe() {
            if (heldForJson || pass) return
            if (!headTagDone) {
                if (tail.len == 0) return
                val raw0 = tail.toByteArray()
                var gt = -1; var i = 0
                while (i < raw0.size) { if (raw0[i] == '>'.code.toByte()) { gt = i; break }; i++ }
                if (gt < 0) return
                writeChunk(clientOut, raw0, 0, gt + 1); dropFront(gt + 1); headTagDone = true
            }
            if (tail.len == 0) return
            val raw = tail.toByteArray()
            val str = String(raw, 0, raw.size, Charsets.ISO_8859_1)
            val cut = flushCut(str)
            if (cut <= 0) return
            val pre = str.substring(0, cut)
            val m1 = com.ytfocus.app.inject.EmbeddedJson.firstAssignment(pre, "ytInitialData", asciiIdent = true); val m2 = com.ytfocus.app.inject.EmbeddedJson.firstAssignment(pre, "ytInitialPlayerResponse", asciiIdent = true)
            val m = if (m1 < 0) m2 else if (m2 < 0) m1 else minOf(m1, m2)
            if (m >= 0) {
                val ss = pre.lastIndexOf("<script", m, ignoreCase = true)
                val k = if (ss > 0) ss else 0
                heldForJson = true
                if (k > 0) { writeChunk(clientOut, raw, 0, k); dropFront(k); clientOut.flush() }
            } else {
                writeChunk(clientOut, raw, 0, cut); dropFront(cut); clientOut.flush()
            }
        }
        try {
            val initLen = n - headEnd
            if (initLen > 0) {
                if (TailBudget.tryAcquire(initLen.toLong())) { held += initLen; tail.add(buf, headEnd, initLen) }
                else { ProxyLog.w("big-skip: " + host + " tail budget exhausted, streamed unrewritten"); if (tm.topLevel) tm.pageSkipped(); pass = true; writeChunk(clientOut, buf, headEnd, initLen) }
            }
            buf = ByteArray(0)
            flushSafe()
            while (true) {
                val r = dec.read(tmp)
                if (r == -1) break
                if (pass) { writeChunk(clientOut, tmp, 0, r); continue }
                val over = tail.len + r > TAIL_CAP
                if (over || !TailBudget.tryAcquire(r.toLong())) {
                    ProxyLog.w("big-skip: " + host + (if (over) " tail over " + TAIL_CAP + " bytes" else " tail budget exhausted") + ", streamed unrewritten")
                    for (x in tail.parts) writeChunk(clientOut, x, 0, x.size)
                    tail.clear(); TailBudget.release(held); held = 0; pass = true
                    if (tm.topLevel) tm.pageSkipped()   /* tm is a parameter of streamHtmlInner: in scope */
                    writeChunk(clientOut, tmp, 0, r)
                    continue
                }
                held += r
                tail.add(tmp, 0, r)
                /* a chunk without a tag boundary cannot move a cut point: skip the scan (it copies the whole held tail) */
                var hasTag = false
                for (q in 0 until r) { val c = tmp[q]; if (c == '<'.code.toByte() || c == '>'.code.toByte()) { hasTag = true; break } }
                if (hasTag) flushSafe()
            }
            while (src.read(tmp) != -1) { /* drain the framing so the origin socket can be reused */ }
            tm.fullBody = System.nanoTime()
            if (!pass && !hold.enterGate(force = tm.topLevel)) {
                /* more than RewriteGate.LIMIT rewrites are running at once: this tail goes out as it is (no copies, no parse) */
                ProxyLog.w("big-skip: " + host + " rewrite gate full, tail streamed unrewritten")
                if (tm.topLevel) com.ytfocus.app.inject.InjectEvidence.tracker.pageSkipped()
                for (x in tail.parts) writeChunk(clientOut, x, 0, x.size)
                tail.clear(); TailBudget.release(held); held = 0; pass = true
            } else if (!pass) {
                TailBudget.force(tail.len.toLong()); held += tail.len   /* toByteArray() makes a second copy */
                val tb = tail.toByteArray()
                val pt0 = System.nanoTime()
                val outBytes = if (headTagDone) {
                    /* the real </head> tag already went out; what is left goes through the processor behind the stand-in tag */
                    if (utf8Rewritable(ctype, tb)) {
                        val res = injector.process("</head>" + String(tb, Charsets.UTF_8), host, exemptShow)
                        if (res.startsWith(s0)) res.substring(s0.length).toByteArray(Charsets.UTF_8) else tb
                    } else tb
                } else if (utf8Rewritable(ctype, tb)) {
                    /* tb starts with the page's real </head ...> tag: it is kept as is and only what follows goes through the processor (behind the stand-in tag) */
                    val tt = String(tb, Charsets.UTF_8)
                    val gt = tt.indexOf('>')
                    if (gt < 0) tb else {
                        val res = injector.process("</head>" + tt.substring(gt + 1), host, exemptShow)
                        if (res.startsWith(s0)) (tt.substring(0, gt + 1) + res.substring(s0.length)).toByteArray(Charsets.UTF_8) else tb
                    }
                } else tb
                tm.procNs = System.nanoTime() - pt0; tm.inB = tb.size.toLong(); tm.outB = outBytes.size.toLong()
                hold.leaveGate()
                writeChunk(clientOut, outBytes)
            }
        } finally { TailBudget.release(held); hold.leaveGate() }
        clientOut.write("0\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
        clientOut.flush()
        return StreamRes(true, null)
    }

    /** Nothing of the failed response has reached the client (bodies are buffered), so a clean 502 page can still be sent. */
    /** Malformed request (unframeable body, oversized head): answer 400 and close; nothing was sent to the origin. */
    private fun tooLarge(out: OutputStream): Boolean {
        try { out.write("HTTP/1.1 413 Payload Too Large\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)); out.flush() } catch (_: Exception) {}
        return false
    }
    private fun badRequest(out: OutputStream): Boolean {
        try { out.write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)); out.flush() } catch (_: Exception) {}
        return false
    }

    /** [head]: the request was a HEAD, so the page goes out as headers only (its Content-Length still describes the GET). */
    private fun badGateway(out: OutputStream, head: Boolean = false): Boolean {
        val body = "<!doctype html><meta charset=utf-8><title>YouTube unreachable</title><p>YTFocus could not get a valid answer from YouTube. Reload the page to try again.</p>"
            .toByteArray(StandardCharsets.UTF_8)
        try {
            out.write(("HTTP/1.1 502 Bad Gateway\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray(StandardCharsets.US_ASCII))
            if (!head) out.write(body)
            out.flush()
        } catch (_: Exception) {}
        return false
    }

    /**
     * Relay one request from [clientIn] to the origin for [host], answer on [clientOut].
     * @return true to keep serving this client connection (keep-alive), false to close it.
     */
    fun relay(clientIn: BufferedInputStream, clientOut: OutputStream, host: String, pool: OriginPool, injector: HtmlProcessor, limits: Limits = Limits(), setReadTimeout: (Int?) -> Unit = {}): Boolean {
        val reqHold = BodyHold()   /* what the buffered request body costs: given back however this relay ends */
        var lowered = false
        val setRt = { v: Int? -> if (v != null) lowered = true; setReadTimeout(v) }
        try { return relayImpl(clientIn, clientOut, host, pool, injector, reqHold, limits, setRt) } finally { reqHold.all(); if (lowered) setReadTimeout(null) }   /* null = back to the session's idle timeout */
    }

    private fun relayImpl(
        clientIn: BufferedInputStream,
        clientOut: OutputStream,
        host: String,
        pool: OriginPool,
        injector: HtmlProcessor,
        reqHold: BodyHold,
        limits: Limits,
        setReadTimeout: (Int?) -> Unit
    ): Boolean {
        val headDl = Deadline(limits.headMs)   /* the request line and headers: HEAD_TOTAL_MS from the first byte */
        val bodyDl = Deadline(limits.bodyMs)
        val reqLine = try { readAsciiLine(clientIn, headDl) } catch (e: EOFException) { return false } catch (e: java.net.SocketTimeoutException) { return false } catch (e: BadRequest) { return badRequest(clientOut) }
        if (reqLine.isBlank()) return false
        /* Only HTTP/1.x requests are relayed. Anything else (an HTTP/2 preface from a client that ignored our ALPN answer, garbage) is refused here and never sent to the origin. */
        if (!REQUEST_LINE.matches(reqLine)) {
            try { clientOut.write("HTTP/1.1 400 Bad Request\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)); clientOut.flush() } catch (_: Exception) {}
            return false
        }
        /* the target is bytes 0x21-0x7e only (RFC 9112 3.2): NUL, controls, DEL and 8-bit bytes are never sent on to the origin */
        if (!reqLine.substringAfter(' ').substringBefore(' ').all { it.code in 0x21..0x7e }) return badRequest(clientOut)
        val method = reqLine.substringBefore(' ')
        val reqHeaders = try { readHeaders(clientIn, dl = headDl) } catch (e: EOFException) { return false } catch (e: BadRequest) { return badRequest(clientOut) } catch (e: java.io.IOException) { return false }   /* client left mid-head: nothing to answer, nothing sent to the origin */
        /* every header line is "token: value" (RFC 9110 5.1, no space before the colon): anything else may be read by the origin as framing the relay did not see (desync), so it is refused here */
        for (h in reqHeaders) { val c = h.indexOf(':'); if (c <= 0 || !h.substring(0, c).all { ch -> ch.code < 128 && (ch.isLetterOrDigit() || ch in "!#$%&'*+-.^_`|~") }) return badRequest(clientOut) }
        if (!reqHeaders.all { validRequestHeaderLine(it) }) return badRequest(clientOut)   /* before anything reads or forwards a header */
        val clientKeepAlive = clientWantsKeepAlive(reqHeaders)
        /* a CONNECT inside the tunnel would ask us to open a nested one: refused like an Upgrade, never sent to the origin */
        if (isUpgrade(reqHeaders) || method.equals("CONNECT", true)) {
            clientOut.write(NOT_IMPLEMENTED); clientOut.flush()
            return false
        }
        /* only "chunked" is understood: any other transfer coding (gzip, identity, "chunked, gzip", "xchunked") cannot be re-framed safely */
        val teTokens = requestTransferCodings(reqHeaders)
        if (requestTransferCodingUnsupported(teTokens)) {   /* exactly one "chunked", on one line or several */
            clientOut.write(NOT_IMPLEMENTED); clientOut.flush()
            return false
        }
        /* a client that sent Expect: 100-continue waits for this before it sends the body */
        if (header(reqHeaders, "expect")?.contains("100-continue", true) == true) {
            clientOut.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)); clientOut.flush()
        }
        val reqChunked = teTokens != null
        /* the same Content-Length rules as readRequestBody, applied BEFORE the streaming decision: two lines that disagree, a sign or a non-digit are refused here too */
        val reqLen = if (reqChunked) -1L else try { requestContentLength(reqHeaders) } catch (e: BadRequest) { return badRequest(clientOut) }
        /* a body that is not small and finds no room in the shared budget goes up as it comes (not replayable, like a big upload) instead of a 413: the caller asked for something legitimate, the proxy is only busy */
        val streamReq = reqLen > STREAM_REQ_MIN || (reqLen > SMALL_BODY && !BodyBudget.fits(reqLen))
        /* a streamed upload has no total time (it may be legitimately long) but never waits more than uploadIdleMs for the next byte */
        if (streamReq) setReadTimeout(limits.uploadIdleMs.toInt())
        val chunkSpill = arrayOfNulls<ChunkSpill>(1)   /* a chunked body that finds no room is sent on as it comes, like a big Content-Length upload */
        val reqBody = if (streamReq) ByteArray(0) else try { readRequestBody(reqHeaders, clientIn, reqHold, bodyDl, chunkSpill) } catch (e: EOFException) { return false } catch (e: BodyTooLarge) { return tooLarge(clientOut) } catch (e: BadRequest) { return badRequest(clientOut) } catch (e: java.io.IOException) { return false }   /* client left mid-body */
        val spilled = chunkSpill[0]
        if (spilled != null) setReadTimeout(limits.uploadIdleMs.toInt())

        /* the page script audited the downloaded filter list (how many of its selectors matched nothing): answered here, never upstream */
        if (reqLine.substringAfter(' ').startsWith("/__ytf_selaudit")) {
            if (com.ytfocus.app.inject.InjectEvidence.canaryAccepted(method, header(reqHeaders, "referer"), FilterConfig::isTarget)) {
                val q = reqLine.substringAfter('?', "")
                val total = q.substringAfter("t=", "").substringBefore('&').toIntOrNull()
                val page = q.substringAfter("pg=", "").substringBefore('&')
                val mask = q.substringAfter("m=", "").substringBefore('&')
                val bytes = try { if (mask.isEmpty()) ByteArray(0) else java.util.Base64.getDecoder().decode(mask) } catch (_: IllegalArgumentException) { null }
                if (total != null && bytes != null && bytes.size <= 2_000) {
                    val now = System.currentTimeMillis()
                    com.ytfocus.app.inject.SelectorHealth.FilterListAudit.report(page, total, bytes, now)
                    com.ytfocus.app.inject.InjectEvidence.tracker.selectorAudit(
                        com.ytfocus.app.inject.SelectorHealth.FilterListAudit.staleNow(now),
                        com.ytfocus.app.inject.SelectorHealth.FilterListAudit.baseline(page), now
                    )
                }
            }
            val keepAfterAudit = clientKeepAlive && !streamReq && spilled == null
            clientOut.write("HTTP/1.1 204 No Content\r\nConnection: ${if (keepAfterAudit) "keep-alive" else "close"}\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)); clientOut.flush()
            return keepAfterAudit
        }
        /* the page script reports what each selector group matched (a group at 0 is a YouTube rename): answered here, never sent upstream */
        if (reqLine.substringAfter(' ').startsWith("/__ytf_health")) {
            if (com.ytfocus.app.inject.InjectEvidence.canaryAccepted(method, header(reqHeaders, "referer"), FilterConfig::isTarget)) {
                val rep = com.ytfocus.app.inject.SelectorHealth.parse(reqLine.substringAfter(' '))
                if (rep != null) {
                    val now = System.currentTimeMillis()
                    com.ytfocus.app.inject.InjectEvidence.tracker.healthReported(rep.group, rep.primary, rep.chosen, now)
                    if (reqBody.isNotEmpty()) com.ytfocus.app.inject.SelectorHealth.record(rep, reqBody, now)   /* the sample, when the page sent one */
                }
            }
            val keepAfterHealth = clientKeepAlive && !streamReq && spilled == null
            clientOut.write("HTTP/1.1 204 No Content\r\nConnection: ${if (keepAfterHealth) "keep-alive" else "close"}\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)); clientOut.flush()
            return keepAfterHealth
        }
        /* the page script reports that its selectors matched nothing (YouTube markup changed): answered here, never sent upstream */
        if (reqLine.substringAfter(' ').startsWith("/__ytf_canary")) {
            if (com.ytfocus.app.inject.InjectEvidence.canaryAccepted(method, header(reqHeaders, "referer"), FilterConfig::isTarget))
                if (reqLine.contains("ok=1")) com.ytfocus.app.inject.InjectEvidence.tracker.canaryCleared()
                else com.ytfocus.app.inject.InjectEvidence.tracker.canaryFired(System.currentTimeMillis())
            /* a streamed (over STREAM_REQ_MIN) or spilled (chunked, out of budget) body was not read to its end: the connection cannot carry another request, or the rest of the body would be parsed as one */
            val keepAfter = clientKeepAlive && !streamReq && spilled == null
            clientOut.write("HTTP/1.1 204 No Content\r\nConnection: ${if (keepAfter) "keep-alive" else "close"}\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)); clientOut.flush()
            return keepAfter
        }
        /* A request that may already have been processed by the origin (POST with a body, ...) is never
           replayed: only a stale pooled socket that failed before any response byte is retried. */
        val replayable = method == "GET" || method == "HEAD" || method == "OPTIONS"
        var attempt = 0
        var freeRetry = true
        while (true) {
            attempt++
            var sock: SSLSocket? = null
            var srvGuard: StallGuardOut? = null   /* the request write to the origin; removed from Watch in the finally */
            var pooled = false
            var responseStarted = false
            var clientWritten = false
            var bodyStarted = false   /* streamed request body: once the first byte left the client the attempt cannot be replayed */
            var clientGone = false
            val tm = Tm()
            tm.topLevel = com.ytfocus.app.inject.InjectEvidence.countsAsPage(header(reqHeaders, "sec-fetch-dest"))
            tm.skipEligible = com.ytfocus.app.inject.InjectEvidence.skipCountsAsPage(header(reqHeaders, "sec-fetch-dest"))
            val hold = BodyHold()
            try {
                val b = pool.borrow(host, 443, fresh = attempt > 1)   /* a retry never takes another pooled socket: it may be just as stale */
                tm.borrowed = System.nanoTime()
                sock = b.first
                pooled = b.second
                tm.pooled = pooled
                val srvIn = BufferedInputStream(sock.inputStream)
                /* the request head and a small buffered body go to the origin through the same stall guard as the streamed body below: an origin that stopped reading would block this write for ever (a Socket write has no timeout) */
                val srvGuardNow = StallGuardOut(sock.outputStream, limits.uploadIdleMs) { try { sock?.let { pool.raw(it)?.close() } } catch (_: Exception) {}; try { sock?.close() } catch (_: Exception) {} }
                srvGuard = srvGuardNow; Watch.add(srvGuardNow)
                val srvOut: java.io.OutputStream = srvGuardNow

                srvOut.write(reqLine.toByteArray(StandardCharsets.ISO_8859_1)); srvOut.write(CRLF)
                /* RFC 9110 13.1: validators are dropped only on a safe method, where revalidation is a plain GET (an If-Match / If-Unmodified-Since on a POST guards a state change and goes through).
                   If-Range is the guard of Range (13.1.5): when it goes, Range goes with it, so the origin answers 200 with the whole file instead of a 206 spliced from a changed one. */
                val dropCond = rewritableKind(reqLine, reqHeaders) && (method.equals("GET", true) || method.equals("HEAD", true))
                val dropRange = dropCond && reqHeaders.any { it.substringBefore(':').trim().equals("if-range", true) }
                /* RFC 9110 7.6.1: Connection names the hop-by-hop fields; they are dropped with it.
                   Runs only at forwarding time: isUpgrade and clientKeepAlive read the raw list above. */
                val connTokens = connectionTokens(reqHeaders)
                for (h in reqHeaders) {
                    val name = h.substringBefore(':')
                    if (name.lowercase() in SKIP_REQ) continue
                    if (name.lowercase() in connTokens) continue
                    if (dropCond && name.lowercase() in CONDITIONAL_REQ) continue
                    if (dropRange && name.lowercase() == "range") continue
                    srvOut.write(h.toByteArray(StandardCharsets.ISO_8859_1)); srvOut.write(CRLF)
                }
                srvOut.write(("Accept-Encoding: " + upstreamAcceptEncoding(reqLine, reqHeaders)).toByteArray()); srvOut.write(CRLF)
                srvOut.write("Connection: keep-alive".toByteArray()); srvOut.write(CRLF)
                if (spilled != null) {
                    srvOut.write("Transfer-Encoding: chunked".toByteArray()); srvOut.write(CRLF)
                } else if (streamReq) {
                    srvOut.write("Content-Length: $reqLen".toByteArray()); srvOut.write(CRLF)
                } else if (reqBody.isNotEmpty() || method != "GET" && method != "HEAD" && method != "OPTIONS" && method != "DELETE") {
                    srvOut.write("Content-Length: ${reqBody.size}".toByteArray()); srvOut.write(CRLF)   /* an empty POST/PUT body is still framed: "Content-Length: 0" */
                }
                srvOut.write(CRLF)
                if (spilled != null) {
                    if (reqBody.isNotEmpty()) { srvOut.write((Integer.toHexString(reqBody.size) + "\r\n").toByteArray(StandardCharsets.US_ASCII)); srvOut.write(reqBody); srvOut.write(CRLF) }
                } else if (reqBody.isNotEmpty()) srvOut.write(reqBody)
                if (spilled != null) {
                    bodyStarted = true
                    val upGuard = StallGuardOut(srvOut, limits.uploadIdleMs) { try { sock?.let { pool.raw(it)?.close() } } catch (_: Exception) {}; try { sock?.close() } catch (_: Exception) {} }
                    Watch.add(upGuard)
                    var left = spilled.leftInChunk
                    val cb = ByteArray(32 * 1024)
                    try {
                        while (true) {
                            if (left == 0L) {
                                val size = chunkSize(readAsciiLine(clientIn, strictCr = true))
                                if (size < 0) throw java.io.IOException("chunk size out of range")
                                if (size == 0L) { readHeaders(clientIn); break }   /* no total time for an upload; the read timeout (uploadIdleMs) bounds each wait */
                                left = size
                            }
                            val r = clientIn.read(cb, 0, minOf(cb.size.toLong(), left).toInt())
                            if (r == -1) { clientGone = true; throw EOFException() }
                            upGuard.write((Integer.toHexString(r) + "\r\n").toByteArray(StandardCharsets.US_ASCII)); upGuard.write(cb, 0, r); upGuard.write(CRLF)
                            left -= r
                            if (left == 0L) endOfChunk(clientIn)
                        }
                        upGuard.write("0\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                    } finally { Watch.remove(upGuard) }
                }
                if (streamReq) {
                    bodyStarted = true
                    /* a write to an origin that stopped reading blocks for ever (no write timeout): the watchdog closes the origin socket */
                    val upGuard = StallGuardOut(srvOut, limits.uploadIdleMs) { try { sock?.let { pool.raw(it)?.close() } } catch (_: Exception) {}; try { sock?.close() } catch (_: Exception) {} }
                    Watch.add(upGuard)
                    var left = reqLen
                    val cb = ByteArray(32 * 1024)
                    try {
                        while (left > 0) {
                            val r = clientIn.read(cb, 0, minOf(cb.size.toLong(), left).toInt())
                            if (r == -1) { clientGone = true; throw EOFException() }
                            upGuard.write(cb, 0, r); left -= r
                        }
                    } finally { Watch.remove(upGuard) }
                }
                srvOut.flush()

                /* status line, skipping 1xx */
                /* the origin answer head has a TOTAL time too (it starts at its first byte): one byte per read timeout must not hold this thread for ever */
                val respDl = Deadline(limits.headMs)
                var statusLine = readStatusLine(srvIn, respDl)
                tm.firstUp = System.nanoTime()
                responseStarted = true
                var interim = 0
                while (statusLine.startsWith("HTTP/1.1 1") || statusLine.startsWith("HTTP/1.0 1")) {
                    if (++interim > 8 || statusLine.startsWith("HTTP/1.1 101") || statusLine.startsWith("HTTP/1.0 101")) throw java.io.IOException("origin sent too many interim answers or switched protocols")
                    readHeaders(srvIn, MAX_RESP_HEADERS, MAX_RESP_HEAD_BYTES, respDl)
                    statusLine = readStatusLine(srvIn, respDl)
                }
                val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
                if (!statusLine.startsWith("HTTP/1.") || statusCode !in 100..599) throw java.io.IOException("origin sent a bad status line")
                val respHeaders = readHeaders(srvIn, MAX_RESP_HEADERS, MAX_RESP_HEAD_BYTES, respDl)
                /* the client is answered in HTTP/1.1 framing (Content-Length or chunked): an HTTP/1.0 origin's version is not echoed */
                val origin10 = statusLine.startsWith("HTTP/1.0")
                if (origin10) statusLine = "HTTP/1.1" + statusLine.substring(8)
                val partial = statusCode == 206   /* a byte range of a page or JSON is not a document: never rewritten, Content-Range stays true */

                val fr = responseFraming(method, statusCode, respHeaders, origin10)
                val noBody = fr.noBody
                /* every Transfer-Encoding line, split at commas; chunked only when the LAST coding is exactly "chunked" ("xchunked" is not, a second line counts) */
                val isChunked = fr.chunked
                /* only a single "chunked" is understood: "gzip, chunked" would be de-chunked but stay compressed with no Content-Encoding, and a list not ending in chunked is read to close (RFC 9112 6.3), not by Content-Length */
                val contentLen = fr.contentLen   /* Transfer-Encoding wins over Content-Length (RFC 9112 6.3) */
                val ctype = header(respHeaders, "content-type") ?: ""
                val isHtml = ctype.contains("text/html", true) && !partial
                val isJson = ctype.contains("application/json", true) && !partial
                val originClose = fr.close

                if (contentLen != null && contentLen < 0) throw java.io.IOException("negative Content-Length")
                /* Show-only topics are skipped on channel pages (own path or Referer) unless the user turned them on there */
                val cfg = FilterConfig.current   /* one read per response: both decisions below see the same settings even if they change meanwhile */
                val exemptShow = (!cfg.showOnChannels &&
                    JsonFilter.isChannelContext(reqLine.substringAfter(' ').substringBefore(' '), pathOf(header(reqHeaders, "referer")),
                        if (reqBody.isNotEmpty() && reqBody.size < 65536) String(reqBody, Charsets.UTF_8) else "")) ||
                    /* Library / History / playlists: the user's own content, by page path or by the browse request's id */
                    JsonFilter.isLibraryContext(reqLine.substringAfter(' ').substringBefore(' '), pathOf(header(reqHeaders, "referer")),
                        if (reqBody.isNotEmpty() && reqBody.size < 65536) String(reqBody, Charsets.UTF_8) else "")
                val wantsJson = isJson && cfg.needsJsonFilter() &&
                    com.ytfocus.app.inject.JsonFilter.isApiPath(reqLine.substringAfter(' ').substringBefore(' '))
                var originAlive = !originClose
                /* A top-level navigation whose answer carries no Content-Type at all: the browser sniffs the body and renders it as a
                   page, so it is a page for the filter too. It is held like an HTML page and only rewritten when the body really starts
                   like HTML; otherwise it is counted and logged rather than passing through silently. */
                val sniffPage = ctype.isBlank() && tm.topLevel && !partial && !noBody
                /* A top-level answer typed as plain text or XML rather than HTML: the browser still renders HTML from it
                   (text/plain shows the source, xhtml+xml parses it as XML), and the filter cannot splice its payload into
                   either without corrupting it. Held only so the body can be sniffed; when it starts like HTML it is
                   counted and logged instead of passing silently. Download types (octet-stream, pdf, images, archives) are
                   not pages and are never held: they stream through untouched. */
                val textishPage = tm.topLevel && !partial && !noBody && !isHtml && !isJson && isTextishNonHtml(ctype)
                val candidate = (wantsJson || isHtml || sniffPage || textishPage) && !noBody
                /* the answers that are a document the user sees: an HTML page, a page with no Content-Type that sniffs as
                   HTML, and a page typed as text/plain or XML. Every place that gives up on rewriting one of these counts
                   it as a skipped PAGE, never as a skipped response: the number on the Status line is about what the user
                   looked at unfiltered, and a navigation carries Sec-Fetch-Dest: document, which is what pageSkipped needs. */
                val documentLike = isHtml || sniffPage || textishPage
                val chunkedIn = if (isChunked && !noBody) ChunkedIn(srvIn) { originAlive = false } else null   /* a trailer cut short leaves bytes on the socket: not for the pool */
                val src0: java.io.InputStream? = when {
                    noBody -> null
                    isChunked -> chunkedIn!!
                    contentLen != null -> LimitedIn(srvIn, contentLen)
                    else -> { originAlive = false; srvIn }   /* a timeout is an error: a stalled origin must not look like a complete page */
                }
                /* a body held for rewriting (HTML page, youtubei JSON) has a total time too: BODY_TOTAL_MS, not one read timeout per byte; every other streamed body (subresources, chunked and close-delimited streams, SSE) gets STREAM_TOTAL_MS the same way, so a byte inside each per-read timeout cannot hold one of MAX_MITM_SESSIONS sessions for ever */
                val src: java.io.InputStream? = if (src0 == null) null else if (candidate || (isJson && com.ytfocus.app.inject.JsonFilter.isApiPath(reqLine.substringAfter(' ').substringBefore(' ')))) DeadlineIn(src0, Deadline(limits.bodyMs)) else DeadlineIn(src0, Deadline(limits.streamMs))
                val rewriteCap: Int = if (isJson) rewriteCapJson() else rewriteCapHtml()   /* JSON: 4 MiB (its tree is not charged to the budget), HTML: 6 MiB (MAX_REWRITE) */
                /* buffer up to rewriteCap; a bigger body is streamed so heap use stays flat whatever the origin sends */
                /* only what may be rewritten is held back; length- or chunk-framed subresources (scripts, css, images) stream through as they arrive */
                /* a held body is buffered (so a failure can still be answered with a clean 502) only while BodyBudget has room for it */
                val bufferOk = src != null && (contentLen == null || contentLen <= rewriteCap) && (candidate || (isJson && com.ytfocus.app.inject.JsonFilter.isApiPath(reqLine.substringAfter(' ').substringBefore(' '))) || (contentLen == null && !isChunked && !ctype.contains("text/event-stream", true)))   /* a close-delimited event stream never "ends": it is forwarded as it arrives, not held until the origin hangs up */
                /* an HTML page is answered as soon as its head is through (streamHtml); anything it cannot handle comes back as raw bytes */
                val enc0 = header(respHeaders, "content-encoding")?.trim()?.lowercase().orEmpty()
                var preRead: ByteArray? = null
                var partialStream = false   /* no budget for the head phase / the rest of the body: what was read is sent, the remainder streamed untouched */
                if (STREAM_HTML && isHtml && !wantsJson && !noBody && src != null && bufferOk && reqLine.endsWith("HTTP/1.1") &&
                    (enc0.isEmpty() || enc0 == "identity" || enc0 == "gzip")) {
                    val sr = streamHtml(src, enc0, statusLine, respHeaders, host, injector, exemptShow, ctype, clientOut, { clientWritten = true }, tm, contentLen, hold, !clientKeepAlive)
                    if (sr.done) {
                        tm.log(host, reqLine.substringAfter(' ').substringBefore(' '), "stream")
                        if (mayPool(originAlive, chunkedIn?.eofAtEnd == true, srvIn.available())) pool.giveBack(host, sock) else { try { sock.close() } catch (_: Exception) {} }
                        return clientKeepAlive
                    }
                    preRead = sr.raw
                    partialStream = sr.partial
                }
                /* whatever is held for rewriting is charged to BodyBudget (shared by all flows); no budget left: this body is streamed unrewritten */
                val reserve = minOf(rewriteCap.toLong(), maxOf(64L * 1024, contentLen ?: (1L shl 20)))
                val bufferIt = bufferOk && !partialStream && (preRead != null || hold.takeOrAlone(reserve))
                var charged0 = reserve
                val grewStopped = BooleanArray(1)   /* a refused growth step: what was read is sent, the rest is streamed untouched */
                var shortBody = false
                val head: ByteArray = preRead ?: if (src == null) ByteArray(0) else if (bufferIt) try {
                    readUpToWith(ByteArray(0), src, rewriteCap, contentLen, { cap -> if (cap <= charged0) true else if (hold.growOrAlone(cap - charged0)) { charged0 = cap.toLong(); true } else false }, grewStopped)
                } catch (e: java.io.EOFException) {
                    /* the origin closed before its own Content-Length: this answer is truncated. Nothing has reached the client
                       yet, and a retry would put a different exchange (the next origin's bytes, or a 500) in its place, so the
                       client connection is closed instead: it sees the truncation, never a complete-looking answer. */
                    shortBody = true; ByteArray(0)
                } else ByteArray(0)
                if (shortBody) {
                    ProxyLog.w("origin closed the body short of its Content-Length: " + host + " " + logPath(reqLine.substringAfter(' ').substringBefore(' ')) + " declared " + contentLen + " bytes")
                    /* nothing was answered, so this socket is neither reusable nor wanted: close it here. The generic paths below
                       close or pool the socket themselves, and this early return skips both, which would leave one descriptor of a
                       dead origin open per truncated answer. */
                    originAlive = false
                    try { sock?.close() } catch (_: Exception) {}
                    return false
                }
                tm.headFound = System.nanoTime(); tm.fullBody = tm.headFound
                if (src != null && (!bufferIt || grewStopped[0] || head.size > rewriteCap)) {
                    val sh = clientResponseHeaders(respHeaders, stripCsp = false, close = !clientKeepAlive)
                    /* the same counting as every other unfiltered answer: a youtubei JSON or top-level page that streams past the cap is not evidence of filtering */
                    if (wantsJson) com.ytfocus.app.inject.InjectEvidence.tracker.jsonSkipped() else if (documentLike && tm.topLevel) tm.pageSkipped()
                    if (candidate) ProxyLog.w("big-skip: " + host + " " + logPath(reqLine.substringAfter(' ').substringBefore(' ')) + (if (bufferOk) " body budget exhausted" else " over " + rewriteCap + " bytes") + ", streamed unrewritten")
                    val framing = when { contentLen != null -> "Content-Length: $contentLen"; isChunked -> "Transfer-Encoding: chunked"; else -> "Connection: close" }
                    sh.add(framing)
                    clientOut.write(statusLine.toByteArray(StandardCharsets.ISO_8859_1)); clientOut.write(CRLF)
                    for (h in sh) { clientOut.write(h.toByteArray(StandardCharsets.ISO_8859_1)); clientOut.write(CRLF) }
                    clientOut.write(CRLF)
                    clientWritten = true
                    fun emit(buf: ByteArray, n: Int) {
                        if (n <= 0) return
                        if (isChunked && contentLen == null) { clientOut.write((Integer.toHexString(n) + "\r\n").toByteArray(StandardCharsets.US_ASCII)); clientOut.write(buf, 0, n); clientOut.write(CRLF) }
                        else clientOut.write(buf, 0, n)
                    }
                    emit(head, head.size)
                    hold.all()   /* a slow stream must not keep budget the body no longer uses */
                    val tmp = ByteArray(32 * 1024)
                    while (true) { val r = src.read(tmp); if (r == -1) break; emit(tmp, r); clientOut.flush() }
                    if (isChunked && contentLen == null) clientOut.write("0\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                    clientOut.flush()
                    if (mayPool(originAlive, chunkedIn?.eofAtEnd == true, srvIn.available())) pool.giveBack(host, sock) else { try { sock.close() } catch (_: Exception) {} }
                    return clientKeepAlive && contentLen != null || clientKeepAlive && isChunked
                }
                val rawBody: ByteArray = head
                /* the sniffed page is rewritten only when its body really starts like HTML */
                val htmlBody = isHtml || (sniffPage && looksLikeHtml(rawBody))

                /* build client response */
                val outHeaders = clientResponseHeaders(respHeaders, stripCsp = isInjectableType(header(respHeaders, "content-type")), close = !clientKeepAlive)

                val encHeader = header(respHeaders, "content-encoding")
                var bodyOut: ByteArray = rawBody
                /* rewrite only what we can decode; unknown encoding (br, zstd) or corrupt gzip goes through untouched with its original Content-Encoding */
                var budgetSkip = false
                /* only a body that really is gzip has a usable ISIZE trailer: on any other body those four bytes are page text */
                val isz = if (encHeader?.trim()?.lowercase() == "gzip" && hasGzipMagic(rawBody)) gzipIsize(rawBody) else -1L
                val decodeNeed = if (encHeader?.trim()?.lowercase() == "gzip") (if (isz in 1..rewriteCap.toLong()) isz else rewriteCap.toLong()) else 0L
                /* a small body (a scroll's youtubei JSON of a few KB) holds almost no heap and is done in ~1 ms: it never queues for or is refused by the gate */
                val gateSize = if (isz in 1..rewriteCap.toLong()) isz else rawBody.size.toLong()
                val needGate = (wantsJson || htmlBody) && rawBody.isNotEmpty() && gateSize >= RewriteGate.MIN_BYTES
                val gateOk = !needGate || hold.enterGate(force = htmlBody && tm.topLevel).also { if (!it) budgetSkip = true }
                val canDecode = gateOk && (wantsJson || htmlBody) && rawBody.isNotEmpty() && hold.takeOrAlone(decodeNeed).also { if (!it) budgetSkip = true }
                val dt0 = System.nanoTime()
                var decGrown = 0L   /* decoded bytes past the first trailer's promise (multi-member or a lying isize): charged as the buffer grows; a refusal ends the decode */
                var decRefused = false
                val decoded: ByteArray? = if (canDecode) decodeForRewrite(encHeader, rawBody, { n ->
                    /* growth past the trailer's promise is charged like any take; no room (and not alone) = stop decoding, the compressed body goes through untouched (counted as skipped) */
                    if (n > decodeNeed + decGrown) { val extra = n - decodeNeed - decGrown; if (!hold.growOrAlone(extra)) { decRefused = true; throw java.io.IOException("body budget exhausted while decoding") }; decGrown += extra }
                }, rewriteCap.toLong())?.takeIf { utf8Rewritable(ctype, it) } else null
                if (decRefused) budgetSkip = true
                tm.decodeNs = System.nanoTime() - dt0
                /* decoded bytes + their String + the rewritten String + its bytes: up to 8 times the body can be alive at once (non-Latin1 text doubles each String) */
                val plain: ByteArray? = decoded?.takeIf { hold.takeOrAlone(plainCharge(wantsJson, it.size, it === rawBody)).also { ok -> if (!ok) budgetSkip = true } }
                if (canDecode) hold.give(decodeNeed + decGrown)   /* after the new charge is taken: no unaccounted window in between */
                if (plain != null) {
                    val rt0 = System.nanoTime(); tm.inB = plain.size.toLong()
                    val rewritten: String = if (wantsJson) {
                        val asText = String(plain, Charsets.UTF_8)
                        /* cheap gate: only pay for a JSON parse when the body could carry renderers */
                        if (JsonFilter.isSuggestPath(reqLine.substringAfter(' ').substringBefore(' '))) JsonFilter.processSuggest(asText) else if (asText.indexOf("Renderer") >= 0) JsonFilter.processCounted(asText, exemptShow, { com.ytfocus.app.inject.InjectEvidence.tracker.jsonSkipped() }) { com.ytfocus.app.inject.InjectEvidence.tracker.jsonFiltered() } else asText
                    } else {
                        val before = String(plain, Charsets.UTF_8)
                        injector.process(before, host, exemptShow).also { if (tm.topLevel) { if (it.length > before.length) com.ytfocus.app.inject.InjectEvidence.tracker.pageInjected(System.currentTimeMillis()) else tm.pageSkipped() } }
                    }
                    bodyOut = rewritten.toByteArray(Charsets.UTF_8)
                    tm.procNs = System.nanoTime() - rt0; tm.outB = bodyOut.size.toLong()
                    hold.leaveGate()
                    /* same rule as the stream path: mark only a page that really carries the payload (probe the processor with a bare tag) */
                    if (isHtml && !wantsJson && injector.process("</head>", host, exemptShow).let { it.endsWith("</head>") && it.length > 7 }) noStoreHeaders(outHeaders)
                    outHeaders.removeAll { it.startsWith("Content-Encoding", true) }
                    outHeaders.add("Content-Encoding: identity")
                } else if (budgetSkip) {
                    if (wantsJson) com.ytfocus.app.inject.InjectEvidence.tracker.jsonSkipped() else if (documentLike && tm.topLevel) tm.pageSkipped()
                    ProxyLog.w("big-skip: " + host + " " + logPath(reqLine.substringAfter(' ').substringBefore(' ')) + " body budget exhausted, not rewritten")
                } else if (textishPage && rawBody.isNotEmpty() && looksLikeHtml(rawBody)) {
                    /* a page the browser will render from a text/xml type: nothing the filter can safely splice into */
                    if (tm.topLevel) tm.pageSkipped()
                    ProxyLog.w("ctype-skip: " + host + " " + logPath(reqLine.substringAfter(' ').substringBefore(' ')) + " content-type=" + ctype + " but the body starts like HTML, passed through unfiltered")
                } else if (sniffPage && rawBody.isNotEmpty()) {
                    /* no Content-Type and not HTML: nothing the filter can inject into, and the browser may still render it */
                    if (tm.topLevel) tm.pageSkipped()
                    ProxyLog.w("no-ctype-skip: " + host + " " + logPath(reqLine.substringAfter(' ').substringBefore(' ')) + " no Content-Type and the body is not HTML, passed through unfiltered")
                } else if ((wantsJson || isHtml) && rawBody.isNotEmpty()) {
                    if (wantsJson) com.ytfocus.app.inject.InjectEvidence.tracker.jsonSkipped() else if (documentLike && tm.topLevel) tm.pageSkipped()
                    /* origin ignored our Accept-Encoding: gzip, identity and sent br/zstd (or the gzip is
                       corrupt): this page goes through UNFILTERED. Loud, not silent. */
                    ProxyLog.w(brSkipMessage(host, logPath(reqLine.substringAfter(' ').substringBefore(' ')), encHeader, ctype, upstreamAcceptEncoding(reqLine, reqHeaders)))
                }
                /* HEAD/204/304 carry no body: keep the origin's own Content-Length (HEAD must describe the GET) */
                if (!noBody) outHeaders.add("Content-Length: ${bodyOut.size}")
                else if (statusCode != 204 && statusCode !in 100..199 && contentLen != null) outHeaders.add("Content-Length: $contentLen")   /* no body follows: a length is only the origin's own (HEAD, 304), never an invented 0 */

                clientOut.write(statusLine.toByteArray(StandardCharsets.ISO_8859_1)); clientOut.write(CRLF)
                for (h in outHeaders) {
                    clientOut.write(h.toByteArray(StandardCharsets.ISO_8859_1)); clientOut.write(CRLF)
                }
                clientOut.write(CRLF)
                tm.inject = System.nanoTime()
                clientOut.write(bodyOut)
                clientOut.flush()
                tm.firstWrite = System.nanoTime()
                if (candidate) tm.log(host, reqLine.substringAfter(' ').substringBefore(' '), "buffered")

                val s = sock
                if (mayPool(originAlive, chunkedIn?.eofAtEnd == true, srvIn.available())) pool.giveBack(host, s) else { try { s.close() } catch (_: Exception) {} }
                return clientKeepAlive
            } catch (e: Exception) {
                try { sock?.close() } catch (_: Exception) {}
                lastFailure = e.javaClass.name + ": " + e.message + " | " + e.stackTrace.take(6).joinToString(" < ") { it.className.substringAfterLast(".") + "." + it.methodName + ":" + it.lineNumber } + " | attempt=" + attempt + " pooled=" + pooled + " responseStarted=" + responseStarted + " t=" + System.currentTimeMillis()
                if (clientGone) return false   /* the client left in the middle of its upload: nothing to answer */
                if (bodyStarted) {   /* part of the upload is gone from the client: no replay possible */
                    ProxyLog.w("relay to $host failed during a streamed upload: ${e.message}")
                    return if (clientWritten) false else badGateway(clientOut, method == "HEAD")
                }
                if (clientWritten) {   /* part of the answer is already with the client: no retry, no 502 page, just close */
                    ProxyLog.w("relay to $host failed mid-stream: ${e.message}")
                    return false
                }
                /* Replay a POST only after a literal read timeout on a READ api (see isReadOnlyApi), never log_event, comment, like,
                   subscribe, playlist edits... Any other failure (a cut connection, EOF, a provider-wrapped timeout) cannot be told
                   apart from "the origin processed the request and the connection died on the way back"; a replay would send it twice. */
                val timeoutOk = e is java.net.SocketTimeoutException && isReadOnlyApi(reqLine.substringAfter(' ').substringBefore(' '))
                if (!replayable && !(pooled && !responseStarted && timeoutOk)) {
                    ProxyLog.w("relay to $host failed, request not replayed: ${e.message}")
                    return badGateway(clientOut, method == "HEAD")
                }
                /* a stale pooled socket fails fast and cost nothing: retry once, uncounted */
                if (pooled && freeRetry) {
                    freeRetry = false
                    ProxyLog.d("relay to $host: pooled socket stale, retrying on a fresh one")
                    continue
                }
                if (attempt >= 2) {
                    ProxyLog.w("relay to $host failed twice: ${e.message}")
                    return badGateway(clientOut, method == "HEAD")
                }
                ProxyLog.d("relay to $host retrying after ${e.message}")
            } finally { hold.all(); srvGuard?.let { Watch.remove(it) } }
        }
    }
}
/** Bytes of streamed-page tails held in memory at once, over every flow of the proxy. A flow that cannot get its share streams its tail unrewritten. */
/** Largest body that may be held for rewriting on this heap. [maxMemory] is replaceable for tests. */
/** flushSafe's cut point: how much of the held tail is safe to send now. Past the last closed </script>, or up to an
    unclosed <script (its JSON may still grow); with no script at all, up to the last '<' (a tag may be split across reads). */
internal fun flushCut(s: String): Int {
    val lastOpen = s.lastIndexOf("<script", ignoreCase = true)
    val e = s.lastIndexOf("</script>", ignoreCase = true)
    val lastEnd = if (e >= 0) e + 9 else 0
    return if (lastOpen > e) lastOpen else if (lastEnd > 0) lastEnd else maxOf(0, s.lastIndexOf('<'))
}

internal object HeapCap {
    @JvmField @Volatile var maxMemory: () -> Long = { Runtime.getRuntime().maxMemory() }
    /** The smaller of [constCap] and the size at which [perByte] x size + TailBudget.LIMIT reaches 40% of [heap] (a third of it below 128 MiB); never below 0. */
    fun cap(constCap: Int, perByte: Long, heap: Long = maxMemory()): Int {
        val room = (if (heap < 128L shl 20) heap / 3 else heap / 5 * 2) - TailBudget.LIMIT
        if (room <= 0) return 0
        return minOf(constCap.toLong(), room / perByte).toInt()
    }
    internal fun resetForTest() { maxMemory = { Runtime.getRuntime().maxMemory() } }
}

internal object TailBudget {
    @JvmField @Volatile var LIMIT = 16L * 1024 * 1024
    /** What is enforced: LIMIT, but at most a sixteenth of the heap (never below 4 MiB, one tail of TAIL_CAP). LIMIT itself on a 256 MiB heap or more. HeapCap.cap still reserves the full LIMIT (the safe side). */
    internal fun limit(): Long = minOf(LIMIT, maxOf(4L * 1024 * 1024, HeapCap.maxMemory() / 16))
    private val used = java.util.concurrent.atomic.AtomicLong()
    fun tryAcquire(n: Long): Boolean { while (true) { val c = used.get(); if (c + n > limit()) return false; if (used.compareAndSet(c, c + n)) return true } }
    fun release(n: Long) { if (n > 0) used.addAndGet(-n) }
    fun force(n: Long) { if (n > 0) used.addAndGet(n) }
    fun inUse(): Long = used.get()
    internal fun resetForTest() { used.set(0); LIMIT = 16L * 1024 * 1024 }
}

/** Bytes of whole bodies (raw, decoded, rewritten) held at once to rewrite them, over every flow of the proxy. A flow that cannot get its share sends the body unrewritten. */
internal object BodyBudget {
    @JvmField @Volatile var LIMIT = 40L * 1024 * 1024
    /** What is enforced: LIMIT, but at most a fifth of the heap (never below 8 MiB). On a 256 MiB heap or more this is LIMIT; a small heap gets a smaller shared budget. A flow that is alone is still admitted, a flow refused streams its body untouched (skips counts it). */
    internal fun limit(): Long = minOf(LIMIT, maxOf(8L * 1024 * 1024, HeapCap.maxMemory() / 5))
    private val used = java.util.concurrent.atomic.AtomicLong()
    private val peak = java.util.concurrent.atomic.AtomicLong()
    private fun seen(v: Long) { while (true) { val p = peak.get(); if (v <= p || peak.compareAndSet(p, v)) return } }
    fun tryAcquire(n: Long): Boolean { if (n <= 0) return true; while (true) { val c = used.get(); if (c + n > limit()) return false; if (used.compareAndSet(c, c + n)) { seen(c + n); return true } } }
    /** [tryAcquire], or: when nobody but the caller holds anything ([mine] is the caller's own charge) the caller gets it over the limit. One compare-and-set, so two flows that start together cannot both be "alone". */
    fun tryAcquireOrAlone(n: Long, mine: Long): Boolean { if (n <= 0) return true; while (true) { val c = used.get(); if (c + n > limit() && c > mine) return false; if (used.compareAndSet(c, c + n)) { seen(c + n); return true } } }
    /** Would a caller that holds nothing get [n] now: room under limit(), or nobody else holds anything (the alone rule, as in tryAcquireOrAlone). A look, not a reservation: a race can still end in a refusal later. */
    fun fits(n: Long): Boolean = used.get() + n <= limit() || used.get() <= 0L
    fun force(n: Long) { if (n > 0) seen(used.addAndGet(n)) }
    fun release(n: Long) { if (n > 0) used.addAndGet(-n) }
    fun inUse(): Long = used.get()
    /** High-water mark of [inUse] since [resetPeak] (tests and logs). */
    fun peak(): Long = peak.get()
    fun resetPeak() { peak.set(used.get()) }
    /** Bodies that went through unrewritten because the budget stayed exhausted (tests, logs). */
    @JvmField val skips = java.util.concurrent.atomic.AtomicLong()
    internal fun resetForTest() { used.set(0); peak.set(0); LIMIT = 40L * 1024 * 1024; skips.set(0) }
}

/** What one relay attempt has charged to BodyBudget; everything is given back when the attempt ends, however it ends. */
internal class BodyHold {
    private var n = 0L
    /** Test seam: runs right before each 50 ms wait in [takeOrAlone], so a test can make room appear while the waiter waits (no sleeping thread racing the wait). */
    @JvmField internal var onWait: (() -> Unit)? = null
    fun take(x: Long): Boolean { if (!BodyBudget.tryAcquire(x)) return false; n += maxOf(0L, x); return true }
    /** Wait up to 3 x 50 ms for room; a flow that is the only holder always gets what it asks (a lone big page is never bypassed). Counts a skip when it gives up. */
    fun takeOrAlone(x: Long): Boolean {
        if (x <= 0) return true
        for (i in 0..2) {
            if (BodyBudget.tryAcquireOrAlone(x, n)) { n += x; return true }
            if (i < 2) { onWait?.invoke(); try { Thread.sleep(50) } catch (_: InterruptedException) {} }
        }
        BodyBudget.skips.incrementAndGet()
        return false
    }
    /** Growth of a buffer that is already being filled: charged like any take; only a flow that is alone may exceed the budget. No waiting: a refusal means stop buffering. */
    fun growOrAlone(x: Long): Boolean {
        if (x <= 0) return true
        if (BodyBudget.tryAcquireOrAlone(x, n)) { n += x; return true }
        BodyBudget.skips.incrementAndGet(); return false
    }
    fun force(x: Long) { if (x > 0) { BodyBudget.force(x); n += x } }
    fun give(x: Long) { if (x > 0) { BodyBudget.release(x); n -= x } }
    private var gated = false
    /** One of RewriteGate.LIMIT places to rewrite at once; false when they are all taken (the caller then sends the body unrewritten, no waiting). Idempotent. */
    fun enterGate(force: Boolean = false): Boolean { if (gated) return true; if (!RewriteGate.tryEnter(force)) return false; gated = true; return true }
    fun leaveGate() { if (gated) { gated = false; RewriteGate.leave() } }
    fun all() { BodyBudget.release(n); n = 0; leaveGate() }
}

/** How many bodies the whole proxy rewrites at once (tail rewrite of a streamed page, buffered JSON/HTML). The rewrite makes several copies and a JSON tree
 *  that no budget counts, so the rest of the flows send their body as it is instead of waiting: bounded heap beats a rewrite that OOM-kills the proxy. */
internal object RewriteGate {
    @JvmField @Volatile var LIMIT = 6
    /** Bodies smaller than this (decoded size when gzip announces it) do not use the gate. */
    const val MIN_BYTES = 256L * 1024
    private val inUse = java.util.concurrent.atomic.AtomicInteger()
    /** Test hook: called with the number of rewrites running right after one entered. */
    @JvmField @Volatile var onEnter: ((Int) -> Unit)? = null
    /** [force]: a top-level document is counted but never refused (an unfiltered page is worse than a few MB of heap; there are 1-2 at a time). */
    fun tryEnter(force: Boolean = false): Boolean {
        while (true) {
            val c = inUse.get()
            if (c >= LIMIT && !force) return false
            if (inUse.compareAndSet(c, c + 1)) { onEnter?.invoke(c + 1); return true }
        }
    }
    fun leave() { inUse.decrementAndGet() }
    fun running(): Int = inUse.get()
    internal fun resetForTest() { inUse.set(0); LIMIT = 6; onEnter = null }
}
