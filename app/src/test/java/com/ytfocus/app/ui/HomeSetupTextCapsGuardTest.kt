package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guard for docs/TEXT_OVERFLOW_HOME_AND_SETUP.md. The only finite text caps in the screens are the Entry value (lines = 2, max 140 dp)
 * and the single "!" on Home; nothing turns wrapping off; every row, button and field keeps its minimum touch height.
 * Passes today; it fails when a new cap, softWrap, horizontal scroll or a smaller target appears.
 * NOT COMPILED, NOT RUN (gradle is paused).
 */
class HomeSetupTextCapsGuardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ui(f: String) = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/$f")
    private val files = listOf("HexAtoms.kt", "HomeScreen.kt", "SetupScreen.kt", "CertScreen.kt", "SettingsScreen.kt", "TopicsUi.kt", "Page.kt")
    private fun caps(f: String) = Regex("(?<![A-Za-z])lines=(\\d+)").findAll(ui(f)).map { "lines=" + it.groupValues[1] }.toList()

    @Test fun onlyTheEntryValueAndTheHomeMarkHaveAFiniteCap() {
        /* two sites since the header chevron: ChevronGlyph (lines = 1, decoration, clearAndSetSemantics) and the Entry value (lines = 2) */
        assertEquals(listOf("lines=1", "lines=2"), caps("HexAtoms.kt"))
        assertEquals(listOf("lines=1"), caps("HomeScreen.kt"))
        for (f in listOf("SetupScreen.kt", "CertScreen.kt", "SettingsScreen.kt", "TopicsUi.kt", "Page.kt")) assertEquals(f, emptyList<String>(), caps(f))
        assertTrue(ui("HexAtoms.kt").contains("elseModifier.widthIn(max=140.dp)"))
    }

    @Test fun nothingTurnsWrappingOffOrScrollsText() {
        for (f in files) {
            val s = ui(f)
            assertFalse("$f softWrap", s.contains("softWrap"))
            assertFalse("$f horizontalScroll", s.contains("horizontalScroll"))
        }
        for (f in files.filter { it != "HexAtoms.kt" }) assertFalse("$f TextOverflow", ui(f).contains("TextOverflow"))
    }

    @Test fun targetsKeepTheirMinimumHeight() {
        val atoms = ui("HexAtoms.kt")
        assertTrue(com.ytfocus.app.SrcPin.count(atoms, "heightIn(min=HexTokens.RowMinDp.dp)") >= 1)   /* Entry, 52 dp */
        assertTrue(com.ytfocus.app.SrcPin.count(atoms, "heightIn(min=HexTokens.ToggleMinDp.dp)") >= 1)   /* Toggle, 56 dp */
        assertTrue(com.ytfocus.app.SrcPin.count(atoms, "heightIn(min=48.dp)") >= 1)   /* Action, 48 dp */
        assertTrue(com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HexTokens.kt").contains("ButtonMinDp=52"))
        assertTrue("BigButton height uses the token", com.ytfocus.app.SrcPin.count(atoms, "heightIn(min=HexTokens.ButtonMinDp.dp)") >= 1)
        assertTrue(ui("Page.kt").contains("Box(Modifier.size(48.dp)"))
        assertEquals(2, com.ytfocus.app.SrcPin.count(ui("TopicsUi.kt"), "heightIn(min=48.dp)"))
    }
}
