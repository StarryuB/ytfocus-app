package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The step count at font scale 2.0, the combination that made the old one-line label red: it must wrap instead of being
 * cut, and it must not move between a step whose title fits one line and a step whose title wraps to two. Pictures of both
 * steps, both palettes and both languages go to build/setupfs2/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h731dp-420dpi")
class SetupHeaderShotTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c -> if (c.name == "setup") SetupScreen(finish = {}) }
    private val app get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val out = File("build/setupfs2").apply { mkdirs() }

    private fun stepLabel(): SemanticsNode = rule.onNodeWithTag("wizard_progress").fetchSemanticsNode()

    @Test fun theCountWrapsInsteadOfBeingCutAndDoesNotMoveBetweenSteps() {
        harness.start()
        val problems = mutableListOf<String>()
        val ys = mutableListOf<Pair<String, Float>>()
        for (lang in listOf("en", "vi")) for (night in listOf(false, true)) {
            /* step 2 (certificate) is the short title; step 1 (notifications) is the one that wraps at 2.0 */
            for ((step, skips) in listOf("step1" to false, "step2" to true)) {
                SetupFlow.finishSkips(app)
                if (skips) { SetupFlow.markSkipped(app, SetupFlow.Skip.NOTIF); SetupFlow.markSkipped(app, SetupFlow.Skip.BATTERY) }
                val c = Case("setup", lang, 2.0f, night)
                harness.show(c)
                harness.shot(out, Case("setup-$step", lang, 2.0f, night))
                val n = stepLabel()
                if (harness.clipped(n)) problems += "${c.tag} $step: the step count is cut"
                val y = n.boundsInRoot.top
                ys += "$lang-${if (night) "dark" else "light"}-$step" to y
            }
        }
        val byPair = ys.groupBy { it.first.substringBeforeLast('-') }
        for ((k, v) in byPair) {
            val a = v[0].second; val b = v[1].second
            if (kotlin.math.abs(a - b) > 1f) problems += "$k: the count moves between steps ($a vs $b)"
        }
        assertFalse("step count problems at 2.0:\n" + problems.joinToString("\n"), problems.isNotEmpty())
        assertEquals(8, ys.size)
    }
}
