package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/* lane/log-privacy-audit + channel-handle-in-path-log. Source scan (working directory is app/). Even in a debuggable build (Dbg on), a proxy log line must not carry the query string of a request
   (/results?search_query=..., /youtubei/v1/search?...) or the handle of a channel (/@name): the big-skip, br-skip and TTFB lines in Http1.kt log the request path through Http1.logPath. */
class LogQueryPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val http1 = File("src/main/java/com/ytfocus/app/proxy/Http1.kt")
    private val target = "reqLine.substringAfter(' ')"

    @Test fun theScanSeesHttp1() { assertTrue(http1.absolutePath, http1.exists() && http1.readText().length > 10_000) }

    @Test fun aLogLineThatNamesTheRequestTargetGoesThroughLogPath() {
        val sites = http1.readLines().mapIndexed { i, l -> "Http1.kt:${i + 1}: ${l.trim()}" }
            .filter { (it.contains("ProxyLog.") || it.contains("TtfbLog.") || it.contains("brSkipMessage(")) && it.contains(target) }
        assertTrue("big-skip x2 and br-skip x1 name the target: found ${sites.size}", sites.size >= 3)
        val bad = sites.filter { !it.contains("logPath(reqLine.substringAfter(' ')") }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun theTimingLineGoesThroughLogPathToo() {
        val l = http1.readLines().filter { it.contains("TtfbLog.i(\"TTFB \" + host + ") }
        assertEquals(1, l.size)
        assertTrue(l[0], l[0].contains("logPath(path)"))
    }
}
