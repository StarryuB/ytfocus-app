package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class UiStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun aStartThatWorksReturnsTrueAndNeverCallsTheRefusal() {
        var refused = 0
        assertTrue(UiStart.call({ }, { refused++ })); assertEquals(0, refused)
    }
    @Test fun anIllegalStateExceptionIsARefusalNotACrash() {
        var got: Exception? = null
        assertFalse(UiStart.call({ throw IllegalStateException("not allowed") }, { got = it }))
        assertTrue(got is IllegalStateException)
    }
    @Test fun aSecurityExceptionIsARefusalToo() { assertFalse(UiStart.call({ throw SecurityException("x") }, { })) }
    @Test fun aRefusalHandlerThatThrowsDoesNotEscape() { assertFalse(UiStart.call({ throw IllegalStateException() }, { throw RuntimeException("again") })) }
    @Test fun anErrorIsNotSwallowed() { try { UiStart.call({ throw OutOfMemoryError() }, { }); fail() } catch (_: OutOfMemoryError) { } }
}
