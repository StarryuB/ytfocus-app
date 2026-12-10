package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket

/** Real-HTTP tests for HttpFilterFetcher, including the bounded read (minSdk 30 safe path). */
class FilterFetcherHttpTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun serve(body: ByteArray, etag: String? = null, code: Int = 200, block: (String) -> Unit) {
        val srv = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val t = Thread {
            try {
                while (true) {
                    val s = srv.accept()
                    s.soTimeout = 10_000
                    val inp = s.getInputStream()
                    val head = ByteArrayOutputStream()
                    val tail = IntArray(4)
                    while (true) {
                        val b = inp.read(); if (b < 0) break
                        head.write(b)
                        tail[0] = tail[1]; tail[1] = tail[2]; tail[2] = tail[3]; tail[3] = b
                        if (tail[0] == 13 && tail[1] == 10 && tail[2] == 13 && tail[3] == 10) break
                    }
                    val req = String(head.toByteArray(), Charsets.ISO_8859_1)
                    val inm = req.split("\r\n").firstOrNull { it.startsWith("If-None-Match:") }
                        ?.substringAfter(':')?.trim()
                    val out = s.getOutputStream()
                    when {
                        etag != null && inm == etag ->
                            out.write("HTTP/1.1 304 Not Modified\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        code == 200 -> {
                            val h = StringBuilder("HTTP/1.1 200 OK\r\nContent-Length: " + body.size + "\r\nConnection: close\r\n")
                            if (etag != null) h.append("ETag: ").append(etag).append("\r\n")
                            h.append("\r\n")
                            out.write(h.toString().toByteArray())
                            out.write(body)
                        }
                        else ->
                            out.write(("HTTP/1.1 " + code + " Error\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").toByteArray())
                    }
                    out.flush(); s.close()
                }
            } catch (_: Exception) { }
        }
        t.isDaemon = true; t.start()
        try { block("http://127.0.0.1:" + srv.localPort + "/filters.json") } finally { srv.close() }
    }

    @Test fun okBodyAndEtagCaptured() {
        val body = "{\"version\":1}".toByteArray()
        serve(body, etag = "v1tag") { url ->
            val r = HttpFilterFetcher().get(url, null)
            assertTrue(r is FilterFetcher.R.Ok)
            r as FilterFetcher.R.Ok
            assertEquals(String(body), r.body)
            assertEquals("v1tag", r.etag)
        }
    }

    @Test fun notModifiedWhenEtagMatches() {
        serve("x".toByteArray(), etag = "tag1") { url ->
            assertSame(FilterFetcher.R.NotModified, HttpFilterFetcher().get(url, "tag1"))
        }
    }

    @Test fun bodyOverMaxBytesFails() {
        val big = ByteArray(FilterList.MAX_BYTES + 1) { 'a'.code.toByte() }
        serve(big) { url ->
            assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(url, null))
        }
    }

    @Test fun bodyExactlyMaxBytesAccepted() {
        val ok = ByteArray(FilterList.MAX_BYTES) { 'b'.code.toByte() }
        serve(ok) { url ->
            val r = HttpFilterFetcher().get(url, null)
            assertTrue(r is FilterFetcher.R.Ok)
            assertEquals(FilterList.MAX_BYTES, (r as FilterFetcher.R.Ok).body.toByteArray(Charsets.UTF_8).size)
        }
    }

    @Test fun httpErrorFails() {
        serve(ByteArray(0), code = 500) { url ->
            assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(url, null))
        }
    }

    @Test fun unreachableHostFails() {
        assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get("http://127.0.0.1:1/x", null))
    }
}
