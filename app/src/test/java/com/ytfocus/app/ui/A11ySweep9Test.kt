package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focus is pulled back only when the Undo row held it; Home gives focus back to the row that opened a page. Source scans, no Compose run. */
class A11ySweep9Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private fun f(n: String) = File(ui, n).readText()

    @Test fun expiryTakesFocusOnlyFromTheUndoRow() {
        val t = f("TopicsUi.kt"); val s = f("SettingsScreen.kt")
        for ((n, x) in listOf("Topics" to t, "Settings" to s)) {
            assertTrue("$n tracks whether the Undo row holds focus", Regex("""undoHeld""").findAll(x).count() >= 3 && x.contains("onFocusChanged { undoHeld = it.hasFocus }"))
        }
        assertTrue("Topics: expiry reads undoHeld before the row goes", Regex("""val held = undoHeld[\s\S]{0,80}undo = null[\s\S]{0,60}if \(held\) expired = u\.index""").containsMatchIn(t))
        assertTrue("Settings: expiry moves focus only if held; a tap always does", Regex("""if \(undoHeld\) toReset = true; undoOpen = false""").containsMatchIn(s) && Regex("""undoReset\(ctx\); toReset = true; undoOpen = false""").containsMatchIn(s))
        assertTrue("Settings: focus effect for the Reset row", Regex("""LaunchedEffect\(toReset\)[\s\S]{0,160}resetFocus\.requestFocus\(\)""").containsMatchIn(s))
    }

    @Test fun homeRefocusesTheRowThatOpenedAPage() {
        val h = f("HomeScreen.kt")
        assertTrue("LastOpened holder", h.contains("internal object LastOpened"))
        assertTrue("Home takes it once and focuses", h.contains("LastOpened.take()") && Regex("""LaunchedEffect\(Unit\)[\s\S]{0,120}backFocus\.requestFocus\(\)""").containsMatchIn(h))
        for (k in listOf("blocks", "keywords", "topics", "cert", "settings"))
            assertEquals("row '$k' records itself and takes the requester", 1, Regex("""LastOpened\.key = "$k"[^\n]*(\n[^\n]*){0,1}rowFocus\("$k"\)""").findAll(h).count())
    }
}
