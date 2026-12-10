package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Adversarial input for the downloadable filter list: hostile or broken remote content must never be applied or crash the app. */
class FilterAttackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: String) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private fun obj() = org.json.JSONObject(base)
    private fun withCss(css: String) = obj().put("css", obj().getString("css") + "\n" + css).toString()
    private fun withSel(k: String, s: String) = obj().also { it.getJSONObject("selectors").getJSONArray(k).put(s) }.toString()
    private fun onlySel(k: String, s: String) = obj().also { it.getJSONObject("selectors").put(k, org.json.JSONArray().put(s)) }.toString()

    @Test fun versionOverflowAndTypes() {
        assertNull("Int.MAX pins the list forever", FilterList.parse(ver("2147483647")))
        assertNull(FilterList.parse(ver("1e20")))
        assertNull(FilterList.parse(ver("99999999999")))
        assertNull(FilterList.parse(ver("-5")))
        assertNull(FilterList.parse(ver("\"5\"")))
        assertNull(FilterList.parse(ver("1.5")))
        assertNull(FilterList.parse(ver("true")))
        assertNull(FilterList.parse(base.replace("\"schema\": 1", "\"schema\": \"1\"")))
        assertNotNull(FilterList.parse(ver("7")))
    }

    @Test fun cssCannotBreakOutOfStyleTag() {
        assertNull(FilterList.parse(withCss("</style><script>alert(1)</script>")))
        assertNull(FilterList.parse(withCss("</STYLE ><img src=x>")))
        assertNull(FilterList.parse(withSel("title", "a</script><script>alert(1)//")))
    }

    @Test fun cssCannotLoadRemoteResources() {
        assertNull(FilterList.parse(withCss("@import url(https://evil.example/x.css);")))
        assertNull(FilterList.parse(withCss("ytd-x{background:url(https://evil.example/p.gif)}")))
        assertNull(FilterList.parse(withCss("ytd-x{background:url( '//evil.example/p.gif')}")))
    }

    @Test fun cssThatHidesTheWholePageIsRejected() {
        for (sel in listOf("body", "html", "*", ":root", "head", "ytd-app", "ytm-app", "BODY", "p,body", "p , html "))
            assertNull(sel, FilterList.parse(withCss("$sel{display:none!important}")))
        assertNotNull(FilterList.parse(withCss("html.x ytd-y{display:none}")))
        assertNotNull(FilterList.parse(withCss("@media (min-width:1px){ytd-y{display:none}}")))
    }

    @Test fun selectorsThatMatchEverythingAreRejected() {
        for (s in listOf("*", "body", "html", ":root", "head", "ytd-app", "ytm-app"))
            assertNull(s, FilterList.parse(withSel("containers", s)))
    }

    @Test fun malformedSelectorsAreRejected() {
        for (s in listOf("div[", "div(", "a]b", "a{b}", "a;b", "a:not(b", "\"x"))
            assertNull(s, FilterList.parse(withSel("comments", s)))
        assertNotNull(FilterList.parse(withSel("comments", "a[href=\"x]y\"]")))
    }

    @Test fun selectorEntriesMustBeStrings() {
        val o = obj(); o.getJSONObject("selectors").getJSONArray("title").put(12); assertNull(FilterList.parse(o.toString()))
        val o2 = obj(); o2.getJSONObject("selectors").getJSONArray("title").put(org.json.JSONArray().put("x")); assertNull(FilterList.parse(o2.toString()))
        val o3 = obj(); o3.getJSONObject("selectors").getJSONArray("title").put(org.json.JSONObject.NULL); assertNull(FilterList.parse(o3.toString()))
        val o4 = obj(); o4.put("css", 123); assertNull(FilterList.parse(o4.toString()))
    }

    @Test fun deepNestingDoesNotCrash() {
        val deep = "[".repeat(200_000)
        assertNull(FilterList.parse(deep))
        assertNull(FilterList.parse(base.trimEnd().dropLast(1) + ",\"x\":" + "[".repeat(100_000) + "]".repeat(100_000) + "}"))
        assertNull(FilterList.parse(base.trimEnd().dropLast(1) + ",\"x\":" + "{\"a\":".repeat(50_000) + "1" + "}".repeat(50_000) + "}"))
        assertNull(FilterStore(verify = ALLOW, dir = File(tmp.root, "deep").also { it.mkdirs(); File(it, "filters.json").writeText(deep) }).loadList())
    }

    @Test fun invalidUtf8AndBom() {
        val bytes = base.toByteArray().also { it[it.indexOf('"'.code.toByte(), 10) + 3] = 0xFF.toByte() }
        assertNull(FilterList.decodeStrict(bytes))
        assertEquals(base, FilterList.decodeStrict(base.toByteArray()))
        val dir = File(tmp.root, "bad8"); dir.mkdirs(); File(dir, "filters.json").writeBytes(base.toByteArray().let { b -> b.copyOf().also { x -> val i = String(b).indexOf("ytf-hide-home"); x[i] = 0xC3.toByte(); x[i + 1] = 0x28 } })
        assertNull(FilterStore(verify = ALLOW, dir = dir).loadList())
        assertNull(FilterList.parse(base.replaceFirst("ytf-hide-home", "ytf-hide-\uFFFDhome")))
        assertNotNull("BOM from a Windows editor should not reject a good list", FilterList.parse("\uFEFF" + base))
    }
    private fun ByteArray.indexOf(b: Byte, from: Int): Int { for (i in from until size) if (this[i] == b) return i; return -1 }

    @Test fun presetAbuse() {
        val o = obj(); val pa = org.json.JSONArray()
        for (i in 0 until 51) pa.put(org.json.JSONObject().put("id", "p$i").put("keywords", org.json.JSONArray().put("x")))
        assertNull(FilterList.parse(o.put("presets", pa).toString()))
        val dup = org.json.JSONArray().put(org.json.JSONObject().put("id", "a").put("keywords", org.json.JSONArray().put("x")))
            .put(org.json.JSONObject().put("id", "a").put("keywords", org.json.JSONArray().put("y")))
        assertNull(FilterList.parse(obj().put("presets", dup).toString()))
        val many = org.json.JSONArray(); for (i in 0 until 40) many.put(org.json.JSONObject().put("id", "q$i").put("keywords", org.json.JSONArray((0 until 500).map { "k$it" })))
        assertNull("total keyword cap", FilterList.parse(obj().put("presets", many).toString()))
        assertNull(FilterList.parse(obj().put("presets", org.json.JSONArray().put(org.json.JSONObject().put("id", "z").put("keywords", org.json.JSONArray().put("x".repeat(5000))))).toString()))
    }

    @Test fun tamperedEtagIsNeverSentOrStored() {
        val dir = File(tmp.root, "e"); dir.mkdirs()
        val s = FilterStore(verify = ALLOW, dir = dir)
        s.save(ver("3"), "\"ok\"")
        File(dir, "filters.etag").writeText("\"a\"\r\nX-Evil: 1")
        assertNull(s.etag())
        s.save(ver("3"), "W/\"x\"\r\nInjected: y")
        assertNull(s.etag())
        s.save(ver("3"), "\"" + "a".repeat(500) + "\"")
        assertNull(s.etag())
    }

    @Test fun notModifiedCannotPinACorruptOrMissingCache() {
        val cur = FilterList.parse(ver("2"))!!
        val dir = File(tmp.root, "c"); dir.mkdirs(); File(dir, "filters.etag").writeText("\"e2\"")
        val store = FilterStore(verify = ALLOW, dir = dir)
        val seen = mutableListOf<String?>()
        val f = object : FilterFetcher { override fun get(url: String, etag: String?): FilterFetcher.R { seen.add(etag); return FilterFetcher.R.Ok(ver("5"), "\"e5\"") } }
        val out = FilterUpdater.update(cur, store, f, 1L, true, listOf("u")) {}
        assertNull("etag must not be sent when the cache file is gone", seen[0])
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        File(dir, "filters.json").writeText("{corrupt")
        seen.clear()
        FilterUpdater.update(cur, store, f, 2L, true, listOf("u")) {}
        assertNull("etag must not be sent when the cache is corrupt", seen[0])
    }

    @Test fun hijackedListWithLowerOrSameVersionNeverApplies() {
        val cur = FilterList.parse(ver("9"))!!
        val store = FilterStore(verify = ALLOW, dir = File(tmp.root, "h"))
        var applied = false
        for (v in listOf("1", "8", "9")) FilterUpdater.update(cur, store, object : FilterFetcher { override fun get(url: String, etag: String?) = FilterFetcher.R.Ok(withCss("ytd-x{display:none}").replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v"), null) }, 1L, true, listOf("u")) { applied = true }
        assertFalse(applied)
    }
}
