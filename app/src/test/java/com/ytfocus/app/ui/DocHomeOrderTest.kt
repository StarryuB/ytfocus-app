package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The order of Home notes in README.md matches Attn (HomeAttention.kt): tier 1 first, then declaration order; an expired certificate counts as tier 1. */
class DocHomeOrderTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()

    @Test fun readmeListsNotesInCodeOrder() {
        val e = Regex("""enum class Attn\(val tier: Int\) \{(.*?)\}""", RegexOption.DOT_MATCHES_ALL).find(file("src/main/java/com/ytfocus/app/ui/HomeAttention.kt"))!!.groupValues[1]
        val order = Regex("""([A-Z_]+)\(2\)""").findAll(e).map { it.groupValues[1] }.toList()
        assertTrue(order.indexOf("CANARY") < order.indexOf("CERT_EXPIRING") && order.indexOf("CERT_EXPIRING") < order.indexOf("BATTERY_LIMIT"))
        assertTrue(order.indexOf("NOTIF_OFF") < order.indexOf("PROXY"))
        assertTrue(file("docs/GUIDE.md").contains("no YouTube page filtered yet, YouTube may have changed its layout, certificate expiring or expired, battery limit, Data Saver, Private DNS uses a hostname, notifications off"))
        file("docs/GUIDE.vi.md").let { v -> val o = listOf("chứng chỉ sắp hết hạn", "giới hạn pin", "Trình tiết kiệm dữ liệu", "DNS riêng tư dùng tên máy chủ", "thông báo đang tắt", "phát hiện proxy Wi-Fi").map { v.indexOf(it) }; assertTrue(o.all { it >= 0 } && o == o.sorted()) }
        assertTrue(file("src/main/java/com/ytfocus/app/ui/HomeAttention.kt").contains("attnTier(a: Attn, certExpired: Boolean): Int = if (a == Attn.CERT_EXPIRING && certExpired) 1"))
    }
}
