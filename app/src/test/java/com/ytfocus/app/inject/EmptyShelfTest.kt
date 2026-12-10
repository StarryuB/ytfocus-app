package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** A shelf whose items the filter removed all of is removed with its title; a shelf with a survivor stays. */
class EmptyShelfTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun run(c: Config, json: String): String { FilterConfig.update(c); return JsonFilter.process(json) }
    private val cfg = Config(keywords = listOf("badword"))
    private fun v(t: String) = """{"gridVideoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun shelf(title: String, vararg items: String) =
        """{"shelfRenderer":{"title":{"simpleText":"$title"},"content":{"horizontalListRenderer":{"items":[${items.joinToString(",")}]}}}}"""
    private fun doc(vararg shelves: String) =
        """{"contents":{"sectionListRenderer":{"contents":[${shelves.joinToString(",") { """{"itemSectionRenderer":{"contents":[$it]}}""" }}]}}}"""

    private fun emptyShelves(n: Any?): Int = when (n) {
        is JSONObject -> (if (n.optJSONObject("shelfRenderer")?.optJSONObject("content")?.optJSONObject("horizontalListRenderer")?.optJSONArray("items")?.length() == 0) 1 else 0) +
            n.keys().asSequence().sumOf { emptyShelves(n.opt(it)) }
        is JSONArray -> (0 until n.length()).sumOf { emptyShelves(n.opt(it)) }
        else -> 0
    }

    @Test fun emptiedShelfAndItsSectionAreRemoved() {
        val out = run(cfg, doc(shelf("Shelf A", v("badword 1"), v("badword 2")), shelf("Shelf B", v("goodtitle"))))
        assertFalse("emptied shelf title gone", out.contains("Shelf A"))
        assertTrue(out.contains("Shelf B")); assertTrue(out.contains("goodtitle"))
        assertEquals(1, JSONObject(out).getJSONObject("contents").getJSONObject("sectionListRenderer").getJSONArray("contents").length())
    }
    @Test fun shelfWithSurvivorStays() {
        val out = run(cfg, doc(shelf("Shelf A", v("badword 1"), v("goodtitle"))))
        assertTrue(out.contains("Shelf A")); assertTrue(out.contains("goodtitle"))
    }
    @Test fun shelfThatWasAlreadyEmptyStays() {
        val out = run(cfg, doc(shelf("Shelf E"), shelf("Shelf A", v("badword"))))
        assertTrue("pre-existing empty shelf is not ours", out.contains("Shelf E"))
    }
    @Test fun nothingRemovedKeepsText() {
        val j = doc(shelf("Shelf B", v("goodtitle")))
        assertSame(j, run(cfg, j))
    }
    @Test fun realChannelHome() {
        val f = File(System.getenv("YTF_REAL2_DIR") ?: "/data/ytfocus/real2", "ch_SonTungMTP.json"); com.ytfocus.app.RealData.require(f.isFile)
        val txt = f.readText()
        val before = emptyShelves(JSONObject(txt))
        // hide a word that every shelf's videos contain in the real data: the artist name
        val out = run(Config(keywords = listOf("tung"), hideShorts = false, hidePlaylist = false, hideMixes = false), txt)
        val after = emptyShelves(JSONObject(out))
        println("EMPTYSHELF real ch_SonTungMTP emptyShelves before=$before after=$after")
        assertEquals("no emptied shelf left behind", before, after)
        JSONObject(out)
    }
}
