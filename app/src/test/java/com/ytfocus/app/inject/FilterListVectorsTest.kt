package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * lane/filterlist-parse-vectors. tests/fixtures/filterlist-vectors.json (tools/gen-filterlist-vectors.py): FilterList.parse accept/reject (148 cases: versions, schema, css size and
 * content, 14 selector groups, selector shapes, presets and their limits, control/bidi/surrogate characters vs ZWJ/ZWNJ/marks, disabled, revoke, depth, BOM, truncation, exact 1 MB
 * and +1 char) and FilterUpdater outcomes (UPDATED / UNCHANGED / REJECTED / OFFLINE / SKIPPED, mirrors and pinned extra, 304 rules, floor of a cached disabled list). The 4 "floor"
 * rows need the z6 floor in FilterUpdater. The shipped filters.json is pretty printed, so cases mutate the parsed object (a text replace of compact JSON hits nothing). NOT run here (no JVM on the rig).
 */
class FilterListVectorsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val fx = JSONObject(File("../tests/fixtures/filterlist-vectors.json").readText())
    private val baseText = File("../filters/filters.json").readText().trim()
    private fun nest(n: Int) = "[".repeat(n) + "]".repeat(n)
    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    private fun node(o: JSONObject, path: JSONArray): JSONObject { var cur = o; for (i in 0 until path.length() - 1) cur = cur.getJSONObject(path.getString(i)); return cur }

    private fun build(ops: JSONArray): String {
        val o = JSONObject(baseText); var raw: ((String) -> String)? = null; var deep: String? = null
        for (i in 0 until ops.length()) {
            val op = ops.getJSONObject(i)
            when {
                op.has("set") -> { val p = op.getJSONArray("set"); val v = if (op.isNull("value")) JSONObject.NULL else op.get("value")
                    if (v == "NEST15" || v == "NEST16") deep = nest(v.toString().removePrefix("NEST").toInt()) else node(o, p).put(p.getString(p.length() - 1), v) }
                op.has("delete") -> { val p = op.getJSONArray("delete"); node(o, p).remove(p.getString(p.length() - 1)) }
                op.has("append_to") -> { val p = op.getJSONArray("append_to"); node(o, p).let { n -> n.put(p.getString(p.length() - 1), n.getString(p.getString(p.length() - 1)) + op.getString("value")) } }
                op.has("raw_prefix") -> raw = { t -> op.getString("raw_prefix") + t }
                op.has("raw_truncate") -> raw = { t -> t.substring(0, (t.length * op.getDouble("raw_truncate")).toInt()) }
                op.has("raw_replace") -> raw = { _ -> op.getString("raw_replace") }
                op.has("pad_to") -> raw = { t -> assertTrue("compact list is ${t.length} chars", t.length <= op.getInt("pad_to")); t + " ".repeat(op.getInt("pad_to") - t.length) }
                else -> error("unknown op $op")
            }
        }
        var text = o.toString()
        if (deep != null) text = "{\"deep\":$deep," + text.substring(1)
        return raw?.invoke(text) ?: text
    }

    @Test fun parseAcceptsAndRejectsExactlyTheSpec() {
        val a = fx.getJSONArray("parse"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i); val name = c.getString("name")
            val got = try { FilterList.parse(build(c.getJSONArray("ops"))) } catch (e: Throwable) { bad.add("[$name] threw $e"); continue }
            if ((got != null) != c.getBoolean("accept")) { bad.add("[$name] ${if (got != null) "accepted" else "rejected"}, want ${if (c.getBoolean("accept")) "accept" else "reject"}"); continue }
            if (got != null && c.has("check")) {
                val ch = c.getJSONObject("check")
                if (ch.has("disabled") && got.disabled != ch.getBoolean("disabled")) bad.add("[$name] disabled=${got.disabled}")
                if (ch.has("revoke") && got.revoke != (0 until ch.getJSONArray("revoke").length()).map { ch.getJSONArray("revoke").getInt(it) }) bad.add("[$name] revoke=${got.revoke}")
            }
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    private fun listText(v: Int, disabled: Boolean = false) = JSONObject(baseText).put("version", v).also { if (disabled) it.put("disabled", true) }.toString()
    private class Fake(val byUrl: Map<String, FilterFetcher.R>) : FilterFetcher { val asked = ArrayList<String>(); override fun get(url: String, etag: String?): FilterFetcher.R { asked.add(url); return byUrl[url] ?: FilterFetcher.R.Fail } }
    private fun result(r: JSONObject): FilterFetcher.R = when (r.getString("k")) {
        "nm" -> FilterFetcher.R.NotModified
        "fail" -> FilterFetcher.R.Fail
        else -> {
            val body = if (r.has("raw")) r.getString("raw") else listText(r.getInt("v"), r.optBoolean("disabled", false))
            FilterFetcher.R.Ok(body, null, when (r.getString("sig")) { "good" -> "good"; "bad" -> "bad"; else -> null })
        }
    }

    @Test fun updaterOutcomesMatchTheTable() {
        val a = fx.getJSONArray("updater"); val bad = ArrayList<String>(); val now = 1_000_000_000_000L
        for (i in 0 until a.length()) {
            val u = a.getJSONObject(i); val name = u.getString("name")
            try {
                val store = FilterStore(tmp.newFolder()) { _, sg -> sg == "good" }
                val cur = FilterList.parse(listText(u.getInt("cur")))!!
                if (!u.isNull("cached")) store.save(listText(u.getInt("cached"), u.getBoolean("cached_disabled")), "\"e\"", "good")
                val recent = now - 3_600_000L
                when (u.opt("last_checked")) { "recent" -> store.markChecked(recent); "old" -> store.markChecked(now - 48 * 3_600_000L); "future" -> store.markChecked(now + 1_000_000_000L) }
                val urls = u.getJSONArray("urls"); val extra = u.getJSONArray("extra")
                val map = HashMap<String, FilterFetcher.R>()
                for (k in 0 until urls.length()) map["u$k"] = result(urls.getJSONObject(k))
                for (k in 0 until extra.length()) map["x$k"] = result(extra.getJSONObject(k))
                val f = Fake(map); var applied: FilterList? = null; var extraCalled = false
                val out = FilterUpdater.update(cur, store, f, now, u.getBoolean("force"), (0 until urls.length()).map { "u$it" }, { extraCalled = true; (0 until extra.length()).map { "x$it" } }) { applied = it }
                if (out.name != u.getString("outcome")) bad.add("[$name] outcome ${out.name}, want ${u.getString("outcome")}")
                if (u.isNull("applied") != (applied == null) || (applied != null && applied!!.version != u.getInt("applied"))) bad.add("[$name] applied ${applied?.version}, want ${if (u.isNull("applied")) null else u.getInt("applied")}")
                if (!u.isNull("disabled_applied") && applied?.disabled != u.getBoolean("disabled_applied")) bad.add("[$name] applied.disabled = ${applied?.disabled}")
                val want = if (u.isNull("stored")) null else u.getInt("stored")
                if (store.loadList()?.version != want) bad.add("[$name] stored ${store.loadList()?.version}, want $want")
                val lc = store.lastChecked()
                val wantChecked = when (u.getString("checked")) { "now" -> now; "retry" -> now - (FilterUpdater.INTERVAL_MS - FilterUpdater.OFFLINE_RETRY_MS); else -> recent }
                if (lc != wantChecked) bad.add("[$name] lastChecked ${lc - now} ms from now, want ${wantChecked - now}")
                if (!u.isNull("extra_called") && extraCalled != u.getBoolean("extra_called")) bad.add("[$name] extra urls consulted = $extraCalled")
                if (out == FilterUpdater.Outcome.SKIPPED && f.asked.isNotEmpty()) bad.add("[$name] SKIPPED but asked ${f.asked}")
            } catch (e: Throwable) { bad.add("[$name] threw $e") }
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
