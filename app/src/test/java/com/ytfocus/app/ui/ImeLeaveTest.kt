package com.ytfocus.app.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** Leaving the page while Telex still holds "game" as composing text must save "game", not lose the last word. */
class ImeLeaveTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val composing = TextFieldValue("game", TextRange(4), composition = TextRange(0, 4))

    @Test fun composingTextIsTrackedButNotCommitted() {
        val (text, committed) = ImeCommit.onValue(composing)
        assertEquals("game", text)
        assertFalse(committed)
    }

    @Test fun leaveSavesTheLatestTextEvenWhileComposing() {
        val (latest, _) = ImeCommit.onValue(composing)
        assertEquals("game", ImeCommit.unsavedOnLeave(latest = latest, stored = ""))
    }

    @Test fun leaveSavesNothingWhenNothingChanged() {
        assertNull(ImeCommit.unsavedOnLeave(latest = "game", stored = "game"))
    }
}
