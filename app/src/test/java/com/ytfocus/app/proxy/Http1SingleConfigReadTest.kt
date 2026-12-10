package com.ytfocus.app.proxy

import com.ytfocus.app.SrcPin
import org.junit.Assert.*
import org.junit.Test

/** Source pin: the response path reads FilterConfig.current once and decides from that one snapshot. */
class Http1SingleConfigReadTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val src = SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/Http1.kt")

    @Test fun oneReadOfCurrentInHttp1() {
        assertEquals(1, SrcPin.count(src, "FilterConfig.current"))
    }

    @Test fun readComesBeforeBothDecisions() {
        val read = src.indexOf("valcfg=FilterConfig.current")
        val show = src.indexOf("valexemptShow=(!cfg.showOnChannels&&")
        val json = src.indexOf("valwantsJson=isJson&&cfg.needsJsonFilter()&&")
        assertTrue(read >= 0 && show > read && json > show)
    }
}
