package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** youtubei JSON: title and channel judged separately (as injection.js does), multi-run titles, missing fields, empty arrays, very deep and very large responses.
 *  A removed card must leave the rest of the structure (siblings, continuation token) exactly as it was. */
class JsonFilterShapeTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* test-reliability4: ProcessStateRulePinTest */
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Before fun up() { JsonFilter.resetEmptyStreak() }
    @After fun down() { JsonFilter.resetEmptyStreak() }

    private fun cfg(vararg kw: String, show: List<String> = emptyList(), hideCh: List<String> = emptyList()) =
        Config(keywords = kw.toList(), showKeywords = show, hideChannels = hideCh, hideShorts = false, hideMixes = false, hidePlaylist = false)

    private fun run(c: Config, json: String): String { FilterConfig.update(c); return JsonFilter.process(json) }

    private fun vid(title: String, channel: String = "Chan") =
        """{"videoRenderer":{"title":{"runs":[{"text":${JSONObject.quote(title)}}]},"ownerText":{"runs":[{"text":${JSONObject.quote(channel)}}]}}}"""
    private fun runsVid(runs: List<String>, channel: String = "Chan") =
        """{"videoRenderer":{"title":{"runs":[${runs.joinToString(",") { """{"text":${JSONObject.quote(it)}}""" }}]},"ownerText":{"runs":[{"text":"$channel"}]}}}"""
    private val token = """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"TOK-1234=="}}}}"""
    private fun count(out: String) = JSONObject(out).getJSONArray("contents").length()

    // ---- title and channel are separate ----
    @Test fun aPhraseNeverSpansTitleAndChannel() {
        val j = """{"contents":[${vid("Learn", "Rust Lab")}]}"""
        assertEquals("'learn rust' is not in the title and not in the channel", 1, count(run(cfg("learn rust"), j)))
        assertEquals(1, count(run(cfg("=learn rust"), j)))
    }

    @Test fun showOnlyPhraseNeedsToBeInOneField() {
        val j = """{"contents":[${vid("Python", "Tutorial Hub")}]}"""
        assertEquals("'python tutorial' is split over title and channel: not a match, so Show-only removes it", 0, count(run(cfg(show = listOf("python tutorial")), j)))
        assertEquals("a single-field match keeps the card", 1, count(run(cfg(show = listOf("python")), j)))
        assertEquals("channel field match keeps the card", 1, count(run(cfg(show = listOf("tutorial hub")), j)))
    }

    @Test fun startsWithMeansStartOfTitleWhateverTheKeyOrder() {
        val a = """{"videoRenderer":{"title":{"runs":[{"text":"Python tips"}]},"ownerText":{"runs":[{"text":"Chan"}]}}}"""
        val b = """{"videoRenderer":{"ownerText":{"runs":[{"text":"Chan"}]},"title":{"runs":[{"text":"Python tips"}]}}}"""
        for (v in listOf(a, b)) assertEquals(v, 0, count(run(cfg("^python"), """{"contents":[$v]}""")))
        val c = """{"videoRenderer":{"ownerText":{"runs":[{"text":"Chan"}]},"title":{"runs":[{"text":"Tips python"}]}}}"""
        assertEquals(1, count(run(cfg("^python"), """{"contents":[$c]}""")))
    }

    @Test fun exclusionIsTriedPerField() {
        val j = """{"contents":[${vid("Game night", "NBA Fan")}]}"""
        assertEquals("nba is in the channel, game in the title: the title alone matches 'game !nba'", 0, count(run(cfg("game !nba"), j)))
    }

    @Test fun hideChannelMatchesChannelOnly() {
        val j = """{"contents":[${vid("Chan Lab tour", "Other")},${vid("Hello", "Chan Lab")}]}"""
        val out = run(cfg(hideCh = listOf("Chan Lab")), j)
        assertEquals(1, count(out)); assertTrue(out.contains("Chan Lab tour"))
    }

    // ---- runs ----
    @Test fun runsOfOneTitleAreJoinedWithoutASeparator() {
        assertEquals("Py + thon is shown as Python", 0, count(run(cfg("python"), """{"contents":[${runsVid(listOf("Py", "thon"))}]}""")))
        assertEquals(0, count(run(cfg("=python"), """{"contents":[${runsVid(listOf("Learn ", "Python", " now"))}]}""")))
        assertEquals(0, count(run(cfg("=python"), """{"contents":[${runsVid(listOf("🔥 ", "Python", " 🔥"))}]}""")))
        assertEquals("a space inside the run text is a word break", 1, count(run(cfg("=python"), """{"contents":[${runsVid(listOf("Py ", "thon"))}]}""")))
        assertEquals("hashtag run", 0, count(run(cfg("#shorts"), """{"contents":[${runsVid(listOf("Fun clip ", "#shorts"))}]}""")))
    }

    @Test fun manyRunsStillMatchAndDontThrow() {
        val runs = (0 until 400).map { "w$it " } + "nhac"
        assertEquals(0, count(run(cfg("=nhac"), """{"contents":[${runsVid(runs)}]}""")))
    }

    // ---- missing fields / empty arrays ----
    @Test fun missingOrEmptyTitleFieldsNeverBlockOrThrow() {
        val shapes = listOf(
            """{"videoRenderer":{}}""",
            """{"videoRenderer":{"title":null}}""",
            """{"videoRenderer":{"title":{}}}""",
            """{"videoRenderer":{"title":{"runs":[]}}}""",
            """{"videoRenderer":{"title":{"runs":[{}]}}}""",
            """{"videoRenderer":{"title":{"runs":[null]}}}""",
            """{"videoRenderer":{"title":{"runs":[{"text":null}]}}}""",
            """{"videoRenderer":{"title":{"runs":[{"text":5}]},"ownerText":{"runs":"x"}}}""",
            """{"videoRenderer":{"title":"plain string"}}""",
            """{"videoRenderer":null}""",
            """{"videoRenderer":[]}"""
        )
        for (s in shapes) {
            val j = """{"contents":[$s,${vid("Nhạc hay")},$token]}"""
            val out = run(cfg("nhac"), j)
            val arr = JSONObject(out).getJSONArray("contents")
            assertEquals(s, 2, arr.length())          // the odd shape stays, the nhac video goes, the token stays
            assertTrue(s, out.contains("TOK-1234=="))
        }
    }

    @Test fun showOnlyKeepsCardsWithNoTitleAtAll() {
        val j = """{"contents":[{"videoRenderer":{}},${vid("Nấu ăn")},${vid("Python")}]}"""
        val out = run(cfg(show = listOf("python")), j)
        assertEquals("an empty card has nothing to judge; the cooking card goes, the python card stays", 2, count(out))
    }

    @Test fun emptyArraysAndEmptyObjectsComeBackUntouched() {
        for (j in listOf("""{"contents":[]}""", """{}""", """[]""", """{"a":[[],{},[[]]]}""")) assertEquals(j, j, run(cfg("nhac"), j))
    }

    @Test fun emptiedSectionIsDroppedButNotAnEmptySectionThatWasAlreadyThere() {
        val pre = """{"itemSectionRenderer":{"contents":[]}}"""
        val shell = """{"itemSectionRenderer":{"contents":[${vid("Nhạc")}]}}"""
        val out = run(cfg("nhac"), """{"contents":[$pre,$shell,${vid("Python")}]}""")
        val arr = JSONObject(out).getJSONArray("contents")
        assertEquals("pre-existing empty section stays; the section the filter emptied goes", 2, arr.length())
    }

    // ---- continuation token ----
    @Test fun continuationTokenSurvivesWhenCardsAreRemoved() {
        val j = """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[${vid("Nhạc 1")},${vid("Python")},${vid("Nhạc 2")},$token]}}]}"""
        val out = run(cfg("nhac"), j)
        val items = JSONObject(out).getJSONArray("onResponseReceivedCommands").getJSONObject(0)
            .getJSONObject("appendContinuationItemsAction").getJSONArray("continuationItems")
        assertEquals(2, items.length())
        assertTrue(items.getJSONObject(0).has("videoRenderer"))
        assertEquals("TOK-1234==", items.getJSONObject(1).getJSONObject("continuationItemRenderer").getJSONObject("continuationEndpoint")
            .getJSONObject("continuationCommand").getString("token"))
        assertTrue(out.contains("Python")); assertFalse(out.contains("Nhạc"))
    }

    @Test fun anAllRemovedPageKeepsItsTokenUntilTheDeadSearchStreakRuns() {
        val page = """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[${vid("Nhạc 1")},$token]}}]}"""
        for (i in 1..JsonFilter.EMPTY_STREAK_MAX) assertTrue("page $i keeps the token", run(cfg("nhac"), page).contains("TOK-1234=="))
        assertFalse("after the streak the page ends", run(cfg("nhac"), page).contains("TOK-1234=="))
    }

    @Test fun aPageWithNothingToRemoveIsReturnedByteForByte() {
        val j = """{ "contents" : [ ${vid("Python")} , $token ], "x" : "é \u00e9 \/" }"""
        assertSame(j, run(cfg("nhac"), j))
    }

    // ---- depth ----
    private fun nested(depth: Int, inner: String): String {
        val sb = StringBuilder(); repeat(depth) { sb.append("""{"w":""") }
        sb.append(inner); repeat(depth) { sb.append('}') }
        return sb.toString()
    }

    @Test fun aTreeOverTheWalkDepthIsReturnedUntouched_pin() {
        val payload = """{"contents":[${vid("Nhạc deep")},${vid("Python deep")},$token]}"""
        val j = nested(JsonFilter.MAX_WALK_DEPTH, payload)
        assertSame(j, run(cfg("nhac"), j))
    }

    @Test fun deeperThanTheCardTextLimitStillFilters() {
        val payload = """{"contents":[${vid("Nhạc deep")},${vid("Python deep")},$token]}"""
        /* the card sits about 6 levels below the payload root, and the walk stops at MAX_WALK_DEPTH (200) in total: 200 wrappers + the card is over it by design */
        for (d in listOf(17, 40, 180)) {
            val out = run(cfg("nhac"), nested(d, payload))
            assertTrue("depth $d: blocked card removed", !out.contains("Nhạc deep"))
            assertTrue("depth $d: sibling kept", out.contains("Python deep"))
            assertTrue("depth $d: token kept", out.contains("TOK-1234=="))
        }
    }

    @Test fun absurdNestingIsReturnedWholeOrFilteredNeverThrown() {
        val deep = nested(50_000, """{"contents":[${vid("Nhạc")}]}""")
        val out = run(cfg("nhac"), deep)
        assertTrue(out.isNotEmpty())
        assertTrue("either the input untouched or valid filtered JSON", out == deep || out.contains("\"w\""))
    }

    @Test fun cardTextDeeperThanTheLimitDoesNotBlockAndDoesNotThrow() {
        val title = nested(30, """{"runs":[{"text":"nhac"}]}""")
        val j = """{"contents":[{"videoRenderer":{"title":$title}}]}"""
        assertEquals(1, count(run(cfg("nhac"), j)))
    }

    // ---- size ----
    @Test fun fiveMegabyteGzippedResponse() {
        val sb = StringBuilder(6_000_000)
        sb.append("""{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[""")
        val n = 30_000
        for (i in 0 until n) sb.append(vid(if (i % 2 == 0) "Nhạc số $i, mô tả dài một chút để có kích thước thật" else "Python bài $i, mô tả dài một chút để có kích thước thật", "Kênh $i")).append(',')
        sb.append(token).append("]}}]}")
        val raw = sb.toString().toByteArray(Charsets.UTF_8)
        assertTrue("fixture is about 5 MB (was ${raw.size})", raw.size in 4_800_000..8_000_000)
        val gz = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(raw) } }.toByteArray()
        val text = GZIPInputStream(ByteArrayInputStream(gz)).use { String(it.readBytes(), Charsets.UTF_8) }
        assertEquals(raw.size, text.toByteArray(Charsets.UTF_8).size)
        val t0 = System.nanoTime()
        val out = run(cfg("nhac"), text)
        val ms = (System.nanoTime() - t0) / 1_000_000
        val items = JSONObject(out).getJSONArray("onResponseReceivedCommands").getJSONObject(0)
            .getJSONObject("appendContinuationItemsAction").getJSONArray("continuationItems")
        assertEquals(n / 2 + 1, items.length())
        assertTrue(items.getJSONObject(items.length() - 1).has("continuationItemRenderer"))
        assertTrue(out.contains("TOK-1234=="))
        assertFalse(out.contains("Nhạc số"))
        assertTrue("5 MB filter took $ms ms", ms < com.ytfocus.app.Slow.ms(20_000))
    }
}
