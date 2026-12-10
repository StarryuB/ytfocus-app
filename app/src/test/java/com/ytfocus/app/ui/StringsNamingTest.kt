package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Naming in shown strings: one word for the certificate page (EN), and no English feature name in plain VI text. */
class StringsNamingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun load(dir: String): Map<String, String> {
        val f = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        val re = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        return re.findAll(f.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }
    private val en = load("values")
    private val vi = load("values-vi")

    @Test fun certificatePageIsNotCalledScreen() {
        for ((k, v) in en) assertTrue("$k: say 'Certificate page', the VI side says 'trang Chứng chỉ'", !v.contains("Certificate screen"))
    }

    @Test fun secureDnsInPlainViTextIsVietnamese() {
        // only text inside quotes may name a Chrome label in English
        for ((k, v) in vi) {
            val plain = v.replace(Regex("“[^”]*”"), "").replace(Regex("\\\\\"[^\"]*\\\\\""), "")
            assertTrue("$k: 'Secure DNS' outside quotes, use 'DNS bảo mật'", !plain.contains("Secure DNS"))
        }
        assertTrue(vi.getValue("status_doh_blocked").startsWith("DNS bảo mật bị chặn"))
    }
}
