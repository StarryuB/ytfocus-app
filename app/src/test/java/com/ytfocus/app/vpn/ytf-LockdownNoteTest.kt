package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class LockdownNoteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun showsOnlyWhenLockdownRecordedAndFilterOffAndNotRetrying() {
        assertTrue(LockdownNote.show(lockdown = true, running = false, watchdogArmed = false))
        assertFalse("filter running", LockdownNote.show(true, running = true, watchdogArmed = false))
        assertFalse("no lockdown recorded", LockdownNote.show(false, running = false, watchdogArmed = false))
        assertFalse("watchdog still retrying", LockdownNote.show(true, running = false, watchdogArmed = true))
    }
}
