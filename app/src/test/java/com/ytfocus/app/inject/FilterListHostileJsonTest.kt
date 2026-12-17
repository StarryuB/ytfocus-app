package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * lane/fuzz-filterlist. Hostile JSON for FilterList.parse, FilterStore.loadList, FilterUpdater.update and Topics.fromJson. SYNTHETIC input.
 * Written, NOT compiled, NOT run (gradle paused). Expected values are DERIVED BY READING FilterList.kt / Topics.kt / org.json, not observed.
 * Goal: never throw, reject, and keep the old list. Tests marked (pin) record today's behaviour that is not a hostile-input defect.
 * RED by reading: NUL / other control characters and lone surrogates inside css, selectors, preset ids and keywords are accepted today.
 */
class FilterListHostileJsonTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText().trim() }
    private fun obj() = JSONObject(base)
    private fun withTop(f: (JSONObject) -> Unit) = obj().also(f).toString()
    private fun nest(n: Int) = "[".repeat(n) + "]".repeat(n)
    /** The shipped list with one more top-level key whose raw JSON value is [raw] (unknown top-level keys are ignored by parse). */
    private fun injectTop(key: String, raw: String): String { assertTrue(base.startsWith("{")); return "{\"$key\":$raw," + base.substring(1) }
    private fun timed(label: String, limitMs: Long, f: () -> Unit) {
        val t0 = System.nanoTime(); f(); val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("$label took $ms ms", ms < com.ytfocus.app.Slow.ms(limitMs))
    }
    private val shipped: FilterList by lazy { FilterList.parse(base)!! }

    // ---------------- truncated
    @Test fun everyTruncatedPrefixIsRejectedWithoutThrowing() {
        val step = maxOf(1, base.length / 97)
        val cuts = (0 until base.length step step).toList() + listOf(base.length - 1, base.length - 2)
        val bad = cuts.filter { FilterList.parse(base.substring(0, it)) != null }
        assertTrue("accepted truncated prefixes at lengths $bad of ${base.length}", bad.isEmpty())
    }
    @Test fun truncationInsideAUnicodeEscapeOrSurrogatePairIsRejected() {
        val t = withTop { it.put("css", it.getString("css") + " /* \uD83D\uDE00 */") }
        val i = t.indexOf("\uD83D")
        if (i > 0) { assertNull(FilterList.parse(t.substring(0, i + 1))); assertNull(FilterList.parse(t.substring(0, i))) }
        assertNull(FilterList.parse(base.substring(0, base.length / 2) + "\\u00"))
    }
    @Test fun trailingGarbageDoesNotThrow() { FilterList.parse(base + "}}"); FilterList.parse(base + "\u0000"); FilterList.parse(base + "{") }

    // ---------------- BOM
    @Test fun oneLeadingBomIsAccepted_pin() { assertEquals(shipped, FilterList.parse("\uFEFF" + base)) }
    @Test fun twoBomsOrABomInsideAreRejected() {
        assertNull(FilterList.parse("\uFEFF\uFEFF" + base)); assertNull(FilterList.parse("{\uFEFF" + base.substring(1)))
        assertNull(FilterList.parse("\uFEFF"))
    }
    @Test fun replacementCharacterIsRejected() = assertNull(FilterList.parse(withTop { it.put("css", it.getString("css") + " /* \uFFFD */") }))

    // ---------------- huge numbers
    @Test fun hugeOrOddVersionAndSchemaNumbersAreRejected() {
        for (v in listOf("99999999999999999999", "1e999", "1E400", "2147483648", "-1", "0", "1.0", "1000001", "\"2\"", "null", "true", "[]", "-0", "0x10", "1e0")) {
            val t = base.replace(Regex("\"version\"\\s*:\\s*[^,}]+"), "\"version\":$v")
            assertNotEquals("version regex must hit", base, t)
            if (v != "1e0") assertNull("version=$v", FilterList.parse(t)) else FilterList.parse(t)
        }
        for (v in listOf("99999999999999999999", "1e999", "1.0", "2", "0", "\"1\"", "null")) {
            val t = base.replace(Regex("\"schema\"\\s*:\\s*[^,}]+"), "\"schema\":$v")
            assertNotEquals("schema regex must hit", base, t)
            assertNull("schema=$v", FilterList.parse(t))
        }
    }
    @Test fun twentyThousandDigitIntegerIsRejectedInBoundedTime() = timed("20000-digit version", 2_000) {
        assertNull(FilterList.parse(base.replace(Regex("\"version\"\\s*:\\s*[^,}]+"), "\"version\":" + "9".repeat(20_000))))
    }
    @Test fun hugeNumbersInIgnoredKeysNeverThrowNorLeak() {
        for (v in listOf("1e999", "-1e999", "99999999999999999999999", "1e-99999", "0.0000000000000000000000000000001", "123456789012345678901234567890.5")) {
            val l = FilterList.parse(injectTop("x", v))
            if (l != null) { assertFalse(l.selectorsJson.contains("\"x\"")); assertEquals(shipped.version, l.version) }
        }
    }
    @Test fun numbersWhereStringsAreExpectedAreRejected() {
        assertNull(FilterList.parse(withTop { it.put("css", "@@HUGE@@") }.replace("\"@@HUGE@@\"", "1e999")))
        assertNull(FilterList.parse(withTop { it.getJSONObject("selectors").getJSONArray("title").put(7) }))
        assertNull(FilterList.parse(withTop { it.put("presets", JSONArray().put(JSONObject().put("id", 99999999999L).put("keywords", JSONArray()))) }))
        assertNull(FilterList.parse(withTop { it.put("presets", JSONArray().put(JSONObject().put("id", "a").put("keywords", JSONArray().put("@@HUGE@@")))) }.replace("\"@@HUGE@@\"", "1e999")))
    }

    // ---------------- deep nesting
    @Test fun nestingTenThousandDeepIsRejectedInBoundedTime() = timed("10000-deep nesting", 3_000) {
        assertNull(FilterList.parse(nest(10_000)))
        assertNull(FilterList.parse(injectTop("deep", nest(10_000))))
        assertNull(FilterList.parse(injectTop("deep", "{\"a\":".repeat(10_000) + "1" + "}".repeat(10_000))))
        val deepInContainers = base.replaceFirst(Regex("\"containers\"\\s*:\\s*\\["), "\"containers\":[" + nest(10_000) + ","); assertNotEquals("the replace must hit (filters.json is pretty printed)", base, deepInContainers)
        assertNull(FilterList.parse(deepInContainers))
        assertNull(FilterList.parse("{\"version\":2,\"css\":" + "[".repeat(100_000)))   // unterminated and deep
    }
    @Test fun depthLimitIsExactlySixteen_pin() {
        assertNotNull("depth 16", FilterList.parse(injectTop("deep", nest(15))))
        assertNull("depth 17", FilterList.parse(injectTop("deep", nest(16))))
    }
    @Test fun bracketsInsideStringsDoNotCountAsDepth() {
        assertNotNull(FilterList.parse(withTop { it.put("note", "[".repeat(100) + "{".repeat(100)) }))
        assertNotNull(FilterList.parse(withTop { it.put("note", "\\\"" + "[".repeat(100)) }))
    }

    // ---------------- duplicate keys
    @Test fun duplicateKeysNeverThrow() {
        /* Maven org.json (unit tests) throws on a duplicate key, Android's org.json keeps the last: both must end as reject or a sane list */
        val ver = shipped.version
        for ((k, raw) in listOf("version" to (ver + 5).toString(), "version" to "1", "schema" to "2", "css" to "\"x{}\"", "selectors" to "{}", "presets" to "[]")) {
            val t = base.trimEnd().removeSuffix("}") + ",\"$k\":$raw}"
            val l = FilterList.parse(t)
            if (l != null) assertTrue("k=$k version ${l.version}", l.version == ver || l.version == ver + 5)
        }
        val dupId = withTop { it.put("presets", JSONArray().put(JSONObject().put("id", "a").put("keywords", JSONArray().put("x"))).put(JSONObject().put("id", "a").put("keywords", JSONArray().put("y")))) }
        assertNull("duplicate preset id", FilterList.parse(dupId))
    }

    // ---------------- NUL, control characters, lone surrogates (RED by reading)
    private fun mutate(f: (JSONObject, String) -> Unit, bad: String) = withTop { f(it, bad) }
    private val badStrings = listOf("\u0000", "\u0001", "\u001F", "\u0008", "\u000B", "\u000C", "\uD800", "\uDC00", "\uDBFF", "\uD83D", "\uDE00\uD83D")
    @Test fun badCharactersInCssAreRejected() {
        val bad = badStrings.filter { FilterList.parse(mutate({ o, s -> o.put("css", o.getString("css") + " /*a${s}b*/") }, it)) != null }
        assertTrue("css accepted with ${bad.map { it.map { c -> "U+%04X".format(c.code) } }}", bad.isEmpty())
    }
    @Test fun badCharactersInSelectorsAreRejected() {
        val bad = badStrings.filter { FilterList.parse(mutate({ o, s -> o.getJSONObject("selectors").getJSONArray("title").put("a${s}b") }, it)) != null }
        assertTrue("selector accepted with ${bad.map { it.map { c -> "U+%04X".format(c.code) } }}", bad.isEmpty())
    }
    @Test fun badCharactersInPresetIdsAndKeywordsAreRejected() {
        val badId = badStrings.filter { FilterList.parse(mutate({ o, s -> o.put("presets", JSONArray().put(JSONObject().put("id", "x${s}y").put("keywords", JSONArray().put("k")))) }, it)) != null }
        val badKw = badStrings.filter { FilterList.parse(mutate({ o, s -> o.put("presets", JSONArray().put(JSONObject().put("id", "x").put("keywords", JSONArray().put("k${s}k")))) }, it)) != null }
        assertTrue("id accepted: ${badId.size}, keyword accepted: ${badKw.size} of ${badStrings.size}", badId.isEmpty() && badKw.isEmpty())
    }
    @Test fun validSurrogatePairsTabsAndNewlinesInCssAndKeywordsStillWork_regression() {
        assertNotNull(FilterList.parse(withTop { it.put("css", it.getString("css") + "\n\t/* \uD83D\uDE00 \u00E9 */\r\n") }))
        val l = FilterList.parse(withTop { it.put("presets", JSONArray().put(JSONObject().put("id", "emoji").put("keywords", JSONArray().put("\uD83D\uDE00 game").put("ti\u1EBFng vi\u1EC7t")))) })
        assertEquals(listOf("\uD83D\uDE00 game", "ti\u1EBFng vi\u1EC7t"), l!!.presets.single().keywords)
    }
    @Test fun rawNulInsideAJsonStringIsRejected() {
        val withNul = base.replaceFirst(Regex("\"title\"\\s*:\\s*\\["), "\"title\":[\"a\u0000b\","); assertNotEquals("the replace must hit (filters.json is pretty printed)", base, withNul)
        assertNull(FilterList.parse(withNul))
    }

    // ---------------- reject keeps the old list (FilterUpdater + FilterStore)
    private class Fake(val body: String) : FilterFetcher { var calls = 0; override fun get(url: String, etag: String?): FilterFetcher.R { calls++; return FilterFetcher.R.Ok(body, null, "sig") } }
    @Test fun everyHostileBodyIsRejectedAndTheCachedListStaysByteForByte() {
        val v = shipped.version
        fun newer(f: (JSONObject) -> Unit): String = obj().also { it.put("version", v + 1); f(it) }.toString()
        /* Who is at fault is FilterList.shapeOf's call: a body that is not JSON at all (a cut transfer, an empty 200, a nesting
           bomb) is the network answering and ends OFFLINE; a JSON body of any shape is a list attempt and ends REJECTED, whether it
           is an object that breaks the field rules or a null / array / string that is not a list. Either way nothing is applied and
           the cached pair stays byte for byte. */
        val hostile = listOf(
            Triple("truncated", newer { }.let { it.substring(0, it.length * 6 / 10) }, FilterUpdater.Outcome.OFFLINE),
            Triple("double BOM", "\uFEFF\uFEFF" + newer { }, FilterUpdater.Outcome.REJECTED),
            Triple("NUL css", newer { it.put("css", it.getString("css") + "/*\u0000*/") }, FilterUpdater.Outcome.REJECTED),
            Triple("lone surrogate keyword", newer { it.put("presets", JSONArray().put(JSONObject().put("id", "p").put("keywords", JSONArray().put("a\uD800")))) }, FilterUpdater.Outcome.REJECTED),
            Triple("deep", injectTop("deep", nest(10_000)).replace("\"version\":$v", "\"version\":${v + 1}"), FilterUpdater.Outcome.OFFLINE),
            Triple("huge version", base.replace(Regex("\"version\"\\s*:\\s*[^,}]+"), "\"version\":99999999999999999999"), FilterUpdater.Outcome.REJECTED),
            Triple("json null", "null", FilterUpdater.Outcome.REJECTED), Triple("empty", "", FilterUpdater.Outcome.OFFLINE),
            Triple("array", "[]", FilterUpdater.Outcome.REJECTED), Triple("string", "\"x\"", FilterUpdater.Outcome.REJECTED)
        )
        for ((name, body, want) in hostile) {
            val dir = tmp.newFolder()
            val store = FilterStore(dir) { _, _ -> true }
            store.save(base, "\"e1\"", "sig")
            val before = File(dir, "filters.json").readBytes()
            val fetcher = Fake(body); var got: FilterList? = null
            val out = FilterUpdater.update(shipped, store, fetcher, 1_000_000_000_000L, true, listOf("u1")) { got = it }
            assertEquals("$name outcome", want, out)
            assertNull("$name onNew", got)
            assertArrayEquals("$name cache bytes", before, File(dir, "filters.json").readBytes())
            assertEquals("$name cached list", shipped, store.loadList())
        }
    }
    @Test fun aCorruptCacheFileIsIgnoredNotFatal() {
        val bodies = mapOf("truncated" to base.substring(0, base.length / 2).toByteArray(), "invalid utf8" to base.toByteArray() + byteArrayOf(0xC3.toByte()),
            "nul" to ByteArray(4096), "deep" to nest(10_000).toByteArray(), "empty" to ByteArray(0), "double BOM" to ("\uFEFF\uFEFF" + base).toByteArray())
        for ((name, b) in bodies) {
            val dir = tmp.newFolder(); File(dir, "filters.json").writeBytes(b); File(dir, "filters.sig").writeText("sig")
            assertNull(name, FilterStore(dir) { _, _ -> true }.loadList())
        }
    }

    // ---------------- Topics.fromJson (stored topics)
    @Test fun topicsFromJsonSurvivesHostileInput() {
        val good = Topics.toJson(listOf(Topic("a", true, true, listOf("k"), listOf("c"), "p")))
        val inputs = listOf(nest(10_000), "{\"a\":".repeat(10_000), good.substring(0, good.length - 3), good.substring(0, 10),
            "[{\"name\":1e999,\"show\":1e999,\"keywords\":[1e999,99999999999999999999,null,[],{}]}]",
            "[{\"name\":\"a\",\"name\":\"b\"}]", "[{\"name\":\"a\\u0000b\",\"keywords\":[\"x\\u0000\",\"\\ud800\"]}]",
            "[{\"name\":\"\uD800\"}]", "\u0000", "[\u0000]", "[{\"keywords\":" + nest(10_000) + "}]", "[" + "{},".repeat(200_000) + "{}]")
        for (s in inputs) { timed("topics input of ${s.length} chars", 5_000) { val l = Topics.fromJson(s); assertTrue(l.size <= Topics.MAX_TOPICS); Topics.toJson(l) } }
    }
    @Test fun topicsDeepOrTruncatedGivesEmptyAndAGoodListRoundTrips() {
        assertTrue(Topics.fromJson(nest(10_000)).isEmpty()); assertTrue(Topics.fromJson("[{\"name\":\"a\"").isEmpty())
        val l = listOf(Topic("n", false, true, listOf("k"), listOf("c"), "p"))
        assertEquals(l, Topics.fromJson(Topics.toJson(l)))
    }
    @Test fun topicsHugeNumbersBecomeEmptyStringsAndFalseOrDefault() {
        val l = Topics.fromJson("[{\"name\":1e999,\"preset\":99999999999999999999,\"show\":1e999,\"enabled\":null,\"keywords\":[1e999,\"ok\"]}]").single()
        assertEquals("", l.name); assertEquals("", l.preset); assertEquals(listOf("ok"), l.keywords)
    }
}
