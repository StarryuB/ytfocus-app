package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** the owner's call (through Main): the five VI notification titles say the state first, so a title cut at font 2.0 still says what happened (docs/vi-proposals.md section D). EN is unchanged. */
class ViNotifTitlesApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun str(xml: String, k: String) = Regex("""name="$k"[^>]*>(.*?)</string>""").find(xml)!!.groupValues[1]

    private val vi = mapOf(
        "alert_stopped_title" to "Bộ lọc đã dừng", "alert_noalarm_title" to "Không tự bật lại", "alert_browser_title" to "Thiếu trình duyệt",
        "alert_ipv6_title" to "Không có IPv4", "alert_lockdown_title" to "Mạng bị chặn")
    private val en = mapOf(
        "alert_stopped_title" to "YTFocus filter stopped", "alert_noalarm_title" to "Auto-restart is off", "alert_browser_title" to "No supported browser",
        "alert_ipv6_title" to "No IPv4 on this network", "alert_lockdown_title" to "Network is blocked")

    @Test fun viTitlesAreTheNewOnes() {
        val x = file("src/main/res/values-vi/strings.xml")
        for ((k, v) in vi) assertTrue("$k is ${str(x, k)}", str(x, k) == v)
    }
    @Test fun enTitlesAreUnchanged() {
        val x = file("src/main/res/values/strings.xml")
        for ((k, v) in en) assertTrue("$k is ${str(x, k)}", str(x, k) == v)
    }
    @Test fun noticesTableAndChecklistUseTheNewViTitles() {
        val n = file("docs/NOTIFICATIONS.md")
        for (k in vi.keys) assertTrue("NOTIFICATIONS.md has $k", n.contains("\"${en.getValue(k)}\" / \"${vi.getValue(k)}\""))
        assertTrue(file("docs/RC_CHECKLIST.vi.md").contains("cảnh báo \"Bộ lọc đã dừng\""))
    }
}
