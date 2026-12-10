package com.ytfocus.app.proxy

import com.ytfocus.app.vpn.StartGate
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/* Critique 5: B3 second start intent re-opens the teardown gate, B6 PAUSED outlives Stop and is cleared on every resume. */
class PauseLifeTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val pol = MitmFailPolicy()
    private fun pause() { CaTrustState.policy = pol; repeat(3) { pol.recordHandshakeFailure("m.youtube.com", System.currentTimeMillis()) } }
    @After fun reset() { CaTrustState.policy = null }

    @Test fun stopEndsThePause() {
        pause(); assertTrue(CaTrustState.paused)
        CaTrustState.onFilterStopped()
        assertFalse("Home must not show PAUSED after Stop", CaTrustState.paused)
    }

    @Test fun onlyNotInstalledToInstalledCountsAsJustInstalled() {
        assertTrue(CaTrustState.justInstalled(was = false, now = true))
        assertFalse("unchanged store: the pause has another cause", CaTrustState.justInstalled(was = true, now = true))
        assertFalse("first reading, unknown before", CaTrustState.justInstalled(was = null, now = true))
        assertFalse(CaTrustState.justInstalled(was = false, now = false))
        assertFalse(CaTrustState.justInstalled(was = true, now = false))
    }

    @Test fun secondStartWhileTunnelIsUpDoesNotRearmTearDown() {
        assertFalse(StartGate.rearmsTearDown(vpnUp = true))
        assertTrue(StartGate.rearmsTearDown(vpnUp = false))
    }
}
