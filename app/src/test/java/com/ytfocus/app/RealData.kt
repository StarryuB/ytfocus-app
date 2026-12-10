package com.ytfocus.app

import org.junit.Assert.fail
import org.junit.Assume.assumeTrue

/** test-reliability9: real captures (/data/ytfocus/real*) are not in the repo. Without YTF_REQUIRE_REAL=1 their absence is a skip (dev box); with it (the RC) absence FAILS, so the filter is never green without the real payloads. */
internal object RealData {
    val required: Boolean get() = System.getenv("YTF_REQUIRE_REAL") == "1" || System.getProperty("ytf.require.real") == "1"
    fun require(cond: Boolean, msg: String = "real data absent (set YTF_REAL2_DIR; YTF_REQUIRE_REAL=1 makes this a failure)") {
        if (cond) return
        if (required) fail(msg) else assumeTrue(msg, false)
    }
}
