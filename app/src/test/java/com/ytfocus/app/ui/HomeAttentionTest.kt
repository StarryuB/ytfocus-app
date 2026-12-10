package com.ytfocus.app.ui

import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.BackgroundLimits
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Attention card picker (pure function). UX round 4: at most 2 rows between the button and the Blocks card, tier 1 over tier 2, tier 3 only on Status. */
class HomeAttentionTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun nothingActiveGivesNoCard() = assertEquals(AttentionPick(emptyList(), 0), pickAttention(emptySet()))

    @Test fun oneItemIsOneRow() = assertEquals(AttentionPick(listOf(Attn.BATTERY_LIMIT), 0), pickAttention(setOf(Attn.BATTERY_LIMIT)))

    @Test fun tierOneBeatsTierTwo() =
        assertEquals(AttentionPick(listOf(Attn.CERT_MISSING, Attn.NO_PAGES), 1),
            pickAttention(setOf(Attn.NOTIF_OFF, Attn.NO_PAGES, Attn.CERT_MISSING)))

    @Test fun tierThreeNeverShowsNorCounts() {
        assertEquals(AttentionPick(emptyList(), 0), pickAttention(setOf(Attn.PAGES_FILTERED)))
        assertEquals(AttentionPick(listOf(Attn.DATA_SAVER), 0), pickAttention(setOf(Attn.PAGES_FILTERED, Attn.DATA_SAVER)))
    }

    @Test fun twoTierOneFillTheCardAndTheRestCount() =
        assertEquals(AttentionPick(listOf(Attn.CERT_MISSING, Attn.CERT_UNTRUSTED), 2),
            pickAttention(setOf(Attn.LOCKDOWN_OFF, Attn.CERT_UNTRUSTED, Attn.CERT_MISSING, Attn.CANARY)))

    /** Every one of the 2^11 subsets: top two by (tier, declaration order), the rest of tier 1 and 2 counted, tier 3 ignored. */
    @Test fun everySubsetFollowsThePriorityTable() {
        val all = Attn.values()
        for (mask in 0 until (1 shl all.size)) {
            val set = all.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            val shown = all.filter { it in set && it.tier < 3 }.sortedWith(compareBy({ it.tier }, { it.ordinal }))
            assertEquals("mask $mask", AttentionPick(shown.take(2), maxOf(0, shown.size - 2)), pickAttention(set))
        }
    }

    @Test fun maxIsRespected() =
        assertEquals(AttentionPick(listOf(Attn.CERT_MISSING), 2), pickAttention(setOf(Attn.CERT_MISSING, Attn.CANARY, Attn.NO_PAGES), max = 1))

    /** Attention notes are short: at most 45 characters in EN and VI (the plural is checked with a two-digit number). */
    @Test fun attentionNotesAreAtMost45Chars() {
        for (d in listOf("values", "values-vi")) {
            val s = File("src/main/res/$d/strings.xml").readText()
            for (k in listOf("attn_battery", "attn_data_saver", "attn_lockdown", "attn_cert_missing", "attn_cert_untrusted")) {
                val v = Regex("name=\"$k\">(.*?)</string>").find(s)?.groupValues?.get(1) ?: error("$d $k missing")
                assertTrue("$d $k (${v.length}): $v", v.length <= 45)
            }
            val items = Regex("<plurals name=\"attn_cert_expiring\">([\\s\\S]*?)</plurals>").find(s)?.groupValues?.get(1) ?: error("$d plural missing")
            Regex("<item[^>]*>(.*?)</item>").findAll(items).forEach { m -> val v = m.groupValues[1].replace("%d", "30"); assertTrue("$d expiring: $v", v.length <= 45) }
        }
    }

    private fun set(ca: CaNote = CaNote.NONE, lockdown: Boolean = false, n: List<HomeNotice> = emptyList(), bg: BackgroundLimits.Note = BackgroundLimits.Note.NONE) = attentionSet(ca, lockdown, n, bg)

    @Test fun allGoodIsEmpty() = assertEquals(emptySet<Attn>(), set())

    @Test fun certStatesMapToTheirRows() {
        assertEquals(setOf(Attn.CERT_MISSING), set(ca = CaNote.MISSING))
        assertEquals(setOf(Attn.CERT_UNTRUSTED), set(ca = CaNote.PAUSED))
        assertEquals(setOf(Attn.CERT_EXPIRING), set(ca = CaNote.EXPIRING))
        assertEquals(emptySet<Attn>(), set(ca = CaNote.UNKNOWN))
    }

    @Test fun noticesAndLimitsMap() {
        assertEquals(setOf(Attn.NO_PAGES, Attn.CANARY, Attn.PRIVATE_DNS, Attn.NOTIF_OFF, Attn.PAGES_FILTERED),
            set(n = listOf(HomeNotice.CA, HomeNotice.NO_PAGES, HomeNotice.CANARY, HomeNotice.PRIVATE_DNS, HomeNotice.NOTIF_OFF, HomeNotice.PAGES_FILTERED)))
        assertEquals(setOf(Attn.BATTERY_LIMIT, Attn.LOCKDOWN_OFF), set(lockdown = true, bg = BackgroundLimits.Note.BATTERY))
        assertEquals(setOf(Attn.DATA_SAVER), set(bg = BackgroundLimits.Note.DATA_SAVER))
    }

    @Test fun onlyPagesFilteredGivesNoCard() = assertEquals(AttentionPick(emptyList(), 0), pickAttention(set(n = listOf(HomeNotice.PAGES_FILTERED))))

    /** Home layout (static): the card is not composed when empty (no 24 dp slot), keeps its liveRegion, Cert and Always-on rows carry no inline note (the lockdown message is the Attention row LOCKDOWN_OFF only). */
    @Test fun homeLayoutRules() {
        val t = File("src/main/java/com/ytfocus/app/ui/HomeScreen.kt").readText()
        assertTrue(t.contains("if (pick.rows.isNotEmpty()) Card {"))
        assertTrue("the live region sits on AttentionLive, per row", t.contains("AttentionLive(") && t.contains("semantics(mergeDescendants = true) { if (!quiet) liveRegion = LiveRegionMode.Polite }"))
        assertTrue(!t.contains("val line = homeLineNotice(notices)"))
        assertTrue(!t.contains("R.string.always_on_lockdown_note") && !t.contains("R.string.bg_battery_note") && !t.contains("R.string.home_cert_missing"))
    }

    /** Status lists every active item, all tiers, tier then declaration order, also while the filter is off (cert, lockdown, battery). */
    @Test fun statusListsEverythingInOrder() {
        assertEquals(emptyList<Attn>(), statusAttention(emptySet()))
        assertEquals(listOf(Attn.CERT_UNTRUSTED, Attn.LOCKDOWN_OFF, Attn.BATTERY_LIMIT, Attn.PAGES_FILTERED),
            statusAttention(setOf(Attn.PAGES_FILTERED, Attn.BATTERY_LIMIT, Attn.LOCKDOWN_OFF, Attn.CERT_UNTRUSTED)))
    }

    @Test fun statusSeesStoppedStateItems() =
        assertEquals(listOf(Attn.CERT_UNTRUSTED, Attn.BATTERY_LIMIT),
            statusAttention(attentionSet(CaNote.PAUSED, false, emptyList(), BackgroundLimits.Note.BATTERY)))

    /** A Wi-Fi proxy hides YouTube from the filter: tier 2 row on Home, listed on Status. */
    @Test fun proxyIsATierTwoItem() {
        assertEquals(2, Attn.PROXY.tier)
        assertEquals(setOf(Attn.PROXY), attentionSet(CaNote.NONE, false, emptyList(), BackgroundLimits.Note.NONE, proxy = true))
        assertEquals(emptySet<Attn>(), attentionSet(CaNote.NONE, false, emptyList(), BackgroundLimits.Note.NONE, proxy = false))
        assertEquals(listOf(Attn.PROXY), pickAttention(setOf(Attn.PROXY)).rows)
    }

    @Test fun proxyCountsInMoreAndStatusListsIt() {
        val all = setOf(Attn.CERT_UNTRUSTED, Attn.LOCKDOWN_OFF, Attn.PROXY)
        assertEquals(1, pickAttention(all).more)
        assertEquals(listOf(Attn.CERT_UNTRUSTED, Attn.LOCKDOWN_OFF, Attn.PROXY), statusAttention(all))
    }

    /** One order, one set of rows: Home shows the first two of what Status lists, for every combination. */
    @Test fun homeIsAlwaysTheFirstTwoOfStatus() {
        val all = Attn.values()
        for (mask in 0 until (1 shl all.size)) {
            val set = all.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            val status = statusAttention(set)
            assertEquals("mask $mask", status.filter { it.tier < 3 }.take(2), pickAttention(set).rows)
            assertEquals("tier order, mask $mask", status, status.sortedWith(compareBy({ it.tier }, { it.ordinal })))
        }
    }

    @Test fun echIsATierThreeItemStatusOnly() {
        assertEquals(3, Attn.ECH.tier)
        assertEquals(emptyList<Attn>(), pickAttention(setOf(Attn.ECH)).rows)
        assertEquals(0, pickAttention(setOf(Attn.LOCKDOWN_OFF, Attn.PROXY, Attn.ECH)).more)
        assertEquals(setOf(Attn.ECH), attentionSet(CaNote.NONE, false, emptyList(), BackgroundLimits.Note.NONE, ech = true))
        assertEquals(listOf(Attn.LOCKDOWN_OFF, Attn.PROXY, Attn.ECH), statusAttention(attentionSet(CaNote.NONE, true, emptyList(), BackgroundLimits.Note.NONE, proxy = true, ech = true)))
    }

    /** Status renders only through AttentionRow: no row text of its own (same strings as Home). */
    @Test fun statusPageHasNoRowTextOfItsOwn() {
        val f = listOf(java.io.File("src/main/java/com/ytfocus/app/ui/HomeScreen.kt"), java.io.File("app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt")).first { it.exists() }
        val src = f.readText()
        val page = src.substring(src.indexOf("fun StatusPage"), src.indexOf("private fun AttentionRow"))
        assertTrue("StatusPage must not own row text", !page.contains("R.plurals.status_ech") && !page.contains("R.string.attn_"))
        assertTrue("StatusPage must render AttentionRow", page.contains("AttentionRow("))
        val home = src.substring(src.indexOf("fun HomeScreen"), src.indexOf("fun StatusPage"))
        assertTrue("Home and Status use the same row composable", home.contains("AttentionRow("))
    }
}
