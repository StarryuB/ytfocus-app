package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vietnamese alert_*, attn_*, status_* and setup_* strings read as a 16-year-old would: a plain result, a next step where the user must act, no unexplained jargon. */
class ViErrorMessagesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val strings: Map<String, String> get() {
        val x = file("src/main/res/values-vi/strings.xml")
        val one = Regex("<string name=\"((?:alert|attn|status|setup)_[a-z0-9_]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(x).map { it.groupValues[1] to it.groupValues[2] }
        val many = Regex("<plurals name=\"((?:alert|attn|status|setup)_[a-z0-9_]+)\">(.*?)</plurals>", RegexOption.DOT_MATCHES_ALL).findAll(x)
            .flatMap { m -> Regex("<item[^>]*>(.*?)</item>").findAll(m.groupValues[2]).map { m.groupValues[1] to it.groupValues[1] } }
        return (one + many).toMap()
    }
    private val words = { s: String -> s.split(Regex("\\s+")).filter { it.isNotBlank() }.size }

    @Test fun alertsAreShortAndSayWhatToDo() {
        val a = strings.filterKeys { it.startsWith("alert_") }
        assertTrue(a.size >= 10)
        for ((k, v) in a) {
            if (k.endsWith("_title")) assertTrue("$k title too long: $v", words(v) <= 5)
            if (k.endsWith("_text")) assertTrue("$k needs a next step (Chạm or Hãy): $v", v.contains("Chạm") || v.contains("Hãy"))
            if (k.endsWith("_text")) assertTrue("$k too long: $v", words(v) <= 32)
        }
    }

    @Test fun attentionAndStatusNotesAreShort() {
        for ((k, v) in strings.filterKeys { it.startsWith("attn_") || it.startsWith("status_") }) assertTrue("$k too long: $v", words(v) <= 22)
    }

    @Test fun noBannedWordsAndNoUnlistedJargon() {
        val ok = setOf("VPN", "IPv4", "IPv6", "DNS", "ECH", "OK", "YTFocus", "YouTube", "CA", "Wi-Fi", "Chrome", "Cromite", "Android", "Automatic")
        for ((k, v) in strings) {
            assertTrue("$k uses a banned word: $v", !Regex("(?<!\\w)(bấm|app)(?!\\w)").containsMatchIn(v))
            for (t in Regex("[A-Za-z][A-Za-z0-9-]*").findAll(v.replace("\\n", " ")).map { it.value }.filter { w -> w.count { it.isUpperCase() } >= 2 || w.any { it.isDigit() } }) assertTrue("$k has jargon not listed: $t", t in ok || t.startsWith("%"))
        }
    }
}
