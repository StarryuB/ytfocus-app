package com.ytfocus.app.vpn

/** The stall rule of TcpBridge.sendData, free of Android: a shut client window ends a flow by the clock, never by a count of wake-ups (every ACK of the client wakes the wait). */
internal object ZeroWindow {
    /** True when the wait that started at [startNs] has lasted more than [limitMs] at [nowNs] (System.nanoTime values). */
    fun expired(startNs: Long, nowNs: Long, limitMs: Long): Boolean = (nowNs - startNs) / 1_000_000 > limitMs
}
