package com.ytfocus.app.vpn

/** What to reset when the default network changes. Pooled and open sockets belong to the old network: left alone they hang until an idle limit (5 to 30 minutes for TCP flows). */
internal data class NetPlan(val dropOrigins: Boolean, val resetDns: Boolean, val closeUdp: Boolean, val resetTcp: Boolean, val resetProxyLive: Boolean)

internal object NetChange {
    /** [prev]: the default network until now (null at the first report), [now]: the new one (null when there is none). */
    fun plan(prev: Long?, now: Long?): NetPlan {
        val changed = prev != null && now != prev
        return NetPlan(dropOrigins = true, resetDns = true, closeUdp = changed, resetTcp = changed, resetProxyLive = changed)
    }
    /** onLost for a network that is no longer the default (the new one is already up) must not reset the new one's flows. */
    fun isStaleLost(lost: Long, current: Long?): Boolean = current != null && lost != current
}
