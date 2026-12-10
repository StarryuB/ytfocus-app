package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** RC_CHECKLIST.vi.md names the app's own Vietnamese items (Màn hình chính, Chủ đề, Từ khóa, VPN luôn bật, DNS riêng tư, Danh sách lọc) instead of the EN labels; A2 of docs/vi-proposals.md applied (shorter release-notes sentence). No number, code span or EN change. */
class ViRcChecklistReadApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val c: String by lazy { file("docs/RC_CHECKLIST.vi.md") }
    private fun has(vararg s: String) { for (x in s) assertTrue("RC_CHECKLIST.vi.md lacks: $x", c.contains(x)) }
    private fun not(vararg s: String) { for (x in s) assertTrue("RC_CHECKLIST.vi.md still has: $x", !c.contains(x)) }

    @Test fun filterListWord() { has("Danh sách lọc: kiểm bây giờ"); not("danh sách bộ lọc", "Danh sách bộ lọc") }
    @Test fun headingAndSoakWords() { has("## 3. Phiên bản", "lỗi P1 mở 0", "khởi động lại ngoài kế hoạch 0"); not("## 3. Version", "bug P1", "ngoài ý muốn") }
    @Test fun appItemNamesInTheTalkBackChecks() {
        has("- [ ] Màn hình chính: chạm nút chính", "Màn hình chính, ghi chú DNS riêng tư: bật bộ lọc khi DNS riêng tư ở chế độ tên máy chủ (strict)",
            "Màn hình chính: từ chối hộp thoại VPN", "Màn hình chính, hàng chứng chỉ:", "Màn hình chính, VPN luôn bật: bật", "ghi chú \"Mạng bị chặn khi bộ lọc tắt\" được đọc",
            "Trình hướng dẫn cài đặt (`adb", "Màn hình Chứng chỉ:", "Trình sửa chủ đề: chạm Xóa chủ đề một lần: chủ đề bị xóa ngay", "chủ đề quay lại")
        not("- [ ] Home", "Private DNS", "Home, Always-on", "ghi chú lockdown", "Màn hình Certificate", "Trình sửa topic", "topic bị xóa", "topic quay lại")
    }
    @Test fun androidPathIsVietnamese() { has("Gỡ CA (Android 11 đến 13: Cài đặt > Bảo mật > Mã hóa và thông tin xác thực > Thông tin xác thực người dùng; Android 14 trở lên: Cài đặt > Bảo mật và quyền riêng tư > Các chế độ khác về bảo mật và quyền riêng tư > Mã hóa và thông tin xác thực > Thông tin xác thực người dùng"); not("Encryption & credentials") }
    @Test fun phoneChecksNameTheScreens() {
        has("A6 VPN luôn bật và", "đi theo trình hướng dẫn cài đặt", "Chủ đề áp dụng lên Màn hình chính", "giữ nguyên từ khóa, chủ đề, chứng chỉ", "ghi lại từ Màn hình chính số trên Ẩn thành phần trang",
            "Rồi mở YTFocus từ Màn hình chính:", "xác nhận Màn hình chính hiện đang chạy", "Màn hình chính hiện phiên bản danh sách mới")
        not("Always-on VPN và", "wizard", "Topics áp dụng", "giữ nguyên keywords")
    }
    @Test fun telexChecksNameTheScreens() {
        has("Trang Từ khóa (Màn hình chính > Chặn theo từ khóa)", "Tương tự trong một chủ đề (Chủ đề > một chủ đề > ô Từ khóa)", "Lặp lại ở ô Tên và Kênh", "trang từ khóa đang mở")
        not("Home > Block by keyword", "Topics > một topic", "ô Name và Channels", "trang keyword")
    }
    @Test fun a2ReleaseNotesSentenceIsShorter() {
        val n = file("docs/RELEASE_NOTES_1.0.vi.md")
        assertTrue(n.contains("Sau 3 lần bắt tay TLS thất bại trong 5 phút cho một máy chủ, bộ lọc cho máy chủ đó đi qua mà không lọc trong 5 phút (rồi 10, 20, 40 và 60 phút nếu lỗi vẫn tiếp diễn)."))
        assertTrue(Regex("Trình duyệt chưa tin\\. Chạm để sửa\\.").findAll(n).count() == 1)
    }
    @Test fun proposalsFileClosesA1AndA2() {
        val p = file("docs/vi-proposals.md")
        assertTrue(p.contains("A1 đã đóng") && p.contains("A2 đã áp"))
    }
}
