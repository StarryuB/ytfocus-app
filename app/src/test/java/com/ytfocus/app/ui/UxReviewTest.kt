package com.ytfocus.app.ui

import com.ytfocus.app.inject.Topic
import com.ytfocus.app.inject.Topics
import com.ytfocus.app.inject.Topics.TopicText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UX review lane: Y1 (pending text vs toggles), Y2 (skip notifications), Y4 (two-tap delete). Pure JVM, no shared state. */
class UxReviewTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun y1_pendingTextKeepsStoredEnabledAndMode() {
        val stored = Topic("A", show = true, enabled = false)
        val merged = Topics.mergeText(stored, TopicText("B", listOf("x"), listOf("c")))
        assertFalse("enabled must stay off", merged.enabled)
        assertTrue("mode must stay show-only", merged.show)
        assertEquals("B", merged.name)
        assertEquals(listOf("x"), merged.keywords)
        assertEquals(listOf("c"), merged.channels)
    }

    @Test fun y1_textWrittenAfterToggleThroughTheStoreKeepsToggle() {
        var json: String? = Topics.append(null, Topic("A"))
        json = Topics.replaceAt(json, 0) { it.copy(enabled = false) }
        json = Topics.replaceAt(json, 0) { Topics.mergeText(it, TopicText("A", listOf("k"), emptyList())) }
        val t = Topics.fromJson(json).single()
        assertFalse(t.enabled)
        assertEquals(listOf("k"), t.keywords)
    }

    @Test fun y2_skippingNotificationsMovesOn() =
        assertEquals(SetupFlow.CERT, SetupFlow.stepFor(false, false, false, true, false, skippedNotif = true))

    @Test fun y2_withoutSkipStillStartsAtNotifications() =
        assertEquals(SetupFlow.NOTIF, SetupFlow.stepFor(false, false, false, false, false))

    @Test fun y4_deleteHasAFiveSecondUndoInsteadOfASecondTap() = assertEquals(5_000L, TopicUndo.WINDOW_MS)
}
