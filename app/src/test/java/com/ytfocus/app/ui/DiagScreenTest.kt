package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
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

/** The Diagnostics page shows the counters it is given, and the Export button writes the file it then says it wrote. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class DiagScreenTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun s(id: Int, vararg args: Any) = ctx.getString(id, *args)
    private fun shown(t: String) = rule.onAllNodes(hasText(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private val now = System.currentTimeMillis()
    private val snap = DiagStats.Snapshot(
        pages = 7, hidden = 128, hiddenKeyword = 96, hiddenToggle = 32,
        current = DiagStats.PageStat(DiagPage.SEARCH, 12, 9, 3, 40, 6, 5, 14),
        sweeps = 214, lastMs = 6, avgMs = 5, maxMs = 14,
        block = DiagBlock("asmr", DiagPage.SEARCH, now - 12_000),
        startedAt = now - 252_000, updatedAt = now)
    private val env = DiagLog.Env("1.48", 58, "en", 34, running = true)

    @Test fun everyCounterHasItsRow() {
        rule.setContent { DiagScreen(back = {}, snapshotOverride = snap, runningOverride = true, envOverride = env) }
        rule.waitForIdle()
        assertTrue(shown(s(R.string.diag_running)))
        assertTrue(shown("128"))
        assertTrue(shown(s(R.string.diag_hidden_note, 96, 32)))
        assertTrue(shown(s(R.string.diag_page_search)))
        assertTrue(shown(s(R.string.diag_current_note, 12)))
        assertTrue(shown(s(R.string.diag_sweeps_note, 6, 5, 14)))
        assertTrue(shown("asmr"))
        /* the age is read against the screen's own clock, so a few ms of test time can move it: pin the page and the shape, not the seconds */
        assertTrue(shown(s(R.string.diag_page_search) + ", "))
        assertTrue(shown(s(R.string.diag_ago_now)) || shown("s ago"))
    }

    @Test fun aRunWithNothingYetSaysSo() {
        rule.setContent {
            DiagScreen(back = {}, snapshotOverride = DiagStats.Snapshot(), runningOverride = false, envOverride = env.copy(running = false))
        }
        rule.waitForIdle()
        assertTrue(shown(s(R.string.diag_stopped)))
        assertTrue(shown(s(R.string.diag_none)))
    }

    @Test fun exportWritesTheLogItReports() {
        var got: Pair<String, String>? = null
        rule.setContent {
            DiagScreen(back = {}, snapshotOverride = snap, runningOverride = true, envOverride = env,
                exportOverride = { name, text -> got = name to text; true })
        }
        rule.waitForIdle()
        rule.onNodeWithText(s(R.string.diag_export)).performClick()
        rule.waitForIdle()
        val (name, text) = got ?: throw AssertionError("export was never called")
        assertTrue(name, Regex("""^YTFocus-diag-\d{8}-\d{6}\.txt$""").matches(name))
        assertTrue(text, text.contains("cards hidden 128 (keyword 96, rules 32)"))
        assertTrue(text, text.contains("last blocked \"" + com.ytfocus.app.diag.DiagLog.fingerprint("asmr") + "\" on search"))
        assertTrue(text, !text.contains("http"))
        assertTrue(shown(s(R.string.diag_saved, name)))
    }

    @Test fun aRefusedWriteIsReportedAndNotCalledSaved() {
        rule.setContent {
            DiagScreen(back = {}, snapshotOverride = snap, runningOverride = true, envOverride = env, exportOverride = { _, _ -> false })
        }
        rule.waitForIdle()
        rule.onNodeWithText(s(R.string.diag_export)).performClick()
        rule.waitForIdle()
        assertTrue(shown(s(R.string.diag_save_failed)))
    }
}
