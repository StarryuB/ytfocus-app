package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Terms in the Vietnamese docs agree with values-vi/strings.xml: tone mark on the o (xóa, khóa, mã hóa), "ứng dụng" (not "app"), "Màn hình chính" (not "Home"), "phiên bản" (not "version"), "máy ảo" (not "emulator"), "DNS riêng tư". Numbers and code spans are unchanged (DocParityTest). */
class ViDocsWordingSweepTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val kl get() = file("docs/KNOWN_LIMITS.vi.md")
    private val rc get() = file("docs/RC_CHECKLIST.vi.md")
    /* the filter-list version is read from the shipped file, not pinned here: a hard-coded 15 went stale when the list
       moved to 17 and would have told the reader a wrong number (main, 2026-12-14) */
    private val fv get() = Regex("\"version\"\\s*:\\s*(\\d+)").find(file("filters/filters.json"))!!.groupValues[1]

    @Test fun toneMarkOnTheO() {
        assertTrue(!Regex("(?i)\\b(kho|ho|xo)á").containsMatchIn(kl) && !Regex("(?i)(mã )?hoá|xoá|khoá").containsMatchIn(kl))
        for (s in listOf("kênh mã hóa", "không xóa được bản ghi HTTPS", "Bộ lọc xóa bản ghi HTTPS", "khóa ECH", "**Xóa chủ đề.**", "Chủ đề bị xóa ngay", "chủ đề vẫn bị xóa", "một khóa ký dựng sẵn", "Lớp JSON (JsonFilter) xóa thẻ"))
            assertTrue("KNOWN_LIMITS.vi.md lacks: $s", kl.contains(s))
    }

    @Test fun knownLimitsSaysUngDungAndManHinhChinh() {
        assertTrue(!Regex("\\b[Aa]pp\\b").containsMatchIn(kl) && !kl.contains("Home có báo"))
        for (s in listOf("tiến trình của ứng dụng chết", "Ứng dụng khai báo USE_EXACT_ALARM", "bản ứng dụng mới", "heap của ứng dụng dưới khoảng 175 MiB", "heap của ứng dụng 128 MiB", "Màn hình chính có báo", "**DNS riêng tư ở chế độ tên máy chủ (strict).**"))
            assertTrue("KNOWN_LIMITS.vi.md lacks: $s", kl.contains(s))
        assertTrue(!kl.contains("Private DNS chế độ strict"))
    }

    @Test fun listVersionIsPhienBan() {
        assertTrue(file("docs/GUIDE.vi.md").contains("filters.json phiên bản "+fv) && !file("docs/GUIDE.vi.md").contains("filters.json version"))
        val n = file("docs/RELEASE_NOTES_1.0.vi.md")
        assertTrue(n.contains("trong bản này là phiên bản "+fv) && !n.contains("là version "))
    }

    @Test fun checklistSaysMayAoAndCaiDat() {
        assertTrue(!rc.contains("emulator") && !rc.contains("trong Settings"))
        for (s in listOf("Chỉ rig (máy ảo)", "kết quả máy ảo", "Chứng minh được máy ảo, không phải điện thoại", "kiểm trên máy ảo Android 14", "(máy ảo dùng Cromite)", "(máy ảo đăng xuất và bị bot check)", "Cài đặt > Pin > Mức sử dụng pin > YTFocus"))
            assertTrue("RC_CHECKLIST.vi.md lacks: $s", rc.contains(s))
    }
}
