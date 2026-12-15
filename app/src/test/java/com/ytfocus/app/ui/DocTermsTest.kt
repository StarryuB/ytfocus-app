package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The docs name screen items the way strings.xml does: one spelling per thing. */
class DocTermsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun doc(p: String) = listOf(File("../$p"), File(p)).first { it.isFile }.readText()
    private val en = listOf("docs/GUIDE.md", "docs/HEX-DESIGN.md")

    @Test fun noStaleLabels() {
        val stale = listOf("HTTPS certificate", "DNS-over-HTTPS blocked", "Open settings to install")
        for (p in en) for (s in stale) assertTrue("$p still says \"$s\"", !doc(p).replace("Chặn các đường kết nối không qua VPN", "").contains(s))  // that phrase is Android's own name for its lockdown switch, not a stale label
    }

    @Test fun certificateRowHasItsRealTitleAndButton() {
        assertTrue(doc("docs/GUIDE.md").contains("Home > Certificate > Install certificate in settings"))
    }

}
