package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

class CaHealthTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun healthyShowsNothing() { assertEquals(CaNote.NONE, caNote(true, 400, false)) }
    @Test fun notCheckedYetShowsNothing() { assertEquals(CaNote.NONE, caNote(null, 400, false)) }
    @Test fun missingCaIsReported() { assertEquals(CaNote.MISSING, caNote(false, 400, false)) }
    @Test fun missingBeatsEverything() { assertEquals(CaNote.MISSING, caNote(false, 3, true)) }
    @Test fun rejectedHandshakesShowPaused() { assertEquals(CaNote.PAUSED, caNote(true, 400, true)) }
    @Test fun thirtyDaysLeftWarns() { assertEquals(CaNote.EXPIRING, caNote(true, 30, false)) }
    @Test fun thirtyOneDaysDoesNotWarn() { assertEquals(CaNote.NONE, caNote(true, 31, false)) }
    @Test fun expiredWarns() { assertEquals(CaNote.EXPIRING, caNote(true, -2, false)) }
    @Test fun pausedBeatsExpiring() { assertEquals(CaNote.PAUSED, caNote(true, 5, true)) }
}
