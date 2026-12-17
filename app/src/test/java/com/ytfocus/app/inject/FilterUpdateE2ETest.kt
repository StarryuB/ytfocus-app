package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * End to end on the JVM: real HttpFilterFetcher over a local HTTP server (body + .sig), real FilterUpdater and
 * FilterStore on disk. Bad or stale lists must leave the old list, its cache and its ETag untouched.
 */
class FilterUpdateE2ETest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private fun gen() = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val maintainer = gen()
    private val attacker = gen()
    private fun sign(text: String, k: KeyPair = maintainer) =
        Base64.getEncoder().encodeToString(Signature.getInstance("SHA256withECDSA").apply { initSign(k.private); update(text.toByteArray()) }.sign())
    private fun store(dir: File) = FilterStore(dir) { t, s -> FilterVerifier.verify(t, s, maintainer.public) }

    private class Resp(val body: ByteArray?, val etag: String? = null)
    private val routes = ConcurrentHashMap<String, Resp>()

    private fun withServer(block: (String) -> Unit) {
        val srv = ServerSocket(0)
        val t = Thread {
            try {
                while (true) {
                    val s = srv.accept(); s.soTimeout = 10_000
                    val inp = s.getInputStream(); val head = ByteArrayOutputStream(); var last = 0
                    while (true) { val b = inp.read(); if (b < 0) break; head.write(b); last = (last shl 8) or b; if (last == 0x0D0A0D0A) break }
                    val lines = String(head.toByteArray(), Charsets.ISO_8859_1).split("\r\n")
                    val path = lines[0].split(' ').getOrElse(1) { "/" }
                    val inm = lines.firstOrNull { it.startsWith("If-None-Match:") }?.substringAfter(':')?.trim()
                    val r = routes[path]
                    val out = s.getOutputStream()
                    when {
                        r?.body == null -> out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        r.etag != null && inm == r.etag -> out.write("HTTP/1.1 304 Not Modified\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        else -> {
                            out.write(("HTTP/1.1 200 OK\r\nContent-Length: ${r.body.size}\r\nConnection: close\r\n" + (if (r.etag != null) "ETag: ${r.etag}\r\n" else "") + "\r\n").toByteArray())
                            out.write(r.body)
                        }
                    }
                    out.flush(); s.close()
                }
            } catch (_: Exception) { }
        }
        t.isDaemon = true; t.start()
        try { block("http://127.0.0.1:${srv.localPort}/filters.json") } finally { srv.close() }
    }

    private fun publish(v: Int, sig: String = sign(ver(v)), etag: String = "v$v", text: String = ver(v)) {
        routes["/filters.json"] = Resp(text.toByteArray(), etag)
        routes["/filters.json.sig"] = Resp(sig.toByteArray())
    }

    private fun run(url: String, current: FilterList, st: FilterStore, now: Long, got: MutableList<FilterList>) =
        FilterUpdater.update(current, st, HttpFilterFetcher(), now, true, listOf(url)) { got += it }

    @Test fun fullLoopApplyRejectRollbackAndRestart() = withServer { url ->
        val dir = tmp.newFolder("cache")
        val st = store(dir)
        val bundled = FilterList.parse(ver(1))!!
        val got = mutableListOf<FilterList>()

        publish(2)
        assertEquals(FilterUpdater.Outcome.UPDATED, run(url, bundled, st, 1000, got))
        assertEquals(2, got.single().version)
        assertEquals(2, st.loadList()!!.version)
        assertEquals("v2", st.etag())
        /* restart: a fresh store on the same directory still serves the signed v2 */
        assertEquals(2, store(dir).loadList()!!.version)

        val v2 = got.single(); got.clear()
        /* attacker body with the attacker's signature */
        publish(3, sig = sign(ver(3), attacker))
        assertEquals(FilterUpdater.Outcome.REJECTED, run(url, v2, st, 2000, got))
        /* body changed after signing */
        publish(3, sig = sign(ver(3)), text = ver(3).replaceFirst("ytf-hide-home", "ytf-hide-hom3"))
        assertEquals(FilterUpdater.Outcome.REJECTED, run(url, v2, st, 3000, got))
        /* signature missing (.sig 404) */
        publish(3); routes.remove("/filters.json.sig")
        assertEquals(FilterUpdater.Outcome.REJECTED, run(url, v2, st, 4000, got))
        assertTrue("nothing applied", got.isEmpty())
        assertEquals("cache still v2", 2, store(dir).loadList()!!.version)
        assertEquals("etag untouched", "v2", st.etag())

        /* downgrade: validly signed older version is not applied */
        publish(1)
        assertEquals("a signed older list: the publisher is behind, nothing applied", FilterUpdater.Outcome.STALE, run(url, v2, st, 5000, got))
        assertTrue(got.isEmpty())
        assertEquals(2, store(dir).loadList()!!.version)

        /* valid higher version applies, then a repeat request is answered 304 */
        publish(4)
        assertEquals(FilterUpdater.Outcome.UPDATED, run(url, v2, st, 6000, got))
        assertEquals(4, got.single().version)
        val v4 = got.single(); got.clear()
        assertEquals(FilterUpdater.Outcome.UNCHANGED, run(url, v4, st, 7000, got))
        assertEquals(4, store(dir).loadList()!!.version)

        /* the server goes away: offline leaves v4 in place */
        routes.clear()
        assertEquals(FilterUpdater.Outcome.REJECTED.let { FilterUpdater.Outcome.OFFLINE }, run(url, v4, st, 8000, got))
        assertEquals(4, store(dir).loadList()!!.version)
    }

    @Test fun listSignedByAttackerNeverTouchesDisk() = withServer { url ->
        val dir = tmp.newFolder("cache2")
        val st = store(dir)
        publish(9, sig = sign(ver(9), attacker))
        val got = mutableListOf<FilterList>()
        assertEquals(FilterUpdater.Outcome.REJECTED, run(url, FilterList.parse(ver(1))!!, st, 1000, got))
        assertTrue(got.isEmpty())
        assertNull(st.loadList())
        assertNull(st.etag())
        assertFalse(File(dir, "filters.json").exists())
    }
}
