package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * When the platform CA store cannot be read, Home keeps what it knew (isCaInstalledOrNull returns null) and caNote(null) says nothing.
 * The Certificate page called isCaInstalled, which turns null into false, so for that moment it showed "Certificate missing"
 * while Home showed nothing. The page must read the nullable answer. NOT RUN (no gradle by instruction).
 */
class CertScreenNullStoreTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val root = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private fun flat(name: String) = File(root, name).readLines().filterNot { it.trim().startsWith("//") || it.trim().startsWith("/*") }.joinToString("").filterNot { it.isWhitespace() }

    @Test fun anUnreadableStoreIsNotShownAsMissing() {
        assertEquals(com.ytfocus.app.proxy.CaNote.NONE, com.ytfocus.app.proxy.caNote(null, Int.MAX_VALUE, false))
    }

    @Test fun theCertificatePageReadsTheNullableAnswer() {
        val f = flat("CertScreen.kt")
        assertTrue(f.contains("isCaInstalledOrNull(ctx.applicationContext)"))
        assertFalse(f.contains("proxy.isCaInstalled(ctx.applicationContext)"))
    }
}
