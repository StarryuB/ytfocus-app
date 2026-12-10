package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/home-error-surface. Home shows 2 rows; what sorts first decides what the user sees. Two orderings were wrong: a certificate that
 * runs out soon sat under battery, data saver, private DNS and "notifications off", and a certificate that has ALREADY expired (the filter
 * cannot work) was still a tier-2 row, so two tier-2 notes could push it out of the card into "N more". Now: CERT_EXPIRING follows the
 * evidence rows (NO_PAGES, CANARY) and before the system limits; an expired one counts as tier 1. No new text.
 * RED: the certExpired parameter does not exist (compile error); the order asserts fail on the old order. NOT RUN (no gradle).
 */
class HomeErrorOrderTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private fun src(p: String) = file("src/main/java/com/ytfocus/app/$p", "app/src/main/java/com/ytfocus/app/$p").readText()

    @Test fun expiringCertComesBeforeTheSystemLimits() {
        assertEquals(listOf(Attn.CERT_EXPIRING, Attn.BATTERY_LIMIT), pickAttention(setOf(Attn.NOTIF_OFF, Attn.BATTERY_LIMIT, Attn.CERT_EXPIRING)).rows)
        assertEquals(listOf(Attn.CERT_EXPIRING, Attn.PRIVATE_DNS), pickAttention(setOf(Attn.NOTIF_OFF, Attn.PRIVATE_DNS, Attn.CERT_EXPIRING)).rows)
        assertTrue(Attn.CANARY.ordinal < Attn.CERT_EXPIRING.ordinal && Attn.CERT_EXPIRING.ordinal < Attn.BATTERY_LIMIT.ordinal)
    }
    @Test fun anExpiredCertIsTierOneAndFillsTheCard() {
        val s = setOf(Attn.NO_PAGES, Attn.CANARY, Attn.CERT_EXPIRING)
        assertEquals(listOf(Attn.NO_PAGES, Attn.CANARY), pickAttention(s).rows)
        assertEquals(listOf(Attn.CERT_EXPIRING, Attn.NO_PAGES), pickAttention(s, certExpired = true).rows)
        assertEquals(1, pickAttention(s, certExpired = true).more)
        assertEquals(listOf(Attn.CERT_EXPIRING, Attn.NO_PAGES, Attn.CANARY), statusAttention(s, certExpired = true))
    }
    @Test fun missingAndUntrustedStillBeatAnExpiredOne() {
        val s = setOf(Attn.CERT_EXPIRING, Attn.CERT_MISSING)
        assertEquals(listOf(Attn.CERT_MISSING, Attn.CERT_EXPIRING), pickAttention(s, certExpired = true).rows)
    }
    @Test fun homeStillShowsTheFirstTwoOfStatusForEverySubset() {
        val all = Attn.values()
        for (expired in listOf(false, true)) for (mask in 0 until (1 shl all.size)) {
            val set = all.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            assertEquals("mask $mask expired=$expired", statusAttention(set, certExpired = expired).filter { it.tier < 3 }.take(2), pickAttention(set, certExpired = expired).rows)
        }
    }
    @Test fun bothScreensPassTheExpiredFlag() {
        val h = src("ui/HomeScreen.kt").replace(Regex("\\s+"), "")
        assertTrue(h.contains("pickAttention(attentionSet(") && h.split("certExpired=").size - 1 >= 2)
    }
}
