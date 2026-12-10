package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/browsers. Source: Cromite docs/FEATURES.md (github.com/uazo/cromite), "(ANDROID) Disable UserCertificates by default", and
 * docs/PATCHES.md "Add AllowUserCertificates flag". A stock Cromite does not trust user-installed CAs, so the installed YTFocus CA is
 * rejected there until that feature is on. The rig Cromite runs with --enable-features=AllowUserCertificates (/data/local/tmp/cromite-command-line), so it hid this.
 * lane/browsers3: the flag is named "allow-user-certificates" in the Bromite/Cromite source (bromite PR 1110, default off); the title shown in chrome://flags was not found. Cromite 132+ also has a Cert Management UI patch (commit 3a783be, Android fix e0269b5).
 * RED: CaInstall.cromiteNeedsUserCertFlag and string cert_cromite_hint do not exist; CertScreen shows no such line. NOT run.
 */
class CromiteHintTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun v(dir: String) = File("src/main/res/$dir/strings.xml").readText()

    @Test fun hintOnlyWhenCromiteIsInstalled() {
        assertTrue(CaInstall.cromiteNeedsUserCertFlag { it == "org.cromite.cromite" })
        assertFalse(CaInstall.cromiteNeedsUserCertFlag { it == "com.android.chrome" })
        assertFalse(CaInstall.cromiteNeedsUserCertFlag { false })
    }
    @Test fun stringNamesTheFlagInBothLanguages() {
        for (d in listOf("values", "values-vi")) {
            val x = Regex("""name="cert_cromite_hint">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(v(d))?.groupValues?.get(1) ?: ""
            assertTrue("$d: $x", x.contains("allow-user-certificates") && x.contains("chrome://flags") && x.contains("Cromite"))
        }
    }
    @Test fun certScreenShowsIt() {
        val t = File("src/main/java/com/ytfocus/app/ui/CertScreen.kt").readText()
        assertTrue(t.contains("R.string.cert_cromite_hint") && t.contains("cromiteNeedsUserCertFlag"))
    }
}
