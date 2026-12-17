package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * lane/fuzz-verifier. FilterVerifier.verify / decodeKey and FilterUpdater with signed hostile bodies. SYNTHETIC: keys are generated here, never the app key.
 * Written, NOT compiled, NOT run (gradle paused). Expected values are DERIVED BY READING FilterList.kt and the JDK ECDSA provider behaviour
 * (strict DER decode: trailing bytes are an error; Base64.getDecoder accepts missing padding and rejects whitespace and URL-safe characters).
 * Goal: false / REJECTED / old list kept, never a throw. Tests named *_pin record behaviour that is not a defect.
 */
class FilterVerifierFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val key: KeyPair by lazy { ec() }
    private val other: KeyPair by lazy { ec() }
    private fun ec(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun sigBytes(text: String, k: KeyPair = key): ByteArray = Signature.getInstance("SHA256withECDSA").run { initSign(k.private); update(text.toByteArray(Charsets.UTF_8)); sign() }
    private fun sig(text: String, k: KeyPair = key): String = Base64.getEncoder().encodeToString(sigBytes(text, k))
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private val text = "{\"schema\":1,\"version\":7}"
    private val good: String by lazy { sig(text) }
    private fun ok(t: String, s: String?) = FilterVerifier.verify(t, s, key.public)
    private fun timed(label: String, limitMs: Long, f: () -> Unit) {
        val t0 = System.nanoTime(); f(); val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("$label took $ms ms", ms < com.ytfocus.app.Slow.ms(limitMs))
    }

    @Test fun aGoodSignatureVerifies_regression() { assertTrue(ok(text, good)); assertTrue(ok(text, "  $good\n")) }
    @Test fun nullEmptyBlankAndOversizeSignaturesAreFalse() {
        for (s in listOf(null, "", " ", "\n\t", "=", "====", "A".repeat(200), "A".repeat(201), "A".repeat(100_000), good + good, good + "A".repeat(200))) assertFalse(s?.length.toString(), ok(text, s))
        timed("16 MiB signature string", 2_000) { assertFalse(ok(text, "A".repeat(16 shl 20))) }
    }
    @Test fun everyTruncatedSignatureIsFalse() {
        val b = sigBytes(text)
        for (n in 0 until b.size) assertFalse("len $n of ${b.size}", ok(text, b64(b.copyOf(n))))
        val d = good.trimEnd('=')   /* dropLast(1) of a padded string only strips padding, which the decoder accepts */
        assertFalse(ok(text, d.dropLast(1))); assertFalse(ok(text, d.dropLast(4)))
    }
    @Test fun everySingleBitFlipIsFalse() {
        val b = sigBytes(text)
        val bad = ArrayList<String>()
        for (i in b.indices) for (bit in 0 until 8) { val c = b.copyOf(); c[i] = (c[i].toInt() xor (1 shl bit)).toByte(); if (ok(text, b64(c))) bad.add("byte $i bit $bit") }
        assertTrue("flipped signatures accepted: $bad", bad.isEmpty())
    }
    @Test fun wrongLengthSignaturesAreFalse() {
        val b = sigBytes(text)
        for (extra in listOf(byteArrayOf(0), ByteArray(8), ByteArray(100) { 1 }, byteArrayOf(0x30, 0))) assertFalse("trailing ${extra.size}", ok(text, b64(b + extra)))   // derived: JDK decodeSignature rejects trailing bytes
        assertFalse(ok(text, b64(ByteArray(64) { (it * 7).toByte() })))                                  // P1363-shaped raw r||s is not DER
        assertFalse(ok(text, b64(b.copyOfRange(2, b.size)))); assertFalse(ok(text, b64(byteArrayOf(0x30, 0x84.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 2, 1, 1))))
        assertFalse(ok(text, b64(byteArrayOf(0x30, 6, 2, 1, 0, 2, 1, 0)))); assertFalse(ok(text, b64(byteArrayOf(0x30, 6, 2, 1, 1, 2, 1, 1))))   // r = s = 0 and r = s = 1
    }
    @Test fun brokenBase64IsFalse() {
        for (s in listOf("!!!", "%%%%", good.replace('+', '-').replace('/', '_') + "-_", good.substring(0, 10) + "\n" + good.substring(10), good.substring(0, 10) + " " + good.substring(10),
            good.substring(0, good.length / 2) + "=" + good.substring(good.length / 2), good + "=", "\u0000$good", "$good\u0000", good.replace(good[5], '*'), "\uFF21".repeat(40))) assertFalse(s.take(12), ok(text, s))
    }
    @Test fun missingPaddingIsAccepted_pin() { assertTrue(ok(text, good.trimEnd('='))) }   // java.util.Base64 basic decoder: '=' is optional; the signed bytes are the same
    @Test fun aSignatureForOtherTextIsFalse() {
        for (t in listOf("$text ", " $text", text.replace("7", "8"), "\uFEFF$text", text + "\n", text.uppercase(), "", text.substring(1))) assertFalse(t.take(20), ok(t, good))
        assertFalse(ok(text, sig("x")))
    }
    @Test fun wrongKeyIsFalseAndNeverThrows() {
        assertFalse(FilterVerifier.verify(text, sig(text, other), key.public)); assertFalse(FilterVerifier.verify(text, good, other.public))
        assertFalse("embedded app key must not accept a test-key signature", FilterVerifier.verify(text, good))
        val rsa = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        assertFalse("RSA key given to the ECDSA check", FilterVerifier.verify(text, good, rsa.public))
    }
    @Test fun decodeKeyRejectsGarbageWithoutThrowing() {
        val k = Base64.getEncoder().encodeToString(key.public.encoded)
        for (s in listOf("", " ", "!!!", "A".repeat(100), k.dropLast(8), k.substring(0, k.length / 2), k + k, k.replace(k[20], '*'), "A".repeat(1 shl 20))) assertNull(s.take(10), FilterVerifier.decodeKey(s))
        val rsa = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        assertNull("RSA SPKI through the EC factory", FilterVerifier.decodeKey(Base64.getEncoder().encodeToString(rsa.public.encoded)))
        assertNotNull(FilterVerifier.decodeKey(k)); assertNotNull(FilterVerifier.embeddedKey)
    }
    @Test fun sixteenMiBBodyIsHandledInBoundedTime() {
        val big = "a".repeat(16 shl 20)
        timed("16 MiB, bad signature", 10_000) { assertFalse(ok(big, good)) }
        timed("16 MiB, good signature", 10_000) { assertTrue("verify itself has no size cap; callers bound it (fetcher 1 MB, parse MAX_BYTES)", ok(big, sig(big))) }
    }

    // ---------------- FilterUpdater with a real signature check and hostile bodies
    private val shipped: FilterList by lazy { FilterList.parse(File("../filters/filters.json").readText())!! }
    private fun listText(version: Int) = File("../filters/filters.json").readText().trim().replace(Regex("\"version\"\\s*:\\s*[^,}]+"), "\"version\":$version")
    private class Fake(val byUrl: Map<String, FilterFetcher.R>) : FilterFetcher { val asked = ArrayList<String>(); override fun get(url: String, etag: String?): FilterFetcher.R { asked.add(url); return byUrl[url] ?: FilterFetcher.R.Fail } }
    private fun store(): Pair<FilterStore, File> {
        val d = tmp.newFolder(); val s = FilterStore(d) { t, sg -> FilterVerifier.verify(t, sg, key.public) }
        s.save(listText(shipped.version), null, sig(listText(shipped.version))); return s to d
    }
    private fun run(vararg r: FilterFetcher.R, urls: List<String> = r.indices.map { "u$it" }): Triple<FilterUpdater.Outcome, FilterList?, Pair<FilterStore, File>> {
        val st = store(); var got: FilterList? = null
        val out = FilterUpdater.update(shipped, st.first, Fake(urls.zip(r).toMap()), 1_000_000_000_000L, true, urls) { got = it }
        return Triple(out, got, st)
    }
    private fun same(st: Pair<FilterStore, File>) = assertEquals(shipped, st.first.loadList())

    @Test fun aSignedNewerListIsApplied_regression() {
        val t = listText(shipped.version + 1); val (o, got, st) = run(FilterFetcher.R.Ok(t, null, sig(t)))
        assertEquals(FilterUpdater.Outcome.UPDATED, o); assertEquals(shipped.version + 1, got!!.version); assertEquals(shipped.version + 1, st.first.loadList()!!.version)
    }
    @Test fun badSignaturesNeverReplaceTheCachedList() {
        val t = listText(shipped.version + 1); val older = listText(shipped.version + 1) + " "; assertNotEquals(t, older)
        val cases = mapOf("other key" to sig(t, other), "null" to null, "empty" to "", "truncated" to good.take(40), "text of another list" to sig(older), "garbage" to "!!!", "huge" to "A".repeat(100_000))
        for ((name, sg) in cases) { val (o, got, st) = run(FilterFetcher.R.Ok(t, null, sg)); assertEquals(name, FilterUpdater.Outcome.REJECTED, o); assertNull(name, got); same(st) }
    }
    @Test fun aValidlySignedButHostileBodyIsRejectedAndTheOldListStays() {
        val v = shipped.version + 1
        val bodies = mapOf("16 MiB" to "a".repeat(16 shl 20), "just over the cap" to "a".repeat(FilterList.MAX_BYTES + 1), "truncated" to listText(v).let { it.substring(0, it.length / 2) },
            "double BOM" to "\uFEFF\uFEFF" + listText(v), "NUL css" to listText(v).replaceFirst(Regex("\"css\"\\s*:\\s*\""), "\"css\":\"\\\\u0000").also { assertNotEquals(listText(v), it) }, "deep" to "{\"d\":" + "[".repeat(10_000) + "]".repeat(10_000) + "," + listText(v).substring(1))
        /* a body that is not even a JSON object is the network answering, not a list this app refuses (FilterList.looksLikeList), so the
           two blobs of 'a' end as OFFLINE; every JSON-object body is a list attempt and stays a rejection */
        for ((name, b) in bodies) {
            var out: FilterUpdater.Outcome? = null
            timed("signed $name", 20_000) { out = run(FilterFetcher.R.Ok(b, null, sig(b))).also { same(it.third); assertNull(name, it.second) }.first }
            assertEquals(name, if (FilterList.shapeOf(b) == FilterList.Shape.LIST) FilterUpdater.Outcome.REJECTED else FilterUpdater.Outcome.OFFLINE, out)
        }
    }
    @Test fun aSignedReplayOfTheSameOrOlderVersionIsUnchanged() {
        for (v in listOf(shipped.version, shipped.version - 1).filter { it >= 1 }) { val t = listText(v); val (o, got, st) = run(FilterFetcher.R.Ok(t, null, sig(t))); assertEquals(v.toString(), if (v == shipped.version) FilterUpdater.Outcome.UNCHANGED else FilterUpdater.Outcome.STALE, o); assertNull(got); same(st) }
    }
    @Test fun aBadFirstMirrorFallsThroughToAGoodSecondOne() {
        val t = listText(shipped.version + 1)
        val (o, got, _) = run(FilterFetcher.R.Ok(t, null, sig(t, other)), FilterFetcher.R.Ok(t, null, sig(t)))
        assertEquals(FilterUpdater.Outcome.UPDATED, o); assertEquals(shipped.version + 1, got!!.version)
    }
    @Test fun aNotModifiedAnswerWithoutAnETagIsNotTrusted() {
        /* RED by reading: update() counts any NotModified as UNCHANGED (and stamps lastChecked) even when no If-None-Match was sent, so a mirror that always says 304 pins the list. */
        val st = store(); st.second.resolve("filters.etag").delete()
        val out = FilterUpdater.update(shipped, st.first, Fake(mapOf("u0" to FilterFetcher.R.NotModified)), 1_000_000_000_000L, true, listOf("u0")) { fail("no new list") }
        assertNotEquals(FilterUpdater.Outcome.UNCHANGED, out); same(st)
    }
}
