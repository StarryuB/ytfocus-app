package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* The list of limits must say two things the README and the code already say: the filter covers one Android profile or user only, and another VPN
   app switches it off for good until the user presses Start. Both languages, as bullets in the list part (the first 20 lines are compared by DocParityTest,
   these two bullets come right after it, before the "Real phone" line). */
class KnownLimitsVpnScopeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun text(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val en by lazy { text("docs/KNOWN_LIMITS.md") }
    private val vi by lazy { text("docs/KNOWN_LIMITS.vi.md") }

    @Test fun englishListsTheProfileScope() {
        val l = en.lines().firstOrNull { it.startsWith("- **Work profile and other users.**") }
        assertNotNull("work profile bullet", l)
        assertTrue(l!!, l.contains("one VPN per profile") && l.contains("work profile"))
    }
    @Test fun englishListsTheOtherVpnApp() {
        val l = en.lines().firstOrNull { it.startsWith("- **Another VPN app.**") }
        assertNotNull("another VPN bullet", l)
        assertTrue(l!!, l.contains("does not start again by itself") && l.contains("\"Turn filter on\"") && l.contains("\"YTFocus filter stopped\""))
    }
    @Test fun vietnameseHasBothBulletsInTheSameOrder() {
        val iw = vi.lines().indexOfFirst { it.startsWith("- **H\u1ed3 s\u01a1 c\u00f4ng vi\u1ec7c v\u00e0 ng\u01b0\u1eddi d\u00f9ng kh\u00e1c.**") }
        val iv = vi.lines().indexOfFirst { it.startsWith("- **\u1ee8ng d\u1ee5ng VPN kh\u00e1c.**") }
        assertTrue("both vi bullets", iw >= 0 && iv > iw)
        val ew = en.lines().indexOfFirst { it.startsWith("- **Work profile and other users.**") }
        val ev = en.lines().indexOfFirst { it.startsWith("- **Another VPN app.**") }
        assertEquals(ew, iw); assertEquals(ev, iv)
    }
    @Test fun theyComeAfterTheComparedPart() {
        assertTrue(en.lines().indexOfFirst { it.startsWith("- **Work profile and other users.**") } >= 20)
    }
}
