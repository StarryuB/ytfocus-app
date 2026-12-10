package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowsersTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun chromeChannelsAndCromiteAreAllowed() {
        for (p in listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.cromite.cromite"))
            assertTrue("missing $p", p in Browsers.ALLOWED)
    }
    @Test fun everyAllowedBrowserIsInManifestQueries() {
        val m = File("src/main/AndroidManifest.xml").readText().replace(Regex("\\s+"), "")
        for (p in Browsers.ALLOWED)
            assertTrue("no <queries> entry for $p", m.contains("<packageandroid:name=\"$p\"/>"))
    }
    @Test fun serviceUsesTheSharedList() {
        val s = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().replace(Regex("\\s+"), "")
        assertTrue(s.contains("(pkginBrowsers.ALLOWED)"))
        assertTrue(!s.contains("ALLOWED_BROWSERS"))
    }
}
