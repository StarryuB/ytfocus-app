package com.ytfocus.app

import org.junit.Assert.fail
import org.junit.Assume.assumeTrue

/** test-reliability9: real captures (/work/ytf/real*) are not in the repo, and ten test classes call require().
 *  A missing capture used to be a skip unless YTF_REQUIRE_REAL=1, so a plain gradle run was green without the real
 *  payloads and the JVM gate counted the skip as a pass. The run has to declare which machine it is:
 *   - YTF_REQUIRE_REAL=1: the captures must be there; absent is a FAILURE (the RC on the rig).
 *   - YTF_NO_REAL=1: this machine has no captures, so absent is an explicit SKIP with the reason.
 *   - neither: a FAILURE that names both variables. A run that declares nothing does not get a green suite for free. */
internal object RealData {
    val required: Boolean get() = System.getenv("YTF_REQUIRE_REAL") == "1" || System.getProperty("ytf.require.real") == "1"
    val noRealHere: Boolean get() = System.getenv("YTF_NO_REAL") == "1" || System.getProperty("ytf.no.real") == "1"
    fun require(cond: Boolean, msg: String = "real data absent (set YTF_REAL2_DIR; YTF_REQUIRE_REAL=1 makes this a failure)") {
        if (cond) return
        when {
            required -> fail(msg)
            noRealHere -> assumeTrue("$msg (YTF_NO_REAL=1: this machine has no captures, so this test reports SKIPPED, never PASS)", false)
            else -> fail("$msg - and neither YTF_REQUIRE_REAL=1 (this run has the captures) nor YTF_NO_REAL=1 (this machine has none) is set: a run that declares nothing must not be green here")
        }
    }
}
