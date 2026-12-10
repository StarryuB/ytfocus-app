package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Scroll position and expansion state across a rotation or process death (docs/SCROLL_STATE_AUDIT.md).
 * NOT COMPILED, NOT RUN (gradle is paused); the node check is tools/scroll-state-audit.js.
 */
class ScrollStateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val page = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/Page.kt")
    private val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
    private val topics = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")

    @Test fun theOneScrollContainerSurvivesARecreate() {
        assertTrue(page.contains("verticalScroll(androidx.compose.runtime.saveable.rememberSaveable(saver=androidx.compose.foundation.ScrollState.Saver){androidx.compose.foundation.ScrollState(0)})"))
        assertFalse(page.contains("verticalScroll(rememberScrollState())"))
    }

    @Test fun noPageScrollsOnItsOwn() {
        for (f in listOf("SettingsScreen.kt", "TopicsUi.kt", "HomeScreen.kt", "CertScreen.kt", "SetupScreen.kt")) {
            val s = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/$f")
            assertFalse("$f must scroll through PageScaffold", s.contains("verticalScroll(") || s.contains("LazyColumn"))
        }
    }

    @Test fun expandableRowsStayOpenAcrossARecreate() {
        assertTrue(topics.contains("varsyntaxOpenbyrememberSaveable(index){mutableStateOf(false)}"))
        assertTrue(home.contains("varhelpOpenbyrememberSaveable{mutableStateOf(false)}"))
    }
}
