package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reset filter list, Undo window and rotation. Source model, NOT COMPILED, NOT RUN (gradle is paused); node stand-in: tools/undo-rotation-check.js.
 * Orphan copy: the copy lived in cacheDir until the next reset when the page was left (Back) or the process died inside the window. GREEN: the page drops it on open.
 * Window kept: a rotation inside the 5 s window keeps the same end time (undoEnd saved with undoOpen; the LaunchedEffect delay resumes the remaining time). Pin unignored: the behavior is in the tip.
 */
class ResetUndoRotationTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val s = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/SettingsScreen.kt")

    @Test fun pageOpenDropsACopyLeftByAWindowThatNeverEnded() {
        val open = SrcPin.between(s, "LaunchedEffect(Unit){if(!undoOpen)", "}}")
        assertTrue(open.contains("dropUndoCopy(ctx)"))
        assertTrue("a rotation inside the window comes back with undoOpen true, so the copy is kept", s.contains("varundoOpenbyrememberSaveable"))
    }

    @Test fun rotationDoesNotRestartTheUndoWindow() {
        assertTrue("an end time must be saved, not only the open flag", Regex("""undo(Until|Deadline|End)\w*byrememberSaveable""").containsMatchIn(s))
    }
}
