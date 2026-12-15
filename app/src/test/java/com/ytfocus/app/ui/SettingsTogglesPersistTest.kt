package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Settings toggles audit (docs/SETTINGS_TOGGLES_PERSIST.md): write order, process-death
 * persistence, live effect, defaults. The runnable check is tools/settings-toggles-persist.js.
 * NOT COMPILED, NOT RUN (gradle is paused).
 */
class SettingsTogglesPersistTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
    private val settings = SrcPin.flatOf("src/main/java/com/ytfocus/app/work/Settings.kt")
    private val vpn = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
    private val fc = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/FilterConfig.kt")

    @Test fun writeFirstUiFollowsTheFlow() {
        assertTrue(home.contains("scope.launch{Settings.setToggle(ctx,field,v)}"))
        assertTrue(home.contains("Toggle(title,note,Config.valueOf(config,field)&&!ignored"))
    }

    @Test fun storedGuardedAndReReadAtStart() {
        assertTrue(settings.contains("if(field!inConfig.TOGGLE_FIELDS)return"))
        assertTrue(settings.contains("guarded(\"edit\"){ds.edit{it[booleanPreferencesKey(field)]=value}}"))
        assertTrue(vpn.contains("Settings.configFlowStrict(this@YtVpnService).first()"))
    }

    @Test fun liveEffectWithoutARestart() {
        assertTrue(vpn.contains("SettingsStore.followConfig(sc,Settings.configFlowStrict(this@YtVpnService))"))
        assertTrue(fc.contains("funupdate(c:Config){current=cversionCounter.incrementAndGet()}"))
        assertTrue(settings.contains("try{flow.collect{pause=250L;apply(it)}}"))
    }

    @Test fun defaultsMatchTheFirstOpenUi() {
        assertTrue(home.contains("collectAsState(initial=Config())"))
        assertTrue(settings.contains("p.bool(f)?:Config.valueOf(Config(),f)"))
    }

    @Test fun theIgnoredPairIsDisclosedAndLossless() {
        assertTrue(fc.contains("funisIgnored(c:Config,field:String):Boolean=field==\"hideSubscriptions\"&&c.redirectHomeToSubs"))
        assertTrue(home.contains("disabledReason=stringResource(R.string.t_ignored_reason)"))
    }
}
