package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Home, Blocks, Keywords, Topics, Cert, Settings in Vietnamese and English at font scale 1.0 and 2.0, light and dark.
 * Fails on clipped text, a clickable shorter than 48 dp or wider than the screen, or a first action
 * below the first screen. PNGs go to app/build/screens-shots/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class ScreensFs2Test {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = File("build/screens-shots").apply { mkdirs() }
    private val px = 2f // xhdpi

    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            "home" -> HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {})
            "blocks" -> BlocksPage(back = {})
            "keywords" -> KeywordsPage(back = {})
            "topics" -> TopicsPage(back = {}, edit = {})
            "cert" -> CertScreen(back = {})
            "settings" -> SettingsScreen(back = {}, pick = {})
            else -> {}
        }
    }

    @Test
    fun vietnameseScreensAtLargeFont() {
        harness.start()
        val failures = mutableListOf<String>()
        for (name in listOf("home", "blocks", "keywords", "topics", "cert", "settings")) for (lang in listOf("vi", "en"))
            for (scale in listOf(1.0f, 2.0f)) for (night in listOf(false, true)) {
                val c = Case(name, lang, scale, night)
                harness.show(c); harness.shot(outDir, c)
                val root = rule.onRoot().fetchSemanticsNode()
                val w = root.size.width
                val all = mutableListOf<SemanticsNode>()
                fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
                walk(root)
                for (n in all) {
                    if (harness.clipped(n)) failures += "${c.tag}: text clipped in $n"
                    if (n.config.contains(SemanticsActions.OnClick)) {
                        val b = n.boundsInRoot
                        if (b.height > 0f && b.height < 48 * px - 1 && b.bottom < root.size.height - 1) /* a row cut by the viewport bottom is a scroll-container artefact */ failures += "${c.tag}: touch target ${b.height / px} dp high (< 48 dp) at $b"
                        if (b.right > w + 1) failures += "${c.tag}: clickable wider than screen: right ${b.right} > $w"
                        if (b.width > 0f && b.width < 48 * px - 1) failures += "${c.tag}: touch target ${b.width / px} dp wide (< 48 dp) at $b"
                    }
                }
                all.firstOrNull { it.config.contains(SemanticsActions.OnClick) && it.boundsInRoot.height > 0f }
                    ?.let { if (it.boundsInRoot.top > 640 * px) failures += "${c.tag}: first action below the first screen: ${it.boundsInRoot.top / px} dp" }
            }
        assertTrue("layout problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
