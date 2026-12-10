package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * lane/shorts-lockup. Shorts/Reels and view-model shapes through JsonFilter.process with a keyword, from the shapes the repo already carries in its tests
 * (SignedInJsonTest, JsonFilterShortsTest, JsonShapesTest: overlayMetadata.primaryText.content, headline.simpleText, lockupMetadataViewModel.title.content) and
 * real titles from real-titles.json: shortsLockupViewModel, reelItemRenderer, richItemRenderer (video, shorts, lockup inside), lockupViewModel, gridShelfViewModel,
 * reelShelfRenderer, richSectionRenderer/richShelfRenderer, horizontalCardListRenderer/videoCardRenderer. Property: with hideShorts OFF a card whose title the keyword
 * matches is removed wherever it sits and every other card stays; with hideShorts ON no Shorts leaf and no Shorts shelf survives while non-Shorts cards stay.
 * Last test was [RED by reading], now covered by LockupChannelTest on a real capture: the channel of a lockupViewModel video (metadataParts) is not read, so a hidden channel does not hide it. Its shape is from
 * YouTube's public lockup view model as I know it, NOT from a repo fixture (the repo has none): confirm with a real capture before trusting the fix.
 * Predictions: all PASS except the last (RED). SYNTHETIC wrappers over real titles. NOT COMPILED, NOT RUN.
 */
class ShortsLockupCorpusTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private val plain = Regex("[A-Za-z0-9 :,.()!?'-]+")
    private val titles: List<Pair<String, String>> = run {
        val t = javaClass.getResourceAsStream("/real-titles.json")!!.readBytes().toString(Charsets.UTF_8)
        val a = JSONObject(t).getJSONArray("cards")
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("title") to o.getString("channel") } }.filter { plain.matches(it.first) && plain.matches(it.second) }
    }
    private val KW = "kotlin"
    private val hit = titles.filter { it.first.lowercase().contains(KW) && !it.second.lowercase().contains(KW) }.map { it.first }.distinct().take(3)
    private val miss = titles.filter { !it.first.lowercase().contains(KW) && !it.second.lowercase().contains(KW) }.map { it.first }.distinct().take(6)

    private fun q(s: String) = JSONObject.quote(s)
    private fun short(t: String) = """{"shortsLockupViewModel":{"entityId":"shorts-shelf-item-x","overlayMetadata":{"primaryText":{"content":${q(t)}},"secondaryText":{"content":"1.2M views"}},"onTap":{"innertubeCommand":{"reelWatchEndpoint":{"videoId":"abc"}}}}}"""
    private fun reel(t: String) = """{"reelItemRenderer":{"videoId":"abc","headline":{"simpleText":${q(t)}},"viewCountText":{"simpleText":"1.2M views"}}}"""
    private fun video(t: String) = """{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":${q(t)}}]},"ownerText":{"runs":[{"text":"Chan"}]}}}"""
    private fun lockup(t: String, ch: String = "Chan") = """{"lockupViewModel":{"contentId":"v1","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","metadata":{"lockupMetadataViewModel":{"title":{"content":${q(t)}},"metadata":{"contentMetadataViewModel":{"metadataRows":[{"metadataParts":[{"text":{"content":${q(ch)}}}]},{"metadataParts":[{"text":{"content":"10K views"}},{"text":{"content":"2 days ago"}}]}]}}}}}}"""
    private fun rich(inner: String) = """{"richItemRenderer":{"content":$inner}}"""
    private fun card(t: String) = """{"videoCardRenderer":{"title":{"runs":[{"text":${q(t)}}]},"channelName":{"simpleText":"Chan"}}}"""

    private fun doc(vararg items: String) = """{"responseContext":{"visitorData":"v"},"contents":{"x":{"contents":[${items.joinToString(",")}]}}}"""
    private fun cfg(shorts: Boolean) = FilterConfig.update(Config(keywords = listOf(KW), hideShorts = shorts, hideMixes = false, hidePlaylist = false))
    private fun out(json: String): String = JsonFilter.process(json).also { JSONObject(it) }
    private fun check(label: String, wrap: (String) -> String) {
        cfg(false)
        val all = hit + miss
        val o = out(doc(*all.map { wrap(it) }.toTypedArray()))
        for (t in hit) assertFalse("$label: '$t' matches the keyword and must be gone", o.contains(t))
        for (t in miss) assertTrue("$label: '$t' does not match and must stay", o.contains(t))
        assertTrue("responseContext kept", o.contains("\"visitorData\""))
    }

    @Test fun fixtureHasHitsAndMisses() { assertTrue("hits ${hit.size}", hit.size >= 2); assertTrue("misses ${miss.size}", miss.size >= 5) }

    @Test fun shortsLockupViewModelIsFilteredByTitle() = check("shortsLockupViewModel") { short(it) }
    @Test fun reelItemRendererIsFilteredByTitle() = check("reelItemRenderer") { reel(it) }
    @Test fun richItemWithAVideoIsFilteredByTitle() = check("richItem(video)") { rich(video(it)) }
    @Test fun richItemWithAShortsLockupIsFilteredByTitle() = check("richItem(shortsLockup)") { rich(short(it)) }
    @Test fun richItemWithAReelIsFilteredByTitle() = check("richItem(reel)") { rich(reel(it)) }
    @Test fun richItemWithALockupIsFilteredByTitle() = check("richItem(lockup)") { rich(lockup(it)) }
    @Test fun lockupViewModelVideoIsFilteredByTitle() = check("lockupViewModel") { lockup(it) }
    @Test fun videoCardInAHorizontalCardListIsFilteredByTitle() = check("horizontalCardList") { """{"horizontalCardListRenderer":{"header":{"richListHeaderRenderer":{"title":{"simpleText":"Related"}}},"cards":[${card(it)}]}}""" }
    @Test fun shortsInAGridShelfAreFilteredByTitle() = check("gridShelfViewModel") { """{"gridShelfViewModel":{"contents":[${short(it)}]}}""" }
    @Test fun shortsInAReelShelfAreFilteredByTitle() = check("reelShelfRenderer") { """{"reelShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"items":[${reel(it)}]}}""" }
    @Test fun shortsInARichSectionShelfAreFilteredByTitle() = check("richSection") { """{"richSectionRenderer":{"content":{"richShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"contents":[${rich(short(it))}]}}}}""" }

    @Test fun aReelShelfWhoseTitleMatchesGoesAsAWhole() {
        cfg(false)
        val o = out(doc("""{"reelShelfRenderer":{"title":{"runs":[{"text":"More $KW Shorts"}]},"items":[${reel(miss[0])},${reel(miss[1])}]}}""", video(miss[2])))
        assertFalse("shelf titled with the keyword is removed", o.contains("reelShelfRenderer"))
        assertTrue(o.contains(miss[2]))
    }

    @Test fun hideShortsRemovesEveryShortsShapeAndKeepsOtherCards() {
        cfg(true)
        val shorts = listOf(short(miss[0]), reel(miss[1]), rich(short(miss[2])), rich(reel(miss[3])),
            """{"gridShelfViewModel":{"contents":[${short(miss[4])}]}}""",
            """{"reelShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"items":[${reel(miss[5])}]}}""",
            """{"richSectionRenderer":{"content":{"richShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"contents":[${rich(short(miss[0]))}]}}}}""")
        val keep = listOf(video("Kept A video"), rich(video("Kept B video")), lockup("Kept C video"), card("Kept D video"))
        val o = out(doc(*(shorts + keep).toTypedArray()))
        for (k in listOf("shortsLockupViewModel", "reelItemRenderer", "reelShelfRenderer")) assertFalse("$k must be gone with hideShorts", o.contains(k))
        for (k in listOf("Kept A video", "Kept B video", "Kept C video", "Kept D video")) assertTrue("$k stays", o.contains(k))
    }

    @Test fun anIdleFilterLeavesEveryShapeByteIdentical() {
        FilterConfig.update(Config(keywords = listOf("zzzznomatch"), hideShorts = false, hideMixes = false, hidePlaylist = false))
        val j = doc(short(miss[0]), reel(miss[1]), rich(lockup(miss[2])), """{"gridShelfViewModel":{"contents":[${short(miss[3])}]}}""", card(miss[4]))
        assertEquals(j, JsonFilter.process(j))
    }

    /** [RED by reading] a hidden channel (the "=" form or the channel list) hides a videoRenderer by its ownerText but not a lockupViewModel video: channelTextOf reads CHANNEL_KEYS at the top of the card only. */
    @Test fun aHiddenChannelHidesALockupViewModelVideoToo() {
        FilterConfig.update(Config(hideChannels = listOf("Channel To Hide"), hideShorts = false, hideMixes = false, hidePlaylist = false))
        val o = out(doc(lockup("Lockup of a hidden channel", "Channel To Hide"), video("Video of a hidden channel").replace("Chan", "Channel To Hide"), lockup("Lockup of another channel", "Other")))
        assertFalse("videoRenderer by the hidden channel is removed (guard)", o.contains("Video of a hidden channel"))
        assertFalse("lockupViewModel by the hidden channel must be removed", o.contains("Lockup of a hidden channel"))
        assertTrue(o.contains("Lockup of another channel"))
    }
}
