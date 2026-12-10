package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import com.ytfocus.app.inject.Topics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Language switch audit (docs/LANGUAGE_SWITCH_AUDIT.md). The runnable check is
 * tools/settings-language-switch.js; this test pins the same facts.
 * NOT COMPILED, NOT RUN (gradle is paused).
 */
class LanguageSwitchTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val main = SrcPin.flatOf("src/main/java/com/ytfocus/app/MainActivity.kt")
    private val topics = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/Topics.kt")
    private val topicsUi = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")

    @Test fun thePickWritesAndRecreates() {
        assertTrue(main.contains("L10n.set(this,lang)"))
        assertTrue(main.contains("recreate()"))
        assertTrue(main.contains("super.attachBaseContext(L10n.wrap(newBase))"))
    }

    @Test fun aStoredNameWinsOverTheCurrentDefault() {
        // baked at creation: an EN "New topic" still reads "New topic" after switching to VI, and back
        assertEquals("New topic", Topics.displayName("New topic", "Chủ đề mới"))
        assertEquals("Chủ đề mới", Topics.displayName("Chủ đề mới", "New topic"))
        assertEquals("Chủ đề mới", Topics.displayName("   ", "Chủ đề mới"))
    }

    @Test fun theDefaultNameIsBakedAtCreation() {
        assertTrue(topicsUi.contains("Settings.addTopic(ctx,Topic(newName))"))
        assertTrue(topics.contains("fundisplayName(name:String,default:String):String=KeywordText.cleanName(name).ifEmpty{default}"))
    }

    @Test fun theUntouchedDropAcceptsBothDefaults() {
        // fixed: either language's default counts as untouched (see UntouchedDropBilingualTest)
        assertTrue(topics.contains("t.name==defaultName||t.name==altDefault"))
    }

    @Test fun presetsRenderInTheCurrentLanguage() {
        assertTrue(topicsUi.contains("\"code\"tostringResource(R.string.preset_code)"))
        assertTrue(topicsUi.contains("Settings.addPreset(ctx,name,p)"))
    }
}
