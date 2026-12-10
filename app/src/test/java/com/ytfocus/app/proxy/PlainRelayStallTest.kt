package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.ServerSocket
import java.net.Socket

/**
 * The plain-HTTP fallback wraps the client answer stream in StallGuardOut (PLAIN_WRITE_STALL_MS) like Tunnel and MitmSession: a browser that stops reading cannot hold the relay thread on a blocked write. RED before the fix was the source pin; the stall test then verified the behavior on local sockets. NOT COMPILED, NOT RUN.
 */
class PlainRelayStallTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = File("src/main/java/com/ytfocus/app/proxy/$p").takeIf { it.isFile } ?: File("app/src/main/java/com/ytfocus/app/proxy/$p")

    @Test fun theStallGuardIsInTheSource() {
        val s = src("PlainRelay.kt").readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "").filterNot { it.isWhitespace() }
        assertTrue("the client answer stream must be a StallGuardOut", s.contains("StallGuardOut(client.outputStream,"))
        assertTrue("the guard must be registered with the watch", s.contains("Watch.add(guard)"))
        assertTrue("the guard must leave the watch however the relay ends (a leak would stall-sweep dead sockets for ever)", s.contains("finally{Watch.remove(guard)}"))
    }

    @Test fun aClientThatStopsReadingDoesNotHoldTheRelayThread() {
        assertEquals(PLAIN_READ_TIMEOUT_MS.toLong(), PLAIN_WRITE_STALL_MS)
        val origin = ServerSocket(0)
        Thread {
            try {
                val c = origin.accept()
                val inp = c.getInputStream(); val b = ByteArray(4096)
                while (true) { val r = inp.read(b); if (r < 0) break; if (String(b, 0, r).contains("\r\n\r\n")) break }
                val o = c.getOutputStream()
                o.write("HTTP/1.1 200 OK\r\nContent-Length: 8388608\r\n\r\n".toByteArray()); o.flush()
                val chunk = ByteArray(16384) { 'x'.code.toByte() }
                try { while (true) { o.write(chunk); o.flush() } } catch (_: Exception) {}   /* blocks once the browser never reads */
                try { c.close() } catch (_: Exception) {}
            } catch (_: Exception) {}
        }.apply { isDaemon = true; start() }
        val front = ServerSocket(0)
        val browser = Socket()
        browser.receiveBufferSize = 1024
        browser.connect(java.net.InetSocketAddress("127.0.0.1", front.localPort))
        val client = front.accept()
        val relay = Thread {
            try { relayPlainOnce(client, "GET / HTTP/1.1\r\nHost: 127.0.0.1:${origin.localPort}\r\n\r\n", { h, p -> Socket(h, p) }, 30_000, 500) } catch (_: Exception) {}
        }.apply { isDaemon = true; start() }
        relay.join(12_000)
        val stuck = relay.isAlive
        try { browser.close() } catch (_: Exception) {}; try { client.close() } catch (_: Exception) {}; try { front.close() } catch (_: Exception) {}; try { origin.close() } catch (_: Exception) {}
        assertFalse("a client that never reads held the relay thread past 12 s (stall bound 500 ms, watch sweep 1 s)", stuck)
    }
}
