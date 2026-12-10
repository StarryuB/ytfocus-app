package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** coverage-next-4 (proxy part): PlainRelay.splitHostPort, lifted unchanged out of plainTarget to top level so
    unit tests reach it, and SlowGuards' guarded busy-marker tested through StallGuardOut's public behavior. */
class Next4ProxyGapsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /* ---- splitHostPort (proxy/PlainRelay.kt) ---- */

    @Test fun splitHostPort_plainHostAndPort() {
        assertEquals("example.com" to 80, splitHostPort("example.com"))
        assertEquals("example.com" to 80, splitHostPort("  example.com  "))
        assertEquals("example.com" to 8080, splitHostPort("example.com:8080"))
        assertEquals("example.com" to 80, splitHostPort("example.com:"))
    }

    @Test fun splitHostPort_bracketedV6() {
        assertEquals("::1" to 80, splitHostPort("[::1]"))
        assertEquals("2001:db8::1" to 443, splitHostPort("[2001:db8::1]:443"))
        assertNull(splitHostPort("[::1"))
        assertNull(splitHostPort("[::1]x"))
        assertNull(splitHostPort("[::1]:"))
    }

    @Test fun splitHostPort_badPortOrHostRefusesTheWholeAuthority() {
        assertNull(splitHostPort("host:0"))
        assertNull(splitHostPort("host:65536"))
        assertNull(splitHostPort("host:abc"))
        assertNull(splitHostPort("a:b:c"))
        assertNull(splitHostPort(":8080"))
        assertNull(splitHostPort(""))
    }

    /* ---- guarded, through StallGuardOut (proxy/SlowGuards.kt) ---- */

    /** An OutputStream that inspects its guard from inside the write call: deterministic busy=true, no threads. */
    private class ProbeOut(val onWrite: () -> Unit) : OutputStream() {
        val received = ByteArrayOutputStream()
        override fun write(b: Int) { received.write(b); onWrite() }
    }

    @Test fun guarded_stallFiresOnlyWhileBusyAndOnlyOnce() {
        var fired = 0
        lateinit var sg: StallGuardOut
        val inner = ProbeOut {
            sg.checkStalled(System.nanoTime() + 120_000L * 1_000_000) // busy and long past the stall: fires
            sg.checkStalled(System.nanoTime() + 120_000L * 1_000_000) // fired already: never twice
        }
        sg = StallGuardOut(inner, 120_000L) { fired++ }
        sg.write(65)
        assertEquals(65, inner.received.toByteArray()[0].toInt()) // the byte goes through untouched
        assertEquals(1, fired)
        sg.checkStalled(System.nanoTime() + 120_000L * 1_000_000) // the write ended: not busy, no fire
        assertEquals(1, fired)
    }

    @Test fun guarded_busyButNotYetStalledDoesNotFire() {
        var fired = 0
        lateinit var sg: StallGuardOut
        val inner = ProbeOut { sg.checkStalled(System.nanoTime()) } // busy but no time has passed
        sg = StallGuardOut(inner, 120_000L) { fired++ }
        sg.write(1)
        assertEquals(0, fired)
    }
}
