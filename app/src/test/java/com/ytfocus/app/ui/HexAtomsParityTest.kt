package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parity guard against the Hex originals 1f0a0807 and 8197a5a8: HexAtoms.kt on the tip differs from 8197a5a8 only by entrySelected (RadioButton always
 * has a selected state) and from 1f0a0807 also by Toggle titleLines 3 -> 4 (4e042d98); commit 4e042d98 changed that one line and removed no Entry role,
 * spaceActivates or Toggle semantics. This pins each behaviour the originals have so a later edit cannot drop it silently. Shape only, no layout change.
 */
class HexAtomsParityTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val atoms = File(ui, "HexAtoms.kt").readText()
    private fun fn(src: String, sig: String): String {
        val i = src.indexOf(sig); assertTrue("missing $sig", i >= 0)
        val j = src.indexOf("\n@Composable", i + 1).let { if (it < 0) src.length else it }
        return src.substring(i, j)
    }
    private val entry get() = fn(atoms, "fun Entry(")
    private val toggle get() = fn(atoms, "fun Toggle(")
    private val big get() = fn(atoms, "fun BigButton(")
    private val action get() = fn(atoms, "fun Action(")

    @Test fun entryKeepsRoleSpaceAndSelected() {
        assertTrue(entry.contains("role: Role = Role.Button"))
        assertTrue(entry.contains("Modifier.spaceActivates(action).clickable(role = role, onClick = action)"))
        assertTrue(entry.contains("entrySelected(role, value)"))
        assertTrue(entry.contains("heightIn(min = HexTokens.RowMinDp.dp)"))
        assertTrue("glyph value is not read, spoken text is", entry.contains("clearAndSetSemantics") && entry.contains("val spoken = state ?: value.filter { it.isLetterOrDigit() || it == ' ' }.trim()"))
    }

    @Test fun toggleKeepsSwitchSemantics() {
        assertTrue(toggle.contains("spaceActivates({ if (enabled) change(!on) })"))
        assertTrue(toggle.indexOf("spaceActivates") < toggle.indexOf(".toggleable("))
        assertTrue(toggle.contains("toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change)"))
        assertTrue(toggle.contains("alpha(if (enabled) 1f else 0.5f)"))
        assertTrue(toggle.contains("stateDescription = disabledReason") && toggle.contains("contentDescription = label"))
        assertTrue(toggle.contains("heightIn(min = HexTokens.ToggleMinDp.dp)"))
        assertTrue(toggle.contains("RowTitle(title, note)"))
    }

    @Test fun buttonsKeepRoleSpaceAndTarget() {
        assertTrue(big.contains("spaceActivates(onClick).clickable(role = Role.Button, onClick = onClick)"))
        assertTrue(big.contains("heightIn(min = HexTokens.ButtonMinDp.dp)"))
        assertTrue(action.contains("spaceActivates(onClick).clickable(role = Role.Button, onClick = onClick)"))
        assertTrue(action.contains("heightIn(min = 48.dp).widthIn(min = 48.dp)"))
    }

    @Test fun sectionCaptionIsHeadingAndFieldIsNotDescribed() {
        assertTrue(File(ui, "Page.kt").readText().contains("mod = Modifier.padding(start = 16.dp).semantics { heading() }"))
        val f = fn(File(ui, "TopicsUi.kt").readText(), "private fun Field(")
        assertTrue("a text field gets its name from the heading before it, not contentDescription", !f.contains("contentDescription"))
    }
}
