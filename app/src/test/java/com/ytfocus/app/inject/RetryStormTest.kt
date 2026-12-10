package com.ytfocus.app.inject

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NOT COMPILED, NOT RUN. Filters.refresh() is called on every page the proxy rewrites (many handler threads) and at every app start (force).
 * 1) inFlight was a plain @Volatile Boolean checked, then set after reading the "last checked" file: two pages at once both pass and start two download threads (each up to 30 s and several URLs). It must be one atomic compare-and-set.
 * 2) The 1 h offline retry lives only in the "last checked" file. markChecked swallows a write error (full disk, unwritable folder), then every page starts a fresh download as soon as the last one ends. A non-forced refresh also keeps an in-memory floor of OFFLINE_RETRY_MS between attempts.
 */
class RetryStormTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src() = File("src/main/java/com/ytfocus/app/inject/FilterList.kt").readText().replace(Regex("\\s+"), "")

    @Test fun onlyOneRefreshThreadCanStart() {
        val s = src()
        assertFalse("check-then-set race", s.contains("@Volatileprivatevarinflight=false".replace("inflight", "inFlight")))
        assertTrue(s.contains("privatevalinFlight=java.util.concurrent.atomic.AtomicBoolean(false)"))
        assertTrue(s.contains("if(!inFlight.compareAndSet(false,true))return"))
        assertTrue(s.contains("}finally{inFlight.set(false)}"))
    }

    @Test fun anUnwritableStampStillCannotCauseBackToBackDownloads() {
        val s = src()
        val body = s.substringAfter("funrefresh(force:Boolean=false,fetcher:FilterFetcher=HttpFilterFetcher()){").take(700)
        assertTrue(body.contains("lastAttemptMs"))
        assertTrue(body.contains("FilterUpdater.OFFLINE_RETRY_MS"))
        assertTrue(body.indexOf("FilterUpdater.OFFLINE_RETRY_MS") < body.indexOf("compareAndSet"))
        assertTrue(body.indexOf("compareAndSet") < body.indexOf("lastAttemptMs=now"))
    }
}
