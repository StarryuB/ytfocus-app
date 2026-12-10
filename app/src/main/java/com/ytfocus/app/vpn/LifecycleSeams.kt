package com.ytfocus.app.vpn

/** tearDown must not stop halfway: a step that throws (proxy.stop(), a closed fd, a dead service) is reported and the next step still runs, so the tunnel never stays up behind a half-done teardown. */
internal class TearDownSteps(private val onFail: (String, Throwable) -> Unit = { _, _ -> }) {
    val failed = ArrayList<String>()
    fun step(name: String, f: () -> Unit) { try { f() } catch (e: Throwable) { failed += name; onFail(name, e) } }
}

/** A start runs on the main thread while tearDown can run on the recover thread, onRevoke or a Stop. */
internal object StartRace {
    /** False when a tearDown ran (epoch moved) or a Stop was requested since this start began: what the start opened must be closed by the start itself, and isRunning must stay false. */
    fun startStillCurrent(epochCurrent: Boolean, stopRequested: Boolean): Boolean = epochCurrent && !stopRequested
    /** The late steps of a tearDown (tun thread field, foreground, stopSelf, isRunning) belong to the run it began: a Start that opened a new run in the meantime (startGen moved) owns them now. */
    fun tearDownMayFinish(genAtBegin: Int, genNow: Int): Boolean = genAtBegin == genNow
}

/** Which start id a tearDown that no Stop intent owns passes to stopSelf. stopSelf(id) is ignored by the system when a newer start was queued after [lastSeen], so a start that has not reached onStartCommand yet is not killed with the old run. */
internal object StopTarget {
    fun id(stopStartId: Int?, lastSeen: Int): Int? = stopStartId ?: (if (lastSeen > 0) lastSeen else null)
}

/** State the tun loop of one run published (udpNat, ...): when the loop ends it clears the field only if it still holds ITS object, never a newer run's. */
internal object RunScoped {
    fun <T : Any> clearIfSame(current: T?, mine: T): T? = if (current === mine) null else current
}

/** Last line of defence for a callback, receiver or thread body: an uncaught throwable there ends the whole app process, and the VPN service lives in it. The throwable is logged (SwallowLog) and [onFail] runs, so a caller can restore state or schedule a retry; nothing here hides a lost state silently. */
internal object Uncaught {
    inline fun guard(where: String, onFail: (Throwable) -> Unit = {}, block: () -> Unit) {
        try { block() } catch (e: Throwable) {
            com.ytfocus.app.proxy.SwallowLog.w(where, e)
            try { onFail(e) } catch (_: Throwable) {}
        }
    }
}
