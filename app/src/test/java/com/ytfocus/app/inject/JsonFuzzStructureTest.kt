package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * lane json-fuzz-structure. NOT COMPILED, NOT RUN (gradle gate). RED-first is not possible without a run: these are new invariants, a failure is a finding.
 * 121 cases from tests/dom-regression/corpus-fuzz-gen.mjs (plain JS oracle, seeded): (1) depth boundary, max visited depth 197..203 for 3 wrapper styles (the walk
 * visits scalar object values but not scalar array elements; > 200 must come back byte-identical with filtered=false), (2) 12 hand-made oddities (empty arrays/objects, null
 * values, cards of odd shape, section cascade, unicode, odd numbers), (3) text cases (1e999, duplicate keys, bad JSON, empty text, whitespace), (4) 80 seeded random trees.
 * Invariants: process never throws; a too-deep or unparsable text comes back unchanged; otherwise the output is valid JSON whose key/string fingerprint equals the oracle's
 * document with ONLY the matching cards (and sections emptied by that removal) deleted, so nothing else changes. Duplicate keys: org.json (JSON-java in unit tests) throws on them,
 * Android keeps the last one (read from AOSP source, see docs/KNOWN_LIMITS.md); the 2 "either" cases check the behaviour of whichever org.json is on the classpath.
 * The oracle's emptied-section cascade and "scalar object values are visited" depth rule are transcribed from reading JsonFilter.walk, not independent.
 */
class JsonFuzzStructureTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val vec = JSONObject(GZIPInputStream(File("../tests/fixtures/json-fuzz-vectors.json.gz").inputStream()).readBytes().toString(Charsets.UTF_8))
    private fun fp(doc: Any?): Triple<Int, Int, Long> {
        val items = ArrayList<String>(); var other = 0
        fun w(n: Any?) {
            when (n) {
                is JSONArray -> for (i in 0 until n.length()) w(n.opt(i))
                is JSONObject -> for (k in n.keys()) { items.add("k:$k"); w(n.opt(k)) }
                is String -> items.add("s:$n")
                else -> other++
            }
        }
        w(doc); items.sort()
        var h = 0x811c9dc5L
        for (s in items) { for (ch in s) { h = h xor ch.code.toLong(); h = (h * 16777619L) and 0xffffffffL }; h = (h * 16777619L) and 0xffffffffL }
        return Triple(items.size, other, h)
    }
    private fun fpOf(o: JSONObject) = Triple(o.getInt("n"), o.getInt("other"), o.getLong("h"))
    /** which org.json is on the classpath: the unit tests run org.json:json 20240303 (throws on a duplicate key), a device runs Android libcore (last key wins). docs/KNOWN_LIMITS.md "Duplicate keys". */
    private val dupKeyThrows: Boolean = try { JSONObject("{\"a\":1,\"a\":2}"); false } catch (e: org.json.JSONException) { true }
    private fun parse(t: String): Any? = org.json.JSONTokener(t).nextValue()

    @Test fun everyStructureCaseKeepsAllButTheMatchingCards() {
        val cs = vec.getJSONArray("cases"); val groups = HashMap<String, Int>()
        for (i in 0 until cs.length()) {
            val c = cs.getJSONObject(i); val name = c.getString("name"); val text = c.getString("text"); val expect = c.getString("expect")
            FilterConfig.update(Config(keywords = listOf(c.getString("keyword")), hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false))
            val r = try { JsonFilter.processChecked(text) } catch (t: Throwable) { fail("$name: processChecked threw $t"); return }
            when (expect) {
                "untouched" -> { assertEquals("$name must come back unchanged", text, r.text); assertFalse("$name: not a filtered JSON", r.filtered) }
                "filtered" -> {
                    assertTrue("$name: the filter must run", r.filtered)
                    val out = try { parse(r.text) } catch (e: Exception) { fail("$name: output is not valid JSON: ${e.message}"); return }
                    assertEquals("$name: only the matching cards may change", fpOf(c.getJSONObject("expectedFp")), fp(out))
                }
                else -> if (dupKeyThrows) {
                    /* JSON-java 20240303 (JSONObject(JSONTokener): "Duplicate key") */
                    assertEquals("$name: JSON-java refuses a duplicate key, the text must come back unchanged", text, r.text); assertFalse(r.filtered)
                } else {
                    /* Android libcore JSONTokener.readObject: result.put(name, value) clobbers, the last value wins and keeps the first position */
                    /* the filter runs on the last-wins document; a case may or may not remove a card, so accept untouched text (nothing removed) or the last-wins fingerprint */
                    if (r.text != text) assertEquals("$name: filtered like the last-wins document", fpOf(c.getJSONObject("expectedFp")), fp(parse(r.text)))
                }
            }
            groups[c.getString("group")] = (groups[c.getString("group")] ?: 0) + 1
        }
        assertEquals(4, groups.size)
    }

    /** the 200-level limit exactly: 200 filters, 201 does not; both count correctly in depthSkips */
    @Test fun depthLimitIsExactlyTwoHundredVisitedLevels() {
        val cs = vec.getJSONArray("cases"); var deep = 0
        for (i in 0 until cs.length()) { val c = cs.getJSONObject(i); if (c.getString("group") == "depth" && c.getString("expect") == "untouched") deep++ }
        FilterConfig.update(Config(keywords = listOf("alpha"), hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false))
        val before = JsonFilter.depthSkips()
        for (i in 0 until cs.length()) { val c = cs.getJSONObject(i); if (c.getString("group") == "depth") JsonFilter.processChecked(c.getString("text")) }
        assertEquals("one depth skip per too-deep case", before + deep, JsonFilter.depthSkips())
        assertTrue(deep >= 9)
    }

    /** the HTML-side twin: a too-deep tree keeps its text in processInitialDataChecked too */
    @Test fun initialDataTooDeepKeepsItsText() {
        val cs = vec.getJSONArray("cases")
        FilterConfig.update(Config(keywords = listOf("alpha"), hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false))
        for (i in 0 until cs.length()) {
            val c = cs.getJSONObject(i); if (c.getString("group") != "depth" || c.getString("expect") != "untouched") continue
            val r = JsonFilter.processInitialDataChecked(c.getString("text"))
            assertEquals(c.getString("name"), c.getString("text"), r.text); assertFalse(r.filtered)
        }
    }
}
