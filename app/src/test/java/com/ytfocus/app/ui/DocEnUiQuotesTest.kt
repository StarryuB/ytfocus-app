package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** EN docs quote the app's own words: exact values/strings.xml text, and no label or file name the code does not have. */
class DocEnUiQuotesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun res(k: String) = Regex("""name="$k"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(file("src/main/res/values/strings.xml"))!!.groupValues[1].replace("\\'", "'").replace("\\\"", "\"")

    @Test fun toggleNamesInReadmeAreTheRealLabels() {
        val readme = file("docs/GUIDE.md")
        for (k in listOf("t_hideMoreFromYouTube", "t_hideChannelBar", "t_hideInaptShelves", "t_redirectHomeToSubs")) assertTrue("README lacks $k = ${res(k)}", readme.contains(res(k)))
        for (k in listOf("blocks_group_feed", "blocks_group_watch", "blocks_group_comments", "blocks_group_promos", "blocks_group_app")) assertTrue("README lacks $k = ${res(k)}", readme.contains(res(k) + ":"))
    }

    @Test fun deleteAndKeywordNotesAreAsTheAppSaysThem() {
        assertTrue(res("topic_deleted") == "Deleted %1\$s")
        assertTrue(res("kw_truncated").replace("%1\$d", "2000").replace("%2\$d", "200").let { file("docs/device-checks.md").contains(it) && file("docs/RC_CHECKLIST.md").contains(it) })
    }

    @Test fun staleWordingIsGone() {
        val stale = listOf("Tap again to delete", "Wait 6 seconds", "YTFocus-CA.pem", "Deleted: ", "Open Subscriptions instead of Home", "Hide channel and Subscribe button", "\"More from YouTube\" on the desktop site", "too many lines")
        for (p in listOf("docs/GUIDE.md", "docs/RELEASE_NOTES_1.0.md", "docs/RC_CHECKLIST.md", "docs/device-checks.md", "docs/HEX-DESIGN.md", "docs/KNOWN_LIMITS.md", "docs/toggle-status.md"))
            for (s in stale) assertTrue("$p still says \"$s\"", !file(p).contains(s))
    }

    @Test fun certificateFileNameHasTheHash() {
        assertTrue(file("src/main/java/com/ytfocus/app/proxy/CaInstall.kt").contains("YTFocus-CA-"))
        assertTrue(file("docs/GUIDE.md").contains("YTFocus-CA-<hash>.pem"))
    }
}
