package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger

/**
 * fetchSig opens no connection once the total deadline has passed (866f6913): get() answers Fail at the deadline, and the
 * abandoned worker that is still inside fetchOnce must not start a new request for the .sig. fetchSig is private, so the
 * test calls it by reflection with a deadline already in the past and counts the connections a local server accepts.
 * The control call (deadline in the future) proves the server and the reflection path work, so a null result and a zero
 * count cannot come from a broken harness. SYNTHETIC data. NOT COMPILED, NOT RUN.
 * Expected: fetchSig_noConnectionAfterTheDeadline GREEN at 4d47b651; RED when the first line of fetchSig (the
 * "System.nanoTime() - deadline > 0" guard) is removed (the expired call then connects: count 1, and the watchdog
 * disconnect races the read, so the result may be null or the sig, but the count is what fails).
 */
class FetchSigDeadlineTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun fetchSig(f: HttpFilterFetcher, url: String, deadline: Long): String? =
        HttpFilterFetcher::class.java.getDeclaredMethod("fetchSig", String::class.java, java.lang.Long.TYPE)
            .apply { isAccessible = true }.invoke(f, url, deadline) as String?

    private fun withSigServer(block: (String, AtomicInteger) -> Unit) {
        val srv = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val accepted = AtomicInteger()
        val t = Thread {
            try {
                while (true) {
                    val s = srv.accept(); accepted.incrementAndGet()
                    Thread {
                        try {
                            s.soTimeout = 5_000
                            val inp = s.getInputStream(); var tail = 0
                            while (true) { val b = inp.read(); if (b < 0) break; tail = (tail shl 8) or b; if (tail == 0x0D0A0D0A) break }
                            val body = "SIG123".toByteArray()
                            val o = s.getOutputStream()
                            o.write(("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray())
                            o.write(body); o.flush(); s.close()
                        } catch (_: Exception) { try { s.close() } catch (_: Exception) {} }
                    }.also { it.isDaemon = true }.start()
                }
            } catch (_: Exception) { }
        }
        t.isDaemon = true; t.start()
        try { block("http://127.0.0.1:" + srv.localPort + "/f.json", accepted) } finally { srv.close() }
    }

    @Test fun fetchSig_withTheDeadlineInTheFutureReadsTheSig() {
        withSigServer { url, accepted ->
            val sig = fetchSig(HttpFilterFetcher(), url, System.nanoTime() + 5_000_000_000L)
            assertEquals("SIG123", sig)
            assertEquals("one connection for the .sig", 1, accepted.get())
        }
    }

    @Test fun fetchSig_noConnectionAfterTheDeadline() {
        withSigServer { url, accepted ->
            val sig = fetchSig(HttpFilterFetcher(), url, System.nanoTime() - 1_000_000_000L)
            assertNull("an expired deadline answers null", sig)
            Thread.sleep(com.ytfocus.app.Slow.ms(300))   /* an accept would already have happened; give a late one time to show */
            assertEquals("no connection was opened for the .sig after the deadline", 0, accepted.get())
        }
    }
}
