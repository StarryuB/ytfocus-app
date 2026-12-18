package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

/**
 * Vietnamese typed with Telex, VNI or Gboard may reach the keyword box as NFC (one code point per letter),
 * NFD (base + combining marks) or a mix (for example the horn as a base letter, the tone as a mark).
 * Titles in YouTube JSON or DOM can be in any of these forms too. Every pairing must match in every mode.
 */
class KeywordNfdTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)
    private fun nfd(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    /** Base letter precomposed with its shape mark (ê ô ơ ư ă â), tone as a separate combining mark. */
    private fun mixed(s: String): String {
        val d = nfd(s); val sb = StringBuilder(); var i = 0
        while (i < d.length) {
            val c = d[i]
            val next = d.getOrNull(i + 1)
            val shape = next != null && next in "\u0302\u0306\u031B" && c.isLetter()
            if (shape) { sb.append(nfc("" + c + next)); i += 2 } else { sb.append(c); i++ }
        }
        return sb.toString()
    }
    private fun forms(s: String) = listOf(nfc(s), nfd(s), mixed(s))
    /* the page hands every text in both forms; passing the folded text alone makes an accented keyword miss on this side
       only (found 2026-12-17, the same contract bug as the parity fixture) */
    private fun hit(kw: String, title: String) = JsonFilter.Kw(kw).matches(title)

    @Test fun formsReallyDiffer() {
        val w = "tiếng Việt ướt"
        assertTrue(nfc(w) != nfd(w))
        assertTrue(mixed(w) != nfc(w) && mixed(w) != nfd(w))
    }

    @Test fun everyKeywordFormMatchesEveryTitleForm() {
        val cases = listOf("tiếng Việt" to "Cách dạy con tiếng Việt", "đường" to "Đường về nhà", "ướt" to "Mưa ướt áo",
            "Đại" to "Đại học", "đồng hồ" to "ĐỒNG HỒ đẹp")
        for ((kw, title) in cases) for (k in forms(kw)) for (t in forms(title)) {
            assertTrue("contains kw=$k title=$t", hit(k, t))
            assertTrue("exact kw=$k title=$t", hit("=$k", t))
        }
    }

    @Test fun startsWithAndExclusionsIgnoreForm() {
        for (k in forms("tiếng")) for (t in forms("Tiếng Việt hay")) {
            assertTrue("starts kw=$k", hit("^$k", t))
            assertFalse("starts-with must not match mid-title", hit("^$k", nfc("Học tiếng Việt").let { x -> forms(x).first { it == t || true } }))
        }
        for (k in forms("quảng cáo")) for (t in forms("Nhạc quảng cáo hay")) {
            assertFalse("exclusion kw=$k", hit("nhac !$k", t))
            assertFalse("exact exclusion kw=$k", hit("nhac !=$k", t))
        }
        for (k in forms("quảng cáo")) for (t in forms("Nhạc hay")) assertTrue(hit("nhac !$k", t))
    }

    @Test fun capitalDAndSmallDFold() {
        for (t in forms("ĐẠI HỌC Đà Nẵng")) {
            assertTrue(hit("dai hoc", t)); assertTrue(hit("đại học", t)); assertTrue(hit("ĐÀ NẴNG", t)); assertTrue(hit("da nang", t))
        }
        assertEquals(JsonFilter.norm("Đđ"), "dd")
    }

    @Test fun normIsStableAcrossForms() {
        for (s in listOf("Nguyễn Văn Ưu", "Phở bò Hà Nội", "Quỳnh", "Đức Thịnh")) {
            val ref = JsonFilter.norm(nfc(s))
            for (f in forms(s)) assertEquals(ref, JsonFilter.norm(f))
        }
    }

    @Test fun channelNamesAlsoIgnoreForm() {
        /* The invariant is unchanged: every NFC/NFD/mixed form of the SAME channel name matches. What was wrong is the
           input: the matcher was handed the folded text, so an accented "=" keyword (exact form) could never match it.
           It now gets the name as the page would give it, and each assertion says which form failed (2026-12-17). */
        val name = "Thơ Nguyễn"
        val kw = JsonFilter.Kw("=" + nfd(name))
        val a = nfc(name)
        val b = mixed(name)
        assertTrue("NFC form must match: name=" + name + " kwNfd=" + nfd(name) + " titleNfc=" + a, kw.matches(a))
        assertTrue("mixed form must match: name=" + name + " kwNfd=" + nfd(name) + " titleMixed=" + b, kw.matches(b))
        /* Negative case, so an over-correction goes red: the keyword carries its own accents, so under the owner's rule of
           2026-12-17 it must not fold onto a different accent (Nguyễn vs Nguyên). A prefix of the name would not test
           this - "=" matches a channel containing it. */
        assertFalse("a different accent must not match: kwNfd=" + nfd(name) + " title=Thơ Nguyên", kw.matches("Thơ Nguyên"))
    }
}
