package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* Update and reboot paths: which receivers exist, who may start them, and what they read while the phone may be locked.
   Source-scan style (whitespace stripped), like ManifestFgsTest. */
class UpgradePathTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private val doc: org.w3c.dom.Document by lazy { javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")) }
    private fun elements(tag: String): List<org.w3c.dom.Element> = doc.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as org.w3c.dom.Element } }
    /** The <receiver> whose android:name ends with [name] (".vpn.BootReceiver"); fails when it is missing or declared twice. */
    private fun receiver(name: String): org.w3c.dom.Element = elements("receiver").filter { it.getAttribute("android:name").endsWith(name) }.also { assertEquals("exactly one $name", 1, it.size) }.single()
    private fun actions(e: org.w3c.dom.Element): List<String> = (0 until e.getElementsByTagName("action").length).map { (e.getElementsByTagName("action").item(it) as org.w3c.dom.Element).getAttribute("android:name") }
    private val allElements: List<org.w3c.dom.Element> by lazy { elements("*") }
    private val raw: String by lazy { file("src/main/java/com/ytfocus/app/vpn/Watchdog.kt", "app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt").readText() }
    private val watchdog: String by lazy { com.ytfocus.app.SrcPin.flat(raw) }
    private fun classBody(name: String): String {
        val i = raw.indexOf("class $name : BroadcastReceiver()"); assertTrue("$name exists", i >= 0)
        return com.ytfocus.app.SrcPin.flat(raw.substring(i, raw.indexOf("\n}\n", i)))
    }

    /** The system sends BOOT_COMPLETED as a protected broadcast and can deliver it to a non-exported receiver (ReplaceReceiver already relies on that). Exported, any app could send the intent by name. */
    @Test fun bootReceiverIsNotExported() {
        assertEquals("false", receiver(".vpn.BootReceiver").getAttribute("android:exported"))
    }
    @Test fun replaceReceiverIsNotExportedAndListensOnlyForPackageReplaced() {
        assertEquals("false", receiver(".vpn.ReplaceReceiver").getAttribute("android:exported"))
        assertEquals(listOf("android.intent.action.MY_PACKAGE_REPLACED"), actions(receiver(".vpn.ReplaceReceiver")))
    }
    @Test fun bootReceiverListensOnlyForBootCompleted() {
        assertEquals(listOf("android.intent.action.BOOT_COMPLETED"), actions(receiver(".vpn.BootReceiver")))
    }
    /** BOOT_COMPLETED and a normal MY_PACKAGE_REPLACED arrive after the first unlock, when app storage is readable. A receiver that were direct-boot aware, or a locked-boot action, would read the armed flag from locked storage. */
    @Test fun noComponentRunsBeforeTheFirstUnlock() {
        assertTrue("directBootAware", allElements.none { it.hasAttribute("android:directBootAware") })
        assertTrue("defaultToDeviceProtectedStorage", allElements.none { it.hasAttribute("android:defaultToDeviceProtectedStorage") })
        assertTrue("LOCKED_BOOT_COMPLETED", elements("action").none { it.getAttribute("android:name").contains("LOCKED_BOOT_COMPLETED") })
    }
    @Test fun bootAndReplaceBothCheckTheActionAndShareTheRestartPlan() {
        for (n in listOf("BootReceiver", "ReplaceReceiver")) {
            val b = classBody(n)
            assertTrue("$n checks the action", b.contains("intent.action!=Intent.ACTION_"))
            /* the shared delay reads the user's "on" (`wantsOn`), not the alarm: a consent the system took back disarms the
               alarm and keeps the choice, so the first boot after that still brings the filter back */
            assertTrue("$n uses the shared delay", b.contains("bootRestartDelayMs(Watchdog.wantsOn(ctx))"))
            assertTrue("$n drops the old back-off", b.contains("Watchdog.resetDown(ctx)"))
            assertTrue("$n schedules the restart", b.contains("Watchdog.schedule(ctx,delay)"))
        }
    }
    /** Stored names are a format: an update must read the flag the previous version wrote. */
    @Test fun watchdogStoredNamesNeverChange() {
        assertTrue(watchdog.contains("PREFS=\"ytf_watchdog\""))
        assertTrue(watchdog.contains("KEY=\"armed\""))
        assertTrue(watchdog.contains("DOWN=\"down\""))
    }
}
