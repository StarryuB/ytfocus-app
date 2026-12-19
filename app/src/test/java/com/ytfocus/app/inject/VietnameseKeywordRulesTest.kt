package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The two keyword rules main still lacked on 2026-12-19, plus the i/y anchor that keeps a rule main already has from
 * being loosened later. Same rows as the new blocks in tools/vi-kw-accent-test.js, which runs the real injection.js
 * in jsdom, so the two layers answer alike.
 *
 * 1. U+FE0E and U+FE0F are presentation, not part of the letter: normExact drops them, so an exact keyword matches a
 *    title with or without the selector. (The folded norm already drops them: they are marks, and it folds marks.)
 * 2. "!" is the exclusion operator only when what follows it holds a letter or a digit; a bang followed by
 *    punctuation alone stays part of the PHRASE, and a bang with nothing after it is dropped.
 * 3. i and y are different letters: "kỹ" does not match "kĩ" and "kĩ" does not match "kỹ".
 *
 * Not verified: JVM (written on a rig without gradle).
 */
class VietnameseKeywordRulesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val cases = listOf(
        /* 1. variation selectors */
        Triple("=Đồng❤", "Đồng❤️", true),
        Triple("=Đồng❤️", "Đồng❤", true),
        Triple("=Đồng❤︎", "Đồng❤️", true),
        Triple("=Đồng❤", "Đồng", false),
        Triple("=Đồng❤️", "Đồng hoa", false),
        Triple("Đồng❤", "Đồng❤️ mọi người", true),
        /* 2. the bang rule */
        Triple("=a !nba !^", "a song", false),
        Triple("=a !nba", "a song", true),
        Triple("=a !nba", "a song nba", false),
        Triple("phim !!", "Phim hay", false),
        Triple("The Vlog That You Guys Waited For !!", "The Vlog That You Guys Waited For !!", true),
        Triple("=a !nba !", "a song", true),
        Triple("phim !½", "Phim hay", true),
        Triple("phim !½", "Phim ½ tập", false),
        Triple("phim !①", "Phim hay", true),
        Triple("phim !①", "Phim ① tập", false),
        /* 3. i and y */
        Triple("=kỹ", "kỹ năng", true),
        Triple("=kỹ", "kĩ năng", false),
        Triple("=kĩ", "kỹ năng", false),
        Triple("kỹ", "kĩ năng", false),
        Triple("ky", "kỹ năng", true),
        Triple("ki", "kĩ năng", true),
    )

    @Test fun keywordRules() {
        for ((kw, title, want) in cases)
            assertEquals("kw=$kw title=$title", want, JsonFilter.Kw(kw).matches(JsonFilter.Hay.of(title)))
    }

    @Test fun normExactDropsVariationSelectors() {
        assertEquals("đồng❤", JsonFilter.normExact("Đồng❤️"))
        assertEquals("đồng❤", JsonFilter.normExact("Đồng❤︎"))
    }

    @Test fun bangJoinsThePhrase() {
        assertEquals("a !^", JsonFilter.Kw("=a !nba !^").phrase)
        assertEquals("phim !!", JsonFilter.Kw("phim !!").phrase)
        assertEquals("a", JsonFilter.Kw("=a !nba !").phrase)
    }
}
