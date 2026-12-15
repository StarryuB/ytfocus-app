package com.ytfocus.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The stored "the user wants the filter on" answer that MainActivity reads on start and the Stop button writes.
 * Nothing named [SettingsStore.wantOn] before, so coverage-map listed data/Settings.kt:wantOn as untested.
 * Two rules the code states and this pins: a fresh install has no answer (null, and setup finishing counts as on),
 * and a read that fails is "off" — a damaged file must not start the filter behind the user's back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WantOnStoreTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()

    @Test fun freshInstallHasNoAnswerThenBothAnswersStick() = runBlocking {
        assertEquals("a fresh install must read as never chosen", null, Settings.wantOn(app))
        Settings.setWantOn(app, false)
        assertEquals("Stop must be remembered", false, Settings.wantOn(app))
        Settings.setWantOn(app, true)
        assertEquals("turning it back on must be remembered", true, Settings.wantOn(app))
        /* the null case is what makes AutoStart start the filter after setup: the stored false is the only "keep it off" */
        assertFalse(com.ytfocus.app.vpn.AutoStart.shouldStart(wantOn = Settings.wantOn(app), running = false, setupDone = true).not())
    }

    @Test fun aDamagedStoreReadsAsOff() = runBlocking {
        /* DataStore refuses to parse a file that is not its protobuf: every read throws, and wantOn must answer false
           (not null: null would let AutoStart start the filter on the next open) */
        val broken = File(app.filesDir, "broken-datastore").apply { mkdirs() }
        File(broken, "store.preferences_pb").writeBytes(byteArrayOf(0x7f, 0x00, 0x13, 0x37))
        val ds = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob())) { File(broken, "store.preferences_pb") }
        assertEquals("a store that cannot be read must read as off", false, SettingsStore.wantOn(ds))
        assertFalse("off means no start", com.ytfocus.app.vpn.AutoStart.shouldStart(wantOn = SettingsStore.wantOn(ds), running = false, setupDone = true))
    }
}
