package com.ytfocus.app.data

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.L10n
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/**
 * The file path end to end, on a real Context: a picked document is read with its size cap, a good one
 * is applied (settings and language), and every damaged one leaves the install exactly as it was. The
 * file is a plain file:// Uri, which is what the document picker hands back for a local file.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsBackupImportTest {
    @get:Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val app: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var dir: File

    @org.junit.Before fun up() { dir = Files.createTempDirectory("ytf-picked").toFile() }
    @org.junit.After fun down() { dir.deleteRecursively() }

    private fun file(text: String): Uri {
        val f = File(dir, "backup.json"); f.writeText(text, Charsets.UTF_8)
        return Uri.fromFile(f)
    }

    private fun v1(toggles: Map<String, Boolean> = mapOf("hideShorts" to false), keywords: String = "skibidi"): String {
        val t = JSONObject(); for ((k, v) in toggles) t.put(k, v)
        return JSONObject().put("schema", 1).put("toggles", t).put("keywords", keywords).toString()
    }

    /** Every toggle this build has: what a real export carries. A schema-3 file below half of them is refused. */
    private fun allToggles(): Map<String, Boolean> =
        com.ytfocus.app.inject.Config.TOGGLE_FIELDS.associateWith { com.ytfocus.app.inject.Config.valueOf(com.ytfocus.app.inject.Config(), it) }

    private fun v3(language: String?, toggles: Map<String, Boolean> = allToggles(), keywords: String = "alpha"): String {
        val t = JSONObject(); for ((k, v) in toggles) t.put(k, v)
        val inner = JSONObject().put("toggles", t).put("keywords", keywords).put("topics", org.json.JSONArray())
        if (language != null) inner.put("language", language)
        return JSONObject().put("app", "ytfocus").put("kind", "settings").put("schema", 3).put("settings", inner).toString()
    }

    private fun config() = runBlocking { Settings.configFlow(app).first() }

    @Test fun aGoodFileIsApplied() = runBlocking {
        val out = SettingsBackupIo.import(app, file(v1()))
        assertTrue("expected an import, got $out", out is BackupOutcome.Imported)
        assertEquals("the version it came from is reported", 1, (out as BackupOutcome.Imported).fromSchema)
        assertFalse(config().hideShorts)
        assertEquals(listOf("skibidi"), runBlocking { Settings.rawKeywordsFlow(app).first() })
    }

    @Test fun theLanguageInTheFileIsApplied() = runBlocking {
        assertEquals("en", L10n.current(app))
        val out = SettingsBackupIo.import(app, file(v3("vi")))
        assertTrue(out is BackupOutcome.Imported)
        assertEquals("vi", L10n.current(app))
        assertEquals("vi", (out as BackupOutcome.Imported).language)
    }

    @Test fun aFileWithoutALanguageLeavesTheCurrentOne() = runBlocking {
        L10n.set(app, "vi")
        SettingsBackupIo.import(app, file(v1()))
        assertEquals("a schema-1 file must not switch the app back to English", "vi", L10n.current(app))
    }

    @Test fun aDamagedFileChangesNothing() = runBlocking {
        SettingsBackupIo.import(app, file(v3(null)))
        val before = config()
        for (bad in listOf("{not json", "{\"schema\":1,\"toggles\":{\"hideShorts\":\"no\"}}", "[]", "")) {
            val out = SettingsBackupIo.import(app, file(bad))
            assertTrue("$bad must be refused, got $out", out is BackupOutcome.Failed)
            assertEquals("a refused file must not change a setting", before, config())
        }
    }

    @Test fun aFileFromANewerBuildChangesNothing() = runBlocking {
        SettingsBackupIo.import(app, file(v3(null)))
        val before = config()
        val out = SettingsBackupIo.import(app, file(v3(null).replace("\"schema\":3", "\"schema\":9")))
        assertEquals(BackupProblem.FutureSchema, (out as BackupOutcome.Failed).problem)
        assertEquals(before, config())
    }

    @Test fun aFileOverTheCapIsRefusedWithoutBeingRead() = runBlocking {
        val out = SettingsBackupIo.import(app, file("{\"schema\":1,\"pad\":\"" + "x".repeat(SettingsBackup.MAX_BYTES) + "\"}"))
        assertEquals(BackupProblem.TooLarge, (out as BackupOutcome.Failed).problem)
    }

    @Test fun aMissingFileIsAReadFailureNotACrash() = runBlocking {
        val gone = Uri.fromFile(File(dir, "never-written.json"))
        assertEquals(BackupProblem.Damaged, (SettingsBackupIo.import(app, gone) as BackupOutcome.Failed).problem)
    }

    @Test fun theExportTextCarriesWhatTheAppStores() = runBlocking {
        Settings.setToggle(app, "hideShorts", false)
        Settings.setKeywords(app, "alpha\n=beta")
        Settings.setWantOn(app, false)
        val text = SettingsBackupIo.exportText(app)!!
        val doc = JSONObject(text)
        assertEquals("ytfocus", doc.getString("app"))
        val inner = doc.getJSONObject("settings")
        assertFalse(inner.getJSONObject("toggles").getBoolean("hideShorts"))
        assertEquals("alpha\n=beta", inner.getString("keywords"))
        assertFalse(inner.getBoolean("wantOn"))
        assertEquals("en", inner.getString("language"))
        assertTrue("the version this build writes", inner.has("topics"))
    }

    @Test fun aResetLeavesDefaultsAndTheEnglishUI() = runBlocking {
        Settings.setToggle(app, "hideShorts", false)
        L10n.set(app, "vi")
        val out = SettingsBackupIo.reset(app)
        assertTrue(out is BackupOutcome.Reset)
        assertEquals(com.ytfocus.app.inject.Config(), config())
        assertEquals("the screen resets the language too (BackupCard calls pick)", "vi", L10n.current(app))
    }

    @Test fun aFileMissingThreeTogglesIsImportedAndTheOutcomeNamesThem() = runBlocking {
        val drop = com.ytfocus.app.inject.Config.TOGGLE_FIELDS.take(3).toSet()
        val out = SettingsBackupIo.import(app, file(v3(null, toggles = allToggles().filterKeys { it !in drop })))
        assertTrue("expected an import, got $out", out is BackupOutcome.Imported)
        assertEquals("the screen is told which ones went back to defaults", drop.sorted(),
            (out as BackupOutcome.Imported).missingToggles.sorted())
    }

    @Test fun aFileMissingMostOfItsTogglesIsRefusedAndTheInstallIsUntouched() = runBlocking {
        val keep = com.ytfocus.app.inject.Config.TOGGLE_FIELDS.take(9).toSet()
        val before = config()
        val out = SettingsBackupIo.import(app, file(v3(null, toggles = allToggles().filterKeys { it in keep })))
        assertEquals("a hand-cut file is refused whole", BackupOutcome.Failed(BackupProblem.Damaged), out)
        assertEquals("nothing was written", before, config())
    }
}
