package com.ytfocus.app.vpn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun startsWhenTheUserLeftTheFilterOn() {
        assertTrue(AutoStart.shouldStart(wantOn = true, running = false, setupDone = true))
    }

    @Test fun neverStartsWhileItAlreadyRuns() {
        assertFalse(AutoStart.shouldStart(wantOn = true, running = true, setupDone = true))
    }

    @Test fun aStopIsRemembered() {
        assertFalse(AutoStart.shouldStart(wantOn = false, running = false, setupDone = true))
    }

    @Test fun theFirstOpenAfterSetupStartsLikeAnyOther() {
        assertTrue(AutoStart.shouldStart(wantOn = null, running = false, setupDone = true))
    }

    @Test fun aStopStillWinsOverTheFirstOpen() {
        assertFalse(AutoStart.shouldStart(wantOn = false, running = false, setupDone = true))
    }

    @Test fun nothingStartsBeforeSetupFinished() {
        assertFalse(AutoStart.shouldStart(wantOn = true, running = false, setupDone = false))
    }
}
