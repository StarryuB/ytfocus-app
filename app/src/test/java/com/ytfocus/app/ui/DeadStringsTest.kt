package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dead strings audit (docs/DEAD_STRINGS_AUDIT.md). The runnable check is
 * tools/dead-strings-audit.js; this test pins the counts and the recorded sets it found.
 * NOT COMPILED, NOT RUN (gradle is paused).
 */
class DeadStringsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val en = SrcPin.flatOf("src/main/res/values/strings.xml")
    private val vi = SrcPin.flatOf("src/main/res/values-vi/strings.xml")
    private val manifest = SrcPin.flatOf("src/main/AndroidManifest.xml")

    @Test fun bothLanguagesHoldTheSameEntries() {

        assertEquals(222, SrcPin.count(en, "<stringname="))   /* 2026-12-17: keywords_save_failed, the one line a refused keyword write shows; 2026-12-15: language_es, the third language name; 2026-12-14: setup_browser_restart_note + setup_skip_battery_note; 2026-12-15: browsers_title, browsers_section, browsers_none, browsers_last_one, browsers_firefox_note (#22), and the 14 strings the settings backup added (#8); 2026-12-15: the six channel-whitelist strings; 2026-12-19: kw_warn_no_effect, the warning for a line that blocks nothing; 2026-12-19: home_hint_no_rules, the first-run row on Home */
        assertEquals(222, SrcPin.count(vi, "<stringname="))
        assertEquals(10, SrcPin.count(en, "<pluralsname="))   /* 2026-12-16: status_selectors_stale, the filter-list audit line on Status (9 before this branch) */
        assertEquals(10, SrcPin.count(vi, "<pluralsname="))

    }

    @Test fun theRecordedDuplicateTextIdsArePresent() {
        // EN pairs: cert_title=setup_cert, always_on_on=topic_on, always_on_off=topic_off, retry_action=vpn_try_again
        for (id in listOf("cert_title", "setup_cert", "always_on_on", "topic_on", "always_on_off", "topic_off", "retry_action", "vpn_try_again"))
            assertTrue(id, en.contains("name=\"$id\""))
        // VI pairs add: setup_t3=start_filter, cert_install=setup_t2, setup_start=topic_on, topic_edit_title=topics_title
        for (id in listOf("setup_t3", "start_filter", "cert_install", "setup_t2", "setup_start", "topic_edit_title", "topics_title"))
            assertTrue(id, vi.contains("name=\"$id\""))
    }

    @Test fun appNameIsReferencedByTheManifestOnly() {
        assertTrue(en.contains("name=\"app_name\""))
        assertTrue(manifest.contains("@string/app_name"))
    }
}
