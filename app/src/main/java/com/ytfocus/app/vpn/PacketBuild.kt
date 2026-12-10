package com.ytfocus.app.vpn

/* Packets the tun loop writes back (UDP DNS answers, ICMP port-unreachable). Pure functions, moved out of YtVpnService so JVM tests can check them. Logic unchanged. */
object PacketBuild {
    private fun put16(b: ByteArray, off: Int, v: Int) {
        b[off] = (v shr 8).toByte()
        b[off + 1] = (v and 0xFF).toByte()
    }

    fun ipChecksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = 0
        while (i + 1 < len) {
            sum += ((b[off + i].toInt() and 0xFF) shl 8) or (b[off + i + 1].toInt() and 0xFF)
            i += 2
        }
        if (i < len) sum += (b[off + i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    fun buildUdpPacket(
        srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray
    ): ByteArray {
        val total = 20 + 8 + payload.size
        val p = ByteArray(total)
        p[0] = 0x45
        put16(p, 2, total)
        put16(p, 6, 0x4000) // don't fragment
        p[8] = 64
        p[9] = 17
        System.arraycopy(srcIp, 0, p, 12, 4)
        System.arraycopy(dstIp, 0, p, 16, 4)
        put16(p, 10, ipChecksum(p, 0, 20))
        put16(p, 20, srcPort)
        put16(p, 22, dstPort)
        put16(p, 24, 8 + payload.size)
        System.arraycopy(payload, 0, p, 28, payload.size)
        // UDP checksum over pseudo-header + header + payload (zero checksum is
        // legal on IPv4 but some Android paths drop it from tun-injected packets)
        val udpLen = 8 + payload.size
        var sum = 0L
        for (i in 0..3 step 2) {
            sum += ((p[12 + i].toInt() and 0xFF) shl 8) or (p[13 + i].toInt() and 0xFF)
            sum += ((p[16 + i].toInt() and 0xFF) shl 8) or (p[17 + i].toInt() and 0xFF)
        }
        sum += 17 + udpLen
        var i = 20
        val end = 20 + udpLen
        while (i + 1 < end) {
            sum += ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF)
            i += 2
        }
        if (i < end) sum += (p[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        var cs = sum.inv().toInt() and 0xFFFF
        if (cs == 0) cs = 0xFFFF
        put16(p, 26, cs)
        return p
    }

    fun buildIcmpUnreachable(orig: ByteArray, ihl: Int, n: Int): ByteArray {
        val quoteLen = ihl + minOf(8, n - ihl)
        val icmpLen = 8 + quoteLen
        val total = 20 + icmpLen
        val p = ByteArray(total)
        p[0] = 0x45
        put16(p, 2, total)
        put16(p, 6, 0x4000)
        p[8] = 64
        p[9] = 1
        // source = original destination, destination = original source
        System.arraycopy(orig, 16, p, 12, 4)
        System.arraycopy(orig, 12, p, 16, 4)
        put16(p, 10, ipChecksum(p, 0, 20))
        p[20] = 3 // destination unreachable
        p[21] = 3 // port unreachable
        System.arraycopy(orig, 0, p, 28, quoteLen)
        put16(p, 22, ipChecksum(p, 20, icmpLen))
        return p
    }

    /* ICMPv6 destination unreachable (type 1) for an IPv6 packet [orig] of [n] bytes: code 4 port unreachable (also what makes a TCP connect fail with "refused" at once), code 0 no route.
       The reply is at most 1280 bytes (RFC 4443 2.4). Checksum covers the IPv6 pseudo-header (RFC 4443 2.3). */
    fun buildIcmp6Unreachable(orig: ByteArray, n: Int, code: Int): ByteArray {
        val quote = minOf(n, 1280 - 48)
        val icmpLen = 8 + quote
        val p = ByteArray(40 + icmpLen)
        p[0] = 0x60.toByte()
        put16(p, 4, icmpLen)
        p[6] = 58
        p[7] = 64
        System.arraycopy(orig, 24, p, 8, 16)    // source = original destination
        System.arraycopy(orig, 8, p, 24, 16)    // destination = original source
        p[40] = 1
        p[41] = code.toByte()
        System.arraycopy(orig, 0, p, 48, quote)
        var sum = 0L
        var i = 8
        while (i < 40) { sum += ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF); i += 2 }   // addresses
        sum += icmpLen.toLong() + 58                                                                      // length (< 65536) and next header
        i = 40
        while (i + 1 < 40 + icmpLen) { sum += ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF); i += 2 }
        if (i < 40 + icmpLen) sum += (p[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        put16(p, 42, sum.inv().toInt() and 0xFFFF)
        return p
    }
}

/* Refills [perSec] tokens a second up to [capacity]; ICMP errors are rate limited (RFC 4443 2.4(f)). A clock that steps back adds nothing. */
class TokenBucket(private val capacity: Int, private val perSec: Int) {
    private var tokens = capacity.toDouble()
    private var last = Long.MIN_VALUE
    @Synchronized fun tryTake(nowMs: Long): Boolean {
        if (last != Long.MIN_VALUE && nowMs > last) tokens = minOf(capacity.toDouble(), tokens + (nowMs - last) * perSec / 1000.0)
        if (last == Long.MIN_VALUE || nowMs > last) last = nowMs
        if (tokens < 1.0) return false
        tokens -= 1.0
        return true
    }
}

/* What the VPN builder is given. A pure object so a JVM test can check it. On a network that has IPv4 (dual-stack), IPv6 is routed into the tun and answered with ICMPv6 unreachable:
   without a ::/0 route the browser's IPv6 traffic leaves outside the tun and outside the filter. On an IPv6-only network nothing v6 is added (the browser would lose the network). */
object VpnPlan {
    const val ADDRESS4 = "10.10.0.2"
    const val ADDRESS6 = "fd7a:79:6f63::2"    // ULA (fc00::/7)
    fun addresses(hasV4: Boolean): List<Pair<String, Int>> = if (hasV4) listOf(ADDRESS4 to 32, ADDRESS6 to 128) else listOf(ADDRESS4 to 32)
    fun routes(hasV4: Boolean): List<Pair<String, Int>> = if (hasV4) listOf("0.0.0.0" to 0, "::" to 0) else listOf("0.0.0.0" to 0)

    /* The underlying network has IPv4: a usable address (not 0.x, 127.x, 169.254.x) AND a default IPv4 route. [v4Addresses] are dotted-quad strings; anything else is ignored. */
    fun hasUsableV4(v4Addresses: List<String>, hasV4DefaultRoute: Boolean): Boolean {
        if (!hasV4DefaultRoute) return false
        return v4Addresses.any { a ->
            val o = a.split('.')
            o.size == 4 && o.all { it.toIntOrNull() in 0..255 } && o[0].toInt() != 0 && o[0].toInt() != 127 && !(o[0].toInt() == 169 && o[1].toInt() == 254)
        }
    }

    /* The tun was built for [established]; the network now says [now]. */
    fun needsRebuild(established: Boolean, now: Boolean): Boolean = established != now

    /** Which tun to build: dual-stack (IPv6 sink) when the network has IPv4, and also when it is UNKNOWN (boot, a Wi-Fi switch, an error reading it): a v4-only tun would let the browser's IPv6 go around the VPN. A known network without IPv4 keeps the v4-only tun. */
    fun dualStackFor(known: Boolean, hasV4: Boolean): Boolean = !known || hasV4

    /* IPv4 over a stacked link (464XLAT/clat) counts: [addresses] are ALL link addresses (any family, stacked links included), [defaultRouteIsV4] has one entry per default route, true when its destination is IPv4. */
    fun hasV4(addresses: List<String>, defaultRouteIsV4: List<Boolean>): Boolean =
        hasUsableV4(addresses, defaultRouteIsV4.any { it })
}
