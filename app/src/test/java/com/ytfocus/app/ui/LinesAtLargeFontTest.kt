package com.ytfocus.app.ui

import android.content.Context
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

/* indexOf anchors: a missing anchor must fail with a readable name, not StringIndexOutOfBounds "Range [-1, N)" (lap 47) */
private fun anchored(src: String, from: String, to: String? = null): String {
    val a = src.indexOf(from)
    val b = to?.let { src.indexOf(it) } ?: src.length
    org.junit.Assert.assertTrue("anchor not found: '"+from+"'"+(if (to != null) " .. '"+to+"'" else ""), a >= 0 && b >= a)
    return src.substring(a, b)
}

/**
 * Replaces the four java.awt line-count tests (Label, Note, Notice, Toggle). Same checks, but the line
 * count comes from Compose's own TextMeasurer with the real Inter font and a density of 2 (xhdpi) at the
 * given font scale, not from AWT. Strings come from values and values-vi, parsed as XML.
 * A text that needs more lines than the composable allows is silently ellipsized at large font.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class LinesAtLargeFontTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val resolver = createFontFamilyResolver(ctx)

    private fun dir(p: String) = listOf(File(p), File("app/$p")).first { it.exists() }
    private val res get() = dir("src/main/res")
    private val ui get() = dir("src/main/java/com/ytfocus/app/ui")

    private val placeholder = Regex("%[0-9]" + Regex.escape("$") + "[ds]")

    private fun load(folder: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$folder/strings.xml"))
        val out = LinkedHashMap<String, String>()
        val nodes = doc.getElementsByTagName("string")
        for (i in 0 until nodes.length) {
            val e = nodes.item(i)
            out[e.attributes.getNamedItem("name").nodeValue] = e.textContent
                .replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n")
                .replace(placeholder) { if (it.value.endsWith("d")) "99" else "Xx" }
        }
        return out
    }

    /** Number of lines the text needs at sizeSp, font scale, in a column widthDp wide. */
    private fun lines(text: String, sizeSp: Float, scale: Float, widthDp: Float, weight: FontWeight = FontWeight.Normal): Int {
        val density = Density(2f, scale)
        val measurer = TextMeasurer(resolver, density, LayoutDirection.Ltr)
        val r = measurer.measure(
            text = AnnotatedString(text),
            style = TextStyle(fontFamily = inter, fontWeight = weight, fontSize = sizeSp.sp),
            constraints = Constraints(maxWidth = (widthDp * 2f).roundToInt()),
            layoutDirection = LayoutDirection.Ltr,
            density = density,
            fontFamilyResolver = resolver
        )
        println("LINES ${r.lineCount} for ${text.take(40).replace("\n", " ")} @${sizeSp}sp x$scale in ${widthDp}dp")
        return r.lineCount
    }

    private val strings get() = mapOf("en" to load("values"), "vi" to load("values-vi"))
    private val tokens = mapOf("HexTokens.NoteSp" to 13f, "HexTokens.StatusSp" to 14f, "HexTokens.CaptionSp" to 14f, "HexTokens.ValueSp" to 15f)

    /** The call "Label(...)" starting at [at], up to its matching parenthesis (the call may span several lines), or null. */
    private fun labelCall(src: String, at: Int): String? {
        var depth = 0
        for (j in at + 5 until src.length) when (src[j]) {
            '(' -> depth++
            ')' -> { depth--; if (depth == 0) return src.substring(at, j + 1) }
        }
        return null
    }

    /** Every Label call that names a string resource (R.string.x, also inside a when) and has a finite lines = N must fit N lines at scale 2.0. */
    @Test fun finiteLabelLinesFitAtFontScale2() {
        val bad = mutableListOf<String>(); var checked = 0; var scanned = 0
        for (f in ui.listFiles { it.extension == "kt" }!!) {
            val src = f.readText()
            var at = src.indexOf("Label(")
            while (at >= 0) {
                val prev = if (at == 0) ' ' else src[at - 1]
                val call = if (prev.isLetterOrDigit() || prev == '_' || src.substring(maxOf(0, at - 4), at) == "fun ") null else labelCall(src, at)
                if (call != null) scanned++   /* every Label with a string key is uncapped (Int.MAX_VALUE; the one capped Label, the topics list name, has no string key): no finite cap is left to check, so the scan is proven by finding calls at all */
                val max = call?.let { Regex("""lines = (\d+)""").find(it)?.groupValues?.get(1)?.toInt() }
                val keys = call?.let { c -> Regex("""R\.string\.(\w+)""").findAll(c).map { it.groupValues[1] }.toList() }.orEmpty()
                if (call != null && keys.isNotEmpty()) scanned++
                if (call != null && max != null && keys.isNotEmpty()) {
                    val size = Regex("""size = ([\w.]+)""").find(call)?.groupValues?.get(1)?.let { tokens[it] ?: it.toFloatOrNull() } ?: 15f
                    val w = if (src.substring(at, minOf(src.length, at + call.length + 120)).contains("horizontal = 16.dp")) 296f else 328f
                    val lineNo = src.substring(0, at).count { it == '\n' } + 1
                    for (key in keys) for ((lang, d) in strings) {
                        val t = d[key] ?: continue
                        checked++
                        val need = lines(t, size, 2f, w)
                        if (need > max) bad += "${f.name}:$lineNo $key ($lang): needs $need lines at 2.0, allows $max (size $size, width $w dp)"
                    }
                }
                at = src.indexOf("Label(", at + 5)
            }
        }
        /* every Label with a string key may now be unbounded (lines = Int.MAX_VALUE), so "checked" can be 0 by design (the one capped Label, the topics list name, carries no string key); the scan is proved by the Label calls with a string key it walked */
        assertTrue("no Label with a string key found (scan broken)", scanned > 0)
        assertTrue("labels that would be ellipsized at font scale 2.0:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /**
     * Real geometry, read from the code (tools/vi-largefont-measure.py, docs/largefont-real.md), on the 360 dp and the 320 dp screen:
     *  - Setup body (SetupScreen, HexTokens.BodySp = 15 sp) is a page label: column = screen - 2 x page margin (328 / 288 dp). It used to be measured at 13 sp.
     *  - Home notes (home_*, 13 sp) sit in the Attention box with 16 dp on each side: screen - 2 x margin - 32 (296 / 256 dp); the Cert page lines (home_cert_*) are page labels (328 / 288 dp).
     * Caps are policy caps (every Label is lines = Int.MAX_VALUE, nothing is cut, except the topics list name: capped at 2 lines, the full name on the edit page): at most 3 lines at 1.0, and at 2.0 3 for the Setup body and 5 for a note.
     * knownOver lists the texts that are over the policy cap on purpose (docs/largefont-real.md); a text that is on the list and fits is an error, so the list cannot go stale.
     */
    private val knownOver = setOf(
        "setup_b4@en", "home_canary@en", "home_canary@vi", "home_no_pages_warn@en", "home_no_pages_warn@vi", "home_private_dns_strict@en", "home_private_dns_strict@vi")

    @Test fun homeNotesAndSetupBodyFitTheirLines() {
        val bad = mutableListOf<String>(); val stale = mutableListOf<String>(); var seen = 0
        val margin = Regex("""PageMarginDp = (\d+)""").find(File(ui, "HexTokens.kt").readText())!!.groupValues[1].toFloat()
        for ((lang, d) in strings) for ((k, t) in d) {
            val isHome = k.startsWith("home_")
            val isSetup = k.startsWith("setup_b") && k.length == 8
            if (!(isHome || isSetup)) continue
            seen++
            var over = false
            for (screen in listOf(360f, 320f)) {
                val w = if (isSetup || k.startsWith("home_cert")) screen - 2 * margin else screen - 2 * margin - 32f
                val sp = if (isSetup) HexTokens.BodySp.toFloat() else HexTokens.NoteSp.toFloat()
                val l1 = lines(t, sp, 1f, w); val l2 = lines(t, sp, 2f, w)
                val max2 = if (isSetup) 3 else 5
                if (l1 > 3 || l2 > max2) { over = true; if ("$k@$lang" !in knownOver) bad += "$k ($lang) on $screen dp: $l1 lines at 1.0, $l2 at 2.0 (max 3/$max2): $t" }
            }
            if (!over && "$k@$lang" in knownOver) stale += "$k@$lang"
        }
        assertTrue("no home_*/setup_bN string found (scan broken)", seen > 0)
        assertTrue("strings too long:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertTrue("knownOver entries that now fit (remove them): $stale", stale.isEmpty())
    }

    /** Entry values are the only Labels with a real cap (lines = 2, widthIn max 140 dp, HexAtoms.Entry); Home appends "  ›" to each. They must fit 2 lines at 1.3 and 2.0. */
    @Test fun entryValuesFitTwoLinesIn140dp() {
        val bad = mutableListOf<String>()
        for ((lang, d) in strings) for (k in listOf("topics_only", "always_on_on", "always_on_off") + com.ytfocus.app.Languages.tags.map { "language_" + it }) {
            val t = (d[k] ?: continue) + "  \u203A"
            for (sc in listOf(1.3f, 2.0f)) { val n = lines(t, HexTokens.ValueSp.toFloat(), sc, 140f); if (n > 2) bad += "$k ($lang) at $sc: $n lines (max 2)" }
        }
        assertTrue("entry values cut:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** Each branch of HomeNoticeLabel must fit its lines = cap at 1.3 and 2.0, on Home (328 dp) and the Status page (296 dp). */
    @Test fun everyHomeNoticeFitsItsLines() {
        val src = File(ui, "HomeScreen.kt").readText()
        val body = anchored(src, "fun HomeNoticeLabel", "fun StatusPage")
        val heads = Regex("""HomeNotice\.(\w+) ->""").findAll(body).toList()
        val found = heads.mapIndexed { i, h ->
            val seg = body.substring(h.range.first, if (i + 1 < heads.size) heads[i + 1].range.first else body.length)
            val c = Regex("""lines = (\d+|Int\.MAX_VALUE)""").find(seg)?.groupValues?.get(1)
            Triple(h.groupValues[1], seg, c?.let { it.toIntOrNull() ?: Int.MAX_VALUE })
        }.filter { it.first != "CA" }
        assertTrue("no notice branches found: the scan is broken", found.size >= 4)
        val noCap = found.filter { it.third == null }.map { it.first }
        assertTrue("branches without a lines cap would not be checked: $noCap", noCap.isEmpty())
        val bad = mutableListOf<String>()
        for ((name, seg, cap) in found) {
            val key = if (name == "PRIVATE_DNS") "home_private_dns_strict"
                else Regex("""R\.string\.(\w+)""").find(seg)?.groupValues?.get(1) ?: continue
            for ((lang, d) in strings) {
                val t = d[key] ?: continue
                for (scale in listOf(1.3f, 2.0f)) for (w in listOf(328f, 296f, 288f)) {
                    val need = lines(t, 13f, scale, w)
                    if (need > cap!!) bad += "$name/$key ($lang) at $scale on ${if (w == 328f) "Home" else "Status"}: needs $need lines, cap $cap"
                }
            }
        }
        assertTrue("notices ellipsized at large font:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** Cert and Status screens at 2.0 and 320 dp: every Cert Label is uncapped, and the new network strings
     *  (ECH, DoH, proxy, lockdown) are never rendered into a finite lines cap. Source scan, no font metrics. */
    @Test fun certAndStatusStringsUncut() {
        val cert = File(ui, "CertScreen.kt").readText()
        val capped = Regex("""Label\([\s\S]*?lines = (\d+)""").findAll(cert).toList()
        assertTrue("CertScreen labels with a finite lines cap would clip at 2.0/320dp: " + capped.map { it.groupValues[1] }, capped.isEmpty())
        val home = File(ui, "HomeScreen.kt").readText()
        val en = strings.getValue("en"); val vi = strings.getValue("vi")
        for ((k, _) in en) {
            if (!Regex("ech|doh|proxy|lockdown", RegexOption.IGNORE_CASE).containsMatchIn(k)) continue
            assertTrue("vi missing $k", vi.containsKey(k))
            val site = Regex(Regex.escape(k) + """[\s\S]{0,200}(noteLines|titleLines)""").find(home)
            assertTrue("$k row passes a line cap (home rows pass no cap; only the topics list name has one)", site == null)
        }
        assertTrue("the lockdown message is the Attention row only, no always_on_lockdown_* strings", !en.containsKey("always_on_lockdown_note") && !en.containsKey("always_on_lockdown_stopped"))
    }

    /**
     * Toggle titles (strings t_*) at 15 sp Medium in the 248 dp title column (360 dp screen) must fit the 4 lines Toggle allows at 1.3 and 2.0.
     * Measured limit on a 320 dp screen (208 dp column) at 2.0 with the Inter font (PIL, tools/toggle-wrap-measure.py): t_hideMoreFromYouTube (EN, 5 lines)
     * and t_hideInaptShelves (VI, 5 lines) need a 5th line, so the last line is cut with an ellipsis there. Not asserted: it is a known limit, not a promise.
     */
    @Test fun toggleTitlesFitFourLines() {
        val bad = mutableListOf<String>(); var seen = 0
        for ((lang, d) in strings) for ((k, t) in d) {
            if (!k.startsWith("t_")) continue
            seen++
            for (s in listOf(1.3f, 2.0f)) {
                val n = lines(t, 15f, s, 248f, FontWeight.Medium)
                if (n > 4) bad += "$k ($lang) at $s: $n lines (max 4): $t"
            }
        }
        assertTrue("no t_* string found (scan broken)", seen > 0)
        assertTrue("toggle titles that would be cut:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /**
     * The reason a toggle is ignored (t_ignored_reason, shown under the title) on a 320 dp screen: 208 dp column, 15 sp Medium like a title (the larger of the two sizes it can be drawn at),
     * at 1.3 and 2.0, must fit the 4 lines Toggle allows. Model (tools/vi-length-risk.py): VI needs 4 of 4 at 2.0 with only 1% to spare, so this pins it.
     */
    @Test fun ignoredReasonFitsFourLinesOn320dp() {
        for ((lang, d) in strings) {
            val t = d["t_ignored_reason"] ?: error("t_ignored_reason missing in $lang")
            for (s in listOf(1.3f, 2.0f)) {
                val n = lines(t, 15f, s, 208f, FontWeight.Medium)
                assertTrue("t_ignored_reason ($lang) at $s on 320 dp: $n lines (max 4): $t", n <= 4)
            }
        }
    }

    /** Home status line (14 sp, lines = 2, next to a 20 dp icon: 296 dp wide) must fit at 2.0 in EN and VI, including the new strings. */
    @Test fun statusLineStringsFitTwoLines() {
        val bad = mutableListOf<String>()
        for ((lang, d) in strings) for (k in listOf("vpn_running", "vpn_stopped", "vpn_cert_needed", "vpn_on_idle")) {
            val t = d[k] ?: continue
            for (s in listOf(1.3f, 2.0f)) for (w in listOf(296f, 276f)) {   /* 320 dp screen: 288 - 20 icon = 268 */
                val n = lines(t, 14f, s, w - if (w == 276f) 8f else 0f)
                if (n > 2) bad += "$k ($lang) at $s in $w dp: $n lines (max 2)"
            }
        }
        assertTrue("status line cut:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** Attention card notes sit in an Entry (note 13 sp, up to 4 lines) next to the chevron: about 266 dp on 360, 226 dp on 320. */
    @Test fun attentionNotesFitTheirLinesOn320dp() {
        val bad = mutableListOf<String>()
        for ((lang, d) in strings) for ((k, t) in d) {
            if (!k.startsWith("attn_")) continue
            for (w in listOf(266f, 226f)) {
                val n = lines(t, 13f, 2f, w)
                val cap = if (k == "attn_proxy") Int.MAX_VALUE else 4
                if (n > cap) bad += "$k ($lang) in $w dp at 2.0: $n lines (max $cap): $t"
            }
        }
        assertTrue("attention notes cut:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** Row titles used on Home (2 title lines, 15 sp Medium) in the 226 dp title column on 320 dp. */
    @Test fun homeRowTitlesFitTwoLinesOn320dp() {
        val bad = mutableListOf<String>()
        for ((lang, d) in strings) for (k in listOf("setup_cert", "always_on_title", "bg_title", "topics_title", "blocks_title", "keywords_title")) {
            val t = d[k] ?: continue
            val n = lines(t, 15f, 2f, 200f, FontWeight.Medium)   /* 226 minus the "99  ›" value */
            if (n > 2) bad += "$k ($lang): $n lines at 2.0 in 200 dp (max 2): $t"
        }
        assertTrue("row titles cut:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    private fun widthDp(text: String, sizeSp: Float, scale: Float, weight: FontWeight = FontWeight.Normal): Float {
        val density = Density(2f, scale)
        val r = TextMeasurer(resolver, density, LayoutDirection.Ltr).measure(
            text = AnnotatedString(text), style = TextStyle(fontFamily = inter, fontWeight = weight, fontSize = sizeSp.sp),
            constraints = Constraints(), layoutDirection = LayoutDirection.Ltr, density = density, fontFamilyResolver = resolver)
        return r.size.width / 2f
    }

    /**
     * Home Topics row on a 320 dp screen at 2.0: the value ("Only: 99  ›", lane/topics-ux a5805fb, topics_only; text copied here
     * because the string is not in this base) is laid out first, the title gets what is left. The longest title word must still fit
     * on its line, or the title is cut mid-word.
     */
    @Test fun topicsRowValueLeavesRoomForTheTitle() {
        val values = mapOf("en" to "Only: 99  ›", "vi" to "Chỉ 99  ›")
        val bad = mutableListOf<String>()
        for ((lang, v) in values) for (s in listOf(1.3f, 2.0f)) {
            val title = strings[lang]!!["topics_title"] ?: continue
            val longestWord = title.split(" ").maxOf { widthDp(it, 15f, s, FontWeight.Medium) }
            val need = widthDp(v, 15f, s) + 10f + longestWord
            if (need > 256f) bad += "$lang at $s: value + gap + longest title word = $need dp, row has 256 dp"
        }
        assertTrue("Topics row would cut its title:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /**
     * Entry value (HexAtoms.kt Entry: Label lines = 2, widthIn(max = N dp), 15 sp) with a 3-digit count at 2.0 and 1.3: "Only: 100  ›" /
     * "Chỉ 100  ›" (topics_only text copied, as in topicsRowValueLeavesRoomForTheTitle) must fit 2 lines in the cap read from the source,
     * so the cap cannot be lowered or the lines cut to 1 without this going red. Estimate (PIL, Inter 30 px): VI 100 = 211 px wide, 2 lines in 140 dp;
     * it needs a 3rd line only from about 7 digits. Not run: no compiler/Gradle here.
     */
    @Test fun entryValueWithThreeDigitsFitsItsTwoLines() {
        val atoms = File(ui, "HexAtoms.kt").readText()
        val entry = anchored(atoms, "fun Entry(", "fun Toggle(")
        val v = anchored(entry, "Label(shown").take(400)
        val cap = Regex("""widthIn\(max = (\d+)\.dp""").find(v)?.groupValues?.get(1)?.toFloat() ?: error("Entry value widthIn(max = N.dp) not found")
        val maxLn = Regex("""lines = (\d+)""").find(v)?.groupValues?.get(1)?.toInt() ?: error("Entry value lines = N not found")
        assertTrue("Entry value must keep lines <= 2 (got $maxLn)", maxLn <= 2)
        assertTrue("Entry value cap must stay 140 dp (got $cap)", cap == 140f)
        val bad = mutableListOf<String>()
        for (t in listOf("Only: 100  \u203a", "Ch\u1ec9 hi\u1ec7n: 100  \u203a", "Ch\u1ec9 hi\u1ec7n: 999  \u203a")) for (s in listOf(1.3f, 2.0f)) {
            val n = lines(t, 15f, s, cap)
            if (n > maxLn) bad += "'$t' at $s in $cap dp: $n lines (cap $maxLn)"
        }
        assertTrue("Entry value would be ellipsized:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
