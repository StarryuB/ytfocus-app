package com.ytfocus.app.vpn

/** How long a flow may stay silent in both directions before the bridge resets it. */
internal object IdlePolicy {
    /** YouTube names keep the short limit; anything else (websocket, long poll) gets the long one. */
    fun limitMs(sni: String?, ytMs: Int, otherMs: Int): Int = if (sni != null && YtIpSet.isYtName(sni)) ytMs else otherMs
}

/** How a TCP flow with a TLS ClientHello reaches its origin. */
internal enum class FlowRoute {
    PROXY, DIRECT;
    companion object {
        /** [sni] is the name in the ClientHello (null when absent); [mitm] is whether we decrypt that host. */
        fun of(sni: String?, mitm: Boolean): FlowRoute = if (sni != null && mitm) PROXY else DIRECT
    }
}
