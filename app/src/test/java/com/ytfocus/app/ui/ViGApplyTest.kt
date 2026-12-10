package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** G2c applied: the keyword syntax hint says "^" matches the start of a title or a channel name, like keywords_help. G2b applied in the 53-character form (the 62-character form needs 4 lines at 2.0 on 320 dp, over the Setup body cap of 3). */
class ViGApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun res(k: String) = Regex("""name="$k">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(file("src/main/res/values-vi/strings.xml"))!!.groupValues[1]

    @Test fun syntaxHintNamesChannelNames() {
        val s = res("topic_syntax_hint")
        assertTrue(s.startsWith("Đặt = trước để khớp nguyên từ, ^ để khớp đầu tiêu đề hoặc tên kênh. Thêm một dấu cách rồi !từ"))
        assertTrue(!s.contains("đầu tiêu đề."))
    }

    @Test fun setupStep4SaysAndroidDoesNotStopItByItself() {
        assertTrue(res("setup_b4") == "Đặt YTFocus là Không hạn chế để Android không tự tắt." && res("setup_b4").length <= 53)
    }

    @Test fun proposalsMarkG2bAndG2c() {
        val p = file("docs/vi-proposals.md")
        assertTrue(p.contains("G2b đã chọn và đã áp") && p.contains("G2c đã chọn và đã áp") && p.contains("G2a giữ nguyên"))
    }
}
