package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class FilterSigTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private val kp = KeyFactory().generate()
    private val other = KeyFactory().generate()
    private class KeyFactory { fun generate() = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair() }
    private fun sign(text: String, k: java.security.KeyPair = kp): String =
        Base64.getEncoder().encodeToString(Signature.getInstance("SHA256withECDSA").apply { initSign(k.private); update(text.toByteArray()) }.sign())
    private val verify: (String, String?) -> Boolean = { t, s -> FilterVerifier.verify(t, s, kp.public) }

    private class Fake(val r: FilterFetcher.R) : FilterFetcher { var calls = 0; override fun get(url: String, etag: String?): FilterFetcher.R { calls++; return r } }

    @Test fun embeddedKeyIsAValidP256Key() {
        val k = FilterVerifier.decodeKey(FilterVerifier.PUBLIC_KEY_B64)
        assertNotNull(k); assertEquals("EC", k!!.algorithm)
        assertEquals(k, FilterVerifier.embeddedKey)
    }

    @Test fun validSignatureAccepted() = assertTrue(FilterVerifier.verify(ver(3), sign(ver(3)), kp.public))
    @Test fun oneChangedByteRejected() = assertFalse(FilterVerifier.verify(ver(3).replaceFirst("ytf-hide-home", "ytf-hide-homf"), sign(ver(3)), kp.public))
    @Test fun trailingNewlineRejected() = assertFalse(FilterVerifier.verify(ver(3) + "\n", sign(ver(3)), kp.public))
    @Test fun missingOrEmptySignatureRejected() {
        assertFalse(FilterVerifier.verify(ver(3), null, kp.public)); assertFalse(FilterVerifier.verify(ver(3), "", kp.public)); assertFalse(FilterVerifier.verify(ver(3), "   ", kp.public))
    }
    @Test fun signatureOfOlderVersionRejectedOnNewerBody() = assertFalse(FilterVerifier.verify(ver(3), sign(ver(2)), kp.public))
    @Test fun brokenBase64AndGarbageRejected() {
        for (s in listOf("not base64!!", "====", "AAAA", sign(ver(3)).dropLast(6), sign(ver(3)) + "AAAA", "A".repeat(5000)))
            assertFalse(s.take(20), FilterVerifier.verify(ver(3), s, kp.public))
    }
    @Test fun signatureFromAnotherKeyRejected() = assertFalse(FilterVerifier.verify(ver(3), sign(ver(3), other), kp.public))
    @Test fun embeddedKeyRejectsOurTestSignature() = assertFalse(FilterVerifier.verify(ver(3), sign(ver(3))))
    @Test fun rawConcatSignatureRejected() {
        val der = Base64.getDecoder().decode(sign(ver(3))); assertFalse(FilterVerifier.verify(ver(3), Base64.getEncoder().encodeToString(der.copyOf(64)), kp.public))
    }

    @Test fun updaterAppliesOnlySignedHigherVersion() {
        val cur = FilterList.parse(ver(2))!!
        val store = FilterStore(File(tmp.root, "a"), verify)
        var got: FilterList? = null
        val out = FilterUpdater.update(cur, store, Fake(FilterFetcher.R.Ok(ver(3), "\"e\"", sign(ver(3)))), 1L, true, listOf("u")) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out); assertEquals(3, got!!.version)
        assertEquals(3, store.loadList()!!.version)
    }

    @Test fun updaterRejectsBadSignatureKeepsOldAndWritesNothing() {
        val cur = FilterList.parse(ver(2))!!
        for ((i, r) in listOf(
            FilterFetcher.R.Ok(ver(3), "\"e\"", null),
            FilterFetcher.R.Ok(ver(3), "\"e\"", sign(ver(2))),
            FilterFetcher.R.Ok(ver(3), "\"e\"", "@@@"),
            FilterFetcher.R.Ok(ver(3), "\"e\"", sign(ver(3), other)),
            FilterFetcher.R.Ok(ver(3).replace("ytf-hide-home", "ytf-hide-hom3"), "\"e\"", sign(ver(3)))
        ).withIndex()) {
            val store = FilterStore(File(tmp.root, "r$i"), verify)
            var applied = false
            val f = Fake(r)
            val out = FilterUpdater.update(cur, store, f, 1L, true, listOf("u1", "u2")) { applied = true }
            assertEquals("case $i", FilterUpdater.Outcome.REJECTED, out); assertFalse(applied)
            assertEquals("tries the mirror too", 2, f.calls)
            assertNull(store.loadList()); assertNull(store.etag())
        }
    }

    @Test fun signedFileWithHostileContentStillRejectedByParser() {
        val cur = FilterList.parse(ver(2))!!
        val evil = JSONHelper.withCss(base, "</style><script>x</script>").replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": 9")
        val store = FilterStore(File(tmp.root, "evil"), verify)
        assertEquals(FilterUpdater.Outcome.REJECTED, FilterUpdater.update(cur, store, Fake(FilterFetcher.R.Ok(evil, null, sign(evil))), 1L, true, listOf("u")) {})
    }
    private object JSONHelper { fun withCss(b: String, c: String) = org.json.JSONObject(b).let { it.put("css", it.getString("css") + "\n" + c).toString() } }

    @Test fun cacheEditedByHandOrWithoutSignatureIsIgnored() {
        val dir = File(tmp.root, "cache"); val store = FilterStore(dir, verify)
        store.save(ver(4), "\"e\"", sign(ver(4)))
        assertEquals(4, store.loadList()!!.version)
        File(dir, "filters.json").writeText(ver(4).replace("ytf-hide-home", "ytf-hide-hom3"))
        assertNull("edited cache", store.loadList())
        store.save(ver(5), "\"e\"", null)
        assertNull("cache with no signature", store.loadList())
        store.save(ver(6), "\"e\"", sign(ver(5)))
        assertNull("cache with signature of another version", store.loadList())
    }

    @Test fun defaultStoreIsStrict() {
        val store = FilterStore(File(tmp.root, "strict"))
        store.save(ver(4), null, sign(ver(4)))
        assertNull("default store uses the embedded key, our test key must not pass", store.loadList())
        assertFalse(store.accepts(ver(4), null))
    }
}
