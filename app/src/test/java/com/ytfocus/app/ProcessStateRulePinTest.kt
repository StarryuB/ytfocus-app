package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/* Pin: a test class that changes process-wide state must carry ProcessStateRule (or ProxyStateRule, which calls it), otherwise it leaks that state into
   the next test class in the same JVM: green alone, red in the suite (the lap 11 failure mode). Source scan, no Android needed; the working directory is app/. */
class ProcessStateRulePinTest {
    private val root = File("src/test/java")
    private val files: List<File> by lazy { root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList() }

    private val exempt = setOf("ProcessStateRule.kt", "ProcessStateRuleTest.kt", "ProcessStateRulePinTest.kt", "ProxyStateRule.kt", "ProxyStateRuleTest.kt", "IsolatedFilterState.kt", "TestTimeoutRule.kt", "TestTimeoutRuleTest.kt")
    private val hasRule = Regex("""\b(ProcessStateRule|ProxyStateRule)\s*\(""")
    /** Process-wide state that a test can leave behind. */
    private val touchesState = Regex(
        """FilterConfig\.update\(|TtfbLog\.sink\s*=[^=]|CaTrustState\.policy\s*=[^=]|JsonFilter\.resetEmptyStreak|EchWatch\.(observe|reset)\(|InjectEvidence\.tracker\.|ProxyLog\.sink\s*=[^=]|Http1\.lastFailure\s*=[^=]|SetupReads\.last\s*=[^=]|TopicUndo\.(push|clear)\(|(BodyBudget|TailBudget|RewriteGate)\.LIMIT\s*=[^=]""")
    /** Settings.* from a Robolectric test fills the cached app DataStore that a later Robolectric test would still see. */
    private val usesCachedStore = Regex("""\bSettings\.\w+\(""")

    private fun tests() = files.filter { it.name !in exempt && it.readText().contains("@Test") }

    @Test fun theScanSeesTheTestSources() {
        assertTrue("scan found only ${files.size} files under ${root.absolutePath}", files.size > 100)
        assertTrue(files.any { it.name == "ProcessStateRule.kt" })
    }

    @Test fun everyTestClassThatChangesProcessStateHasTheRule() {
        val bad = tests().filter { f -> val s = f.readText(); touchesState.containsMatchIn(s) && !hasRule.containsMatchIn(s) }.map { it.name }
        assertEquals("add `@get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()` to: $bad", emptyList<String>(), bad)
    }

    @Test fun everyRobolectricTestThatUsesSettingsHasTheRule() {
        val bad = tests().filter { f -> val s = f.readText(); s.contains("RobolectricTestRunner") && usesCachedStore.containsMatchIn(s) && !hasRule.containsMatchIn(s) }.map { it.name }
        assertEquals("add `@get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()` to: $bad", emptyList<String>(), bad)
    }

    @Test fun noClassDeclaresTheSameRuleFieldTwice() {
        val bad = files.filter { it.name !in exempt }.flatMap { f ->
            // split the file at top-level class declarations so several test classes in one file do not count against each other
            f.readText().split(Regex("""(?m)^(?=(?:internal |private |open )?class )""")).mapNotNull { part ->
                val names = Regex("""@get:(?:org\.junit\.)?Rule\s+val\s+(\w+)""").findAll(part).map { it.groupValues[1] }.toList()
                names.groupBy { it }.filter { it.value.size > 1 }.keys.takeIf { it.isNotEmpty() }?.let { "${f.name}: $it" }
            }
        }
        assertEquals(emptyList<String>(), bad)
    }

    /** Every test class carries a deadline rule: ProcessStateRule and ProxyStateRule apply TestTimeoutRule themselves, others declare TestTimeoutRule directly.
     *  Without it one stuck test hangs the whole Gradle test executor and the XML of the run is lost. Checked per top-level class, so a file with several classes cannot hide one. */
    @Test fun everyTestClassHasADeadlineRule() {
        val hasDeadline = Regex("""\b(ProcessStateRule|ProxyStateRule|TestTimeoutRule)\s*\(""")
        val head = Regex("""(?m)^(?:internal |open |abstract |private )?(?:class|object) \w+""")
        val bad = tests().flatMap { f ->
            val s = f.readText(); val starts = head.findAll(s).map { it.range.first }.toList() + s.length
            starts.zipWithNext().mapNotNull { (a, b) -> val seg = s.substring(a, b); if (seg.contains("@Test") && !hasDeadline.containsMatchIn(seg)) f.name + ": " + seg.lineSequence().first().take(60) else null }
        }
        assertEquals("add `@get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()` to: ${bad.take(15)} (${bad.size} classes)", emptyList<String>(), bad)
    }
}
