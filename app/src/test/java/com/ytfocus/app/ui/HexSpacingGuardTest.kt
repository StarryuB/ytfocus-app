package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spacing numbers from docs/HEX-DESIGN.md (the "same" and "different on purpose" tables). Anything else is an unexplained deviation. */
class HexSpacingGuardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = File("src/main/java/com/ytfocus/app/ui")
    private fun src(n: String) = File(ui, n).readText()

    @Test fun pageRhythm() {
        val t = src("Page.kt")
        assertTrue(t.contains("widthIn(max = 520.dp)"))
        assertTrue(t.contains(".padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 16.dp)"))
        assertTrue(t.contains("verticalArrangement = Arrangement.spacedBy(12.dp)"))
        assertTrue(t.contains("Arrangement.spacedBy(8.dp)"))
    }

    @Test fun rowsAndToggle() {
        val t = src("HexAtoms.kt")
        assertTrue(t.contains("heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp)"))
        assertTrue(t.contains("Arrangement.spacedBy(10.dp)"))
        assertTrue(t.contains("Modifier.size(38.dp, 23.dp)"))
        assertTrue(t.contains("padding(start = 16.dp).height(1.dp)"))
    }

    /** No ad-hoc top spacing on a lone Label/BasicText: the 12 dp page rhythm and the 8 dp caption gap are the only vertical spacers. */
    @Test fun noAdHocTopPadding() {
        val bad = ui.listFiles { f -> f.name.endsWith(".kt") }!!.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l -> if (Regex("""padding\([^)]*top = [0-9]+\.dp""").containsMatchIn(l) && f.name != "Page.kt") "${f.name}:${i + 1}" else null }
        }
        assertTrue("regex must match a known line, and ui must have sources (scan broken)", Regex("""padding\([^)]*top = [0-9]+\.dp""").containsMatchIn("x.padding(top = 4.dp)") && !ui.listFiles { f -> f.name.endsWith(".kt") }.isNullOrEmpty())
        assertTrue("ad-hoc top padding: $bad", bad.isEmpty())
    }

    /** The new rows (Status, Expires line, redirect note, tappable notification note) add no spacing of their own: only the documented numbers. */
    @Test fun newRowsUseNoExtraSpacing() {
        val cert = src("CertScreen.kt")
        assertTrue("Expires line sits in the page rhythm", !Regex("""cert_expires[\s\S]{0,400}padding\(""").containsMatchIn(cert))
        val home = src("HomeScreen.kt")
        assertTrue(home.contains(".heightIn(min = 48.dp).padding(vertical = 4.dp))"))
        val doc = File("../docs/HEX-DESIGN.md").let { if (it.exists()) it else File("docs/HEX-DESIGN.md") }
        if (doc.exists()) listOf("Status row (Home)", "Certificate page expiry line", "Blocks page redirect note", "Home notes (Attention card)").forEach {
            assertTrue("HEX-DESIGN.md documents: $it", doc.readText().contains(it))
        }
    }
}
