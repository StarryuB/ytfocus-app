package com.ytfocus.app.inject

import com.ytfocus.app.SrcPin
import org.junit.Assert.*
import org.junit.Test

/**
 * HttpFilterFetcher.get enforces the total deadline from the caller: fetchOnce (the whole fetch, same code as before) runs on a daemon worker and get waits on a latch for
 * totalTimeoutMs, because HttpURLConnection.disconnect() on JDK 21 waits for a stalled read and so never cut it. The behaviour is tested in FilterListFunctionsTest
 * (readBounded_aSlowDrip...); these pins name fetchOnce and keep the shape: the wait lives in get, never inside fetchOnce.
 * NOT COMPILED, NOT RUN.
 */
class FetchOnceDeadlinePinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val src = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/FilterList.kt")

    @Test fun getRunsFetchOnceOnAWorkerAndStopsWaitingAtTheTotalTimeout() {
        val g = SrcPin.between(src, "overridefunget(url:String,etag:String?):FilterFetcher.R{", "privatefunfetchOnce(")
        assertTrue(g.contains("box[0]=fetchOnce(url,etag,deadline)"))
        assertTrue(g.contains("it.isDaemon=true"))
        assertTrue(g.contains("done.await(totalTimeoutMs,java.util.concurrent.TimeUnit.MILLISECONDS)"))
        assertTrue("an answer that did not finish in time is Fail", g.contains("returnif(finished)box[0]?:FilterFetcher.R.FailelseFilterFetcher.R.Fail"))
    }

    @Test fun fetchOnceHasNoWaitOfItsOwn() {
        val f = SrcPin.between(src, "privatefunfetchOnce(url:String,etag:String?,deadline:Long):FilterFetcher.R{", "objectFilterUpdater")
        assertFalse(f.contains(".await("))
        assertTrue("the sig fetch shares the same deadline", f.contains("fetchSig(url,deadline)"))
    }
}
