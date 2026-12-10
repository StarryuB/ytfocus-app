package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards for contrast states that are fine today (computed WCAG): keep them that way. Green on purpose. */
class HexStatesGuardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val files = File("src/main/java/com/ytfocus/app/ui").listFiles { f -> f.name.endsWith(".kt") }!!

    private fun allowedAlpha(file: String, line: String) =
        (file == "HexAtoms.kt" && line.contains(".alpha(if (enabled) 1f else 0.5f)")) || (file == "FocusRing.kt" && line.contains("color.copy(alpha = 0.10f)"))

    /** warn (2.74:1 on ink light, 2.07:1 dark) is for text on page/sheet only, never on an ink fill. */
    @Test fun warnNeverOnInk() {
        val bad = files.flatMap { f -> f.readLines().mapIndexedNotNull { i, l ->
            if (l.contains("R.color.warn") && l.contains("R.color.ink")) "${f.name}:${i + 1}" else null } }
        assertTrue("no R.color.warn line in ui (scan broken)", files.sumOf { f -> f.readLines().count { it.contains("R.color.warn") } } > 0)
        assertTrue("warn used with ink: $bad", bad.isEmpty())
    }

    /** No alpha-faded text or controls: Material 0.38 disabled alpha gives ink 2.36:1 and quiet 1.78:1 in light.
     *  Two documented exceptions (docs/A11Y.md): the disabled Toggle row at 0.5 (WCAG exempts disabled controls, ink at half is 3.22:1 light / 4.67:1 dark)
     *  and the 10 % pressed tint in FocusRing (an overlay, no text). Nothing else. */
    @Test fun noAlphaInUi() {
        val bad = files.flatMap { f -> f.readLines().mapIndexedNotNull { i, l ->
            if (Regex("""\balpha\b|\.alpha\(|copy\(alpha""").containsMatchIn(l) && !l.trimStart().startsWith("import") && !allowedAlpha(f.name, l)) "${f.name}:${i + 1}" else null } }
        assertTrue("alpha regex must match a sample and ui must have sources (scan broken)", files.isNotEmpty() && Regex("""\balpha\b|\.alpha\(|copy\(alpha""").containsMatchIn("x.alpha(0.5f)"))
        assertTrue("alpha in ui: $bad", bad.isEmpty())
    }
}
