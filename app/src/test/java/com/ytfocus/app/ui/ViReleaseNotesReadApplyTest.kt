package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** RELEASE_NOTES_1.0.vi.md read as an end user: wording and meaning fixes, no number, code span or EN change. */
class ViReleaseNotesReadApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val n: String by lazy { listOf(File("docs/RELEASE_NOTES_1.0.vi.md"), File("../docs/RELEASE_NOTES_1.0.vi.md"), File("app/docs/RELEASE_NOTES_1.0.vi.md")).first { it.isFile }.readText() }
    private fun has(vararg s: String) { for (x in s) assertTrue("lacks: $x", n.contains(x)) }
    private fun not(vararg s: String) { for (x in s) assertTrue("still has: $x", !n.contains(x)) }

    @Test fun filterListOneWord() { has("Danh sách lọc được tải riêng với ứng dụng, xác minh bằng chữ ký, có bản đóng gói sẵn làm dự phòng."); not("Bộ quy tắc lọc", "bản dựng sẵn") }
    @Test fun statusCountFollowsTheNewLabel() { has("số phản hồi JSON chưa được lọc"); not("bị bỏ qua lọc") }
    @Test fun relayAndForegroundServiceExplained() {
        has("Bộ chuyển tiếp (relay) không bao giờ chuyển", "dịch vụ VPN chạy nền (foreground service) khởi động được")
        not("Relay không bao giờ", "VPN foreground service")
    }
    @Test fun dnsLineKeepsUnencryptedAndAllSites() { has("bằng DNS thường, không mã hóa (UDP và TCP), cho mọi trang, không chỉ YouTube;") }
    @Test fun appIgnoresUnsignedList() { has("ứng dụng bỏ qua nó"); not("máy bỏ qua nó") }
    @Test fun alarmLine() { has("một báo thức chính xác (exact alarm) để tự khởi động lại", "mỗi 60 giây", "khi bật \"Chặn các đường kết nối không qua VPN\"."); not("một exact alarm", "bật chặn kết nối không qua VPN") }
    @Test fun dataSaverExceptionList() { has("khi YTFocus chưa nằm trong danh sách ngoại lệ"); not("YTFocus không được cho phép") }
    @Test fun unfilteredPagesMeaning() {
        has("dùng hết hạn mức bộ nhớ, hoặc có dữ liệu trang mà bộ lọc không sửa được")
        not("hết hạn mức bộ nhớ, hoặc có dữ liệu bộ lọc")
        assertTrue(!Regex("(?<!dùng )hết hạn mức").containsMatchIn(n))
    }
    @Test fun toggleNamesAreTheUiNames() { has("(Shorts, Thông báo, Khám phá, Chú thích)", "công tắc \"Ẩn mục gợi ý khi tìm\" tắt theo mặc định"); not("Ẩn kệ trong tìm kiếm", "(Trang chủ, Shorts") }
    @Test fun samsungPath() { has("tắt Tự động chặn (Auto Blocker) tại Cài đặt > Bảo mật và quyền riêng tư > Tự động chặn rồi cài lại"); not("(Auto Blocker) (Cài đặt") }
}
