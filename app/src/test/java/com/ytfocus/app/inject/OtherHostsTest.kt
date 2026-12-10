package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * lane other-hosts-oracle. NOT COMPILED, NOT RUN (gradle gate). Guard, no product change.
 * Hosts a real watch page + its JS (m.youtube.com ytmweb c3_base, player base.js, www ytmainappweb; fetched 2026-12-07) reaches, and what isTarget (MITM) says.
 * The page calls its API with a RELATIVE apiUrl ("/youtubei/v1/next", "/youtubei/v1/browse", ...: 10+ in the desk page), so m./www. youtube.com is the only youtubei host a browser uses.
 * youtubei.googleapis.com appears only in the player's Onesie request builder (inner innertubeRequest url, sent encrypted to a googlevideo host), never as a page fetch.
 */
class OtherHostsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun youtubeHostsTheBrowserUsesAreTargets() {
        for (h in listOf("www.youtube.com", "m.youtube.com", "suggestqueries-clients6.youtube.com", "accounts.youtube.com", "accountlinking-pa-clients6.youtube.com",
            "studio.youtube.com", "music.youtube.com", "payments.youtube.com", "tv.youtube.com", "rr4---sn-2op5q5-52.c.youtube.com", "youtube.com"))
            assertTrue(h, FilterConfig.isTarget(h))
    }
    @Test fun otherGoogleHostsAreTunneledOnPurpose() {
        for (h in listOf("youtubei.googleapis.com", "youtubei-att.googleapis.com", "jnn-pa.googleapis.com", "play.google.com", "accounts.google.com", "i.ytimg.com",
            "yt3.ggpht.com", "rr8---sn-2oab55-55.googlevideo.com", "www.gstatic.com", "suggestqueries.google.com", "www.youtube-nocookie.com"))
            assertFalse(h, FilterConfig.isTarget(h))
    }
}
