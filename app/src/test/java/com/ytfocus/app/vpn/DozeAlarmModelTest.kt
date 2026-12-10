package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* lane/doze-standby-model. The watchdog alarm under Doze / standby / a missing exact-alarm permission, as far as pure code can say:
   which AlarmKind scheduleAlarm picks for every combination of sdk, permission and OS refusals, and what the user hears for each kind.
   Doze delays (setExactAndAllowWhileIdle fires at most about once per 9 min per app in Doze) cannot be modelled in the JVM: see docs/RIG_EXTRA_CHECKS.md R4.
   Not compiled, not run. */
class DozeAlarmModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val wd by lazy { read("src/main/java/com/ytfocus/app/vpn/Watchdog.kt", "app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt").filterNot { it.isWhitespace() } }

    @Test fun scheduleAlarmPicksTheKindTheTableSaysForEveryCombination() {
        for (sdk in intArrayOf(26, 30, 31, 32, 33, 34, 35)) for (canExact in listOf(true, false, null)) for (exactOk in listOf(true, false))
            for (inexactOk in listOf(true, false)) for (prefer in listOf(true, false)) {
                var exactCalls = 0; var inexactCalls = 0
                val k = scheduleAlarm(sdk, { canExact ?: throw SecurityException("x") }, { exactCalls++; if (!exactOk) throw SecurityException("no") }, { inexactCalls++; if (!inexactOk) throw IllegalStateException("too many") }, prefer)
                val mayExact = prefer && (sdk < 31 || canExact == true)
                val want = if (mayExact && exactOk) AlarmKind.EXACT else if (inexactOk) AlarmKind.INEXACT else AlarmKind.NONE
                val ctx = "sdk=$sdk canExact=$canExact exactOk=$exactOk inexactOk=$inexactOk prefer=$prefer"
                assertEquals(ctx, want, k)
                assertEquals("exact tried only when allowed $ctx", if (mayExact) 1 else 0, exactCalls)
                assertEquals("inexact only as the fallback $ctx", if (want == AlarmKind.EXACT) 0 else 1, inexactCalls)
            }
    }

    @Test fun theUserIsToldOncePerEpisodeOfNoAlarmAndTheNoticeGoesWhenAnAlarmIsBackForAnySeededRun() {
        for (seed in 1L..40L) {
            val rnd = java.util.Random(seed); val flag = MemoryFlag(); var shown = 0; var cleared = 0; var inEpisode = false; var episodes = 0
            repeat(200) {
                val kind = AlarmKind.values()[rnd.nextInt(3)]
                val r = WatchdogRestart.noAlarm({ shown++ }, flag, kind) { cleared++ }
                assertEquals(kind == AlarmKind.NONE, r)
                if (kind == AlarmKind.NONE) { if (!inEpisode) { episodes++; inEpisode = true } } else { inEpisode = false }
                assertEquals("seed $seed: one alert per episode", episodes, shown)
                assertEquals("seed $seed: the flag is up exactly while the episode lasts", inEpisode, flag.shown)
            }
            assertTrue("seed $seed: every ended episode cleared the notice", cleared == episodes - (if (inEpisode) 1 else 0))
        }
    }

    @Test fun everyAlarmTheWatchdogSetsTellsTheUserWhenNoneCouldBeSet() {
        // arm() (a start that worked), the crash restart, the rebuild restart and the task-removed reschedule all call Watchdog.schedule and used to drop its kind:
        // no alarm there means a running filter that nothing restarts, with no notice (StopAlert.NOALARM_ID says "the filter runs but no restart alarm could be set").
        val body = wd.substring(wd.indexOf("internalfunschedule("), wd.indexOf("classWatchdogReceiver"))
        assertTrue("schedule() itself reports a missing alarm through noAlarm", body.contains("WatchdogRestart.noAlarm("))
        assertTrue("and clears the notice when an alarm is set again", body.contains("StopAlert.clearNoAlarm("))
    }
}
