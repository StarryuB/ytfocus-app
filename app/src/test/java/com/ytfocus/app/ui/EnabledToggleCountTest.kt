package com.ytfocus.app.ui

import com.ytfocus.app.inject.Config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PROPOSAL (needs main's OK): the number next to "Blocks" on Home must follow what the Blocks page shows.
 * The page lists every TOGGLE_LABELS switch (29), but the old count (hide* only, 24) missed 5, so turning on
 * autoplay-off, annotations-off, comment filter, show-only topics or "open Subscriptions instead of Home" changes
 * a switch on that page without changing the Home number.
 */
class EnabledToggleCountTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun everySwitchOnTheBlocksPageChangesTheHomeNumber() {
        val base = Config()
        val stuck = mutableListOf<String>()
        for ((field, _) in TOGGLE_LABELS) {
            val flipped = Config.with(base, field, !Config.valueOf(base, field))
            val d = enabledToggleCount(flipped) - enabledToggleCount(base)
            /* turning the Home redirect on also silences hideSubscriptions (Config.isIgnored), which then stops counting */
            val silenced = if (field == "redirectHomeToSubs" && !Config.valueOf(base, field) && Config.valueOf(base, "hideSubscriptions")) 1 else 0
            val want = (if (Config.valueOf(base, field)) -1 else 1) - silenced
            if (d != want) stuck += "$field: delta $d, expected $want"
        }
        assertTrue("switches that do not move the count: $stuck", stuck.isEmpty())
    }

    @Test fun countNeverExceedsSwitchesShown() {
        var all = Config()
        for ((f, _) in TOGGLE_LABELS) all = Config.with(all, f, true)
        /* all on: the redirect is on, so hideSubscriptions is ignored and not counted */
        assertEquals(TOGGLE_LABELS.size - 1, enabledToggleCount(all))
    }
}
