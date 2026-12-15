package com.ytfocus.app.ui

import com.ytfocus.app.R
import com.ytfocus.app.proxy.*
import com.ytfocus.app.vpn.BackgroundLimits
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random

/* lane/ca-install-flow-model. The CA states of Setup and Home as a seeded model over the pure functions: CaInstall.scanStore + verdict (what the Android CA store looks like),
   caNote -> attentionSet -> pickAttention, homeStatusLine, statusNone/statusCertFallback, CaTrustState.justInstalled, caStepsRes (Android 11-13 / 14+ / Honor), and the
   texts those states show (en and vi present, not blank, different from each other).
   Oracles are written from the rules in the docs of those functions, not copied from their code. A state that shows no row where the CA is the problem, or the wrong row, is red.
   No product gap found by reading; pins. NOT COMPILED, NOT RUN. */
class CaInstallFlowModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261208L
    private val cases = minOf(com.ytfocus.app.FuzzSize.cases(), 300)

    /* ---------- the store: not installed, an older CA, user vs ROM, unreadable aliases, removed after it ran ---------- */

    private class Store(val aliases: List<String>, val bytes: Map<String, ByteArray?>, val failing: Set<String>)

    private fun store(r: Random, ours: ByteArray): Store {
        val n = r.nextInt(13)
        val names = (0 until n).map { (if (r.nextBoolean()) "system:" else "user:") + "a$it" }
        val bytes = HashMap<String, ByteArray?>(); val failing = HashSet<String>()
        for (a in names) {
            bytes[a] = ByteArray(32).also { r.nextBytes(it) }
            if (r.nextInt(10) == 0) failing += a
            if (r.nextInt(20) == 0) bytes[a] = null
        }
        if (names.isNotEmpty() && r.nextInt(3) != 0) bytes[names[r.nextInt(n)]] = ours.copyOf()                       /* ours, in the user or the ROM list */
        if (names.size > 1 && r.nextInt(3) == 0) bytes[names[r.nextInt(n)]] = ours.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }   /* an older CA with the same name */
        return Store(names, bytes, failing)
    }

    private fun scan(s: Store, ours: ByteArray) = CaInstall.scanStore(ours, s.aliases) { a -> if (a in s.failing) throw java.io.IOException("alias $a") else s.bytes[a] }

    @Test fun seededStoresGiveTheVerdictTheRulesSay() {
        val r = Random(seed)
        val ours = ByteArray(32).also { r.nextBytes(it) }
        var t = 0; var f = 0; var u = 0
        repeat(cases) { i ->
            val s = store(r, ours)
            val sc = scan(s, ours)
            val readable = s.aliases.filter { it !in s.failing }
            val matched = readable.any { s.bytes[it]?.contentEquals(ours) == true }
            assertEquals("case $i total", s.aliases.size, sc.total)
            assertEquals("case $i user aliases", s.aliases.count { it.startsWith("user:") }, sc.userAliases)
            assertEquals("case $i errors", s.failing.size, sc.errors)
            assertEquals("case $i matched", matched, sc.matched)
            val want: Boolean? = if (matched) true else if (s.failing.isNotEmpty() || s.aliases.isEmpty()) null else false
            assertEquals("case $i verdict", want, CaInstall.verdict(sc))
            when (want) { true -> t++; false -> f++; null -> u++ }
        }
        assertTrue("all three verdicts occurred ($t/$f/$u)", t > 0 && f > 0 && u > 0)
    }

    @Test fun anOlderCaWithTheSameNameIsNotOurs() {
        val ours = byteArrayOf(1, 2, 3, 4); val old = byteArrayOf(1, 2, 3, 5)
        val sc = CaInstall.scanStore(ours, listOf("system:a", "user:old")) { if (it == "user:old") old else byteArrayOf(9) }
        assertFalse(sc.matched); assertEquals(false, CaInstall.verdict(sc))
    }

    @Test fun removedAfterItRanGoesFromTrueToFalseAndAnUnreadableStoreSaysNothing() {
        val ours = byteArrayOf(7, 7, 7)
        fun v(aliases: List<String>, read: (String) -> ByteArray?) = CaInstall.verdict(CaInstall.scanStore(ours, aliases, read))
        assertEquals(true, v(listOf("system:a", "user:x")) { if (it == "user:x") ours else byteArrayOf(1) })
        assertEquals(false, v(listOf("system:a")) { byteArrayOf(1) })
        assertNull(v(listOf("system:a", "user:x")) { if (it == "user:x") throw java.io.IOException() else byteArrayOf(1) })
        assertNull(v(emptyList()) { null })
    }

    /* ---------- Home: what each state shows ---------- */

    private val days = listOf(CA_DAYS_UNKNOWN, -400, -5, -1, 0, 1, 6, 29, 30, 31, 365)

    private fun rows(installed: Boolean?, d: Int, paused: Boolean, lockdown: Boolean = false, notices: List<HomeNotice> = emptyList()) =
        attentionSet(caNote(installed, d, paused), lockdown, notices, BackgroundLimits.Note.NONE)

    @Test fun everyCaStateWhereTheCaIsTheProblemShowsACertificateRow() {
        for (installed in listOf(true, false, null)) for (d in days) for (paused in listOf(false, true)) for (lockdown in listOf(false, true)) {
            val tag = "installed=$installed days=$d paused=$paused lockdown=$lockdown"
            val set = rows(installed, d, paused, lockdown)
            val certRows = set.filter { it == Attn.CERT_MISSING || it == Attn.CERT_UNTRUSTED || it == Attn.CERT_EXPIRING }
            val problem = installed == false || (installed == true && (paused || (d != CA_DAYS_UNKNOWN && d <= 30)))
            if (problem) {
                assertTrue("$tag: the CA is the problem and no certificate row is set", certRows.isNotEmpty())
                val pick = pickAttention(set, certExpired = caExpired(d))
                assertTrue("$tag: the card hides every certificate row", pick.rows.any { it in certRows })
            } else assertTrue("$tag: a certificate row with nothing wrong: $certRows", certRows.isEmpty())
            when (installed) {
                false -> assertEquals(tag, listOf(Attn.CERT_MISSING), certRows)
                true -> if (paused) assertEquals(tag, listOf(Attn.CERT_UNTRUSTED), certRows)
                null -> assertTrue("$tag: unknown must not claim missing/untrusted", certRows.isEmpty())
            }
        }
    }

    @Test fun aMissingCertificateIsFirstOnTheCardAndTheStatusLineAgrees() {
        for (d in days) for (paused in listOf(false, true)) {
            val set = rows(false, d, paused, lockdown = true, notices = listOf(HomeNotice.NO_PAGES))
            assertEquals(Attn.CERT_MISSING, pickAttention(set).rows.first())
            assertEquals(StatusLine.NEEDS_CERT, homeStatusLine(running = true, certInstalled = false, paused = paused, warnNoPages = true))
            assertEquals(StatusLine.OFF, homeStatusLine(running = false, certInstalled = false, paused = paused, warnNoPages = false))
        }
    }

    @Test fun pausedByRepeatedRejectionIsNeedsCertEvenWhenTheStoreScanIsUnknown() {
        assertEquals(StatusLine.NEEDS_CERT, homeStatusLine(running = true, certInstalled = true, paused = true, warnNoPages = false))
        assertEquals(StatusLine.NEEDS_CERT, homeStatusLine(running = true, certInstalled = null, paused = true, warnNoPages = false))
    }

    @Test fun anExpiredCertificateOutranksTierTwoRowsAndAnExpiringOneDoesNot() {
        val expired = rows(true, -1, false, notices = listOf(HomeNotice.NO_PAGES))
        assertEquals(listOf(Attn.CERT_EXPIRING), pickAttention(expired, max = 1, certExpired = caExpired(-1)).rows)
        val soon = rows(true, 5, false, notices = listOf(HomeNotice.NO_PAGES))
        assertEquals("tier 2 in declaration order: NO_PAGES before CERT_EXPIRING", listOf(Attn.NO_PAGES), pickAttention(soon, max = 1, certExpired = caExpired(5)).rows)
        assertFalse(caExpired(0)); assertTrue(caExpired(-1)); assertFalse(caExpired(CA_DAYS_UNKNOWN))
    }

    @Test fun theWarningWindowBoundaryIsThirtyDays() {
        assertEquals(CaNote.EXPIRING, caNote(true, 30, false)); assertEquals(CaNote.NONE, caNote(true, 31, false))
        assertEquals(CaNote.UNKNOWN, caNote(true, CA_DAYS_UNKNOWN, false))
        assertEquals("an unknown length of life is not shown on Home", emptySet<Attn>(), rows(true, CA_DAYS_UNKNOWN, false))
    }

    @Test fun statusPageIsNeverEmptyBeforeTheScanAnswers() {
        for (installed in listOf(true, false, null)) {
            assertEquals(installed != null, statusNone(emptyList(), installed))
            assertEquals(installed == null, statusCertFallback(emptyList(), installed))
        }
        assertFalse(statusNone(listOf(Attn.CERT_MISSING), true)); assertFalse(statusCertFallback(listOf(Attn.CERT_MISSING), null))
    }

    /* Home keeps what it knew when a re-scan is unreadable (HomeScreen: if (inst != null) certInstalled = inst): replay random scan sequences */
    @Test fun aRemovedCaIsShownAndAnUnreadableScanDoesNotHideIt() {
        val r = Random(seed)
        repeat(cases) { i ->
            var known: Boolean? = null; var last: Boolean? = null
            val seq = (0 until 1 + r.nextInt(8)).map { listOf(true, false, null)[r.nextInt(3)] }
            for (inst in seq) {
                val was = known
                if (inst != null) known = inst
                if (inst != null) last = inst
                if (CaTrustState.justInstalled(was, inst ?: was ?: false)) assertTrue("case $i: justInstalled only from a known 'not installed'", was == false && inst == true)
            }
            val set = rows(known, 365, false)
            assertEquals("case $i $seq: last known read decides", last == false, Attn.CERT_MISSING in set)
        }
        assertFalse(CaTrustState.justInstalled(null, true)); assertFalse(CaTrustState.justInstalled(true, true)); assertFalse(CaTrustState.justInstalled(false, false)); assertTrue(CaTrustState.justInstalled(false, true))
    }

    /* ---------- Android versions: which steps and which Settings entry ---------- */

    @Test fun stepsFollowTheAndroidVersionAndHonor() {
        for (sdk in 30..36) for ((m, b) in listOf("google" to "google", "samsung" to "samsung", "HONOR" to "honor", null to "Honor", "Xiaomi" to null)) {
            /* the app opens the nested page itself on 13+, so step 1 is Encryption & credentials on every version */
            val want = if (CaInstall.isHonor(m, b)) R.string.ca_steps_honor else R.string.setup_cert_steps
            assertEquals("sdk=$sdk $m/$b", want, caStepsRes(sdk, m, b))
        }
        /* a 13+ build without the nested activity falls back to the Security page: step 1 is More security settings again */
        for (sdk in 33..36) assertEquals("sdk=$sdk fallback", R.string.setup_cert_steps_14, caStepsRes(sdk, "google", "google", nestedPageOpened = false))
        for (sdk in 30..32) assertEquals("sdk=$sdk fallback", R.string.setup_cert_steps, caStepsRes(sdk, "google", "google", nestedPageOpened = false))
        assertEquals(R.string.ca_steps_honor, caStepsRes(34, "HONOR", "honor", nestedPageOpened = false))
        for (sdk in 30..36) assertTrue("sdk $sdk uses the Settings flow, not the dead KeyChain intent", CaInstall.needsSettingsFlow(sdk))
        assertFalse(CaInstall.needsMoreSecuritySettings(32)); assertTrue(CaInstall.needsMoreSecuritySettings(33)); assertTrue(CaInstall.needsMoreSecuritySettings(36))
        assertFalse(CaInstall.isHonor("google", "pixel")); assertTrue(CaInstall.isHonor(" Honor ", null)); assertFalse(CaInstall.isHonor(null, null))
        assertTrue(CaInstall.cromiteNeedsUserCertFlag { it == "org.cromite.cromite" }); assertFalse(CaInstall.cromiteNeedsUserCertFlag { it == "com.android.chrome" })
    }

    /* ---------- the words those states show ---------- */

    private fun resDir(): File = listOf("src/main/res", "app/src/main/res").map(::File).first { it.exists() }
    private fun valuesText(d: String): String = File(resDir(), d).listFiles { f -> f.name.endsWith(".xml") }!!.joinToString("\n") { it.readText() }
    private fun str(d: String, k: String): String? = Regex("""<string name="$k"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(valuesText(d))?.groupValues?.get(1)

    @Test fun everyCaStateHasItsOwnTextInEnglishAndVietnamese() {
        val keys = listOf("attn_cert_missing", "attn_cert_untrusted", "attn_cert_expired", "cert_state_checking", "cert_state_ok", "ca_steps_honor", "setup_cert_steps", "setup_cert_steps_14", "ca_failed")
        for (k in keys) {
            val en = str("values", k); val vi = str("values-vi", k)
            assertTrue("en $k present and not blank", !en.isNullOrBlank()); assertTrue("vi $k present and not blank", !vi.isNullOrBlank())
            assertNotEquals("vi $k is still the English text", en, vi)
        }
        val distinct = listOf("attn_cert_missing", "attn_cert_untrusted", "attn_cert_expired", "cert_state_checking", "cert_state_ok").map { str("values", it) }
        assertEquals("two CA states share one text: $distinct", distinct.size, distinct.toSet().size)
        for (d in listOf("values", "values-vi")) assertTrue("$d: plural attn_cert_expiring", Regex("""<plurals name="attn_cert_expiring">""").containsMatchIn(valuesText(d)))
    }

    @Test fun stepsThirteenPlusNameTheNestedSettingsPathAndElevenToTwelveDoNot() {
        val s13 = str("values", "setup_cert_steps_14")!!; val s11 = str("values", "setup_cert_steps")!!
        assertTrue("13+ path goes through 'More security settings'", s13.contains("More security", ignoreCase = true))
        assertFalse("11-12 path has no extra level", s11.contains("More security", ignoreCase = true))
    }
}
