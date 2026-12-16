package com.ytfocus.app.ui

import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ytfocus.app.L10n
import com.ytfocus.app.Languages
import com.ytfocus.app.R

@Composable
fun SettingsScreen(back: () -> Unit, pick: (String) -> Unit, openTopics: () -> Unit = {}) {
    val ctx = LocalContext.current
    val current = L10n.current(ctx)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    /* Reset filters keeps a copy of the cache: Undo for 5 s, then the copy is dropped */
    /* saved: a rotation inside the 5 s window keeps the Undo row, and the window still ends in dropUndoCopy */
    var undoOpen by rememberSaveable { mutableStateOf(false) }
    /* saved with undoOpen: the end of the window, so a rotation resumes the same 5 s instead of restarting it */
    var undoEnd by rememberSaveable { mutableStateOf(0L) }
    var undoHeld by remember { mutableStateOf(false) }
    var toReset by remember { mutableStateOf(false) }
    LaunchedEffect(undoOpen) {
        if (undoOpen) { kotlinx.coroutines.delay((undoEnd - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)); if (undoHeld) toReset = true; undoOpen = false; kotlinx.coroutines.withContext(Dispatchers.IO) { com.ytfocus.app.inject.Filters.dropUndoCopy(ctx) } }
    }
    /* a copy left by a window that never ended (Back, process death) is dropped when the page opens; a rotation inside the window comes back with undoOpen saved, so its copy is kept */
    LaunchedEffect(Unit) { if (!undoOpen) kotlinx.coroutines.withContext(Dispatchers.IO) { com.ytfocus.app.inject.Filters.dropUndoCopy(ctx) } }
    val undoFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val resetFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    /* the Undo row takes focus when it opens; when it closes (Undo or 5 s) focus goes to the Reset row, never nowhere */
    LaunchedEffect(undoOpen) { if (undoOpen) runCatching { undoFocus.requestFocus() } }
    LaunchedEffect(toReset) { if (toReset) { runCatching { resetFocus.requestFocus() }; toReset = false } }
    /* pick() ends in recreate(), which drops focus: the picked row takes it back once (the choice is saved across the recreate) */
    var picked by rememberSaveable { mutableStateOf("") }
    val langFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { if (picked.isNotEmpty()) { runCatching { langFocus.requestFocus() }; picked = "" } }
    PageScaffold(stringResource(R.string.language), back) {
        if (undoOpen) Card(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Entry(stringResource(R.string.filters_reset_done), value = stringResource(R.string.topic_undo), action = {
                scope.launch(Dispatchers.IO) { com.ytfocus.app.inject.Filters.undoReset(ctx); toReset = true; undoOpen = false }
            }, mod = Modifier.focusRequester(undoFocus).onFocusChanged { undoHeld = it.hasFocus })
        }
        /* Topics lives on Home too; this row makes it reachable from Settings as well (the owner, 2026-12-04 19:32 "chinh chu de trong cai dat") */
        Card {
            Entry(stringResource(R.string.topics_title), value = "\u203A", action = { openTopics() })
        }
        Card {
            /* one row per language in Languages.all: a third language is an entry there, never a row added here (LanguagesNoHardcodedTagTest) */
            Languages.all.forEachIndexed { i, lang ->
                if (i > 0) RuleLine()
                val tag = lang.tag
                Entry(stringResource(lang.labelRes), value = if (current == tag) "✓" else "", action = { picked = tag; pick(tag) }, role = Role.RadioButton,
                    mod = if (picked == tag) Modifier.focusRequester(langFocus) else Modifier)
            }
        }
        Card {
            Entry(stringResource(R.string.reset_filters), value = "", action = { if (!undoOpen) scope.launch(Dispatchers.IO) { val kept = com.ytfocus.app.inject.Filters.resetKeepingCopy(ctx); if (kept) { undoEnd = android.os.SystemClock.elapsedRealtime() + TopicUndo.windowMs(ctx, TopicUndo.WINDOW_MS); undoOpen = true } } }, mod = Modifier.focusRequester(resetFocus))
        }
        /* Backup and restore: its own card file, so this page keeps the row order and the single live region its audits pin.
           Below Reset, not between the language rows and Reset: A11ySweep13Test pins that nothing opens in that gap. */
        BackupCard(pick)
    }
}
