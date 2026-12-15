package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The VI docs follow the F1 strings: "danh sách lọc" for the reset button, "Phản hồi chưa được lọc: N" for the skipped JSON count. */
class ViApplyFDocsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()

    @Test fun readmeResetAndSkipped() {
        val r = file("docs/GUIDE.vi.md")
        assertTrue(r.contains("**Đặt lại danh sách lọc**: Màn hình chính > Ngôn ngữ > Đặt lại danh sách lọc xóa danh sách đã tải và quay về danh sách đóng gói trong ứng dụng."))
        assertTrue(r.contains("\"Phản hồi chưa được lọc: N\" cho các phản hồi JSON") && !r.contains("Bỏ qua lọc") && !r.contains("Đặt lại bộ lọc"))
    }
    @Test fun releaseNotesSkipped() {
        val n = file("docs/RELEASE_NOTES_1.0.vi.md")
        assertTrue(n.contains("\"Phản hồi chưa được lọc: N\" cho các phản hồi JSON") && !n.contains("Bỏ qua lọc"))
    }
}
