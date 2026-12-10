package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Certificate page shows the same state as Home (same caNote()) as one line at the top. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class CertStatusLineTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private fun s(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)
    private fun shown(t: String) = rule.onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty()
    /* the page may finish composing after waitForIdle (store reads run on Dispatchers.IO, which Compose idling does not track): wait for the line that must appear */
    private fun awaitShown(vararg t: String) { rule.waitUntil(5_000) { t.any { shown(it) } } }

    @Test fun pausedShowsThePausedLine() {
        rule.setContent { CertScreen(back = {}, installedOverride = true, daysOverride = 200, pausedOverride = true) }
        rule.waitForIdle()
        awaitShown(s(R.string.home_cert_paused)); assertTrue(shown(s(R.string.home_cert_paused)))
    }

    @Test fun missingShowsTheMissingLine() {
        rule.setContent { CertScreen(back = {}, installedOverride = false, daysOverride = 200, pausedOverride = false) }
        rule.waitForIdle()
        awaitShown(s(R.string.home_cert_missing)); assertTrue(shown(s(R.string.home_cert_missing)))
    }

    @Test fun installedAndFineShowsNoProblemLineAndTheButtonSaysInstallAgain() {
        rule.setContent { CertScreen(back = {}, installedOverride = true, daysOverride = 200, pausedOverride = false) }
        rule.waitForIdle()
        awaitShown(s(R.string.cert_reinstall), s(R.string.cert_install_settings))   /* the page is complete before the absence of a problem line means anything */
        assertTrue(!shown(s(R.string.home_cert_missing)) && !shown(s(R.string.home_cert_paused)))
        assertTrue(shown(s(R.string.cert_reinstall)) || shown(s(R.string.cert_install_settings)))
    }
}
