package com.ytfocus.app.proxy

/** True while at least one YouTube host is passed through because the browser rejects our CA. Home shows the notice.
 *  Computed from the fail policy, so it clears when the tunnel window ends, with no handshake needed. */
object CaTrustState {
    @Volatile var policy: MitmFailPolicy? = null
    fun isPaused(nowMs: Long): Boolean = policy?.tunnelledHosts(nowMs)?.isNotEmpty() == true
    /** The CA is in the store: stop pausing, do not wait for the tunnel window to end. */
    fun onCaInstalled() { policy?.clear() }
    /** A periodic health check found the CA trusted: clear the pause now. [caTrusted] null (store unreadable) or false leaves the
     *  pause alone, so a CA that is really gone keeps pausing and keeps the notice. */
    fun recheck(caTrusted: Boolean?) { if (caTrusted == true) policy?.clear() }
    /** Home saw the CA store change: only a move from "not installed" to "installed" ends the pause (an unknown first reading or an unchanged store says nothing). */
    fun justInstalled(was: Boolean?, now: Boolean): Boolean = was == false && now
    /** The filter stopped: the next run starts with no pause. */
    fun onFilterStopped() { policy?.clear() }
    val paused: Boolean get() = isPaused(System.currentTimeMillis())
}
