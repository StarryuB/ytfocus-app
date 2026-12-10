package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/ca-paths. Sources (primary): Pixel Phone Help "Add & remove certificates" (support.google.com/pixelphone/answer/2844832):
 * Android 14+ path is Settings > Security & privacy > More security & privacy (Pixel) or More security settings (Android 13, Samsung) > Encryption & credentials > Install a certificate (AOSP has both strings; see docs/label-check.md);
 * developer.android.com UserManager.DISALLOW_CONFIG_CREDENTIALS: an admin can disallow configuring user credentials.
 * Not sourced (stay unverified): Samsung, Xiaomi, Honor, Android 11-13 menu names, the "CA certificate" and "Install anyway" labels.
 * RED: setup_cert_steps_14 starts at "More security & privacy" instead of Security & privacy > More security settings; no admin hint exists. NOT run.
 */
class CaPathsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun strings(dir: String) = File("src/main/res/$dir/strings.xml").readText()
    private fun value(x: String, name: String) = Regex("""name="$name">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(x)!!.groupValues[1]

    @Test fun androidFourteenStepsFollowTheGooglePath() {
        val en = value(strings("values"), "setup_cert_steps_14")
        val a = en.indexOf("Security &amp; privacy"); val b = en.indexOf("More security settings"); val c = en.indexOf("Encryption &amp; credentials")
        val p = en.indexOf("More security &amp; privacy")
        assertTrue("en: $en", a in 0 until p && p < b && b < c)  // Pixel label first, Samsung/Android 13 label as the alternative
    }
    @Test fun androidFourteenStepsFollowTheGooglePathInVietnamese() {
        val vi = value(strings("values-vi"), "setup_cert_steps_14")
        assertTrue(vi, vi.indexOf("Bảo mật và quyền riêng tư") in 0 until vi.indexOf("Các chế độ khác về bảo mật và quyền riêng tư"))
        assertTrue(vi, vi.indexOf("Chế độ cài đặt bảo mật khác") < vi.indexOf("Mã hóa và thông tin xác thực"))
    }
    @Test fun adminBlockHintExistsAndIsOnTheCertPage() {
        for (d in listOf("values", "values-vi")) assertTrue("$d cert_admin_hint", strings(d).contains("name=\"cert_admin_hint\""))
        assertTrue(File("src/main/java/com/ytfocus/app/ui/CertScreen.kt").readText().contains("R.string.cert_admin_hint"))
    }
    @Test fun adminHintSaysMayAndAsksTheAdministrator() {
        val en = value(strings("values"), "cert_admin_hint")
        assertTrue(en, en.contains("administrator") && en.contains("may"))
    }
}
