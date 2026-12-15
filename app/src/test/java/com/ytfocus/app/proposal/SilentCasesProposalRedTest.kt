package com.ytfocus.app.proposal

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

/**
 * PROPOSAL tests, not part of the gate. Source: docs/EMPTY_ERROR_STATES.md (silent cases 1 and 2).
 * Each test describes the behavior that is proposed (docs/en-proposals.md, docs/vi-proposals.md) and fails on today's code.
 * They stay @Ignore until the owner approves the text; then remove @Ignore and write the GREEN change that makes them pass.
 * The app is NOT changed by this file. NOT COMPILED, NOT RUN (gradle is paused); the RED claim is from reading the source (see tools/silent-cases-red-check.js, run with node).
 */
class SilentCasesProposalRedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val topics = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")
    private val store = SrcPin.flatOf("src/main/java/com/ytfocus/app/work/Settings.kt")

    @Ignore("Proposal, needs a new string approved by the owner: Add topic at 100 topics (or unreadable list) must answer")
    @Test fun addTopicThatReturnsMinusOneGivesFeedback() {
        val handler = SrcPin.between(topics, "vali=Settings.addTopic(ctx,Topic(newName));", "}}")
        assertTrue("a result below 0 must reach a visible line, not be dropped: $handler", handler.contains("if(i>=0)open(i)else"))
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
