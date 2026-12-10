package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Status row says what N counts ("2 notices"), and the notices on the Status page are a polite live region. Text-based, like A11yAuditTest. */
class StatusA11yTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun dir(p: String) = listOf(File(p), File("app/$p")).first { it.exists() }

    @Test fun statusRowNeverShowsABareNumber() {
        val src = File(dir("src/main/java/com/ytfocus/app/ui"), "HomeScreen.kt").readText()
        assertTrue("Home Status row still shows a bare number", !src.contains("""value = "${'$'}more  ›""""))
    }

    @Test fun statusNoticesAreALiveRegion() {
        val src = File(dir("src/main/java/com/ytfocus/app/ui"), "HomeScreen.kt").readText()
        val page = src.substring(src.indexOf("fun StatusPage"))
        assertTrue("StatusPage notices lack LiveRegionMode.Polite", page.contains("LiveRegionMode.Polite"))
    }
}
