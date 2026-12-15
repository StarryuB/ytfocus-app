package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/vi-proposals.md section AA: the Vietnamese README says the same as the English one on the certificate button (Android 11 and later opens Security settings, Android 10 and earlier opens the installer) and on Chrome and ECH (on by default since Chrome 117). */
class ViReadmeAaApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun lines(n: String) = listOf(File(n), File("../$n"), File("app/$n")).first { it.isFile }.readLines()

    @Test fun certificateButtonSplitByAndroidVersion() {
        val en = lines("docs/GUIDE.md")[30]; val vi = lines("docs/GUIDE.vi.md")[30]
        assertTrue(en, en.contains("Android 11 and later") && en.contains("Android 10 and earlier"))
        assertTrue(vi, vi.contains("Android 11 trở lên") && vi.contains("Android 10 trở xuống") && vi.contains("Cài đặt bảo mật"))
        assertTrue(vi, !vi.contains("mở trình cài)"))
    }

    @Test fun chromeCanUseEch() {
        val en = lines("docs/GUIDE.md").first { it.contains("Chrome can use ECH") }; val vi = lines("docs/GUIDE.vi.md").first { it.contains("Chrome có thể dùng ECH") }
        assertTrue(en, en.contains("Chrome can use ECH") && en.contains("117"))
        assertTrue(vi, vi.contains("Chrome có thể dùng ECH") && vi.contains("117") && vi.contains("khóa ECH"))
        assertTrue(vi, !vi.contains("Chrome và Cromite không làm vậy"))
    }
}
