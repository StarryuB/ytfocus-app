package com.ytfocus.app.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Vietnamese Telex (and any IME) keeps the word under construction as composing text. The keyword and
 * channel boxes track the latest text always, but treat it as committed only when no composition is active:
 * "tie" on the way to "tiếng" must not filter videos for 300 ms or longer.
 */
class ImeCommitTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun composingTextIsTrackedButNotCommitted() {
        val mid = TextFieldValue("game\ntie", TextRange(8), composition = TextRange(5, 8))
        assertEquals("game\ntie" to false, ImeCommit.onValue(mid))
    }
    @Test fun finishedTextIsCommitted() {
        assertEquals("game\ntiếng" to true, ImeCommit.onValue(TextFieldValue("game\ntiếng", TextRange(10))))
    }
    @Test fun emptyFieldIsCommitted() {
        assertEquals("" to true, ImeCommit.onValue(TextFieldValue("", TextRange(0))))
    }
    /** Deleting the whole word while it is still composing: tracked as "" but not committed until the composition ends. */
    @Test fun clearedWhileComposingIsNotYetCommitted() {
        assertEquals("" to false, ImeCommit.onValue(TextFieldValue("", TextRange(0), composition = TextRange(0, 0))))
    }
    /** A precomposed Vietnamese word ("tiếng" typed as one Telex run, composition still open) keeps its diacritics. */
    @Test fun telexWordKeepsDiacriticsWhileComposing() {
        val v = TextFieldValue("tiếng", TextRange(5), composition = TextRange(0, 5))
        assertEquals("tiếng" to false, ImeCommit.onValue(v))
        assertEquals("tiếng" to true, ImeCommit.onValue(v.copy(composition = null)))
    }
}
