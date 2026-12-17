package com.ytfocus.app.proposal

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

/**
 * PROPOSAL tests for the silent cases in docs/EMPTY_ERROR_STATES.md. This file compiles and runs with the suite:
 * a case that is still a proposal carries @Ignore with its reason, and a case whose behaviour landed has no @Ignore
 * and pins the code as it is now.
 *
 * Case 1 (Add topic at the cap, or on an unreadable list) CLOSED 2026-12-17: the page shows one line, topics_full with
 * the number from Topics.MAX_TOPICS at the cap and topics_add_failed on a refused add. Cases 2 and 3 (a failed prefs
 * write is only logged; a screen may show a saved state after a failed write) are still open and stay @Ignore.
 * tools/silent-cases-red-check.js follows the same three cases in node.
 */
class SilentCasesProposalRedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val topics = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")
    private val store = SrcPin.flatOf("src/main/java/com/ytfocus/app/data/Settings.kt")

    /* Closed 2026-12-17. TopicsAddNotesTest renders the two lines; this one guards the facts behind them: a negative
       answer raises the flag, the cap line takes its number from MAX_TOPICS, and both strings exist in EN and VI. */
    @Test fun addTopicThatReturnsMinusOneGivesFeedback() {
        val handler = SrcPin.between(topics, "vali=Settings.addTopic(ctx,Topic(newName));", "}}")
        assertTrue("a result below 0 must reach a visible line, not be dropped: $handler", handler.contains("addFailed=true"))
        assertTrue("the cap line takes its number from the cap", topics.contains("stringResource(R.string.topics_full,Topics.MAX_TOPICS)"))
        val en = SrcPin.flatOf("src/main/res/values/strings.xml")
        val vi = SrcPin.flatOf("src/main/res/values-vi/strings.xml")
        assertTrue("EN: topics_full takes the limit", en.contains("name=\"topics_full\">") && en.contains("%1\$d"))
        assertTrue("VI: topics_full takes the limit", vi.contains("name=\"topics_full\">") && vi.contains("%1\$d"))
        assertTrue("both languages say the add was refused", en.contains("name=\"topics_add_failed\">") && vi.contains("name=\"topics_add_failed\">"))
    }

    @Ignore("Proposal, needs a new string approved by the owner: a failed prefs write must be told to the screen, not only logged")
    @Test fun failedPrefsWriteIsReportedNotOnlyLogged() {
        val g = SrcPin.between(store, "privatesuspendfunguarded(", "privatefunFlow<Preferences>.safe(")
        assertTrue("guarded must return whether the write worked", g.contains("):Boolean"))
        assertTrue("the catch branches must return false", SrcPin.count(g, "returnfalse") + SrcPin.count(g, "false}") >= 1)
    }

    @Ignore("Proposal: the screen must never show a saved state after a failed write (no 'saved' line may depend on guarded returning Unit)")
    @Test fun noSavedLineAfterFailedWrite() {
        val g = SrcPin.between(store, "privatesuspendfunguarded(", "privatefunFlow<Preferences>.safe(")
        assertTrue("guarded still returns Unit: callers cannot tell", !g.contains("):Unit") && g.contains("):Boolean"))
    }
}
