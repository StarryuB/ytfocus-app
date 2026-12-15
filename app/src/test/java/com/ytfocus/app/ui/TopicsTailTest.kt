package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import com.ytfocus.app.inject.Topic
import com.ytfocus.app.inject.Topics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Error paths of the Topics store and screens (docs/TOPICS_TAIL_AUDIT.md).
 * NOT COMPILED, NOT RUN (gradle is paused); the node check is tools/topics-tail-audit.js.
 */
class TopicsTailTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val ui = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")
    private val store = SrcPin.flatOf("src/main/java/com/ytfocus/app/data/Settings.kt")

    @Test fun undoAtTheCapRestoresNothing() {
        val full = Topics.toJson(List(Topics.MAX_TOPICS) { Topic("T$it", id = "t$it") })
        assertEquals(Topics.MAX_TOPICS, Topics.fromJson(Topics.insertAt(full, 0, Topic("G", id = "gone"))).size)
    }

    @Test fun addAndRemoveAnswerOnlyAfterTheWrite() {
        assertTrue(store.contains("at=count}n=at}"))
        assertTrue(store.contains("if(found>=0)it[TOPICS]=Topics.removeById(cur,id)}at=found}"))
    }

    @Test fun deleteAndUndoAreNotCutByARotation() {
        assertTrue(ui.contains("scope.launch(kotlinx.coroutines.NonCancellable){valat=Settings.removeTopicById(ctx,tid);if(at>=0)TopicUndo.push(gone,at,System.currentTimeMillis());back()}"))
        assertTrue(ui.contains("scope.launch(kotlinx.coroutines.NonCancellable){Settings.insertTopic(ctx,u.index,u.topic);TopicUndo.clear();undo=null;refocus=u.index}"))
    }

    @Test fun noUndoRowWhileTheListIsFull() {
        assertTrue(ui.contains("if(undo?.let{Topics.canRestore(topics,it.topic)}==true)undo?.let{u->"))   /* canRestore = not full AND the preset was not added again: stricter than the old size check */
    }
}
