package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hex parity: token values from anomalyco/hex HexSettings.kt, and that the screens use the tokens. */
class HexTokensTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = File("src/main/java/com/ytfocus/app/ui")
    private fun src(n: String) = File(ui, n).readText()

    @Test fun cardRadius() = assertEquals(14, HexTokens.CardRadiusDp)
    @Test fun buttonMin() = assertEquals(52, HexTokens.ButtonMinDp)
    @Test fun caption() = assertEquals(14, HexTokens.CaptionSp)
    @Test fun note() = assertEquals(13, HexTokens.NoteSp)
    @Test fun lineExtra() = assertEquals(5, HexTokens.LineExtraSp)
    @Test fun chevron() = assertEquals(22, HexTokens.ChevronSp)
    @Test fun value() = assertEquals(15, HexTokens.ValueSp)
    @Test fun status() = assertEquals(14, HexTokens.StatusSp)

    @Test fun input() = assertEquals(16, HexTokens.InputSp)
    @Test fun button() = assertEquals(16, HexTokens.ButtonSp)
    @Test fun bigButtonUsesToken() {
        val a = src("HexAtoms.kt"); val b = a.substring(a.indexOf("fun BigButton"))
        assertTrue("BigButton font not token", b.substringBefore("fun Action").contains("HexTokens.ButtonSp.sp"))
    }

    @Test fun atomsUseTokens() {
        val a = src("HexAtoms.kt")
        for (t in listOf("CardRadiusDp", "ButtonMinDp", "NoteSp", "LineExtraSp", "ChevronSp", "ValueSp"))
            assertTrue("HexAtoms.kt does not use $t", a.contains("HexTokens.$t"))
        assertTrue("Card/BigButton still hardcode RoundedCornerShape(12.dp)", !a.contains("RoundedCornerShape(12.dp)"))
        assertTrue("Page.kt caption not token", src("Page.kt").contains("HexTokens.CaptionSp"))
        assertTrue("Home status not token", src("HomeScreen.kt").contains("HexTokens.StatusSp"))
    }
}
