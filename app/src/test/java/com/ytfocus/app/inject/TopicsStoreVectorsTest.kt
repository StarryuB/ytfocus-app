package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/topics-store-vectors. tests/fixtures/topics-store-vectors.json (tools/gen-topics-store-vectors.py): hand-written spec for the Topics store (add, delete, edit, order, Undo by id,
 * cap 100, name 200, ids, duplicates, presets, JSON round trip, unreadable or foreign JSON never overwritten, compile). The JS side (tools/topics-store-vectors-test.js) checks the
 * compiled lists with the real cardBlocked. The 5 s Undo window is UI timing and not covered. Any scenario Kotlin fails is a RED case for the coordinator. NOT run here (no JVM on the rig).
 */
class TopicsStoreVectorsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val fx = JSONObject(File("../tests/fixtures/topics-store-vectors.json").readText())
    private fun strs(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    private fun topic(o: JSONObject, from: Topic = Topic("")) = Topic(
        name = if (o.has("name")) o.getString("name") else from.name, show = if (o.has("show")) o.getBoolean("show") else from.show,
        enabled = if (o.has("enabled")) o.getBoolean("enabled") else from.enabled,
        keywords = if (o.has("keywords")) strs(o.getJSONArray("keywords")) else from.keywords, channels = if (o.has("channels")) strs(o.getJSONArray("channels")) else from.channels,
        preset = if (o.has("preset")) o.getString("preset") else from.preset, id = if (o.has("id")) o.getString("id") else from.id)

    private fun apply(start: String?, ops: JSONArray): String? {
        var cur = start
        for (i in 0 until ops.length()) {
            val o = ops.getJSONObject(i)
            cur = when (o.getString("op")) {
                "append" -> Topics.append(cur, topic(o.getJSONObject("t")))
                "insertAt" -> Topics.insertAt(cur, o.getInt("i"), topic(o.getJSONObject("t")))
                "removeAt" -> Topics.removeAt(cur, o.getInt("i"))
                "replaceAt" -> Topics.replaceAt(cur, o.getInt("i")) { topic(o.getJSONObject("set"), it) }
                "replaceById" -> Topics.replaceById(cur, o.getString("id")) { topic(o.getJSONObject("set"), it) }
                "removeById" -> Topics.removeById(cur, o.getString("id"))
                "removeIfEmpty" -> Topics.removeIfEmpty(cur, o.getInt("i"), o.getString("dn"))
                "removeIfEmptyById" -> Topics.removeIfEmptyById(cur, o.getString("id"), o.getString("dn"))
                "addPreset" -> o.getJSONObject("preset").let { p -> Topics.addPreset(cur, o.getString("name"), Preset(p.getString("id"), p.getBoolean("show"), strs(p.getJSONArray("keywords")))) }
                "undoDelete" -> { val id = o.getString("id"); val at = Topics.indexOfId(cur, id); val t = Topics.fromJson(cur)[at]; Topics.insertAt(Topics.removeById(cur, id), at, t) }
                else -> error("unknown op " + o.getString("op"))
            }
        }
        return cur
    }

    /* 2026-12-19: a keyword or a channel read from the store comes back composed - Topics.parse (and mergeText on an
       edit) pass every one of them through KeywordText.line, which composes NFC - so an NFD paste round-trips as NFC.
       A topic NAME is not composed: it keeps the spelling it was stored with (cleanName). The "NFD" scenario above
       pins both halves. */
    @Test fun storedKeywordsComeBackComposed() {
        val nfd = java.text.Normalizer.normalize("vi\u1ec7t", java.text.Normalizer.Form.NFD)
        assertEquals("vi\u1ec7t", KeywordText.line(nfd))
        assertEquals(nfd, KeywordText.cleanName(nfd))
    }

    @Test fun storeOperationsMatchTheSharedScenarios() {
        val a = fx.getJSONArray("scenarios"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val s = a.getJSONObject(i); val name = s.getString("name")
            val start = if (s.isNull("start")) null else s.getString("start")
            val end = try { apply(start, s.getJSONArray("ops")) } catch (e: Throwable) { bad.add("[$name] threw $e"); continue }
            if (s.getBoolean("unchanged")) { if (end != start) bad.add("[$name] unreadable text was changed"); }
            val got = Topics.fromJson(end)
            if (!s.isNull("expect_count") && got.size != s.getInt("expect_count")) bad.add("[$name] ${got.size} topics, want ${s.getInt("expect_count")}")
            if (!s.isNull("expect")) {
                val want = s.getJSONArray("expect")
                if (got.size != want.length()) bad.add("[$name] ${got.size} topics ${got.map { it.name }}, want ${want.length()}")
                else for (k in 0 until want.length()) {
                    val w = want.getJSONObject(k); val g = got[k]
                    val wt = Topic(w.getString("name"), w.getBoolean("show"), w.getBoolean("enabled"), strs(w.getJSONArray("keywords")), strs(w.getJSONArray("channels")), w.getString("preset"))
                    if (g != wt) bad.add("[$name] #$k got $g, want $wt")
                    if (w.has("id") && g.id != w.getString("id")) bad.add("[$name] #$k id '${g.id}', want '${w.getString("id")}'")
                }
                if (got.any { it.id.isBlank() } || got.map { it.id }.toSet().size != got.size) bad.add("[$name] ids must be non-blank and unique: ${got.map { it.id }}")
            }
            if (!s.isNull("compiled")) {
                val base = Config(keywords = strs(s.getJSONArray("base")))
                val c = Topics.compile(base, got); val w = s.getJSONObject("compiled")
                for ((k, v) in listOf("keywords" to c.keywords, "hideChannels" to c.hideChannels, "showKeywords" to c.showKeywords, "showChannels" to c.showChannels))
                    if (v != strs(w.getJSONArray(k))) bad.add("[$name] compiled.$k = $v, want ${strs(w.getJSONArray(k))}")
                if (!s.isNull("cards")) {
                    val cards = s.getJSONArray("cards")
                    for (j in 0 until cards.length()) {
                        val cd = cards.getJSONObject(j)
                        val hidden = Topics.compile(base, got).let { cfg -> JsonFilter.Blocker(cfg, false).blocks(JsonFilter.norm(cd.getString("title")), JsonFilter.norm(cd.getString("channel"))) }
                        if (hidden != cd.getBoolean("blocked")) bad.add("[$name] card $cd: Kotlin ${if (hidden) "blocks" else "keeps"}")
                    }
                }
            }
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
