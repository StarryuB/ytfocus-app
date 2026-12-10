package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* Doze and exact alarms: the watchdog alarm must exist whatever the system allows. */
class AlarmKindTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val calls = ArrayList<String>()
    private fun run(sdk: Int, can: () -> Boolean, exact: () -> Unit = { calls.add("exact") }, inexact: () -> Unit = { calls.add("inexact") }) =
        scheduleAlarm(sdk, can, exact, inexact)

    @Test fun permittedUsesExact() {
        assertEquals(AlarmKind.EXACT, run(34, { true })); assertEquals(listOf("exact"), calls)
    }
    @Test fun notPermittedUsesInexactOnly() {
        assertEquals(AlarmKind.INEXACT, run(34, { false })); assertEquals(listOf("inexact"), calls)
    }
    @Test fun androidBefore12NeverAsksTheMissingApi() {
        assertEquals(AlarmKind.EXACT, run(30, { throw IllegalStateException("no such API") })); assertEquals(listOf("exact"), calls)
    }
    @Test fun permissionRevokedBetweenCheckAndCallFallsBackToInexact() {
        val k = run(34, { true }, exact = { throw SecurityException("revoked") })
        assertEquals("the watchdog must still be scheduled", AlarmKind.INEXACT, k); assertEquals(listOf("inexact"), calls)
    }
    @Test fun checkThatThrowsCountsAsNotPermitted() {
        assertEquals(AlarmKind.INEXACT, run(34, { throw RuntimeException("x") })); assertEquals(listOf("inexact"), calls)
    }
    @Test fun nothingWorksReportsNoneInsteadOfThrowing() {
        val k = run(34, { false }, inexact = { throw SecurityException("no") })
        assertEquals(AlarmKind.NONE, k)
    }

    /* Critique 7 #1: "too many alarms" is an IllegalStateException, not a SecurityException; it must never escape into the receivers. */
    @Test fun tooManyAlarmsOnTheExactCallFallsBackToInexact() {
        val k = run(33, { true }, exact = { throw IllegalStateException("Maximum limit of concurrent alarms 500 reached") })
        assertEquals(AlarmKind.INEXACT, k); assertEquals(listOf("inexact"), calls)
    }
    @Test fun exactThrowingAnythingNeverEscapes() {
        for (e in listOf<Throwable>(IllegalStateException(), IllegalArgumentException(), RuntimeException(), SecurityException())) {
            calls.clear()
            val k = run(33, { true }, exact = { throw e })
            assertEquals(AlarmKind.INEXACT, k)
        }
    }
    @Test fun bothBranchesThrowingIsNoneAndDoesNotThrow() {
        val k = run(33, { true }, exact = { throw IllegalStateException("limit") }, inexact = { throw IllegalStateException("limit") })
        assertEquals(AlarmKind.NONE, k)
    }
}
