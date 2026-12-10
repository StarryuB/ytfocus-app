package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random

/* MainActivity is exported (LAUNCHER), so any app can start it with any extras. Only the whitelist in NotifTargets.screenFor may pick a screen,
   and reading the extra must never throw (a broken extra bundle throws from getStringExtra). The extra key is "ytf_screen". */
class IntentFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ALLOWED = setOf("home", "cert", "status")
    private fun read(vararg c: String) = c.map(::File).first { it.exists() }.readText()
    private fun mainFlat() = read("src/main/java/com/ytfocus/app/MainActivity.kt", "app/src/main/java/com/ytfocus/app/MainActivity.kt").filterNot { it.isWhitespace() }
    private val odd = listOf("", " ", "setup", "SETUP", "Setup", " cert", "cert ", "CERT", "Cert", "home\u0000", "../cert", "cert/../setup", "topics", "topic", "blocks", "keywords", "settings",
        "status\n", "\u202ecert", "ｃｅｒｔ", "null", "undefined", "0", "-1", "ytf_screen", "https://evil.example/cert", "content://x/status", "x".repeat(100_000))

    @Test fun readingABrokenExtraNeverThrows() {
        assertNull(NotifTargets.safeExtra { throw RuntimeException("BadParcelableException") })
        assertNull(NotifTargets.safeExtra { throw ClassCastException() })
        assertNull(NotifTargets.safeExtra { null })
        assertEquals("cert", NotifTargets.safeExtra { "cert" })
        assertEquals("home", NotifTargets.screenFor(NotifTargets.safeExtra { throw IllegalStateException() }, true))
        assertEquals("setup", NotifTargets.screenFor(NotifTargets.safeExtra { throw IllegalStateException() }, false))
    }
    @Test fun mainActivityReadsTheExtraOnlyThroughTheSafeReader() {
        val m = mainFlat()
        assertEquals(3, m.split("NotifTargets.safeExtra{").size - 1)
        assertFalse(m.contains("screenFor(intent"))
        assertFalse(m.contains("screenFor(extra,isSetupDone(this))").not() && m.contains("=intent.getStringExtra(NotifTargets.EXTRA_SCREEN)?:return"))
    }

    /** Pins on the whitelist. */
    @Test fun strangeValuesNeverOpenAScreenOutsideTheWhitelist() {
        for (v in odd + listOf<String?>(null)) {
            val done = NotifTargets.screenFor(v, true)
            assertTrue("done: '${v?.take(20)}' -> $done", done in ALLOWED)
            assertEquals("not done: '${v?.take(20)}'", "setup", NotifTargets.screenFor(v, false))
        }
    }
    @Test fun anOutsideCallerCannotForceTheWizardOnAFinishedSetup() {
        assertEquals("home", NotifTargets.screenFor("setup", true))
    }
    @Test fun exactNamesOnlyAndCaseSensitive() {
        assertEquals("cert", NotifTargets.screenFor("cert", true)); assertEquals("status", NotifTargets.screenFor("status", true)); assertEquals("home", NotifTargets.screenFor("home", true))
        assertEquals("home", NotifTargets.screenFor("CERT", true)); assertEquals("home", NotifTargets.screenFor("cert ", true))
    }
    @Test fun randomStringsStayInsideTheWhitelist() {
        val r = Random(7)
        repeat(3000) {
            val s = String(CharArray(r.nextInt(12)) { (r.nextInt(0x2FF)).toChar() })
            assertTrue(NotifTargets.screenFor(s, true) in ALLOWED)
            assertEquals("setup", NotifTargets.screenFor(s, false))
        }
    }
    @Test fun extraKeyAndRequestCodesAreStable() {
        assertEquals("ytf_screen", NotifTargets.EXTRA_SCREEN)
        assertEquals(0, NotifTargets.requestCodeFor("anything")); assertEquals(5, NotifTargets.requestCodeFor("cert")); assertEquals(6, NotifTargets.requestCodeFor("status"))
    }
    /** Pin: the exported activity answers only MAIN/LAUNCHER, no data or extra actions. */
    @Test fun manifestOffersOnlyTheLauncherFilter() {
        val m = read("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
        val a = m.substringAfter("android:name=\".MainActivity\"").substringBefore("</activity>")
        assertEquals(1, a.split("<intent-filter>").size - 1)
        assertFalse(a.contains("<data")); assertFalse(a.contains("android.intent.action.VIEW")); assertFalse(a.contains("android.intent.action.SEND"))
        assertFalse(a.contains("BROWSABLE"))
    }
}
