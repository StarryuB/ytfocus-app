package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dialogs and overlays across a rotation or process death (docs/DIALOG_STATE_AUDIT.md).
 * NOT COMPILED, NOT RUN (gradle is paused); the node check is tools/dialog-state-audit.js.
 */
class DialogStateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val topics = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")
    private val settings = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/SettingsScreen.kt")
    private val cert = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/CertScreen.kt")
    private val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")

    @Test fun topicUndoSurvivesARotationOnItsOriginalClock() {
        assertTrue(topics.contains("varundobyremember{mutableStateOf(TopicUndo.peek(System.currentTimeMillis(),undoWindow))}"))
        assertTrue(topics.contains("delay(maxOf(0L,undoWindow-(System.currentTimeMillis()-u.at)))"))
        assertTrue(topics.contains("funpeek(now:Long,window:Long=WINDOW_MS):DeletedTopic?=last?.takeIf{now-it.at<window}"))
    }

    @Test fun deleteAndUndoCannotRunTwiceAfterARecreate() {
        assertTrue(topics.contains("scope.launch(kotlinx.coroutines.NonCancellable){valat=Settings.removeTopicById(ctx,tid);if(at>=0)TopicUndo.push(gone,at,System.currentTimeMillis());back()}"))
        assertTrue(topics.contains("scope.launch(kotlinx.coroutines.NonCancellable){Settings.insertTopic(ctx,u.index,u.topic);TopicUndo.clear();undo=null;refocus=u.index}"))
    }

    @Test fun resetUndoKeepsItsWindowAcrossARecreate() {
        assertTrue(settings.contains("varundoOpenbyrememberSaveable{mutableStateOf(false)}"))
        assertTrue(settings.contains("varundoEndbyrememberSaveable{mutableStateOf(0L)}"))
        assertTrue(settings.contains("action={if(!undoOpen)scope.launch(Dispatchers.IO){"))
    }

    @Test fun typedTextAndCertLinesAreKept() {
        assertTrue(topics.contains("vartfvbyrememberSaveable(stateSaver=BoundedTextFieldValueSaver)"))
        assertTrue(home.contains("vartfvbyrememberSaveable(stateSaver=BoundedTextFieldValueSaver)"))
        assertTrue(cert.contains("varfailedbyrememberSaveable") && cert.contains("varexportFailedbyrememberSaveable"))
    }

    @Test fun thereIsNoDialogToRestore() {
        for (s in listOf(topics, settings, cert, home)) {
            assertFalse(s.contains("AlertDialog")); assertFalse(s.contains("Snackbar")); assertFalse(s.contains("Toast.makeText"))
        }
    }
}
