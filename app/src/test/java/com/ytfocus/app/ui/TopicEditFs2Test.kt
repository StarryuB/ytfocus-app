package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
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

/** Topic editor and a populated Topics list, Vietnamese, font scale 1.0 and 2.0. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class TopicEditFs2Test {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = File("build/screens-shots").apply { mkdirs() }
    private var index = 0

    private val harness = ScreenHarness(rule) { c ->
        if (c.name == "topic-editor") TopicEditPage(index = index, back = {}) else TopicsPage(back = {}, edit = {})
    }

    /**
     * The page has drawn the stored topic. Both pages draw a held frame first, and the store answers on Dispatchers.IO, which Compose
     * idling does not track: the harness's quiet window can end on that held frame, and the case then walks and draws the page while
     * the frame that carries the topic replaces it. On 0d0c297 this test was red in one CI run and green in another on the same sha.
     * The editor's signal is its text boxes (the held frame has none), the list's is the row named after the topic.
     */
    private fun awaitLoaded(caseName: String, topicName: String) = rule.waitUntil(com.ytfocus.app.Slow.ms(5_000)) {
        if (caseName == "topic-editor") rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        else rule.onAllNodes(hasText(topicName, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun topicEditorAndPopulatedListAtLargeFont() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val topicName = "Chủ đề có tên khá dài để thử xuống dòng"
        index = runBlocking {
            Settings.addTopic(app, Topic(topicName).copy(
                keywords = (1..12).map { "từ khóa $it" }, channels = (1..4).map { "kênh $it" }))
        }
        harness.start()
        val failures = mutableListOf<String>()
        for (name in listOf("topic-editor", "topic-list")) for (scale in listOf(1.0f, 2.0f)) for (night in listOf(false, true)) {
            val c = Case(name, "vi", scale, night)
            harness.show(c)
            awaitLoaded(name, topicName)
            harness.shot(outDir, c)
            val all = mutableListOf<SemanticsNode>()
            fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
            val rootH = rule.onRoot().fetchSemanticsNode().size.height
            walk(rule.onRoot().fetchSemanticsNode())
            for (n in all) {
                if (harness.clipped(n)) failures += "${c.tag}: text clipped in $n"
                /* a node cut by the viewport bottom (the editor is taller than the window) is a scroll-container artefact: same rule as ScreensFs2GapsTest and SetupWizardTest */
                if (n.config.contains(SemanticsActions.OnClick) && n.boundsInRoot.height > 0f && n.boundsInRoot.height < 95f && n.boundsInRoot.bottom < rootH - 1)
                    failures += "${c.tag}: touch target ${n.boundsInRoot.height / 2f} dp high (< 48 dp): ${n.boundsInRoot} text=${n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.map { it.text }} edit=${n.config.contains(androidx.compose.ui.semantics.SemanticsActions.SetText)}"
            }
        }
        assertTrue("layout problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
