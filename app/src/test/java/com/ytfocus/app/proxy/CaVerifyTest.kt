package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/ca-verify. "Installed" is decided by AndroidCAStore holding our exact cert bytes (CaInstall.scanStore), not by a handshake;
 * the handshake side is MitmFailPolicy (PAUSED). Gap: an unreadable store was reported as "not installed" (Home: "Certificate missing,
 * YouTube will not load") although nothing was learned. Wanted: a three-valued verdict, null when the store could not be read.
 * RED: CaInstall.verdict and isCaInstalledOrNull do not exist; SetupScreen does not show cert_admin_hint. NOT run.
 */
class CaVerifyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ours = byteArrayOf(1, 2, 3)

    @Test fun matchIsInstalledEvenWithOtherAliasErrors() {
        val s = CaInstall.scanStore(ours, listOf("a", "b")) { if (it == "a") throw IllegalStateException("x") else ours }
        assertEquals(true, CaInstall.verdict(s))
    }
    @Test fun noMatchAndNoErrorsIsNotInstalled() {
        val s = CaInstall.scanStore(ours, listOf("a", "b")) { byteArrayOf(9) }
        assertEquals(false, CaInstall.verdict(s))
    }
    @Test fun noMatchWithAReadErrorIsUnknownNotMissing() {
        val s = CaInstall.scanStore(ours, listOf("a", "b")) { if (it == "a") throw IllegalStateException("x") else byteArrayOf(9) }
        assertNull(CaInstall.verdict(s))
    }
    @Test fun anEmptyStoreIsUnknown() {
        assertNull(CaInstall.verdict(CaInstall.scanStore(ours, emptyList()) { null }))
    }
    @Test fun aRotatedCaIsNotMatchedByTheOldOne() {
        val s = CaInstall.scanStore(byteArrayOf(7, 7), listOf("user:old")) { ours }
        assertEquals(false, CaInstall.verdict(s))
    }

    private fun src(p: String) = File("src/main/java/com/ytfocus/app/$p").readText()
    @Test fun homeKeepsTheLastKnownStateWhenTheScanIsUnknown() {
        val t = src("ui/HomeScreen.kt")
        assertTrue(t.contains("isCaInstalledOrNull"))
        assertFalse("Home must not turn an unknown scan into false", Regex("""val inst = isCaInstalled\(""").containsMatchIn(t))
    }
    @Test fun setupWizardShowsTheAdminHintOnTheCaStep() {
        assertTrue(src("ui/SetupScreen.kt").contains("R.string.cert_admin_hint"))
    }
}
