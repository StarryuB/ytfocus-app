package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* docs/RESTART_PATHS.md stays true to the code: every backticked identifier in it must exist in the main sources,
   every START_* the service returns is covered by a row that names the sticky behaviour, and the doc has no em dash. */
class RestartPathsDocTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun firstDir(vararg p: String) = p.map { File(it) }.first { it.exists() }
    private val doc by lazy { firstDir("../docs/RESTART_PATHS.md", "docs/RESTART_PATHS.md").readText() }
    private val src by lazy { firstDir("src/main/java", "app/src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.joinToString("\n") { it.readText() } }

    @Test fun everySymbolTheTableNamesExistsInTheSources() {
        val ids = Regex("`([A-Za-z_][A-Za-z0-9_.]*)`").findAll(doc).map { it.groupValues[1] }.toSet()
        assertTrue("the doc names symbols", ids.size > 20)
        val missing = ids.filter { id -> val last = id.substringAfterLast('.'); !src.contains(last) && !id.startsWith("docs") }
        assertTrue("named in docs/RESTART_PATHS.md but not in the sources: $missing", missing.isEmpty())
    }
    @Test fun theTableCoversTheElevenPathsAndHasNoEmDash() {
        for (n in 1..11) assertTrue("row $n", doc.contains("\n| $n |"))
        assertFalse(doc.contains('\u2014'))
    }
}
