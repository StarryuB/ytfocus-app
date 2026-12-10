package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/device-checks.vi.md: the short Vietnamese phone-check guide. It has no English twin, so DocParityTest does not read it. Its notification texts and screen names are the app's own Vietnamese strings. */
class ViDeviceChecksDocTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val doc get() = file("docs/device-checks.vi.md")
    private fun res(k: String) = Regex("""name="$k">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(file("src/main/res/values-vi/strings.xml"))!!.groupValues[1]

    @Test fun notificationTextsAreTheAppsOwn() {
        for (k in listOf("notif_title", "alert_stopped_title", "alert_stopped_text", "alert_consent_title", "alert_consent_text", "alert_noalarm_title", "alert_noalarm_text",
            "alert_lockdown_title", "alert_lockdown_text", "alert_browser_title", "alert_browser_text", "alert_ipv6_title", "alert_ipv6_text",
            "home_notifications_off", "home_cert_missing", "home_cert_paused", "ca_failed", "vpn_denied", "vpn_running", "vpn_stopped", "start_filter", "always_on_title"))
            assertTrue("device-checks.vi.md lacks the $k text: ${res(k)}", doc.contains(res(k)))
        assertTrue(doc.contains("Chỉ giữ 2000 dòng đầu, tối đa 256 KiB, mỗi dòng 200 ký tự. Phần còn lại bị cắt khi lưu."))
        assertTrue(doc.contains("Thông tin xác thực người dùng") && doc.contains("Chặn các đường kết nối không qua VPN") && doc.contains("Chặn theo từ khóa") && doc.contains("Ẩn thành phần trang"))
    }

    @Test fun everySectionHasAPassLine() {
        val parts = doc.split(Regex("(?m)^## ")).drop(2)
        assertTrue(parts.size >= 12)
        for (s in parts) if (!s.startsWith("1. Thông báo")) assertTrue("no pass line in: ${s.take(40)}", s.contains("Đạt") )
    }

    @Test fun termsAndPinsOfTheOtherDocs() {
        assertTrue(!Regex("\\b[Aa]pp\\b").containsMatchIn(doc.replace(Regex("`[^`]*`"), "")) && !doc.contains("lane") && !doc.contains("emulator") && !doc.contains("Home "))
        assertTrue(doc.contains("Buộc dừng xóa luôn báo thức") && !doc.contains("Bộ lọc đã dừng\" hoặc \"Buộc dừng\""))
        assertTrue(doc.contains("docs/device-checks.md") && doc.contains("không nằm trong phép so khớp EN-VI"))
    }
}
