package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

/** Keyword list management while the filter is live: add/remove/edit, duplicates, blanks, empty list, concurrent edits. */
class KeywordManagementTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @After fun reset() = FilterConfig.update(Config())

    private val base = Config(hideShorts = false, hideMixes = false, hidePlaylist = false)
    private val titlesIn = listOf("Minecraft survival ep 1", "Fortnite chapter 5", "Học Python cơ bản", "NBA finals game 7", "Cooking pasta")
    private fun feed(vararg t: String = titlesIn.toTypedArray()) =
        "{\"contents\":[" + t.joinToString(",") { "{\"videoRenderer\":{\"title\":{\"runs\":[{\"text\":\"$it\"}]},\"ownerText\":{\"runs\":[{\"text\":\"Chan\"}]}}}" } + "]}"
    private fun out(json: String): List<String> {
        val a = JSONObject(json).getJSONArray("contents")
        return (0 until a.length()).map { a.getJSONObject(it).getJSONObject("videoRenderer").getJSONObject("title").getJSONArray("runs").getJSONObject(0).getString("text") }
    }
    private fun run(c: Config): List<String> { FilterConfig.update(c); return out(JsonFilter.process(feed())) }

    @Test fun emptyListIsPassthrough() {
        assertEquals(titlesIn, run(base))
        assertFalse(JsonFilter.Blocker(base).active)
    }

    @Test fun addRemoveEditWhileRunning() {
        assertEquals(titlesIn, run(base))
        assertEquals(titlesIn - "Minecraft survival ep 1", run(base.copy(keywords = listOf("minecraft"))))
        assertEquals(titlesIn - "Minecraft survival ep 1" - "Fortnite chapter 5", run(base.copy(keywords = listOf("minecraft", "fortnite"))))
        assertEquals("edit minecraft->python", titlesIn - "Học Python cơ bản", run(base.copy(keywords = listOf("python"))))
        assertEquals("remove all", titlesIn, run(base.copy(keywords = emptyList())))
    }

    @Test fun duplicatesBehaveLikeOne() {
        val one = run(base.copy(keywords = listOf("game")))
        assertEquals(one, run(base.copy(keywords = listOf("game", "game", " game ", "GAME", "gáme", "Ｇａｍｅ"))))
        assertEquals(one, run(base.copy(keywords = List(5000) { "game" })))
        assertEquals(titlesIn - "NBA finals game 7", one)
    }

    @Test fun blankKeywordsAreIgnored() {
        val blanks = listOf("", " ", "   ", "\t", "\u00a0", "\u3000", "\u200b", "\ufeff", "=", "^", "= ", "=\u200b", "!nba", " !x", "！nba")
        assertEquals(titlesIn, run(base.copy(keywords = blanks)))
        assertFalse(JsonFilter.Blocker(base.copy(keywords = blanks)).active)
        assertEquals("valid one still works among blanks", titlesIn - "Fortnite chapter 5", run(base.copy(keywords = blanks + "fortnite" + blanks)))
    }

    @Test fun blankChannelsAndShowEntriesDoNotHideEverything() {
        val b = listOf("", "  ", "=", "\u200b")
        assertEquals(titlesIn, run(base.copy(hideChannels = b)))
        assertEquals("a Show-only list of only blanks must not hide the whole feed", titlesIn, run(base.copy(showKeywords = b, showChannels = b)))
        assertFalse(JsonFilter.Blocker(base.copy(showKeywords = b)).showActive)
    }

    @Test fun topicsEnableDisableAndDuplicatesAcrossSources() {
        val t = Topic("Games", false, true, listOf("minecraft", "minecraft", ""))
        assertEquals(titlesIn - "Minecraft survival ep 1", run(Topics.compile(base, listOf(t))))
        assertEquals("disabled topic does nothing", titlesIn, run(Topics.compile(base, listOf(t.copy(enabled = false)))))
        val same = run(Topics.compile(base.copy(keywords = listOf("minecraft")), listOf(t, t)))
        assertEquals("same keyword typed and in two topics", titlesIn - "Minecraft survival ep 1", same)
        val showOnlyBlank = Topic("Only", true, true, listOf("", " "), emptyList())
        assertEquals(titlesIn, run(Topics.compile(base, listOf(showOnlyBlank))))
        assertEquals(listOf("Học Python cơ bản"), run(Topics.compile(base, listOf(Topic("Code", true, true, listOf("python", "")))) ))
    }

    @Test fun hideBeatsShowWhenBothMatch() {
        val c = base.copy(keywords = listOf("python"), showKeywords = listOf("python"))
        assertFalse(run(c).contains("Học Python cơ bản"))
    }

    @Test fun duplicateKeywordsDoNotChangeDecisionPerCard() {
        val a = JsonFilter.Blocker(base.copy(keywords = listOf("game !nba", "game !nba")))
        val b = JsonFilter.Blocker(base.copy(keywords = listOf("game !nba")))
        for (t in listOf("game dev", "nba game", "x")) assertEquals(t, b.blocks(JsonFilter.norm(t), ""), a.blocks(JsonFilter.norm(t), ""))
    }

    @Test fun editingWhileFilteringNeverMixesStates() {
        val a = base.copy(keywords = listOf("minecraft"))
        val b = base.copy(keywords = listOf("fortnite", "python"))
        val expA = titlesIn - "Minecraft survival ep 1"
        val expB = titlesIn - "Fortnite chapter 5" - "Học Python cơ bản"
        FilterConfig.update(a)
        val stop = AtomicBoolean(false)
        val writer = Thread { var i = 0; while (!stop.get()) { FilterConfig.update(if (i++ % 2 == 0) b else a); FilterConfig.update(base.copy(keywords = emptyList())); } }
        val bad = ArrayList<List<String>>()
        writer.start()
        repeat(300) { val o = out(JsonFilter.process(feed())); if (o != expA && o != expB && o != titlesIn) bad.add(o) }
        stop.set(true); writer.join(60_000)
        assertTrue("process saw a mix of two configs: ${bad.firstOrNull()}", bad.isEmpty())
    }
}
