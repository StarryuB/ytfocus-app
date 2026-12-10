package com.ytfocus.app.vpn

import java.util.concurrent.atomic.AtomicInteger

/**
 * Counts ClientHellos that carry the ECH extension, have a non-YouTube outer SNI and go to an IP the YouTube set knows.
 * That is the one case where an ECH-protected YouTube flow would slip past SNI routing. Observe only: never blocks.
 */
object EchWatch {
    private val hits = AtomicInteger(0)
    private val unknown = AtomicInteger(0)
    @Volatile var lastOuterSni: String? = null
        private set
    val count: Int get() = hits.get()
    /** ECH hellos with a non-YouTube outer SNI to an address that is neither a known YouTube nor a known non-YouTube address
     *  (what Chrome Secure DNS produces: the relay sees no DNS, so the YouTube set cannot know the address). Observe only. */
    val unknownCount: Int get() = unknown.get()

    /** @return true when this hello is counted as a suspected hidden YouTube flow (known YouTube IP). */
    /* dstKnownOther: the IP was also resolved for a non-YouTube name (a shared Google front end). Chrome sends a GREASE ECH
     * extension to servers without an ECH config, so such a hello says nothing about a hidden YouTube flow. */
    fun observe(hasEch: Boolean, outerSni: String?, dstIsYtIp: Boolean, dstKnownOther: Boolean = false): Boolean {
        if (!hasEch || dstKnownOther) return false
        if (outerSni != null && YtIpSet.isYtName(outerSni)) return false
        if (!dstIsYtIp) { unknown.incrementAndGet(); return false }
        hits.incrementAndGet(); lastOuterSni = outerSni
        return true
    }

    internal fun reset() { hits.set(0); unknown.set(0); lastOuterSni = null }
}

/** One filter run: a new start zeroes the ECH and proxy counters together so their Status rows do not outlive the cause. */
internal fun resetRun() { EchWatch.reset(); ProxyWatch.reset() }
