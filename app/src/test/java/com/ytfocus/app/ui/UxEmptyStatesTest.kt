package com.ytfocus.app.ui

import com.ytfocus.app.R
import com.ytfocus.app.inject.FilterUpdater
import com.ytfocus.app.proxy.CA_DAYS_UNKNOWN
import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.BackgroundLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Error and empty states always have a one-tap next step (or are plain facts), and no extra explanation text. */
class UxEmptyStatesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File("src/main/$p"), File("app/src/main/$p")).first { it.exists() }
    private val home = file("java/com/ytfocus/app/ui/HomeScreen.kt").readText()
    private fun strings(dir: String) = Regex("""<string name="(\w+)">([^<]*)</string>""").findAll(file("res/$dir/strings.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }

    @Test fun everyStartErrorHasAnAction() {
        assertEquals(ErrorAction.RETRY, errorAction(R.string.vpn_failed))
        assertEquals(ErrorAction.OPEN_CERT, errorAction(R.string.ca_failed))
        assertEquals(ErrorAction.GET_BROWSER, errorAction(R.string.browser_missing))
        assertEquals(ErrorAction.NONE, errorAction(null))
    }

    @Test fun homeShowsRetryForDeniedAndFailed() {
        assertTrue(home.contains("errorAction(startError)") && home.contains("R.string.retry_action"))
        assertTrue(home.contains("errorAction(startError) == ErrorAction.RETRY") && home.contains("errorAction(startError) == ErrorAction.OPEN_CERT"))
        assertTrue("denied has a retry too", Regex("""if \(startError == R\.string\.vpn_denied[^\n]*retry_action""").containsMatchIn(home))
        assertTrue("start is one function used by the button and the retry", home.contains("retry_action)) { retryTapped = true; startFilter() }"))
    }

    @Test fun expiredCertificateIsNotExpiresInZeroDays() {
        assertTrue(caExpired(-1)); assertTrue(caExpired(-400))
        assertFalse(caExpired(0)); assertFalse(caExpired(29)); assertFalse(caExpired(CA_DAYS_UNKNOWN)); assertFalse(caExpired(Int.MAX_VALUE))
        val row = home.substring(home.indexOf("Attn.CERT_EXPIRING ->"), home.indexOf("Attn.LOCKDOWN_OFF ->"))
        assertTrue(row.contains("caExpired(") && row.contains("R.string.attn_cert_expired"))
    }

    @Test fun noPagesRowIsTappableToTheCertificate() {
        val row = home.substring(home.indexOf("Attn.NO_PAGES ->"), home.indexOf("Attn.CANARY"))
        assertTrue(row.contains("R.string.attn_no_pages") && row.contains("openCert"))
    }

    @Test fun failedFilterDownloadIsOnStatusWithARetryTap() {
        assertTrue(filtersFailed(FilterUpdater.Outcome.REJECTED))
        /* the row means "the list we were sent is bad". OFFLINE now also covers a captive portal or a proxy page (a 200 that is not a
           JSON object), which is the network's fault and must not accuse the list; STALE is the publisher being behind, which the 14 day
           staleness row owns. Neither raises this one. */
        for (o in listOf(null, FilterUpdater.Outcome.UPDATED, FilterUpdater.Outcome.UNCHANGED, FilterUpdater.Outcome.STALE, FilterUpdater.Outcome.OFFLINE, FilterUpdater.Outcome.SKIPPED)) assertFalse("$o", filtersFailed(o))
        assertEquals(setOf(Attn.FILTERS_FAILED), attentionSet(CaNote.NONE, false, emptyList(), BackgroundLimits.Note.NONE, filters = true))
        assertEquals(2, Attn.FILTERS_FAILED.tier)
        assertEquals(listOf(Attn.FILTERS_FAILED), pickAttention(setOf(Attn.FILTERS_FAILED)).rows)
        val row = home.substring(home.indexOf("Attn.FILTERS_FAILED ->"), home.indexOf("Attn.ECH ->"))
        assertTrue(row.contains("onRetryFilters(); com.ytfocus.app.inject.Filters.refresh(force = true)") && row.contains("R.string.attn_filters_failed"))
    }

    @Test fun newStringsExistInBothLanguagesAndNotesAreShort() {
        val en = strings("values"); val vi = strings("values-vi")
        for (k in listOf("retry_action", "attn_no_pages", "attn_cert_expired", "attn_filters_failed", "filters_title", "home_cert_expired")) {
            assertTrue("$k EN", en[k]?.isNotBlank() == true); assertTrue("$k VI", vi[k]?.isNotBlank() == true)
            if (k.startsWith("attn_")) { assertTrue("$k EN <= 45", en[k]!!.length <= 45); assertTrue("$k VI <= 45", vi[k]!!.length <= 45) }
        }
    }
}
