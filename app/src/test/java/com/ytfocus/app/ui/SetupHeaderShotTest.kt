package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The step count in the wizard header at the combinations that break a one-line header: font scale 2.0 at 411 dp, and font
 * scale 2.0 with display size 1.5 in the 360 dp window (240 dp left, the pair that squeezed the title to 14 dp on CI). At
 * each: no cut text, and the count must not move between a step whose title fits one line and one whose title wraps.
 * Pictures go to build/setupfs2/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h731dp-420dpi")
class SetupHeaderShotTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** display-size multiplier: 1.0 is the plain window, 1.5 is Android's largest display size */
    private var dm = 1.0f
    private val harness = ScreenHarness(rule) { c ->
        if (c.name == "setup") {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density * dm, c.scale)) { SetupScreen(finish = {}) }
        }
    }
    private val app get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val out = File("build/setupfs2").apply { mkdirs() }

    private fun nodes(): List<SemanticsNode> {
        val all = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
        walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return all
    }

    private fun cutTexts(): List<String> = nodes().mapNotNull { n ->
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        val get = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return@mapNotNull null
        get(results)
        val r = results.firstOrNull() ?: return@mapNotNull null
        val any = (0 until r.lineCount).any { r.isLineEllipsized(it) }
        if (!any) null else (n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "").take(40)
    }

    private fun measureCases(displays: List<Float>, label: String) {
        val problems = mutableListOf<String>()
        val ys = mutableListOf<Triple<String, String, Float>>()
        for (display in displays) for (lang in listOf("en", "vi")) for (night in listOf(false, true)) {
            for ((step, skips) in listOf("step1" to false, "step2" to true)) {
                dm = display
                SetupFlow.finishSkips(app)
                if (skips) { SetupFlow.markSkipped(app, SetupFlow.Skip.NOTIF); SetupFlow.markSkipped(app, SetupFlow.Skip.BATTERY) }
                val c = Case("setup", lang, 2.0f, night)
                harness.show(c)
                harness.shot(out, Case("setup-$step-dm$display", lang, 2.0f, night))
                for (t in cutTexts()) problems += "dm$display $lang $step ${if (night) "dark" else "light"}: cut text '$t'"
                val y = rule.onNodeWithTag("wizard_progress").fetchSemanticsNode().boundsInRoot.top
                ys += Triple("dm$display-$lang-${if (night) "dark" else "light"}", step, y)
            }
        }
        for ((k, v) in ys.groupBy { it.first }) {
            val a = v.first { it.second == "step1" }.third
            val b = v.first { it.second == "step2" }.third
            if (kotlin.math.abs(a - b) > 1f) problems += "$k: the count moves between steps ($a vs $b)"
        }
        assertFalse("$label: header problems at font 2.0:\n" + problems.joinToString("\n"), problems.isNotEmpty())
    }

    @Test fun theCountWrapsAt411dp() {
        harness.start()
        measureCases(listOf(1.0f, 1.5f), "411dp window")
    }

    /* the window the CI failure used: 360 dp at xhdpi, so display 1.5 leaves 240 dp */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
    fun theCountWrapsAtThe360dpWindow() {
        harness.start()
        measureCases(listOf(1.5f), "360dp window")
    }
}
