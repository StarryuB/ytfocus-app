package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Wording choices the owner's list settled (docs/vi-wording-applied.md): one term per thing, "chạm" for the screen. */
class DocViWordingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val docs = listOf("docs/GUIDE.vi.md", "docs/RELEASE_NOTES_1.0.vi.md", "docs/RC_CHECKLIST.vi.md")

    @Test fun oneNameForTheWatchdog() {
        val all = docs.joinToString("\n") { file(it) }
        assertEquals("English gloss only at the first mention", 1, Regex("\\(watchdog\\)").findAll(all).count())
        assertTrue(file("docs/GUIDE.vi.md").contains("bộ canh chừng (watchdog)"))
        assertFalse(all.contains("watchdog (bộ canh chừng)"))
    }

    @Test fun staleWordsAreGone() {
        for (p in docs) for (s in listOf("bấm vào", "không bấm được", "ngân sách", "kết nối an toàn", "tên lớp của chúng", "Game và Drama", "**Filter list.**", "Cài chứng chỉ qua Settings", "Home feed đã đăng nhập"))
            assertTrue("$p still says \"$s\"", !file(p).contains(s))
    }

    @Test fun replacementsArePresent() {
        assertTrue(file("docs/GUIDE.vi.md").contains("chạm để mở cài đặt thông báo") && file("docs/GUIDE.vi.md").contains("**Danh sách lọc (filter list).**"))
        assertTrue(file("docs/RELEASE_NOTES_1.0.vi.md").contains("bắt tay TLS thất bại") && file("docs/RELEASE_NOTES_1.0.vi.md").contains("hạn mức bộ nhớ"))
    }
}
