package com.ytfocus.app.vpn

/** Pure packet/TLS helpers split out of TcpBridge so they can be unit-tested on the JVM. */
internal object TcpUtil {
    /** Bytes to send now: a whole segment when it fits next to what is in flight; else, with nothing in flight, what the window allows when it is at least half a segment (no sliver segments, no 1-byte probes: the bridge keeps no retransmit); else 0 = wait for an ACK. */
    /** After the upstream writer took [size] bytes and [queuedAfter] bytes are still queued: true when the advertised window (65535 - queued) went from under [threshold] to at least [threshold], so the client must be told. Both ends come from the one atomic queue value, never from two separate reads. */
    fun reopensWindow(queuedAfter: Int, size: Int, threshold: Int): Boolean = reopensWindow(queuedAfter, size, 65535, threshold)

    /** The same rule against the window this flow really advertises: [window] is TcpBridge.upWindow() (65535 on a large
        heap, 32768 at 128 MiB, 24576 at 96 MiB), never the constant 65535. With the constant, a small-heap flow whose
        queue fills has an advertised window that never drops under [threshold], so no reopen ACK is ever sent and the
        client keeps window 0 with nothing in flight: measured on the JVM at a 96 MiB heap the client stopped at 25,160
        of 8 MiB and stayed there (TcpBridgeCoreTest.fastClientAgainstSlowOriginIsHeldBackByTheAdvertisedWindow). */
    fun reopensWindow(queuedAfter: Int, size: Int, window: Int, threshold: Int): Boolean {
        val before = (window - (queuedAfter + size)).coerceIn(0, window)
        val after = (window - queuedAfter).coerceIn(0, window)
        return before < threshold && after >= threshold
    }

    fun fitLen(seg: Int, win: Long, inFlight: Long): Int =
        if (inFlight + seg <= win) seg else if (inFlight == 0L && win > 0 && win >= maxOf(1, seg / 2)) minOf(seg.toLong(), win).toInt() else 0

    /** An RST is believed only when its sequence number is inside the receive window starting at [rcvNxt] (a stale one from an old connection on the same ports is not). */
    fun rstInWindow(seq: Long, rcvNxt: Long, window: Long = 65535L): Boolean = ((seq - rcvNxt) and 0xFFFFFFFFL) < window

    /** MSS option (kind 2, length 4) among the TCP options at [off], [len] bytes long; null when absent or malformed. */
    fun mssOption(b: ByteArray, off: Int, len: Int): Int? {
        var i = off; val end = minOf(off + len, b.size)
        while (i < end) {
            val kind = b[i].toInt() and 0xFF
            if (kind == 0) return null
            if (kind == 1) { i++; continue }
            if (i + 1 >= end) return null
            val l = b[i + 1].toInt() and 0xFF
            if (l < 2 || i + l > end) return null
            if (kind == 2) return if (l == 4) ((b[i + 2].toInt() and 0xFF) shl 8) or (b[i + 3].toInt() and 0xFF) else null
            i += l
        }
        return null
    }

    /** Payload size we may send: the client's MSS (536 when it gave none, RFC 9293) capped at [ours], never below 128. */
    fun sendMss(client: Int?, ours: Int): Int = minOf(ours, maxOf(client ?: 536, 128))

    private const val MASK = 0xFFFFFFFFL

    fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    /** a is after b in 32-bit sequence space */
    fun seqGt(a: Long, b: Long): Boolean = ((a - b) and MASK) in 1..0x7FFFFFFFL

    fun csum(b: ByteArray, off: Int, len: Int, init: Long): Int {
        var sum = init
        var i = 0
        while (i + 1 < len) { sum += u16(b, off + i); i += 2 }
        if (i < len) sum += (b[off + i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    /** Reassemble a handshake message split over several TLS records; null until complete. */
    fun assembleHandshake(b: ByteArray): ByteArray? {
        val hs = java.io.ByteArrayOutputStream()
        var p = 0
        while (p + 5 <= b.size) {
            if (b[p].toInt() != 0x16) return null
            val l = u16(b, p + 3)
            if (p + 5 + l > b.size) return null
            hs.write(b, p + 5, l)
            p += 5 + l
            val cur = hs.toByteArray()
            if (cur.size >= 4) {
                val need = 4 + (((cur[1].toInt() and 0xFF) shl 16) or ((cur[2].toInt() and 0xFF) shl 8) or (cur[3].toInt() and 0xFF))
                if (cur.size >= need) return cur
            }
        }
        return null
    }

    /** (type, data offset, data length) of every extension of a complete ClientHello handshake message, or null when the message is malformed:
     *  any length that leaves the message (declared by its own 3-byte length, bytes after it are ignored), or extension bytes left over. A hello without extensions gives an empty list. */
    private fun extensions(b: ByteArray): List<IntArray>? {
        if (b.size < 4 || b[0].toInt() != 0x01) return null
        val end = 4 + (((b[1].toInt() and 0xFF) shl 16) or ((b[2].toInt() and 0xFF) shl 8) or (b[3].toInt() and 0xFF))
        if (end > b.size) return null
        var p = 4
        if (p + 34 + 1 > end) return null
        p += 34
        p += 1 + (b[p].toInt() and 0xFF)                       // session id
        if (p + 2 > end) return null
        p += 2 + u16(b, p)                                      // cipher suites
        if (p + 1 > end) return null
        p += 1 + (b[p].toInt() and 0xFF)                       // compression methods
        if (p > end) return null
        if (p == end) return emptyList()
        if (p + 2 > end) return null
        val extEnd = p + 2 + u16(b, p)
        p += 2
        if (extEnd > end) return null
        val out = ArrayList<IntArray>()
        while (p + 4 <= extEnd) {
            val type = u16(b, p); val l = u16(b, p + 2)
            if (p + 4 + l > extEnd) return null
            out.add(intArrayOf(type, p + 4, l))
            p += 4 + l
        }
        return if (p == extEnd) out else null
    }

    /** True when a complete ClientHello handshake carries the encrypted_client_hello extension (0xfe0d). A malformed hello says false. */
    fun hasEch(b: ByteArray): Boolean = try { extensions(b)?.any { it[0] == 0xfe0d } == true } catch (_: Exception) { false }

    /** A plain host name (RFC 1123 labels plus "_"): it goes into "CONNECT $sni:$port". No empty label, no label over 63, no leading or trailing "-", at most 253 characters. */
    private fun validHost(n: String): Boolean {
        if (n.isEmpty() || n.length > 253) return false
        for (l in n.split('.')) {
            if (l.isEmpty() || l.length > 63 || l.startsWith("-") || l.endsWith("-")) return false
            if (!l.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }) return false
        }
        return true
    }

    /** server_name from a complete ClientHello handshake message (null if absent or malformed). The first host_name entry of the list wins; two server_name extensions are malformed (RFC 8446 4.2). */
    fun parseSni(b: ByteArray): String? {
        try {
            val sn = extensions(b)?.filter { it[0] == 0 } ?: return null
            if (sn.size != 1) return null
            val off = sn[0][1]; val l = sn[0][2]
            if (l < 2 || u16(b, off) != l - 2) return null
            var p = off + 2
            val end = off + l
            while (p + 3 <= end) {
                val t = b[p].toInt() and 0xFF
                val n = u16(b, p + 1)
                if (p + 3 + n > end) return null
                if (t == 0) {
                    val raw = String(b, p + 3, n, Charsets.ISO_8859_1)
                    /* one trailing dot is the absolute form of the same name: refusing it sent a YouTube name to the origin unfiltered; two dots stay malformed */
                    val name = if (raw.endsWith(".")) raw.dropLast(1) else raw
                    return if (validHost(name)) name else null
                }
                p += 3 + n
            }
        } catch (_: Exception) {}
        return null
    }

    /**
     * Open [s] to the local MITM proxy and ask it for a CONNECT tunnel to [sni]:[sPort]. Returns the proxy's reply head
     * (null when it closes, sends no complete head within [replyMs] or sends an oversized one), so a stuck proxy
     * cannot pin the flow thread forever. Throws on connect failure. The socket has no read timeout afterwards.
     */
    fun proxyConnect(s: java.net.Socket, proxyPort: Int, sni: String, sPort: Int, connectMs: Int = 5_000, replyMs: Int = 15_000): String? {
        s.connect(java.net.InetSocketAddress("127.0.0.1", proxyPort), connectMs)
        s.soTimeout = replyMs
        val req = "CONNECT $sni:$sPort HTTP/1.1\r\nHost: $sni:$sPort\r\n${com.ytfocus.app.proxy.ProxyAuth.HEADER}: ${com.ytfocus.app.proxy.ProxyAuth.token}\r\n\r\n"
        s.getOutputStream().write(req.toByteArray()); s.getOutputStream().flush()
        val head = try { readHead(s.getInputStream()) } catch (_: java.net.SocketTimeoutException) { null }
        s.soTimeout = 0
        return head?.substringBefore("\r\n")
    }

    private fun readHead(inp: java.io.InputStream): String? {
        val sb = StringBuilder()
        var tail = 0
        while (sb.length < 8192) {
            val b = inp.read()
            if (b == -1) return null
            sb.append(b.toChar())
            tail = (tail shl 8) or b
            if (tail == 0x0D0A0D0A) return sb.toString()
        }
        return null
    }
}
