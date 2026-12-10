package com.ytfocus.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import android.content.res.Configuration
import java.io.File
import java.util.Locale

/** What one rendered case looks like. */
data class Case(val name: String, val lang: String, val scale: Float, val night: Boolean) {
    val tag get() = "$name-$lang-fs$scale-${if (night) "dark" else "light"}"
}

/**
 * Shared by the screen tests. The rule must be createAndroidComposeRule<ComponentActivity>():
 * setContent runs ONCE (a second call throws), later cases change [current] and the composition
 * re-renders. The activity's real LocalActivityResultRegistryOwner is passed through because
 * LocalContext is replaced by a locale/font-scale/night configuration context, and
 * rememberLauncherForActivityResult (HomeScreen, SetupScreen) needs the owner.
 */
class ScreenHarness(private val rule: AndroidComposeTestRule<*, ComponentActivity>, private val content: @Composable (Case) -> Unit) {
    var current by mutableStateOf(Case("init", "vi", 1.0f, false))

    @Suppress("LocalContextConfigurationRead") // test harness: builds its own locale/font-scale/night configuration
    fun start() {
        rule.setContent {
            val c = current
            val base = LocalContext.current
            val cfg = Configuration(base.resources.configuration).apply {
                setLocale(Locale(c.lang)); fontScale = c.scale
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (c.night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            val owner = object : ActivityResultRegistryOwner {
                override val activityResultRegistry: ActivityResultRegistry = rule.activity.activityResultRegistry
            }
            CompositionLocalProvider(
                LocalContext provides base.createConfigurationContext(cfg),
                LocalActivityResultRegistryOwner provides owner
            ) { YTFocusTheme { content(c) } }
        }
    }

    /* Setup draws nothing until its first system read (SetupReads, on Dispatchers.IO, which Compose idling does not track): wait for it, else the semantics tree is empty */
    fun show(c: Case) {
        current = c; rule.waitForIdle()
        if (c.name == "setup") { rule.waitUntil(5_000) { SetupReads.last != null }; rule.waitForIdle() }
        settle()
    }
    private fun nodes(n: SemanticsNode): Int = 1 + n.children.sumOf { nodes(it) }
    /* Every page reads its data from the store on Dispatchers.IO, which Compose idling does not track: right after show() the tree can hold only the frame. Wait until the node count has not
       changed for 150 ms of real time (5 s at most, scaled by Slow), so a test never reads a half-loaded page. */
    private fun settle() {
        var last = -1; var since = System.nanoTime()
        val end = System.currentTimeMillis() + com.ytfocus.app.Slow.ms(5_000)
        rule.waitUntil(com.ytfocus.app.Slow.ms(6_000)) {
            val n = nodes(rule.onNode(androidx.compose.ui.test.isRoot(), useUnmergedTree = false).fetchSemanticsNode())
            if (n != last) { last = n; since = System.nanoTime() }
            (System.nanoTime() - since) / 1_000_000 >= 150 || System.currentTimeMillis() > end
        }
    }

    /** decorView.draw instead of captureToImage: the latter times out under Robolectric. */
    fun shot(outDir: File, c: Case) {
        val v: View = rule.activity.window.decorView
        val w = v.width.coerceAtLeast(1); val h = v.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(outDir, "${c.tag}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun clipped(node: SemanticsNode): Boolean {
        val results = mutableListOf<TextLayoutResult>()
        val get = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return false
        get(results)
        val r = results.firstOrNull() ?: return false
        // off-screen lazy items have an empty rect; hasVisualOverflow is true for every single-line Text under
        // Robolectric (244/244 nodes, none ellipsized), so only a real ellipsis or an exceeded maxLines counts
        if (node.boundsInRoot.width <= 0f || node.boundsInRoot.height <= 0f) return false
        return (0 until r.lineCount).any { r.isLineEllipsized(it) } || r.lineCount > r.layoutInput.maxLines
    }
}
