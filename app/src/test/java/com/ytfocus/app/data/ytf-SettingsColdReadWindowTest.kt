package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.proxy.IsolatedFilterState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Model of the service start when the saved settings arrive after the limit of the timed read in onCreate.
 * The timed read gives up (null), FilterConfig keeps its built-in defaults, and the live follower applies the stored Config when the same store answers.
 * The data flow here is shared like the real DataStore's: one read, every collector gets the value.
 * Expected on this commit: all tests PASS. They pin the behaviour (nothing here found a hole): defaults before the value, the value applied at once after it, the version moved.
 * Not run. Limit: the 2 s constant itself is pinned by OnCreateGuardTest; this model uses a shorter limit so it stays fast.
 */
class SettingsColdReadWindowTest {
    @get:Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val isolated = IsolatedFilterState()
    private val scopes = mutableListOf<CoroutineScope>()
    @After fun down() { scopes.forEach { it.cancel() } }

    private val stored = preferencesOf(SettingsStore.KEYWORDS to "foo", booleanPreferencesKey("hideComments") to false)

    private fun store(source: Flow<Preferences?>) = object : DataStore<Preferences> {
        override val data: Flow<Preferences> = source.filterNotNull()
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw UnsupportedOperationException()
    }

    private fun waitFor(ms: Long, ok: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (ok()) return true; Thread.sleep(10) }
        return ok()
    }

    /** What YtVpnService.onCreate does: a timed first() read, then the follower. [arriveMs]: when the store answers. */
    private fun startLikeTheService(limitMs: Long, arriveMs: Long): Boolean {
        val source = MutableStateFlow<Preferences?>(null)
        val ds = store(source)
        val sc = CoroutineScope(Dispatchers.Default + SupervisorJob()).also { scopes += it }
        sc.launch { delay(arriveMs); source.value = stored }
        val timed = runBlocking { withTimeoutOrNull(limitMs) { SettingsStore.configFlow(ds).first() }?.let { FilterConfig.update(it) } }
        SettingsStore.followConfig(sc, SettingsStore.configFlowStrict(ds))
        return timed != null
    }


    @Test fun defaultsAreTheDocumentedOnes() {
        val d = Config()
        val off = setOf("hideInaptShelves", "hideActionBar", "hideChannelBar", "hideDescription", "hideCommentAvatars", "redirectHomeToSubs", "filterComments", "showOnChannels", "whitelistOn")
        for (f in Config.TOGGLE_FIELDS) assertEquals(f, f !in off, Config.valueOf(d, f))
        assertTrue(d.keywords.isEmpty() && d.hideChannels.isEmpty() && d.showKeywords.isEmpty() && d.showChannels.isEmpty())
    }

    @Test fun theWindowIsNeverAPassThroughForTheStructuralHides() {
        assertTrue("defaults still run the JSON filter (shorts, mixes, playlists)", Config().needsJsonFilter())
    }

    @Test fun beforeTheValueArrivesTheDefaultsApplyAndTheValueThenReplacesThemAtOnce() {
        val v0 = FilterConfig.version
        val timedRead = startLikeTheService(limitMs = 150, arriveMs = 700)
        assertFalse("the timed read must have given up in this model", timedRead)
        assertEquals("defaults while the store has not answered", Config(), FilterConfig.current)
        assertTrue("the stored value reaches FilterConfig", waitFor(4_000) { FilterConfig.current.keywords.contains("foo") })
        assertFalse("a toggle the user turned off is off again", FilterConfig.current.hideComments)
        assertTrue("the payload cache key moved, so the next page is rebuilt", FilterConfig.version > v0)
    }

    @Test fun aValueThatArrivesInTimeNeedsNoFollowerStep() {
        val timedRead = startLikeTheService(limitMs = 2_000, arriveMs = 50)
        assertTrue(timedRead)
        assertTrue(FilterConfig.current.keywords.contains("foo"))
        assertFalse(FilterConfig.current.hideComments)
    }
}
