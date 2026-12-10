package com.ytfocus.app.vpn

/* IPv4 addresses that belong to YouTube, learned from DNS answers the relay saw and from TLS SNI the TCP
   bridge saw. UDP to these addresses (QUIC) gets ICMP port-unreachable so the browser falls back to TCP,
   where the filter works. All other UDP is forwarded, so QUIC to other sites keeps its speed.
   An entry lives at least 24 h (the DNS TTL is clamped up to that floor: a QUIC flow outlives a DNS answer) and is renewed by blocked packets;
   the set is bounded and drops its least recently learned or renewed address first. */
class YtIpSet(private val maxEntries: Int = 8192, private val ttlCapMs: Long = 24 * 3_600_000L, private val ttlFloorMs: Long = 24 * 3_600_000L,
              private val otherTtlMs: Long = 300_000,
              /** A blocked QUIC packet to a YouTube address extends its entry at most this often per address. */
              private val renewMinMs: Long = 60_000) {
    /* IPs the browser resolved for NON-YouTube names (through our DNS relay). QUIC (UDP 443) is forwarded only
       to these; a YouTube address whose entry expired, or any address we never saw resolved, still gets ICMP so
       the browser cannot reach YouTube over QUIC and skip the filter. */
    private val others = object : LinkedHashMap<Int, Long>(256, 0.75f, false) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, Long>?) = size > maxEntries
    }
    @Synchronized fun learnOther(ip: Int, nowMs: Long) { others.remove(ip); others[ip] = nowMs + otherTtlMs }
    @Synchronized fun touchOther(ip: Int, nowMs: Long) { if (others.containsKey(ip)) { others.remove(ip); others[ip] = nowMs + otherTtlMs } }
    @Synchronized fun knownOther(ip: Int, nowMs: Long): Boolean {
        val exp = others[ip] ?: return false
        if (exp <= nowMs) { others.remove(ip); return false }
        return true
    }

    private val map = object : LinkedHashMap<Int, Long>(256, 0.75f, false) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, Long>?) = size > maxEntries
    }

    val size: Int @Synchronized get() = map.size

    @Synchronized fun learn(ip: Int, nowMs: Long, ttlSec: Long = 300) {
        val life = (ttlSec * 1000).coerceIn(ttlFloorMs, ttlCapMs)
        map.remove(ip) // re-insert so the eldest entry is the least recently learned
        map[ip] = nowMs + life
    }

    /** A packet to a known YouTube address was just blocked: the address is still in use, so push its expiry out to now + the floor.
        At most once per [renewMinMs] per address; never adds an entry and never revives an expired one; moves the address to the newest end, so a live address is the last to go when the set is full. */
    @Synchronized fun renew(ip: Int, nowMs: Long) {
        val exp = map[ip] ?: return
        if (exp <= nowMs) return
        val next = nowMs + ttlFloorMs
        if (next - exp >= renewMinMs) { map.remove(ip); map[ip] = next }
    }

    @Synchronized fun contains(ip: Int, nowMs: Long): Boolean {
        val exp = map[ip] ?: return false
        if (exp <= nowMs) { map.remove(ip); return false }
        return true
    }

    /* The query's first question names the site; every A record of the answer (CNAME chains end in
       addresses owned by other names) is learned when that name is a YouTube name. */
    fun learnFromDns(query: ByteArray, reply: ByteArray, nowMs: Long) {
        val name = DnsUtil.qname(query) ?: return
        if (!isYtName(name)) { for ((ip, _) in DnsUtil.aRecords(reply)) learnOther(ip, nowMs); return }
        for ((ip, ttl) in DnsUtil.aRecords(reply)) learn(ip, nowMs, ttl)
    }

    fun learnFromSni(sni: String, ip: Int, nowMs: Long) { if (isYtName(sni)) learn(ip, nowMs) }

    companion object {
        private val SUFFIXES = listOf("youtube.com", "googlevideo.com", "ytimg.com", "ggpht.com", "youtube-nocookie.com", "youtu.be")
        fun isYtName(name: String): Boolean {
            val n = name.trim().trimEnd('.').lowercase()
            return SUFFIXES.any { n == it || n.endsWith(".$it") }
        }
    }
}

/* What the tun loop does with one UDP packet. */
enum class UdpAction { DNS, ICMP_UNREACHABLE, FORWARD }

object UdpPolicy {
    fun classify(dstIp: Int, dstPort: Int, yt: YtIpSet, nowMs: Long): UdpAction {
        if (dstPort == 53) return UdpAction.DNS
        val first = (dstIp ushr 24) and 0xFF
        if (first == 0 || first == 127 || first >= 224) return UdpAction.ICMP_UNREACHABLE // this host, loopback, multicast, broadcast
        if (yt.contains(dstIp, nowMs)) { yt.renew(dstIp, nowMs); return UdpAction.ICMP_UNREACHABLE } // QUIC to YouTube: fall back to TCP; a live attempt keeps the address in the set
        if (dstPort == 443 && !yt.knownOther(dstIp, nowMs)) return UdpAction.ICMP_UNREACHABLE
        if (dstPort == 443) yt.touchOther(dstIp, nowMs)   // a live QUIC flow keeps its address known // QUIC to an address we never saw resolved for another site: could be YouTube
        return UdpAction.FORWARD
    }

    /** A packet that is counted as "QUIC to YouTube blocked": UDP 443 to a YouTube address. Multicast, mDNS, SSDP and unknown-address 443 are not. */
    fun isYoutubeQuic(dstIp: Int, dstPort: Int, yt: YtIpSet, nowMs: Long): Boolean = dstPort == 443 && yt.contains(dstIp, nowMs)
}
