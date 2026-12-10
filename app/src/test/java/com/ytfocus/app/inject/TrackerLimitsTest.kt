package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/outcome-filtered. Every Tracker counter saturates at Int.MAX_VALUE (no wrap to a negative number that would hide a line
 * or turn "pages == 0" back on), and reset() clears EVERY field, including ones added later (found by reflection).
 * RED: the counters are plain `x++` and wrap at 2^31. SYNTHETIC, NOT run (gradle paused).
 */
class TrackerLimitsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun setInt(k: InjectEvidence.Tracker, name: String, v: Int) {
        val f = InjectEvidence.Tracker::class.java.getDeclaredField(name); f.isAccessible = true; f.setInt(k, v)
    }
    private fun getInt(k: InjectEvidence.Tracker, name: String): Int {
        val f = InjectEvidence.Tracker::class.java.getDeclaredField(name); f.isAccessible = true; return f.getInt(k)
    }

    @Test fun everyCounterSaturatesInsteadOfWrapping() {
        val k = InjectEvidence.Tracker()
        for (n in listOf("pages", "jsons", "skips", "pageSkips", "connects")) setInt(k, n, Int.MAX_VALUE)
        k.pageInjected(5); k.jsonFiltered(); k.jsonSkipped(); k.pageSkipped(); k.youtubeConnect(7)
        for (n in listOf("pages", "jsons", "skips", "pageSkips", "connects")) assertEquals("$n must stay at Int.MAX_VALUE", Int.MAX_VALUE, getInt(k, n))
        val s = k.snapshot(10)
        assertTrue(s.pages > 0 && s.jsons > 0 && s.skipped > 0 && s.pageSkipped > 0 && s.connects > 0)
        assertFalse("pages > 0 keeps the warning off", s.warn)
    }
    @Test fun oneBelowTheMaxStillCountsUp() {
        val k = InjectEvidence.Tracker(); setInt(k, "skips", Int.MAX_VALUE - 1)
        k.jsonSkipped(); assertEquals(Int.MAX_VALUE, k.snapshot(0).skipped)
        k.jsonSkipped(); assertEquals(Int.MAX_VALUE, k.snapshot(0).skipped)
    }
    @Test fun firstConnectIsNotRewrittenWhenConnectsWouldWrapToZero() {
        val k = InjectEvidence.Tracker(); k.youtubeConnect(1_000)
        setInt(k, "connects", Int.MAX_VALUE); k.youtubeConnect(9_999)
        val f = InjectEvidence.Tracker::class.java.getDeclaredField("firstConnectAt"); f.isAccessible = true
        assertEquals(1_000L, f.getLong(k))
    }
    @Test fun resetClearsEveryFieldEvenFutureOnes() {
        val k = InjectEvidence.Tracker()
        for (f in InjectEvidence.Tracker::class.java.declaredFields) {
            if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
            f.isAccessible = true
            when (f.type) {
                Int::class.javaPrimitiveType -> f.setInt(k, 7)
                Long::class.javaPrimitiveType -> f.setLong(k, 7L)
                Boolean::class.javaPrimitiveType -> f.setBoolean(k, true)
                else -> { val v = f.get(k); if (v is MutableCollection<*>) @Suppress("UNCHECKED_CAST") (v as MutableCollection<Any?>).add(1) }
            }
        }
        k.reset()
        for (f in InjectEvidence.Tracker::class.java.declaredFields) {
            if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
            f.isAccessible = true
            when (f.type) {
                Int::class.javaPrimitiveType -> assertEquals("${f.name} after reset", 0, f.getInt(k))
                Long::class.javaPrimitiveType -> assertEquals("${f.name} after reset", 0L, f.getLong(k))
                Boolean::class.javaPrimitiveType -> assertFalse("${f.name} after reset", f.getBoolean(k))
                else -> { val v = f.get(k); if (v is Collection<*>) assertTrue("${f.name} after reset", v.isEmpty()) }
            }
        }
    }
    @Test fun huge_values_format_without_throwing() {
        val s = InjectEvidence.Snapshot(Int.MAX_VALUE, Long.MAX_VALUE, Int.MAX_VALUE, false, Int.MAX_VALUE, true, Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE)
        assertTrue(InjectEvidence.notes(true, s).containsAll(setOf(InjectEvidence.Note.PAGES, InjectEvidence.Note.CANARY, InjectEvidence.Note.QUIC, InjectEvidence.Note.SKIPPED, InjectEvidence.Note.PAGE_SKIPPED)))
        for (n in listOf("%1\$d page(s)", "%1\$d")) assertTrue(String.format(n, s.skipped).isNotEmpty())
    }
}
