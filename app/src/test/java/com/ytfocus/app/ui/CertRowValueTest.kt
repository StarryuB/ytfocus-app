package com.ytfocus.app.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * Pin: the Home certificate row shows a readable value, not a glyph, in all three states and at
 * font scale 1.0 and 2.0. The value must not be ellipsized: it may wrap to two lines at 2.0.
 * Writes build/cert-row/cert-<state>-fs<scale>.png for every case.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class CertRowValueTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = File("build/cert-row").apply { mkdirs() }
    private val px = 2f

    private class Case(val scale: Float, val installed: Boolean?, val strRes: Int, val name: String)

    private val cases = listOf(
        Case(1.0f, null, R.string.cert_state_checking, "checking"),
        Case(1.0f, true, R.string.cert_state_ok, "installed"),
        Case(1.0f, false, R.string.cert_state_attention, "attention"),
        Case(2.0f, null, R.string.cert_state_checking, "checking"),
        Case(2.0f, true, R.string.cert_state_ok, "installed"),
        Case(2.0f, false, R.string.cert_state_attention, "attention"),
    )

    private fun all(n: SemanticsNode, sink: MutableList<SemanticsNode>) {
        sink += n
        n.children.forEach { all(it, sink) }
    }

    @Test
    fun certRowValueIsReadableInEveryState() {
        val idx = androidx.compose.runtime.mutableStateOf(0)
        lateinit var measurer: androidx.compose.ui.text.TextMeasurer
        val base = ApplicationProvider.getApplicationContext<Context>()
        fun ctxFor(c: Case) = base.createConfigurationContext(Configuration(base.resources.configuration).apply {
            setLocale(Locale("vi"))
            fontScale = c.scale
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
        })
        rule.setContent {
            val c = cases[idx.value]
            val ctx = ctxFor(c)
            measurer = rememberTextMeasurer()
            key(idx.value) {
                CompositionLocalProvider(
                    androidx.activity.compose.LocalActivityResultRegistryOwner provides rule.activity,
                    LocalContext provides ctx,
                    androidx.compose.ui.platform.LocalDensity provides Density(ctx.resources.displayMetrics.density, c.scale)
                ) {
                    YTFocusTheme {
                        HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {},
                            caInstalledOverride = c.installed, caDaysOverride = if (c.installed == true) 3000 else null)
                    }
                }
            }
        }
        val failures = mutableListOf<String>()
        val table = StringBuilder()
        for ((i, c) in cases.withIndex()) {
            rule.runOnUiThread { idx.value = i }
            rule.waitForIdle()
            val bmp = rule.runOnUiThread {
                val v = rule.activity.window.decorView.rootView
                val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(b))
                b
            }
            File(out, "cert-${c.name}-fs${c.scale}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

            /* certificate missing: the attention card is now the one place that says it (the standing Certificate row is
               hidden while the card shows it, 14/12/2026), so the attention note is the text to find in that case */
            val want = ctxFor(c).getString(if (c.installed == false) R.string.attn_cert_missing else c.strRes)
            val tag = "${c.name}-fs${c.scale}"
            val merged = mutableListOf<SemanticsNode>()
            all(rule.onRoot().fetchSemanticsNode(), merged)
            val row = merged.firstOrNull { n ->
                n.config.contains(SemanticsActions.OnClick) &&
                    n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains("Chứng chỉ") } == true
            }
            val unmerged = mutableListOf<SemanticsNode>()
            all(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode(), unmerged)
            val valueNode = unmerged.firstOrNull { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == want } == true
            }
            val rowH = row?.let { (it.size.height / px).toInt() }
            if (valueNode == null) {
                failures += "$tag: khong co node gia tri hien chuoi \"$want\" (gia tri dang la ky hieu, khong doc duoc)"
                table.append("$tag: KHONG THAY GIA TRI \"$want\"; rowH=$rowH\n")
                continue
            }
            val w = valueNode.size.width / px
            val lines = measurer.measure(want, TextStyle(fontSize = 15.sp), constraints = Constraints(maxWidth = (w * px).toInt().coerceAtLeast(1))).lineCount
            table.append("$tag: \"$want\" node=${w.toInt()}dp rowH=$rowH can=$lines dong\n")
            if (lines > 2) failures += "$tag: gia tri \"$want\" can $lines dong trong ${w.toInt()}dp (> 2 -> bi cat)"
            /* A row is 52 dp at fs 1.0 (HexTokens.RowMinDp) and the attention row carries a second line, which takes
               it to 55; the cap is the row token's own maximum, 56 dp (HexTokens.ToggleMinDp), so any further growth
               of a row by a value's words is red. */
            if (c.scale == 1.0f && rowH != null && rowH > 56) failures += "$tag: hang cao $rowH dp o fs 1.0 (> 56)"
            if (c.scale == 1.0f && rowH != null) table.append("$tag: rowH=$rowH dp (truoc khi sua: 48/48/49)\n")
        }
        File(out, "cert-row.txt").writeText(table.toString())
        assertTrue("cert row:\n" + table + "\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
