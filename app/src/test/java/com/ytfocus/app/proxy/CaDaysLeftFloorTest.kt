package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ported from lane/ca-expired (739031be): the day count floors, so a CA that ended an hour ago is already expired (-1), not "0 days". */
class CaDaysLeftFloorTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val day = 86_400_000L
    @Test fun lessThanADayLeftIsZero() { assertEquals(0, caDaysLeftFrom(1_000_000L + day - 1, 1_000_000L)) }
    @Test fun exactlyOneDayIsOne() { assertEquals(1, caDaysLeftFrom(1_000_000L + day, 1_000_000L)) }
    @Test fun justExpiredIsMinusOne() { assertEquals(-1, caDaysLeftFrom(1_000_000L - 1, 1_000_000L)) }
    @Test fun anHourAfterTheEndIsStillMinusOne() { assertEquals(-1, caDaysLeftFrom(1_000_000L, 1_000_000L + 3_600_000L)) }
    @Test fun aDayAndAHourAfterIsMinusTwo() { assertEquals(-2, caDaysLeftFrom(1_000_000L, 1_000_000L + day + 3_600_000L)) }
    @Test fun expiredAndNotUnknown() { assertTrue(com.ytfocus.app.ui.caExpired(caDaysLeftFrom(1_000_000L - 1, 1_000_000L))) }
}
