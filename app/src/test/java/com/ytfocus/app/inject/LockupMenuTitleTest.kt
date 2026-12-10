package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * lane/menu-title. REAL lockupViewModel video cards (real-lockup-video-cards.json). The only "title" keys in a card are the real title
 * (metadata.lockupMetadataViewModel.title.content) and the menu items under metadata.lockupMetadataViewModel.menuButton...listItemViewModel.title
 * ("Save to Watch later", "Save to playlist"). collectTitleFields walked the whole metadata subtree, so a keyword that only appears in the menu hid the card.
 * RED before the fix: the two menu keyword tests. Guards: a real-title keyword still hides exactly its card, channel keyword still works.
 * NOT COMPILED, NOT RUN.
 */
class LockupMenuTitleTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private val cards: List<JSONObject> = run {
        val a = JSONArray(javaClass.getResourceAsStream("/real-lockup-video-cards.json")!!.readBytes().toString(Charsets.UTF_8))
        (0 until a.length()).map { a.getJSONObject(it) }
    }
    private fun doc(): String {
        val items = JSONArray(); for (c in cards) items.put(JSONObject().put("lockupViewModel", JSONObject(c.toString())))
        return JSONObject().put("contents", JSONObject().put("x", JSONObject().put("contents", items))).toString()
    }
    private fun left(o: String) = Regex("\"lockupViewModel\"").findAll(o).count()
    private fun cfg(c: Config) = FilterConfig.update(c.copy(hideShorts = false, hideMixes = false, hidePlaylist = false))

    @Test fun theCardsReallyCarryTheMenuText() { assertTrue(doc().contains("Save to Watch later")); assertTrue(doc().contains("Save to playlist")) }
    @Test fun aKeywordOnlyInTheMenuDoesNotHideTheCard() {
        cfg(Config(keywords = listOf("watch later")))
        assertEquals(4, left(JsonFilter.process(doc())))
    }
    @Test fun anotherMenuKeywordDoesNotHideTheCardEither() {
        cfg(Config(keywords = listOf("save to playlist")))
        assertEquals(4, left(JsonFilter.process(doc())))
    }
    @Test fun anExactMenuWordDoesNotHideTheCard() {
        cfg(Config(keywords = listOf("=playlist")))
        assertEquals(4, left(JsonFilter.process(doc())))
    }
    @Test fun aRealTitleKeywordStillHidesOnlyItsCard() {
        cfg(Config(keywords = listOf("keynote")))
        assertEquals(3, left(JsonFilter.process(doc())))
    }
    @Test fun aKeywordInEveryTitleStillHidesAll() {
        cfg(Config(keywords = listOf("blender conference")))
        assertEquals(0, left(JsonFilter.process(doc())))
    }
    @Test fun aShowOnlyKeywordInTheMenuDoesNotKeepTheCards() {
        cfg(Config(showKeywords = listOf("watch later")))
        assertEquals(0, left(JsonFilter.process(doc())))
    }
}
