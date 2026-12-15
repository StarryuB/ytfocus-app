package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/browsers2 + lane/rc-browsers. Decision (owner, via main): Chrome Beta, Dev and Canary are filtered browsers too, and
 * the workstream then added Brave, Edge, Vivaldi, Samsung Internet, Opera and Firefox. The catalog (Browsers.ALLOWED), the
 * manifest <queries> (package visibility for isUsableBrowser) and the browser_missing text must agree.
 */
class BrowserListTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val manifest get() = File("src/main/AndroidManifest.xml").readText()
    private fun str(dir: String) = Regex("""name="browser_missing">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        .find(File("src/main/res/$dir/strings.xml").readText())?.groupValues?.get(1) ?: ""

    @Test fun listHasEverySupportedBrowser() {
        assertEquals(setOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.cromite.cromite",
            "com.brave.browser", "com.microsoft.emmx", "com.vivaldi.browser", "com.sec.android.app.sbrowser", "com.opera.browser",
            "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix"), Browsers.ALLOWED.toSet())
        assertEquals("no duplicates", Browsers.ALLOWED.size, Browsers.ALLOWED.toSet().size)
    }
    @Test fun manifestQueriesMatchTheList() {
        val q = Regex("""<queries>(.*?)</queries>""", RegexOption.DOT_MATCHES_ALL).find(manifest)!!.groupValues[1]
        val pk = Regex("""<package android:name="([^"]+)"""").findAll(q).map { it.groupValues[1] }.toSet()
        assertEquals(Browsers.ALLOWED.toSet(), pk)
    }
    /** The list is the user's choice now, so the line names no brand: it says nothing is installed or nothing is turned on. */
    @Test fun missingTextSaysNoBrowserIsUsableInBothLanguages() {
        assertTrue(str("values").contains("No browser YTFocus can filter is installed"))
        assertTrue(str("values-vi").contains("Chưa cài trình duyệt nào YTFocus lọc được"))
        for (d in listOf("values", "values-vi")) assertTrue("$d names a brand", !str(d).contains("Cromite"))
    }
    @Test fun cromiteHintAlsoSaysTurnOffSecureDns() {
        for (d in listOf("values", "values-vi")) {
            val x = Regex("""name="cert_cromite_hint">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(File("src/main/res/$d/strings.xml").readText())!!.groupValues[1]
            val needle = if (d == "values") "secure DNS" else "DNS bảo mật"
            assertTrue("$d: $x", x.contains(needle, ignoreCase = true))
        }
    }
    @Test fun docsSayTheRigIsNotStockCromite() {
        val t = File("../docs/BROWSERS.md").readText()
        assertTrue(t.contains("c43") && t.contains("c44") && t.contains("AllowUserCertificates,AsyncDns") && t.contains("not stock"))
    }
}
