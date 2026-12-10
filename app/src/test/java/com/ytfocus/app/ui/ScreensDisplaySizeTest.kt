package com.ytfocus.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Font scale 2.0 together with a large "display size" (density x1.3 and x1.5: the 360 dp window becomes 277 and 240 dp wide),
 * for Home, Status, Topics and every Setup step with every certificate-steps text and the VPN denied / failed notes.
 * Fails on: ellipsized text, a touch target under 48 dp (a node cut by the viewport bottom is skipped), a clickable wider than
 * the screen, two text boxes that overlap. The topics list's 2-line ellipsis cap on a typed topic name is the designed
 * exception (the full name stays on the topic edit page).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class ScreensDisplaySizeTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val certSteps: List<Int> = R.string::class.java.fields.filter { it.name.startsWith("setup_cert_steps") }.map { it.getInt(null) }
    private fun setup(step: Int, caRes: Int, showCa: Boolean = true, denied: Boolean = false, count: Int = 0, failed: Boolean = false): @Composable () -> Unit = {
        SetupBody(step, "YTFocus-CA-2b7c2793.pem", showCaSteps = showCa, caStepsRes = caRes,
            onAllow = {}, onCert = {}, onVpn = {}, onBattery = {}, onSkip = {}, onFinish = {},
            vpnDenied = denied, vpnDeniedCount = count, vpnFailed = failed)
    }
    private val screens: List<Pair<String, @Composable () -> Unit>> by lazy {
        val l = mutableListOf<Pair<String, @Composable () -> Unit>>(
            "home" to { HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {}) },
            "status" to { StatusPage(back = {}) },
            "topics" to { TopicsPage(back = {}, edit = {}) },
        )
        for (r in certSteps) for (step in 1..5) l += "setup$step-steps$r" to setup(step, r)
        val r0 = certSteps.first()
        l += "setup2-nocasteps" to setup(2, r0, showCa = false)
        l += "setup3-denied" to setup(3, r0, denied = true)
        l += "setup3-denied2" to setup(3, r0, denied = true, count = 2)
        l += "setup3-failed" to setup(3, r0, failed = true)
        l += "setup3-denied2-failed" to setup(3, r0, denied = true, count = 2, failed = true)
        l
    }

    private data class SC(val idx: Int, val dm: Float, val lang: String)
    /* returns the layout when any line is ellipsized; the caller decides whether the clip is the designed topics-name cap */
    private fun clipped(node: SemanticsNode): TextLayoutResult? {
        val results = mutableListOf<TextLayoutResult>()
        val get = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return null
        get(results)
        val r = results.firstOrNull() ?: return null
        return if ((0 until r.lineCount).any { r.isLineEllipsized(it) }) r else null
    }
    private fun inter(a: Rect, b: Rect): Float {
        val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return if (w > 0f && h > 0f) w * h else 0f
    }

    @Test
    fun largeDisplaySizeAndLargeFont() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val topics = listOf(
            Topic("Lap trinh", show = true, keywords = listOf("kotlin", "rust"), channels = listOf("@fireship")),
            Topic("A very long topic name that keeps going so it has to wrap instead of being cut off at the edge", keywords = listOf("one")),
            Topic("Games", enabled = false, keywords = listOf("minecraft")))
        runBlocking { topics.forEach { Settings.addTopic(base, it) } }
        val topicNames = topics.map { it.name }
        val failures = mutableListOf<String>()
        val state = androidx.compose.runtime.mutableStateOf(SC(0, 1.3f, "en"))
        rule.setContent {
            val c = state.value
            val ctx = base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(Locale(c.lang)); fontScale = 2.0f })
            CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides rule.activity,
                LocalContext provides ctx,
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(ctx.resources.displayMetrics.density * c.dm, 2.0f)
            ) { YTFocusTheme { screens[c.idx].second() } }
        }
        val px = base.resources.displayMetrics.density
        for ((i, scr) in screens.withIndex()) for (lang in listOf("en", "vi")) for (dm in listOf(1.3f, 1.5f)) {
            val tag = "${scr.first}-$lang-fs2.0-dm$dm"
            rule.runOnUiThread { state.value = SC(i, dm, lang) }
            rule.waitForIdle()
            val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
            val w = root.size.width; val rootH = root.size.height
            val per = px * dm
            val texts = mutableListOf<Pair<String, Rect>>()
            fun walk(n: SemanticsNode) {
                val cl = clipped(n)
                if (cl != null) {
                    val full = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""
                    /* the topics list caps a typed topic name at 2 lines with an ellipsis (the full name stays on the edit page): that clip is designed, any other is a bug */
                    if (!(scr.first.startsWith("topics") && cl.lineCount <= 2 && full in topicNames)) failures += "$tag: text clipped: '${full.take(40)}' at ${n.boundsInRoot}"
                }
                n.config.getOrNull(SemanticsProperties.Text)?.let { t ->
                    if (n.boundsInRoot.width > 0f && n.boundsInRoot.height > 0f) texts += t.joinToString("") { it.text }.take(24) to n.boundsInRoot
                }
                if (n.config.contains(SemanticsActions.OnClick)) {
                    val b = n.boundsInRoot
                    if (b.height > 0f && b.height < 48 * per - 1 && b.bottom < rootH - 1 && b.width > 0f) failures += "$tag: touch target ${b.height / per} dp high (< 48 dp) at $b"
                    if (b.right > w + 1) failures += "$tag: clickable wider than screen: right ${b.right} > $w"
                }
                n.children.forEach { walk(it) }
            }
            walk(root)
            for (x in texts.indices) for (y in x + 1 until texts.size) {
                val a = texts[x]; val b = texts[y]
                if (inter(a.second, b.second) > 16f) failures += "$tag: text overlap '${a.first}' and '${b.first}'"
            }
        }
        assertTrue("layout problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
