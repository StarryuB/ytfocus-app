package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.io.File

/**
 * lane/keyword-cc-bidi (3): one deadline (30 s in production, 3 s here) covers the list AND the .sig. A list that arrives late plus a dripping sig must end by the SAME deadline
 * (a second, fresh deadline for the sig would make it about 2x), and when it ends the current list stays (no update, not applied). NOT run here (no JVM on the rig).
 */
class FilterSharedDeadlineTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val json get() = File("../filters/filters.json").readText()
    private class Srv(val h: (Socket, String) -> Unit) {
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")); val port = ss.localPort
        init { Thread { while (!ss.isClosed) { try { val s = ss.accept(); Thread { try { val line = s.getInputStream().bufferedReader().readLine() ?: ""; h(s, line.split(" ").getOrElse(1) { "" }) } catch (_: Throwable) {} finally { try { s.close() } catch (_: Throwable) {} } }.also { it.isDaemon = true }.start() } catch (_: Throwable) {} } }.also { it.isDaemon = true }.start() }
        fun url() = "http://127.0.0.1:$port/filters.json"
        fun close() { try { ss.close() } catch (_: Throwable) {} }
    }
    private fun Socket.w(s: String) { getOutputStream().write(s.toByteArray(Charsets.ISO_8859_1)); getOutputStream().flush() }
    private fun Socket.w(b: ByteArray) { getOutputStream().write(b); getOutputStream().flush() }

    private fun slowListThenDrippingSig() = Srv { s, p ->
        if (p.endsWith(".sig")) { s.w("HTTP/1.1 200 OK\r\nContent-Length: 4000\r\nConnection: close\r\n\r\n"); while (true) { s.w("A"); Thread.sleep(500) } }
        else { Thread.sleep(2_000); val b = json.toByteArray(); s.w("HTTP/1.1 200 OK\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n"); s.w(b) }
    }

    @Test fun listAfterTwoSecondsPlusDrippingSigEndsAtTheOneDeadline() {
        val srv = slowListThenDrippingSig()
        try {
            val t0 = System.nanoTime()
            val r = HttpFilterFetcher(totalTimeoutMs = 3_000).get(srv.url(), null)
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertTrue("took $ms ms: the sig got its own fresh deadline", ms < com.ytfocus.app.Slow.ms(4_500))
            assertTrue("$r", r is FilterFetcher.R.Fail || (r is FilterFetcher.R.Ok && r.sig == null))
        } finally { srv.close() }
    }

    @Test fun whenTheDeadlineHitsTheCurrentListStays() {
        val srv = slowListThenDrippingSig()
        val dir = createTempDir("ytf-deadline")
        try {
            val store = FilterStore(dir) { _, sg -> sg != null }
            val bundled = FilterList.parse(json)!!
            var applied: FilterList? = null
            val o = FilterUpdater.update(bundled, store, HttpFilterFetcher(totalTimeoutMs = 3_000), 1_000_000_000L, true, urls = listOf(srv.url())) { applied = it }
            assertNull("no list applied after the deadline", applied)
            assertNotEquals(FilterUpdater.Outcome.UPDATED, o)
            assertNull("nothing saved", store.loadList())
        } finally { srv.close(); dir.deleteRecursively() }
    }
}
