package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * lane/kw6. REAL capture: the ytInitialData of www.youtube.com/@BlenderOfficial/playlists (guest, 2026-12-14), trimmed to the renderers the
 * filter reads (thumbnails, menus, endpoints and tracking removed; header, titles and metadata rows kept) and stored as
 * app/src/test/resources/real-ch-playlists.json. 30 lockupViewModel cards, header.pageHeaderRenderer.pageTitle = "Blender".
 * The channel's own name must hide every playlist on its Playlists tab (keyword or hideChannels), and an unrelated keyword must hide none.
 * Numbers from the compiled JsonFilter on this capture: 30 removed with "blender", 0 with "cooking".
 */
class JsonChannelPlaylistsTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private val doc: String = javaClass.getResourceAsStream("/real-ch-playlists.json")!!.readBytes().toString(Charsets.UTF_8)
    /* objects only: the capture holds 31 occurrences of the key name but 30 cards - one occurrence is a string VALUE equal to the
       key, which a plain occurrence count takes for a card and which made "0 left" unreachable (a red that was the counter, not the filter) */
    private fun count(json: String) = Regex("\"lockupViewModel\"\\s*:\\s*\\{").findAll(json).count()
    private fun cfg(c: Config) = FilterConfig.update(c.copy(hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false))

    @Test fun theCaptureHasThirtyPlaylistsAndNamesItsChannel() {
        assertEquals(30, count(doc))
        assertEquals("Blender", JSONObject(doc).getJSONObject("header").getJSONObject("pageHeaderRenderer").getString("pageTitle"))
    }
    /* The capture holds 29 PLAYLIST lockups and 1 PODCAST. A channel rule must hide the playlists (their row 0 names the channel) and
       must leave the podcast: PODCAST row 0 is not a channel (JsonLockupKindsTest, decision 2026-12-08), so it keeps an empty channel
       and JsonFilter.pageChannelApplies does not hand it the page's. Counted by type, not by regex over the text. */
    private fun lockupsByType(json: String): Map<String, Int> {
        val out = HashMap<String, Int>()
        fun walk(n: Any?) {
            when (n) {
                is org.json.JSONArray -> for (i in 0 until n.length()) walk(n.opt(i))
                is JSONObject -> for (k in n.keys()) {
                    val v = n.opt(k)
                    if (k == "lockupViewModel" && v is JSONObject) {
                        val t = v.optString("contentType"); out[t] = (out[t] ?: 0) + 1
                    }
                    walk(v)
                }
            }
        }
        walk(JSONObject(json))
        return out
    }
    private fun channelModelled(json: String) = lockupsByType(json).filterKeys {
        it == "LOCKUP_CONTENT_TYPE_PLAYLIST" || it == "LOCKUP_CONTENT_TYPE_COURSE"
    }.values.sum()

    @Test fun theChannelKeywordHidesEveryVideoLockup() {
        cfg(Config(keywords = listOf("blender")))
        /* a keyword reads the title too, and the podcast's title holds "Blender": every lockup goes (measured 0 of 30) */
        assertEquals(0, count(JsonFilter.process(doc)))
    }
    @Test fun hideChannelsHidesEveryVideoLockup() {
        cfg(Config(hideChannels = listOf("Blender")))
        val left = lockupsByType(JsonFilter.process(doc))
        assertEquals(0, channelModelled(JsonFilter.process(doc)))
        assertEquals(1, left["LOCKUP_CONTENT_TYPE_PODCAST"] ?: 0)
    }
    @Test fun anUnrelatedKeywordHidesNothing() {
        cfg(Config(keywords = listOf("cooking")))
        assertEquals(30, count(JsonFilter.process(doc)))
    }
    @Test fun aTitleKeywordHidesOnlyItsMatches() {
        cfg(Config(keywords = listOf("conference")))
        val left = count(JsonFilter.process(doc))
        assertTrue("some Blender Conference playlists must stay filtered", left in 1..29)
    }
}
