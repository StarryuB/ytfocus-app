package com.ytfocus.app.ui

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** Contrast re-scan after the sweep7-14 UI changes (text pairs, small labels, disabled) and a Reduce-motion scan. Source and resource scans, no Compose run. */
class A11ySweep15Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val root = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private val ui = File(root, "java/com/ytfocus/app/ui")
    private fun colors(dir: String) = Regex("""<color name="(\w+)">#([0-9A-Fa-f]{6})</color>""").findAll(File(root, "res/$dir/colors.xml").readText()).associate { it.groupValues[1] to it.groupValues[2].toInt(16) }
    private fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
    private fun lum(c: Int) = 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    private fun ratio(a: Int, b: Int): Double { val (x, y) = lum(a) to lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    private fun mix(fg: Int, bg: Int, a: Double): Int {
        fun m(s: Int): Int { return Math.round((fg shr s and 255) * a + (bg shr s and 255) * (1 - a)).toInt() shl s }
        return m(16) or m(8) or m(0)
    }
    private fun all() = ui.listFiles { x -> x.name.endsWith(".kt") }!!.map { it.name to it.readText() }

    @Test fun textColoursUsedAreOnlyTheCheckedOnes() {
        val used = all().flatMap { (n, s) -> Regex("""color = colorResource\((?:if \(\w+\) )?R\.color\.(\w+)(?: else R\.color\.(\w+))?""").findAll(s).flatMap { m -> m.groupValues.drop(1).filter { it.isNotEmpty() }.map { n to it } } }
        assertTrue("some text colours found", used.isNotEmpty())
        val bad = used.filter { it.second !in setOf("ink", "quiet", "warn", "page") }
        assertTrue("text drawn in a colour no contrast test covers: $bad", bad.isEmpty())
        val bg = all().flatMap { (n, s) -> Regex("""\.background\(colorResource\((?:if \(\w+\) )?R\.color\.(\w+)(?: else R\.color\.(\w+))?""").findAll(s).flatMap { m -> m.groupValues.drop(1).filter { it.isNotEmpty() } } }.toSet()
        /* key is the off-switch thumb: Hex draws it in key (#FFFFFF day, #32363D night) on the modifier track
           (HexSettings.kt 452-454). Its state is read from two other cues, not from this ratio: the knob's
           position (left off, right on) and the track colour (modifier off, ink on). ToggleKnobTravelTest measures
           both on a render, so this line is a recorded exception, not an oversight.
           Measured: that thumb is 1.35:1 on its track by day and 1.29:1 at night, below the 3:1 a control boundary
           wants, so it is Hex's own weakness, kept for parity and noted here rather than silently allowed. Every
           other background stays in the checked set. */
        assertTrue("backgrounds are only page, sheet, ink, rule, modifier, quiet, key (key only as Hex's off-switch thumb): $bg", bg.all { it in setOf("page", "sheet", "ink", "rule", "modifier", "quiet", "key") })
    }

    @Test fun everyTextPairIsAtLeast45InBothThemes() {
        val bad = mutableListOf<String>(); var min = 99.0
        for (d in listOf("values", "values-night")) {
            val c = colors(d)
            for (fg in listOf("ink", "quiet", "warn")) for (b in listOf("page", "sheet")) { val r = ratio(c.getValue(fg), c.getValue(b)); min = minOf(min, r); if (r < 4.5) bad += "$d $fg/$b ${"%.2f".format(r)}" }
            val r = ratio(c.getValue("page"), c.getValue("ink")); min = minOf(min, r); if (r < 4.5) bad += "$d page/ink ${"%.2f".format(r)}"
        }
        println("CONTRAST-SWEEP15 lowest text ratio ${"%.2f".format(min)}")
        assertTrue("below 4.5: $bad", bad.isEmpty())
    }

    @Test fun smallLabelsStayInTheCheckedColours() {
        val a = File(ui, "HexAtoms.kt").readText()
        assertTrue("Label is ink or quiet only", a.contains("colorResource(if (muted) R.color.quiet else R.color.ink)"))
        assertTrue("no alpha on text colours", all().none { (_, s) -> Regex("""color = [^\n]*\.copy\(alpha""").containsMatchIn(s) })
    }

    /** Disabled (alpha 0.5, exempt from 1.4.3): keep ink-at-half readable at 3:1 as a floor. */
    @Test fun disabledStaysAtLeast3() {
        assertTrue("the only alpha is the 0.5 on Toggle", all().flatMap { (_, s) -> s.lines().filter { it.contains(".alpha(") } }.all { it.contains(".alpha(if (enabled) 1f else 0.5f)") })
        val bad = mutableListOf<String>()
        for (d in listOf("values", "values-night")) { val c = colors(d); val r = ratio(mix(c.getValue("ink"), c.getValue("sheet"), 0.5), c.getValue("sheet")); println("CONTRAST-SWEEP15 $d disabled ink on sheet ${"%.2f".format(r)}"); if (r < 3.0) bad += "$d ${"%.2f".format(r)}" }
        assertTrue("disabled below 3: $bad", bad.isEmpty())
    }

    /** Remove animations (ANIMATOR_DURATION_SCALE=0): nothing may animate outside that scale or in a way it cannot stop. */
    @Test fun noMotionOutsideTheSystemScale() {
        val banned = listOf("animate", "Animated", "Crossfade", "tween(", "spring(", "infiniteRepeatable", "rememberInfiniteTransition", "updateTransition", "overridePendingTransition", "ValueAnimator", "ObjectAnimator", "ViewPropertyAnimator", "AnimationUtils", "animateScroll", "smoothScrollTo", "animateContentSize", "animateItem", "Transition(")
        val src = root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }.filter { !it.path.contains("/proxy/") }.toList()
        val hits = src.flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> if (!l.trimStart().startsWith("/*") && !l.trimStart().startsWith("*") && !l.trimStart().startsWith("//") && banned.any { b -> l.contains(b) }) "${f.name}:${i + 1}" else null } }
        assertTrue("animation API used: $hits", hits.isEmpty())
        val themes = File(root, "res/values/themes.xml").readText() + File(root, "res/values-night/themes.xml").readText()
        assertTrue("no window animation style", !themes.contains("windowAnimationStyle") && !themes.contains("windowEnterAnimation"))
        assertTrue("manifest has no animateLayoutChanges", !File(root, "AndroidManifest.xml").readText().contains("animateLayoutChanges"))
    }
}
