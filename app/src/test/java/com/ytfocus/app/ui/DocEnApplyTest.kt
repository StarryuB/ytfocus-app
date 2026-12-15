package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** the owner's wording decisions on the EN audit: grayed out, setup step 4 says the same in EN and VI, one name for the data saver, "toggles", "failed TLS handshakes". */
class DocEnApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun res(dir: String, key: String) = Regex("""name="$key">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(file("src/main/res/$dir/strings.xml"))!!.groupValues[1]
    private val readme = file("docs/GUIDE.md")
    private val notes = file("docs/RELEASE_NOTES_1.0.md")

    @Test fun grayedOut() {
        assertTrue(res("values", "cert_admin_hint").contains("grayed out"))
        assertTrue(readme.contains("grayed out"))
        for (t in listOf(file("src/main/res/values/strings.xml"), readme, notes)) assertTrue(!t.contains("greyed"))
    }

    /** The button on step 4 opens the app info page (fallback: ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS); the body says what to choose there, in both languages. */
    @Test fun stepFourBodyIsTheSameInBothLanguages() {
        assertEquals("Set YTFocus to Unrestricted so Android does not stop it.", res("values", "setup_b4"))
        assertEquals("Đặt YTFocus là Không hạn chế để Android không tự tắt.", res("values-vi", "setup_b4"))
        assertTrue(file("src/main/java/com/ytfocus/app/ui/SetupScreen.kt").contains("ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS"))
    }

    @Test fun dataSaverHasOneNameAndNamesYtfocus() {
        assertEquals("Trình tiết kiệm dữ liệu có thể chặn YTFocus.", res("values-vi", "attn_data_saver"))
        assertTrue(file("docs/RELEASE_NOTES_1.0.vi.md").contains("hiện \"Trình tiết kiệm dữ liệu có thể chặn YTFocus.\""))
        val bare = Regex("""(?<!Trình )(?<!trình )tiết kiệm dữ liệu""", RegexOption.IGNORE_CASE)
        for (p in listOf("docs/GUIDE.vi.md", "docs/RELEASE_NOTES_1.0.vi.md", "docs/RC_CHECKLIST.vi.md")) assertTrue("$p: ${bare.find(file(p))?.value}", !bare.containsMatchIn(file(p)))
    }

    @Test fun togglesNotSwitches() {
        assertTrue(!notes.contains("switch"))
        val lines = readme.lines().filter { it.contains("switch") }
        assertEquals("only the Android switch widget keeps the word: $lines", 1, lines.size)
        assertTrue(lines[0].contains("button or switch"))
        assertTrue(notes.contains("29 toggles that hide page elements") && notes.contains("The 29 toggles are tested only"))
    }

    @Test fun tlsHandshakes() {
        assertEquals(2, Regex("After 3 failed TLS handshakes in 5 minutes").findAll(notes).count())
        assertTrue(!notes.contains("failed secure connections"))
    }
}
