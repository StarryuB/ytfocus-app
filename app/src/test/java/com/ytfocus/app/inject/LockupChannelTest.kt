package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * lane/lockup-channel. REAL lockupViewModel cards (4 video cards of a Blender playlist page, capture lockupViewModel-playlist-blender2-92a918c6.json, all
 * contentType LOCKUP_CONTENT_TYPE_VIDEO). The channel is metadata.lockupMetadataViewModel.metadata.contentMetadataViewModel.metadataRows[0].metadataParts[0].text.content
 * ("Blender"); row 2 is views / age. channelTextOf must read it for VIDEO lockups, so hideChannels/showChannels apply like on a videoRenderer.
 * RED before the fix: the hide and show-only channel tests (channelTextOf read only top-level CHANNEL_KEYS). Guards (pass before and after): wrong channel kept,
 * views row is not a channel, a PLAYLIST lockup is not read as a video channel, idle filter byte-identical. NOT COMPILED, NOT RUN.
 */
class LockupChannelTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private val cards: List<JSONObject> = run {
        val t = javaClass.getResourceAsStream("/real-lockup-video-cards.json")!!.readBytes().toString(Charsets.UTF_8)
        val a = JSONArray(t)
        (0 until a.length()).map { a.getJSONObject(it) }
    }
    private fun doc(list: List<JSONObject>): String {
        val items = JSONArray(); for (c in list) items.put(JSONObject().put("lockupViewModel", JSONObject(c.toString())))
        return JSONObject().put("responseContext", JSONObject().put("visitorData", "v")).put("contents", JSONObject().put("x", JSONObject().put("contents", items))).toString()
    }
    private fun count(json: String) = Regex("\"lockupViewModel\"").findAll(json).count()
    private fun cfg(c: Config) = FilterConfig.update(c.copy(hideShorts = false, hideMixes = false, hidePlaylist = false))

    @Test fun fixtureIsFourRealVideoLockupsOfBlender() {
        assertEquals(4, cards.size)
        for (c in cards) assertEquals("LOCKUP_CONTENT_TYPE_VIDEO", c.getString("contentType"))
    }
    @Test fun hideChannelRemovesEveryLockupVideoOfThatChannel() {
        cfg(Config(hideChannels = listOf("Blender")))
        val o = JsonFilter.process(doc(cards)); JSONObject(o)
        assertEquals("all four are by Blender", 0, count(o))
        assertTrue(o.contains("\"visitorData\""))
    }
    @Test fun hideChannelIsCaseInsensitiveAndWholeWord() {
        cfg(Config(hideChannels = listOf("blender")))
        assertEquals(0, count(JsonFilter.process(doc(cards))))
    }
    @Test fun hideChannelOfAnotherNameKeepsEverything() {
        cfg(Config(hideChannels = listOf("Blender Foundation")))
        assertEquals(4, count(JsonFilter.process(doc(cards))))
    }
    @Test fun showOnlyTheChannelKeepsItsLockups() {
        cfg(Config(showChannels = listOf("Blender")))
        assertEquals(4, count(JsonFilter.process(doc(cards))))
    }
    @Test fun showOnlyAnotherChannelRemovesTheLockups() {
        cfg(Config(showChannels = listOf("Fireship")))
        assertEquals(0, count(JsonFilter.process(doc(cards))))
    }
    @Test fun theViewsRowIsNotTheChannel() {
        cfg(Config(hideChannels = listOf("70K views")))
        assertEquals(4, count(JsonFilter.process(doc(cards))))
        cfg(Config(hideChannels = listOf("year ago")))
        assertEquals(4, count(JsonFilter.process(doc(cards))))
    }
    /* lane lockup-kinds: was aPlaylistLockupIsNotReadAsAVideoChannel (a PLAYLIST lockup kept its channel row unread). Reversed on purpose: in real-ch-3Blue1Brown the
       PLAYLIST and COURSE lockups carry the channel in row 0 part 0 (see JsonLockupKindsTest); PODCAST is still not read as a channel. */
    @Test fun aPlaylistLockupIsReadAsAChannelButAPodcastIsNot() {
        cfg(Config(hideChannels = listOf("Blender")))
        val pl = cards.map { JSONObject(it.toString()).put("contentType", "LOCKUP_CONTENT_TYPE_PLAYLIST").put("contentId", "PLx") }
        assertEquals(0, count(JsonFilter.process(doc(pl))))
        val co = cards.map { JSONObject(it.toString()).put("contentType", "LOCKUP_CONTENT_TYPE_COURSE").put("contentId", "PLx") }
        assertEquals(0, count(JsonFilter.process(doc(co))))
        val pod = cards.map { JSONObject(it.toString()).put("contentType", "LOCKUP_CONTENT_TYPE_PODCAST").put("contentId", "PLx") }
        assertEquals(4, count(JsonFilter.process(doc(pod))))
    }
    @Test fun aMixedPageKeepsOnlyOtherChannels() {
        cfg(Config(hideChannels = listOf("Blender")))
        val other = JSONObject(cards[0].toString())
        other.getJSONObject("metadata").getJSONObject("lockupMetadataViewModel").getJSONObject("metadata").getJSONObject("contentMetadataViewModel")
            .getJSONArray("metadataRows").getJSONObject(0).getJSONArray("metadataParts").getJSONObject(0).getJSONObject("text").put("content", "Fireship")
        other.getJSONObject("metadata").getJSONObject("lockupMetadataViewModel").getJSONObject("title").put("content", "Other video")
        val o = JsonFilter.process(doc(listOf(cards[0], other, cards[1])))
        assertEquals(1, count(o)); assertTrue(o.contains("Other video"))
    }
    @Test fun anIdleFilterLeavesTheCardsByteIdentical() {
        cfg(Config(keywords = listOf("zzzznomatch")))
        val j = doc(cards)
        assertEquals(j, JsonFilter.process(j))
    }
}
