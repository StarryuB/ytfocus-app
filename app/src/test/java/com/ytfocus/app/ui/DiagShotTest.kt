package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.ytfocus.app.diag.DiagBlock
import com.ytfocus.app.diag.DiagLog
import com.ytfocus.app.diag.DiagPage
import com.ytfocus.app.diag.DiagStats
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the Diagnostics page at both font scales, both languages, light and dark, and writes a PNG per case to
 * build/screens-shots/ (the same grid ScreensFs2Test uses for the other pages). Fails on clipped text, which is what a screenshot
 * is for: the numbers are long at font scale 2.0 and the note under a title is the first thing to lose a line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class DiagShotTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = File("build/screens-shots").apply { mkdirs() }
    private val now = System.currentTimeMillis()
    private val snap = DiagStats.Snapshot(
        pages = 7, hidden = 128, hiddenKeyword = 96, hiddenToggle = 32,
        current = DiagStats.PageStat(DiagPage.SEARCH, 12, 9, 3, 40, 6, 5, 14),
        sweeps = 214, lastMs = 6, avgMs = 5, maxMs = 14,
        block = DiagBlock("asmr", DiagPage.SEARCH, now - 12_000),
        recent = listOf(
            DiagStats.PageStat(DiagPage.HOME, 41, 33, 8, 90, 5, 4, 11),
            DiagStats.PageStat(DiagPage.FEED, 9, 6, 3, 44, 6, 5, 9)),
        startedAt = now - 252_000, updatedAt = now)

    /* the harness switches the locale and the night mode through LocalContext, but Compose reads the font scale from LocalDensity,
       which LocalContext does not replace: it is provided here, or the 2.0 case would render exactly the 1.0 PNG */
    private val harness = ScreenHarness(rule) { c ->
        val base = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density, fontScale = c.scale)) {
            DiagScreen(back = {}, snapshotOverride = snap, runningOverride = true,
                envOverride = DiagLog.Env("1.48", 58, c.lang, 34, running = true, evidencePages = 7, evidenceJson = 41))
        }
    }

    @Test fun diagnosticsPageRendersAtEverySize() {
        harness.start()
        val failures = mutableListOf<String>()
        for (lang in listOf("vi", "en")) for (scale in listOf(1.0f, 2.0f)) for (night in listOf(false, true)) {
            val c = Case("diag", lang, scale, night)
            harness.show(c); harness.shot(outDir, c)
            val root = rule.onNode(androidx.compose.ui.test.isRoot(), useUnmergedTree = false).fetchSemanticsNode()
            val all = mutableListOf<androidx.compose.ui.semantics.SemanticsNode>()
            fun walk(n: androidx.compose.ui.semantics.SemanticsNode) { all += n; n.children.forEach(::walk) }
            walk(root)
            for (n in all) if (harness.clipped(n)) failures += "${c.tag}: text clipped in $n"
        }
        assertTrue("layout problems:\n" + failures.joinToString("\n"), failures.isEmpty())
        assertTrue("no PNG written", File(outDir, "diag-vi-fs1.0-light.png").isFile)
    }
}
