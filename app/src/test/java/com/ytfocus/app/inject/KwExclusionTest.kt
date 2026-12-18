package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

class KwExclusionTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    /* raw text, so the matcher builds both forms like the page does */
    private fun m(kw: String, text: String) = JsonFilter.Kw(kw).matches(text)
    @Test fun exclusionBlocksMatch() {
        assertTrue(m("=game !nba", "Gameplay and game tips"))
        assertFalse(m("=game !nba", "NBA finals game 7 highlights"))
    }
    @Test fun exclusionIsAccentInsensitive() {
        assertFalse(m("=hoc !vien", "Học viện cảnh sát"))
        assertTrue(m("=hoc !vien", "Học Python"))
        /* re-pinned 2026-12-17: an accented exclusion keeps its own accents, so "!viện" no longer fires on the
           unaccented "vien"; the unaccented "!vien" above still does. The negative keeps the accented form honest. */
        assertTrue(m("=hoc !viện", "Hoc vien cong nghe"))
        assertFalse("the accented exclusion must still fire on the accented text", m("=hoc !viện", "Học viện cảnh sát"))
    }
    @Test fun multipleExclusions() {
        assertFalse(m("=game !nba !nfl", "NFL game recap"))
        assertTrue(m("=game !nba !nfl", "game dev diary"))
    }
    @Test fun plainKeywordsUnchanged() {
        assertTrue(m("lap trinh", "Học lập trình"))
        assertTrue(m("^soc", "Sốc! tin nóng"))
        assertTrue(m("=soc", "chăm sóc da"))
    }
    @Test fun presetsKeepCuratedExclusions() {
        val kws = Presets.all.flatMap { it.keywords }
        assertTrue(kws.any { " !" in it })
    }
    @Test fun wordExclusionRespectsBoundaries() {
        assertTrue(m("=game !=nba", "Game Show Shenanigans (Wnba fans)"))
        assertFalse(m("=game !=nba", "NBA-Finals game 7"))
        assertTrue(m("=game !=a", "Game on"))
        assertFalse(m("=game !=a", "a game"))
    }
    @Test fun fullWidthMarkerAndLeadingBang() {
        assertFalse(m("=game \uFF01nba", "Game nba"))
        assertTrue(m("=game \uFF01nba", "Game dev"))
        assertTrue(m("=game !\uFF1Dnba", "Game wnba"))
        assertTrue(JsonFilter.Kw("!nba").phrase.isEmpty())
    }
    @Test fun invisibleCharsAroundMarkers() {
        assertFalse(m("=game !\u200b=nba", "NBA-Finals game"))
        assertTrue(m("=game !\u200b=nba", "game wnba"))
        assertTrue(m("\u200b=c", "Learn C now"))
        assertFalse(m("\u200b=c", "Cooking"))
        assertFalse(m("=game\u2028!nba", "game nba"))
        assertFalse(m("=game\uFEFF!nba", "game nba")) /* FEFF is stripped: "game!nba" is one literal keyword, no exclusion */
    }
}
