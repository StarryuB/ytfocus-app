package com.ytfocus.app.ui

import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.KeywordLint
import com.ytfocus.app.inject.Topic
import com.ytfocus.app.inject.Topics
import com.ytfocus.app.inject.Topics.TopicText
import com.ytfocus.app.inject.Presets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TopicsPage(back: () -> Unit, edit: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    /* null until the first read: the page is held, so no empty list and no "+" on added presets for one frame */
    val topicsState by remember(ctx) { Settings.topicsFlow(ctx) }.collectAsState(initial = null as List<Topic>?)
    val topics = topicsState ?: emptyList()
    val newName = stringResource(R.string.topic_new_name)
    val res = ctx.resources
    /* a topic deleted in the editor can come back for 5 s: one row on top, announced politely, no dialog */
    val undoWindow = remember { TopicUndo.windowMs(ctx, TopicUndo.WINDOW_MS) }   /* 5 s, or longer when the system "Time to take action" is set */
    var undo by remember { mutableStateOf(TopicUndo.peek(System.currentTimeMillis(), undoWindow)) }
    /* focus: the Undo row takes it when it appears; after Undo the restored row takes it (the Undo row is gone) */
    val undoFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val rowFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var refocus by remember { mutableStateOf(LastEdited.take(undo == null)) }
    /* the Undo row ran out: focus the row now at its place (or the last one; the Add row when the list is empty) */
    var expired by remember { mutableStateOf(-1) }
    /* the Undo row is only followed by a focus move when it held focus (the user may have moved on) */
    var undoHeld by remember { mutableStateOf(false) }
    /* adding a topic failed (the store could not be read, or the write was refused): one line says so, once */
    var addFailed by remember { mutableStateOf(false) }
    val addFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val target = when {
        refocus in topics.indices -> refocus
        expired >= 0 && topics.isNotEmpty() -> expired.coerceAtMost(topics.lastIndex)
        else -> -1
    }
    val open = { i: Int -> LastEdited.index = i; edit(i) }
    LaunchedEffect(undo != null) { if (undo != null) runCatching { undoFocus.requestFocus() } }
    LaunchedEffect(refocus, topics.size) { if (refocus in topics.indices) { runCatching { rowFocus.requestFocus() }; refocus = -1 } }
    LaunchedEffect(expired) { if (expired >= 0) { runCatching { if (topics.isEmpty()) addFocus.requestFocus() else rowFocus.requestFocus() }; expired = -1 } }
    LaunchedEffect(undo) {
        val u = undo
        if (u != null) { delay(maxOf(0L, undoWindow - (System.currentTimeMillis() - u.at))); val held = undoHeld; undo = null; if (held) expired = u.index }
    }
    /* at the cap Add would do nothing, silently, and Undo would drop the deleted topic (insertAt refuses at the cap): hide Add, Presets and the Undo row instead (no new string) */
    val full = Topics.atCap(topics.size)
    PageScaffold(stringResource(R.string.topics_title), back) {
        if (topicsState == null) return@PageScaffold
        if (undo?.let { Topics.canRestore(topics, it.topic) } == true) undo?.let { u ->
            Card(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Entry(stringResource(R.string.topic_deleted, Topics.displayName(u.topic.name, newName)), value = stringResource(R.string.topic_undo), action = {
                    scope.launch(kotlinx.coroutines.NonCancellable) { Settings.insertTopic(ctx, u.index, u.topic); TopicUndo.clear(); undo = null; refocus = u.index }
                }, mod = Modifier.focusRequester(undoFocus).onFocusChanged { undoHeld = it.hasFocus })
            }
        }
        if (topics.isNotEmpty()) Card {
            topics.forEachIndexed { i, t ->
                if (i > 0) RuleLine()
                Entry(Topics.displayName(t.name, newName),
                    stringResource(if (t.show) R.string.topic_mode_show else R.string.topic_mode_hide) + ", " +
                        (if (t.keywords.isEmpty() && t.channels.isEmpty()) stringResource(R.string.topic_empty)
                        else stringResource(R.string.topic_counts,
                            nbspAfterNumber(res.getQuantityString(R.plurals.topic_n_keywords, t.keywords.size, t.keywords.size)),
                            nbspAfterNumber(res.getQuantityString(R.plurals.topic_n_channels, t.channels.size, t.channels.size)))),
                    /* a typed name can be hundreds of glyphs (ZWJ emoji): 2 lines here, the full name on the edit page */
                    titleLines = 2,
                    value = if (t.enabled) "›" else stringResource(R.string.topic_off) + "  ›",
                    action = { open(i) }, mod = if (i == target) Modifier.focusRequester(rowFocus) else Modifier)
            }
        }
        val presetNames = mapOf("code" to stringResource(R.string.preset_code), "study" to stringResource(R.string.preset_study),
            "games" to stringResource(R.string.preset_games), "drama" to stringResource(R.string.preset_drama))
        if (!full) Section(stringResource(R.string.topics_presets)) {
            Card {
                Presets.all.forEachIndexed { i, p ->
                    if (i > 0) RuleLine()
                    val name = presetNames.getValue(p.id)
                    val have = topics.any { it.preset == p.id }
                    Entry(if (p.show) stringResource(R.string.preset_only_show, name) else name, stringResource(if (p.show) R.string.topic_mode_show else R.string.topic_mode_hide),
                        value = if (have) "✓" else "+",
                        state = stringResource(if (have) R.string.preset_state_added else R.string.preset_state_add),
                        /* the preset tap can fail the same two ways the Add row can (the stored list is unreadable, or the
                           write is refused) and addPreset answers nothing, so the page reads the outcome back: the same one
                           line as a refused Add, no second state and no new string */
                        action = if (have || topics.size >= Topics.MAX_TOPICS) null else ({ scope.launch {
                            Settings.addPreset(ctx, name, p)
                            addFailed = Settings.topicsFlow(ctx).first().none { it.preset == p.id }
                        } }))
                }
            }
        }
        if (!full) Card {
            Entry(stringResource(R.string.topics_add), value = "+", action = {
                scope.launch { val i = Settings.addTopic(ctx, Topic(newName)); if (i >= 0) { addFailed = false; open(i) } else addFailed = true }
            }, mod = if (expired >= 0 && topics.isEmpty()) Modifier.focusRequester(addFocus) else Modifier)
        }
        /* The two ways adding cannot work, said in one short line under the list, in a polite live region so it is read
           out. No dialog, no toast, no new screen: the row itself is the only thing that changes. */
        if (topics.size >= Topics.MAX_TOPICS || addFailed) Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            val fullNote = if (topics.size >= Topics.MAX_TOPICS) stringResource(R.string.topics_full, Topics.MAX_TOPICS) else null
            val failNote = if (addFailed) stringResource(R.string.topics_add_failed) else null
            TopicsAddNotes(fullNote, failNote)
        }
    }
}

/** The one line the Topics page shows when adding a topic cannot work: at the cap, or when the store refused the add. */
@Composable
internal fun TopicsAddNotes(full: String?, failed: String?) {
    if (full != null) Card {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Label(full, size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        }
    }
    if (failed != null) Card {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Label(failed, size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        }
    }
}

@Composable
fun TopicEditPage(index: Int, back: () -> Unit, saveFailedNow: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    /* the box that last took the cursor in this page: saved, so a rotation puts the cursor back where typing stopped.
       Declared before the first read so it is restored on the first frame, not after the store answers. */
    val focusSlot = rememberSaveable { mutableStateOf("") }
    val topics by remember(ctx) { Settings.topicsFlow(ctx) }.collectAsState(initial = null as List<Topic>?)
    val list = topics
    if (list == null) {
        /* keep the frame and back button while the store reads, instead of a blank white flash */
        PageScaffold(stringResource(R.string.topic_edit_title), back) {}
        return
    }
    /* the topic is pinned by its id when the page opens: a topic put in front later moves the index, not this id */
    val tid = remember(index) { list.getOrNull(index)?.id }
    val t = tid?.let { id -> list.firstOrNull { it.id == id } }
    if (t == null || tid == null) {
        /* the topic is gone (deleted); navigate back after composition instead of mutating state mid-compose */
        PageScaffold(stringResource(R.string.topic_edit_title), back) {}
        LaunchedEffect(Unit) { back() }
        return
    }
    /* mode and On/Off change only their own field of the stored topic; text is written by the debounce below */
    /* the last write said it did not land: one short line above the hint, in a polite live region */
    var saveFailed by rememberSaveable(index) { mutableStateOf(saveFailedNow) }
    fun patch(f: (Topic) -> Topic) = scope.launch { if (!Settings.updateTopicById(ctx, tid, f)) saveFailed = true }
    /* text edits go through a short debounce so a keystroke is not a DataStore write */
    var pendingText by remember(index) { mutableStateOf<Triple<String, String, String>?>(null) }
    LaunchedEffect(pendingText) {
        val p = pendingText ?: return@LaunchedEffect
        delay(300)
        /* the box text is split into lines once, after the pause, not on every committed keystroke */
        val txt = TopicText(p.first, com.ytfocus.app.inject.KeywordText.lines(p.second), com.ytfocus.app.inject.KeywordText.lines(p.third))
        saveFailed = !Settings.updateTopicById(ctx, tid) { Topics.mergeText(it, txt) }
        pendingText = ImeCommit.pendingAfterWrite(pendingText, p)
    }
    fun saveText(n: String, k: String, c: String) { pendingText = Triple(n, k, c) }
    /* on stop the flush writes the latest text, so the older pending one is dropped (through the model, never a bare null) */
    fun dropPendingText() { pendingText = ImeCommit.pendingAfterFlush() }
    val newName = stringResource(R.string.topic_new_name)
    /* an untouched default-named topic is dropped on the way out, so Add + Back does not leave empty duplicates; the other language's default counts too, the name was baked in the language of its creation */
    val curCfg = androidx.compose.ui.platform.LocalConfiguration.current
    val altDefault = remember(curCfg) {
        val cfg = android.content.res.Configuration(curCfg)
        cfg.setLocale(java.util.Locale(if (com.ytfocus.app.L10n.current(ctx) == "vi") "en" else "vi"))
        ctx.createConfigurationContext(cfg).getString(R.string.topic_new_name)
    }
    // text fields keep their own state so typing is not rewritten by the stored value; it holds the latest text, composing or not
    var name by rememberSaveable(index, stateSaver = BoundedStringSaver) { mutableStateOf(t.name) }
    var kw by rememberSaveable(index, stateSaver = BoundedStringSaver) { mutableStateOf(t.keywords.joinToString("\n")) }
    var ch by rememberSaveable(index, stateSaver = BoundedStringSaver) { mutableStateOf(t.channels.joinToString("\n")) }
    fun lines(s: String) = com.ytfocus.app.inject.KeywordText.dedupe(com.ytfocus.app.inject.KeywordText.lines(s))
    /* the latest text is saved on leave and on stop even while the IME still composes the last word */
    val flushText: suspend () -> Unit = {
        ImeCommit.unsavedOnLeave(TopicText(name, lines(kw), lines(ch)), TopicText(t.name, t.keywords, t.channels))
            ?.let { p -> if (!Settings.updateTopicById(ctx, tid) { Topics.mergeText(it, p) }) saveFailed = true }
    }
    val leave: () -> Unit = {
        scope.launch {
            flushText()
            Settings.removeTopicIfEmptyById(ctx, tid, newName, altDefault)
            back()
        }
    }
    /* the observer is created once: it calls the latest flushText, not the first composition's */
    val latestFlush by rememberUpdatedState(flushText)
    val stopOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(stopOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { dropPendingText(); scope.launch(kotlinx.coroutines.NonCancellable) { latestFlush() } }   /* cancels the pending debounce: an older committed text must not overwrite this flush; NonCancellable: on a recreate the composition is destroyed in the same task, before this posted write would run */
        }
        stopOwner.lifecycle.addObserver(obs)
        onDispose { stopOwner.lifecycle.removeObserver(obs) }
    }
    CompositionLocalProvider(LocalFocusSlot provides focusSlot) {
    PageScaffold(stringResource(R.string.topic_edit_title), leave) {
        /* first child: every field on this page writes, and the answer has to be on the first screen rather than at the
           bottom of a page that scrolls past the mode, the switch and three boxes */
        if (saveFailed) Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            Label(stringResource(R.string.topic_save_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                mod = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        Section(stringResource(R.string.topic_name)) {
            Card { Field(stringResource(R.string.topic_name), name, 1, singleLine = true) { v, c -> name = v; if (c) saveText(v, kw, ch) } }
        }
        Card {
            Entry(stringResource(R.string.topic_mode_show), value = if (t.show) "✓" else "",
                action = { patch { it.copy(show = true) } }, role = Role.RadioButton)
            RuleLine()
            Entry(stringResource(R.string.topic_mode_hide), value = if (!t.show) "✓" else "",
                action = { patch { it.copy(show = false) } }, role = Role.RadioButton)
        }
        Card {
            Toggle(stringResource(R.string.topic_on), null, t.enabled, enabled = t.enabled || t.keywords.isNotEmpty() || t.channels.isNotEmpty(),
                disabledReason = stringResource(R.string.topic_on_disabled),
                label = stringResource(R.string.topic_on_named, Topics.displayName(name, newName))) {
                patch { s -> s.copy(enabled = it) }
            }
            RuleLine()
            /* one tap: the topic is gone at once and the list offers Undo for 5 s (no confirm step) */
            Entry(stringResource(R.string.topic_delete), value = "", action = {
                val gone = Topics.mergeText(t, TopicText(name, lines(kw), lines(ch)))
                scope.launch(kotlinx.coroutines.NonCancellable) { val at = Settings.removeTopicById(ctx, tid); if (at >= 0) TopicUndo.push(gone, at, System.currentTimeMillis()); back() }   /* a rotation must not cut it between the write and the Undo */
            })
        }
        Section(stringResource(R.string.topic_keywords)) {
            Card { Field(stringResource(R.string.topic_keywords), kw, 3) { v, c -> kw = v; if (c) saveText(name, v, ch) } }
            KeywordWarnings(kw)
        }
        Section(stringResource(R.string.topic_channels)) {
            Card { Field(stringResource(R.string.topic_channels), ch, 3) { v, c -> ch = v; if (c) saveText(name, kw, v) } }
            KeywordWarnings(ch, max = 0)
        }
        Label(stringResource(R.string.topic_hint), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
            mod = Modifier.padding(horizontal = 16.dp))
        /* the long syntax note stays folded until the user taps the row */
        var syntaxOpen by rememberSaveable(index) { mutableStateOf(false) }
        Card {
            Entry(stringResource(R.string.topic_syntax_title), value = if (syntaxOpen) "\u2212" else "+",
                state = stringResource(if (syntaxOpen) R.string.a11y_expanded else R.string.a11y_collapsed),
                action = { syntaxOpen = !syntaxOpen })
        }
        if (syntaxOpen)
            Label(stringResource(R.string.topic_syntax_hint), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                mod = Modifier.padding(horizontal = 16.dp))
    }
    }
}

@Composable
private fun Field(label: String, value: String, minLines: Int, singleLine: Boolean = false, change: (text: String, committed: Boolean) -> Unit) {
    /* tall lists (a preset has ~40 keywords) scroll inside the box instead of pushing the rest of the page away */
    val ink = colorResource(R.color.ink)
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    /* rotation or a font change recreates the page: the text is saved, the focus is not. Remember that this box had focus and ask for it again once, so typing goes on where it stopped. */
    /* the box keeps its own TextFieldValue so the IME composition (Telex) survives; the parent gets only committed text */
    var tfv by rememberSaveable(stateSaver = BoundedTextFieldValueSaver) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value)) }
    val slot = LocalFocusSlot.current
    val refocus = remember { slot.value == label }   /* the saved value, read once: this box is the one that had the cursor */
    var focusedNow by remember { mutableStateOf(false) }
    val fieldFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val bring = remember { BringIntoViewRequester() }
    /* Landscape with the keyboard open: at its natural height the box is taller than the space left above the keyboard, so
       the page can scroll the caret into view and still leave the lower half of the box under it (measured 2026-12-10 on a
       1280x720 phone at font 2.0: a 154 dp box, 82 dp of room). Cap it from the free space the same way the Home keywords
       box is capped; the cap engages only when the natural box cannot fit, so portrait and keyboard-closed layouts keep
       the height they had. */
    val boxDensity = LocalDensity.current
    val boxScreenDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val boxImeDp = (WindowInsets.ime.getBottom(boxDensity) / boxDensity.density).toInt()
    val boxWinDp = (androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height / boxDensity.density).toInt()
    val boxFreeDp = minOf(boxWinDp, boxScreenDp - boxImeDp)
    val boxNaturalDp = (minLines * (HexTokens.InputSp + HexTokens.LineExtraSp) * boxDensity.fontScale + 2 * HexTokens.FieldPadDp).toInt()
    val boxCapDp = (boxFreeDp - 96).coerceAtLeast(2 * (HexTokens.InputSp + HexTokens.LineExtraSp) + 2 * HexTokens.FieldPadDp)
    val boxCapOn = boxNaturalDp > boxFreeDp - 96
    /* The keyboard is an inset, not a new layout for the page: when it opens, the scroll area shrinks under a box that was
       already in view and nothing scrolls again, so the box ends up half under the keyboard (measured 2026-12-10, landscape).
       Ask for the whole box once the new inset has landed; a page that is not typing never moves. */
    /* The effect below also keys on the focus. RC14 (2026-12-10, portrait f1.0) measured the same box right when it was
       tapped on a freshly opened page, and left under the keyboard when the keyboard had first been opened on the Ten box,
       hidden with BACK, and the Tu khoa box was then tapped: in that path the inset landed before the focus did, and after
       the focus nothing this effect watched changed again, so it never asked a second time. A box that takes focus while
       the keyboard is already up sees no inset change at all, so the focus state has to be a key, not just a guard. */
    val imePx = WindowInsets.ime.getBottom(LocalDensity.current)   /* recomposes when the keyboard opens, closes or resizes */
    /* The inset lands a frame or two after the focus and the scroll area is re-measured then, so a single request can land on
       the old viewport and stop a few pixels short (measured 2026-12-10 on RC12 in portrait: the box bottom sat 6 px under
       the keyboard, and in landscape it stayed hidden). Ask on each of a few frames, and ask for the box plus a small margin
       below it, so a late inset or rounding cannot leave the bottom edge under the keyboard. */
    var fieldSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    /* RC16 probe: this box's own layout coordinates, written by onGloballyPositioned below and read only inside the effect
       (never in composition, so a scroll frame does not recompose the box). Each box keeps its own: a shared value had the
       Ten box writing its bottom while the Tu khoa box was the one with the cursor, and the request aimed at the wrong box. */
    var boxCoords by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    /* the write side of the probe: one line per layout, saying which box wrote which bottom and whether it had the cursor.
       RC16 could not tell one shared value from two boxes writing their own, so every write says who it was. Window coordinates. */
    val probeWrite: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = { c ->
        com.ytfocus.app.Dbg.i("ytf-ime", "write box=$label bottom=${(c.positionInWindow().y + c.size.height).toInt()} focused=$focusedNow")
    }
    /* The effect keys on the inset the page frame actually pads with (Page.kt safeDrawingPadding), not only on the ime
       inset: RC15 (2026-12-10) measured the box re-scrolled but stopping 54 px under the keyboard, i.e. the last step of
       the keyboard animation changed the padding without changing the ime value the effect watched. */
    val safeBottomPx = WindowInsets.safeDrawing.getBottom(boxDensity)
    val winPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    val tailPx = with(boxDensity) { 8.dp.toPx() }
    val boxRect = androidx.compose.ui.geometry.Rect(0f, 0f, fieldSize.width.toFloat(), fieldSize.height + tailPx)
    LaunchedEffect(imePx, fieldSize, focusedNow, safeBottomPx) {
        if (!focusedNow) return@LaunchedEffect
        repeat(4) { i ->
            androidx.compose.runtime.withFrameNanos { }   /* the smaller viewport first, then the scroll */
            runCatching { bring.bringIntoView() }
            runCatching { bring.bringIntoView(boxRect) }
            /* the numbers a device run needs to tell a short inset from an early request: which box asked, the request index,
               the inset the effect keys on, the inset the frame pads with, the frame bottom the scroll is measured against, and
               where this box actually sits at this moment. Dbg prints on a debuggable build only (Dbg.kt), nothing on release. */
            val boxBottom = boxCoords?.let { c -> (c.positionInWindow().y + c.size.height).toInt() } ?: -1
            com.ytfocus.app.Dbg.i("ytf-ime", "reading box=$label req=${i + 1} ime=$imePx safeBottom=$safeBottomPx frameBottom=${winPx - safeBottomPx} boxBottom=$boxBottom focused=$focusedNow")
        }
    }
    /* One frame is not enough on a device: after a rotation the page is rebuilt and this box can attach a frame or two
       later (it sits inside the page scroll), so the first request is lost. Ask again on each of at most 10 frames and
       stop the moment the cursor lands, then scroll the box into view so the cursor is not left under the keyboard. */
    LaunchedEffect(Unit) {
        if (!refocus) return@LaunchedEffect
        repeat(10) {
            if (focusedNow) return@LaunchedEffect
            androidx.compose.runtime.withFrameNanos { }
            if (!focusedNow) runCatching { fieldFocus.requestFocus() }
        }
        if (focusedNow) runCatching { bring.bringIntoView() }
    }
    Box(Modifier.focusRestorer()) {
    BasicTextField(value = tfv, onValueChange = { tfv = it; val (t, c) = ImeCommit.onValue(it); change(t, c) }, minLines = minLines, maxLines = if (singleLine) 1 else 6, singleLine = singleLine,
        modifier = Modifier.fillMaxWidth().then(if (boxCapOn) Modifier.heightIn(max = boxCapDp.dp) else Modifier).heightIn(min = 48.dp).padding(horizontal = 16.dp).fieldKeys(focus)
            .onGloballyPositioned { c -> fieldSize = c.size; boxCoords = c; probeWrite(c) }
            .bringIntoViewRequester(bring)
            /* both ways: RC16 (2026-12-10) logged the Ten box and the Tu khoa box asking for a scroll in the same burst, and
               the box that had just lost the cursor won, so the page stopped with the focused box under the keyboard. */
            .focusRequester(fieldFocus).onFocusChanged { focusedNow = it.isFocused; if (it.isFocused) slot.value = label },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None, autoCorrectEnabled = false,
            imeAction = if (singleLine) androidx.compose.ui.text.input.ImeAction.Done else androidx.compose.ui.text.input.ImeAction.Default),
        /* Done means "finished with this box": drop the saved slot too, or a rotation right after Done puts the cursor back in the box the
           user just left. Tab and Esc already give the slot up in fieldKeys; the IME action does not go through fieldKeys, so it says so here. */
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus(); if (slot.value == label) slot.value = "" }),
        textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = HexTokens.InputSp.sp, lineHeight = (HexTokens.InputSp + HexTokens.LineExtraSp).sp),
        cursorBrush = SolidColor(ink),
        /* the padding sits inside the field so its touch target is at least 48 dp high (same 16 dp look) */
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = HexTokens.FieldPadDp.dp), contentAlignment = Alignment.CenterStart) { inner() }
        })
    }
}

/** Typing mistakes the matcher accepts silently, shown under the keywords box (at most 3, one per line and kind). */
@Composable
internal fun KeywordWarnings(text: String, max: Int = 3, includeOver: Boolean = true) {
    val issues = remember(text) { KeywordLint.lintText(text).take(max) }
    val over = remember(text) { com.ytfocus.app.inject.KeywordText.overLimit(text) }
    /* Nothing to say = draw nothing. An empty Column is still a child, so the parent's spacedBy adds a gap for it:
       the Keywords page showed 24 dp between the field card and the syntax card instead of 12 (measured on the rig,
       1080x1920 @420dpi, 14/12/2026). */
    if (!(includeOver && over) && issues.isEmpty()) return
    /* one polite live region: a warning that appears or changes while typing is read; an unchanged one is not read again */
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        if (includeOver && over)
            BasicText(nbspAfterNumbers(stringResource(R.string.kw_truncated, com.ytfocus.app.inject.KeywordText.MAX_LINES, com.ytfocus.app.inject.KeywordText.MAX_LINE_CHARS)), Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                style = TextStyle(fontFamily = inter, fontSize = HexTokens.NoteSp.sp, lineHeight = (HexTokens.NoteSp + HexTokens.LineExtraSp).sp, color = colorResource(R.color.warn)))
        issues.forEach { (line, issue) ->
            val res = when (issue) {
                KeywordLint.Issue.GLUED_BANG -> R.string.kw_warn_glued_bang
                KeywordLint.Issue.EXCLUSION_ONLY -> R.string.kw_warn_exclusion_only
                KeywordLint.Issue.DOUBLE_MARKER -> R.string.kw_warn_double_marker
                KeywordLint.Issue.NO_EFFECT -> R.string.kw_warn_no_effect
            }
            BasicText(stringResource(res, line), Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                style = TextStyle(fontFamily = inter, fontSize = HexTokens.NoteSp.sp, lineHeight = (HexTokens.NoteSp + HexTokens.LineExtraSp).sp, color = colorResource(R.color.warn)))
        }
    }
}

/** "44 keywords" with U+00A0 after the number: a line never ends in a lone number ("..., 0" then "channels"). Only the first space after a run of digits changes; TalkBack reads U+00A0 as a space. */
internal fun nbspAfterNumber(s: String): String = Regex("(\\d+) ").replaceFirst(s, "\$1\u00A0")

/** The same for every number in a text with more than one ("2000 lines, 200 characters"). */
internal fun nbspAfterNumbers(s: String): String = Regex("(\\d+) ").replace(s, "\$1\u00A0")

/** A deleted topic that can still be brought back (Undo, 5 s). In memory only: the list screen reads it after the editor closes. */
internal data class DeletedTopic(val topic: Topic, val index: Int, val at: Long)

internal object TopicUndo {
    const val WINDOW_MS = 5_000L
    /** [base], or the system's recommended timeout (Settings, Accessibility, Time to take action) when that is longer. It never shortens. */
    fun windowMs(ctx: android.content.Context, base: Long): Long = runCatching {
        val am = ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        maxOf(base, am.getRecommendedTimeoutMillis(base.toInt(), android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT or android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS).toLong())
    }.getOrDefault(base)
    private var last: DeletedTopic? = null
    fun push(t: Topic, index: Int, now: Long) { last = DeletedTopic(t, index, now) }
    fun peek(now: Long, window: Long = WINDOW_MS): DeletedTopic? = last?.takeIf { now - it.at < window }
    fun take(now: Long): DeletedTopic? = peek(now).also { last = null }
    fun clear() { last = null }
}

/** The topic the editor was opened for: the list focuses that row again when it comes back (Esc or Back), unless the Undo row has focus. */
internal object LastEdited {
    var index = -1
    fun take(use: Boolean): Int { val i = index; index = -1; return if (use) i else -1 }
}
