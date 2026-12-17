package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The switch reads its state from the knob's position and from the track colour, not from the thumb's contrast:
 * the off thumb is drawn in key on the modifier track, 1.35:1 by day and 1.29:1 at night. This measures the two cues
 * on a render of the Blocks page at the reference frame's own density, so the claim in A11ySweep15Test is backed by
 * pixels rather than by reading the source.
 *
 * The off knob is the only pure-white (#FFFFFF) thing in its row, the page being #FAFBFC. The on knob is drawn in
 * the page colour, so it is read as the gap between the two ink runs of the track: the knob's own pixels, seen as a
 * hole in the track.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h731dp-420dpi")
class ToggleKnobTravelTest {

    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("build/toggleknob").apply { mkdirs() }

    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            "blocks" -> BlocksPage(back = {})
            else -> {}
        }
    }

    private fun argb(img: HexPixel.Img, x: Int, y: Int) = img.argb[y * img.w + x]

    private fun runs(img: HexPixel.Img, y: Int, colour: Int, from: Int, to: Int, minLen: Int = 1): List<IntArray> {
        val out = mutableListOf<IntArray>()
        var start = -1
        for (x in from..to + 1) {
            val hit = x <= to && argb(img, x, y) == colour
            if (hit && start < 0) start = x
            if (!hit && start >= 0) { if (x - start >= minLen) out += intArrayOf(start, x - 1); start = -1 }
        }
        return out
    }

    /** One band per switch: rows that carry a track run of at least 20 px, joined across the knob's own rows. */
    private fun bands(img: HexPixel.Img, track: Int, from: Int, to: Int): List<IntArray> {
        val bands = mutableListOf<IntArray>()
        for (y in 0 until img.h) {
            if (runs(img, y, track, from, to, 20).isEmpty()) continue
            val last = bands.lastOrNull()
            if (last != null && y - last[1] <= 8) last[1] = y else bands += intArrayOf(y, y)
        }
        /* a switch is ~60 px tall; a line of text carrying ink is three rows */
        return bands.filter { it[1] - it[0] >= 40 }
    }

    @Test
    fun theKnobTravelsAndTheTrackChangesColour() {
        harness.start()
        val c = Case("blocks", "en", 1.0f, false)
        harness.show(c)
        harness.shot(outDir, c)
        val img = HexPixel.loadPng(File(outDir, "${c.tag}.png"))
        val d = rule.activity.resources.displayMetrics.density
        val from = img.w - 300
        val to = img.w - 20

        val off = bands(img, 0xFFCED3DA.toInt(), from, to)   // modifier track
        val on = bands(img, 0xFF191C20.toInt(), from, to)    // ink track
        assertTrue("off switches on the Blocks page: ${off.size}", off.size >= 2)
        assertTrue("on switches on the Blocks page: ${on.size}", on.size >= 1)

        /* read each switch on its own middle row: the knob is the white run between the two off runs, and the gap
           between the two ink runs on the on track */
        val offCentres = off.map { b ->
            val y = (b[0] + b[1]) / 2
            val w = runs(img, y, 0xFFFFFFFF.toInt(), from, to)
            assertTrue("the off knob is drawn in key, one run at y=$y: ${w.size}", w.size == 1)
            (w[0][0] + w[0][1]) / 2f
        }
        val onCentres = on.mapNotNull { b ->
            val y = (b[0] + b[1]) / 2
            val ink = runs(img, y, 0xFF191C20.toInt(), from, to)
            /* the gap between the runs is the knob: 17 dp of a 38 dp track, so 30..60 px at this density */
            val gap = if (ink.size >= 2) (ink[1][0] - 1) - (ink[0][1] + 1) + 1 else 0
            if (ink.size < 2 || gap !in 30..60) null else ((ink[0][1] + 1) + (ink[1][0] - 1)) / 2f
        }
        assertTrue("the on knob is visible as a gap in the ink track: ${onCentres.size}", onCentres.isNotEmpty())

        val offMean = offCentres.average().toFloat()
        val onMean = onCentres.average().toFloat()
        /* the reference switch: 38 dp track, 3 dp inset, 17 dp knob, so the knob travels 38 - 2*3 - 17 = 15 dp */
        val travelDp = (onMean - offMean) / d
        assertEquals("knob travel on the render, dp", 15.0, travelDp.toDouble(), 1.5)
        assertTrue("the off knob sits left of the on knob", onMean > offMean + 20f)
        println("TOGGLE-KNOB off centres $offCentres px (mean $offMean), on centres $onCentres px (mean $onMean), travel ${"%.2f".format(travelDp)} dp at $d px/dp")
    }
}
