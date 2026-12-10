package com.ytfocus.app.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

/**
 * FocusRingIndication value semantics: equal colors make equal indications with equal hash codes, different colors do
 * not, and create() hands each call its own node. onAttach and draw are not exercised here: onAttach needs a node
 * attached to a composed layout and draw needs a canvas; they are named for the coverage map and stay documented in
 * FocusRing.kt itself. Plain JVM. NOT COMPILED, NOT RUN (gradle is paused).
 */
class FocusRingIndicationTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun equalColorsAreEqualIndications() {
        val a = FocusRingIndication(Color(0xFF112233))
        val b = FocusRingIndication(Color(0xFF112233))
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test fun differentColorsAreNotEqual() {
        assertNotEquals(FocusRingIndication(Color(0xFF112233)), FocusRingIndication(Color(0xFF445566)))
        assertFalse(FocusRingIndication(Color(0xFF112233)).equals("not an indication"))
    }

    @Test fun createHandsEachCallItsOwnNode() {
        val ind = FocusRingIndication(Color(0xFF112233))
        val one = ind.create(MutableInteractionSource())
        val two = ind.create(MutableInteractionSource())
        assertNotNull(one)
        assertNotNull(two)
        assertNotSame(one, two)
    }
}
