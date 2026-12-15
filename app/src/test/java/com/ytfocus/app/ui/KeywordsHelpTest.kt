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
        /* the page is taller than this 640 dp window since the Hex page rhythm landed: the syntax row sits
           below the fold, so scroll to it the way a user does before tapping it */
        rule.onNodeWithText(title).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNode(hasText(str("en"))).assertExists()
    }
    /* One tap on the fold row opens the syntax help; a second tap closes it.
       If the row carried two activation paths, one tap would open and close it again and the user would see nothing happen. */
    @Test fun oneTapOpensTheSyntaxHelpAndASecondTapClosesIt() {
        rule.setContent { KeywordsPage(back = {}) }
        val title = rule.activity.getString(R.string.topic_syntax_title)
        val help = str("en")
        rule.waitUntil(10_000) { rule.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(title).performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue("one tap opens the help", rule.onAllNodes(hasText(help)).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithText(title).performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue("a second tap closes it", rule.onAllNodes(hasText(help)).fetchSemanticsNodes().isEmpty())
    }

}
