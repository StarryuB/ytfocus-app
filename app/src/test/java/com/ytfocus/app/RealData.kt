package com.ytfocus.app

import org.junit.Assert.fail
import org.junit.Assume.assumeTrue

/** test-reliability9, revised 2026-12-17: real captures (/work/ytf/real*) are not in the repo, and eleven test classes
 *  call require(). A missing capture used to be a plain skip, which the JVM gate counted as a pass; it then became a
 *  FAILURE when the run declared nothing, which made a correct tree red on every machine without the captures and read
 *  as a branch fault. The rule now:
 *   - YTF_REQUIRE_REAL=1: the captures must be there; absent is a FAILURE (the RC on the rig, or a run that claims them).
 *   - otherwise (YTF_NO_REAL=1, or nothing declared): a SKIP whose reason is printed and names both variables, so the
 *     reader sees why the check did not run and gradle counts it as skipped, never as a pass. */

internal object RealData {
    val required: Boolean get() = System.getenv("YTF_REQUIRE_REAL") == "1" || System.getProperty("ytf.require.real") == "1"
    val noRealHere: Boolean get() = System.getenv("YTF_NO_REAL") == "1" || System.getProperty("ytf.no.real") == "1"
    fun require(cond: Boolean, msg: String = "real data absent (set YTF_REAL2_DIR; YTF_REQUIRE_REAL=1 makes this a failure)") {
        if (cond) return
        /* a run that says it has the captures must have them: that absence is a real failure, not a missing machine */
        if (required) fail(msg)
        val why = "$msg - skipped, not passed: this machine has no captures. Point YTF_REAL2_DIR at them to run this " +
            "check, or set YTF_REQUIRE_REAL=1 to make their absence a failure (YTF_NO_REAL=1 says the same as leaving it unset)"
        println("SKIP $why")
        assumeTrue(why, false)
    }
}
