package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/* lane/logging-privacy. Source scan (working directory is app/). A release build must not write a host, SNI, IP, URL, title, keyword or channel name to logcat:
   ProxyLog goes through Dbg, Dbg writes only when the app is debuggable, and a direct android.util.Log call carries a fixed text or a class name only. */
class LogPrivacyPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val main = File("src/main/java")
    private val files: List<File> by lazy { main.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList() }
    private fun lines(f: File) = f.readLines().mapIndexed { i, l -> "${f.name}:${i + 1}: ${l.trim()}" }
    private val direct = Regex("""\b(android\.util\.)?Log\.[a-z]+\(""")

    @Test fun theScanSeesTheMainSources() {
        assertTrue("found ${files.size} files under ${main.absolutePath}", files.size > 50)
        assertTrue(files.any { it.name == "Dbg.kt" })
    }

    @Test fun timberHasNoTreePlantedSoItsLinesGoNowhere() {
        val planted = files.flatMap { lines(it) }.filter { it.contains("Timber.plant(") || it.contains("DebugTree") }
        assertEquals(emptyList<String>(), planted)
    }

    @Test fun noPrintlnPrintStackTraceOrVerboseDebugLogOutsideDbg() {
        val bad = files.filter { it.name != "Dbg.kt" }.flatMap { lines(it) }
            .filter { Regex("""\bprintln\(|printStackTrace\(|\bLog\.(d|v|wtf)\(|android\.util\.Log\.(d|v|wtf)\(""").containsMatchIn(it) }
        assertEquals(emptyList<String>(), bad)
    }

    /** A direct Log call does not print an exception's text: it can carry a path or an address. Class name only. */
    @Test fun aDirectLogCallNeverPrintsTheExceptionText() {
        val leak = Regex("""\$\{?e(\.message|\.toString\(\)|\.localizedMessage)?\}?[^\w]|\+\s*e(\.message)?\s*\)""")
        val bad = files.filter { it.name != "Dbg.kt" }.flatMap { lines(it) }.filter { direct.containsMatchIn(it) && leak.containsMatchIn(it) }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun aDirectLogCallNeverNamesAHostUrlOrKeyword() {
        val name = Regex("""\$\{?(host|sni|url|uri|title|keyword|keywords|kw|query|channel|referer|path|ip)\b|\+\s*(host|sni|url|uri|title|keyword|query|channel|referer|path)\b""", RegexOption.IGNORE_CASE)
        val bad = files.filter { it.name != "Dbg.kt" }.flatMap { lines(it) }.filter { direct.containsMatchIn(it) && name.containsMatchIn(it) }
        assertEquals(emptyList<String>(), bad)
    }

    /** An exception from a flow to a remote address can carry that address in its message or its stack trace; the direct Log call logs its class name only. */
    @Test fun theUdpFlowOpenFailureLogsTheClassNameNotTheException() {
        val l = lines(files.first { it.name == "YtVpnService.kt" }).filter { it.contains("udp flow open failed") }
        assertEquals(1, l.size)
        // the lambda gets a String name; FlowOpen hands it e.javaClass.simpleName at every onError site
        assertTrue(l[0], l[0].contains("{ name ->") && l[0].contains("\"udp flow open failed: \" + name)"))
        val nat = files.first { it.name == "UdpNat.kt" }.readText()
        assertEquals(3, Regex("""onError\(e\.javaClass\.simpleName\)""").findAll(nat).count())
        assertTrue(!nat.contains("onError(e)") && !nat.contains("onError(e.message"))
    }
}
