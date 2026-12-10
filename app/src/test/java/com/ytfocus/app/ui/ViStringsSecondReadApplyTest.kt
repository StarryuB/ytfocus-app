package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Second read of values-vi/strings.xml: "Chứng chỉ hết hạn." could be read as "will expire" (home_cert_expiring says "hết hạn sau N ngày"), so the expired note says "đã hết hạn" like home_cert_expired. Other findings are only listed in docs/vi-proposals.md section G. */
class ViStringsSecondReadApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun res(k: String) = Regex("""name="$k">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(file("src/main/res/values-vi/strings.xml").let { it })!!.groupValues[1]

    @Test fun expiredNoteSaysItAlreadyExpired() {
        assertEquals("Chứng chỉ đã hết hạn. Chạm để sửa.", res("attn_cert_expired"))
        assertTrue(res("attn_cert_expired").length <= 45)
        assertEquals("Chứng chỉ đã hết hạn.", res("home_cert_expired"))
    }

    @Test fun proposalsHasTheSecondReadSection() {
        val p = file("docs/vi-proposals.md")
        assertTrue(p.contains("## G. Đọc lại values-vi/strings.xml lần hai") && p.contains("### G1.") && p.contains("### G2."))
    }
}
