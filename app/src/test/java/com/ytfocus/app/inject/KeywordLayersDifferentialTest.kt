package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** Differential: JsonFilter must hide exactly the cards injection.js hides. Expected values were MEASURED by running injection.js in jsdom
 *  (SYNTH ytd-video-renderer cards, #video-title + #channel-name; tools/keyword-layers-diff-test.js reproduces them).
 *  README: "=game !nba" = whole word game, unless the TITLE contains nba. The keyword is judged on the title and on the channel separately;
 *  an exclusion is judged on the same text the keyword matched, not on title+channel joined. */
class KeywordLayersDifferentialTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val cards = listOf(Pair("Game night", "NBA Fans"), Pair("NBA highlights", "Game Channel"), Pair("Game night", "Chef"), Pair("NBA game", "Chef"), Pair("Cooking", "Chef"), Pair("Gamer tips", "Chef"), Pair("Night game nba", "Chef"), Pair("The game", "Gamers nba"))
    private val expectedHidden = mapOf(
        "=game !nba" to listOf(true, true, true, false, false, false, false, true),
        "game !nba" to listOf(true, true, true, false, false, true, false, true),
        "=game !=nba" to listOf(true, true, true, false, false, false, false, true),
        "^game !nba" to listOf(true, true, true, false, false, true, false, false),
        "game !=nba" to listOf(true, true, true, false, false, true, false, true),
        "=game" to listOf(true, true, true, true, false, false, true, true)
    )
    private fun q(s: String) = org.json.JSONObject.quote(s)
    @Test fun jsonLayerHidesWhatTheDomLayerHides() {
        val items = cards.mapIndexed { i, c -> "{\"videoRenderer\":{\"videoId\":\"V$i\",\"title\":{\"runs\":[{\"text\":${q(c.first)}}]},\"ownerText\":{\"runs\":[{\"text\":${q(c.second)}}]}}}" }
        val bad = mutableListOf<String>()
        for ((kw, hid) in expectedHidden) {
            FilterConfig.update(Config(keywords = listOf(kw)))
            val out = JsonFilter.processInitialData("{\"contents\":[" + items.joinToString(",") + "]}")
            cards.indices.forEach { i -> if (!out.contains("\"V$i\"") != hid[i]) bad += "$kw | ${cards[i]} | dom hidden=${hid[i]}" }
        }
        assertTrue("JSON and DOM disagree on:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}

