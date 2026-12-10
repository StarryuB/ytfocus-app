package com.ytfocus.app.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Typed text lives in the store too (flushed when the app stops), so the saved-instance Bundle only needs it for a quick restore.
 * The Bundle is one binder transaction (about 1 MB for the whole app, 2 bytes a char). A keyword box holds up to 2000 lines of 200 chars
 * and was saved 3 times, so a huge list could throw TransactionTooLargeException when the app went to the background.
 * Above this many chars nothing is saved and the page reloads from the store.
 */
internal const val SAVED_TEXT_MAX_CHARS = 50_000

internal val BoundedStringSaver: Saver<String, Any> =
    Saver(save = { s -> if (s.length > SAVED_TEXT_MAX_CHARS) null else s }, restore = { it as String })

internal val BoundedNullableStringSaver: Saver<String?, Any> =
    Saver(save = { s -> if (s == null || s.length > SAVED_TEXT_MAX_CHARS) null else s }, restore = { it as String })

internal val BoundedTextFieldValueSaver: Saver<TextFieldValue, Any> =
    Saver(
        save = { v -> if (v.text.length > SAVED_TEXT_MAX_CHARS) null else with(TextFieldValue.Saver) { save(v) } },
        restore = { TextFieldValue.Saver.restore(it) }
    )
