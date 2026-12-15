package com.ytfocus.app.ui

/**
 * Size tokens shared with Hex (anomalyco/hex HexSettings.kt).
 *
 * Every number here is Hex's own. HexPixelParityTest measures them back off a rendered screen and off Hex's
 * published settings screenshot, so a token that drifts shows up as a red test with the pixel delta.
 */
object HexTokens {
    const val CardRadiusDp = 14
    const val ButtonMinDp = 52
    const val CaptionSp = 14
    const val NoteSp = 13
    const val LineExtraSp = 5
    const val ChevronSp = 22
    const val ValueSp = 15
    const val StatusSp = 14
    const val InputSp = 16
    const val ButtonSp = 16
    /** Hex field padding is 14 dp vertical (WordsSettings Field). */
    const val FieldPadDp = 14
    /** Hex Detail paragraph, 16 sp, no line cap. */
    const val BodySp = 16

    /* Page rhythm (Hex settings page): 20 dp sides, 12 dp top, 24 dp bottom, 16 dp between blocks. */
    const val PageMarginDp = 20
    const val PageTopDp = 12
    const val PageBottomDp = 24
    const val BlockGapDp = 16
    /** Header row: 52 dp minimum, 26 sp SemiBold title, 44 dp back target (this app keeps 48 dp: the Android touch minimum). */
    const val HeaderMinDp = 52
    const val TitleSp = 26

    /* A row: 52 dp minimum (56 dp with a switch), 16 dp sides, 10 dp vertical, 16 sp Medium title. */
    const val RowMinDp = 52
    const val ToggleMinDp = 56
    const val RowPadDp = 10
    const val RowTitleSp = 16
}
