package com.ytfocus.app.ui

import com.ytfocus.app.vpn.Browsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** README (EN/VI) says what the code and strings.xml say: browsers, the browser_missing line, one list of switches. */
class DocReadmeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun doc(p: String) = listOf(File("../$p"), File(p)).first { it.isFile }.readText()
    private fun res(d: String, k: String) = Regex("""name="$k">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        .find(listOf(File("src/main/res/$d/strings.xml"), File("app/src/main/res/$d/strings.xml")).first { it.isFile }.readText())!!.groupValues[1]
    private val en = doc("docs/GUIDE.md")
    private val vi = doc("docs/GUIDE.vi.md")

    @Test fun everyAllowedBrowserPackageIsListed() {
        for (p in Browsers.ALLOWED) { assertTrue("README.md $p", en.contains(p)); assertTrue("README.vi.md $p", vi.contains(p)) }
    }

    @Test fun browserMissingLineIsQuotedAsInTheApp() {
        assertTrue(en.contains(res("values", "browser_missing")))
        assertTrue(vi.contains(res("values-vi", "browser_missing")))
    }

    @Test fun noOldTwoBrowserClaims() {
        for (s in listOf("Chrome and Cromite only", "Neither Chrome nor Cromite", "Chrome Beta or Canary are not", "Only **Chrome**"))
            assertTrue("README.md: $s", !en.contains(s))
        for (s in listOf("Chrome Beta và Canary không", "Chỉ **Chrome**", "Chưa cài Chrome hay Cromite"))
            assertTrue("README.vi.md: $s", !vi.contains(s))
    }

    @Test fun oneBulletForTheHideSwitches() {
        assertEquals(1, en.lines().count { it.startsWith("- **Hide page elements**") })
        assertEquals(1, vi.lines().count { it.startsWith("- **Ẩn thành phần trang**") })
    }

    @Test fun switchNamesFollowStringsXml() {
        for (s in listOf("Explore and Trending", "like and share buttons", "Subscriptions as Home")) assertTrue(s, en.contains(s))
        for (s in listOf("Khám phá và Thịnh hành", "thích và chia sẻ", "làm Trang chủ")) assertTrue(s, vi.contains(s))
    }

    /** The VI release notes carry English placeholders for the coordinator: the word-swap must not touch them. */
    @Test fun englishPlaceholdersInViNotesAreIntact() {
        val t = doc("docs/RELEASE_NOTES_1.0.vi.md")
        assertTrue(!t.contains("the ứng dụng") && !t.contains("if the ứng dụng"))
    }
}
