package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** hideInaptShelves (JSON layer, default off). Real captures: /data/ytfocus/real4en (hl=en search, WEB). In them the
 *  "People also search for" text is shelfRenderer.subtitle, and the title is the topic ("Messi song"). */
class ShelfTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val dir = File(System.getenv("YTF_REAL4EN_DIR") ?: "/data/ytfocus/real4en")
    private val quiet = Config(hideShorts = false, hidePlaylist = false, hideMixes = false)
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private fun shelves(n: Any?, out: MutableList<JSONObject>) {
        when (n) {
            is JSONObject -> { n.optJSONObject("shelfRenderer")?.let { out.add(it) }; for (k in n.keys()) shelves(n.opt(k), out) }
            is JSONArray -> for (i in 0 until n.length()) shelves(n.opt(i), out)
        }
    }
    private fun t(o: JSONObject?): String =
        o?.optString("simpleText").orEmpty().ifEmpty { (o?.optJSONArray("runs")?.let { r -> (0 until r.length()).joinToString("") { r.getJSONObject(it).optString("text") } }).orEmpty() }
    private fun inapt(s: JSONObject) = t(s.optJSONObject("subtitle")).lowercase().startsWith("people also") ||
        t(s.optJSONObject("title")).lowercase().startsWith("latest from")  // the two real shapes; JsonFilter also covers the VI and Shorts/posts forms
    private fun emptySections(n: Any?): Int = when (n) {
        is JSONObject -> (if (n.optJSONObject("itemSectionRenderer")?.optJSONArray("contents")?.length() == 0) 1 else 0) + n.keys().asSequence().sumOf { emptySections(n.opt(it)) }
        is JSONArray -> (0 until n.length()).sumOf { emptySections(n.opt(it)) }
        else -> 0
    }

    @Test fun flagOffByDefaultAndNeedsNothing() {
        assertFalse(Config().hideInaptShelves)
        assertFalse("flag off: no JSON filtering needed", quiet.needsJsonFilter())
        assertTrue(quiet.copy(hideInaptShelves = true).needsJsonFilter())
    }

    @Test fun kotlinAndJsUseTheSameShelfList() {
        val js = listOf("src/main/assets/injection.js", "app/src/main/assets/injection.js", "../app/src/main/assets/injection.js", "../../app/src/main/assets/injection.js")
            .map { File(it) }.firstOrNull { it.isFile }
        assertNotNull("injection.js reachable from the test working dir", js)
        val m = Regex("var INAPT_SHELF = /(.+)/;").find(js!!.readText())
        assertNotNull("INAPT_SHELF in injection.js", m)
        assertEquals("JsonFilter.INAPT_SHELF_SRC must equal the injection.js regex", m!!.groupValues[1], JsonFilter.INAPT_SHELF_SRC)
    }

    @Test fun realCapturesFlagOnDropsPeopleAlsoSearch() {
        val files = (dir.listFiles() ?: emptyArray()).filter { it.name.startsWith("WEB_") && it.readText().contains("People also search for") }
        com.ytfocus.app.RealData.require(files.isNotEmpty(), "capture present")
        var dropped = 0
        for (f in files) {
            val txt = f.readText(); val root = JSONObject(txt)
            val before = ArrayList<JSONObject>(); shelves(root, before)
            val bad = before.count { inapt(it) }; assertTrue("${f.name} has an inapt shelf", bad > 0)
            FilterConfig.update(quiet)
            assertSame("${f.name}: flag off leaves the response untouched", txt, JsonFilter.process(txt))
            FilterConfig.update(quiet.copy(hideInaptShelves = true))
            val out = JSONObject(JsonFilter.process(txt)); val after = ArrayList<JSONObject>(); shelves(out, after)
            assertEquals("${f.name}: only the inapt shelves go", before.size - bad, after.size)
            assertEquals("${f.name}: no inapt shelf left", 0, after.count { inapt(it) })
            assertEquals("${f.name}: no empty section shell left behind", emptySections(JSONObject(txt)), emptySections(out))
            dropped += bad
        }
        println("SHELF real files=${files.size} dropped=$dropped")
    }

    @Test fun syntheticShelvesTitleAndSubtitle() {
        fun shelf(title: String, sub: String?) = JSONObject().put("shelfRenderer", JSONObject().put("title", JSONObject().put("simpleText", title))
            .also { if (sub != null) it.put("subtitle", JSONObject().put("simpleText", sub)) }
            .put("content", JSONObject().put("verticalListRenderer", JSONObject().put("items", JSONArray().put(JSONObject().put("videoRenderer", JSONObject().put("videoId", "a").put("title", JSONObject().put("simpleText", "keep me"))))))))
        val contents = JSONArray().put(shelf("Messi song", "People also search for")).put(shelf("Latest from Foo", null))
            .put(shelf("Mới nhất từ Foo", null)).put(shelf("Mọi người cũng tìm kiếm", null)).put(shelf("Messi song", "Mọi người cũng tìm kiếm"))
            .put(shelf("Top news", null)).put(shelf("Ordinary", "A subtitle"))
        val txt = JSONObject().put("contents", contents).toString()
        FilterConfig.update(quiet.copy(hideInaptShelves = true))
        val out = JSONObject(JsonFilter.process(txt)); val left = ArrayList<JSONObject>(); shelves(out, left)
        assertEquals(listOf("Top news", "Ordinary"), left.map { t(it.optJSONObject("title")) })
    }
}
