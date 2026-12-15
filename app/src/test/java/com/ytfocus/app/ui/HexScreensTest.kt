package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Static parity with Hex Words/Setup screens (anomalyco/hex WordsSettings.kt Field, MainActivity Detail). */
class HexScreensTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = File("src/main/java/com/ytfocus/app/ui")
    private fun src(n: String) = File(ui, n).readText()

    @Test fun fieldPad() = assertEquals(14, HexTokens.FieldPadDp)
    @Test fun body() = assertEquals(16, HexTokens.BodySp)

    @Test fun fieldsUseFieldPad() {
        assertTrue("Topics Field padding", src("TopicsUi.kt").contains("padding(vertical = HexTokens.FieldPadDp.dp)"))
        assertTrue("Home keywords padding", src("HomeScreen.kt").contains("padding(vertical = HexTokens.FieldPadDp.dp)"))
    }

    /** Hex Detail text is never cut to a line count; a large system font must not clip the setup paragraph. */
    @Test fun setupBodyNotClipped() {
        val line = src("SetupScreen.kt").lines().first { it.contains("stringResource(bodyRes)") }
        assertTrue("body size: $line", line.contains("size = HexTokens.BodySp"))
        assertTrue("body lines: $line", line.contains("lines = Int.MAX_VALUE"))
    }

    /** Hex empty/status text is a plain muted Label at the body size with no line cap. */
    @Test fun homeEmptyStateUnclipped() {
        val line = src("HomeScreen.kt").lines().first { it.contains("R.string.status_none") }
        assertTrue("empty size: $line", line.contains("size = HexTokens.BodySp"))
        assertTrue("empty lines: $line", line.contains("lines = Int.MAX_VALUE"))
    }
}

class HexTextScalingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val home = File("src/main/java/com/ytfocus/app/ui/HomeScreen.kt").readLines()
    private fun line(key: String) = home.first { it.contains(key) }

    /** Error and refusal text come from the system and can be long: no line cap at a large font. */
    @Test fun vpnDeniedUnclipped() = assertTrue(line("startError?.let").contains("lines = Int.MAX_VALUE"))
    @Test fun vpnErrorUnclipped() = assertTrue(line("startError?.let").contains("lines = Int.MAX_VALUE"))
    @Test fun keywordsHintUnclipped() = assertTrue(line("R.string.keywords_hint").contains("lines = Int.MAX_VALUE"))
}

class HexNoteLinesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val atoms = File("src/main/java/com/ytfocus/app/ui/HexAtoms.kt").readText()

    /** A 2.0x font fits ~18 chars per line next to a switch: title and note wrap without a cap (no ellipsis). */
    @Test fun toggleNoteUncapped() = assertTrue(atoms.contains("RowTitle(title, note)") && !atoms.contains("noteLines"))
    @Test fun rowTitleAndNoteHaveNoCap() { val rt = atoms.substring(atoms.indexOf("fun RowScope.RowTitle(")); val body = rt.substring(0, rt.indexOf("\n}")); assertTrue(body.contains("Label(title,") && body.contains("Label(note,") && Regex("""lines = Int\.MAX_VALUE""").findAll(body).count() == 2 && !Regex("""lines = \d""").containsMatchIn(body)) }
}
