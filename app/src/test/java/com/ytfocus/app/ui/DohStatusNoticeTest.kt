package com.ytfocus.app.ui

import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.PrivateDnsMode
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** lane/doh-visible. Status line "Secure DNS blocked: N" plus one hint sentence; never the single Home line. RED: HomeNotice.DOH_BLOCKED and the strings do not exist. NOT run. */
class DohStatusNoticeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun all(n: Int, running: Boolean = true) =
        homeEvidenceNotices(running, InjectEvidence.Snapshot(0, 1, 1, false, dohBlocked = n), PrivateDnsMode.OFF, CaNote.NONE)

    @Test fun hiddenAtZeroAndWhenStopped() { assertTrue(all(0).isEmpty()); assertTrue(all(3, running = false).isEmpty()) }
    @Test fun shownWhenCountIsAboveZero() = assertEquals(listOf(HomeNotice.DOH_BLOCKED), all(1))
    @Test fun neverTheSingleHomeLineNorAnAttentionNote() {
        assertNull(homeLineNotice(all(5)))
        assertFalse(HomeNotice.DOH_BLOCKED.onHome)
    }
    @Test fun stringsExistInEnglishAndVietnamese() {
        for (dir in listOf("values", "values-vi")) {
            val x = File("src/main/res/$dir/strings.xml").readText()
            assertTrue("$dir status_doh_blocked", Regex("""name="status_doh_blocked">[^<]*%1\${'$'}d""").containsMatchIn(x))
            assertTrue("$dir status_doh_hint", x.contains("name=\"status_doh_hint\""))
        }
    }
}
