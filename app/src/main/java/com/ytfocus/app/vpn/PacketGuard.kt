package com.ytfocus.app.vpn

/* Validation of packets read from the tun fd, kept free of Android so it can be fuzzed in JVM tests.
   A packet that fails here is dropped: tun traffic is local, and a malformed or fragmented packet
   (we do not reassemble) must never reach the TCP/UDP code as if it were a clean one. */
object PacketGuard {
    class Ip(val ihl: Int, val total: Int, val proto: Int)

    fun parse(p: ByteArray, n: Int): Ip? {
        if (n < 20 || n > p.size) return null
        if ((p[0].toInt() shr 4) and 0xF != 4) return null
        val ihl = (p[0].toInt() and 0xF) * 4
        if (ihl < 20 || ihl > n) return null
        val total = ((p[2].toInt() and 0xFF) shl 8) or (p[3].toInt() and 0xFF)
        if (total < ihl || total > n) return null
        val frag = ((p[6].toInt() and 0xFF) shl 8) or (p[7].toInt() and 0xFF)
        if (frag and 0x3FFF != 0) return null // MF set or non-zero offset
        return Ip(ihl, total, p[9].toInt() and 0xFF)
    }

    /* (offset, length) of the UDP payload, or null when the UDP header or its length field is inconsistent. */
    fun udpPayload(p: ByteArray, ip: Ip): Pair<Int, Int>? {
        if (ip.total < ip.ihl + 8) return null
        val udpLen = ((p[ip.ihl + 4].toInt() and 0xFF) shl 8) or (p[ip.ihl + 5].toInt() and 0xFF)
        if (udpLen < 8 || ip.ihl + udpLen > ip.total) return null
        return (ip.ihl + 8) to (udpLen - 8)
    }

    /* TCP header sanity: data offset at least 20 and inside the segment. */
    fun tcpOk(p: ByteArray, off: Int, segLen: Int, avail: Int): Boolean {
        if (segLen < 20 || off + segLen > p.size || avail < segLen) return false
        val dataOff = ((p[off + 12].toInt() and 0xF0) shr 4) * 4
        return dataOff >= 20 && dataOff <= segLen
    }

    /* An ICMP error is sent only for a packet between unicast addresses: never for multicast, broadcast, "this host", loopback or reserved (first octet 0, 127, >= 224). */
    fun icmpAllowed(p: ByteArray): Boolean {
        if (p.size < 20) return false
        fun unicast(off: Int): Boolean { val f = p[off].toInt() and 0xFF; return f != 0 && f != 127 && f < 224 }
        return unicast(12) && unicast(16)
    }

    class Ip6(val total: Int, val next: Int)

    /* IPv6 header sanity: version 6, 40 bytes, and the payload length inside what was read. */
    fun parse6(p: ByteArray, n: Int): Ip6? {
        if (n < 40 || n > p.size) return null
        if ((p[0].toInt() and 0xF0) != 0x60) return null
        val payload = ((p[4].toInt() and 0xFF) shl 8) or (p[5].toInt() and 0xFF)
        if (40 + payload > n) return null
        return Ip6(40 + payload, p[6].toInt() and 0xFF)
    }

    /* ICMPv6 error only for a plain TCP (6) or UDP (17) packet between unicast addresses: never for multicast (router solicitation, MLD, neighbour discovery), "::", or ICMPv6 itself; extension headers are not walked, those packets are dropped silently. */
    fun icmp6Allowed(p: ByteArray, n: Int): Boolean {
        if (n < 40 || p.size < 40) return false
        val next = p[6].toInt() and 0xFF
        if (next != 6 && next != 17) return false
        fun unicast(off: Int): Boolean {
            if (p[off].toInt() and 0xFF == 0xFF) return false           // ff00::/8 multicast
            var zero = true; for (k in 0 until 15) if (p[off + k].toInt() != 0) { zero = false; break }
            if (zero && ((p[off + 15].toInt() and 0xFF) <= 1)) return false  // :: and ::1
            return true
        }
        return unicast(8) && unicast(24)
    }

    fun admitFlow(current: Int, max: Int) = current < max
}
