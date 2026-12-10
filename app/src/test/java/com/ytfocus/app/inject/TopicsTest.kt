package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TopicsTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg(vararg t: Topic) = Topics.compile(Config(hideShorts = false, hideMixes = false, hidePlaylist = false), t.toList())
    private fun feed(vararg v: Pair<String, String>): String {
        val items = v.joinToString(",") { (title, ch) ->
            """{"videoRenderer":{"title":{"runs":[{"text":"$title"}]},"ownerText":{"runs":[{"text":"$ch"}]}}}"""
        }
        return """{"contents":[$items]}"""
    }
    private fun titles(json: String): List<String> {
        val a = JSONObject(json).getJSONArray("contents")
        return (0 until a.length()).map { a.getJSONObject(it).getJSONObject("videoRenderer").getJSONObject("title").getJSONArray("runs").getJSONObject(0).getString("text") }
    }
    private fun run(c: Config, json: String): List<String> {
        FilterConfig.update(c); return titles(JsonFilter.process(json))
    }

    @Test fun jsonRoundTrip() {
        val l = listOf(Topic("Code", true, true, listOf("kotlin", "=rust"), listOf("Fireship")), Topic("Games", false, false))
        assertEquals(l, Topics.fromJson(Topics.toJson(l)))
        assertTrue(Topics.fromJson("garbage").isEmpty())
    }
    @Test fun hideTopicKeywordAndChannel() {
        val c = cfg(Topic("Games", false, true, listOf("minecraft"), listOf("Noisy Channel")))
        val out = run(c, feed("Minecraft hay" to "A"))
        assertTrue(out.isEmpty())
        val out2 = run(c, feed("Học Kotlin" to "Noisy Channel", "Học Kotlin" to "Other", "Tin tuc" to "Noisy Channels"))
        assertEquals(listOf("Học Kotlin", "Tin tuc"), out2)
    }
    @Test fun showOnlyKeepsMatches() {
        val c = cfg(Topic("Code", true, true, listOf("kotlin"), listOf("Fireship")))
        val out = run(c, feed("Kotlin basics" to "X", "Cat video" to "Y", "Cat video" to "FIRESHIP", "Cat video" to "fireship"))
        assertEquals(listOf("Kotlin basics", "Cat video", "Cat video"), out)
    }
    @Test fun disabledTopicDoesNothing() {
        val c = cfg(Topic("Code", true, false, listOf("kotlin")))
        assertEquals(2, run(c, feed("a" to "b", "c" to "d")).size)
    }
    @Test fun hideBeatsShow() {
        val c = cfg(Topic("Code", true, true, listOf("kotlin")), Topic("Spoilers", false, true, listOf("spoiler")))
        assertEquals(listOf("Kotlin basics"), run(c, feed("Kotlin basics" to "x", "Kotlin spoiler" to "x", "Other" to "x")))
    }

    @org.junit.Test fun presetIdSurvivesJson() {
        val l = Topics.fromJson(Topics.toJson(listOf(Topic("Game", false, true, listOf("a"), emptyList(), "games"), Topic("x"))))
        org.junit.Assert.assertEquals("games", l[0].preset)
        org.junit.Assert.assertEquals("", l[1].preset)
    }
}
