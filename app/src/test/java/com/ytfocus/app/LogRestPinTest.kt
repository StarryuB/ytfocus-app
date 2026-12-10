package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/* lane/log-rest. Source scan (working directory is app/). Timber had no tree planted, so its lines went nowhere in every build and the library was dead weight:
   proxy messages go through ProxyLog (Dbg: debuggable builds only). A release logcat line about a thread that died while handling remote flows names the class only. */
class LogRestPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val main = File("src/main/java")
    private val files: List<File> by lazy { main.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList() }
    private fun lines(f: File) = f.readLines().mapIndexed { i, l -> "${f.name}:${i + 1}: ${l.trim()}" }

    @Test fun theScanSeesTheMainSources() {
        assertTrue("found ${files.size} files under ${main.absolutePath}", files.size > 50)
        assertTrue(files.any { it.name == "ProxyServer.kt" })
    }

    @Test fun noMainSourceUsesTimber() {
        val bad = files.flatMap { lines(it) }.filter { it.contains("Timber") || it.contains("timber.log") }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun theTimberLibraryIsNotADependency() {
        val bad = listOf(File("build.gradle.kts"), File("../gradle/libs.versions.toml")).flatMap { lines(it) }.filter { it.contains("timber", ignoreCase = true) }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun proxyAndTunThreadDeathLogsTheClassNameOnly() {
        val l = lines(files.first { it.name == "YtVpnService.kt" }).filter { it.contains("\"proxy thread died") || it.contains("\"tun thread died") }
        assertEquals(2, l.size)
        for (x in l) {
            assertTrue(x, !Regex("""died",\s*\w+\)""").containsMatchIn(x))
            assertTrue(x, x.contains("javaClass.simpleName"))
        }
    }
}
