package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/**
 * lane/fuzz-ytf. Topics.fromJson / compile with hostile stored JSON. SYNTHETIC input, NOT run (gradle paused).
 * RED by reading: no cap on topics, keywords per topic, keyword length, nor on what compile() folds into Config (KeywordText caps only the keyword box);
 * keywords/name given as null, number or object become "null"/"5"/"{...}" (Android org.json optString on JSONObject.NULL gives "null", json.org gives "").
 */
class TopicsFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun q(s: String) = "\"" + s + "\""
    private fun topicJson(name: String, kw: List<String>) = """{"name":${q(name)},"keywords":[${kw.joinToString(",") { q(it) }}]}"""

    @Test fun tenThousandKeywordsInOneTopicAreCappedLikeTheKeywordBox() {
        val s = "[" + topicJson("big", (1..10_000).map { "kw$it" }) + "]"
        val t = Topics.fromJson(s).single()
        assertTrue("got ${t.keywords.size}", t.keywords.size <= KeywordText.MAX_LINES)
        assertEquals("kw1", t.keywords.first())
    }
    @Test fun aMegabyteKeywordIsCutToTheLineLimit() {
        val t = Topics.fromJson("[" + topicJson("x", listOf("a".repeat(1_000_000), "ok")) + "]").single()
        assertTrue(t.keywords.all { it.codePointCount(0, it.length) <= KeywordText.MAX_LINE_CHARS })
        assertTrue(t.keywords.contains("ok"))
    }
    @Test fun cutNeverSplitsASurrogatePair() {
        val k = "\uD83D\uDE00".repeat(KeywordText.MAX_LINE_CHARS + 5)
        val out = Topics.fromJson("[" + topicJson("x", listOf(k)) + "]").single().keywords.single()
        assertEquals(KeywordText.MAX_LINE_CHARS, out.codePointCount(0, out.length)); assertFalse(Character.isHighSurrogate(out.last()))
    }
    @Test fun nonStringKeywordEntriesAreDropped() {
        val t = Topics.fromJson("""[{"name":"n","keywords":[null,5,true,{"a":1},[1],"real"],"channels":[null,"c"]}]""").single()
        assertEquals(listOf("real"), t.keywords); assertEquals(listOf("c"), t.channels)
    }
    @Test fun nullNameIsEmptyNotTheWordNull() {
        assertEquals("", Topics.fromJson("""[{"name":null,"preset":null}]""").single().let { it.name + it.preset })
    }
    @Test fun threeHundredTopicsAreCapped() {
        val s = "[" + (1..300).joinToString(",") { topicJson("t$it", listOf("k$it")) } + "]"
        val n = Topics.fromJson(s).size
        assertTrue("got $n", n <= Topics.MAX_TOPICS); assertEquals(Topics.MAX_TOPICS, n)
    }
    @Test fun compileFoldsAtMostTheTotalCap() {
        val l = (1..150).map { Topic("t$it", false, true, (1..2000).map { k -> "k${it}_$k" }) }
        val c = Topics.compile(Config(), l)
        assertTrue("got ${c.keywords.size}", c.keywords.size <= Topics.MAX_COMPILED)
        assertEquals("k1_1", c.keywords.first())
    }
    @Test fun compileKeepsTheUsersOwnKeywordsFirstWhenTheCapBites() {
        val mine = (1..2000).map { "mine$it" }
        val l = (1..150).map { Topic("t$it", false, true, (1..2000).map { k -> "k${it}_$k" }) }
        val c = Topics.compile(Config(keywords = mine), l)
        assertEquals(mine, c.keywords.take(2000))
    }
    @Test fun roundTripOfAValidListIsStable_regression() {
        val l = listOf(Topic("A", true, true, listOf("x y", "ü"), listOf("@c"), "p"), Topic("B", false, false))
        assertEquals(l, Topics.fromJson(Topics.toJson(l)))
    }
    @Test fun twentyThousandMutationsNeverThrow_regression() {
        val base = Topics.toJson(listOf(Topic("A", true, true, listOf("x", "y\\z", "\"q\""), listOf("c")), Topic("B")))
        val r = Random(7)
        repeat(20_000) {
            val sb = StringBuilder(base)
            repeat(1 + r.nextInt(4)) {
                val p = r.nextInt(sb.length.coerceAtLeast(1))
                when (r.nextInt(3)) {
                    0 -> if (sb.isNotEmpty()) sb.deleteCharAt(p)
                    1 -> sb.insert(p, "[]{}\",:\\u0000nul0123e".random(r))
                    else -> if (sb.isNotEmpty()) sb.setCharAt(p, "[]{}\",:\\".random(r))
                }
            }
            Topics.fromJson(sb.toString())
        }
    }
    private fun String.random(r: Random) = this[r.nextInt(length)]
    @Test fun deeplyNestedStoredJsonDoesNotThrow_regression() {
        Topics.fromJson("[".repeat(5000) + "]".repeat(5000))
        Topics.fromJson("[{\"keywords\":" + "[".repeat(5000) + "]".repeat(5000) + "}]")
    }
}
