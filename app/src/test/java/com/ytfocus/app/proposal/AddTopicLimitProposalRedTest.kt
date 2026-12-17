package com.ytfocus.app.proposal

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PROPOSAL tests, not part of the gate. Source: docs/ADD_TOPIC_SILENT_LIMIT.md, option 1 (hide the Add row and the Presets section at 100 topics).
 * Option 1 landed in the merged form (atCap / if(!full), 3bca577c); the pins are updated to that form and unignored (GREEN on today's code). The app is NOT changed by this file.
 * Compiled and run with the JVM suite. It is GREEN: the closed shape is pinned here, and tools/add-topic-limit-options.js follows the same
 * shape in node.
 */
class AddTopicLimitProposalRedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val topics = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")

    @Test fun addRowIsNotDrawnAtTheCap() {
        assertTrue("the Add row must sit under a size check", topics.contains("if(!full)Card{Entry(stringResource(R.string.topics_add)"))
    }

    @Test fun presetsAreNotDrawnAtTheCap() {
        assertTrue("the Presets section must sit under the same check", topics.contains("if(!full)Section(stringResource(R.string.topics_presets))"))
    }
}
