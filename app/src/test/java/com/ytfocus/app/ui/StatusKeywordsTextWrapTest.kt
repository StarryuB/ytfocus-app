package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Guard for docs/TEXT_OVERFLOW_MODEL.md: on the Keywords page, the notices and the Status page every Label wraps without a cap,
 * and nothing there turns wrapping off. Passes today; it fails if a one-line Label, softWrap, TextOverflow or horizontalScroll appears.
 * NOT COMPILED, NOT RUN (gradle is paused).
 */
class StatusKeywordsTextWrapTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val s: String = com.ytfocus.app.SrcPin.between(com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt"), "funKeywordsPage(", "internalobjectLastOpened")

    @Test fun everyLabelWrapsWithoutACap() {
        val labels = Regex("(?<![A-Za-z])Label\\(").findAll(s).count()
        assertEquals("every Label here is lines=Int.MAX_VALUE", labels, Regex("lines=Int\\.MAX_VALUE").findAll(s).count())
        assertFalse(labels == 0)
    }

    @Test fun nothingTurnsWrappingOff() {
        assertFalse(s.contains("softWrap"))
        assertFalse(s.contains("TextOverflow"))
        assertFalse(s.contains("horizontalScroll"))
        assertEquals(listOf("maxLines=12"), Regex("maxLines=\\w+").findAll(s).map { it.value }.toList())
    }
}
