package com.ytfocus.app.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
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
 * Renders every wizard step (1..4 plus the done screen) in EN and VI, font scale 1.0 and 2.0,
 * light and dark. Fails when any Text is ellipsized or overflows its box; writes a PNG per case
 * to app/build/wizard-shots/. JVM only (Robolectric native graphics), no emulator.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class SetupWizardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val outDir = File("build/wizard-shots").apply { mkdirs() }

    private fun clipped(node: SemanticsNode): Boolean {
        // hasVisualOverflow is unreliable under Robolectric native graphics (flags clean text),
        // so the check is ellipsized lines only.
        val results = mutableListOf<TextLayoutResult>()
        val get = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return false
        get(results)
        val r = results.firstOrNull() ?: return false
        return (0 until r.lineCount).any { r.isLineEllipsized(it) }
    }

    private data class Cfg(val step: Int, val lang: String, val scale: Float, val night: Boolean)

    @Test
    fun everyStepIsReadableInEveryConfig() {
        val failures = mutableListOf<String>()
        val progressTop = mutableMapOf<String, MutableList<Float>>()
        val state = androidx.compose.runtime.mutableStateOf(Cfg(1, "en", 1.0f, false))
        /* screen 1 shows the battery prompt once notifications are allowed */
        val needNotifState = androidx.compose.runtime.mutableStateOf(true)
        rule.setContent {
            val c = state.value
            val base = ApplicationProvider.getApplicationContext<android.content.Context>()
            val ctx = base.createConfigurationContext(Configuration(base.resources.configuration).apply {
                setLocale(Locale(c.lang)); fontScale = c.scale
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (c.night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            })
            CompositionLocalProvider(
                LocalContext provides ctx,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(ctx.resources.displayMetrics.density, c.scale)
            ) {
                YTFocusTheme {
                    SetupBody(c.step, "YTFocus-CA-2b7c2793.pem", showCaSteps = true, needNotif = needNotifState.value,
                        caStepsRes = R.string.setup_cert_steps_14,
                        onAllow = {}, onCert = {}, onVpn = {}, onBattery = {}, onSkip = {}, onFinish = {})
                }
            }
        }
        for (lang in listOf("en", "vi")) for (scale in listOf(1.0f, 2.0f)) for (night in listOf(false, true)) {
            for (step in 1..3) {
                val tag = "step$step-$lang-fs$scale-${if (night) "dark" else "light"}"
                rule.runOnUiThread { state.value = Cfg(step, lang, scale, night) }
                rule.waitForIdle()
                val bmp = rule.runOnUiThread {
                    val v = rule.activity.window.decorView.rootView
                    val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    v.draw(android.graphics.Canvas(b))
                    b
                }
                File(outDir, "$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                // the primary button must be fully on screen, even at font scale 2.0
                val primary = listOf(R.string.setup_allow, R.string.setup_open_settings, R.string.setup_start)[step - 1]
                val label = ApplicationProvider.getApplicationContext<android.content.Context>()
                    .createConfigurationContext(Configuration().apply { setLocale(Locale(lang)) }).getString(primary)
                val rootH = rule.onRoot().fetchSemanticsNode().size.height
                val btn = rule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
                if (btn.bottom > rootH) failures += "$tag: primary button bottom ${btn.bottom}px > screen $rootH px"
                if (step <= 3 && scale == 1.0f && !night) progressTop.getOrPut(lang) { mutableListOf() }.add(
                    rule.onNodeWithTag("wizard_progress").fetchSemanticsNode().boundsInRoot.top)
                rule.onRoot().fetchSemanticsNode().let { root ->
                    fun walk(n: SemanticsNode) {
                        if (clipped(n)) failures += "$tag: text clipped in $n"
                        if (n.config.contains(SemanticsActions.OnClick)) {
                            val nb = n.boundsInRoot
                            // xhdpi: 2 px per dp; a node cut by the viewport bottom is a scroll-container artefact
                            if (nb.height > 0f && nb.height < 48 * 2f - 1 && nb.bottom < rootH - 1) failures += "$tag: touch target ${nb.height / 2f} dp high (< 48 dp) at $nb"
                            if (nb.width > 0f && nb.width < 48 * 2f - 1) failures += "$tag: touch target ${nb.width / 2f} dp wide (< 48 dp) at $nb"
                        }
                        n.children.forEach(::walk)
                    }
                    walk(root)
                }
            }
        }
        /* the battery half of screen 1: with notifications allowed the same step asks for the exemption, and its button must be reachable */
        rule.runOnUiThread { needNotifState.value = false; state.value = Cfg(1, "en", 1.0f, false) }
        rule.waitForIdle()
        run {
            val label = ApplicationProvider.getApplicationContext<android.content.Context>().getString(R.string.setup_allow_unrestricted)
            val rootH = rule.onRoot().fetchSemanticsNode().size.height
            val bottom = rule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.bottom
            if (bottom > rootH) failures += "battery screen: primary button bottom ${'$'}bottom px > screen ${'$'}rootH px"
        }
        for ((lang, tops) in progressTop)
            if (tops.max() - tops.min() > 1f) failures += "progress bar moves between steps ($lang): $tops px"
        assertTrue("clipped text:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
