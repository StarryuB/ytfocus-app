package com.ytfocus.app.inject

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The untouched default-named topic drop accepts both languages' defaults
 * (docs/UNTOUCHED_DROP_BILINGUAL.md): a topic created under EN is still the untouched default
 * after the app runs in VI, and back. The runnable check is
 * tools/settings-untouched-drop-bilingual.js. NOT COMPILED, NOT RUN (gradle is paused).
 */
class UntouchedDropBilingualTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun anEnDefaultIsUntouchedUnderViAndBack() {
        val en = Topics.toJson(listOf(Topic("New topic")))
        assertEquals(0, Topics.fromJson(Topics.removeIfEmpty(en, 0, "Chủ đề mới", "New topic")).size)
        val vi = Topics.toJson(listOf(Topic("Chủ đề mới")))
        assertEquals(0, Topics.fromJson(Topics.removeIfEmpty(vi, 0, "New topic", "Chủ đề mới")).size)
    }

    @Test fun aTypedNameKeywordOrPresetIsNeverUntouched() {
        val mine = Topics.toJson(listOf(Topic("Mine")))
        assertEquals(1, Topics.fromJson(Topics.removeIfEmpty(mine, 0, "Chủ đề mới", "New topic")).size)
        val kw = Topics.toJson(listOf(Topic("New topic", keywords = listOf("x"))))
        assertEquals(1, Topics.fromJson(Topics.removeIfEmpty(kw, 0, "Chủ đề mới", "New topic")).size)
        val preset = Topics.toJson(listOf(Topic("New topic", preset = "games")))
        assertEquals(1, Topics.fromJson(Topics.removeIfEmpty(preset, 0, "Chủ đề mới", "New topic")).size)
    }

    @Test fun singleLanguageCallersKeepTheirMeaning() {
        // altDefault defaults to defaultName: the existing three-argument calls behave as before
        val j = Topics.toJson(listOf(Topic("New topic")))
        assertEquals(0, Topics.fromJson(Topics.removeIfEmpty(j, 0, "New topic")).size)
    }

    @Test fun theEditorPassesBothDefaults() {
        val ui = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")
        assertTrue(ui.contains("Settings.removeTopicIfEmptyById(ctx,tid,newName,altDefault)"))
        assertTrue(ui.contains("createConfigurationContext(cfg).getString(R.string.topic_new_name)"))
    }
}
