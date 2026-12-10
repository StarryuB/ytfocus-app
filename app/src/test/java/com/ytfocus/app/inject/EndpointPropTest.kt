package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Normalizer
import java.util.Random

/**
 * Seeded property test of JsonFilter.process on the youtubei response shapes the filter touches: next (watch-next
 * secondary results), browse/continuation (appendContinuationItemsAction, reloadContinuationItemsCommand,
 * continuationContents), search (twoColumnSearchResultsRenderer, nested shelves), reel_watch_sequence.
 * Invariants: no exception; valid JSON (also checked by node via tools/fuzz/jsoncheck.js); keyword-matching cards,
 * Shorts, Mixes and Playlists removed; everything else kept with its title. Shelf rule (f526f18d, item 5): a shelfRenderer under hideShorts goes whole only when it is
 * Shorts-only (a Shorts leaf and no plain-video leaf within 8 levels); a mixed shelf KEEPS its plain videos and loses only the Shorts leaves, one by one.
 * The oracle's plain-video test (hasPlain) is TRANSCRIBED from JsonFilter.hasPlainVideoLeaf, not independent; the rest is.
 */
class EndpointPropTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val rnd = Random(System.getenv("YTF_PROP_SEED")?.toLong() ?: 20261206L)
    private fun <T> pick(l: List<T>) = l[rnd.nextInt(l.size)]
    private val cfg = Config(keywords = listOf("nhac", "=game", "tin tuc !=bong da"), hideShorts = true, hideMixes = true, hidePlaylist = true)
    private val matching = listOf("nhạc lofi", "NHẠC", "Nhac chill", "game hay nhất", "GAME", "ｇａｍｅ", "tin tức hôm nay", "gam\u200Be over")
    private val keeping = listOf("mèo cute", "phở bò", "gamer", "gaming", "Đà Nẵng", "tin tức bóng đá", "học tiếng Việt", "😀", "한국어", "<!-- <script>")
    private val maybe = HashSet<String>(); private val gone = ArrayList<String>(); private val keep = ArrayList<String>(); private val keepTitle = HashMap<String, String>()
    private var nid = 0; private var nShorts = 0; private var directShorts = 0; private var inShelf0 = false; private var lastDeep = false
    private fun q(s: String) = JSONObject.quote(s)
    /* transcribed from JsonFilter.hasPlainVideoLeaf (PLAIN_VIDEO_KEYS subset the generator makes + lockupViewModel VIDEO + videoWithContextRenderer with navigationEndpoint.watchEndpoint, 8 levels, Shorts leaves not entered).
       The generator's videoWithContextRenderer has no watchEndpoint, so it is NOT a plain leaf here, as in the code. */
    private val plainKeys = setOf("videoRenderer", "gridVideoRenderer", "compactVideoRenderer", "playlistVideoRenderer")
    private val shortsLeafKeys = setOf("reelItemRenderer", "shortsLockupViewModel", "reelShelfRenderer")
    private fun hasPlain(n: Any?, d: Int): Boolean {
        if (n == null || d > 8) return false
        when (n) {
            is JSONObject -> for (k in n.keys()) {
                if (k in plainKeys) return true
                if (k == "lockupViewModel" && n.optJSONObject(k)?.optString("contentType") == "LOCKUP_CONTENT_TYPE_VIDEO") return true
                if (k == "videoWithContextRenderer" && n.optJSONObject(k)?.optJSONObject("navigationEndpoint")?.has("watchEndpoint") == true) return true
                if (k in shortsLeafKeys) continue
                val v = n.opt(k); if ((v is JSONObject || v is JSONArray) && hasPlain(v, d + 1)) return true
            }
            is JSONArray -> for (i in 0 until n.length()) if (hasPlain(n.opt(i), d + 1)) return true
        }
        return false
    }
    private fun variant(s: String) = Normalizer.normalize(s, if (rnd.nextBoolean()) Normalizer.Form.NFD else Normalizer.Form.NFC)

    private fun video(): String {
        val m = rnd.nextInt(3) == 0
        val id = (if (m) "G" else "K") + (nid++)
        val t = variant(pick(if (m) matching else keeping))
        if (m) gone.add(id) else { keep.add(id); keepTitle[id] = t }
        val body = when (rnd.nextInt(6)) {
            0 -> "{\"lockupViewModel\":{\"contentId\":\"$id\",\"contentType\":\"LOCKUP_CONTENT_TYPE_VIDEO\",\"metadata\":{\"lockupMetadataViewModel\":{\"title\":{\"content\":${q(t)}}}}}}"
            else -> { val k = pick(listOf("videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "videoWithContextRenderer", "playlistVideoRenderer"))
                "{\"$k\":{\"videoId\":\"$id\",\"title\":${if (rnd.nextBoolean()) "{\"runs\":[{\"text\":${q(t)}}]}" else "{\"simpleText\":${q(t)}}"},\"ownerText\":{\"runs\":[{\"text\":\"chan\"}]}}}" }
        }
        return if (rnd.nextInt(3) == 0) "{\"richItemRenderer\":{\"content\":$body}}" else body
    }
    private fun shorts(): String {
        val id = "S" + (nid++); gone.add(id); nShorts++
        val kind = rnd.nextInt(3); lastDeep = kind == 2 /* richSection > content > richShelf > contents > item > reel is ~11 levels below a wrapping shelf: beyond the 8-level cap by design */
        return when (kind) {
            0 -> "{\"reelItemRenderer\":{\"videoId\":\"$id\",\"headline\":{\"simpleText\":\"short\"}}}"
            1 -> "{\"richItemRenderer\":{\"content\":{\"shortsLockupViewModel\":{\"entityId\":\"x\",\"onTap\":{\"innertubeCommand\":{\"reelWatchEndpoint\":{\"videoId\":\"$id\"}}}}}}}"
            else -> "{\"richSectionRenderer\":{\"content\":{\"richShelfRenderer\":{\"title\":{\"runs\":[{\"text\":\"Shorts\"}]},\"contents\":[{\"richItemRenderer\":{\"content\":{\"reelItemRenderer\":{\"videoId\":\"$id\"}}}}]}}}}"
        }
    }
    private fun mixOrList(): String { val id = "M" + (nid++); gone.add(id)
        return if (rnd.nextBoolean()) "{\"radioRenderer\":{\"playlistId\":\"RD$id\",\"videoId\":\"$id\"}}" else "{\"${pick(listOf("playlistRenderer", "compactPlaylistRenderer"))}\":{\"playlistId\":\"PL$id\",\"videoId\":\"$id\"}}" }
    private fun cont(): String { val id = "C" + (nid++); keep.add(id); keepTitle[id] = ""
        return "{\"continuationItemRenderer\":{\"continuationEndpoint\":{\"continuationCommand\":{\"token\":\"T$id\"}},\"videoId\":\"$id\"}}" }

    private fun item(depth: Int): String = when (rnd.nextInt(10)) {
        0, 1, 2, 3, 4 -> video()
        5 -> { val sh = shorts(); if (inShelf0 && depth == 1 && !lastDeep) directShorts++; sh }
        6 -> mixOrList()
        7 -> cont()
        8 -> if (depth < 3) "{\"itemSectionRenderer\":{\"contents\":[${items(depth + 1)}]}}" else video()
        else -> if (depth < 3) {
            /* a shelfRenderer that holds a Shorts leaf (found up to 8 levels deep) and NO plain-video leaf (hasPlain) is a Shorts-only shelf: removed whole, so kept cards inside it may go with it (by design); deeper ones may stay. Either is accepted.
               A shelf with a plain-video leaf is MIXED: it stays, its kept cards stay, only the Shorts leaves go (they are in `gone` already). */
            val k0 = keep.size; val s0 = nShorts; val d0 = directShorts; val was = inShelf0
            inShelf0 = depth == 0
            val inner = items(depth + 1)
            inShelf0 = was
            /* Shorts directly inside a top-level Shorts-only shelf (well within 8 levels): the whole shelf MUST go, kept cards with it */
            val must = depth == 0 && directShorts > d0
            val shelf = "{\"shelfRenderer\":{\"title\":{\"simpleText\":\"shelf\"},\"content\":{\"verticalListRenderer\":{\"items\":[$inner]}}}}"
            val mixed = nShorts > s0 && hasPlain(JSONObject(shelf).getJSONObject("shelfRenderer"), 0)
            if (nShorts > s0 && !mixed) { while (keep.size > k0) { val id = keep.removeAt(k0); keepTitle.remove(id); if (must) gone.add(id) else maybe.add(id) } }
            shelf
        } else video()
    }
    private fun items(depth: Int = 0) = (0..rnd.nextInt(5)).joinToString(",") { item(depth) }

    private fun response(): String = when (rnd.nextInt(7)) {
        0 -> "{\"responseContext\":{},\"contents\":{\"twoColumnWatchNextResults\":{\"results\":{\"results\":{\"contents\":[{\"videoPrimaryInfoRenderer\":{\"title\":{\"runs\":[{\"text\":\"watching\"}]}}}]}},\"secondaryResults\":{\"secondaryResults\":{\"results\":[${items()}]}}}}}"
        1 -> "{\"onResponseReceivedActions\":[{\"clickTrackingParams\":\"x\",\"appendContinuationItemsAction\":{\"continuationItems\":[${items()}],\"targetId\":\"browse-feedFEwhat_to_watch\"}}]}"
        2 -> "{\"onResponseReceivedActions\":[{\"reloadContinuationItemsCommand\":{\"slot\":\"RELOAD_CONTINUATION_SLOT_BODY\",\"continuationItems\":[${items()}]}},{\"appendContinuationItemsAction\":{\"continuationItems\":[${items()}]}}]}"
        3 -> "{\"continuationContents\":{\"sectionListContinuation\":{\"contents\":[{\"itemSectionRenderer\":{\"contents\":[${items()}]}}]},\"gridContinuation\":{\"items\":[${items()}]}}}"
        4 -> "{\"contents\":{\"twoColumnSearchResultsRenderer\":{\"primaryContents\":{\"sectionListRenderer\":{\"contents\":[{\"itemSectionRenderer\":{\"contents\":[${items()}]}},{\"continuationItemRenderer\":{\"continuationEndpoint\":{\"continuationCommand\":{\"token\":\"tok\"}}}}]}}}}}"
        5 -> "{\"contents\":{\"twoColumnBrowseResultsRenderer\":{\"tabs\":[{\"tabRenderer\":{\"content\":{\"richGridRenderer\":{\"contents\":[${items()}]}}}}]}}}"
        else -> "{\"entries\":[${(0..rnd.nextInt(4)).joinToString(",") { "{\"command\":{\"reelWatchEndpoint\":{\"videoId\":\"" + "E" + (nid++) + "\"}}}" }}],\"replacementEndpoint\":{},\"contents\":[${items()}]}"
    }
    private fun ids(n: Any?, o: MutableSet<String>) { when (n) {
        is JSONObject -> for (k in n.keys()) { if (k == "videoId" || k == "contentId") o.add(n.optString(k)); ids(n.opt(k), o) }
        is JSONArray -> for (i in 0 until n.length()) ids(n.opt(i), o) } }
    private fun titleOf(n: Any?, id: String): String? { when (n) {
        is JSONObject -> { if (n.optString("videoId") == id || n.optString("contentId") == id) {
                val t = n.optJSONObject("title"); if (t != null) return t.optString("simpleText").ifEmpty { t.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "" }
                return n.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.optJSONObject("title")?.optString("content") ?: "" }
            for (k in n.keys()) titleOf(n.opt(k), id)?.let { return it } }
        is JSONArray -> for (i in 0 until n.length()) titleOf(n.opt(i), id)?.let { return it } }
        return null }

    @Test fun properties() {
        FilterConfig.update(cfg)
        val fails = ArrayList<String>(); var cases = 0; var cards = 0; var rewritten = 0
        fun fail(m: String) { if (fails.size < 30) fails.add(m) }
        val corpus = StringBuilder("[")
        for (i in 0 until 4000) {
            gone.clear(); keep.clear(); keepTitle.clear(); maybe.clear(); directShorts = 0; inShelf0 = false
            val d = response()
            val out = try { JsonFilter.process(d) } catch (e: Throwable) { fail("doc#$i THROW $e"); continue }
            cases++; cards += gone.size + keep.size; if (out != d) rewritten++
            val root = try { JSONObject(out) } catch (e: Throwable) { fail("doc#$i invalid JSON: $e"); continue }
            val got = HashSet<String>(); ids(root, got)
            for (g in gone) if (g in got) fail("doc#$i should be removed: $g (${d.length} bytes) ${d.take(160)}")
            for (k in keep) if (k !in got) fail("doc#$i kept card removed: $k")
            else if (!k.startsWith("C") && titleOf(root, k) != keepTitle[k]) fail("doc#$i title of $k changed: ${titleOf(root, k)}")
            if (gone.isEmpty() && out != d) fail("doc#$i changed with nothing to remove")
            if (i > 0) corpus.append(',')
            corpus.append("{\"out\":").append(q(out)).append(",\"keep\":[").append(keep.joinToString(",") { "\"$it\"" }).append("],\"gone\":[").append(gone.joinToString(",") { "\"$it\"" }).append("]}")
        }
        File("build/endpoint-corpus.json").writeText(corpus.append("]").toString())
        println("ENDPOINTPROP docs=$cases cards=$cards rewritten=$rewritten fails=${fails.size}")
        fails.forEach { println("ENDPOINTPROP FAIL $it") }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun shortsLeafWithinEightLevelsRemovesTheWholeShelfAndDeeperOnesDoNot() {
        FilterConfig.update(cfg)
        fun shelf(inner: String) = "{\"contents\":[{\"shelfRenderer\":{\"title\":{\"simpleText\":\"s\"},\"content\":{\"verticalListRenderer\":{\"items\":[$inner,{\"videoRenderer\":{\"videoId\":\"KEEP\",\"title\":{\"simpleText\":\"meo\"}}}]}}}}]}"
        val shallow = JsonFilter.process(shelf("{\"reelItemRenderer\":{\"videoId\":\"S1\"}}"))
        /* design f526f18d: a MIXED shelf (Shorts + a plain video) keeps the video and loses only the Shorts leaf */
        assertTrue("mixed shelf: the plain video stays", shallow.contains("KEEP") && shallow.contains("shelfRenderer"))
        assertTrue("mixed shelf: the Shorts leaf is gone", !shallow.contains("S1"))
        /* a Shorts-ONLY shelf goes whole */
        val only = JsonFilter.process("{\"contents\":[{\"shelfRenderer\":{\"title\":{\"simpleText\":\"s\"},\"content\":{\"verticalListRenderer\":{\"items\":[{\"reelItemRenderer\":{\"videoId\":\"S2\"}},{\"reelItemRenderer\":{\"videoId\":\"S3\"}}]}}}},{\"videoRenderer\":{\"videoId\":\"OUT\",\"title\":{\"simpleText\":\"meo\"}}}]}")
        assertTrue("Shorts-only shelf is removed whole", !only.contains("S2") && !only.contains("S3") && !only.contains("shelfRenderer"))
        assertTrue("a card outside the shelf stays", only.contains("OUT"))
        /* a menu icon far below a normal video must not make the shelf look like a Shorts shelf: that is why the cap stays at 8 */
        val menu = "{\"videoRenderer\":{\"videoId\":\"V2\",\"title\":{\"simpleText\":\"x\"},\"menu\":{\"menuRenderer\":{\"items\":[{\"menuServiceItemRenderer\":{\"icon\":{\"iconType\":\"SHORTS\"}}}]}}}}"
        val deepIcon = JsonFilter.process(shelf(menu))
        assertTrue("normal shelf with a Shorts-looking icon deep inside stays", deepIcon.contains("KEEP") && deepIcon.contains("V2"))
    }
}
