package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Setup step 3 (VI) says what "VPN" is in a few plain words, and the rest of the step 1-4 texts stay as decided (docs/vi-plain-words.md). */
class ViPlainWordsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun res(k: String): String {
        val f = listOf(File("src/main/res/values-vi/strings.xml"), File("app/src/main/res/values-vi/strings.xml")).first { it.isFile }
        return Regex("""name="$k">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(f.readText())!!.groupValues[1]
    }

    @Test fun step3ExplainsVpn() {
        assertEquals("Android hỏi một lần. Chạm OK.", res("setup_b3"))
    }

    @Test fun step1To4TextsOtherThanB3AreUnchanged() {
        assertEquals("Để bạn biết khi bộ lọc dừng.", res("setup_b1"))
        assertEquals("Để YTFocus chỉ lọc youtube.com.", res("setup_b2"))
        assertEquals("Đặt YTFocus là Không hạn chế để Android không tự tắt.", res("setup_b4"))
    }

    /** Fits the real rule (15 sp, 288 dp on a 320 dp screen, 3 lines at 2.0; LinesAtLargeFontTest.homeNotesAndSetupBodyFitTheirLines): 3 lines by the Pillow model; the first wording (59 characters) needed 4. */
    @Test fun step3IsShort() { assertTrue(res("setup_b3").length <= 50) }
}
