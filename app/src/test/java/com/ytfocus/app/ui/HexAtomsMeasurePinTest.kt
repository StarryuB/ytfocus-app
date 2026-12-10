package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * longestWordDp / textWidthDp (HexAtoms.kt) are private and measure through a TextMeasurer with the real Inter font:
 * no JVM font resolver exists, so no true measurement runs off-device. PIN-ONLY by necessity, not preference: the pin
 * holds the contract that the width budget of a title is its widest single word (split on space and newline), measured
 * in Inter at the given size and weight, with empty text floored at 0f. NOT COMPILED, NOT RUN (gradle is paused).
 */
class HexAtomsMeasurePinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val hex = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HexAtoms.kt")

    @Test fun theLongestWordSplitsOnSpaceAndNewlineWithAZeroFloor() {
        assertTrue(hex.contains("privatefunlongestWordDp("))
        assertTrue(hex.contains("text.split('','\\n').maxOfOrNull{textWidthDp(m,d,it,sp,weight)}?:0f"))
    }

    @Test fun theWidthIsMeasuredInInterAtTheGivenSizeAndWeight() {
        assertTrue(hex.contains("privatefuntextWidthDp("))
        assertTrue(hex.contains("m.measure(text,TextStyle(fontFamily=inter,fontWeight=weight,fontSize=sp.sp)).size.width.toDp().value"))
    }
}
