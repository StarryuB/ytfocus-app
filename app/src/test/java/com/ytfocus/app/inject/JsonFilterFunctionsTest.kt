package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * Behavior tests for the JsonFilter.kt functions no test names: blocksContainer, collectContinuationArrays, emptyStreakStep, fixNonFinite, foldMarks,
 * foldUnicodeNew, hasEmptyCardArray, hasItemLeaf, isInaptGridShelf, isInaptShelf, isListLockup, lockupVideoChannel, nonFinite, titleTextOf.
 * Each test is named after the function it checks. Private ones are reached through JsonFilter.process / norm (what decides them), or by reflection when a
 * direct call is the only clean input (nonFinite, fixNonFinite). SYNTHETIC data. JVM-run on rig-a (kotlinc subset) 2026-12-08: 20/20.
 */
class JsonFilterFunctionsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private val off = Config(hideShorts = false, hideMixes = false, hidePlaylist = false)
    private fun run(c: Config, json: String, exempt: Boolean = false): String { FilterConfig.update(c); return JsonFilter.process(json, exempt) }
    private fun doc(vararg els: String) = """{"contents":[${els.joinToString(",")},{"keep":"KEEPME"}]}"""
    private fun video(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun cp(c: Int) = String(Character.toChars(c))

    // ---------------- foldMarks ----------------

    @Test fun foldMarks_dropsAccentsAfterLatinGreekCyrillicAndKeepsThemAfterOtherScripts() {
        assertEquals("a", JsonFilter.norm("a\u0301"))
        assertEquals("\u03b1", JsonFilter.norm("\u03b1\u0301"))
        assertEquals("\u0430", JsonFilter.norm("\u0430\u0301"))
        assertEquals("a non-letter base loses its mark", "1", JsonFilter.norm("1\u0301"))
        assertEquals("a mark with no base is dropped", "x", JsonFilter.norm("\u0301x"))
        assertEquals("Thai: the vowel mark is part of the letter", "\u0e01\u0e31", JsonFilter.norm("\u0e01\u0e31"))
    }

    @Test fun foldMarks_capsAKeptMarkRunAtSixteen() {
        val s = "\u0e01" + "\u0e31".repeat(17)
        val out = JsonFilter.norm(s)
        assertEquals(1 + 16, out.codePointCount(0, out.length))
        assertEquals(1 + 16, JsonFilter.norm("\u0e01" + "\u0e31".repeat(16)).length)
    }

    // ---------------- foldUnicodeNew ----------------

    @Test fun foldUnicodeNew_mapsTheOutlinedLettersDigitsAndA7F1() {
        assertEquals("s", JsonFilter.norm("\uA7F1"))
        assertEquals("a", JsonFilter.norm(cp(0x1CCD6)))
        assertEquals("z", JsonFilter.norm(cp(0x1CCEF)))
        assertEquals("0", JsonFilter.norm(cp(0x1CCF0)))
        assertEquals("9", JsonFilter.norm(cp(0x1CCF9)))
        assertEquals("abc9", JsonFilter.norm(cp(0x1CCD6) + "b" + cp(0x1CCD8) + cp(0x1CCF9)))
        assertEquals("text with none of them is unchanged", "plain text 12", JsonFilter.norm("Plain Text 12"))
    }

    // ---------------- blocksContainer ----------------

    @Test fun blocksContainer_judgesHideRulesOnlyAndIgnoresShowOnly() {
        val bl = JsonFilter.Blocker(Config(keywords = listOf("bad"), hideChannels = listOf("Chan"), showKeywords = listOf("tinh")))
        assertTrue(bl.blocksContainer("bad x", ""))
        assertTrue(bl.blocksContainer("", "chan"))
        assertTrue(bl.blocksContainer("fine", "bad channel"))
        assertFalse("nothing to judge", bl.blocksContainer("", ""))
        assertFalse("show-only does not hide a container", bl.blocksContainer("good", ""))
        assertTrue("the card rule does (contrast)", bl.blocks("good", ""))
        assertFalse("a channel rule is for the channel side only", bl.blocksContainer("chan", ""))
    }

    // ---------------- titleTextOf ----------------

    @Test fun titleTextOf_keepsTitleAndChannelSeparateSoAPhraseNeverSpansBoth() {
        val card = """{"videoRenderer":{"title":{"simpleText":"nice"},"ownerText":{"runs":[{"text":"BadChan"}]}}}"""
        assertTrue("each side alone matches", !run(Config(keywords = listOf("nice")), doc(card)).contains("BadChan"))
        assertTrue(!run(Config(keywords = listOf("badchan")), doc(card)).contains("BadChan"))
        assertTrue("a phrase over title + channel does not match", run(Config(keywords = listOf("nice badchan")), doc(card)).contains("BadChan"))
    }

    @Test fun titleTextOf_readsTheTitleOfALockupAndNotItsViewsRow() {
        fun lockup(row1: String) = """{"lockupViewModel":{"contentId":"ID1","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","metadata":{"lockupMetadataViewModel":{"title":{"content":"nice title"},"metadata":{"contentMetadataViewModel":{"metadataRows":[{"metadataParts":[{"text":{"content":"SomeChan"}}]},{"metadataParts":[{"text":{"content":"$row1"}}]}]}}}}}}"""
        assertFalse(run(Config(keywords = listOf("nice")), doc(lockup("1M views"))).contains("ID1"))
        assertTrue("the views row is not the title", run(Config(keywords = listOf("views")), doc(lockup("1M views"))).contains("ID1"))
    }

    // ---------------- lockupVideoChannel ----------------

    private fun lockupOf(type: String, vararg parts: String, rows2: String = "1M views") =
        """{"lockupViewModel":{"contentId":"ID2","contentType":"$type","metadata":{"lockupMetadataViewModel":{"title":{"content":"neutral"},"metadata":{"contentMetadataViewModel":{"metadataRows":[{"metadataParts":[${parts.joinToString(",") { """{"text":{"content":"$it"}}""" }}]},{"metadataParts":[{"text":{"content":"$rows2"}}]}]}}}}}}"""
    private val hideBadChan = Config(hideShorts = false, hideMixes = false, hidePlaylist = false, hideChannels = listOf("BadChan"))

    @Test fun lockupVideoChannel_readsTheFirstPartOfTheFirstRowForVideoPlaylistAndCourse() {
        for (t in listOf("LOCKUP_CONTENT_TYPE_VIDEO", "LOCKUP_CONTENT_TYPE_PLAYLIST", "LOCKUP_CONTENT_TYPE_COURSE"))
            assertFalse(t, run(hideBadChan, doc(lockupOf(t, "BadChan", "Danh sach"))).contains("ID2"))
    }

    @Test fun lockupVideoChannel_ignoresPodcastMovieOtherPartsAndOtherRows() {
        assertTrue(run(hideBadChan, doc(lockupOf("LOCKUP_CONTENT_TYPE_PODCAST", "BadChan"))).contains("ID2"))
        assertTrue(run(hideBadChan, doc(lockupOf("LOCKUP_CONTENT_TYPE_MOVIE", "BadChan"))).contains("ID2"))
        assertTrue("second part of row 0 is not the channel", run(hideBadChan, doc(lockupOf("LOCKUP_CONTENT_TYPE_VIDEO", "Other", "BadChan"))).contains("ID2"))
        assertTrue("row 1 is views and age", run(hideBadChan, doc(lockupOf("LOCKUP_CONTENT_TYPE_VIDEO", "Other", rows2 = "BadChan"))).contains("ID2"))
        assertTrue("an empty first part gives no channel", run(hideBadChan, doc(lockupOf("LOCKUP_CONTENT_TYPE_VIDEO", ""))).contains("ID2"))
    }

    // ---------------- isListLockup ----------------

    private fun listLockup(type: String, id: String) = """{"lockupViewModel":{"contentId":"$id","contentType":"$type"}}"""

    @Test fun isListLockup_followsHidePlaylistForListsAndHideMixesForRdIds() {
        val c = Config(hideShorts = false, hideMixes = false, hidePlaylist = true)
        for (t in listOf("LOCKUP_CONTENT_TYPE_PLAYLIST", "LOCKUP_CONTENT_TYPE_COURSE", "LOCKUP_CONTENT_TYPE_PODCAST"))
            assertFalse(t, run(c, doc(listLockup(t, "PLX"))).contains("PLX"))
        assertTrue("a Mix id is the Mix switch, not the playlist one", run(c, doc(listLockup("LOCKUP_CONTENT_TYPE_PLAYLIST", "RDX"))).contains("RDX"))
        assertTrue("a video lockup is not a list", run(c, doc(listLockup("LOCKUP_CONTENT_TYPE_VIDEO", "PLX"))).contains("PLX"))
        val m = Config(hideShorts = false, hideMixes = true, hidePlaylist = false)
        assertFalse(run(m, doc(listLockup("LOCKUP_CONTENT_TYPE_PLAYLIST", "RDX"))).contains("RDX"))
        assertTrue(run(m, doc(listLockup("LOCKUP_CONTENT_TYPE_PLAYLIST", "PLX"))).contains("PLX"))
    }

    @Test fun isListLockup_showOnlyExemptionSparesPlaylistsButNotMixes() {
        val c = Config(hideShorts = false, hideMixes = true, hidePlaylist = true)
        assertTrue(run(c, doc(listLockup("LOCKUP_CONTENT_TYPE_PLAYLIST", "PLX")), exempt = true).contains("PLX"))
        assertFalse(run(c, doc(listLockup("LOCKUP_CONTENT_TYPE_PLAYLIST", "RDX")), exempt = true).contains("RDX"))
        val rich = """{"richItemRenderer":{"content":${listLockup("LOCKUP_CONTENT_TYPE_PLAYLIST", "PLX")}}}"""
        assertFalse(run(c, doc(rich)).contains("PLX"))
        assertTrue(run(c, doc(rich), exempt = true).contains("PLX"))
    }

    // ---------------- isInaptShelf / isInaptGridShelf ----------------

    private val inapt = Config(hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = true)
    private fun shelf(title: String? = null, subtitle: String? = null): String {
        val parts = arrayListOf(""""marker":"SHELF"""")
        if (title != null) parts.add(""""title":{"simpleText":"$title"}""")
        if (subtitle != null) parts.add(""""subtitle":{"simpleText":"$subtitle"}""")
        return """{"shelfRenderer":{${parts.joinToString(",")}}}"""
    }
    private fun grid(headline: String?) =
        if (headline == null) """{"gridShelfViewModel":{"marker":"GRID"}}"""
        else """{"gridShelfViewModel":{"marker":"GRID","header":{"sectionHeaderViewModel":{"headline":{"content":"$headline"}}}}}"""

    @Test fun isInaptShelf_dropsPeopleAlsoLatestFromAndSubtitleMatchesWhenTheSwitchIsOn() {
        assertFalse(run(inapt, doc(shelf(title = "People also watched"))).contains("SHELF"))
        assertFalse(run(inapt, doc(shelf(title = "Topic", subtitle = "People also search for"))).contains("SHELF"))
        assertFalse(run(inapt, doc(shelf(title = "Latest from Someone"))).contains("SHELF"))
        assertFalse("Vietnamese, compared on norm()", run(inapt, doc(shelf(title = "M\u1edbi nh\u1ea5t t\u1eeb K\u00eanh"))).contains("SHELF"))
        assertTrue(run(inapt, doc(shelf(title = "Shelf A"))).contains("SHELF"))
        assertTrue("an unrelated subtitle keeps it", run(inapt, doc(shelf(title = "Shelf A", subtitle = "about cats"))).contains("SHELF"))
        assertTrue("switch off keeps it", run(off, doc(shelf(title = "People also watched"))).contains("SHELF"))
    }

    @Test fun isInaptGridShelf_readsTheSectionHeaderHeadline() {
        assertFalse(run(inapt, doc(grid("People also ask"))).contains("GRID"))
        assertTrue(run(inapt, doc(grid("Trending now"))).contains("GRID"))
        assertTrue("no header, no match", run(inapt, doc(grid(null))).contains("GRID"))
        assertTrue("switch off keeps it", run(off, doc(grid("People also ask"))).contains("GRID"))
    }

    // ---------------- hasEmptyCardArray ----------------

    private fun bad() = """{"richItemRenderer":{"content":{"videoRenderer":{"title":{"simpleText":"badword"}}}}}"""
    private val kw = Config(keywords = listOf("badword"), hideShorts = false, hideMixes = false, hidePlaylist = false)

    @Test fun hasEmptyCardArray_dropsAFeedShelfWhoseCardsAllWentButKeepsOneThatWasEmptyOrHasSurvivors() {
        val reel = """{"reelShelfRenderer":{"marker":"REEL","items":[{"reelItemRenderer":{"headline":{"simpleText":"badword"}}}]}}"""
        val rich = """{"richShelfRenderer":{"marker":"RICH","contents":[${bad()}]}}"""
        val gridShelf = """{"gridShelfViewModel":{"marker":"GRID","contents":[${bad()}]}}"""
        val sec = """{"richSectionRenderer":{"content":{"richShelfRenderer":{"marker":"SEC","contents":[${bad()}]}}}}"""
        for (m in listOf("REEL" to reel, "RICH" to rich, "GRID" to gridShelf, "SEC" to sec)) {
            val out = run(kw, doc(m.second))
            assertFalse(m.first, out.contains(m.first)); assertTrue(out.contains("KEEPME"))
        }
        val already = """{"richShelfRenderer":{"marker":"WASEMPTY","contents":[]}}"""
        assertTrue("a shelf that was empty before is not ours to drop", run(kw, doc(already, bad())).contains("WASEMPTY"))
        val mixed = """{"richShelfRenderer":{"marker":"MIXED","contents":[${bad()},{"richItemRenderer":{"content":{"videoRenderer":{"title":{"simpleText":"fine"}}}}}]}}"""
        assertTrue(run(kw, doc(mixed)).contains("MIXED"))
    }

    // ---------------- emptyStreakStep / hasItemLeaf / collectContinuationArrays ----------------

    private val cont = """{"continuationItemRenderer":{"token":"T"}}"""
    private fun page(vararg items: String) = """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[${items.joinToString(",")}]}}]}"""
    private fun cut(c: Config, json: String): Boolean = !run(c, json).contains("continuationItemRenderer")
    private val dead = video("badword")

    @Test fun emptyStreakStep_cutsTheContinuationAfterFiveEmptiedPagesAndKeepsCuttingAfter() {
        FilterConfig.update(kw); JsonFilter.resetEmptyStreak()
        repeat(JsonFilter.EMPTY_STREAK_MAX) { assertFalse("page ${it + 1} keeps its token", cut(kw, page(dead, cont))) }
        assertTrue("page 6 loses it", cut(kw, page(dead, cont)))
        assertTrue("and the ones after", cut(kw, page(dead, cont)))
    }

    @Test fun emptyStreakStep_aShowOnlyFeedGetsTheLongerLimit() {
        val show = Config(showKeywords = listOf("zzz"), hideShorts = false, hideMixes = false, hidePlaylist = false)
        JsonFilter.resetEmptyStreak()
        repeat(JsonFilter.SHOW_EMPTY_STREAK_MAX) { assertFalse("page ${it + 1}", cut(show, page(video("other"), cont))) }
        assertTrue(cut(show, page(video("other"), cont)))
    }

    @Test fun emptyStreakStep_aSurvivingCardAFirstPageOrAnUntouchedPageStartsOrHoldsTheCount() {
        JsonFilter.resetEmptyStreak()
        repeat(4) { cut(kw, page(dead, cont)) }
        assertFalse(cut(kw, page(dead, video("fine"), cont)))      /* a card survived: back to 0 */
        repeat(JsonFilter.EMPTY_STREAK_MAX) { assertFalse(cut(kw, page(dead, cont))) }
        assertTrue(cut(kw, page(dead, cont)))

        JsonFilter.resetEmptyStreak()
        repeat(4) { cut(kw, page(dead, cont)) }
        run(kw, """{"contents":[$dead]}""")                         /* no continuationItems in the text: starts over */
        repeat(JsonFilter.EMPTY_STREAK_MAX) { assertFalse(cut(kw, page(dead, cont))) }
        assertTrue(cut(kw, page(dead, cont)))

        JsonFilter.resetEmptyStreak()
        repeat(12) { assertFalse("nothing to filter is not a filtered-out page", cut(kw, page(cont))) }
        repeat(JsonFilter.EMPTY_STREAK_MAX) { assertFalse(cut(kw, page(dead, cont))) }
        assertTrue(cut(kw, page(dead, cont)))
    }

    @Test fun hasItemLeaf_anyItemKindDeepInsideASurvivorCountsAsASurvivor() {
        val nested = """{"richItemRenderer":{"content":{"videoRenderer":{"title":{"simpleText":"fine"}}}}}"""
        for (leaf in listOf(nested, """{"reelItemRenderer":{"headline":{"simpleText":"fine"}}}""", """{"channelRenderer":{"title":{"simpleText":"fine"}}}""", """{"compactRadioRenderer":{"title":{"simpleText":"fine"}}}""")) {
            JsonFilter.resetEmptyStreak()
            repeat(JsonFilter.EMPTY_STREAK_MAX + 2) { assertFalse(leaf, cut(kw, page(dead, leaf, cont))) }
        }
        JsonFilter.resetEmptyStreak()
        repeat(JsonFilter.EMPTY_STREAK_MAX) { assertFalse(cut(kw, page(dead, """{"messageRenderer":{"text":"no items"}}""", cont))) }
        assertTrue("a non-card element is not a survivor", cut(kw, page(dead, """{"messageRenderer":{"text":"no items"}}""", cont)))
    }

    @Test fun collectContinuationArrays_cutsEveryContinuationItemsArrayOfTheAnswerAndOneSurvivorSavesAll() {
        fun two(a: String, b: String) = """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[$a]}},{"reloadContinuationItemsCommand":{"continuationItems":[$b]}}]}"""
        JsonFilter.resetEmptyStreak()
        repeat(JsonFilter.EMPTY_STREAK_MAX) { run(kw, two("$dead,$cont", "$dead,$cont")) }
        val out = run(kw, two("$dead,$cont", "$dead,$cont"))
        assertFalse("both arrays lose the token", out.contains("continuationItemRenderer"))
        JsonFilter.resetEmptyStreak()
        repeat(JsonFilter.EMPTY_STREAK_MAX + 2) {
            assertTrue("a card in the other array keeps the tokens", run(kw, two("$dead,$cont", "${video("fine")},$cont")).contains("continuationItemRenderer"))
        }
    }

    // ---------------- nonFinite / fixNonFinite ----------------

    private fun priv(name: String, vararg types: Class<*>): java.lang.reflect.Method =
        JsonFilter::class.java.getDeclaredMethod(name, *types).also { it.isAccessible = true }

    @Test fun nonFinite_isTrueOnlyForNaNAndInfiniteDoublesAndFloats() {
        val m = priv("nonFinite", Any::class.java)
        fun nf(v: Any?) = m.invoke(JsonFilter, v) as Boolean
        assertTrue(nf(Double.NaN)); assertTrue(nf(Double.POSITIVE_INFINITY)); assertTrue(nf(Double.NEGATIVE_INFINITY))
        assertTrue(nf(Float.NaN)); assertTrue(nf(Float.POSITIVE_INFINITY))
        assertFalse(nf(1.5)); assertFalse(nf(0.0)); assertFalse(nf(Float.MAX_VALUE)); assertFalse(nf(7)); assertFalse(nf(7L))
        assertFalse(nf("NaN")); assertFalse(nf(null))
    }

    @Test fun fixNonFinite_writesZeroForEveryNonFiniteNumberInArraysAndObjectsAtAnyDepth() {
        val m = priv("fixNonFinite", Any::class.java, Int::class.javaPrimitiveType!!)
        /* JVM org.json refuses NaN/Infinity in constructors and put (Android keeps them), so the fixture is built with
           finite placeholders and the non-finite values are injected straight into JSONArray.myArrayList / JSONObject.map. */
        val listField = JSONArray::class.java.getDeclaredField("myArrayList").also { it.isAccessible = true }
        val mapField = JSONObject::class.java.getDeclaredField("map").also { it.isAccessible = true }
        fun setArr(a: JSONArray, i: Int, v: Any) { @Suppress("UNCHECKED_CAST") val l = listField.get(a) as java.util.ArrayList<Any?>; l[i] = v }
        fun setObj(o: JSONObject, k: String, v: Any) { @Suppress("UNCHECKED_CAST") val mp = mapField.get(o) as java.util.HashMap<String, Any?>; mp[k] = v }
        val innermost = JSONArray(listOf(0.0)); setArr(innermost, 0, Double.NEGATIVE_INFINITY)
        val inner = JSONArray(listOf(0.0, "s", innermost)); setArr(inner, 0, Double.NaN)
        val arr = JSONArray(listOf(1, 0.0, inner)); setArr(arr, 1, Double.POSITIVE_INFINITY)
        m.invoke(JsonFilter, arr, 0)
        assertEquals("[1,0,[0,\"s\",[0]]]", arr.toString())
        val cArr = JSONArray(listOf(0.0)); setArr(cArr, 0, Float.POSITIVE_INFINITY)
        val obj = JSONObject(mapOf("a" to 0.0, "b" to JSONObject(mapOf("c" to cArr)), "ok" to 2.5)); setObj(obj, "a", Double.NaN)
        m.invoke(JsonFilter, obj, 0)
        assertEquals(0, obj.get("a")); assertEquals(0, obj.getJSONObject("b").getJSONArray("c").get(0)); assertEquals(2.5, obj.getDouble("ok"), 0.0)
        val deep = JSONArray(listOf(0.0)); setArr(deep, 0, Double.NaN)
        m.invoke(JsonFilter, deep, JsonFilter.MAX_WALK_DEPTH + 2)
        assertTrue("past the depth guard nothing is touched", (deep.opt(0) as Double).isNaN())
        m.invoke(JsonFilter, deep, JsonFilter.MAX_WALK_DEPTH + 1)
        assertEquals(0, deep.get(0))
    }
}
