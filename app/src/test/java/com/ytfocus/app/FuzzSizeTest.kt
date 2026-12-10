package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Test

class FuzzSizeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun defaultIs3000() = assertEquals(3000, FuzzSize.parse(null, null))
    @Test fun propertyWinsOverEnvironment() = assertEquals(50000, FuzzSize.parse("50000", "10"))
    @Test fun environmentUsedWhenNoProperty() = assertEquals(120, FuzzSize.parse(null, " 120 "))
    @Test fun garbageZeroAndNegativeAreIgnored() {
        assertEquals(3000, FuzzSize.parse("abc", ""))
        assertEquals(3000, FuzzSize.parse("0", "-5"))
        assertEquals(77, FuzzSize.parse("x", "77"))
    }
    @Test fun customDefaultIsHonoured() = assertEquals(9, FuzzSize.parse(null, null, 9))
}
