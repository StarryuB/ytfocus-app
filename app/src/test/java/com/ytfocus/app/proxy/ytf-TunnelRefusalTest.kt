package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* Critique R10: a refused tunnel must be counted, and logged without flooding. */
class TunnelRefusalTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun refusalsAreCounted() {
        val l = TunnelLimiter(1)
        assertEquals(1, l.noteRefused()); assertEquals(2, l.noteRefused()); assertEquals(3, l.noteRefused())
        assertEquals(3, l.refused)
    }
    @Test fun logsTheFirstFewAndEveryHundredth() {
        assertTrue(shouldLogRefusal(1)); assertTrue(shouldLogRefusal(5))
        assertFalse(shouldLogRefusal(6)); assertFalse(shouldLogRefusal(99))
        assertTrue(shouldLogRefusal(100)); assertTrue(shouldLogRefusal(200)); assertFalse(shouldLogRefusal(201))
    }
}
