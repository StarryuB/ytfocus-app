package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/* indexOf anchors: a missing anchor must fail with a readable name, not StringIndexOutOfBounds "Range [-1, N)" (lap 47) */
private fun anchored(src: String, from: String, to: String? = null): String {
    val a = src.indexOf(from)
    val b = to?.let { src.indexOf(it) } ?: src.length
    org.junit.Assert.assertTrue("anchor not found: '"+from+"'"+(if (to != null) " .. '"+to+"'" else ""), a >= 0 && b >= a)
    return src.substring(a, b)
}

/**
 * Round of fixes on top of the Hex UI: what TalkBack says, the Entry value at font scale 2.0, a tall keyword box,
 * work done per keystroke, the IME inset. Text scans of the sources and string resources (no Compose run).
 */
class A11yOnUiTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private fun ui(n: String) = file("src/main/java/com/ytfocus/app/ui/$n", "app/src/main/java/com/ytfocus/app/ui/$n").readText()
    private fun res(d: String) = file("src/main/res/$d/strings.xml", "app/src/main/res/$d/strings.xml").readText()

    /* what TalkBack says: "/" is "slash", ">" is "greater than", "page(s)" is "page s", "min" is "min" */
    @Test fun noStringHasASpokenSymbolOrAbbreviation() {
        val bad = listOf(" / " to "slash is spoken", "&gt;" to "greater-than is spoken", "(s)" to "'page s' is spoken", "(es)" to "'address es' is spoken",
            " min " to "'min' is spoken as a word", " min." to "'min' is spoken as a word")
        val problems = ArrayList<String>()
        for (d in listOf("values", "values-vi")) for ((s, why) in bad) if (res(d).contains(s)) problems += "$d contains '$s' ($why)"
        assertEquals(problems.joinToString("\n"), 0, problems.size)
    }

    @Test fun countsAndMinutesArePlurals() {
        for (d in listOf("values", "values-vi")) {
            val r = res(d)
            for (k in listOf("home_pages_filtered", "status_json_skipped", "minutes_ago"))
                assertTrue("$d $k must be a plurals resource", r.contains("<plurals name=\"$k\">") && !r.contains("<string name=\"$k\">"))
        }
        val h = ui("HomeScreen.kt")
        assertTrue(h.contains("R.plurals.home_pages_filtered") && h.contains("R.plurals.minutes_ago") && h.contains("R.plurals.status_json_skipped"))
    }

    /* a "+" or minus glyph on an expander row says nothing: the row must carry state = expanded / collapsed */
    @Test fun expanderRowsSpeakTheirState() {
        val problems = ArrayList<String>()
        for (n in listOf("HomeScreen.kt", "TopicsUi.kt")) {
            val t = ui(n)
            Regex("""Entry\(stringResource\(R\.string\.topic_syntax_title\)[\s\S]{0,260}?\)\s*\n""").findAll(t).forEach {
                if (!it.value.contains("state =")) problems += "$n: syntax expander has no state ="
            }
        }
        assertEquals(problems.joinToString("\n"), 0, problems.size)
        for (d in listOf("values", "values-vi")) for (k in listOf("a11y_expanded", "a11y_collapsed")) assertTrue("$d $k", res(d).contains("name=\"$k\""))
    }

    /* the value on the right of an Entry keeps at most 2 lines and 140 dp so the title gets the rest at 2.0x */
    @Test fun entryValueIsBoundedAndWraps() {
        val t = ui("HexAtoms.kt")
        val entry = anchored(t, "fun Entry(", "fun Toggle(")
        val v = anchored(entry, "Label(shown")
        assertTrue("value Label needs lines = 2", v.take(400).contains("lines = 2"))
        assertTrue("value Label needs widthIn(max = 140.dp)", v.take(400).contains("widthIn(max = 140.dp)"))
    }

    /* 2000 lines at font scale 2.0 pass the 262143 px Constraints limit: the box scrolls inside itself */
    @Test fun keywordsBoxHasMaxLines() {
        val h = ui("HomeScreen.kt")
        val page = anchored(h, "fun KeywordsPage(")
        val field = anchored(page, "BasicTextField(", "decorationBox")
        assertTrue("KeywordsPage BasicTextField needs maxLines = 12", Regex("""maxLines\s*=\s*12""").containsMatchIn(field))
    }

    /* typing must not re-split the whole text on every committed keystroke: split once after the debounce */
    @Test fun topicEditorSplitsTextOnlyAfterDebounce() {
        val t = ui("TopicsUi.kt")
        assertTrue("saveText(TopicText(...lines(...))) runs lines() per keystroke", !Regex("""saveText\(TopicText\(""").containsMatchIn(t))
        assertTrue("pendingText keeps raw strings", t.contains("pendingText by remember(index) { mutableStateOf<Triple<String, String, String>?>(null) }"))
    }

    @Test fun lintAndOverLimitAreRemembered() {
        val t = ui("TopicsUi.kt")
        assertTrue(Regex("""remember\(text\)\s*\{\s*KeywordLint\.lintText""").containsMatchIn(t))
        assertTrue(Regex("""remember\(text\)\s*\{\s*com\.ytfocus\.app\.inject\.KeywordText\.overLimit""").containsMatchIn(t))
    }

    /* The keyboard must not cover the field. The frame pads by safeDrawing, which already carries the keyboard inset
       (WindowInsets.safeDrawing = systemBars + ime + display cutout), and the column scrolls inside it. Until 2026-12-10 the
       column carried imePadding as well, so the keyboard was counted twice and the scroll area was keyboard-height short in
       landscape (a focused box came back half under the keyboard). One inset, and it stays on the frame. */
    @Test fun pageScaffoldPadsForTheKeyboard() {
        val p = ui("Page.kt")
        assertTrue("the frame pads by safeDrawing (bars, cutout, keyboard)", Regex("""safeDrawingPadding\(\)""").containsMatchIn(p))
        assertTrue("no second keyboard inset on the scrolling column", !Regex("""\.imePadding\(\)""").containsMatchIn(p))
        assertTrue("the column scrolls inside the frame", Regex("""verticalScroll\(""").containsMatchIn(p))
    }

    @Test fun keywordsHelpIsFoldedAndSaved() {
        val h = ui("HomeScreen.kt")
        assertTrue("helpOpen survives rotation", h.contains("var helpOpen by rememberSaveable"))
        val page = anchored(h, "fun KeywordsPage(")
        assertTrue("help text only when open", Regex("""if \(helpOpen\)\s*\n?\s*Label\(stringResource\(R\.string\.keywords_help\)""").containsMatchIn(page))
    }
}
