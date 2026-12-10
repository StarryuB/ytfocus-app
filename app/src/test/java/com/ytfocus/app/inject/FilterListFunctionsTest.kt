package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Behavior tests for the FilterList.kt functions no test names: depthOk, smallInt, isIdent, readPair, readBounded, lengthMatches, fetchSig.
 * Each test is named after the function it checks. The functions are private; they are reached through what decides them
 * (FilterList.parse, FilterList.cssPreludes, FilterStore.loadList, HttpFilterFetcher.get against a local socket server). SYNTHETIC data.
 * NOT COMPILED, NOT RUN.
 */
class FilterListFunctionsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()

    private val bundledText: String by lazy { File("../filters/filters.json").readText() }
    private fun parseWith(extraKey: String): FilterList? = FilterList.parse(bundledText.replaceFirst("{", "{$extraKey,"))
    private fun withField(re: String, repl: String): String = bundledText.replaceFirst(Regex(re), repl)

    // ---------------- depthOk ----------------

    @Test fun depthOk_allowsSixteenLevelsAndRefusesSeventeen() {
        /* the document object is level 1: 15 more brackets make 16 (kept), 16 more make 17 (refused) */
        assertNotNull(parseWith("\"x\":" + "[".repeat(15) + "]".repeat(15)))
        assertNull(parseWith("\"x\":" + "[".repeat(16) + "]".repeat(16)))
        assertNull(parseWith("\"x\":" + "{\"a\":".repeat(16) + "1" + "}".repeat(16)))
    }

    @Test fun depthOk_doesNotCountBracketsInsideStringsAndHonoursEscapedQuotes() {
        assertNotNull(parseWith("\"x\":\"" + "[".repeat(40) + "\""))
        assertNotNull("an escaped quote does not end the string", parseWith("\"x\":\"a\\\"" + "[".repeat(40) + "\""))
        assertNotNull("an escaped backslash then the real end", parseWith("\"x\":\"a\\\\\",\"y\":[1]"))
        assertNull("brackets after the real end of the string do count", parseWith("\"x\":\"a\\\\\",\"y\":" + "[".repeat(17) + "]".repeat(17)))
    }

    // ---------------- smallInt ----------------

    @Test fun smallInt_acceptsOneToMaxAsIntOrLongAndNothingElse() {
        assertEquals(1_000_000, FilterList.parse(withField("\"version\":\\s*\\d+", "\"version\": 1000000"))!!.version)
        assertEquals(1, FilterList.parse(withField("\"version\":\\s*\\d+", "\"version\": 1"))!!.version)
        assertNull("0 is below the floor", FilterList.parse(withField("\"version\":\\s*\\d+", "\"version\": 0")))
        assertNull(FilterList.parse(withField("\"version\":\\s*\\d+", "\"version\": -3")))
        assertNull("one over MAX_VERSION", FilterList.parse(withField("\"version\":\\s*\\d+", "\"version\": 1000001")))
        assertNull("a Long past Int range", FilterList.parse(withField("\"version\":\\s*\\d+", "\"version\": 3000000000")))
        assertNull("a fraction", FilterList.parse(withField("\"version\":\\s*\\d+", "\"version\": 7.5")))
        assertNull("a string", FilterList.parse(withField("\"version\":\\s*\\d+", "\"version\": \"7\"")))
        assertNull("schema must be exactly 1", FilterList.parse(withField("\"schema\":\\s*\\d+", "\"schema\": 0")))
        assertNull(FilterList.parse(withField("\"schema\":\\s*\\d+", "\"schema\": 2")))
    }

    @Test fun smallInt_appliesToEveryRevokeEntry() {
        assertEquals(listOf(5, 1_000_000), parseWith("\"revoke\":[5,1000000]")!!.revoke)
        assertNull(parseWith("\"revoke\":[0]"))
        assertNull(parseWith("\"revoke\":[1000001]"))
        assertNull(parseWith("\"revoke\":[\"5\"]"))
        assertNull(parseWith("\"revoke\":[2.5]"))
    }

    // ---------------- isIdent ----------------

    private fun urlCase(prev: String) = FilterList.cssPreludes(".a{b:${prev}url(q{r}s)}")

    @Test fun isIdent_aUrlWordGluedToAnIdentifierCharIsNotAUrlFunction() {
        for (c in listOf("x", "X", "7", "-", "_", "\u00e9", "\u4e2d", "\u00b7", "\u2603")) {
            val got = urlCase(c)
            assertEquals("glued to '$c' it is plain text, so its brace opens a rule", listOf(".a", "b:${c}url(q"), got)
        }
    }

    @Test fun isIdent_aUrlAfterAnyOtherCharIsEmptiedSoItsBraceIsNotARule() {
        for (c in listOf(" ", ":", ",", ".", "(", "!", "/")) {
            assertEquals("after '$c' url(...) is a function", listOf(".a"), urlCase(c))
        }
        assertEquals(listOf(".a"), FilterList.cssPreludes(".a{b:URL(q{r}s)}"))
    }

    // ---------------- readPair ----------------

    private class Verifier(val ok: Boolean = true, val boom: Boolean = false) {
        val calls = CopyOnWriteArrayList<Pair<String, String?>>()
        val fn: (String, String?) -> Boolean = { t, s -> calls.add(t to s); if (boom) throw IllegalStateException("x"); ok }
    }
    private fun dir() = tmp.newFolder()
    private fun put(d: File, name: String, text: String) = File(d, name).writeText(text)

    @Test fun readPair_countsOnlyAJsonWhoseSignatureVerifiesThatSameText() {
        val d = dir(); put(d, "filters.json", bundledText); put(d, "filters.sig", "  SIG1\n")
        val v = Verifier()
        val l = FilterStore(d, v.fn).loadList()
        assertNotNull(l)
        assertEquals(1, v.calls.size)
        assertEquals("the verifier sees the whole text", bundledText, v.calls[0].first)
        assertEquals("the signature is trimmed", "SIG1", v.calls[0].second)
        assertNull("refused signature", FilterStore(d, Verifier(ok = false).fn).loadList())
        assertNull("a verifier that throws is a refusal", FilterStore(d, Verifier(boom = true).fn).loadList())
    }

    @Test fun readPair_aMissingSigFileIsAskedAsNullAndAJsonThatDoesNotParseIsNotAPair() {
        val d = dir(); put(d, "filters.json", bundledText)
        val v = Verifier()
        assertNotNull(FilterStore(d, v.fn).loadList())
        assertNull("no sig file: the verifier is asked with null", v.calls[0].second)
        val d2 = dir(); put(d2, "filters.json", "{not json"); put(d2, "filters.sig", "S")
        assertNull("signed but not a list", FilterStore(d2, Verifier().fn).loadList())
        assertNull("no files", FilterStore(dir(), Verifier().fn).loadList())
    }

    @Test fun readPair_malformedUtf8IsRefusedBeforeTheVerifierIsAsked() {
        val d = dir()
        File(d, "filters.json").writeBytes(bundledText.toByteArray(Charsets.UTF_8) + byteArrayOf(0xC3.toByte(), 0x28))
        put(d, "filters.sig", "S")
        val v = Verifier()
        assertNull(FilterStore(d, v.fn).loadList())
        assertEquals(0, v.calls.size)
    }

    @Test fun readPair_loadListFallsBackToThePreviousPairWhenTheCurrentOneIsBad() {
        val d = dir()
        put(d, "filters.json", "{torn"); put(d, "filters.sig", "CUR")
        put(d, "filters.json.prev", bundledText); put(d, "filters.sig.prev", "PREV")
        val v = Verifier()
        assertNotNull(FilterStore(d, v.fn).loadList())
        assertEquals("PREV", v.calls.last().second)
        put(d, "filters.json", bundledText)
        val v2 = Verifier()
        FilterStore(d, v2.fn).loadList()
        assertEquals("a good current pair wins, prev is not read", listOf("CUR"), v2.calls.map { it.second })
        val dBoth = dir(); put(dBoth, "filters.json", "{torn"); put(dBoth, "filters.json.prev", "{torn")
        assertNull(FilterStore(dBoth, Verifier().fn).loadList())
    }

    // ---------------- HTTP: readBounded / lengthMatches / fetchSig ----------------

    private class Raw(val head: String, val body: ByteArray, val stallAfter: Int = -1, val stallMs: Long = 0)
    private fun ok(body: ByteArray, cl: Long? = body.size.toLong()) =
        Raw("HTTP/1.1 200 OK\r\n" + (if (cl != null) "Content-Length: $cl\r\n" else "") + "Connection: close\r\n\r\n", body)
    private fun ok(body: String, cl: Long? = null) = ok(body.toByteArray(Charsets.ISO_8859_1), cl ?: body.length.toLong())

    private fun serve(handler: (String) -> Raw, block: (String, CopyOnWriteArrayList<String>) -> Unit) {
        val srv = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val paths = CopyOnWriteArrayList<String>()
        val t = Thread {
            try {
                while (true) {
                    val s = srv.accept()
                    Thread {
                        try {
                            s.soTimeout = 10_000
                            val inp = s.getInputStream(); val head = ByteArrayOutputStream(); var tail = 0
                            while (true) { val b = inp.read(); if (b < 0) break; head.write(b); tail = (tail shl 8) or b; if (tail == 0x0D0A0D0A) break }
                            val path = String(head.toByteArray(), Charsets.ISO_8859_1).substringBefore("\r\n").split(" ")[1]
                            paths.add(path)
                            val r = handler(path)
                            val o = s.getOutputStream()
                            o.write(r.head.toByteArray(Charsets.ISO_8859_1))
                            if (r.stallAfter >= 0) { o.write(r.body, 0, minOf(r.stallAfter, r.body.size)); o.flush(); Thread.sleep(r.stallMs); o.write(r.body, minOf(r.stallAfter, r.body.size), r.body.size - minOf(r.stallAfter, r.body.size)) }
                            else o.write(r.body)
                            o.flush(); s.close()
                        } catch (_: Exception) { try { s.close() } catch (_: Exception) {} }
                    }.also { it.isDaemon = true }.start()
                }
            } catch (_: Exception) { }
        }
        t.isDaemon = true; t.start()
        try { block("http://127.0.0.1:" + srv.localPort + "/f.json", paths) } finally { srv.close() }
    }
    private fun sigOf(r: FilterFetcher.R): String? { assertTrue("the list itself is Ok", r is FilterFetcher.R.Ok); return (r as FilterFetcher.R.Ok).sig }

    @Test fun fetchSig_readsTheSigFromTheListUrlPlusDotSigTrimmed() {
        serve({ p -> if (p == "/f.json") ok("LISTBODY") else ok("  SIG123 \n") }) { url, paths ->
            val r = HttpFilterFetcher().get(url, null) as FilterFetcher.R.Ok
            assertEquals("LISTBODY", r.body); assertEquals("SIG123", r.sig)
            assertTrue(paths.contains("/f.json.sig"))
        }
    }

    @Test fun fetchSig_isNullForAnErrorAnOversizedSigBadUtf8OrACutBodyAndTheListStaysOk() {
        serve({ p -> if (p == "/f.json") ok("L") else Raw("HTTP/1.1 404 Nope\r\nContent-Length: 0\r\nConnection: close\r\n\r\n", ByteArray(0)) }) { url, _ -> assertNull(sigOf(HttpFilterFetcher().get(url, null))) }
        serve({ p -> if (p == "/f.json") ok("L") else ok("A".repeat(4096)) }) { url, _ -> assertEquals("A".repeat(4096), sigOf(HttpFilterFetcher().get(url, null))) }
        serve({ p -> if (p == "/f.json") ok("L") else ok("A".repeat(4097)) }) { url, _ -> assertNull("4097 bytes is over the cap", sigOf(HttpFilterFetcher().get(url, null))) }
        serve({ p -> if (p == "/f.json") ok("L") else ok("A".repeat(4097).toByteArray(), null) }) { url, _ -> assertNull("over the cap with no declared length: the read limit is what shows it", sigOf(HttpFilterFetcher().get(url, null))) }
        serve({ p -> if (p == "/f.json") ok("L") else ok(byteArrayOf(0x41, 0xC3.toByte(), 0x28)) }) { url, _ -> assertNull(sigOf(HttpFilterFetcher().get(url, null))) }
        serve({ p -> if (p == "/f.json") ok("L") else ok("SIGSIG".toByteArray(), 50L) }) { url, _ -> assertNull("a cut sig body", sigOf(HttpFilterFetcher().get(url, null))) }
    }

    @Test fun lengthMatches_aShortBodyIsFailAndAMatchingOrUndeclaredLengthIsOk() {
        serve({ ok("X".repeat(50), 100L) }) { url, _ -> assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(url, null)) }
        serve({ ok("X".repeat(50)) }) { url, _ -> assertTrue(HttpFilterFetcher().get(url, null) is FilterFetcher.R.Ok) }
        serve({ p -> if (p == "/f.json") Raw("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n", "NOCL".toByteArray()) else ok("S") }) { url, _ ->
            val r = HttpFilterFetcher().get(url, null) as FilterFetcher.R.Ok
            assertEquals("NOCL", r.body); assertEquals("S", r.sig)
        }
    }

    @Test fun readBounded_aSlowDripEndsAtTheTotalDeadlineAsFailAndAnOversizeBodyStopsAtTheLimit() {
        serve({ Raw("HTTP/1.1 200 OK\r\nContent-Length: 100\r\nConnection: close\r\n\r\n", ByteArray(100) { 'x'.code.toByte() }, stallAfter = 10, stallMs = 6_000) }) { url, _ ->
            val t0 = System.currentTimeMillis()
            assertSame(FilterFetcher.R.Fail, HttpFilterFetcher(totalTimeoutMs = com.ytfocus.app.Slow.ms(500)).get(url, null))
            assertTrue("cut at the deadline, not after the stall", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(4_000))
        }
        serve({ ok(ByteArray(FilterList.MAX_BYTES + 1) { 'y'.code.toByte() }) }) { url, _ -> assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(url, null)) }
        serve({ ok(ByteArray(FilterList.MAX_BYTES) { 'y'.code.toByte() }) }) { url, _ -> assertTrue(HttpFilterFetcher().get(url, null) is FilterFetcher.R.Ok) }
    }
}
