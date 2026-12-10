package com.ytfocus.app.inject

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** red16. NOT COMPILED, NOT RUN. The *Real*, Shelf, EmptyShell, ChannelFeatured... tests call assumeTrue(dir exists) and show GREEN when /data/ytfocus is missing (a skip is reported as pass by the RC summary).
 *  With YTF_REQUIRE_REAL=1 (set it in run-rc.sh on the rig) a missing capture directory is RED instead. Without the variable this class does nothing, like before. */
class RealDataPresenceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun captureDirectoriesExistWhenTheRunRequiresThem() {
        if (System.getenv("YTF_REQUIRE_REAL") == null) return
        val dirs = listOf("YTF_REAL_DIR" to "/data/ytfocus/real", "YTF_REAL2_DIR" to "/data/ytfocus/real2", "YTF_REAL3_DIR" to "/data/ytfocus/real3", "YTF_REAL4EN_DIR" to "/data/ytfocus/real4en")
        val missing = dirs.map { File(System.getenv(it.first) ?: it.second) }.filter { !it.isDirectory || (it.listFiles()?.isEmpty() ?: true) }
        assertTrue("YTF_REQUIRE_REAL is set but these capture dirs are missing or empty (the real-data tests would skip as green): $missing", missing.isEmpty())
    }
}
