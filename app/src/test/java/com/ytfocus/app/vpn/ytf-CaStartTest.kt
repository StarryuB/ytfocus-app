package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class CaStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun readableCaIsUsable() { var n = 0; assertTrue(StartGate.caUsable { n++ }); assertEquals(1, n) }
    @Test fun ioErrorFromTheCaIsCaughtNotThrown() { assertFalse(StartGate.caUsable { throw java.io.IOException("read failed") }) }
    @Test fun anyStartupExceptionIsCaught() { assertFalse(StartGate.caUsable { throw IllegalStateException("x") }) }
}
