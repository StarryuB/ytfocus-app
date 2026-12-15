package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/* The keyword box explains the "=" (exact word) and "^" (starts with) prefixes below the field, in EN and VI. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class KeywordsHelpTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun str(lang: String): String {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val cfg = android.content.res.Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) }
        return base.createConfigurationContext(cfg).getString(R.string.keywords_help)
    }
    @Test fun helpMentionsBothPrefixesInEnglishAndVietnamese() {
        for (l in listOf("en", "vi")) { val t = str(l); assertTrue("$l: $t", t.contains("=") && t.contains("^")) }
        assertNotEquals(str("en"), str("vi"))
    }
    @Test fun helpIsFoldedUnderTheKeywordBoxUntilTapped() {
        rule.setContent { KeywordsPage(back = {}) }
        val title = rule.activity.getString(R.string.topic_syntax_title)
        rule.waitUntil(10_000) { rule.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("folded by default", rule.onAllNodes(hasText(str("en"))).fetchSemanticsNodes().isEmpty())
        /* the page rhythm of #9 puts this row just below the fold on a 360x640 dp screen, so the tap has to scroll to
           it the way a user would: a click aimed at an off-screen node lands outside the window and does nothing. */
        rule.onNodeWithText(title).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNode(hasText(str("en"))).performScrollTo().assertExists()
    }
}
