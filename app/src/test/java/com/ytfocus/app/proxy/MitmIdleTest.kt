package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/** After the handshake the MITM socket must have a finite idle timeout, or abandoned keep-alive connections pin a thread forever. */
class MitmIdleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun idleTimeoutIsFiniteAndSane() {
        assertTrue(MITM_IDLE_MS in 10_000..600_000)
    }
}
