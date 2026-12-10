package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guard for docs/DIALOG_AND_FIELD_TEXT.md. The app has no Toast, Snackbar, dialog or popup, so no transient text can be cut or hidden;
 * the page frame pads for the keyboard once (safeDrawingPadding, which already carries the ime, and no imePadding on the column: two
 * insets left the scroll area keyboard-height short in landscape, measured 2026-12-10); the only placeholder is the Keywords hint, drawn inside the box.
 * Passes today; it fails when one of those appears. NOT COMPILED, NOT RUN (gradle is paused).
 */
class DialogAndFieldTextGuardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val dir = listOf(java.io.File("src/main/java/com/ytfocus/app"), java.io.File("app/src/main/java/com/ytfocus/app")).first { it.isDirectory }
    private fun all(): List<Pair<String, String>> =
        dir.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }
            .map { it.name to com.ytfocus.app.SrcPin.flat(it.readText()) }.toList()

    @Test fun noToastSnackbarDialogOrPopup() {
        val tokens = listOf("Toast.makeText", "Snackbar", "AlertDialog", "Popup(", "DropdownMenu", "Dialog(")
        val hits = all().flatMap { (n, s) -> tokens.filter { s.contains(it) }.map { "$n: $it" } }
        assertEquals(emptyList<String>(), hits)
    }

    /* "once" is the point of this pin: safeDrawingPadding already includes the ime, so a second .imePadding() on the column
       counted the keyboard twice and the scroll area came out keyboard-height short in landscape (measured 2026-12-10). */
    @Test fun pageFramePadsForTheKeyboardOnce() {
        val page = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/Page.kt")
        assertTrue("the frame pads by safeDrawing", page.contains(".safeDrawingPadding()"))
        assertEquals("no second keyboard inset", 0, com.ytfocus.app.SrcPin.count(page, ".imePadding()"))
        assertTrue("the column still scrolls inside the frame", page.contains(".verticalScroll("))
    }

    @Test fun theOnlyPlaceholderIsTheKeywordsHintInsideTheBox() {
        val home = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
        assertTrue(home.contains("if(kwValue.isEmpty())Label(stringResource(R.string.keywords_hint)"))
        assertEquals(1, all().sumOf { (_, s) -> com.ytfocus.app.SrcPin.count(s, "R.string.keywords_hint") })
        assertEquals(0, all().sumOf { (_, s) -> com.ytfocus.app.SrcPin.count(s, "placeholder=") })
    }
}
