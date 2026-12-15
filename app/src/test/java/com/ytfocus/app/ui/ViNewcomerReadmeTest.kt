package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/vi-proposals.md section L (README.vi.md for newcomers): the lines it quotes are still in README.vi.md and the code facts it cites are still true. */
class ViNewcomerReadmeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val readme get() = file("docs/GUIDE.vi.md")
    private val sectionL get() = file("docs/vi-proposals.md").substringAfter("## L. README.vi.md cho người mới").substringBefore("\n## ")

    @Test fun tableHasTwentyRows() {
        val rows = sectionL.lines().filter { Regex("^\\| \\d+ \\|").containsMatchIn(it) }
        assertEquals((1..20).toList(), rows.map { it.substringAfter("| ").substringBefore(" |").toInt() })
    }

    @Test fun quotedReadmeLinesAreStillThere() {
        for (q in listOf("Ứng dụng Android miễn phí (MIT) lọc youtube.com trong trình duyệt", "Chứng chỉ là một tệp nhỏ báo cho trình duyệt tin YTFocus",
            "Chứng chỉ chỉ có hiệu lực cho youtube.com và các tên miền con", "Tắt bộ lọc thì VPN dừng", "Mất mạng khi bộ lọc tắt", "Ứng dụng YouTube không bị lọc.",
            "Khi YouTube đổi giao diện, một số video có thể còn hiện cho tới khi cập nhật ứng dụng", "Không có tài khoản, không phân tích sử dụng, không quảng cáo và không báo cáo lỗi.",
            "Ứng dụng không lưu và không gửi đi nơi khác", "đi qua dưới dạng đường hầm đã mã hóa: ứng dụng chỉ thấy tên trang và lượng dữ liệu, không thấy nội dung",
            "nếu bạn đăng nhập, cookie và yêu cầu của tài khoản")) {
            assertTrue("README.vi.md lost: $q", readme.contains(q)); assertTrue("section L does not quote: $q", sectionL.contains(q.removeSuffix(".")))
        }
    }

    @Test fun codeFactsBehindTheProposals() {
        assertTrue(file("src/main/java/com/ytfocus/app/inject/FilterConfig.kt").contains("return h == \"youtube.com\" || h.endsWith(\".youtube.com\")"))
        assertTrue(file("src/main/java/com/ytfocus/app/proxy/Certs.kt").contains("CA_PERMITTED_DNS = \"youtube.com\""))
        assertTrue(file("src/main/java/com/ytfocus/app/ui/HomeScreen.kt").contains("R.string.stop_filter"))
        assertTrue(file("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").let { it.contains("R.string.stop_vpn") && it.contains("R.string.notif_title") })
        val x = file("src/main/res/values-vi/strings.xml")
        for (s in listOf("name=\"stop_filter\">Tắt bộ lọc<", "name=\"stop_vpn\">Dừng<", "name=\"vpn_running\">Bộ lọc đang bật<", "name=\"notif_title\">YTFocus đang lọc YouTube<", "Đã lọc %1\$d trang từ lúc bật")) assertTrue(s, x.contains(s))
    }
}
