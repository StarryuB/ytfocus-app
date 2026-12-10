package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** REAL path (m.youtube watch with list=, rig capture 2026-12-07, /data/ytfocus/real5/watch-mix-comments.html.gz and blender-playlist-comments.html.gz):
 *  contents.singleColumnWatchNextResults.playlist.playlist.contents[].playlistPanelVideoRenderer {title.runs, longBylineText.runs, videoId}.
 *  25 entries in the RD mix, 95 in the PL playlist. VIDEO_KEYS did not list it, so a keyword never removed an entry. */
class PlaylistPanelKeywordTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun e(id: String, t: String, ch: String) = "{\"playlistPanelVideoRenderer\":{\"videoId\":\"$id\",\"title\":{\"runs\":[{\"text\":\"$t\"}]},\"longBylineText\":{\"runs\":[{\"text\":\"$ch\"}]}}}"
    private fun data() = "{\"contents\":{\"singleColumnWatchNextResults\":{\"playlist\":{\"playlist\":{\"contents\":[${e("BADID", "zzbad song", "Artist")},${e("GOODID", "nice song", "Artist")},${e("CHBAD", "other", "zzbad band")}]}}}}}"

    @Test fun keywordRemovesPanelEntries() {
        FilterConfig.update(Config(keywords = listOf("zzbad")))
        val out = JsonFilter.processInitialData(data())
        assertFalse(out, out.contains("BADID")); assertFalse(out, out.contains("CHBAD")); assertTrue(out.contains("GOODID"))
    }
    @Test fun noKeywordKeepsAll() {
        FilterConfig.update(Config())
        val out = JsonFilter.processInitialData(data())
        assertTrue(out.contains("BADID") && out.contains("GOODID"))
    }
}
