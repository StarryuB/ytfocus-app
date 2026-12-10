package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** TalkBack flow review (Topics): a preset that is already added is a row without an action; it still has to show the tick and announce "Added" as one reading group. */
class PresetAddedAnnouncedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val atoms get() = File(ui, "HexAtoms.kt").readText()

    @Test fun valueLabelIsComposedWhenTheRowHasAStateEvenWithoutAction() {
        assertTrue("Entry must compose the value/state label for a state row without an action",
            atoms.contains("if ((action != null || state != null) && value.isNotEmpty())"))
    }

    @Test fun actionlessStateRowIsOneReadingGroup() {
        assertTrue("an actionless row with a state must merge title, note and state into one node",
            atoms.contains("semantics(mergeDescendants = true)") && atoms.contains("action == null && state != null"))
    }
}
