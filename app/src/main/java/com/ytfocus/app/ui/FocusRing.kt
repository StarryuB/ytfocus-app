package com.ytfocus.app.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Keyboard and switch-access focus must be visible: a 2 dp ring in the text colour (16:1 on the page, so well
 * above the 3:1 WCAG 1.4.11 asks for) around the focused row or button. A press draws a light overlay.
 * The default ripple only tints a focused item by about 10 %, which is hard to see.
 */
internal class FocusRingIndication(val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = RingNode(interactionSource, color)
    override fun equals(other: Any?) = other is FocusRingIndication && other.color == color
    override fun hashCode() = color.hashCode()

    private class RingNode(private val source: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
        private var focused by mutableStateOf(false)
        private var pressed by mutableStateOf(false)

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect {
                    when (it) {
                        is FocusInteraction.Focus -> focused = true
                        is FocusInteraction.Unfocus -> focused = false
                        is PressInteraction.Press -> pressed = true
                        is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    }
                    invalidateDraw()
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (pressed) drawRect(color.copy(alpha = 0.10f))
            if (focused) {
                val w = 2.dp.toPx()
                drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(w / 2f, w / 2f),
                    size = Size(size.width - w, size.height - w), style = Stroke(w))
            }
        }

    }
}

/** clickable() answers Enter and D-pad centre. Space is added here; place it before clickable/toggleable so a library handler, if any, wins. */
internal fun Modifier.spaceActivates(onClick: () -> Unit): Modifier = this.composed {
    /* armed by this row's own Space KeyDown: a KeyUp that arrives after focus moved here (Space held while Tab) does not fire it, and losing focus disarms */
    var armed by remember { mutableStateOf(false) }
    Modifier.onFocusChanged { if (!it.hasFocus) armed = false }.onKeyEvent {
        if (it.key == Key.Spacebar) {
            if (it.type == KeyEventType.KeyDown) armed = true
            else if (it.type == KeyEventType.KeyUp) { if (armed) onClick(); armed = false }
            true
        } else false
    }
}

/** Set by a text box when Esc released its focus; the page swallows the KeyUp of that press once. */
internal object EscGate { var released = false }

/** Text boxes: Tab and Shift+Tab move focus (a multi-line box would swallow them), Esc releases focus. */
/** The box that last took the cursor on this page, by label ("" = none). The page saves it, so a rotation puts the cursor back where typing stopped; Tab and Escape give it up on purpose. */
internal val LocalFocusSlot = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableState<String>> { androidx.compose.runtime.mutableStateOf("") }

internal fun Modifier.fieldKeys(focus: FocusManager): Modifier = composed {
    val slot = LocalFocusSlot.current
    this.onPreviewKeyEvent {
        if (it.type != KeyEventType.KeyDown) false
        else when (it.key) {
            Key.Tab -> { focus.moveFocus(if (it.isShiftPressed) FocusDirection.Previous else FocusDirection.Next); true }
            Key.Escape -> { EscGate.released = true; focus.clearFocus(); true }
            else -> false
        }.also { handled -> if (handled) slot.value = "" }
    }
}
