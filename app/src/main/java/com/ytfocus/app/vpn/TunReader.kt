package com.ytfocus.app.vpn

/** Why the tun read loop ended. STOPPED: the service was told to stop (or the thread was interrupted); CLOSED/ERROR: the tun went away while it should be running. */
internal enum class TunExit { CLOSED, ERROR, STOPPED }

/** One read step of the tun loop, kept free of Android so its end conditions can be tested.
 *  next() returns the packet length (> 0), 0 = nothing read (it has slept, try again) or -1 = the loop must end ([exit] says why). */
internal class TunReader(
    private val read: (ByteArray) -> Int,
    private val running: () -> Boolean,
    private val sleep: (Long) -> Boolean = { ms -> try { Thread.sleep(ms); true } catch (_: InterruptedException) { false } },
) {
    @Volatile var exit: TunExit? = null; private set

    fun next(buf: ByteArray): Int {
        val n = try { read(buf) } catch (_: Exception) { return end(TunExit.ERROR) }
        if (n < 0) return end(TunExit.CLOSED)
        if (n == 0) { /* a non-blocking fd with no data: never hot-spin */ return if (sleep(5)) 0 else end(TunExit.STOPPED) }
        return n
    }
    private fun end(why: TunExit): Int { exit = if (running()) why else TunExit.STOPPED; return -1 }

    companion object {
        /** A loop that ended without a stop request means the tun died under a running filter: the service must tear down so the watchdog restarts it. */
        fun needsRecovery(exit: TunExit?): Boolean = exit == TunExit.CLOSED || exit == TunExit.ERROR
    }
}

/** A packet dropped because handling it threw: say the first few and then every 100th (same cap as the DNS relay), so a bug that hits every packet cannot flood logcat. */
internal object DropLog {
    fun shouldLog(n: Int): Boolean = n in 1..5 || (n > 0 && n % 100 == 0)
}
