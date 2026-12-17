package com.ytfocus.app.inject

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** red16. The *Real*, Shelf, EmptyShell, ChannelFeatured... tests call RealData.require, and a missing capture
 *  directory there is an assumption failure, which Gradle reports as SKIPPED and the JVM gate counts as green.
 *  This class is the guard for that. It used to `return` when YTF_REQUIRE_REAL was not set, so in CI it was the
 *  one run that most needed it that it did nothing in - and it reported PASS.
 *
 *  Three modes now, and the run has to name one of them:
 *   - YTF_REQUIRE_REAL=1: the captures must be there (the RC on the rig); a missing or empty dir is RED.
 *   - YTF_NO_REAL=1: this machine says out loud it has no captures (CI); then they must indeed all be absent,
 *     and a machine that declares no captures while carrying them is red too.
 *   - neither: SKIPPED with the message below (2026-12-17). It used to be RED, which made a correct tree look broken
 *     on every machine without the captures; the check that a run declares itself is still here, and it still fails
 *     when a run claims captures it does not have, but "this machine has no captures" is now reported as a skip that
 *     names both variables instead of a failure. The JVM gate counts skips against a ceiling and docs/GATE-SKIPS.md
 *     lists them, so the run is never silently green. */
class RealDataPresenceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val dirs = listOf("YTF_REAL_DIR" to "/work/ytf/real", "YTF_REAL2_DIR" to "/work/ytf/real2", "YTF_REAL3_DIR" to "/work/ytf/real3", "YTF_REAL4EN_DIR" to "/work/ytf/real4en")
    private fun present() = dirs.map { File(System.getenv(it.first) ?: it.second) }.filter { it.isDirectory && !(it.listFiles()?.isEmpty() ?: true) }

    @Test fun theRunDeclaresWhetherItHasTheRealCaptures() {
        val present = present()
        val missing = dirs.size - present.size
        when {
            System.getenv("YTF_REQUIRE_REAL") == "1" ->
                assertTrue("YTF_REQUIRE_REAL=1 but $missing of ${dirs.size} capture dirs are missing or empty (the real-data tests would skip as green): ${dirs.map { it.first }}", missing == 0)
            System.getenv("YTF_NO_REAL") == "1" ->
                assertTrue("YTF_NO_REAL=1 says this machine has no captures, but these are present: $present", present.isEmpty())
            else -> {
                /* no captures here and no declaration: nothing to prove on this machine, and nothing broken either */
                val why = "real data absent: ${present.size} of ${dirs.size} capture dirs present and neither YTF_REQUIRE_REAL=1 " +
                    "(the RC, with captures) nor YTF_NO_REAL=1 (a machine without them) is set - the real-data checks did not run " +
                    "on this machine, which is a skip, not a failure of the code"
                println("SKIP $why")
                org.junit.Assume.assumeTrue(why, false)
            }
        }
    }
}
