package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class CaInstalledTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val h = "www.youtube.com"
    @After fun reset() { CaTrustState.policy = null }

    @Test fun clearEndsThePauseAtOnce() {
        val p = MitmFailPolicy()
        repeat(3) { p.recordHandshakeFailure(h, it * 1000L) }
        assertTrue(p.shouldTunnel(h, 5_000))
        p.clear()
        assertFalse(p.shouldTunnel(h, 5_001))
        assertTrue(p.tunnelledHosts(5_001).isEmpty())
    }
    @Test fun afterClearThreeNewFailuresAreNeededAgain() {
        val p = MitmFailPolicy()
        repeat(3) { p.recordHandshakeFailure(h, it * 1000L) }
        p.clear()
        assertFalse(p.recordHandshakeFailure(h, 6_000))
        assertFalse(p.recordHandshakeFailure(h, 7_000))
        assertTrue(p.recordHandshakeFailure(h, 8_000))
    }
    @Test fun installingTheCaClearsThePausedNoticeAtOnce() {
        val p = MitmFailPolicy(); CaTrustState.policy = p
        repeat(3) { p.recordHandshakeFailure(h, System.currentTimeMillis()) }
        assertTrue(CaTrustState.paused)
        CaTrustState.onCaInstalled()
        assertFalse(CaTrustState.paused)
        assertFalse(p.shouldTunnel(h, System.currentTimeMillis()))
    }
    @Test fun onCaInstalledWithoutPolicyIsHarmless() { CaTrustState.policy = null; CaTrustState.onCaInstalled(); assertFalse(CaTrustState.paused) }
}
