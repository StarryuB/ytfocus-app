package com.ytfocus.app.vpn

/* A run can be up and dead at the same time: the process lives, isRunning says true, and the tun
   descriptor, the proxy thread or the loop behind them is gone. The watchdog only sees the process
   (its alarm lives in the system), and the loop's own recovery only fires when a thread ends, so a run
   whose flags describe something that is no longer there went unnoticed until the user saw an
   unfiltered YouTube.

   The check is on invariants, never on traffic: an idle phone sends no packet for minutes, so "no
   traffic" is healthy and must not restart the filter. */
internal object HealthProbe {
    enum class Verdict { OK, REBUILD }

    /** A start sets isRunning before the tun thread flips tunUp, so that window is not a fault. */
    const val MISMATCH_GRACE_MS = 30_000L

    /** [fdValid]: the tun descriptor is still open. [proxyAlive] / [proxyStopped]: the proxy thread of
     *  this run. [mismatchSinceMs]: when the caller first saw isRunning without tunUp (null while the two
     *  agree). [nowMs]: elapsedRealtime. */
    fun verdict(running: Boolean, tunUp: Boolean, fdValid: Boolean, proxyAlive: Boolean, proxyStopped: Boolean, mismatchSinceMs: Long?, nowMs: Long): Verdict {
        if (!running) return Verdict.OK          /* nothing is running: that is the watchdog's business, not this check */
        if (!fdValid) return Verdict.REBUILD     /* the system closed the tun: every packet is black-holed */
        if (proxyStopped || !proxyAlive) return Verdict.REBUILD
        if (!tunUp) return if (mismatchSinceMs != null && nowMs - mismatchSinceMs >= MISMATCH_GRACE_MS) Verdict.REBUILD else Verdict.OK
        return Verdict.OK
    }
}
