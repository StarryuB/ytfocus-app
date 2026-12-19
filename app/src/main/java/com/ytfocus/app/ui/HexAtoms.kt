/*
 * UI atoms adapted from Hex (https://github.com/anomalyco/hex)
 * Copyright (c) 2026 Christopher Langton — MIT License (see assets/licenses/hex-mit.txt)
 */
package com.ytfocus.app.ui

import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytfocus.app.R

@Composable
fun Label(text: String, size: Int = HexTokens.RowTitleSp, weight: FontWeight = FontWeight.Normal,
          muted: Boolean = false, lines: Int = 1, mod: Modifier = Modifier) {
    BasicText(text, mod, style = TextStyle(fontFamily = inter, fontWeight = weight, fontSize = size.sp,
        lineHeight = (size + HexTokens.LineExtraSp).sp, color = colorResource(if (muted) R.color.quiet else R.color.ink)),
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Card(mod: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(mod.fillMaxWidth().clip(RoundedCornerShape(HexTokens.CardRadiusDp.dp)).background(colorResource(R.color.sheet)),
        content = content)
}

@Composable
fun RuleLine() {
    Spacer(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(colorResource(R.color.rule)))
}

@Composable
/** Title and note wrap without a cap: at font scale 2.0 nothing ends in an ellipsis. */
private fun RowScope.RowTitle(title: String, note: String?, muted: Boolean = false) {
    Column(Modifier.weight(1f)) {
        Label(title, weight = FontWeight.Medium, muted = muted, lines = Int.MAX_VALUE)
        if (note != null) Label(note, size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
    }
}

/** True when the value has to go under the title: the longest word of the title, the gap and the value do not fit one row (320 dp at font 2.0: "Language" beside "English  ›"). */
internal fun entryStacks(maxWordDp: Float, valueDp: Float, availDp: Float, gapDp: Float = 10f): Boolean =
    valueDp > 0f && maxWordDp + gapDp + valueDp > availDp

private val TRAILING_CHEVRON_GAP = Regex("\\s+(?=[\\u203a\\u2039]$)")

/** The chevron never wraps to a line of its own: the gap before a trailing one (or its RTL mirror) is non-breaking. */
internal fun chevronGlued(value: String): String = TRAILING_CHEVRON_GAP.replace(value, "\u00A0")

/** The chevron a page-opening row keeps after its value: 8 dp of air, 22 sp, quiet, never spoken. */
@Composable
private fun ChevronGlyph() {
    val shown = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) "\u2039" else "\u203A"
    /* the 8 dp of air is padding, not a width: the row's width stays the page's */
    Label(shown, muted = true, size = HexTokens.ChevronSp, lines = 1, mod = Modifier.padding(start = 8.dp).clearAndSetSemantics { })
}

@Composable
fun Entry(title: String, note: String? = null, value: String = "›", action: (() -> Unit)? = null,
          state: String? = null,
          /* a page-opening row that also carries a value: the value, an 8 dp gap, then the chevron (Hex Home keeps a chevron on
             every row that opens a page; Hex sub-pages show the value alone). Decoration for TalkBack: the value is spoken. */
          trailingChevron: Boolean = false,
          /* a caller may cap the title (a typed topic name can be hundreds of glyphs); the default wraps uncapped (the font 2.0 no-ellipsis rule) */
          titleLines: Int = Int.MAX_VALUE,
          /* Role.RadioButton for a row that picks one of several; mod carries a focus requester */
          role: Role = Role.Button, mod: Modifier = Modifier,
          /* a row that is a sentence rather than a label (Home's first-run hint) sets its title in the quiet colour, the
             same weight as every other note on the page */
          titleMuted: Boolean = false) {
    /* TalkBack reads the count/state ("19", "Off", "English") but not the glyphs (›, ✓, +, !) */
    /* the chevron is a right-pointing glyph in the text: in an RTL layout it is drawn turned (the spoken text still comes from value) */
    val shown = chevronGlued(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) value.replace('\u203a', '\u2039') else value)
    val spoken = state ?: value.filter { it.isLetterOrDigit() || it == ' ' }.trim()
    val group = if (action == null && state != null) Modifier.semantics(mergeDescendants = true) { } else Modifier
    val hasValue = (action != null || state != null) && value.isNotEmpty()
    /* glyphs (›, ✓, +, !) are decoration: narrow, they never get a line under the title */
    val glyphOnly = value.none { it.isLetterOrDigit() }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    /* click stays next to the row: the 48 dp minimum on the container must sit within the source window the a11y sweeps scan */
    val click = if (action != null) Modifier.spaceActivates(action).clickable(role = role, onClick = action).semantics { entrySelected(role, value)?.let { selected = it } } else Modifier
    BoxWithConstraints(Modifier.fillMaxWidth().then(mod).then(click).then(group).heightIn(min = HexTokens.RowMinDp.dp).padding(horizontal = 16.dp, vertical = HexTokens.RowPadDp.dp),
        contentAlignment = Alignment.CenterStart) {
        /* the value sits right of the title; when the longest word of the title and the value do not fit one row (large font, narrow screen) it goes under the title */
        val valueSp = if (value == "›") HexTokens.ChevronSp else HexTokens.ValueSp
        val maxWordDp = maxOf(longestWordDp(measurer, density, title, FontWeight.Medium, HexTokens.RowTitleSp), if (note != null) longestWordDp(measurer, density, note, FontWeight.Normal, HexTokens.NoteSp) else 0f)
        /* the column the value would get beside the title (its 140 dp cap, or what the title leaves) */
        val valueColumnDp = minOf(140f, maxWidth.value - maxWordDp - 10f)
        /* a value that needs more than its 2 lines in that column (a big font, a long translation) goes under the title: wrapping strands the chevron on a line of its own */
        val valueLines = if (!hasValue || valueColumnDp <= 0f) 0 else measurer.measure(shown, TextStyle(fontFamily = inter, fontSize = valueSp.sp),
            constraints = androidx.compose.ui.unit.Constraints(maxWidth = with(density) { valueColumnDp.dp.roundToPx() })).lineCount
        val stacked = hasValue && entryStacks(
            maxWordDp = maxWordDp,
            valueDp = if (glyphOnly) 0f else minOf(140f, textWidthDp(measurer, density, shown, valueSp)),
            availDp = maxWidth.value) || valueLines > 2
        /* 2 value lines (at most 140 dp beside the title); full width when stacked */
        val valueLabel: @Composable () -> Unit = {
            Label(shown, muted = true, lines = 2, size = valueSp, mod = (if (stacked) Modifier else Modifier.widthIn(max = 140.dp)).clearAndSetSemantics { if (spoken.isNotEmpty()) text = AnnotatedString(spoken) })
        }
        if (stacked) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Label(title, weight = FontWeight.Medium, lines = titleLines)
            if (note != null) Label(note, size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
            valueLabel()
            if (trailingChevron) ChevronGlyph()
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            /* title and note wrap without a cap so a large system font wraps the label instead of truncating it */
            if (titleLines == Int.MAX_VALUE) RowTitle(title, note, titleMuted)
            /* a caller that caps the title (a typed topic name) gets the same block with the cap; the note still wraps */
            else Column(Modifier.weight(1f)) {
                Label(title, weight = FontWeight.Medium, muted = titleMuted, lines = titleLines)
                if (note != null) Label(note, size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
            }
            if ((action != null || state != null) && value.isNotEmpty()) valueLabel()
            if (trailingChevron) ChevronGlyph()
        }
    }
}

private fun textWidthDp(m: androidx.compose.ui.text.TextMeasurer, d: androidx.compose.ui.unit.Density, text: String, sp: Int, weight: FontWeight = FontWeight.Normal): Float =
    with(d) { m.measure(text, TextStyle(fontFamily = inter, fontWeight = weight, fontSize = sp.sp)).size.width.toDp().value }

private fun longestWordDp(m: androidx.compose.ui.text.TextMeasurer, d: androidx.compose.ui.unit.Density, text: String, weight: FontWeight, sp: Int): Float =
    text.split(' ', '\n').maxOfOrNull { textWidthDp(m, d, it, sp, weight) } ?: 0f

@Composable
fun Toggle(title: String, note: String?, on: Boolean, enabled: Boolean = true, disabledReason: String? = null, label: String? = null, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f).spaceActivates({ if (enabled) change(!on) }).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change)
        .semantics { if (!enabled && disabledReason != null) stateDescription = disabledReason; if (label != null) contentDescription = label }
        .heightIn(min = HexTokens.ToggleMinDp.dp).padding(horizontal = 16.dp, vertical = HexTokens.RowPadDp.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        /* the title wraps without a cap so a large system font (2.0x) does not truncate (the longest title needs 4 lines at 2.0x in 248 dp) */
        RowTitle(title, note)
        /* Hex's own toggle: track ink when on and modifier when off, no border, knob page when on and key when off
           (HexSettings.kt 452-454). The 1.5 dp quiet ring and the quiet knob were ours. */
        Box(Modifier.size(38.dp, 23.dp).background(colorResource(if (on) R.color.ink else R.color.modifier), RoundedCornerShape(50))
            .padding(3.dp), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Spacer(Modifier.size(17.dp).background(colorResource(if (on) R.color.page else R.color.key), RoundedCornerShape(50)))
        }
    }
}

@Composable
fun BigButton(text: String, mod: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().then(mod).clip(RoundedCornerShape(HexTokens.CardRadiusDp.dp))
            .background(colorResource(R.color.ink))
            .spaceActivates(onClick).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = HexTokens.ButtonMinDp.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text, style = TextStyle(fontFamily = inter, fontWeight = FontWeight.SemiBold,
            fontSize = HexTokens.ButtonSp.sp, lineHeight = (HexTokens.ButtonSp + HexTokens.LineExtraSp).sp, color = colorResource(R.color.page)))
    }
}
@Composable
fun Action(text: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).spaceActivates(onClick).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) { Label(text, weight = FontWeight.Medium, size = HexTokens.ValueSp, lines = Int.MAX_VALUE) }
}

/** The selected state a row announces: a choice row always has one, any other row only when it shows the tick. */
internal fun entrySelected(role: Role, value: String): Boolean? =
    if (role == Role.RadioButton) value == "✓" else if (value == "✓") true else null
