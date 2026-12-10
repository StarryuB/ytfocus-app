package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.zip.GZIPInputStream

/**
 * lane/title-shapes. Which text of a card may feed a KEYWORD match? README: "a video card disappears when its title or channel name matches" (nothing about
 * description, menu, badges, accessibility labels). Code: textOf reads TITLE_KEYS (title, headline), overlayMetadata.primaryText, and for a "metadata" subtree
 * collectTitleFields (every "title"/"headline" below it); channel only from CHANNEL_KEYS (+ the VIDEO lockup row). Enumeration of the REAL captures (run on the repo
 * fixtures): real-search-m.html.gz = 12 videoWithContextRenderer; text-bearing keys per card: headline (title), menu.menuRenderer.items[].menuNavigationItemRenderer.text
 * ("Save to Watch later", "Save to playlist"), headline.accessibility...label, accessibility...label, shortBylineText (channel), lengthText, shortViewCountText,
 * publishedTimeText, thumbnailOverlays...text, channelThumbnail...label ("Go to channel X"), badges[].metadataBadgeRenderer.label ("4K"), and in 2 cards a
 * collaborators sheet under shortBylineText.runs[].navigationEndpoint...listItemViewModel.title ("Kotlin by JetBrains") and panelHeaderViewModel.title ("Collaborators").
 * Lockup capture (4 cards): title.content, menu items (title.content), badge text "25:08", channel row. Only headline / title.content are real titles.
 * Predicted: the videoWithContextRenderer tests and the guards PASS (collectText never enters runs[].navigationEndpoint); the two [SYNTHETIC lockup] command-subtree
 * tests are RED before the GREEN commit (collectTitleFields walked onTap/commandRuns of a metadataPart). NOT COMPILED, NOT RUN.
 */
class TitleShapesTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private val page: JSONObject by lazy {
        val h = GZIPInputStream(javaClass.getResourceAsStream("/real-search-m.html.gz")!!).readBytes().toString(Charsets.UTF_8)
        val i0 = h.indexOf("var ytInitialData = '"); assertTrue("ytInitialData marker not found in the fixture", i0 >= 0)
        val a = i0 + 21
        var k = a; while (h[k] != '\'') { if (h[k] == '\\') k++; k++ }
        JSONObject(JsLiteral.decode(h.substring(a, k))!!)
    }
    private val lockups: List<JSONObject> by lazy {
        val a = JSONArray(javaClass.getResourceAsStream("/real-lockup-video-cards.json")!!.readBytes().toString(Charsets.UTF_8))
        (0 until a.length()).map { a.getJSONObject(it) }
    }
    private fun cfg(c: Config) = FilterConfig.update(c.copy(hideShorts = false, hideMixes = false, hidePlaylist = false))
    private fun count(n: Any?, key: String): Int = when (n) {
        is JSONObject -> n.keys().asSequence().sumOf { k -> (if (k == key) 1 else 0) + count(n.opt(k), key) }
        is JSONArray -> (0 until n.length()).sumOf { count(n.opt(it), key) }
        else -> 0
    }
    private fun cards(o: String) = count(JSONObject(o), "videoWithContextRenderer")
    private fun run(kw: String): Int { cfg(Config(keywords = listOf(kw))); return cards(JsonFilter.process(page.toString())) }
    private fun headlines(): List<String> {
        val out = ArrayList<String>()
        fun w(n: Any?) { when (n) {
            is JSONObject -> { n.optJSONObject("videoWithContextRenderer")?.let { out.add(it.getJSONObject("headline").getJSONArray("runs").getJSONObject(0).getString("text")) }; n.keys().forEach { w(n.opt(it)) } }
            is JSONArray -> for (i in 0 until n.length()) w(n.opt(i)) } }
        w(page); return out
    }

    @Test fun fixtureIsTwelveRealCards() { assertEquals(12, count(page, "videoWithContextRenderer")); assertEquals(12, headlines().size) }
    @Test fun aKeywordOnlyInTheMenuHidesNothing() { assertEquals(12, run("save to watch later")); assertEquals(12, run("save to playlist")) }
    @Test fun aKeywordOnlyInAnAccessibilityLabelHidesNothing() {
        assertEquals(12, run("action menu")); assertEquals(12, run("go to channel")); assertEquals(12, run("2 minutes, 22 seconds"))
    }
    @Test fun aKeywordOnlyInTheCollaboratorsSheetHidesNothing() { assertEquals(12, run("collaborators")); assertEquals(12, run("101 thousand subscribers")) }
    @Test fun aKeywordOnlyInTheViewsAgeAndDurationHidesNothing() { assertEquals(12, run("1.6 million views")); assertEquals(12, run("=1.6m")); assertEquals(12, run("5 years ago")) }
    @Test fun theRealHeadlineHidesItsCard() {
        val h = headlines().first()
        assertTrue("fixture first headline '$h'", run(h) < 12)
    }
    @Test fun everyRealHeadlineHidesAtLeastItsOwnCard() {
        for (h in headlines().distinct()) assertTrue("'$h' must hide its card", run(h) < 12)
    }

    // ---- lockup capture (4 real video cards)
    private fun lockDoc(list: List<JSONObject>): String {
        val items = JSONArray(); for (c in list) items.put(JSONObject().put("lockupViewModel", JSONObject(c.toString())))
        return JSONObject().put("contents", JSONObject().put("x", JSONObject().put("contents", items))).toString()
    }
    private fun lockLeft(kw: String, list: List<JSONObject> = lockups): Int { cfg(Config(keywords = listOf(kw))); return Regex("\"lockupViewModel\"").findAll(JsonFilter.process(lockDoc(list))).count() }
    @Test fun lockupBadgeDurationAndViewsDoNotHide() { assertEquals(4, lockLeft("25:08")); assertEquals(4, lockLeft("70K views")); assertEquals(4, lockLeft("1 year ago")) }
    @Test fun lockupKeynoteHidesOnlyItsCard() { assertEquals(3, lockLeft("keynote")) }

    /** [SYNTHETIC lockup]: the collaborators sheet of the real search card, attached where a lockup keeps its channel part (onTap / commandRuns). RED before GREEN. */
    private fun withSheet(c: JSONObject, where: String): JSONObject {
        val sheet = JSONObject("""{"innertubeCommand":{"showSheetCommand":{"panelLoadingStrategy":{"inlineContent":{"sheetViewModel":{"header":{"panelHeaderViewModel":{"title":{"content":"Collaborators SHEETWORD"}}},"content":{"listViewModel":{"listItems":[{"listItemViewModel":{"title":{"content":"Other Channel SHEETWORD2"}}}]}}}}}}}}""")
        val part = JSONObject(c.toString()).also { x ->
            val p = x.getJSONObject("metadata").getJSONObject("lockupMetadataViewModel").getJSONObject("metadata").getJSONObject("contentMetadataViewModel")
                .getJSONArray("metadataRows").getJSONObject(0).getJSONArray("metadataParts").getJSONObject(0)
            if (where == "onTap") p.getJSONObject("text").put("onTap", sheet) else p.getJSONObject("text").put("commandRuns", JSONArray().put(JSONObject().put("onTap", sheet)))
        }
        return part
    }
    @Test fun aSheetUnderOnTapOfAMetadataPartIsNotATitle() { assertEquals(4, lockLeft("sheetword", lockups.map { withSheet(it, "onTap") })) }
    @Test fun aSheetUnderCommandRunsOfAMetadataPartIsNotATitle() { assertEquals(4, lockLeft("sheetword2", lockups.map { withSheet(it, "commandRuns") })) }

    // ---- README: title or channel only, not the description
    private fun vr(desc: String) = """{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"Plain title"}]},"ownerText":{"runs":[{"text":"Chan"}]},
        "descriptionSnippet":{"runs":[{"text":"$desc"}]},"detailedMetadataSnippets":[{"snippetText":{"runs":[{"text":"$desc"}]}}],
        "badges":[{"metadataBadgeRenderer":{"label":"$desc"}}],"thumbnailOverlays":[{"thumbnailOverlayTimeStatusRenderer":{"text":{"simpleText":"$desc"}}}],
        "menu":{"menuRenderer":{"items":[{"menuNavigationItemRenderer":{"text":{"runs":[{"text":"$desc"}]}}}]}}}}"""
    @Test fun descriptionSnippetBadgeOverlayAndMenuOfAVideoRendererDoNotMatch() {
        cfg(Config(keywords = listOf("descword")))
        val o = JsonFilter.process("""{"contents":{"a":[${vr("has descword inside")}]}}""")
        assertTrue("README: only title or channel match; description/badge/overlay/menu text is not matched", o.contains("videoRenderer"))
    }
    @Test fun theTitleAndChannelOfTheSameShapeStillMatch() {
        cfg(Config(keywords = listOf("plain title")))
        assertFalse(JsonFilter.process("""{"contents":{"a":[${vr("x")}]}}""").contains("videoRenderer"))
        cfg(Config(keywords = listOf("chan")))
        assertFalse(JsonFilter.process("""{"contents":{"a":[${vr("x")}]}}""").contains("videoRenderer"))
    }
}
