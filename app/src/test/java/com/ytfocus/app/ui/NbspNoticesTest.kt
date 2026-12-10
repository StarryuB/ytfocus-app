package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A count is joined to its noun with U+00A0 where the measure found a lone number at a line end (tools/vi-largefont-measure.py, "Number left alone"):
 * certificate expiry (Home attention row and Certificate page), skipped responses (Status) and the keyword limit line (two numbers).
 * Strings are untouched; only the first space after each run of digits changes. NOT COMPILED, NOT RUN (gradle is paused). Fails until the calls are wrapped.
 */
class NbspNoticesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val nb = "\u00A0"
    private fun src(f: String) = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/$f")

    @Test fun everyNumberInTheLimitLineIsJoined() {
        assertEquals("Only the first 2000${nb}lines or 256${nb}KiB are kept, 200${nb}characters each.", nbspAfterNumbers("Only the first 2000 lines or 256 KiB are kept, 200 characters each."))
        assertEquals("Chỉ giữ 2000${nb}dòng đầu, tối đa 256${nb}KiB, mỗi dòng 200${nb}ký tự.", nbspAfterNumbers("Chỉ giữ 2000 dòng đầu, tối đa 256 KiB, mỗi dòng 200 ký tự."))
        assertEquals("none", nbspAfterNumbers("none"))
        assertEquals(nbspAfterNumber("5 days"), nbspAfterNumbers("5 days"))
    }

    @Test fun certificateExpiryAndSkippedResponsesAreJoined() {
        assertTrue(src("HomeScreen.kt").contains("nbspAfterNumber(pluralStringResource(R.plurals.attn_cert_expiring,maxOf(caDays,0),maxOf(caDays,0)))"))
        assertTrue(src("HomeScreen.kt").contains("nbspAfterNumber(pluralStringResource(R.plurals.status_json_skipped,ev.skipped,ev.skipped))"))
        assertTrue(src("CertScreen.kt").contains("nbspAfterNumber(androidx.compose.ui.res.pluralStringResource(R.plurals.home_cert_expiring,maxOf(daysLeft?:0,0),maxOf(daysLeft?:0,0)))"))
    }

    @Test fun theLimitLineIsJoinedOnBothScreens() {
        val t = "nbspAfterNumbers(stringResource(R.string.kw_truncated,com.ytfocus.app.inject.KeywordText.MAX_LINES,com.ytfocus.app.inject.KeywordText.MAX_LINE_CHARS))"
        assertTrue(src("HomeScreen.kt").contains(t))
        assertTrue(src("TopicsUi.kt").contains(t))
    }
}
