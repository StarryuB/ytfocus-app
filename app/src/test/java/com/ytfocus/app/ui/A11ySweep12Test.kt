package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One announcement for a missing certificate (Home), and the Cert screen's reading order and button labels. Source and string scans, no Compose run. */
class A11ySweep12Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui"))
    private val dir = ui.first { it.isDirectory }
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private fun f(n: String) = File(dir, n).readText()
    private fun str(d: String, k: String) = Regex("""<string name="$k">(.*?)</string>""").find(File(res, "$d/strings.xml").readText())!!.groupValues[1]

    /* the status line already says "Filter needs the certificate": the cert Attention row stays readable and tappable but is not announced a second time */
    @Test fun certAttentionRowIsQuietWhenStatusSaysNeedsCert() {
        val h = f("HomeScreen.kt")
        val def = h.substring(h.indexOf("private fun AttentionLive("))
        assertTrue("AttentionLive(quiet) merges and drops the live region when quiet",
            Regex("""fun AttentionLive\(quiet: Boolean = false, content[\s\S]{0,200}semantics\(mergeDescendants = true\) \{ if \(!quiet\) liveRegion = LiveRegionMode\.Polite \}""").containsMatchIn(def))
        assertTrue("Home passes quiet for the two cert rows while the status line is NEEDS_CERT",
            Regex("""AttentionLive\(quiet = statusLine == StatusLine\.NEEDS_CERT && \(a == Attn\.CERT_MISSING \|\| a == Attn\.CERT_UNTRUSTED\)\)""").containsMatchIn(h))
        assertEquals("Status page Attention rows use the counter-quiet form", 1, Regex("""AttentionLive\(quiet = attnIsCounter\(a\)\) \{ AttentionRow\(a, caDays, ev, dns""").findAll(h).count())
    }

    /* "Open settings" leaves the app: the label must say what for, in both languages */
    @Test fun installButtonLabelsSayTheAction() {
        for (d in listOf("values", "values-vi")) {
            val s = str(d, "cert_install_settings").lowercase()
            assertTrue("$d cert_install_settings names the certificate: $s", s.contains("certificate") || s.contains("chứng chỉ"))
            assertTrue("$d cert_install names the certificate", str(d, "cert_install").lowercase().let { it.contains("certificate") || it.contains("chứng chỉ") })
            assertTrue("$d cert_reinstall: action word", str(d, "cert_reinstall").isNotBlank())
        }
    }

    /* Cert reading order: state line, body, expiry, install button, install error, steps */
    @Test fun certFocusOrder() {
        val c = f("CertScreen.kt").substringAfter("PageScaffold(")
        val marks = listOf("if (line != null) Label", "R.string.cert_body", "R.string.cert_expires", "BigButton(", "R.string.cert_install_failed", "caStepsRes(")
        val pos = marks.map { c.indexOf(it) }
        assertTrue("all found $pos", pos.none { it < 0 })
        assertEquals("order $pos", pos.sorted(), pos)
    }
}
