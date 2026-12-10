package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** stale-id2-guard: a recover thread that passed its epoch check must not post "filter stopped" (id 2) or tear down after a Stop + Start moved the run on; and the rig gets an ordered, debug-only trail of the lifecycle points. Source-scan tests (no compile-time dependency on new symbols). */
class StaleId2GuardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val src = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
    private fun notifyBody() = SrcPin.between(src, "privatefunnotifyStoppedIfUnexpected(", "Log.w(TAG,\"alertnotifyfailed\"")

    @Test fun recoverThreadPassesItsEpochToTheNotify() {
        val thread = SrcPin.between(src, "thread(name=\"ytfocus-recover\")", "overridefunonStartCommand")
        assertTrue(thread.contains("notifyStoppedIfUnexpected(ep=ep)"))
    }

    @Test fun recoverThreadRechecksTheEpochBeforeTearDown() {
        val thread = SrcPin.between(src, "thread(name=\"ytfocus-recover\")", "overridefunonStartCommand")
        val n = thread.indexOf("notifyStoppedIfUnexpected(ep=ep)")
        val t = thread.lastIndexOf("tearDown(onlyRun=ep)")
        assertTrue(n >= 0 && t > n)
        assertTrue("no epoch re-check between the notify and tearDown", thread.substring(n, t).contains("!epoch.isCurrent(ep)"))
    }

    @Test fun notifySkipsAStaleRunBeforeItSetsStopRequested() {
        val b = notifyBody()
        assertTrue(b.contains("ep:Int?=null"))
        val stale = b.indexOf("!epoch.isCurrent(ep)")
        val stop = b.indexOf("stopRequested=true")
        assertTrue("no epoch check", stale >= 0)
        assertTrue("the check must come before stopRequested = true (a stale call must not stop the new run)", stale < stop)
    }

    @Test fun notifyRechecksRightBeforeThePost() {
        val b = notifyBody()
        val last = b.lastIndexOf("!epoch.isCurrent(ep)")
        val post = b.indexOf("nm.notify(2")
        assertTrue(post > 0)
        assertTrue("the last epoch check must sit just before nm.notify(2", last in 0 until post && post - last < 400)
        assertTrue("two checks expected", b.indexOf("!epoch.isCurrent(ep)") != last)
    }

    @Test fun lifecycleTrailIsDebugOnlyAndHasNoUiText() {
        assertTrue(src.contains("privatefunlife(m:String)=com.ytfocus.app.Dbg.i(TAG,\"life:\$m\")"))
        val calls = Regex("""life\("""").findAll(src).count()
        assertTrue("only $calls life( calls", calls >= 14)
        assertFalse(src.contains("life(getString"))
        assertFalse(src.contains("life(R.string"))
    }

    @Test fun lifecycleTrailCoversRevokeDestroyNotifyAndBothClears() {
        assertTrue(src.contains("Log.w(TAG,\"onRevoke\")life("))
        assertTrue(src.contains("Log.w(TAG,\"onDestroy\")life("))
        assertTrue(src.contains("life(\"notify(2)posted"))
        assertEquals("clear points", 3, Regex("""life\("start:(accept,clearalerts|clearalerts|running)""").findAll(src).count())
    }

    @Test fun everyEarlyReturnOfOnStartCommandIsLogged() {
        val b = SrcPin.between(src, "overridefunonStartCommand", "privatefunbuildRunningNotification")
        val returns = Regex("""return(START_NOT_STICKY|START_STICKY)""").findAll(b).map { it.range.first }.toList()
        assertTrue(returns.size >= 10)
        /* each return is preceded, within its own branch (300 chars), by a life( call or by failStart(...) (which logs) */
        for (r in returns) {
            val w = b.substring(maxOf(0, r - 300), r)
            if (r == returns.last()) continue   /* the final success return follows "vpn established" */
            assertTrue("a return at $r has no life( or failStart before it: ...${w.takeLast(120)}", w.contains("life(") || w.contains("failStart("))
        }
    }
}
