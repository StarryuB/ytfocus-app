package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The "Filter paused for YouTube" state must end by itself once the CA is trusted: Home only sees the store change while it
 * is composed, so a CA installed while the app was killed or in the background left the pause on with filtering off
 * (clean install, 2026-12-13). The proxy now rechecks the store every 10 s while paused and clears the pause when the CA is
 * there. A CA that is really missing or unreadable keeps the pause, and the wizard's own transition still works.
 */
class CaPauseRecheckTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun trip(p: MitmFailPolicy) { repeat(3) { p.recordHandshakeFailure("m.youtube.com", 1_000L) } }

    @After
    fun detach() {
        CaTrustState.policy?.clear()
        CaTrustState.policy = null
    }

    @Test
    fun aPeriodicRecheckEndsThePauseWhenTheCaIsTrusted() {
        val p = MitmFailPolicy()
        CaTrustState.policy = p
        trip(p)
        assertTrue("three rejected handshakes pause the host", CaTrustState.isPaused(1_001L))
        CaTrustState.recheck(true)
        assertFalse("the health check clears the pause without waiting for the tunnel window", CaTrustState.isPaused(1_001L))
    }

    @Test
    fun aMissingOrUnreadableStoreKeepsThePause() {
        val p = MitmFailPolicy()
        CaTrustState.policy = p
        trip(p)
        CaTrustState.recheck(false)
        assertTrue("a CA that is not installed keeps the pause", CaTrustState.isPaused(1_001L))
        CaTrustState.recheck(null)
        assertTrue("a store that cannot be read keeps the pause", CaTrustState.isPaused(1_001L))
    }

    @Test
    fun theWizardTransitionStillClearsAndOnlyThatTransition() {
        val p = MitmFailPolicy()
        CaTrustState.policy = p
        trip(p)
        assertTrue("not installed -> installed is the transition Home watches", CaTrustState.justInstalled(false, true))
        assertFalse("an unknown first reading says nothing", CaTrustState.justInstalled(null, true))
        assertFalse("an unchanged store says nothing", CaTrustState.justInstalled(true, true))
        CaTrustState.onCaInstalled()
        assertFalse("the wizard path still ends the pause", CaTrustState.isPaused(1_001L))
    }

    @Test
    fun aLaterHandshakeFailurePausesAgain() {
        val p = MitmFailPolicy()
        CaTrustState.policy = p
        trip(p)
        CaTrustState.recheck(true)
        assertFalse(CaTrustState.isPaused(1_001L))
        repeat(3) { p.recordHandshakeFailure("m.youtube.com", 2_000L) }
        assertTrue("a CA that the browser still rejects pauses again instead of failing every load", CaTrustState.isPaused(2_001L))
    }
}

