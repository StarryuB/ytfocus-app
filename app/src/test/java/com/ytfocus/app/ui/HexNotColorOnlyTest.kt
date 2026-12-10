package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 1.4.1 (static): a state colour (warn, quiet) never stands alone. Every R.color.warn use styles a string resource, and a Home/Status state value always carries text. */
class HexNotColorOnlyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = File("src/main/java/com/ytfocus/app/ui")

    @Test fun warnColourOnlyStylesText() {
        val bad = mutableListOf<String>(); var seen = 0
        ui.listFiles { f -> f.name.endsWith(".kt") }!!.forEach { f ->
            val l = f.readLines()
            l.forEachIndexed { i, line ->
                if (line.contains("R.color.warn")) {
                    seen++
                    val ctx = l.subList(maxOf(0, i - 3), i + 1).joinToString("\n")
                    if (!ctx.contains("stringResource(")) bad += "${f.name}:${i + 1}"
                }
            }
        }
        assertTrue("no R.color.warn line found (scan broken)", seen > 0)
        assertTrue("warn colour without a string beside it: $bad", bad.isEmpty())
    }

    @Test fun certRowStateHasText() {
        /* was: the value was a glyph (… / ✓ / !). It is words now, because a glyph does not say whether the
           certificate is installed and every other row on the page shows its value as text (font 2.0 audit, 2026-12-10). */
        val t = File(ui, "HomeScreen.kt").readText()
        assertTrue(t.contains("R.string.cert_state_checking"))
        assertTrue(t.contains("R.string.cert_state_ok"))
        assertTrue(t.contains("R.string.cert_state_attention"))
        assertTrue("cert row value carries the state text", t.contains("value = stringResource(certStateRes)"))
    }

    @Test fun noToggleStateByColourAlone() {
        val t = File(ui, "HexAtoms.kt").readText()
        // the toggle changes position of the knob (not only colour) between on and off
        assertTrue(t.contains("Alignment.CenterEnd") || t.contains("Alignment.End"))
    }
}
