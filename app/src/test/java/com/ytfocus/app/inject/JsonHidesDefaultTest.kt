package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * lane/json-hides-default. NOT COMPILED, NOT RUN (gradle paused). The DEFAULT Config() (nothing set by the test) drives each JsonFilter rule on the fixtures
 * in tests/fixtures: a marker that the rule removes is present in the input, gone with the defaults, and kept again when ONLY that toggle is switched off
 * (the other defaults stay on). Counting a marker string is a coarse oracle on purpose: it shares no code with JsonFilter.
 *
 * Evidence per toggle: REAL = a captured youtubei answer (tests/fixtures/json-corpus), SYNTH = a hand-built fixture or inline JSON.
 *  hideShorts    REAL  api-mob-search, api-desk-search, api-desk-next, real-ch-MKBHD (shortsLockupViewModel)
 *  hidePlaylist  REAL  real-ch-3Blue1Brown-c1 (gridPlaylistRenderer), real-ch-3Blue1Brown (PLAYLIST/COURSE/PODCAST lockups)
 *  hideMixes     SYNTH synthetic-kinds (compactRadioRenderer; no real capture holds a Mix card)
 *  hideEndscreen REAL  api-mob-next, api-desk-next (playerOverlays.playerOverlayRenderer.endScreen, through processInitialData)
 *  disableAutoplay REAL wire-watch-autoplay, api-desk-next (autoplay, through processInitialData)
 *  hideEndcards, and the player-response side of hideEndscreen / disableAutoplay: SYNTH inline JSON through processPlayer (no real ytInitialPlayerResponse fixture)
 *  hideInaptShelves: default is OFF (Config.hideInaptShelves = false): the test pins that the default KEEPS the shelves (SYNTH synthetic-shelves) and that the switch removes them.
 * Not covered here: the CSS-class side of these toggles (default-matrix-test.js) and keyword rules.
 */
class JsonHidesDefaultTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private fun gz(f: String) = GZIPInputStream(File("../tests/fixtures/json-corpus/$f.json.gz").inputStream()).readBytes().toString(Charsets.UTF_8)
    private fun count(s: String, marker: String) = Regex(Regex.escape(marker)).findAll(s).count()
    private fun countRe(s: String, re: String) = Regex(re).findAll(s).count()
    /** the defaults, with only [field] switched off */
    private fun onlyOff(field: String): Config = Config.with(Config(), field, false)

    private fun apiHides(file: String, marker: String, toggle: String) {
        /* count "marker": key occurrences only: real captures also name the renderer in responseContext...preloadMessageNames
           (a string array, not a card), and those strings stay after every card is removed */
        val keyMarker = "$marker:"
        val input = gz(file); val n = count(input, keyMarker)
        assertTrue("$file must hold the marker $marker (fixture check), has $n", n > 0)
        FilterConfig.update(Config())
        val def = count(JsonFilter.process(input), keyMarker)
        assertEquals("$file: defaults must remove every $marker ($toggle is on by default)", 0, def)
        FilterConfig.update(onlyOff(toggle))
        val off = count(JsonFilter.process(input), keyMarker)
        assertEquals("$file: only $toggle off keeps all $marker", n, off)
    }

    @Test fun defaultsHideShortsOnRealAnswers() {
        assertTrue("hideShorts is on by default", Config().hideShorts)
        for (f in listOf("api-mob-search", "api-desk-search", "api-desk-next", "real-ch-MKBHD")) apiHides(f, "\"shortsLockupViewModel\"", "hideShorts")
    }

    @Test fun defaultsHidePlaylistsOnRealAnswers() {
        assertTrue("hidePlaylist is on by default", Config().hidePlaylist)
        apiHides("real-ch-3Blue1Brown-c1", "\"gridPlaylistRenderer\"", "hidePlaylist")
        val input = gz("real-ch-3Blue1Brown"); val re = "LOCKUP_CONTENT_TYPE_(PLAYLIST|COURSE|PODCAST)"; val n = countRe(input, re)
        assertTrue("fixture holds list lockups ($n)", n > 0)
        FilterConfig.update(Config())
        assertEquals("defaults remove every list lockup", 0, countRe(JsonFilter.process(input), re))
        FilterConfig.update(onlyOff("hidePlaylist"))
        assertEquals("only hidePlaylist off keeps them", n, countRe(JsonFilter.process(input), re))
    }

    @Test fun defaultsHideMixesOnTheSyntheticKinds() {
        assertTrue("hideMixes is on by default", Config().hideMixes)
        apiHides("synthetic-kinds", "\"compactRadioRenderer\"", "hideMixes")
    }

    @Test fun inaptShelvesAreOffByDefaultAndTheSwitchRemovesThem() {
        assertFalse("hideInaptShelves is OFF by default", Config().hideInaptShelves)
        val input = gz("synthetic-shelves"); val n = count(input, "\"shelfRenderer\"")
        assertTrue("fixture holds shelves ($n)", n > 0)
        FilterConfig.update(Config())
        assertEquals("the default keeps every shelf (hideInaptShelves is off)", n, count(JsonFilter.process(input), "\"shelfRenderer\""))
        FilterConfig.update(Config(hideInaptShelves = true))
        assertTrue("the switch on removes at least one shelf", count(JsonFilter.process(input), "\"shelfRenderer\"") < n)
    }

    private fun initialData(file: String, marker: String, toggle: String) {
        val raw = if (file == "wire-watch-autoplay") File("../tests/fixtures/wire-watch-autoplay.json").readText(Charsets.UTF_8) else gz(file)
        /* wire-watch-autoplay wraps two real wire captures under $.mob and $.desk; processInitialData takes ONE document,
           so feed it each capture on its own. The wrapper has no top-level contents/playerOverlays, so stripAutoplay
           passed it through untouched - the 6 of 6 left this test read from birth was the wrapper, not a product gap.
           Every "autoplay" key sits under contents.(single|two)ColumnWatchNextResults or
           playerOverlays.playerOverlayRenderer (verified on the fixture), the two paths stripAutoplay removes. */
        val wrapped = runCatching { JSONObject(raw) }.getOrNull()
        val docs = if (wrapped != null && wrapped.has("mob") && wrapped.has("desk")) listOf("mob", "desk").map { wrapped.getJSONObject(it).toString() } else listOf(raw)
        val n = docs.sumOf { count(it, marker) }
        assertTrue("$file must hold $marker, has $n", n > 0)
        FilterConfig.update(Config())
        val def = docs.sumOf { count(JsonFilter.processInitialData(it), marker) }
        assertTrue("$file: defaults must remove some $marker ($def of $n left)", def < n)
        FilterConfig.update(onlyOff(toggle))
        assertEquals("$file: only $toggle off keeps all $marker", n, docs.sumOf { count(JsonFilter.processInitialData(it), marker) })
    }

    @Test fun defaultsDropTheEndScreenOfAWatchAnswer() {
        assertTrue("hideEndscreen is on by default", Config().hideEndscreen)
        for (f in listOf("api-mob-next", "api-desk-next")) {
            val input = gz(f); val n = count(input, "\"endScreen\"")
            assertTrue("$f holds endScreen", n > 0)
            FilterConfig.update(Config())
            assertEquals("$f: defaults drop endScreen", 0, count(JsonFilter.processInitialData(input), "\"endScreen\""))
            FilterConfig.update(onlyOff("hideEndscreen"))
            assertEquals("$f: only hideEndscreen off keeps it", n, count(JsonFilter.processInitialData(input), "\"endScreen\""))
        }
    }

    @Test fun defaultsDropAutoplayOfAWatchAnswer() {
        assertTrue("disableAutoplay is on by default", Config().disableAutoplay)
        initialData("wire-watch-autoplay", "\"autoplay\"", "disableAutoplay")
        initialData("api-desk-next", "\"autoplay\"", "disableAutoplay")
    }

    @Test fun defaultsStripThePlayerResponse() {
        val input = """{"videoDetails":{"videoId":"abcdefghijk"},"endscreen":{"endscreenRenderer":{"elements":[]}},"cards":{"cardCollectionRenderer":{"cards":[]}},"autoplay":{"x":1}}"""
        FilterConfig.update(Config())
        val def = org.json.JSONObject(JsonFilter.processPlayer(input))
        assertTrue("videoDetails stays", def.has("videoDetails"))
        assertFalse("defaults drop endscreen", def.has("endscreen"))
        assertFalse("defaults drop cards", def.has("cards"))
        assertFalse("defaults drop autoplay", def.has("autoplay"))
        for ((toggle, key) in listOf("hideEndscreen" to "endscreen", "hideEndcards" to "cards", "disableAutoplay" to "autoplay")) {
            FilterConfig.update(onlyOff(toggle))
            val o = org.json.JSONObject(JsonFilter.processPlayer(input))
            assertTrue("only $toggle off keeps $key", o.has(key))
            for (other in listOf("endscreen", "cards", "autoplay") - key) assertFalse("only $toggle off still drops $other", o.has(other))
        }
    }
}
