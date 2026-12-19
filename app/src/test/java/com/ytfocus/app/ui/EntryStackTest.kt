package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Entry: the value goes under the title when the two do not fit in one row (320 dp, font 2.0: "Languag" and "e" on Home).
 * The normal row (title left, value and chevron right) stays whenever the longest word of the title, the 10 dp gap and the value fit.
 * Numbers come from tools/vi-largefont-measure.py ("Entry stack rule"): Home "Language" + "English  ›" at 320 dp and 2.0 is 142 + 10 + 131 > 256.
 * NOT COMPILED, NOT RUN (gradle is paused). It fails on purpose until Entry has the rule.
 */
class EntryStackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val atoms = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HexAtoms.kt")
    private val entry = com.ytfocus.app.SrcPin.between(atoms, "funEntry(", "funToggle(")

    @Test fun ruleStacksOnlyWhenTheWordAndTheValueDoNotFit() {
        assertTrue(entryStacks(maxWordDp = 142f, valueDp = 131f, availDp = 256f))     /* 320 dp, 2.0: Home "Language" */
        assertFalse(entryStacks(maxWordDp = 92f, valueDp = 85f, availDp = 296f))      /* 360 dp, 1.3 */
        assertFalse(entryStacks(maxWordDp = 142f, valueDp = 0f, availDp = 100f))      /* no value: nothing to stack */
        assertFalse(entryStacks(maxWordDp = 100f, valueDp = 136f, availDp = 246f))    /* exactly full: stays a row */
        assertTrue(entryStacks(maxWordDp = 100f, valueDp = 137f, availDp = 246f))
    }

    @Test fun entryMeasuresTheWordAndTheValueAndKeepsTheRow() {
        assertTrue(entry.contains("BoxWithConstraints"))
        assertTrue(entry.contains("rememberTextMeasurer()"))
        assertTrue(entry.contains("entryStacks("))
        assertTrue("the stacked branch is driven by the measure", entry.contains("valstacked=hasValue&&entryStacks("))
        assertTrue("the row is still there for the normal case", entry.contains("Row(Modifier.fillMaxWidth()") && entry.contains("RowTitle(title,note,titleMuted)"))
        assertTrue("the stacked case is a Column", entry.contains("Column("))
    }

    @Test fun targetAndValueCapAreKept() {
        assertTrue(entry.contains("then(group).heightIn(min=HexTokens.RowMinDp.dp)"))
        assertTrue(entry.contains("Label(shown,muted=true,lines=2"))
        assertTrue(entry.contains("elseModifier.widthIn(max=140.dp)"))
        assertEquals("one value Label", 1, com.ytfocus.app.SrcPin.count(entry, "Label(shown"))
    }
}
