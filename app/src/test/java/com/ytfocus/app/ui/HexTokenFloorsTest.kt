package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every number in HexTokens, held twice: to the reference's own value, and to the floor it may never fall below.
 *
 * The touch, gesture and pixel sweeps read a token by name (`heightIn(min = HexTokens.RowMinDp.dp)`), so a token
 * whose number shrinks keeps them green: the name still matches and nothing compares the number. This case
 * compares the number. The floor is separate from the value on purpose: a re-measured reference may move the
 * value, and the floor still holds the requirement that made the token matter in the first place.
 *
 * Where nothing but the reference sets a number (type sizes, page rhythm, padding), the floor equals the value:
 * the two assertions agree today, and the requirement is written down next to the number instead of being
 * implied by it.
 */
class HexTokenFloorsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private class Held(val value: Int, val reference: Int, val floor: Int, val unit: String, val reason: String)

    private val held = linkedMapOf(
        /* Touch targets: Android's minimum interactive size is 48 dp, and the reference draws 52 / 56. */
        "RowMinDp" to Held(HexTokens.RowMinDp, 52, 48, "dp", "a row is a tap target; 48 dp is the minimum interactive size"),
        "ToggleMinDp" to Held(HexTokens.ToggleMinDp, 56, 48, "dp", "the row around a switch is a tap target; 48 dp is the minimum interactive size"),
        "ButtonMinDp" to Held(HexTokens.ButtonMinDp, 52, 48, "dp", "a button is a tap target; 48 dp is the minimum interactive size"),
        "HeaderMinDp" to Held(HexTokens.HeaderMinDp, 52, 48, "dp", "the header carries the 48 dp back target, so it cannot be shorter than the tap minimum"),

        /* Neighbours and edges: the page margin and the gap between blocks. */
        "PageMarginDp" to Held(HexTokens.PageMarginDp, 20, 16, "dp", "below 16 dp the text sits closer to the screen edge than an Android content inset allows"),
        "BlockGapDp" to Held(HexTokens.BlockGapDp, 16, 8, "dp", "neighbouring tap targets need at least 8 dp between them"),

        /* The rest of the reference's rhythm and type scale: the number itself is the requirement. */
        "PageTopDp" to Held(HexTokens.PageTopDp, 12, 12, "dp", "the reference's page top; nothing else sets it"),
        "PageBottomDp" to Held(HexTokens.PageBottomDp, 24, 24, "dp", "the reference's page bottom; nothing else sets it"),
        "RowPadDp" to Held(HexTokens.RowPadDp, 10, 10, "dp", "the reference's row padding; nothing else sets it"),
        "FieldPadDp" to Held(HexTokens.FieldPadDp, 14, 14, "dp", "the reference's field padding; the 48 dp field box is heightIn(min = 48.dp) plus this padding"),
        "CardRadiusDp" to Held(HexTokens.CardRadiusDp, 14, 14, "dp", "the reference's card corner; nothing else sets it"),
        "TitleSp" to Held(HexTokens.TitleSp, 26, 26, "sp", "the reference's page title size; nothing else sets it"),
        "RowTitleSp" to Held(HexTokens.RowTitleSp, 16, 16, "sp", "the reference's row title size; nothing else sets it"),
        "InputSp" to Held(HexTokens.InputSp, 16, 16, "sp", "the reference's field text size; nothing else sets it"),
        "ButtonSp" to Held(HexTokens.ButtonSp, 16, 16, "sp", "the reference's button text size; nothing else sets it"),
        "BodySp" to Held(HexTokens.BodySp, 16, 16, "sp", "the reference's paragraph size; nothing else sets it"),
        "ValueSp" to Held(HexTokens.ValueSp, 15, 15, "sp", "the reference's row value size; nothing else sets it"),
        "CaptionSp" to Held(HexTokens.CaptionSp, 14, 14, "sp", "the reference's caption size; nothing else sets it"),
        "StatusSp" to Held(HexTokens.StatusSp, 14, 14, "sp", "the reference's status line size; nothing else sets it"),
        "NoteSp" to Held(HexTokens.NoteSp, 13, 13, "sp", "the reference's note size; A11ySweep3 holds its contrast, this holds its size"),
        "LineExtraSp" to Held(HexTokens.LineExtraSp, 5, 5, "sp", "the reference's extra line height over the text size; nothing else sets it"),
        "ChevronSp" to Held(HexTokens.ChevronSp, 22, 22, "sp", "the reference's chevron size; nothing else sets it")
    )

    /** The floor first, so a number taken below it reports the requirement it broke, not only that it moved. */
    private fun hold(name: String) {
        val h = held.getValue(name)
        assertTrue(
            "$name = ${h.value}${h.unit} is below its floor of ${h.floor}${h.unit}: ${h.reason}",
            h.value >= h.floor
        )
        assertEquals(
            "$name is ${h.value}${h.unit}; the reference's number is ${h.reference}${h.unit} (a re-measured reference changes this line and keeps the floor)",
            h.reference, h.value
        )
    }

    @Test fun rowMin() = hold("RowMinDp")
    @Test fun toggleMin() = hold("ToggleMinDp")
    @Test fun buttonMin() = hold("ButtonMinDp")
    @Test fun headerMin() = hold("HeaderMinDp")
    @Test fun pageMargin() = hold("PageMarginDp")
    @Test fun blockGap() = hold("BlockGapDp")
    @Test fun pageTop() = hold("PageTopDp")
    @Test fun pageBottom() = hold("PageBottomDp")
    @Test fun rowPad() = hold("RowPadDp")
    @Test fun fieldPad() = hold("FieldPadDp")
    @Test fun cardRadius() = hold("CardRadiusDp")
    @Test fun title() = hold("TitleSp")
    @Test fun rowTitle() = hold("RowTitleSp")
    @Test fun input() = hold("InputSp")
    @Test fun button() = hold("ButtonSp")
    @Test fun body() = hold("BodySp")
    @Test fun value() = hold("ValueSp")
    @Test fun caption() = hold("CaptionSp")
    @Test fun status() = hold("StatusSp")
    @Test fun note() = hold("NoteSp")
    @Test fun lineExtra() = hold("LineExtraSp")
    @Test fun chevron() = hold("ChevronSp")

    /** A token added to HexTokens.kt must be held here: an unheld token is a number no case compares. */
    @Test fun everyTokenIsHeld() {
        val dir = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
        val declared = Regex("""const val (\w+) = (\d+)""").findAll(File(dir, "HexTokens.kt").readText()).map { it.groupValues[1] }.toList()
        assertTrue("HexTokens.kt must declare its tokens (scan broken), found $declared", declared.size >= 22)
        val unheld = declared.filterNot { held.containsKey(it) }
        val gone = held.keys.filterNot { it in declared }
        assertTrue("HexTokens.kt tokens with no floor case here: $unheld", unheld.isEmpty())
        assertTrue("floor cases for tokens HexTokens.kt no longer declares: $gone", gone.isEmpty())
    }
}
