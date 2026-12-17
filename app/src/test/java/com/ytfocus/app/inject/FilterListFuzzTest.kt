package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Random

/**
 * lane/fuzz-ytf. FilterList / FilterVerifier / FilterStore / FilterUpdater fuzz (FilterAttackTest stays untouched). SYNTHETIC input, NOT run (gradle paused).
 * RED by reading: (1) selectors object is injected as sel.toString() with EXTRA keys unvalidated (only REQUIRED keys are checked), so a signed list
 * with an extra key can carry "</script>" or "__YTF_CONFIG__" into injection.js; (2) cssOk's RULE_PRELUDE regex ([^{}]+ then "{") and COMMENT regex are
 * quadratic: 350 KB of css without a brace, or many unterminated comment openers keeps parse() busy for minutes (needs a signed list, i.e. a maintainer mistake).
 * Tests named *_regression are expected to pass today.
 */
class FilterListFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun obj() = org.json.JSONObject(base)
    private fun withExtra(k: String, v: Any) = obj().also { it.getJSONObject("selectors").put(k, v) }.toString()
    private fun withCssTail(t: String) = obj().also { it.put("css", it.getString("css") + "\n" + t) }.toString()

    // ---------------- selectors injected into injection.js
    @Test fun extraSelectorKeyCannotCarryAScriptBreakout() {
        val l = FilterList.parse(withExtra("evil", org.json.JSONArray().put("a</script><script>alert(1)//")))
        if (l != null) { assertFalse(l.selectorsJson.contains("</script", true)); assertFalse(l.selectorsJson.contains("evil")) }
    }
    @Test fun extraSelectorKeyCannotCarryTheTemplateTokens() {
        val l = FilterList.parse(withExtra("evil", org.json.JSONArray().put("__YTF_CONFIG__")))
        if (l != null) assertFalse(l.selectorsJson.contains("__YTF_"))
    }
    @Test fun extraKeyWithNonArrayValueIsNotInjected() {
        for (v in listOf<Any>("</script>", 5, org.json.JSONObject().put("a", "<!--<script>"), org.json.JSONObject.NULL)) {
            val l = FilterList.parse(withExtra("evil", v))
            if (l != null) { assertFalse(l.selectorsJson.contains("<")); assertFalse(l.selectorsJson.contains("evil")) }
        }
    }
    @Test fun injectedSelectorsNeverContainALessThanSign() {
        val l = FilterList.parse(base)!!
        assertFalse(l.selectorsJson.contains("<"))
    }
    @Test fun theShippedListStillParsesWithAllRequiredGroups_regression() {
        val l = FilterList.parse(base)!!
        FilterList.REQUIRED.forEach { assertTrue(it, org.json.JSONObject(l.selectorsJson).getJSONArray(it).length() > 0) }
    }

    // ---------------- quadratic regexes
    @Test fun cssWithoutAnyBraceParsesInBoundedTime() {
        val t0 = System.nanoTime()
        FilterList.parse(withCssTail("x".repeat(340_000)))
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("340 KB of brace-less css took $ms ms", ms < com.ytfocus.app.Slow.ms(10_000))
    }
    @Test fun manyUnterminatedCommentOpenersParseInBoundedTime() {
        val t0 = System.nanoTime()
        FilterList.parse(withCssTail("/*".repeat(150_000)))
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("150k unterminated comment openers took $ms ms", ms < com.ytfocus.app.Slow.ms(10_000))
    }
    @Test fun aCommentThatHidesNothingStillParses_regression() {
        assertNotNull(FilterList.parse(withCssTail("/* note */ ytd-thing{display:none}")))
    }
    @Test fun aCommentDisguisedEverythingSelectorIsStillRejected_regression() {
        assertNull(FilterList.parse(withCssTail("/*x*/html{display:none}")))
        assertNull(FilterList.parse(withCssTail("a{color:red} /*y*/ body > * {display:none}")))
        assertNull(FilterList.parse(withCssTail("@media (min-width:1px){ html{display:none} }")))
    }

    // ---------------- truncation and mutation
    @Test fun everyTruncationOfTheListIsRejected_regression() {
        val step = maxOf(1, base.length / 400)
        var n = 0
        while (n < base.length - 1) { assertNull("prefix $n", FilterList.parse(base.substring(0, n))); n += step }
    }
    @Test fun twentyThousandMutationsNeverThrowAndAnyAcceptedListIsClean_regression() {
        val r = Random(11)
        val pool = "{}[]\",:\\<>/*_ 0123456789e-".toCharArray()
        repeat(20_000) {
            val sb = StringBuilder(base)
            repeat(1 + r.nextInt(3)) {
                val p = r.nextInt(sb.length)
                when (r.nextInt(3)) { 0 -> sb.deleteCharAt(p); 1 -> sb.insert(p, pool[r.nextInt(pool.size)]); else -> sb.setCharAt(p, pool[r.nextInt(pool.size)]) }
            }
            val l = FilterList.parse(sb.toString())
            if (l != null) {
                assertFalse("accepted list carries '<' in selectors", l.selectorsJson.contains("<"))
                assertFalse(l.selectorsJson.contains("__YTF_"))
                assertTrue(l.version in 1..FilterList.MAX_VERSION.toInt())
            }
        }
    }
    @Test fun hugeAndOddInputs_regression() {
        assertNull(FilterList.parse(null)); assertNull(FilterList.parse("")); assertNull(FilterList.parse("null")); assertNull(FilterList.parse("[]"))
        assertNull(FilterList.parse("x".repeat(FilterList.MAX_BYTES + 1)))
        assertNull(FilterList.parse("{\"a\":".repeat(100) + "1" + "}".repeat(100)))
    }

    // ---------------- signature
    private fun keyPair() = java.security.KeyPairGenerator.getInstance("EC").also { it.initialize(256) }.generateKeyPair()
    private fun sign(k: java.security.PrivateKey, t: String) = java.util.Base64.getEncoder().encodeToString(
        java.security.Signature.getInstance("SHA256withECDSA").also { it.initSign(k); it.update(t.toByteArray()) }.sign())
    @Test fun signatureOddInputsAreAllFalse_regression() {
        val kp = keyPair(); val good = sign(kp.private, base)
        assertTrue(FilterVerifier.verify(base, good, kp.public))
        assertTrue(FilterVerifier.verify(base, "  $good\n", kp.public))
        for (bad in listOf<String?>(null, "", " ", "!!!", good.dropLast(4), good.drop(4), good + "AAAA", "A".repeat(5000), good.replace('A', 'B').takeIf { it != good }, "AAAA")) {
            assertFalse("sig '${bad?.take(20)}'", FilterVerifier.verify(base, bad, kp.public))
        }
        assertFalse(FilterVerifier.verify(base + " ", good, kp.public))
        assertFalse(FilterVerifier.verify(base.replaceFirst("\"version\"", "\"version \""), good, kp.public))
        assertFalse("another key", FilterVerifier.verify(base, good, keyPair().public))
    }
    @Test fun everySingleByteFlipInTheSignatureFails_regression() {
        val kp = keyPair(); val sig = java.util.Base64.getDecoder().decode(sign(kp.private, base))
        for (i in sig.indices) { val m = sig.copyOf(); m[i] = (m[i].toInt() xor 1).toByte(); assertFalse("byte $i", FilterVerifier.verify(base, java.util.Base64.getEncoder().encodeToString(m), kp.public)) }
    }
    @Test fun aMegabyteBodyWithAGarbageSignatureIsRejectedFast_regression() {
        val big = base + " ".repeat(900_000)
        val t0 = System.nanoTime()
        assertFalse(FilterVerifier.verify(big, "MEUCIQDx", FilterVerifier.embeddedKey))
        assertTrue((System.nanoTime() - t0) / 1_000_000 < com.ytfocus.app.Slow.ms(5_000))
    }

    // ---------------- updater keeps the bundled / current list
    private class Fx(val r: FilterFetcher.R) : FilterFetcher { override fun get(url: String, etag: String?) = r }
    private fun updateWith(r: FilterFetcher.R, verify: (String, String?) -> Boolean = { t, s -> FilterVerifier.verify(t, s) }): Triple<FilterUpdater.Outcome, FilterList?, FilterList> {
        val cur = FilterList.parse(base)!!
        val store = FilterStore(tmp.newFolder(), verify)
        var applied: FilterList? = null
        val o = FilterUpdater.update(cur, store, Fx(r), 1_000L, true, listOf("u1", "u2")) { applied = it }
        return Triple(o, applied, cur)
    }
    @Test fun unsignedOrBadlySignedBodiesNeverApply_regression() {
        val newer = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": 999")
        for (sig in listOf<String?>(null, "", "garbage", "MEUCIQ==")) {
            val (o, applied, _) = updateWith(FilterFetcher.R.Ok(newer, "\"e\"", sig))
            assertNull(applied); assertEquals(FilterUpdater.Outcome.REJECTED, o)
        }
    }
    @Test fun signedButBrokenOlderOrTruncatedBodiesNeverApply_regression() {
        val ok = { _: String, _: String? -> true }   /* signature stage passes: the parse and version rules are what is under test */
        val cur = FilterList.parse(base)!!
        val older = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": ${maxOf(1, cur.version - 1)}")
        for (b in listOf(base.take(base.length / 2), "", "{}", "[]", older, base, "\u0000".repeat(100), base.replace("\"css\"", "\"css2\""))) {
            val (o, applied, _) = updateWith(FilterFetcher.R.Ok(b, null, "x"), ok)
            assertNull("body of ${b.length} chars was applied", applied)
            assertTrue("$o for a body of ${b.length} chars", o == FilterUpdater.Outcome.REJECTED || o == FilterUpdater.Outcome.UNCHANGED || o == FilterUpdater.Outcome.STALE || o == FilterUpdater.Outcome.OFFLINE)
        }
    }
    @Test fun failuresAndNotModifiedKeepTheCurrentList_regression() {
        for (r in listOf(FilterFetcher.R.Fail, FilterFetcher.R.NotModified)) { val (_, applied, _) = updateWith(r); assertNull(applied) }
    }
    @Test fun aFetcherThatThrowsIsNotSwallowedSilentlyIntoAnApply() {
        val store = FilterStore(tmp.newFolder())
        var applied = false
        try {
            FilterUpdater.update(FilterList.parse(base)!!, store, object : FilterFetcher { override fun get(url: String, etag: String?): FilterFetcher.R = throw RuntimeException("boom") }, 1L, true, listOf("u")) { applied = true }
        } catch (_: RuntimeException) { /* propagating is acceptable: HttpFilterFetcher itself never throws */ }
        assertFalse(applied)
    }

    // ---------------- cache on disk
    @Test fun corruptCacheFilesGiveNullNotACrash_regression() {
        val dir = tmp.newFolder()
        val f = File(dir, "filters.json")
        for (bytes in listOf(ByteArray(0), byteArrayOf(0xC3.toByte()), ByteArray(3_000_000) { 'a'.code.toByte() }, base.toByteArray().copyOf(100))) {
            f.writeBytes(bytes); File(dir, "filters.sig").writeText("zz")
            assertNull(FilterStore(dir).loadList())
        }
        f.delete(); assertNull(FilterStore(dir).loadList())
    }
    @Test fun aHandEditedCacheWithAValidLookingSignatureFileIsIgnored_regression() {
        val kp = keyPair(); val dir = tmp.newFolder()
        File(dir, "filters.json").writeText(base); File(dir, "filters.sig").writeText(sign(kp.private, base))
        assertNull("signed by another key", FilterStore(dir).loadList())
        assertNotNull(FilterStore(dir) { t, s -> FilterVerifier.verify(t, s, kp.public) }.loadList())
    }
    @Test fun etagWithControlCharactersIsDropped_regression() {
        val dir = tmp.newFolder(); val s = FilterStore(dir)
        s.save(base, "\"a\r\nX-Evil: 1\"", "sig")
        assertNull(s.etag())
        File(dir, "filters.etag").writeText("\u0001\u0002"); assertNull(s.etag())
    }
}
