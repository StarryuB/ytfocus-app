package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** A glyph value (!, ✓, …) is dropped from TalkBack, so every Entry that shows one needs a spoken state; Action uses the ValueSp token. */
class HexA11yStateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = File("src/main/java/com/ytfocus/app/ui")
    private fun res(d: String) = File("src/main/res/$d/strings.xml").readText()

    @Test fun certRowHasSpokenState() {
        val t = File(ui, "HomeScreen.kt").readText()
        /* the cert row now draws the state words as its value, so the spoken state is the same resource */
        assertTrue(t.contains("state = stringResource(certStateRes)") && t.contains("R.string.cert_state_ok"))
        for (d in listOf("values", "values-vi")) for (k in listOf("cert_state_ok", "cert_state_attention", "cert_state_checking"))
            assertTrue("$d $k", res(d).contains("name=\"$k\""))
    }

    @Test fun entryUsesStateForSpeech() {
        val t = File(ui, "HexAtoms.kt").readText()
        assertTrue(t.contains("state: String? = null"))
        assertTrue(t.contains("val spoken = state ?: "))
    }

    @Test fun actionLabelUsesToken() {
        val t = File(ui, "HexAtoms.kt").readText()
        assertTrue(t.contains("weight = FontWeight.Medium, size = HexTokens.ValueSp, lines = Int.MAX_VALUE"))
    }

    /** Keyboard/TalkBack order is the layout order: nobody may override it (no traversalIndex, focusProperties). focusRequester only restores focus after an undo/back and does not reorder. */
    @Test fun focusOrderIsLayoutOrder() {
        val bad = ui.listFiles { f -> f.name.endsWith(".kt") }!!.filter { f ->
            listOf("traversalIndex", "focusProperties", "isTraversalGroup").any { f.readText().contains(it) }
        }.map { it.name }
        assertTrue("no ui sources scanned (scan broken)", ui.listFiles { f -> f.name.endsWith(".kt") }!!.size > 3)
        assertTrue("focus order overridden in $bad (then add an explicit order test)", bad.isEmpty())
    }

    /** Every clickable/toggleable in the screens sets a 48 dp minimum in the same modifier chain (3 lines). */
    @Test fun everyClickableHas48dp() {
        val bad = mutableListOf<String>(); var seen = 0
        for (n in listOf("HexAtoms.kt", "Page.kt", "HomeScreen.kt", "SettingsScreen.kt", "TopicsUi.kt", "CertScreen.kt", "SetupScreen.kt")) {
            val l = File(ui, n).readLines()
            l.forEachIndexed { i, line ->
                if (Regex("""\.(clickable|toggleable)\(""").containsMatchIn(line)) {
                    seen++
                    val ctx = l.subList(maxOf(0, i - 1), minOf(l.size, i + 3)).joinToString(" ")
                    if (!Regex("""48\.dp|ButtonMinDp|RowMinDp|ToggleMinDp""").containsMatchIn(ctx)) bad += "$n:${i + 1}"
                }
            }
        }
        assertTrue("no clickable/toggleable line found (scan broken)", seen > 0)
        assertTrue("clickable without a 48 dp minimum: $bad", bad.isEmpty())
    }

    @Test fun presetRowHasSpokenState() {
        val t = File(ui, "TopicsUi.kt").readText()
        assertTrue(t.contains("state = stringResource(if (have) R.string.preset_state_added else R.string.preset_state_add)"))
        for (d in listOf("values", "values-vi")) for (k in listOf("preset_state_added", "preset_state_add")) assertTrue("$d $k", res(d).contains("name=\"$k\""))
    }

    /** "N min ago" must tick: it is a produceState, not a clock read in composition (the snapshot is equal between polls). */
    @Test fun agoIsStateNotCompositionClock() {
        val t = File(ui, "HomeScreen.kt").readText()
        assertTrue(t.contains("val ago by produceState("))
        assertTrue(!t.contains("val ago = ((System.currentTimeMillis()"))
    }
}
