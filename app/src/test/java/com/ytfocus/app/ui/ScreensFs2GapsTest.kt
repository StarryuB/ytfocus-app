package com.ytfocus.app.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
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
import java.io.File
import java.util.Locale

/**
 * Gaps left by ScreensFs2Test (Vietnamese only, empty Topics store, no Topic editor): English for the
 * six base screens, Topics with eight topics (one with a very long name, one disabled), the Topic
 * editor with keyword warnings showing, and the Keywords page, at font scale 1.0 and 2.0, light and
 * dark, EN and VI. Fails on: ellipsized text, a touch target under 48 dp, a clickable wider than the
 * screen, or two text boxes that overlap. The topics list's 2-line ellipsis cap on a typed topic name is the designed
 * exception (the full name stays on the topic edit page). Shots go to app/build/screens-gaps-shots/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class ScreensFs2GapsTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val outDir = File("build/screens-gaps-shots").apply { mkdirs() }

    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "home" to { HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {}) },
        "blocks" to { BlocksPage(back = {}) },
        "keywords" to { KeywordsPage(back = {}) },
        "topics-many" to { TopicsPage(back = {}, edit = {}) },
        "topic-edit" to { TopicEditPage(index = 0, back = {}) },
        "topic-edit-long" to { TopicEditPage(index = 1, back = {}) },
        "cert" to { CertScreen(back = {}) },
        "settings" to { SettingsScreen(back = {}, pick = {}) },
    )

    /* returns the layout when any line is ellipsized; the caller decides whether the clip is the designed topics-name cap */
    private fun clipped(node: SemanticsNode): TextLayoutResult? {
        val results = mutableListOf<TextLayoutResult>()
        val get = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return null
        get(results)
        val r = results.firstOrNull() ?: return null
        return if ((0 until r.lineCount).any { r.isLineEllipsized(it) }) r else null
    }

    private data class SC(val idx: Int, val scale: Float, val night: Boolean, val lang: String)

    private fun inter(a: Rect, b: Rect): Float {
        val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return if (w > 0f && h > 0f) w * h else 0f
    }

    @Test
    fun uncoveredScreensAtLargeFontInBothLanguages() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val topics = mutableListOf(
            Topic("Lập trình", show = true, keywords = listOf("kotlin", "rust", "!!x", "a!b", "!only"), channels = listOf("@fireship")),
            Topic("A very long topic name that keeps going so it has to wrap instead of being cut off at the edge", keywords = listOf("one"), channels = listOf("@a")),
            Topic("Games", enabled = false, keywords = listOf("minecraft")))
        for (i in 4..8) topics += Topic("Topic $i", show = i % 2 == 0, keywords = List(i) { "k$it" }, channels = List(i) { "@c$it" })
        runBlocking { topics.forEach { Settings.addTopic(base, it) } }
        val topicNames = topics.map { it.name }
        val failures = mutableListOf<String>()
        val px = 2f
        val state = androidx.compose.runtime.mutableStateOf(SC(0, 1.0f, false, "en"))
        rule.setContent {
            val c = state.value
            val ctx = base.createConfigurationContext(Configuration(base.resources.configuration).apply {
                setLocale(Locale(c.lang)); fontScale = c.scale
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (c.night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            })
            CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides rule.activity,
                LocalContext provides ctx,
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(ctx.resources.displayMetrics.density, c.scale)
            ) { YTFocusTheme { screens[c.idx].second() } }
        }
        for ((i, scr) in screens.withIndex()) for (lang in listOf("en", "vi")) for (scale in listOf(1.0f, 2.0f)) for (night in listOf(false, true)) {
            if (lang == "vi" && scr.first in listOf("home", "blocks", "cert", "settings")) continue // covered by ScreensFs2Test
            val tag = "${scr.first}-$lang-fs$scale-${if (night) "dark" else "light"}"
            rule.runOnUiThread { state.value = SC(i, scale, night, lang) }
            rule.waitForIdle()
            val bmp = rule.runOnUiThread {
                val v = rule.activity.window.decorView.rootView
                val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(b)); b
            }
            File(outDir, "$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
            val w = root.size.width
            val rootH = root.size.height
            val texts = mutableListOf<Pair<String, Rect>>()
            fun walk(n: SemanticsNode, inScroll: Boolean) {
                val cl = clipped(n)
                if (cl != null) {
                    val full = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""
                    /* the topics list caps a typed topic name at 2 lines with an ellipsis (the full name stays on the edit page): that clip is designed, any other is a bug */
                    if (!(scr.first.startsWith("topics") && cl.lineCount <= 2 && full in topicNames)) failures += "$tag: text clipped: '${full.take(40)}' at ${n.boundsInRoot}"
                }
                val scrollHere = inScroll || n.config.contains(SemanticsProperties.VerticalScrollAxisRange)
                n.config.getOrNull(SemanticsProperties.Text)?.let { t ->
                    if (n.boundsInRoot.width > 0f && n.boundsInRoot.height > 0f) texts += t.joinToString("") { it.text }.take(24) to n.boundsInRoot
                }
                if (n.config.contains(SemanticsActions.OnClick)) {
                    val b = n.boundsInRoot
                    val bottomCut = scrollHere && b.bottom >= rootH - 1
                    if (!bottomCut && b.height < 48 * px - 1 && b.width > 0f) failures += "$tag: touch target ${b.height / px} dp high (< 48 dp) at $b"
                    if (b.right > w + 1) failures += "$tag: clickable wider than screen: right ${b.right} > $w"
                }
                n.children.forEach { walk(it, scrollHere) }
            }
            walk(root, false)
            for (x in texts.indices) for (y in x + 1 until texts.size) {
                val a = texts[x]; val b = texts[y]
                if (inter(a.second, b.second) > 16f) failures += "$tag: text overlap '${a.first}' and '${b.first}'"
            }
        }
        assertTrue("layout problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
