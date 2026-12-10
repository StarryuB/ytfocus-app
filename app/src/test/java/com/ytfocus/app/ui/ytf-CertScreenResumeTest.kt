package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The normal CA install on Android 11 and newer happens in the system Settings: the user comes back to the same
 * CertScreen with no activity result to wait for. Home rescans the store on every resume; the Certificate page read it
 * once when it was composed, so it kept saying "missing" (or "installed" after a removal) until it was left and opened again.
 */
class CertScreenResumeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val root = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private fun flat(name: String) = File(root, name).readLines().filterNot { it.trim().startsWith("//") || it.trim().startsWith("/*") }.joinToString("").filterNot { it.isWhitespace() }

    @Test fun homeAlreadyRescansOnResume() = assertTrue(flat("HomeScreen.kt").contains("Lifecycle.Event.ON_RESUME"))

    @Test fun theCertificatePageRescansOnResume() = assertTrue(flat("CertScreen.kt").contains("if(ev==Lifecycle.Event.ON_RESUME)tick++"))

    @Test fun theInstalledAndExpiryReadsAreKeyedByTheResumeCount() {
        val f = flat("CertScreen.kt")
        assertTrue(f.contains("valinstalledbyproduceState<Boolean?>(installedOverride,tick)"))
        assertTrue(f.contains("valdaysLeftbyproduceState<Int?>(daysOverride,tick)"))
    }

    @Test fun theObserverIsRemovedWhenThePageLeaves() = assertTrue(flat("CertScreen.kt").contains("onDispose{owner.lifecycle.removeObserver(obs)}"))
}
