package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.data.BackupOutcome
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pin: a restore that put some settings back at their defaults says so, with the count, on the page itself.
 * A restore that carries fewer toggles than the file had is the one way an import loses a setting without
 * failing, so the line must never be a plain "Settings loaded" for that case.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class BackupNoteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun aPartialRestoreSaysHowManySettingsWentBackToDefaults() {
        val out = BackupOutcome.Imported(3, 29, 2, 100, null,
            missingToggles = listOf("hideHome", "hideShorts", "hideChannels"), topicsCutFrom = 150)
        val note = backupNote(app, out)
        assertTrue("the count of defaults is on the line: $note", note.contains(app.getString(R.string.backup_imported_missing, 3)))
        assertTrue("the topic cut is on the same line: $note", note.contains(app.getString(R.string.backup_imported_topics_cut, 100, 150)))
        compose.setContent { BackupNote(note) }
        compose.onNodeWithText(note).assertIsDisplayed()
    }

    @Test fun aCompleteRestoreCarriesNoWarning() {
        val note = backupNote(app, BackupOutcome.Imported(3, 29, 2, 1, null))
        assertEquals(app.getString(R.string.backup_imported), note)
    }

    @Test fun anOlderFileStillSaysWhichVersionItCameFrom() {
        val note = backupNote(app, BackupOutcome.Imported(1, 29, 2, 0, null, missingToggles = List(28) { "f$it" }))
        assertTrue("the version is named: $note", note.contains(app.getString(R.string.backup_imported_old, 1)))
        assertTrue("and the warning follows it: $note", note.contains(app.getString(R.string.backup_imported_missing, 28)))
    }

    @Test fun theVietnameseLineCarriesTheSameCount() {
        val vi = File("src/main/res/values-vi/strings.xml").readText()
        val line = Regex("""name="backup_imported_missing">([^<]*)<""").find(vi)?.groupValues?.get(1) ?: ""
        assertTrue("the VI line has a count placeholder: $line", line.contains("%1\$d"))
        assertTrue("the VI line says the settings are back at defaults: $line", line.contains("mặc định"))
    }
}
