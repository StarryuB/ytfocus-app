package com.ytfocus.app.vpn

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * lane/prefs-sharedpref-fuzz. SharedPreferences of Watchdog (ytf_watchdog), AlwaysOn (always_on), setup (ytf_setup) with a value of the
 * wrong type, missing keys and a damaged xml. SYNTHETIC, NOT run (gradle paused). Robolectric is in the project (RobolectricTestRunner).
 * RED by reading: getBoolean/getInt throw ClassCastException when the key holds another type. Watchdog.isArmed runs in the alarm
 * receiver and the service, so one odd value would crash every watchdog tick.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrefsWrongTypeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun p(name: String): SharedPreferences = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val odd = listOf<(SharedPreferences.Editor, String) -> Unit>(
        { e, k -> e.putString(k, "yes") }, { e, k -> e.putString(k, "") }, { e, k -> e.putInt(k, 7) }, { e, k -> e.putLong(k, 1L) },
        { e, k -> e.putFloat(k, 1.5f) }, { e, k -> e.putStringSet(k, setOf("a")) }, { e, k -> e.putBoolean(k, true) })

    @Test fun watchdogReadsNeverThrowOnWrongTypes() {
        for ((i, put) in odd.withIndex()) {
            p("ytf_watchdog").edit().clear().also { for (k in listOf("armed", "down", "nobrowser", "cafail", "alerted", "noalarm_alerted", "noalarm")) put(it, k) }.commit()
            try {
                Watchdog.isArmed(ctx)
                Watchdog.alertFlag(ctx).shown
                Watchdog.noAlarmFlag(ctx).shown
                assertTrue("down $i", Watchdog.bumpDown(ctx) >= 1)
                assertTrue("cafail $i", Watchdog.bumpCaFail(ctx) >= 1)
                assertTrue("nobrowser $i", Watchdog.bumpNoBrowser(ctx) >= 1)
                Watchdog.resetDown(ctx)
            } catch (e: Throwable) { fail("variant $i threw $e") }
        }
    }

    /** a wrong-typed value reads as the default, and the next write repairs it. */
    @Test fun wrongTypeReadsAsDefaultThenRepairs() {
        p("ytf_watchdog").edit().clear().putString("armed", "true").putString("down", "5").putString("alerted", "x").commit()
        assertFalse(Watchdog.isArmed(ctx))
        assertFalse(Watchdog.alertFlag(ctx).shown)
        assertEquals(1, Watchdog.bumpDown(ctx))
        assertEquals(2, Watchdog.bumpDown(ctx))
    }

    /** A String stored under the down / nobrowser counters must not kill the receivers (resetDown runs on every watchdog tick that finds the service running). */
    @Test fun stringInTheCountersDoesNotThrowInResetDownOrBumpNoBrowser() {
        p("ytf_watchdog").edit().clear().putString("down", "5").putString("nobrowser", "2").commit()
        Watchdog.resetDown(ctx)
        assertEquals(1, Watchdog.bumpNoBrowser(ctx))
        assertEquals(2, Watchdog.bumpNoBrowser(ctx, System.currentTimeMillis() + 300_000L))
    }

    @Test fun missingKeysAreDefaults_regression() {
        p("ytf_watchdog").edit().clear().commit()
        assertFalse(Watchdog.isArmed(ctx)); assertEquals(1, Watchdog.bumpDown(ctx)); assertEquals(1, Watchdog.bumpCaFail(ctx))
        val s = AlwaysOn.status(ctx, ctx.packageName)
        assertFalse(s.enabled); assertFalse(s.lockdown)
    }

    @Test fun alwaysOnNeverThrowsOnWrongTypes() {
        for ((i, put) in odd.withIndex()) {
            p("always_on").edit().clear().also { put(it, "enabled"); put(it, "lockdown") }.commit()
            try { AlwaysOn.status(ctx, ctx.packageName) } catch (e: Throwable) { fail("variant $i threw $e") }
        }
    }

    @Test fun goodValuesStillRoundTrip_regression() {
        AlwaysOn.record(ctx, true, true)
        val s = AlwaysOn.status(ctx, ctx.packageName); assertTrue(s.enabled); assertTrue(s.lockdown)
        p("ytf_watchdog").edit().clear().putBoolean("armed", true).putInt("down", 3).commit()
        assertTrue(Watchdog.isArmed(ctx)); assertEquals(4, Watchdog.bumpDown(ctx))
    }

    @Test fun setupDoneNeverThrowsOnWrongTypes() {
        for ((i, put) in odd.withIndex()) {
            p("ytf_setup").edit().clear().also { put(it, "done") }.commit()
            try { com.ytfocus.app.ui.isSetupDone(ctx) } catch (e: Throwable) { fail("variant $i threw $e") }
        }
    }

    /** A CA reload that replaces the old CA runs reopenSetup: a wrong-typed "done" must not throw there, and ends as false (wizard reopens). */
    @Test fun reopenSetupNeverThrowsOnWrongTypeInDone() {
        for ((i, put) in odd.withIndex()) {
            p("ytf_setup").edit().clear().also { put(it, "done") }.commit()
            try { com.ytfocus.app.proxy.reopenSetup(ctx) } catch (e: Throwable) { fail("variant $i threw $e") }
            assertFalse("variant $i: wizard must reopen", p("ytf_setup").getBoolean("done", true))
        }
    }

    /** hasRun (setup flow) and L10n.current (attachBaseContext) read prefs too: neither may throw on any odd type, and L10n falls back to the device language. */
    @Test fun hasRunAndLanguageNeverThrowOnWrongTypes() {
        for ((i, put) in odd.withIndex()) {
            p("ytf_setup").edit().clear().also { put(it, "ran") }.commit()
            p("ytfocus_lang").edit().clear().also { put(it, "lang") }.commit()
            try { com.ytfocus.app.ui.SetupFlow.hasRun(ctx) } catch (e: Throwable) { fail("hasRun variant $i threw $e") }
            try { com.ytfocus.app.L10n.current(ctx) } catch (e: Throwable) { fail("L10n variant $i threw $e") }
        }
    }

    /** Where Context itself keeps shared_prefs (ctx.dataDir): the same directory getSharedPreferences reads, not a path rebuilt from applicationInfo. A file written here is only read if nobody opened that prefs name earlier in this app instance (the damaged-file tests below assert the first read). */
    private fun prefsDir() = File(ctx.dataDir, "shared_prefs").apply { mkdirs() }

    /* always_on.xml needs the "at" key: AlwaysOn.status drops a flag that was never recorded (neverRecordedIsNotFresh), so without it enabled reads false, which is the product rule, not a prefs-cache problem. The service is treated as running, so any recorded time is fresh. */
    /** PROBE: proves the xml-before-first-read mechanism. A valid file written first is what Watchdog and AlwaysOn read (values that differ from every default). If this fails, the damaged-file test below proves nothing. */
    @Test fun probeAnXmlWrittenBeforeTheFirstReadIsTheOneRead() {
        File(prefsDir(), "ytf_watchdog.xml").writeText("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n<boolean name=\"armed\" value=\"true\" />\n<int name=\"down\" value=\"41\" />\n</map>\n")
        File(prefsDir(), "always_on.xml").writeText("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n<boolean name=\"enabled\" value=\"true\" />\n<boolean name=\"lockdown\" value=\"true\" />\n<long name=\"at\" value=\"1\" />\n</map>\n")
        assertTrue("file was not read", Watchdog.isArmed(ctx))
        assertEquals(42, Watchdog.bumpDown(ctx))
        val s = AlwaysOn.status(ctx, ctx.packageName)
        assertTrue(s.enabled); assertTrue(s.lockdown)
    }

    /** a damaged xml file: Android reads it as empty. Written before the first getSharedPreferences of that name; the probe test shows files written this way are read. */
    @Test fun damagedXmlReadsAsEmpty() {
        val aoF = File(prefsDir(), "always_on.xml"); val wdF = File(prefsDir(), "ytf_watchdog.xml")
        aoF.writeBytes(byteArrayOf(0, 0, 0, 1, 2, 3))
        /* a truncated file that WOULD give armed=true and down=41 if it were parsed leniently: a lenient read shows up as a non-default value */
        wdF.writeText("<map><boolean name=\"armed\" value=\"true\" /><int name=\"down\" value=\"41\" /")
        assertEquals("setup: nothing may have read the file yet", 6L, aoF.length())
        try {
            assertFalse(AlwaysOn.status(ctx, ctx.packageName).enabled)
            assertFalse("a half-parsed file must not arm the watchdog", Watchdog.isArmed(ctx))
            assertEquals("a half-parsed file must not keep the counter", 1, Watchdog.bumpDown(ctx))
        } catch (e: Throwable) { fail("threw $e") }
        /* the file was loaded and then replaced by a write: it now parses and holds only the new counter */
        assertTrue(wdF.readText().contains("name=\"down\""))
        assertFalse(wdF.readText().contains("\"armed\""))
    }
}
