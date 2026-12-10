package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** SrcPin.between is what the window-free pins rely on: it must cut from the first marker up to the next end marker, and fail loudly (not pass quietly) when either marker is gone. */
class SrcPinBetweenTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun failure(block: () -> Unit): String {
        try { block() } catch (e: AssertionError) { return e.message ?: "" }
        fail("expected an AssertionError")
        return ""
    }

    @Test fun cutsFromStartUpToButNotIncludingEnd() {
        assertEquals("afunx(){a;b;", SrcPin.between("zzafunx(){a;b;}yy", "afunx(){", "}"))
    }

    @Test fun theEndIsSearchedAfterTheStart() {
        assertEquals("start{x", SrcPin.between("}start{x}", "start{", "}"))
    }

    @Test fun aMissingStartMarkerFailsAndSaysWhich() {
        val m = failure { SrcPin.between("abc", "nope", "c") }
        assertTrue(m, m.contains("start marker not found") && m.contains("nope"))
    }

    @Test fun aMissingEndMarkerFailsEvenWhenItIsBeforeTheStart() {
        val m = failure { SrcPin.between("end start", "start", "end") }
        assertTrue(m, m.contains("end marker not found") && m.contains("end"))
    }
}
