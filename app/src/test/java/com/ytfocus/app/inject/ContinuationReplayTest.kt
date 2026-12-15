package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** Replay harness for REAL continuation captures (the missing piece behind the playlist/watch emptyStreak verification:
 *  the DOM side and the code read are pinned, but no real /youtubei/v1/next|browse continuation batch was ever replayed
 *  through JsonFilter.process). This test closes that once the rig capture (queue v49) lands.
 *
 *  Capture layout (what the rig must record, in scroll order):
 *    <root>/<scenario>/manifest.json
 *    <root>/<scenario>/batch-001.response.json   the continuation response body as the proxy saw it (pre-filter)
 *    <root>/<scenario>/batch-002.response.json   ... one file per batch, NN zero-padded, in arrival order
 *    <root>/<scenario>/batch-001.request.json    optional, informational (the continuation POST body)
 *  <root> defaults to /work/shared/ytf-critic/fixtures/continuation-capture, override with -Dytf.continuation.capture=PATH.
 *
 *  manifest.json:
 *    { name: "watch-related",          free text, used in failure messages
 *      "page": "watch",                free text (watch | playlist | ...)
 *      "expectTokenAlive": true,         default true: the continuationItemRenderer token must survive every batch
 *      "expectTokenCutAfterBatch": 0,    default 0 = never cut; N>0 = dead-feed capture, token must be cut exactly at batch N
 *      "minSurvivorBatches": 1 }         default 1: at least this many batches must leave >= 1 item after filtering
 *
 *  Semantics: batches of one scenario replay in order through JsonFilter.process under Config() defaults (all toggles on,
 *  no keywords), the empty streak is process-wide so it accumulates across batches exactly as in the app, and it is reset
 *  between scenarios. Requires the capture on the test machine; FAIL on any deviation from the manifest. */
class ContinuationReplayTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* also puts the deadline; FilterConfig and the empty streak are process-wide */
    @Before fun up() { JsonFilter.resetEmptyStreak() }
    @After fun down() { JsonFilter.resetEmptyStreak() }

    private data class Counts(val items: Int, val tokens: Int)

    /** Counts elements of every "continuationItems" array: an element holding continuationItemRenderer or continuationItemViewModel is a token, anything
     *  else an item. Mirrors what JsonFilter.emptyStreakStep collects; the product code under test still runs via process(). */
    private fun countContinuation(node: Any?): Counts {
        var items = 0; var tokens = 0
        when (node) {
            is JSONObject -> {
                if (node.has("continuationItems")) {
                    val a = node.getJSONArray("continuationItems")
                    for (i in 0 until a.length()) {
                        val el = a.get(i)
                        if (el is JSONObject && (el.has("continuationItemRenderer") || el.has("continuationItemViewModel"))) tokens++ else items++
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) { val c = countContinuation(node.get(keys.next())); items += c.items; tokens += c.tokens }
            }
            is JSONArray -> for (i in 0 until node.length()) { val c = countContinuation(node.get(i)); items += c.items; tokens += c.tokens }
        }
        return Counts(items, tokens)
    }

    @Test fun replayCapturedContinuations() {
        val root = File(System.getProperty("ytf.continuation.capture") ?: "/work/shared/ytf-critic/fixtures/continuation-capture")
        org.junit.Assume.assumeTrue("continuation capture missing under $root (rig-only fixture; override -Dytf.continuation.capture=PATH): skipped", root.isDirectory)
        val scenarios = root.listFiles { f -> f.isDirectory }!!.sortedBy { it.name }
        assertTrue("no scenario dirs under $root", scenarios.isNotEmpty())
        for (sc in scenarios) replay(sc)
    }

    private fun replay(dir: File) {
        val mf = File(dir, "manifest.json")
        assertTrue("${dir.name}: manifest.json missing", mf.isFile)
        val m = JSONObject(mf.readText())
        val expectAlive = m.optBoolean("expectTokenAlive", true)
        val cutAt = m.optInt("expectTokenCutAfterBatch", 0)
        val minSurvBatches = m.optInt("minSurvivorBatches", 1)
        val batches = dir.listFiles { f -> f.name.matches(Regex("batch-\\d+\\.response\\.json")) }!!.sortedBy { it.name }
        assertTrue("${dir.name}: no batch-NNN.response.json files", batches.isNotEmpty())
        FilterConfig.update(Config())
        JsonFilter.resetEmptyStreak()
        val sb = StringBuilder()
        var survivorBatches = 0
        batches.forEachIndexed { idx, bf ->
            val n = idx + 1
            val raw = bf.readText()
            val before = countContinuation(JSONObject(raw))
            val out = JsonFilter.process(raw)
            val after = countContinuation(JSONObject(out))
            val removed = before.items - after.items
            if (after.items > 0) survivorBatches++
            val tokenAlive = after.tokens > 0
            sb.append("${dir.name} batch $n: items ${before.items} -> ${after.items} (removed $removed), tokens ${before.tokens} -> ${after.tokens}\n")
            /* a batch whose RAW capture already has no token is the natural end of the list: nothing to assert (a filter
               cannot resurrect a token). A cut is before.tokens > 0 && after.tokens == 0. */
            when {
                before.tokens == 0 -> Unit
                cutAt == 0 && expectAlive ->
                    assertTrue("${dir.name} batch $n: continuation token cut early\n$sb", tokenAlive)
                cutAt == 0 -> Unit   /* expectTokenAlive=false: measurement-only capture */
                n < cutAt ->
                    assertTrue("${dir.name} batch $n: token cut before expected batch $cutAt\n$sb", tokenAlive)
                n == cutAt ->
                    assertFalse("${dir.name} batch $n: token still alive, dead-feed cut expected at batch $cutAt\n$sb", tokenAlive)
            }
        }
        if (cutAt == 0 && expectAlive)
            assertTrue("${dir.name}: only $survivorBatches survivor batches (< $minSurvBatches)\n$sb", survivorBatches >= minSurvBatches)
        println(sb)
    }

    /** KNOWN_LIMITS (d3fb9e32): the proxy reads FilterConfig.current per response, so a keyword change applies to new
     *  continuation answers at once (an open page keeps the old words until reload - the DOM layer, out of scope here).
     *  Replay of the REAL watch-related stream with a mid-stream switch: batches 1-5 under a no-match word lose nothing;
     *  after switching to "Ukraine" (in the real titles of batch 6 and batch 9, one item each, verified against the
     *  capture), the very next batch loses exactly its Ukraine item and the token survives every batch. */
    @Test fun keywordChangeMidStreamAppliesAtOnce() {
        val root = File(System.getProperty("ytf.continuation.capture") ?: "/work/shared/ytf-critic/fixtures/continuation-capture")
        val dir = File(root, "watch-related")
        org.junit.Assume.assumeTrue("watch-related capture missing under $root (rig-only fixture; override -Dytf.continuation.capture=PATH): skipped", dir.isDirectory)
        val batches = dir.listFiles { f -> f.name.matches(Regex("batch-\\d+\\.response\\.json")) }!!.sortedBy { it.name }
        assertTrue("need at least 9 watch-related batches", batches.size >= 9)
        FilterConfig.update(Config(keywords = listOf("zzqqzz")))
        JsonFilter.resetEmptyStreak()
        for (i in 0 until 5) {
            val raw = batches[i].readText()
            val before = countContinuation(JSONObject(raw))
            val after = countContinuation(JSONObject(JsonFilter.process(raw)))
            assertEquals("batch ${i + 1}: a no-match keyword must remove nothing", before.items, after.items)
        }
        /* the switch: from the next response on, items are judged with the new word */
        FilterConfig.update(Config(keywords = listOf("Ukraine")))
        var tokenAlive = true
        batches.forEachIndexed { idx, bf ->
            val n = idx + 1
            if (n < 6) return@forEachIndexed
            val raw = bf.readText()
            val before = countContinuation(JSONObject(raw))
            val out = JsonFilter.process(raw)
            val after = countContinuation(JSONObject(out))
            if (before.tokens > 0 && after.tokens == 0) tokenAlive = false
            when (n) {
                6 -> {
                    assertEquals("batch 6 (first response after the switch): exactly its 1 Ukraine item goes", 1, before.items - after.items)
                    assertFalse("batch 6: the Ukraine title must be gone", out.contains("Update from Ukraine | WOW!"))
                }
                9 -> {
                    assertEquals("batch 9: exactly its 1 Ukraine item goes", 1, before.items - after.items)
                    assertFalse("batch 9: the Ukraine title must be gone", out.contains("Putin, NATO and Ukraine"))
                }
            }
        }
        assertTrue("the continuation token must survive the whole stream (every batch keeps survivors)", tokenAlive)
    }
}
