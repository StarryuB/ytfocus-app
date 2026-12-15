package com.ytfocus.app.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/* The exported file is the one artefact that leaves the phone, so it is pinned from both sides: the fields a bug report needs are
   in it, and the shapes that must never be in it (a link, an e-mail address, an IP, a long opaque token, a title) are not. */
class DiagLogTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val t0 = 1_800_000_000_000L
    private val env = DiagLog.Env("1.48", 58, "en", 34, running = true, evidencePages = 7, evidenceJson = 41, evidenceSkipped = 0)

    private fun snap(block: DiagBlock? = DiagBlock("asmr", DiagPage.SEARCH, t0 + 60_000)) = DiagStats.Snapshot(
        pages = 7, hidden = 128, hiddenKeyword = 96, hiddenToggle = 32,
        current = DiagStats.PageStat(DiagPage.SEARCH, 12, 9, 3, 40, 6, 5, 14),
        sweeps = 214, lastMs = 6, avgMs = 5, maxMs = 14, block = block,
        recent = listOf(DiagStats.PageStat(DiagPage.HOME, 4, 4, 0, 10, 4, 4, 9), DiagStats.PageStat(DiagPage.FEED, 0, 0, 0, 3, 2, 2, 5)),
        startedAt = t0, updatedAt = t0 + 72_000)

    private fun text(s: DiagStats.Snapshot = snap(), at: Long = t0 + 72_000) = DiagLog.text(s, env, at, zone)

    @Test fun theFileCarriesWhatABugReportNeeds() {
        val t = text()
        for (want in listOf(
            "YTFocus diagnostics", "app 1.48 (58)", "lang en", "android 34", "filter running",
            "pages filtered 7", "cards hidden 128 (keyword 96, rules 32)",
            "current page search, 12 hidden", "recent pages home 4, feed 0",
            "scans 214, last 6 ms, average 5 ms, max 14 ms",
            "last blocked \"" + DiagLog.fingerprint("asmr") + "\" on search, 12 s ago",
            "evidence 7 pages injected, 41 JSON answers filtered, 0 skipped"))
            assertTrue("missing: $want\n$t", t.contains(want))
    }

    @Test fun aStoppedFilterAndAnEmptyRunReadHonestly() {
        val t = DiagLog.text(DiagStats.Snapshot(), env.copy(running = false), t0, zone)
        assertTrue(t.contains("filter stopped"))
        assertTrue(t.contains("session no sample yet"))
        assertTrue(t.contains("last blocked none yet"))
        assertTrue(t.contains("pages filtered 0"))
    }

    /** Nothing that identifies what the user watched may appear: no scheme, no host, no address, no video id, no e-mail. */
    @Test fun theFileHasNoLinkAddressIdOrAccountData() {
        val t = text(snap(block = DiagBlock("asmr", DiagPage.SEARCH, t0 + 60_000)))
        for (bad in listOf("http", "://", "www.", "@", ".com", ".vn", "youtu", "watch?v", "dQw4w9WgXcQ"))
            assertFalse("file holds $bad:\n$t", t.contains(bad))
        assertFalse(Regex("""\b\d{1,3}(\.\d{1,3}){3}\b""").containsMatchIn(t))
        /* the header carries no device name, no phone number, no account: only the app version, the language and the API level */
        val head = t.lineSequence().take(3).joinToString("\n")
        assertFalse(head.contains("StarryuB") || head.contains("+84") || head.contains("florrkha"))
    }

    @Test fun aKeywordThatLooksLikeALinkOrAnAddressIsMasked() {
        assertEquals("<masked>", DiagLog.maskKeyword("https://youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("<masked>", DiagLog.maskKeyword("www.example.com"))
        assertEquals("<masked>", DiagLog.maskKeyword("someone@example.com"))
        assertEquals("<masked>", DiagLog.maskKeyword("192.168.1.7"))
        assertEquals("<masked>", DiagLog.maskKeyword("x".repeat(DiagLog.MAX_KEYWORD + 1)))
        assertEquals("<empty>", DiagLog.maskKeyword("   "))
        /* maskKeyword is what the screen shows the user about their own rule; the exported file never uses it, it fingerprints */
        assertEquals("asmr", DiagLog.maskKeyword("asmr"))
        assertEquals("chửi nhau", DiagLog.maskKeyword(" chửi nhau "))
        assertEquals("=game", DiagLog.maskKeyword("=game"))
    }

    /** The file carries a fingerprint, never the word: five shapes, and the raw rule must not appear anywhere in the text. */
    @Test fun theFileNeverCarriesTheKeywordItself() {
        for (k in listOf("zq", "chửi nhau", "zq2", "z".repeat(30), "https://youtube.com/watch?v=dQw4w9WgXcQ")) {
            val t = text(snap(block = DiagBlock(k, DiagPage.SEARCH, t0 + 60_000)))
            assertFalse("file holds the keyword $k:\n$t", t.contains(k))
        }
        /* the fingerprint is stable, keeps no letter for a one-letter rule, and still tells two rules apart */
        assertEquals(DiagLog.fingerprint("asmr"), DiagLog.fingerprint("asmr"))
        assertTrue(DiagLog.fingerprint("q").startsWith("\u2026(1) "))
        assertTrue(DiagLog.fingerprint("asmr").startsWith("a\u2026(4) "))
        assertNotEquals(DiagLog.fingerprint("zq"), DiagLog.fingerprint("zq2"))
        assertEquals("<masked>", DiagLog.fingerprint("https://youtube.com/watch?v=dQw4w9WgXcQ"))
        /* a Vietnamese rule counts characters, not bytes */
        assertTrue(DiagLog.fingerprint("chửi").startsWith("c\u2026(4) "))
    }

    @Test fun aMaskedKeywordNeverReachesTheFile() {
        val t = text(snap(block = DiagBlock("https://youtu.be/dQw4w9WgXcQ", DiagPage.WATCH, t0 + 60_000)))
        assertTrue(t.contains("<masked>"))
        assertFalse(t.contains("youtu.be"))
        assertFalse(t.contains("dQw4w9WgXcQ"))
    }

    @Test fun aQuoteInAKeywordCannotBreakTheLine() {
        val t = text(snap(block = DiagBlock("a\"b\nc", DiagPage.HOME, t0 + 60_000)))
        val line = t.lineSequence().first { it.startsWith("last blocked") }
        assertTrue(line, line.endsWith("on home, 12 s ago"))
        assertFalse(line, line.contains("\"a\"b"))
    }

    @Test fun theFileStaysSmallAndTheNameCarriesNoPersonalData() {
        val t = text()
        assertTrue("${t.toByteArray().size} bytes", t.toByteArray().size <= DiagLog.MAX_BYTES)
        val name = DiagLog.fileName(t0, zone)
        assertTrue(name, Regex("""^YTFocus-diag-\d{8}-\d{6}\.txt$""").matches(name))
        /* 2026-12-15 09:00 in +07:00 */
        assertEquals("YTFocus-diag-20261215-090000.txt", DiagLog.fileName(1_797_300_000_000L, zone))
    }

    @Test fun durationsAndAgesReadAsAWesternReportWouldSayThem() {
        assertEquals("38 s", DiagLog.duration(38_400))
        assertEquals("4 min 12 s", DiagLog.duration(252_000))
        assertEquals("0 s", DiagLog.duration(-5))
        assertEquals("just now", DiagLog.ago(400))
        assertEquals("12 s ago", DiagLog.ago(12_400))
        assertEquals("3 min ago", DiagLog.ago(190_000))
        assertEquals("2 h ago", DiagLog.ago(7_500_000))
    }
}
