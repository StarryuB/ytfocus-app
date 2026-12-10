package com.ytfocus.app.vpn

import com.ytfocus.app.proxy.publishUnlessStopped
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

/* Lifecycle races found by reading YtVpnService: a crash report from an old run, a proxy thread that outlives tearDown, stop() before the proxy has bound. */
class LifecycleRaceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun oldRunIsNotCurrentAfterBump() {
        val e = RunEpoch()
        val old = e.current()
        assertTrue(e.isCurrent(old))
        e.bump()
        assertFalse("a crash report from the run before the bump must be ignored", e.isCurrent(old))
        assertTrue(e.isCurrent(e.current()))
    }

    @Test fun eachBumpMakesEarlierRunsStale() {
        val e = RunEpoch()
        val a = e.current(); e.bump(); val b = e.current(); e.bump()
        assertFalse(e.isCurrent(a)); assertFalse(e.isCurrent(b))
    }

    @Test fun stoppedProxyIsNotReused() {
        assertFalse("thread still alive but proxy stopped", StartGate.proxyReusable(threadAlive = true, stopped = true))
        assertTrue(StartGate.proxyReusable(threadAlive = true, stopped = false))
        assertFalse(StartGate.proxyReusable(threadAlive = false, stopped = false))
        assertFalse(StartGate.proxyReusable(threadAlive = false, stopped = true))
    }

    private fun sock() = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))

    @Test fun socketBoundAfterStopIsClosedAndNotPublished() {
        val s = sock(); var published: ServerSocket? = null
        val ok = publishUnlessStopped(s, { true }) { published = it }
        assertFalse(ok); assertTrue("the port must be released", s.isClosed)
    }

    @Test fun socketBoundBeforeStopIsPublishedAndOpen() {
        val s = sock(); var published: ServerSocket? = null
        try {
            val ok = publishUnlessStopped(s, { false }) { published = it }
            assertTrue(ok); assertSame(s, published); assertFalse(s.isClosed)
        } finally { s.close() }
    }

    @Test fun stopIsCheckedAfterPublishing() {
        /* order matters: stop() sets the flag then closes the published socket; startBlocking publishes then reads the flag */
        val order = ArrayList<String>()
        val s = sock()
        publishUnlessStopped(s, { order.add("check"); false }) { order.add("publish") }
        s.close()
        assertEquals(listOf("publish", "check"), order)
    }
}
