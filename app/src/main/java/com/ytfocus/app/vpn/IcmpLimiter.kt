package com.ytfocus.app.vpn

/** At most one ICMP unreachable per (source port, destination) every [minGapMs]: the first makes the client fall back, repeats of a retransmit flood are not needed. The table is bounded (oldest dropped). Used from the tun thread only. */
internal class IcmpLimiter(private val minGapMs: Long = 200, private val maxKeys: Int = 512) {
    private val last = object : LinkedHashMap<UdpNat.Key, Long>(64, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<UdpNat.Key, Long>?) = size > maxKeys
    }
    val size: Int get() = last.size
    fun allow(key: UdpNat.Key, nowMs: Long): Boolean {
        val at = last[key]
        if (at != null && nowMs >= at && nowMs - at < minGapMs) return false
        last.remove(key); last[key] = nowMs
        return true
    }
}
