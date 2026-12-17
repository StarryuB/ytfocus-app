package com.ytfocus.app.proposal

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

/**
 * Source: docs/HOME_KEYWORDS_BOX_STATES.md (write fails). CLOSED 2026-12-17: the page reads the answer of setKeywords and says, in one line
 * in its polite live region, that the keywords were not saved. Compiled and run with the JVM suite; the same case is followed in node by
 * tools/home-keywords-box-states.js. The write itself is tested against a real store in data/SettingsStoreHostileTest.
 */
class HomeKeywordsSaveFailureRedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
    private val store = SrcPin.flatOf("src/main/java/com/ytfocus/app/data/Settings.kt")

    @Test fun keywordsPageReadsTheWriteResult() {
        val page = SrcPin.between(home, "funKeywordsPage(", "internalfunHomeNoticeLabel(")
        assertTrue("every write on the page must use the result of setKeywords (false means the write did not land)",
            SrcPin.count(page, "!Settings.setKeywords(ctx,") == 3)
        assertTrue("a failed write must raise the flag the page shows", page.contains("kwSaveFailed=true") || page.contains("kwSaveFailed=!Settings.setKeywords"))
        assertTrue("the line must be one polite live region under the box",
            page.contains("if(kwSaveFailed)Label(stringResource(R.string.keywords_save_failed)") && page.contains("liveRegion=androidx.compose.ui.semantics.LiveRegionMode.Polite"))
        /* the other callers keep the old behaviour: guarded still returns Unit and swallows the failure */
        val g = SrcPin.between(store, "privatesuspendfunguarded(", "privatefunFlow<Preferences>.safe()")
        assertTrue("guarded must still swallow a failed write for every other caller", g.contains("catch(e:java.io.IOException)") && g.contains("SwallowLog.w") && !g.contains("):Boolean"))
        assertTrue("setKeywords answers through guardedOr", store.contains("suspendfunsetKeywords(ds:DataStore<Preferences>,text:String):Boolean=guardedOr(\"edit\")"))
        assertTrue("the topic mutators still swallow through guarded", SrcPin.count(store, "guarded(\"edit\")") >= 5)
    }
}
