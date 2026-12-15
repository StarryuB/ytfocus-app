package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** the owner's call (through Main): docs/vi-proposals.md section F. VI only; EN and stop_vpn stay as they are. */
class ViApplyFStringsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun str(xml: String, k: String) = Regex("""name="$k"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(xml)!!.groupValues[1]
    private fun plural(xml: String, k: String) = Regex("""<plurals name="$k">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL).find(xml)!!.groupValues[1]

    @Test fun f1FilterListWords() {
        val x = file("src/main/res/values-vi/strings.xml")
        assertTrue(str(x, "reset_filters") == "Đặt lại danh sách lọc")
        assertTrue(str(x, "filters_reset_done") == "Đã đặt lại danh sách lọc")
        assertTrue(str(x, "filters_updated") == "Đã cập nhật danh sách lọc")
        val p = plural(x, "status_json_skipped")
        assertTrue(p, p.contains("Phản hồi chưa được lọc: %1\$d") && !p.contains("Bỏ qua lọc"))
    }
    @Test fun f2IgnoredReasonQuotesTheToggleAndDnsSaysHay() {
        val x = file("src/main/res/values-vi/strings.xml")
        assertTrue(str(x, "t_ignored_reason") == "Bỏ qua vì “Mở Kênh đăng ký làm Trang chủ” đang bật")
        assertTrue(str(x, "home_private_dns_strict").endsWith("Nếu trang không tải, hãy đặt DNS riêng tư về Tự động."))
    }
    @Test fun notChanged() {
        val x = file("src/main/res/values-vi/strings.xml")
        assertTrue(str(x, "stop_vpn") == "Dừng")
        val e = file("src/main/res/values/strings.xml")
        assertTrue(str(e, "reset_filters") == "Reset filter list" && str(e, "filters_updated") == "Filter list was updated" && str(e, "filters_reset_done") == "Filter list was reset")
        assertTrue(str(e, "topic_syntax_hint").contains("^ for starts with."))
    }
}
