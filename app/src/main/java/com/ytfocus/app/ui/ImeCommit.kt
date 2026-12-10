package com.ytfocus.app.ui

import androidx.compose.ui.text.input.TextFieldValue

/** What a text box may save while the keyboard is still composing a word (Telex, Pinyin, Kana...). */
internal object ImeCommit {
    /** (latest text, committed?). The text is always tracked so leaving the page can save it; only committed text is saved while typing. */
    fun onValue(v: TextFieldValue): Pair<String, Boolean> = v.text to (v.composition == null)

    /** The pending debounced text after a write of [written] finished: cleared only if nothing newer arrived meanwhile. */
    fun <T> pendingAfterWrite(current: T?, written: T): T? = if (current == written) null else current

    /** The pending debounced text once the page is stopping: the flush writes the latest text, so the older pending one must not be written after it. */
    fun <T> pendingAfterFlush(): T? = null

    /** What to write when the page is left: the latest text if it differs from the stored one, else nothing. */
    fun <T> unsavedOnLeave(latest: T, stored: T): T? = if (latest != stored) latest else null
}
