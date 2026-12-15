package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * the owner's decisions on docs/label-check.md (D1 to D7). Sources: AOSP Settings strings (res/values and res/values-vi, android-11 to 15),
 * Pixel Phone Help "Add & remove certificates", Samsung pages listed in docs/label-check.md. Nothing was seen on a device.
 */
class LabelApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun res(dir: String, key: String) = Regex("""name="$key">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(file("src/main/res/$dir/strings.xml"))!!.groupValues[1]
    private val readme = file("docs/GUIDE.md")
    private val readmeVi = file("docs/GUIDE.vi.md")

    /** D1: step 4 opens App info (where "Unrestricted" is, as the Home button does); the battery optimization list is only the fallback. */
    @Test fun stepFourOpensAppInfoFirstAndTheBatteryListAsFallback() {
        val s = file("src/main/java/com/ytfocus/app/ui/SetupScreen.kt")
        val a = s.indexOf("onBattery = {"); val b = s.indexOf("onSkip = {")
        assertTrue(a in 0 until b)
        val block = s.substring(a, b)
        val info = block.indexOf("ACTION_APPLICATION_DETAILS_SETTINGS"); val list = block.indexOf("ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS")
        assertTrue("app info comes first: $block", info in 0 until list)
        assertTrue("the app info intent carries this package: $block", block.contains("\"package:\" + ctx.packageName"))
        assertEquals("skipped is set once, when both fail", 1, Regex("skippedBattery = true").findAll(block).count())
        assertTrue(block.indexOf("skippedBattery = true") > list)
    }

    /** D2: both menu names, in EN and VI, on Android 14 and later. */
    @Test fun androidFourteenStepsNameBothMenus() {
        val en = res("values", "setup_cert_steps_14")
        assertTrue(en, en.contains("More security &amp; privacy (or More security settings), Encryption &amp; credentials"))
        assertTrue(en, en.indexOf("Security &amp; privacy") in 0 until en.indexOf("More security &amp; privacy"))
        val vi = res("values-vi", "setup_cert_steps_14")
        assertTrue(vi, vi.contains("Các chế độ khác về bảo mật và quyền riêng tư (hoặc Chế độ cài đặt bảo mật khác), Mã hóa và thông tin xác thực"))
        assertTrue(readme, readme.contains("Security & privacy > More security & privacy (or More security settings) > Encryption & credentials"))
        assertTrue(readmeVi, readmeVi.contains("Bảo mật và quyền riêng tư > Các chế độ khác về bảo mật và quyền riêng tư (hoặc Chế độ cài đặt bảo mật khác) > Mã hóa và thông tin xác thực"))
    }

    /** D3, D4: Android's own Vietnamese labels. */
    @Test fun vietnameseUsesAndroidsOwnLabels() {
        for (t in listOf(res("values-vi", "setup_cert_steps_14"), readmeVi)) assertFalse(t, Regex("""(?<!Chế độ )cài đặt bảo mật khác""", RegexOption.IGNORE_CASE).containsMatchIn(t))
        assertEquals("Để gỡ: Mã hóa và thông tin xác thực, rồi Thông tin xác thực người dùng, rồi YTFocus CA, rồi Gỡ.", res("values-vi", "cert_remove"))
        assertTrue(readmeVi.contains("Mã hóa và thông tin xác thực > Thông tin xác thực người dùng, rồi gỡ"))
        assertFalse(readmeVi.contains("xác thực của người dùng"))
        assertFalse(file("src/main/res/values-vi/strings.xml").contains("xác thực của người dùng"))
    }

    /** D5: the agreed term stays. */
    @Test fun blockConnectionsTermStays() {
        assertTrue(readmeVi.contains("Chặn các đường kết nối không qua VPN"))
    }

    /** D6: Samsung's name for the installer is in the failure text. */
    @Test fun installFailedMentionsSamsungLabel() {
        val en = res("values", "cert_install_failed"); val vi = res("values-vi", "cert_install_failed")
        assertTrue(en, en.contains("search for \\\"Install a certificate\\\".") && en.contains("On Samsung, search for \\\"Install from device storage\\\"."))
        assertTrue(vi, vi.contains("tìm “Cài đặt chứng chỉ”.") && vi.contains("Trên Samsung, tìm “Install from device storage”."))
    }

    /** D7 and D1 in the README: Pixel and Samsung names. */
    @Test fun readmeNamesTheRealDataSaverAndBatteryLabels() {
        assertTrue(readme.contains("\"Unrestricted data usage\"") && readme.contains("\"Unrestricted mobile data usage\"") && readme.contains("\"Allowed to use data while Data saver is on\""))
        assertTrue(readmeVi.contains("“Sử dụng dữ liệu không hạn chế”") && readmeVi.contains("“Allowed to use data while Data saver is on”"))
        /* item 4 was shortened (readme-item4): the info-page / battery-optimization fallback wording is no longer in the READMEs, so only the system labels above are pinned */
    }
}
