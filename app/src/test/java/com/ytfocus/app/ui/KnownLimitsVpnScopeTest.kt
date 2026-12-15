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
    @Test fun theyComeAfterTheComparedPart() {
        assertTrue(en.lines().indexOfFirst { it.startsWith("- **Work profile and other users.**") } >= 20)
    }
}
