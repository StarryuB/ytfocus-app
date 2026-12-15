package com.ytfocus.app.ui

import com.ytfocus.app.vpn.Browsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The guide says what the code and strings.xml say: browsers, the browser_missing line, one list of switches. */
class DocReadmeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun doc(p: String) = listOf(File("../$p"), File(p)).first { it.isFile }.readText()
    private fun res(d: String, k: String) = Regex("""name="$k">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        .find(listOf(File("src/main/res/$d/strings.xml"), File("app/src/main/res/$d/strings.xml")).first { it.isFile }.readText())!!.groupValues[1]
    private val en = doc("docs/GUIDE.md")

    @Test fun everyAllowedBrowserPackageIsListed() {
        for (p in Browsers.ALLOWED) assertTrue("docs/GUIDE.md $p", en.contains(p))
    }

    @Test fun browserMissingLineIsQuotedAsInTheApp() {
        assertTrue(en.contains(res("values", "browser_missing")))
    }

    @Test fun noOldTwoBrowserClaims() {
        for (s in listOf("Chrome and Cromite only", "Neither Chrome nor Cromite", "Chrome Beta or Canary are not", "Only **Chrome**"))
            assertTrue("README.md: $s", !en.contains(s))
    }

    @Test fun oneBulletForTheHideSwitches() {
        assertEquals(1, en.lines().count { it.startsWith("- **Hide page elements**") })
    }

    @Test fun switchNamesFollowStringsXml() {
        for (s in listOf("Explore and Trending", "like and share buttons", "Subscriptions as Home")) assertTrue(s, en.contains(s))
    }

}
