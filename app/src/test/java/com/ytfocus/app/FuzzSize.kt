package com.ytfocus.app

/** How many cases the seeded fuzz tests run. CI default 3000 with a fixed seed; a bigger run: -Dytf.fuzz.cases=N or the environment variable FUZZ_CASES=N. */
internal object FuzzSize {
    const val DEFAULT = 3000
    /** The system property wins, then the environment; anything that is not a positive integer is ignored. */
    fun parse(prop: String?, env: String?, default: Int = DEFAULT): Int =
        listOf(prop, env).firstNotNullOfOrNull { it?.trim()?.toIntOrNull()?.takeIf { n -> n > 0 } } ?: default
    fun cases(default: Int = DEFAULT): Int = parse(System.getProperty("ytf.fuzz.cases"), System.getenv("FUZZ_CASES"), default)
}
