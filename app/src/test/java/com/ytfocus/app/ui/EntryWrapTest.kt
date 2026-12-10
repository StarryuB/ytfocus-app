package com.ytfocus.app.ui

import android.content.Context
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * Entry value wrap (Home "Chủ đề" row, QA shots status_vi_font20 light/dark: "Chỉ hiện: 1" showed on the
 * first line and the chevron dropped to a line of its own at font 2.0). Two guards:
 *  - chevronGlued: the gap before a trailing chevron (or its RTL mirror) becomes a non-breaking space, so the chevron
 *    never wraps alone. Real string tests plus a real TextMeasurer layout with the Inter font (Robolectric).
 *  - the Entry source stack rule: a value that needs more than its 2 lines goes under the title. Pin only: the rule
 *    needs a composition to run; the wrap behavior it relies on is measured for real in this file.
 *  - a glyph-only value (›, ✓, +) never stacks under the title, and the topics list caps a typed name at 2 lines
 *    (Entry titleLines): the name can be hundreds of ZWJ glyphs, which wrapped 4-5 lines and stranded the chevron.
 * NOT COMPILED, NOT RUN (gradle is paused).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class EntryWrapTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val resolver = createFontFamilyResolver(ctx)

    /** The lines the text takes at font scale, in a column widthDp wide, laid out with the real Inter font. */
    private fun lineTexts(text: String, scale: Float, widthDp: Float): List<String> {
        val density = Density(2f, scale)
        val r = TextMeasurer(resolver, density, LayoutDirection.Ltr).measure(
            text = AnnotatedString(text),
            style = TextStyle(fontFamily = inter, fontWeight = FontWeight.Normal, fontSize = 15.sp),
            constraints = Constraints(maxWidth = (widthDp * 2f).roundToInt()),
            layoutDirection = LayoutDirection.Ltr,
            density = density,
            fontFamilyResolver = resolver)
        return (0 until r.lineCount).map { text.substring(r.getLineStart(it), r.getLineEnd(it)).trim() }
    }

    @Test fun theGapBeforeATrailingChevronBecomesNonBreaking() {
        assertEquals("Chỉ hiện: 1 ›", chevronGlued("Chỉ hiện: 1  ›"))
        assertEquals("Only: 1 ›", chevronGlued("Only: 1 ›"))
        assertEquals("Only: 1 ‹", chevronGlued("Only: 1  ‹"))   /* the RTL mirror is glued too */
        assertEquals("›", chevronGlued("›"))                        /* a lone chevron has nothing to glue */
        assertEquals("19", chevronGlued("19"))                              /* no chevron: unchanged */
        assertEquals("a › b", chevronGlued("a › b"))                /* a chevron mid-text is not glued */
    }

    @Test fun withoutTheGlueTheChevronWrapsToItsOwnLine() {
        /* reproduces the QA shot: the 140 dp value column (Entry widthIn), font scale 2.0, density 2 */
        val lines = lineTexts("Chỉ hiện: 1  ›", 2.0f, 140f)
        assertEquals("the harness must still reproduce the bug the glue removes", "›", lines.last())
    }

    @Test fun withTheGlueTheChevronStaysBesideTheNumber() {
        val lines = lineTexts(chevronGlued("Chỉ hiện: 1  ›"), 2.0f, 140f)
        assertTrue("at most the 2 lines the value Label allows, got $lines", lines.size <= 2)
        assertTrue("no line is a lone chevron: $lines", lines.none { it == "›" || it == "‹" })
        assertTrue("the chevron rides with the number: $lines", lines.last().endsWith("›"))
    }

    @Test fun normalScaleKeepsOneLine() {
        assertEquals(listOf("Only: 1 ›"), lineTexts(chevronGlued("Only: 1  ›"), 1.3f, 140f))
    }

    @Test fun entryStacksAValueThatNeedsMoreThanTwoLines() {
        val entry = com.ytfocus.app.SrcPin.between(com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HexAtoms.kt"), "funEntry(", "funToggle(")
        assertTrue(entry.contains("chevronGlued("))
        assertTrue("the stack rule measures the value's real line count", entry.contains(".lineCount") && entry.contains("||valueLines>2"))
    }

    /* the QA topics-list shots (topic_list_zwj200, font 1.0 and 2.0): the 200-glyph ZWJ-emoji name had no cap,
       the row grew 4-5 lines and stacked, stranding the chevron at the bottom left */
    @Test fun aLongEmojiNameWrapsAndTheCapContainsIt() {
        val name = "\uD83D\uDC68\u200D\uD83D\uDC67".repeat(100)   /* man+girl ZWJ pair x100: no spaces, one giant word, the QA-shot shape */
        val density = Density(2f, 1.0f)
        val style = TextStyle(fontFamily = inter, fontWeight = FontWeight.Medium, fontSize = 15.sp)
        val full = TextMeasurer(resolver, density, LayoutDirection.Ltr).measure(AnnotatedString(name), style,
            constraints = Constraints(maxWidth = (300f * 2f).roundToInt()), layoutDirection = LayoutDirection.Ltr, density = density, fontFamilyResolver = resolver)
        assertTrue("the uncapped name wraps well past 2 lines, was ${full.lineCount}", full.lineCount > 2)
        val capped = TextMeasurer(resolver, density, LayoutDirection.Ltr).measure(AnnotatedString(name), style,
            overflow = TextOverflow.Ellipsis, maxLines = 2,
            constraints = Constraints(maxWidth = (300f * 2f).roundToInt()), layoutDirection = LayoutDirection.Ltr, density = density, fontFamilyResolver = resolver)
        assertEquals("the 2-line cap holds", 2, capped.lineCount)
        assertTrue("the cap cuts text and says so", capped.hasVisualOverflow)
    }

    @Test fun glyphOnlyValuesNeverStack() {
        /* a glyph value (›, ✓, +) always fits right-center; the stack rule's valueDp > 0 refuses it a line under the title */
        assertFalse(entryStacks(maxWordDp = 900f, valueDp = 0f, availDp = 328f))
        val entry = com.ytfocus.app.SrcPin.between(com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HexAtoms.kt"), "funEntry(", "funToggle(")
        assertTrue(entry.contains("value.none{it.isLetterOrDigit()}"))
        assertTrue("a glyph value asks the stack rule for 0 dp", entry.contains("valueDp=if(glyphOnly)0felse"))
    }

    @Test fun theTopicsListCapsTheNameAtTwoLines() {
        val topics = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")
        assertTrue("the topics list row caps its name (the full name stays on the edit page)", topics.contains("titleLines=2"))
        val entry = com.ytfocus.app.SrcPin.between(com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HexAtoms.kt"), "funEntry(", "funToggle(")
        assertTrue("Entry threads the cap to the title Label", entry.contains("lines=titleLines"))
    }
}
