package com.ytfocus.app.ui

import androidx.compose.ui.semantics.Role
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/home-a11y-live. A choice row (Role.RadioButton: language, topic mode) said "selected" only on the chosen row; the other row
 * carried no selected state at all, so TalkBack read it as a bare "radio button". It must say "not selected". RED: entrySelected does
 * not exist. NOT RUN (no gradle by instruction).
 */
class RadioSelectedStateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun radioRowAlwaysCarriesAState() {
        assertEquals(true, entrySelected(Role.RadioButton, "✓"))
        assertEquals(false, entrySelected(Role.RadioButton, ""))
    }
    @Test fun otherRowsKeepTheirOldBehaviour() {
        assertEquals(true, entrySelected(Role.Button, "✓"))
        assertNull(entrySelected(Role.Button, ""))
        assertNull(entrySelected(Role.Button, "›"))
    }
    @Test fun entryUsesIt() {
        val f = java.io.File("src/main/java/com/ytfocus/app/ui/HexAtoms.kt").let { if (it.exists()) it else java.io.File("app/src/main/java/com/ytfocus/app/ui/HexAtoms.kt") }
        assertTrue(f.readText().contains("entrySelected(role, value)"))
    }
}
