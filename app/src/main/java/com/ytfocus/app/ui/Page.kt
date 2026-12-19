package com.ytfocus.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.*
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
fun PageScaffold(title: String, back: (() -> Unit)? = null, backFocus: FocusRequester? = null, underTitle: (@Composable ColumnScope.() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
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
            Row(Modifier.heightIn(min = HexTokens.HeaderMinDp.dp), verticalAlignment = Alignment.CenterVertically) {
                if (back != null) Box(Modifier.size(48.dp).then(if (backFocus != null) Modifier.focusRequester(backFocus) else Modifier).spaceActivates(back).clickable(role = Role.Button, onClick = back),
                    contentAlignment = Alignment.CenterStart) {
                    Image(painterResource(R.drawable.ic_back), stringResource(R.string.back_label),
                        Modifier.size(24.dp), colorFilter = ColorFilter.tint(ink))
                }
                /* with a trailing line the title takes what is left and wraps there, so the count at the right is never
                   clipped at a large font or a long title ("Allow notifications" at 26 sp beside "Step 1 of 3") */
                Label(title, size = HexTokens.TitleSp, weight = FontWeight.SemiBold, lines = Int.MAX_VALUE,
                    mod = (if (trailing != null) Modifier.weight(1f) else Modifier).semantics { heading() })
                /* the header's right end, as Hex's setup puts "Step 1 of 3" there (Hex welcome screenshot): one quiet line,
                   never a second heading. The caller owns its semantics, so a page can keep its own live region on it. */
                if (trailing != null) {
                    /* pinned to the first title line, not centred in the row: a step whose title wraps to two lines must not
                       move the count down (SetupWizardTest measures its y on every step). The floor is one title line in sp,
                       so it grows with the system font: a two-line count at 2.0 is centred in it, never clipped by it. */
                    val lineH = with(androidx.compose.ui.platform.LocalDensity.current) { (HexTokens.TitleSp + HexTokens.LineExtraSp).sp.toDp() }
                    Box(Modifier.align(Alignment.Top).padding(start = 12.dp).heightIn(min = lineH), contentAlignment = Alignment.Center) { trailing() }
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
