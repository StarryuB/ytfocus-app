package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** SPA-continuation audit over the REAL capture (queue v49+, watch-related 39 + playlist-mobile 6 + search-mobile 23
 *  batches): replays every batch under Config() defaults and demands that every dropped card is explained by a named
 *  default rule (no keyword or channel list is set, so a keyword/channel removal would itself be unexplained), and that
 *  no continuation token is ever lost. A CONTAINER card (itemSectionRenderer) still present after filtering but with
 *  inner cards dropped counts as explained when every inner drop maps to a named rule (the container is matched to its
 *  post-filter self by trackingParams; a container gone entirely is unexplained). Prints the per-batch table. */
class ContinuationAuditTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun up() { JsonFilter.resetEmptyStreak() }
    @After fun down() { JsonFilter.resetEmptyStreak() }

    private data class Counts(val items: MutableList<JSONObject>, val tokens: Int)

    private fun collect(node: Any?, items: MutableList<JSONObject>, depth: Int = 0): Int {
        var tokens = 0
        if (node == null || depth > 14) return 0
        when (node) {
            is JSONObject -> {
                if (node.has("continuationItems")) {
                    val a = node.getJSONArray("continuationItems")
                    for (i in 0 until a.length()) {
                        val el = a.opt(i)
                        if (el is JSONObject && (el.has("continuationItemRenderer") || el.has("continuationItemViewModel"))) tokens++
                        else if (el is JSONObject) items.add(el)
                    }
                }
                for (k in node.keys()) { val v = node.opt(k); if (v is JSONObject || v is JSONArray) tokens += collect(v, items, depth + 1) }
            }
            is JSONArray -> for (i in 0 until node.length()) tokens += collect(node.opt(i), items, depth + 1)
        }
        return tokens
    }

    /** the default rule that explains a removal, or null when nothing known explains it */
    private fun ruleOf(el: JSONObject): String? {
        val k = el.keys().next()
        if (k == "radioRenderer" || k == "compactRadioRenderer") return "hideMixes"
        if (k == "gridPlaylistRenderer") return "hidePlaylist"
        if (k == "playlistRenderer" || k == "compactPlaylistRenderer") return "hidePlaylist"
        if (k == "shortsLockupViewModel" || k == "reelItemRenderer") return "hideShorts"
        if (k == "lockupViewModel") {
            val ct = el.getJSONObject("lockupViewModel").optString("contentType")
            if (ct == "LOCKUP_CONTENT_TYPE_PLAYLIST" || ct == "LOCKUP_CONTENT_TYPE_COURSE" || ct == "LOCKUP_CONTENT_TYPE_PODCAST") return "hidePlaylist"
        }
        if (k == "richSectionRenderer" || k == "richShelfRenderer" || k == "gridShelfViewModel" || k == "shelfRenderer") return "hideShorts(shelf)"
        if (k == "richItemRenderer") return "richItem(shorts/mix-inside)"
        if (k == "videoWithContextRenderer" && JsonFilter.isReelVideoCard(el.getJSONObject("videoWithContextRenderer"))) return "hideShorts(reelWatchEndpoint)"
        return null
    }

    /** explains a removed top-level element: a direct default rule, or a CONTAINER card (e.g. itemSectionRenderer) whose
     *  inner contents lost cards to default rules. Filtering never edits a card in place, so a container whose string form
     *  changed between before and after means inner cards were dropped; each inner drop must itself map to a named rule. */
    private fun explain(el: JSONObject, afterItems: List<JSONObject>): String? {
        ruleOf(el)?.let { return it }
        val k = el.keys().next()
        val body = el.optJSONObject(k) ?: return null
        val contents = body.optJSONArray("contents") ?: return null
        val tp = body.optString("trackingParams")
        if (tp.isEmpty()) return null
        val after = afterItems.firstOrNull { it.keys().next() == k && it.optJSONObject(k)?.optString("trackingParams") == tp } ?: return null
        val afterContents = after.getJSONObject(k).optJSONArray("contents") ?: return null
        val afterStrs = HashSet<String>()
        for (i in 0 until afterContents.length()) afterStrs.add(afterContents.get(i).toString())
        val innerRules = ArrayList<String>()
        for (i in 0 until contents.length()) {
            val inner = contents.opt(i)
            if (inner is JSONObject && inner.toString() !in afterStrs) innerRules.add(ruleOf(inner) ?: return null)
        }
        return k + "[inner: " + innerRules.joinToString(",") + "]"
    }

    @Test fun everyRemovalAcrossTheRealCaptureIsExplainedAndNoTokenIsLost() {
        val root = File(System.getProperty("ytf.continuation.capture") ?: "/work/shared/ytf-critic/fixtures/continuation-capture")
        org.junit.Assume.assumeTrue("continuation capture missing under $root (rig-only fixture; override -Dytf.continuation.capture=PATH): skipped", root.isDirectory)
        val sb = StringBuilder()
        var unexplained = 0; var totalRemoved = 0; var tokensLost = 0
        for (dir in root.listFiles { f -> f.isDirectory }!!.sortedBy { it.name }) {
            FilterConfig.update(Config())
            JsonFilter.resetEmptyStreak()
            val batches = dir.listFiles { f -> f.name.matches(Regex("batch-\\d+\\.response\\.json")) }!!.sortedBy { it.name }
            for (bf in batches) {
                val raw = bf.readText()
                val beforeItems = ArrayList<JSONObject>(); val beforeTokens = collect(JSONObject(raw), beforeItems)
                val out = JsonFilter.process(raw)
                val afterItems = ArrayList<JSONObject>(); val afterTokens = collect(JSONObject(out), afterItems)
                val afterStr = afterItems.mapTo(HashSet()) { it.toString() }
                val removed = beforeItems.filter { it.toString() !in afterStr }
                totalRemoved += removed.size
                if (beforeTokens > 0 && afterTokens == 0) tokensLost++
                val rules = removed.map { explain(it, afterItems) ?: ("UNEXPLAINED:" + it.keys().next()) }
                unexplained += rules.count { it.startsWith("UNEXPLAINED") }
                if (removed.isNotEmpty() || beforeTokens != afterTokens)
                    sb.append("${dir.name}/${bf.name}: cards ${beforeItems.size} -> ${afterItems.size} (removed ${removed.size} $rules), tokens $beforeTokens -> $afterTokens\n")
            }
        }
        print(sb)
        println("batches with removals or token change above; total removed: $totalRemoved, tokensLost events: $tokensLost")
        assertEquals("every removed card must be explained by a default rule\n$sb", 0, unexplained)
        assertEquals("no continuation token may be lost in any batch\n$sb", 0, tokensLost)
    }
}
