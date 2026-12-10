package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ConfigTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Test fun toggleCountIsTwentyNine() { assertEquals(29, Config.TOGGLE_FIELDS.size) }
    @Test fun everyToggleSerialized() {
        val o = JSONObject(Config().toJson())
        for (f in Config.TOGGLE_FIELDS) assertTrue("missing $f", o.has(f))
    }
    @Test fun valueOfAndWithRoundTrip() {
        for (f in Config.TOGGLE_FIELDS) {
            val base = Config()
            val flipped = Config.with(base, f, !Config.valueOf(base, f))
            assertEquals("with/valueOf $f", !Config.valueOf(base, f), Config.valueOf(flipped, f))
            // only that one field changes
            for (g in Config.TOGGLE_FIELDS) if (g != f) assertEquals("$f leaked into $g", Config.valueOf(base, g), Config.valueOf(flipped, g))
            assertEquals(Config.valueOf(flipped, f), JSONObject(flipped.toJson()).getBoolean(f))
        }
    }
    @Test fun unknownFieldIsNoOp() { assertEquals(Config(), Config.with(Config(), "nope", false)) }
    @Test fun defaults() {
        assertFalse(Config().filterComments)
        assertTrue(Config().hideShorts)
    }
    @Test fun needsJsonFilterRules() {
        val off = Config().copy(hideShorts = false, hideMixes = false, hidePlaylist = false)
        assertFalse(off.needsJsonFilter())
        assertTrue(off.copy(keywords = listOf("x")).needsJsonFilter())
        assertTrue(off.copy(hideMixes = true).needsJsonFilter())
    }
    @Test fun isTargetBoundaries() {
        assertTrue(FilterConfig.isTarget("YouTube.com"))
        assertTrue(FilterConfig.isTarget("m.youtube.com."))
        assertFalse(FilterConfig.isTarget("notyoutube.com"))
        assertFalse(FilterConfig.isTarget("youtube.com.evil.io"))
    }
    @Test fun updateBumpsVersion() {
        val v = FilterConfig.version; FilterConfig.update(Config()); assertEquals(v + 1, FilterConfig.version)
    }

    /** The JS skips hideSubscriptions while the Home redirect is on; the UI must not show it as active (stored value is not changed). */
    @Test fun hideSubscriptionsIsIgnoredWhileRedirectIsOn() {
        val on = Config(hideSubscriptions = true, redirectHomeToSubs = true)
        assertTrue(Config.isIgnored(on, "hideSubscriptions"))
        assertTrue("stored value is kept", Config.valueOf(on, "hideSubscriptions"))
        assertFalse(Config.isIgnored(Config(hideSubscriptions = true, redirectHomeToSubs = false), "hideSubscriptions"))
        for (f in Config.TOGGLE_FIELDS) if (f != "hideSubscriptions") assertFalse("$f", Config.isIgnored(on, f))
    }
}
