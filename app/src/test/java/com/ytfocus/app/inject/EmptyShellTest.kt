package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** An itemSectionRenderer that the filter emptied is removed too; sections that were empty before, or still hold something, stay. */
class EmptyShellTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun run(c: Config, json: String): String { FilterConfig.update(c); return JsonFilter.process(json) }
    private fun v(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun sec(vararg items: String) = """{"itemSectionRenderer":{"trackingParams":"x","contents":[${items.joinToString(",")}]}}"""
    private fun doc(vararg sections: String) = """{"contents":{"sectionListRenderer":{"contents":[${sections.joinToString(",")}]}}}"""
    private val cfg = Config(keywords = listOf("badword"))

    private fun emptySections(n: Any?): Int = when (n) {
        is JSONObject -> (if ((n.optJSONObject("itemSectionRenderer")?.optJSONArray("contents")?.length() ?: -1) == 0) 1 else 0) + n.keys().asSequence().sumOf { emptySections(n.opt(it)) }
        is JSONArray -> (0 until n.length()).sumOf { emptySections(n.opt(it)) }
        else -> 0
    }

    @Test fun sectionEmptiedByFilterIsRemoved() {
        val out = run(cfg, doc(sec(v("badword a"), v("badword b")), sec(v("goodtitle"))))
        assertEquals("no empty shell left", 0, emptySections(JSONObject(out)))
        assertTrue(out.contains("goodtitle")); assertFalse(out.contains("badword"))
        assertEquals("only the good section remains", 1, JSONObject(out).getJSONObject("contents").getJSONObject("sectionListRenderer").getJSONArray("contents").length())
    }
    @Test fun sectionWithSurvivorStays() {
        val out = run(cfg, doc(sec(v("badword a"), v("goodtitle"))))
        assertEquals(1, JSONObject(out).getJSONObject("contents").getJSONObject("sectionListRenderer").getJSONArray("contents").length())
        assertTrue(out.contains("goodtitle"))
    }
    @Test fun sectionThatWasAlreadyEmptyStays() {
        val j = doc(sec(), sec(v("badword")))
        val out = run(cfg, j)
        assertEquals("the pre-existing empty section is not ours to drop", 1, emptySections(JSONObject(out)))
    }
    @Test fun sectionWithContinuationStays() {
        val cont = """{"continuationItemRenderer":{"x":"keepme"}}"""
        val out = run(cfg, doc(sec(v("badword a"), cont)))
        assertTrue(out.contains("keepme"))
    }
    @Test fun nothingRemovedKeepsText() {
        val j = doc(sec(v("goodtitle")))
        assertSame(j, run(cfg, j))
    }
    @Test fun realChannelHome() {
        val f = File(System.getenv("YTF_REAL2_DIR") ?: "/data/ytfocus/real2", "ch_MKBHD.json"); com.ytfocus.app.RealData.require(f.isFile)
        val txt = f.readText()
        val before = emptySections(JSONObject(txt))
        val out = run(Config(keywords = listOf("=motorola"), hideShorts = false, hidePlaylist = false, hideMixes = false), txt)
        val after = emptySections(JSONObject(out))
        println("EMPTYSHELL real ch_MKBHD emptySections before=$before after=$after")
        assertFalse(out.contains("Is Motorola... Back?"))
        assertEquals("no empty itemSectionRenderer shell left behind", before, after)
    }
}
