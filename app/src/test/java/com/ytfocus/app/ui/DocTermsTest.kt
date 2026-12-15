package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The docs name screen items the way strings.xml does: one spelling per thing. */
class DocTermsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun doc(p: String) = listOf(File("../$p"), File(p)).first { it.isFile }.readText()
    private val en = listOf("docs/GUIDE.md", "docs/HEX-DESIGN.md")
    private val vi = listOf("docs/GUIDE.vi.md", "docs/RC_CHECKLIST.vi.md", "docs/RELEASE_NOTES_1.0.vi.md")

    @Test fun noStaleLabels() {
        val stale = listOf("HTTPS certificate", "Chứng chỉ HTTPS", "DNS-over-HTTPS blocked", "không dùng VPN", "Open settings to install", "màn Chứng chỉ")
        for (p in en + vi) for (s in stale) assertTrue("$p still says \"$s\"", !doc(p).replace("Chặn các đường kết nối không qua VPN", "").contains(s))  // that phrase is Android's own name for its lockdown switch, not a stale label
    }

    @Test fun certificateRowHasItsRealTitleAndButton() {
        assertTrue(doc("docs/GUIDE.md").contains("Home > Certificate > Install certificate in settings"))
        assertTrue(doc("docs/GUIDE.vi.md").contains("Chứng chỉ > Cài chứng chỉ trong cài đặt"))
    }

    @Test fun viProseSaysUngDungNotApp() {
        for (p in vi) {
            val prose = doc(p).split("`").filterIndexed { i, _ -> i % 2 == 0 }.joinToString(" ")
            val m = Regex("""(?<![/\w-])[Aa]pp(?![/\w-]|\.\w)""")   /* "app." at a sentence end counts; "app.kt" does not */.find(prose)
            assertTrue("$p says 'app': ${m?.let { prose.substring(maxOf(0, it.range.first - 20), minOf(prose.length, it.range.last + 20)) }}", m == null)
        }
    }
}
