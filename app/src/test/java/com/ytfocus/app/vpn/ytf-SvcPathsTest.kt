package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class WatchdogBackoffTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val min = 60_000L
    @Test fun firstRetryAfterOneMinuteThenDoubles() {
        assertEquals(1 * min, WatchdogBackoff.delayMs(1))
        assertEquals(2 * min, WatchdogBackoff.delayMs(2))
        assertEquals(4 * min, WatchdogBackoff.delayMs(3))
        assertEquals(8 * min, WatchdogBackoff.delayMs(4))
    }
    @Test fun capsAtTenMinutes() {
        assertEquals(10 * min, WatchdogBackoff.delayMs(5))
        assertEquals(10 * min, WatchdogBackoff.delayMs(50))
        assertEquals(10 * min, WatchdogBackoff.delayMs(Int.MAX_VALUE))
    }
    @Test fun zeroOrNegativeIsTheBaseInterval() {
        assertEquals(1 * min, WatchdogBackoff.delayMs(0))
        assertEquals(1 * min, WatchdogBackoff.delayMs(-3))
    }
}

class ConsentDisarmTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun missingConsentDisarmsTheWatchdog() { assertTrue(StartGate.disarmsWatchdogForConsent(consentMissing = true)) }
    @Test fun grantedConsentKeepsIt() { assertFalse(StartGate.disarmsWatchdogForConsent(consentMissing = false)) }
}

class NotifNoteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun runningWithNotificationsOffShowsTheNote() { assertTrue(NotifNote.show(enabled = false, running = true)) }
    @Test fun notificationsOnShowsNothing() { assertFalse(NotifNote.show(enabled = true, running = true)) }
    @Test fun stoppedFilterShowsNothing() { assertFalse(NotifNote.show(enabled = false, running = false)) }
}
