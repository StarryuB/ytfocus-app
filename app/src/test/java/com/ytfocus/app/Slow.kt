package com.ytfocus.app

/** test-reliability7: wall-clock bounds in tests scale with YTF_SLOW_FACTOR (env) or -Dytf.slow.factor: 1 by default, a loaded CI/rig sets 3 to 5. A bound answers "bounded, not hung", not "fast"; the base values are already generous. */
internal object Slow {
    val factor: Double = (System.getProperty("ytf.slow.factor") ?: System.getenv("YTF_SLOW_FACTOR"))?.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0
    fun ms(base: Long): Long = (base * factor).toLong()
    fun ms(base: Int): Long = ms(base.toLong())
    fun sec(base: Double): Double = base * factor
}

/** One polling wait for the tests (was a local copy in several): true when [cond] became true within [ms]. A wait for "X did not happen" needs a later event to prove the window, not this. */
internal object Eventually {
    fun waitUntil(ms: Long = 10_000, stepMs: Long = 10, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + Slow.ms(ms)
        while (System.currentTimeMillis() < end) { if (cond()) return true; Thread.sleep(stepMs) }
        return cond()
    }
}
