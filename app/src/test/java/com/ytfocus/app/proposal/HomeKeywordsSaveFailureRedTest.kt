package com.ytfocus.app.proposal

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

/**
 * PROPOSAL test, not part of the gate. Source: docs/HOME_KEYWORDS_BOX_STATES.md (write fails: SILENT).
 * Fails on today's code. @Ignore until the owner approves the text. The app is NOT changed by this file.
 * NOT COMPILED, NOT RUN (gradle is paused); the RED claim is from reading the source (see tools/home-keywords-box-states.js, run with node).
 */
class HomeKeywordsSaveFailureRedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")

    @Ignore("Proposal, needs a new string approved by the owner: a failed keyword write must reach the screen")
    @Test fun keywordsPageReadsTheWriteResult() {
        val page = SrcPin.between(home, "funKeywordsPage(", "internalfunHomeNoticeLabel(")
        assertTrue("the page must use the result of setKeywords (false means the write failed)",
            page.contains("=Settings.setKeywords") || page.contains("if(!Settings.setKeywords"))
    }
}
