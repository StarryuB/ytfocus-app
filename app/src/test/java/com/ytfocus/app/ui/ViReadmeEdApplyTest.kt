package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** the owner's call (through Main): clear wording fixes in README.vi.md (docs/vi-proposals.md section E: E1 to E9, E15) and the new VI notification titles in its two quotes. Wording only: numbers, code spans and quoted phrases are the ones the EN README has. */
class ViReadmeEdApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val r: String by lazy { listOf(File("docs/GUIDE.vi.md"), File("../README.vi.md"), File("app/README.vi.md")).first { it.isFile }.readText() }
    private fun has(vararg s: String) { for (x in s) assertTrue("README.vi.md lacks: $x", r.contains(x)) }
    private fun not(vararg s: String) { for (x in s) assertTrue("README.vi.md still has: $x", !r.contains(x)) }

    @Test fun e1PrivateDns() { has("đặt DNS riêng tư của Android là Tắt hoặc Tự động"); not("DNS riêng của hệ thống") }
    @Test fun e2WatchdogSentences() {
        has("sẽ khởi động lại bộ lọc đang chạy ở lần kiểm tra kế tiếp, chậm nhất 5 phút sau. Khi bật \"Chặn các đường kết nối không qua VPN\", chậm nhất 1 phút.",
            "Ở lần đầu dịch vụ tự kết thúc, và khi bạn vuốt ứng dụng khỏi màn hình đa nhiệm, bộ lọc chạy lại sau vài giây.",
            "hoặc dịch vụ cứ tự kết thúc lặp lại, khoảng cách tăng từ 1 phút lên 2, 4, 8 rồi 10 phút (mỗi phút khi bật \"Chặn các đường kết nối không qua VPN\").")
        not("chậm nhất 5 phút sau (chậm nhất 1 phút", "tăng dần tới 10 phút")
    }
    @Test fun e3e4CertAndSamsung() {
        has("Android bắt buộc bạn tự cài, một lần. Trong ứng dụng, chạm Chứng chỉ > Cài chứng chỉ trong cài đặt: trên Android 11 trở lên nút mở Cài đặt bảo mật của Android, trên Android 10 trở xuống nút mở trình cài:",
            "tắt Tự động chặn (Auto Blocker) tại Cài đặt > Bảo mật và quyền riêng tư > Tự động chặn, rồi cài lại.")
        not("(Auto Blocker) (Cài đặt", "một lần (Chứng chỉ >", "để mở trình cài:")
    }
    @Test fun e5HideBeatsShowOnly() { has("Ẩn được ưu tiên hơn Chỉ hiện."); not("Ẩn thắng", "Ẩn được kiểm trước") ; assertTrue(Regex("Ẩn được ưu tiên hơn Chỉ hiện").findAll(r).count() == 2) }
    @Test fun e6to9AndE15() {
        has("Khi bạn cuộn cũng vậy: phần tải thêm của Thư viện, Lịch sử hoặc trang kênh theo quy tắc của trang bạn đang cuộn.",
            "nên nếu khóa bị lấy thì chỉ dùng được cho youtube.com", "kết quả lệnh không được lưu", "Nó không lưu giá trị cũ",
            "chờ 250 ms, rồi gấp đôi sau mỗi lần, tối đa 30 giây", "Nếu danh sách loại không có \"Chứng chỉ CA\", hãy chọn loại chứng chỉ CA.")
        not("Điều này vẫn đúng khi bạn cuộn", "output lệnh", "không ghi giá trị cũ", "nghỉ 250 ms", "Nếu không thấy \"Chứng chỉ CA\", chọn")
    }
    @Test fun titlesQuotedAreTheNewOnes() {
        has("\"Bộ lọc đã dừng\" khi VPN tự dừng", "\"Không tự bật lại\" khi không đặt được hẹn giờ")
        not("Bộ lọc YTFocus đã dừng", "Tự bật lại đang tắt")
    }
}
