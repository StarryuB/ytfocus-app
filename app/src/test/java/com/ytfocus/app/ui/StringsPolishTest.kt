package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wording guards: EN/VI of the service notification channel say the same thing, and the show-only wording is natural VI. */
class StringsPolishTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun load(dir: String): Map<String, String> {
        val f = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        val re = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        return re.findAll(f.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }
    private val en = load("values")
    private val vi = load("values-vi")

    @Test fun runningChannelNamesMatch() {
        assertTrue("en channel must say running", en.getValue("notif_channel_running").contains("running"))
        assertTrue("vi channel must say chạy", vi.getValue("notif_channel_running").contains("chạy"))
    }
    @Test fun showOnChannelsViIsNatural() {
        val v = vi.getValue("t_showOnChannels")
        assertFalse("vi t_showOnChannels starts with awkward 'Chủ đề Chỉ'", v.startsWith("Chủ đề Chỉ"))
        assertTrue(v.contains("Chỉ hiện") && v.contains("kênh"))
    }
}
