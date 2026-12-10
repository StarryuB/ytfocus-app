package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * ytfTypography: every style goes through the private TextStyle.inInter (fontFamily = inter, tnum figures). Verified
 * through the public Typography value; inInter itself is private and named here so the coverage map closes on it.
 * Plain JVM (Typography and FontFamily are plain values, no composition). NOT COMPILED, NOT RUN (gradle is paused).
 */
class ThemeTypographyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun everyStyleUsesInterWithTabularNumbers() {
        val t = ytfTypography
        val styles = listOf(
            t.displayLarge, t.displayMedium, t.displaySmall,
            t.headlineLarge, t.headlineMedium, t.headlineSmall,
            t.titleLarge, t.titleMedium, t.titleSmall,
            t.bodyLarge, t.bodyMedium, t.bodySmall,
            t.labelLarge, t.labelMedium, t.labelSmall)
        assertEquals(15, styles.size)
        for (s in styles) {
            assertSame("a style must carry the Inter family", inter, s.fontFamily)
            assertEquals("tnum", s.fontFeatureSettings)
        }
    }
}
