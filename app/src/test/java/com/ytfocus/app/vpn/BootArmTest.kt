package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* After a reboot or an app update the filter is started at once, and the fallback alarm used to be set only
   when that start threw. A start whose process dies before startForeground never throws in our process (the
   system kills it), so it left no alarm at all and the filter stayed off until the app was opened
   (RESTART_PATHS.md row 7). The alarm is now set before the start; a start that works replaces it with the
   running tick. */
class BootArmTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val flat: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/Watchdog.kt"), File("app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt")).first { it.isFile }
            .readText().filterNot { it.isWhitespace() }
    }

    @Test fun thePreArmSetsTheAlarmForAFilterTheUserLeftOn() {
        val calls = ArrayList<String>()
        BootStart.preArm(armed = true) { calls += "arm" }
        assertEquals(listOf("arm"), calls)
    }

    /* A filter the user stopped has no choice recorded: nothing is armed and nothing starts. */
    @Test fun aFilterTheUserStoppedArmsNothing() {
        val calls = ArrayList<String>()
        BootStart.preArm(armed = false) { calls += "arm" }
        BootStart.run(armed = false, start = { calls += "start" }, fallback = { calls += "fallback" })
        assertTrue(calls.isEmpty())
    }

    /* A pre-arm that throws (no alarm can be set) must not stop the start itself: the filter is still better on
       than off, and Watchdog.schedule already reports the missing alarm (alert id 4). */
    @Test fun aPreArmThatThrowsDoesNotStopTheStart() {
        val calls = ArrayList<String>()
        BootStart.preArm(armed = true) { throw SecurityException("no alarm") }
        BootStart.run(armed = true, start = { calls += "start" }, fallback = { calls += "fallback" })
        assertEquals(listOf("start"), calls)
    }

    @Test fun aRefusedStartStillEndsWithTheFallback() {
        val calls = ArrayList<String>()
        BootStart.run(armed = true, start = { calls += "start"; throw IllegalStateException("refused") }, fallback = { calls += "fallback" })
        assertEquals(listOf("start", "fallback"), calls)
    }

    @Test fun bothReceiversArmTheAlarmBeforeTheyStartTheService() {
        for (recv in listOf("classReplaceReceiver", "classBootReceiver")) {   /* flat: the file with every space removed */
            val from = flat.substringAfter(recv)
            val next = from.indexOf("class", 1)
            val body = if (next > 0) from.substring(0, next) else from
            val arm = body.indexOf("BootStart.preArm(true){Watchdog.schedule(ctx,delay)}")
            val start = body.indexOf("BootStart.run(true,{ctx.startForegroundService")
            assertTrue(recv + ": no pre-arm", arm >= 0)
            assertTrue(recv + ": the start must come after the pre-arm", start > arm)
        }
    }

    /* The choice a reboot restores is the user's "on", not the alarm: a consent the system took back disarms the
       alarm and keeps the choice, so the next boot tries again instead of forgetting the filter forever. */
    @Test fun bootAndUpdateFollowTheUsersChoiceNotTheAlarm() {
        assertEquals(2, Regex("bootRestartDelayMs\\(Watchdog\\.wantsOn\\(ctx\\)\\)").findAll(flat).count())
        assertFalse(flat.contains("bootRestartDelayMs(Watchdog.isArmed(ctx))"))
    }
}
