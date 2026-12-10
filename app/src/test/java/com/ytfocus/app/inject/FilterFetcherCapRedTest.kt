package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket

/**
 * lane/red-topics, base 70e8586. RED first for HttpFilterFetcher:
 *  (a) a whole fetch (headers and body) is capped at 30 s in total. Today only connect and read timeouts exist (10 s each, and the read
 *      timer restarts on every byte), so a server that drips one byte every 2 s keeps the fetch alive for as long as it likes.
 *  (b) a 304 answer when the request carried no If-None-Match (etag == null) is a failure, not "not modified".
 * Not compiled or run by the author. (a) is slow by design: about 30 s when GREEN, and it fails by JUnit timeout (45 s) while RED.
 * No new API is needed: the test uses the default HttpFilterFetcher() and the existing get(url, etag).
 */
class FilterFetcherCapRedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun readHead(inp: java.io.InputStream): String {
        val head = ByteArrayOutputStream(); val tail = IntArray(4)
        while (true) {
            val b = inp.read(); if (b < 0) break
            head.write(b)
            tail[0] = tail[1]; tail[1] = tail[2]; tail[2] = tail[3]; tail[3] = b
            if (tail[0] == 13 && tail[1] == 10 && tail[2] == 13 && tail[3] == 10) break
        }
        return String(head.toByteArray(), Charsets.ISO_8859_1)
    }

    /** Answers every request with [handler]; runs [block] with the URL; always closes the socket. */
    private fun server(handler: (java.net.Socket, String) -> Unit, block: (String) -> Unit) {
        val srv = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val t = Thread {
            try { while (true) { val s = srv.accept(); s.soTimeout = 60_000; Thread { try { handler(s, readHead(s.getInputStream())) } catch (_: Exception) { } finally { try { s.close() } catch (_: Exception) { } } }.also { it.isDaemon = true }.start() } } catch (_: Exception) { }
        }
        t.isDaemon = true; t.start()
        try { block("http://127.0.0.1:" + srv.localPort + "/filters.json") } finally { srv.close() }
    }

    // ---- (a) 30 s total cap ----
    @Test fun slowDripIsCutAtThirtySeconds() {
        val declared = 1000   /* declared length is small and valid; the body arrives one byte every 2 s, so it needs 2000 s */
        server({ s, _ ->
            val out = s.getOutputStream()
            out.write(("HTTP/1.1 200 OK\r\nContent-Length: $declared\r\nConnection: close\r\n\r\n").toByteArray()); out.flush()
            for (i in 0 until declared) { out.write('x'.code); out.flush(); Thread.sleep(2_000) }
        }) { url ->
            val t0 = System.nanoTime()
            val r = HttpFilterFetcher().get(url, null)
            val secs = (System.nanoTime() - t0) / 1_000_000_000.0
            assertSame(FilterFetcher.R.Fail, r)
            assertTrue("fetch took $secs s, cap is 30 s", secs <= com.ytfocus.app.Slow.ms(40_000) / 1000.0)
        }
    }
    @Test fun slowHeadersAreCutAtThirtySeconds() {
        server({ s, _ ->
            val out = s.getOutputStream()
            /* header trickles one byte every 2 s and never finishes */
            for (c in "HTTP/1.1 200 OK\r\nX-Slow: ") { out.write(c.code); out.flush(); Thread.sleep(2_000) }
            for (i in 0 until 1000) { out.write('a'.code); out.flush(); Thread.sleep(2_000) }
        }) { url ->
            val t0 = System.nanoTime()
            val r = HttpFilterFetcher().get(url, null)
            val secs = (System.nanoTime() - t0) / 1_000_000_000.0
            assertSame(FilterFetcher.R.Fail, r)
            assertTrue("fetch took $secs s, cap is 30 s", secs <= com.ytfocus.app.Slow.ms(40_000) / 1000.0)
        }
    }
    @Test fun fastResponseStillWorks() {   /* guard */
        val body = "{\"version\":1}".toByteArray()
        server({ s, _ ->
            val out = s.getOutputStream()
            out.write(("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nETag: t1\r\nConnection: close\r\n\r\n").toByteArray()); out.write(body); out.flush()
        }) { url ->
            val r = HttpFilterFetcher().get(url, null)
            assertTrue(r is FilterFetcher.R.Ok)
            assertEquals("t1", (r as FilterFetcher.R.Ok).etag)
        }
    }

    // ---- (b) 304 without an etag ----
    @Test fun notModifiedWithoutEtagIsFail() {
        server({ s, req ->
            assertTrue("test sends no If-None-Match", !req.contains("If-None-Match", ignoreCase = true))
            s.getOutputStream().write("HTTP/1.1 304 Not Modified\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        }) { url ->
            assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(url, null))
        }
    }
    @Test fun notModifiedWithEtagStaysNotModified() {   /* guard */
        server({ s, req ->
            assertTrue(req.contains("If-None-Match: t1", ignoreCase = true))
            s.getOutputStream().write("HTTP/1.1 304 Not Modified\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        }) { url ->
            assertSame(FilterFetcher.R.NotModified, HttpFilterFetcher().get(url, "t1"))
        }
    }
}
