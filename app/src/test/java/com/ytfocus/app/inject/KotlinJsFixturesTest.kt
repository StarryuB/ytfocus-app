package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Runs the real JsonFilter.norm / JsonFilter.Kw / KeywordText / Topics.compile against tests/fixtures/kotlin-js-fixtures.json
 * (the same file tests/dom-regression/kotlin-js-fixtures-test.cjs checks on the JS side).
 * NOT COMPILED, NOT RUN: written without a JVM; API names were checked against the real sources.
 * Every failure is collected, so one run lists all differences. Kw exclusions are private, so only mode and phrase are compared.
 */
class KotlinJsFixturesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val fx: JSONObject by lazy { JSONObject(File("../tests/fixtures/kotlin-js-fixtures.json").readText(Charsets.UTF_8)) }
    private val bad = ArrayList<String>()

    private fun strings(a: JSONArray): List<String> = (0 until a.length()).map { a.getString(it) }
    private fun same(sec: String, input: String, exp: Any?, got: Any?) {
        if (exp != got) bad.add("$sec [" + input.take(40).map { if (it.code < 32 || it.code > 126) "\\u%04x".format(it.code) else it.toString() }.joinToString("") + "] expected=$exp got=$got")
    }
    private fun each(sec: String): List<JSONObject> { val a = fx.getJSONArray(sec); return (0 until a.length()).map { a.getJSONObject(it) } }
    private fun finish(sec: String) {
        val m = bad.joinToString("\n"); bad.clear()
        assertEquals("$sec: Kotlin differs from fixtures:\n$m", "", m)
    }

    @Test fun norm() { for (c in each("norm")) same("norm", c.getString("in"), c.getString("out"), JsonFilter.norm(c.getString("in"))); finish("norm") }

    @Test fun kwModeAndPhrase() {
        for (c in each("kw")) {
            val k = JsonFilter.Kw(c.getString("in"))
            val o = c.optJSONObject("out")
            if (o == null) same("kw-empty", c.getString("in"), "", k.phrase)
            else {
                val mode = when (o.getString("mode")) { "word" -> 1; "starts" -> 2; else -> 0 }
                same("kw-mode", c.getString("in"), mode, k.mode)
                same("kw-phrase", c.getString("in"), o.getString("text"), k.phrase)
            }
        }
        finish("kw")
    }

    @Test fun lines() { for (c in each("lines")) same("lines", c.getString("in"), strings(c.getJSONArray("out")), KeywordText.lines(c.getString("in"))); finish("lines") }
    @Test fun line() { for (c in each("line")) same("line", c.getString("in"), c.getString("out"), KeywordText.line(c.getString("in"))); finish("line") }
    @Test fun cleanName() { for (c in each("cleanName")) same("cleanName", c.getString("in"), c.getString("out"), KeywordText.cleanName(c.getString("in"))); finish("cleanName") }
    @Test fun dedupe() { for (c in each("dedupe")) same("dedupe", c.getJSONArray("in").toString(), strings(c.getJSONArray("out")), KeywordText.dedupe(strings(c.getJSONArray("in")))); finish("dedupe") }

    private fun gen(v: Any?): List<String> {
        if (v == null) return emptyList()
        if (v is JSONArray) return strings(v)
        val g = (v as JSONObject).getJSONObject("gen")
        val prefix = g.getString("prefix"); val pad = g.optInt("pad", 0)
        return (0 until g.getInt("count")).map { i ->
            val x = prefix + (if (pad > 0) i.toString().padStart(pad, '0') else i.toString())
            if (g.has("fill")) x + g.getString("fill").repeat(g.getInt("len") - x.length) else x
        }
    }

    @Test fun compile() {
        for (c in each("compile")) {
            val ts = c.getJSONArray("topics")
            val topics = (0 until ts.length()).map {
                val t = ts.getJSONObject(it)
                Topic(name = "t$it", show = t.optBoolean("show", false), enabled = t.optBoolean("enabled", true),
                    keywords = gen(t.opt("keywords")), channels = gen(t.opt("channels")))
            }
            val base = Config(keywords = if (c.has("base")) strings(c.getJSONArray("base")) else emptyList())
            val r = Topics.compile(base, topics)
            val got = mapOf("keywords" to r.keywords, "hideChannels" to r.hideChannels, "showKeywords" to r.showKeywords, "showChannels" to r.showChannels)
            val exp = c.getJSONObject("expect")
            val name = c.getString("name")
            if (exp.has("count")) {
                val cnt = exp.getJSONObject("count")
                for (k in cnt.keys()) same("compile-count", name + " " + k, cnt.getInt(k), got.getValue(k).size)
            } else {
                for ((k, v) in got) same("compile", name + " " + k, strings(exp.getJSONArray(k)), v)
            }
        }
        finish("compile")
    }
}
