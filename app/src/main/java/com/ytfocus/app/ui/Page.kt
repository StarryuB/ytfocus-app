package com.ytfocus.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytfocus.app.R

/* Page frame after Hex's settings pages (MIT, (c) 2026 Christopher Langton): 520 dp column, 20 dp side
   margin, 12 dp top, 24 dp bottom, 16 dp between blocks, 52 dp header row with a 26 sp semibold title.
   The back target stays 48 dp where Hex uses 44: 48 dp is the Android touch minimum.
   HexPixelParityTest measures these numbers back off the rendered page. */
@Composable
fun PageScaffold(title: String, back: (() -> Unit)? = null, backFocus: FocusRequester? = null, underTitle: (@Composable ColumnScope.() -> Unit)? = null,
                 /* [trailingText] is the same words [trailing] draws, used only to measure: the header needs to know whether the
                    two fit on one line before it can decide to stack them */
                 trailingText: String? = null, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    if (back != null) BackHandler(onBack = back)
    val ink = colorResource(R.color.ink)
    Box(Modifier.fillMaxSize().background(colorResource(R.color.page)).safeDrawingPadding()
        /* the screens swap inside one window, so TalkBack gets no new window title: the pane title makes it say the screen name when one appears (a Setup step changes it) */
        .semantics { paneTitle = title }
        /* Esc = Back when no text box has taken it. A focused box releases focus on KeyDown and raises EscGate, so the KeyUp of that same press is swallowed here: one press, one action. */
        .onKeyEvent {
            if (back != null && it.key == androidx.compose.ui.input.key.Key.Escape) {
                if (it.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) EscGate.released = false   /* a KeyDown that reached the page was not a box's release */
                if (it.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) { if (EscGate.released) { EscGate.released = false; true } else { back(); true } } else false
            } else false
        },
        contentAlignment = Alignment.TopCenter) {
        /* the keyboard inset is already in safeDrawingPadding on the frame above (WindowInsets.safeDrawing = systemBars +
           ime + display cutout). A second imePadding here counted it twice and left the scroll area a keyboard-height short
           in landscape, so a focused box could not be shown whole (measured 2026-12-10 on a 1280x720 phone). */
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(androidx.compose.runtime.saveable.rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) })   /* saved: a rotation or process death keeps the scroll position on every page */
            .padding(horizontal = HexTokens.PageMarginDp.dp).padding(top = HexTokens.PageTopDp.dp, bottom = HexTokens.PageBottomDp.dp),
            verticalArrangement = Arrangement.spacedBy(HexTokens.BlockGapDp.dp)) {
            /* the header block: the title row and whatever sits under it (Home's status line) are one block, so no
               block gap falls between them, as in Hex (HexSettings.kt 156-185 wraps both in one Column) */
            Column {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                /* Does the title's longest word still fit beside the count? At font 2.0 with display 1.5 the window is 240 dp
                   wide and "Bước 1 trong 3" takes most of it: a title given weight(1f) was squeezed to 14 dp and its text was
                   cut. So the header stacks there: the title takes the full line, the count goes under it, still at the right
                   end. Same rule as Entry's value: measured, never guessed from a font size. */
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val dens = androidx.compose.ui.platform.LocalDensity.current
                fun w(text: String, sp: Int, weight: FontWeight) = with(dens) {
                    measurer.measure(text, androidx.compose.ui.text.TextStyle(fontFamily = inter, fontWeight = weight, fontSize = sp.sp)).size.width.toDp().value
                }
                val longestWord = title.split(' ', '\n').maxOfOrNull { w(it, HexTokens.TitleSp, FontWeight.SemiBold) } ?: 0f
                val countW = trailingText?.let { w(it, HexTokens.ValueSp, FontWeight.Normal) } ?: 0f
                val stacked = trailing != null && longestWord + 12f + countW > maxWidth.value
                val titleLabel = @Composable { mod: Modifier ->
                    Label(title, size = HexTokens.TitleSp, weight = FontWeight.SemiBold, lines = Int.MAX_VALUE, mod = mod.semantics { heading() })
                }
                if (!stacked) Row(Modifier.heightIn(min = HexTokens.HeaderMinDp.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (back != null) Box(Modifier.size(48.dp).then(if (backFocus != null) Modifier.focusRequester(backFocus) else Modifier).spaceActivates(back).clickable(role = Role.Button, onClick = back),
                        contentAlignment = Alignment.CenterStart) {
                        Image(painterResource(R.drawable.ic_back), stringResource(R.string.back_label),
                            Modifier.size(24.dp), colorFilter = ColorFilter.tint(ink))
                    }
                    titleLabel(if (trailing != null) Modifier.weight(1f) else Modifier)
                    /* the header's right end, as Hex's setup puts "Step 1 of 3" there (Hex welcome screenshot): one quiet line,
                       never a second heading. The caller owns its semantics, so a page can keep its own live region on it.
                       Pinned to the first title line, not centred in the row: a step whose title wraps to two lines must not
                       move the count down (SetupWizardTest measures its y on every step). */
                    if (trailing != null) {
                        val lineH = with(dens) { (HexTokens.TitleSp + HexTokens.LineExtraSp).sp.toDp() }
                        Box(Modifier.align(Alignment.Top).padding(start = 12.dp).heightIn(min = lineH), contentAlignment = Alignment.Center) { trailing() }
                    }
                } else Column(Modifier.heightIn(min = HexTokens.HeaderMinDp.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (back != null) Box(Modifier.size(48.dp).then(if (backFocus != null) Modifier.focusRequester(backFocus) else Modifier).spaceActivates(back).clickable(role = Role.Button, onClick = back),
                            contentAlignment = Alignment.CenterStart) {
                            Image(painterResource(R.drawable.ic_back), stringResource(R.string.back_label),
                                Modifier.size(24.dp), colorFilter = ColorFilter.tint(ink))
                        }
                        titleLabel(Modifier)
                    }
                    Box(Modifier.fillMaxWidth().padding(top = 2.dp), contentAlignment = Alignment.CenterEnd) { trailing?.invoke() }
                }
            }
            underTitle?.invoke(this)
            }
            content()
        }
    }
}

/** Muted 14 sp caption over a card, 16 dp in, 8 dp above the card (Hex: Labs page). */
@Composable
fun Section(caption: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (caption != null) Label(caption, size = HexTokens.CaptionSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(start = 16.dp).semantics { heading() })
        content()
    }
}
