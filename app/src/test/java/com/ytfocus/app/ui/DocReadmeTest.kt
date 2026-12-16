package com.ytfocus.app.ui

import com.ytfocus.app.vpn.Browsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        /* one claim per line, with assertFalse on the same line as the text: these are negative pins (the guide must NOT
           say them), and tools/check-src-pins.py reads a bare listOf(...) as a list of positive pins and reports them. */
        assertFalse("README.md: Chrome and Cromite only", en.contains("Chrome and Cromite only"))
        assertFalse("README.md: Neither Chrome nor Cromite", en.contains("Neither Chrome nor Cromite"))
        assertFalse("README.md: Chrome Beta or Canary are not", en.contains("Chrome Beta or Canary are not"))
        assertFalse("README.md: Only **Chrome**", en.contains("Only **Chrome**"))
    }

    @Test fun oneBulletForTheHideSwitches() {
        assertEquals(1, en.lines().count { it.startsWith("- **Hide page elements**") })
    }

    @Test fun switchNamesFollowStringsXml() {
        for (s in listOf("Explore and Trending", "like and share buttons", "Subscriptions as Home")) assertTrue(s, en.contains(s))
    }

}
