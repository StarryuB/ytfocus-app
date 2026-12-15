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
        /* Hex's own rhythm (HexSettings.kt lines 155-156): 20 dp sides, 12 dp top, 24 dp bottom, 16 dp between blocks */
        val tok = src("HexTokens.kt")
        assertTrue(tok.contains("PageMarginDp = 20"))
        assertTrue(tok.contains("PageTopDp = 12"))
        assertTrue(tok.contains("PageBottomDp = 24"))
        assertTrue(tok.contains("BlockGapDp = 16"))
        assertTrue(t.contains(".padding(horizontal = HexTokens.PageMarginDp.dp).padding(top = HexTokens.PageTopDp.dp, bottom = HexTokens.PageBottomDp.dp)"))
        assertTrue(t.contains("verticalArrangement = Arrangement.spacedBy(HexTokens.BlockGapDp.dp)"))
        assertTrue(t.contains("Arrangement.spacedBy(8.dp)"))
    }

    @Test fun rowsAndToggle() {
        val t = src("HexAtoms.kt")
        /* a row is 52 dp and a row with a switch 56 dp (HexSettings.kt lines 441 and 449), 10 dp of vertical padding */
        val tok = src("HexTokens.kt")
        assertTrue(tok.contains("RowMinDp = 52"))
        assertTrue(tok.contains("ToggleMinDp = 56"))
        assertTrue(tok.contains("RowPadDp = 10"))
        assertTrue(t.contains("heightIn(min = HexTokens.RowMinDp.dp).padding(horizontal = 16.dp, vertical = HexTokens.RowPadDp.dp)"))
        assertTrue(t.contains("heightIn(min = HexTokens.ToggleMinDp.dp).padding(horizontal = 16.dp, vertical = HexTokens.RowPadDp.dp)"))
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
