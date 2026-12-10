package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vietnamese strings TalkBack speaks (state, step, reason and row-name strings): short, no symbols that read badly aloud, no abbreviations, the glossary's words. */
class ViA11ySpokenTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val xml get() = file("src/main/res/values-vi/strings.xml")
    private val keys = listOf("setup_step_of", "a11y_expanded", "a11y_collapsed", "topic_on_named", "topic_on_disabled", "t_ignored_reason", "preset_state_added", "preset_state_add",
        "cert_state_ok", "cert_state_attention", "cert_state_checking", "always_on_on", "always_on_off", "topic_counts", "topic_on", "topic_off", "topic_empty")
    private fun text(k: String): List<String> = Regex("<(?:string|plurals) name=\"$k\"[^>]*>(.*?)</(?:string|plurals)>", RegexOption.DOT_MATCHES_ALL).find(xml)!!.groupValues[1]
        .let { b -> if (b.contains("<item")) Regex("<item[^>]*>(.*?)</item>").findAll(b).map { it.groupValues[1] }.toList() else listOf(b) }

    @Test fun stepIsSpokenAsWordsInOrder() {
        assertEquals(listOf("Bước %1\$d trong %2\$d"), text("setup_step_of"))
        assertTrue(file("src/main/java/com/ytfocus/app/ui/SetupScreen.kt").contains("R.string.setup_step_of, minOf(step, SetupFlow.STEPS), SetupFlow.STEPS"))
    }

    @Test fun spokenStringsAreShortAndReadAloudCleanly() {
        for (k in keys) for (t in text(k)) {
            assertTrue("$k too long: $t", t.split(" ").size <= 12)
            assertTrue("$k has a symbol that reads badly aloud: $t", !Regex("[/&~≈→><|*_^]|…|\\.\\.\\.").containsMatchIn(t))
            assertTrue("$k banned word: $t", !Regex("(?<!\\w)(bấm|app|vd|tr\\.)(?!\\w)").containsMatchIn(t))
        }
    }

    @Test fun usesTheGlossaryWordsAndToneMarks() {
        for (k in keys) for (t in text(k)) assertTrue("$k uses a word the glossary replaced: $t", !Regex("khoá|hoá|toán chứng|chứng nhận|chủ điểm|bộ lọc YTFocus").containsMatchIn(t))
        assertTrue(text("topic_on_named").single().contains("chủ đề") && text("t_ignored_reason").single().contains("Kênh đăng ký"))
    }
}
