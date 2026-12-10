package com.ytfocus.app.vpn

/* Pure DNS helpers (unit-testable, no Android deps). */
object DnsUtil {
    fun u16(b: ByteArray, off: Int) =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    /* Index just past the QTYPE/QCLASS of the first question, or -1. */
    fun questionEnd(q: ByteArray): Int {
        if (q.size < 17) return -1
        var i = 12
        var done = false
        while (i < q.size && i - 12 <= 255) {
            val b = q[i].toInt() and 0xFF
            if (b == 0) { i++; done = true; break }
            /* a question of a query has plain labels only: a compression pointer or a reserved label type (0x40, 0x80) is malformed (RFC 1035 4.1.4) */
            if (b > 63) return -1
            i += 1 + b
        }
        /* the encoded name (length bytes + terminator) is at most 255 bytes (RFC 1035 2.3.4) */
        return if (!done || i - 12 > 255 || i + 4 > q.size) -1 else i + 4
    }

    /* NODATA reply for HTTPS(65)/SVCB(64) single-question queries, else null.
       The reply is cut right after the question: EDNS OPT bytes of the query
       must not trail a header that says ARCOUNT=0. */
    fun nodataFor(query: ByteArray): ByteArray? {
        if (query.size < 17 || u16(query, 4) != 1) return null
        if ((query[2].toInt() and 0xF8) != 0) return null   // QR=1 (a reply) or opcode != QUERY: not ours to answer
        val end = questionEnd(query)
        if (end < 0) return null
        val qtype = u16(query, end - 4)
        if (qtype == 28) {
            /* AAAA for a YouTube name: answer NODATA so the browser stays on IPv4 (the tun and the bridge are IPv4 only) */
            val n = qname(query)
            if (n == null || !YtIpSet.isYtName(n)) return null
        } else if (qtype != 64 && qtype != 65) return null
        val resp = query.copyOf(end)
        resp[2] = 0x81.toByte(); resp[3] = 0x80.toByte()
        for (k in 6..11) resp[k] = 0
        return resp
    }

    /* NXDOMAIN reply for a well-known DoH host name (any type), else null. [allow] is read only for such a name: the
       strict Private DNS host name the user chose must still resolve. */
    fun nxdomainFor(query: ByteArray, allow: () -> String?): ByteArray? {
        if (query.size < 17 || u16(query, 4) != 1) return null
        if ((query[2].toInt() and 0xF8) != 0) return null   // a reply or opcode != QUERY
        val end = questionEnd(query)
        if (end < 0) return null
        val n = qname(query) ?: return null
        if (!DohBlock.isDohName(n)) return null
        /* the setting is read from Android: if that throws, the name is NOT blocked (fail-open, the user's strict Private DNS host must never be cut off by a read error) */
        val a = try { allow() } catch (_: Throwable) { return null }
        if (a != null && a.trim().trimEnd('.').lowercase() == n) return null
        val resp = query.copyOf(end)
        resp[2] = (0x80 or (query[2].toInt() and 0x01)).toByte(); resp[3] = 0x83.toByte()   /* QR, RD copied from the query; RA + NXDOMAIN */
        for (k in 6..11) resp[k] = 0
        return resp
    }

    /* A reply belongs to a query only if the transaction ID matches. (restored in premerge: dead-code-kotlin removed it, fitReply from thread5 uses it) */
    fun sameTxid(query: ByteArray, reply: ByteArray, len: Int = reply.size): Boolean =
        query.size >= 2 && len >= 12 && query[0] == reply[0] && query[1] == reply[1]

    /* A datagram is the reply to [query] only if it carries the same transaction ID, has QR=1, and repeats the first question
       (ASCII case ignored: 0x20 randomisation). A FORMERR-style error reply may carry no question. Anything else (a reflected
       query, a reply for another question) is not an answer. */
    fun isReplyTo(query: ByteArray, reply: ByteArray, len: Int = reply.size): Boolean {
        val n = minOf(len, reply.size)
        if (query.size < 12 || n < 12 || query[0] != reply[0] || query[1] != reply[1]) return false
        if ((reply[2].toInt() and 0x80) == 0) return false
        val qe = questionEnd(query)
        if (qe < 0) return true
        if (u16(reply, 4) == 0) return (reply[3].toInt() and 0x0F) != 0
        if (n < qe) return false
        for (i in 12 until qe) {
            val x = query[i].toInt() and 0xFF; val y = reply[i].toInt() and 0xFF
            if (x == y) continue
            val xl = x or 0x20
            if (xl in 0x61..0x7A && xl == (y or 0x20)) continue
            return false
        }
        return true
    }

    /* [msg] behind the 2-byte length that DNS over TCP puts in front of every message. */
    fun frame(msg: ByteArray): ByteArray = byteArrayOf((msg.size shr 8).toByte(), msg.size.toByte()) + msg

    /* SERVFAIL for [query]: id and first question kept, counts zero; no question when the query's own is broken. Null without a header. */
    fun servfail(query: ByteArray): ByteArray? {
        if (query.size < 12) return null
        val end = questionEnd(query)
        val r = if (end > 0) query.copyOf(end) else query.copyOf(12)
        r[2] = 0x81.toByte(); r[3] = 0x82.toByte()
        for (k in 4..11) r[k] = 0
        if (end > 0) r[5] = 1
        return r
    }

    /* Name in the first question, lower-case, or null. */
    fun qname(q: ByteArray): String? {
        if (q.size < 17) return null
        if (questionEnd(q) < 0) return null   /* a name without its full question (type and class) is not a question of a query: same rule as questionEnd, RFC 1035 4.1.2 */
        val sb = StringBuilder(); var i = 12
        while (i < q.size) {
            val b = q[i].toInt() and 0xFF
            if (b == 0) return if (sb.isEmpty()) null else sb.toString().lowercase()
            if ((b and 0xC0) != 0 || i + 1 + b > q.size || (i - 12) + 1 + b + 1 > 255) return null   /* encoded name incl. this label and the terminator <= 255 */
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 1..b) { val c = q[i + k].toInt() and 0xFF; if (c == '.'.code) return null; sb.append(c.toChar()) }
            i += 1 + b
        }
        return null
    }

    /* (IPv4 as int, TTL seconds) for every A record in a reply; tolerant of truncated or odd replies. */
    fun aRecords(r: ByteArray): List<Pair<Int, Long>> {
        val out = ArrayList<Pair<Int, Long>>()
        try {
            if (r.size < 12) return out
            val qd = u16(r, 4); val an = u16(r, 6)
            var i = 12
            fun skipName() {
                var hops = 0
                while (hops++ < 128) {
                    val b = r[i].toInt() and 0xFF
                    if (b == 0) { i++; return }
                    if ((b and 0xC0) == 0xC0) { i += 2; return }
                    i += 1 + b
                }
                throw IllegalStateException("name")
            }
            repeat(qd) { skipName(); i += 4 }
            repeat(minOf(an, 64)) {
                skipName()
                val type = u16(r, i); val cls = u16(r, i + 2); val ttl = ((u16(r, i + 4).toLong() shl 16) or u16(r, i + 6).toLong()); val len = u16(r, i + 8)
                i += 10
                if (i + len > r.size) return out
                if (type == 1 && cls == 1 && len == 4) {   /* class IN only: a CH or ANY record is not an Internet address */
                    val ip = ((r[i].toInt() and 0xFF) shl 24) or ((r[i + 1].toInt() and 0xFF) shl 16) or ((r[i + 2].toInt() and 0xFF) shl 8) or (r[i + 3].toInt() and 0xFF)
                    out += ip to ttl
                }
                i += len
            }
        } catch (_: Exception) {}
        return out
    }

    /** Largest UDP payload the client says it takes: the EDNS0 OPT record's class field, else 512 (never below 512). */
    fun clientPayload(q: ByteArray): Int {
        try {
            val end = questionEnd(q); if (end < 0 || q.size < 12) return 512
            var i = end
            val n = u16(q, 6) + u16(q, 8) + u16(q, 10)
            repeat(minOf(n, 32)) {
                while (true) { val b = q[i].toInt() and 0xFF; if (b == 0) { i++; break }; if ((b and 0xC0) == 0xC0) { i += 2; break }; i += 1 + b }
                val type = u16(q, i); val cls = u16(q, i + 2); val rdlen = u16(q, i + 8)
                if (type == 41) return maxOf(512, cls)
                i += 10 + rdlen
            }
        } catch (_: Exception) {}
        return 512
    }

    /** Largest DNS payload one tun packet carries (1500 - 20 - 8; the reply is written with DF set). */
    const val TUN_MAX_PAYLOAD = 1472

    /** A reply that exceeds the client's payload size or the tun's limit becomes a header + question reply with TC set, so the client retries over TCP. */
    fun fitReply(query: ByteArray, reply: ByteArray): ByteArray {
        if (reply.size <= minOf(clientPayload(query), TUN_MAX_PAYLOAD)) return reply
        val end = questionEnd(reply)
        if (end < 0) return reply.copyOf(minOf(reply.size, 12)).also { if (it.size >= 3) it[2] = (it[2].toInt() or 0x82).toByte(); for (k in 4 until it.size) it[k] = 0 }   /* no counts: the cut header must not promise records or a question that are not there */
        val t = reply.copyOf(end)
        t[2] = (t[2].toInt() or 0x82).toByte()   /* QR + TC */
        for (k in 6..11) t[k] = 0
        return t
    }

    /** SERVFAIL (2) or REFUSED (5): this server could not answer, another may. NXDOMAIN and NOERROR are answers. */
    fun isServerFailure(reply: ByteArray): Boolean = reply.size >= 4 && (reply[3].toInt() and 0x0F).let { it == 2 || it == 5 }
}

/* Reassembles DNS-over-TCP messages (2-byte length + message) from arbitrary stream chunks. A length below a DNS header (0..11) is
   malformed: [bad] turns true and nothing more is returned. At most 2 + 65535 bytes are ever held. */
/** Largest DNS query the bridge takes over TCP from a client app (a query is a few hundred bytes; EDNS padding stays far below). A bigger announced length is framing abuse: reset at once, nothing buffered. 256 flows x (2 + 4096) x 2 for buffer doubling = about 2 MiB instead of 32 MiB. */
const val DNS_QUERY_MAX = 4096

class DnsTcpFramer(private val maxMsg: Int = 65535) {
    /* bytes [start, end) of buf are the held, not yet complete data; a complete message is copied out once, nothing is re-copied per feed */
    private var buf = ByteArray(256)
    private var start = 0
    private var end = 0
    var bad = false
        private set
    val buffered: Int get() = end - start
    /** Test seam: bytes copied inside the framer (chunk copies, buffer growth or compaction, message copies). */
    var copiedBytes = 0L
        private set

    private fun append(b: ByteArray, off: Int, len: Int) {
        val live = end - start
        val need = live + len
        if (end + len > buf.size) {
            if (need <= buf.size / 2) {   /* plenty of room once the consumed prefix is dropped: move the live bytes down (at most half the buffer) */
                System.arraycopy(buf, start, buf, 0, live); copiedBytes += live
            } else {
                val nb = ByteArray(maxOf(need, buf.size * 2))
                System.arraycopy(buf, start, nb, 0, live); copiedBytes += live
                buf = nb
            }
            start = 0; end = live
        }
        System.arraycopy(b, off, buf, end, len); copiedBytes += len
        end += len
    }

    fun feed(b: ByteArray, off: Int, len: Int): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        if (bad || len <= 0) return out
        append(b, off, len)
        while (end - start >= 2) {
            val n = ((buf[start].toInt() and 0xFF) shl 8) or (buf[start + 1].toInt() and 0xFF)
            if (n < 12 || n > maxMsg) { bad = true; start = 0; end = 0; buf = ByteArray(0); return out }
            if (end - start - 2 < n) break
            out += buf.copyOfRange(start + 2, start + 2 + n)
            copiedBytes += n
            start += 2 + n
        }
        if (start == end) { start = 0; end = 0; if (buf.size > 4096) buf = ByteArray(256) }
        return out
    }
}
