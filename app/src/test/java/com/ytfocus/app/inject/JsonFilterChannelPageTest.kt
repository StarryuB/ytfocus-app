package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * lane/kw6. REAL shape (real-chv-MKBHD capture 2026-12-14, m.youtube.com/@MKBHD/videos): a channel page's browse answer names the channel in
 * header.pageHeaderRenderer.pageTitle, and its lockupViewModel cards carry the STATS where a playlist keeps the channel -
 * metadataRows[0].metadataParts = ["2,7 Tr lượt xem", "13 giờ trước"]. Before the fix the stats text was read as the channel, so a channel
 * keyword never matched (keyword "marques" removed 2 of 30 cards, "tr" removed 28). After: 30 and 4.
 * Verified through the compiled JsonFilter on that capture and on these synthetic shapes (harness run, docs/KW6-SURFACES.md);
 * the gradle suite was NOT run in this lane.
 */
class JsonFilterChannelPageTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private fun card(title: String): JSONObject {
        val rows = JSONArray()
            .put(JSONObject().put("metadataParts", JSONArray()
                .put(JSONObject().put("text", JSONObject().put("content", "2,7 Tr lượt xem")))
                .put(JSONObject().put("text", JSONObject().put("content", "13 giờ trước")))))
            .put(JSONObject().put("metadataParts", JSONArray().put(JSONObject().put("text", JSONObject().put("content", "2.7M views")))))
        val meta = JSONObject().put("title", JSONObject().put("content", title))
            .put("metadata", JSONObject().put("contentMetadataViewModel", JSONObject().put("metadataRows", rows)))
        return JSONObject().put("contentType", "LOCKUP_CONTENT_TYPE_VIDEO").put("contentId", "v" + title.hashCode())
            .put("metadata", JSONObject().put("lockupMetadataViewModel", meta))
    }
    private fun doc(withHeader: Boolean, withWatchMetadata: Boolean = false): String {
        val items = JSONArray()
        for (t in listOf("Is Motorola... Back?", "The future of phones", "A very long review")) items.put(JSONObject().put("lockupViewModel", card(t)))
        val root = JSONObject().put("contents", JSONObject().put("twoColumnBrowseResultsRenderer", JSONObject().put("tabs", items)))
        /* a real channel answer names the channel in metadata.channelMetadataRenderer as well as the header (6 of 6 real channel
           captures); the filter requires that evidence before it hands a card the page's channel, because a playlist browse carries
           header.pageHeaderRenderer.pageTitle too and that title is not a channel */
        if (withHeader) {
            root.put("header", JSONObject().put("pageHeaderRenderer", JSONObject().put("pageTitle", "Marques Brownlee")))
            root.put("metadata", JSONObject().put("channelMetadataRenderer", JSONObject().put("title", "Marques Brownlee").put("externalId", "UCBVjMGOIkavEAhyqpxJ73Dw")))
        }
        if (withWatchMetadata) root.put("metadata", JSONObject().put("channelMetadataRenderer", JSONObject().put("title", "Other Channel")))
        return root.toString()
    }
    private fun count(json: String) = Regex("\"lockupViewModel\"").findAll(json).count()
    private fun cfg(c: Config) = FilterConfig.update(c.copy(hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false))

    @Test fun theChannelKeywordHidesEveryCardOfAChannelPage() {
        cfg(Config(keywords = listOf("marques")))
        assertEquals(0, count(JsonFilter.process(doc(withHeader = true))))
    }
    @Test fun hideChannelsUsesThePageChannel() {
        cfg(Config(hideChannels = listOf("Marques Brownlee")))
        assertEquals(0, count(JsonFilter.process(doc(withHeader = true))))
    }
    @Test fun showChannelsKeepsThePagesCards() {
        cfg(Config(showChannels = listOf("Marques Brownlee")))
        assertEquals(3, count(JsonFilter.process(doc(withHeader = true))))
    }
    @Test fun theStatsRowIsNeverReadAsTheChannel() {
        cfg(Config(keywords = listOf("tr")))
        assertEquals(3, count(JsonFilter.process(doc(withHeader = true))))
        cfg(Config(keywords = listOf("luot xem")))
        assertEquals(3, count(JsonFilter.process(doc(withHeader = true))))
    }
    @Test fun withoutAChannelPageHeaderThereIsNoFallback() {
        cfg(Config(keywords = listOf("marques")))
        assertEquals(3, count(JsonFilter.process(doc(withHeader = false))))
    }
    @Test fun aWatchAnswersChannelMetadataIsNotAPageChannel() {
        cfg(Config(keywords = listOf("other channel")))
        assertEquals(3, count(JsonFilter.process(doc(withHeader = false, withWatchMetadata = true))))
    }
}
