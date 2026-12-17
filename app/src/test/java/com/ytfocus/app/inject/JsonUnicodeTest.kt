package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer

/** Keyword matching on Unicode titles as they arrive in real JSON: NFC/NFD, \uXXXX escapes, surrogate pairs, emoji, case. */
class JsonUnicodeTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun hidden(kw: String, titleJsonLiteral: String): Boolean {
        FilterConfig.update(Config(keywords = listOf(kw)))
        val json = """{"c":[{"videoRenderer":{"title":{"runs":[{"text":"$titleJsonLiteral"}]}}},{"videoRenderer":{"title":{"simpleText":"zzz neutral"}}}]}"""
        val out = JsonFilter.process(json)
        assertTrue("neutral neighbour must stay", out.contains("zzz neutral"))
        return !out.contains("\"runs\"")
    }
    private fun esc(s: String) = s.map { if (it.code > 126) "\\u%04x".format(it.code) else it.toString() }.joinToString("")
    private fun nfd(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)

    @Test fun plainKeywordMatchesAccentedTitle() = assertTrue(hidden("nhac", "Nhạc lofi chill"))
    /* re-pinned 2026-12-17: an accented keyword keeps its accents, so it does not match a plain title; the plain
       keyword still matches the accented one, which the line above keeps. */
    @Test fun accentedKeywordDoesNotMatchPlainTitle() = assertFalse(hidden("nhạc", "NHAC lofi"))
    @Test fun accentedKeywordStillMatchesItsOwnAccents() = assertTrue(hidden("nhạc", "NHẠC lofi"))
    @Test fun nfdTitleNfcKeyword() = assertTrue(hidden(nfc("nhạc"), nfd("Nhạc lofi")))
    @Test fun nfcTitleNfdKeyword() = assertTrue(hidden(nfd("nhạc"), nfc("Nhạc lofi")))
    @Test fun escapedTitle() = assertTrue(hidden("nhạc", esc("Nhạc lofi")))
    @Test fun escapedNfdTitle() = assertTrue(hidden("nhac", esc(nfd("Nhạc lofi"))))
    @Test fun stackedViet() = assertTrue(hidden("tuyet", "Tuyệt vời"))
    @Test fun dStroke() = assertTrue(hidden("đêm", "ĐÊM nay"))
    @Test fun dStrokePlainKeyword() = assertTrue(hidden("dem", "Đêm nay"))
    @Test fun emojiKeyword() = assertTrue(hidden("🎵", "chill 🎵 vibes"))
    @Test fun emojiKeywordEscapedSurrogates() = assertTrue(hidden("🎵", "chill \\ud83c\\udfb5 vibes"))
    @Test fun emojiInTitleDoesNotBreakWord() = assertTrue(hidden("nhac", "🎵nhạc🎵"))
    @Test fun uppercaseTitle() = assertTrue(hidden("tin tuc", "TIN TỨC 24H"))
    @Test fun fullwidth() = assertTrue(hidden("game", "ｇａｍｅ hay"))
    @Test fun zeroWidthInside() = assertTrue(hidden("game", "ga\\u200bme over"))
    @Test fun nbspSeparator() = assertTrue(hidden("tin tuc", "tin\\u00a0tức"))
    @Test fun turkishDotted() = assertTrue(hidden("istanbul", "İstanbul gezisi"))
    @Test fun cjkKeyword() = assertTrue(hidden("音楽", "最高の音楽 mix"))
    @Test fun koreanKeyword() = assertTrue(hidden("음악", "한국 음악 모음"))
    @Test fun thaiKeyword() = assertTrue(hidden("เพลง", "เพลง ไทย"))
    @Test fun wholeWordNotSubstring() {
        FilterConfig.update(Config(keywords = listOf("=game")))
        val j = """{"c":[{"videoRenderer":{"title":{"simpleText":"gamer life"}}}]}"""
        assertTrue("=game must not hit 'gamer'", JsonFilter.process(j).contains("gamer life"))
    }
    @Test fun noFalsePositive() = assertFalse(hidden("nhac", "Phở bò Hà Nội"))
}
