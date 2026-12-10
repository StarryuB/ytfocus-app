package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.inject.JsonFilter
import com.ytfocus.app.inject.Topic
import com.ytfocus.app.inject.Topics
import com.ytfocus.app.proxy.IsolatedFilterState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

/**
 * lane/red8 (read at lane/rc-1.39-r12-premerge). Static audit of the path YtVpnService ~line 103 runs for the whole life of the service:
 *   CoroutineScope(Default + SupervisorJob()).launch { Settings.configFlow(ctx).collect { FilterConfig.update(it) } }
 * No try/catch, no CoroutineExceptionHandler. An exception that leaves the flow is uncaught on a Default thread = the app process dies.
 * What can leave it, by reading: (1) SettingsStore.safe() catches IOException ONLY and rethrows everything else coming out of DataStore (IllegalStateException
 * "multiple DataStores", SecurityException, RuntimeException from the platform). (2) The map block: KeywordText.lines, Topics.fromJson (parse catches Throwable),
 * Topics.compile, Config.with/valueOf: I found NO input-dependent throw (all typed reads use `as?`, parse catches Throwable, caps exist). FilterConfig.update cannot throw.
 * Existing coverage: SettingsFuzzTest (wrong types, 20 MB keywords, 10k topics, bad JSON, damaged files). Not duplicated here except the end-to-end guard (test 4).
 * Predictions (reading only; NOT compiled, NOT run, no SHA): 1 RED, 2 RED, 3 RED, 4 PASS, 5 RED (size, my bound). SYNTHETIC data.
 * Limit: tests 2 and 3 REPLICATE the service's launch line; the real line is in YtVpnService (Android). A real test needs a seam, e.g.
 * `internal fun followConfig(scope, flow)` called by the service; then point test 3 at it.
 */
class ConfigFlowSurvivesRedTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* test-reliability4: ProcessStateRulePinTest */
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val isolated = IsolatedFilterState()
    private val scopes = mutableListOf<CoroutineScope>()
    private lateinit var dir: File
    @Before fun up() { dir = Files.createTempDirectory("ytf-red8").toFile() }
    @After fun down() { scopes.forEach { it.cancel() }; dir.deleteRecursively() }

    /** A DataStore whose data flow behaves as [body] says. Writes are not used by these tests. */
    private fun fake(body: suspend kotlinx.coroutines.flow.FlowCollector<Preferences>.() -> Unit) = object : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow(body)
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw UnsupportedOperationException()
    }
    private val nonIo: List<() -> Throwable> = listOf(
        { IllegalStateException("There are multiple DataStores active for the same file") },
        { SecurityException("denied") },
        { RuntimeException("platform") },
        { UnsupportedOperationException("x") },
        { NullPointerException("x") }
    )

    // 1 [RED] configFlow lets a non-IO exception out of the flow. Expected property: it reads as defaults (like IOException does) and the collector keeps its last good Config.
    @Test fun configFlowDoesNotRethrowANonIoExceptionFromTheStore() = runBlocking {
        val bad = mutableListOf<String>()
        for (mk in nonIo) {
            val ex = mk()
            try { SettingsStore.configFlow(fake { throw ex }).first() } catch (t: Throwable) { bad += t::class.java.simpleName }
        }
        assertTrue("configFlow rethrew: $bad (safe() catches IOException only)", bad.isEmpty())
    }

    // 2 [RED] replica of the service line: good value, then the store throws. No uncaught exception may reach the thread, and FilterConfig keeps the good value.
    @Test fun theCollectorOfTheServiceNeverDiesOnAStoreFailure() = runBlocking {
        val uncaught = CopyOnWriteArrayList<Throwable>()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught += e }
        try {
            val good = androidx.datastore.preferences.core.preferencesOf(SettingsStore.KEYWORDS to "good")
            val ds = fake { emit(good); throw IllegalStateException("store failed after the first read") }
            val sc = CoroutineScope(Dispatchers.Default + SupervisorJob()).also { scopes += it }
            FilterConfig.update(Config(keywords = listOf("sentinel")))
            SettingsStore.followConfig(sc, SettingsStore.configFlowStrict(ds))   // the service calls the same seam
            com.ytfocus.app.Eventually.waitUntil(5_000) { FilterConfig.current.keywords == listOf("good") }
            delay(300)   /* the failure comes right after the good value: give it time to surface */
            assertTrue("uncaught on a Default thread (= process crash on Android): $uncaught", uncaught.isEmpty())
            assertEquals("the store failed after a good value: FilterConfig keeps it (no quiet fall back to defaults)", listOf("good"), FilterConfig.current.keywords)
        } finally { Thread.setDefaultUncaughtExceptionHandler(old) }
    }

    // 3 [RED] after the failure the service must still follow later edits (a dead collector = settings frozen until restart, silently).
    @Test fun followingContinuesAfterOneFailure() = runBlocking {
        val real = SettingsStore.open(File(dir, "ytfocus_prefs.preferences_pb"), CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })
        var calls = 0
        val flaky = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { if (calls++ == 0) throw IllegalStateException("first collection fails"); real.data.collect { emit(it) } }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = real.updateData(transform)
        }
        val old = Thread.getDefaultUncaughtExceptionHandler(); Thread.setDefaultUncaughtExceptionHandler { _, _ -> }
        try {
            val sc = CoroutineScope(Dispatchers.Default + SupervisorJob()).also { scopes += it }
            SettingsStore.followConfig(sc, SettingsStore.configFlowStrict(flaky))
            delay(500)
            SettingsStore.setKeywords(real, "after-failure")
            com.ytfocus.app.Eventually.waitUntil(5_000) { FilterConfig.current.keywords == listOf("after-failure") }
            assertEquals("a later edit reaches FilterConfig (needs a retry, or catch + defaults + keep collecting)", listOf("after-failure"), FilterConfig.current.keywords)
        } finally { Thread.setDefaultUncaughtExceptionHandler(old) }
    }

    // 4 [guard, PASS] hostile text through the real chain: store -> configFlow -> update -> toJson -> JsonFilter. Nothing throws.
    @Test fun hostileKeywordsNeverThrowAnywhereInTheChain() = runBlocking {
        val ds = SettingsStore.open(File(dir, "ytfocus_prefs.preferences_pb"), CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })
        val lone = "\uD800 \uDC00 a\uD83D b\uDE00"                       // lone surrogates
        val regexy = listOf("(((((((", "[a-", "*", "\\", "(?<n>", "a{99999}", ".*", "\\p{", "$^", "|", "+?")
        val markers = listOf("=", "^", "!", "=!", "!=x", "= !", "^!", "==", "=^")
        val big = "x".repeat(10_000)
        val lines = regexy + markers + listOf(lone, big, "=$big", "\u0000", "a\u0301".repeat(50_000), "\u202E\u200Bfoo", " ")
        SettingsStore.setKeywords(ds, lines.joinToString("\n"))
        SettingsStore.addTopic(ds, Topic("", keywords = emptyList(), channels = emptyList()))                    // empty topic
        SettingsStore.addTopic(ds, Topic(lone, show = true, keywords = lines, channels = lines))
        SettingsStore.addTopic(ds, Topic(big, show = false, keywords = listOf(big, lone), channels = listOf(big)))
        val cfg = SettingsStore.configFlow(ds).first()
        FilterConfig.update(cfg)
        assertNotNull(FilterConfig.current.toJson())
        val sample = """{"contents":[{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"hello world"}]},"ownerText":{"runs":[{"text":"Chan"}]}}}]}"""
        JsonFilter.resetEmptyStreak(); JsonFilter.process(sample); JsonFilter.process(sample, exemptShow = true)
        assertTrue("every line stayed within MAX_LINE_CHARS code points", cfg.keywords.all { it.codePointCount(0, it.length) <= 200 })
    }

    // 5 [RED by arithmetic, bound is MY PROPOSAL "ĐX" 1 MiB] worst case stored topics compile to 4 lists x 20000 lines x 200 chars and go into EVERY page.
    @Test fun injectedConfigStaysSmallEvenForWorstCaseTopics() {
        val line = "y".repeat(200)
        val kws = List(Topic_LINES) { "$it$line".take(200) }
        val topics = List(100) { Topic("t$it", show = it % 2 == 0, keywords = kws, channels = kws) }
        val parsed = Topics.fromJson(Topics.toJson(topics))
        val json = Topics.compile(Config(), parsed).toJson()
        assertTrue("injected config is ${json.length} chars on every page (bound 1 MiB + 16 KiB for the toggles)", json.length <= 1024 * 1024 + 16 * 1024)
    }
    private val Topic_LINES = 2000
}
