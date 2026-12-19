package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 1.4.1 (static): a state colour (quiet) never stands alone, and a Home/Status state value always carries text. The warn role left the palette on 2026-12-19, and its own scan with it. */
class HexNotColorOnlyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = File("src/main/java/com/ytfocus/app/ui")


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
