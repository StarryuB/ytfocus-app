package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Inline lambdas and non-local return. A function-typed parameter of an inline function may only be called inline; the moment it is handed to a thread, an executor, an object or another lambda it needs crossinline (no non-local return) or noinline, or the code does not compile. Source pins, nothing is compiled here. */
class InlineSafetyPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val root: File by lazy { listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory } }

    private class Inl(val file: String, val name: String, val sig: String, val body: String)

    private fun matching(s: String, from: Int, o: Char, c: Char): Int {
        var d = 0
        for (i in from until s.length) { if (s[i] == o) d++ else if (s[i] == c) { d--; if (d == 0) return i } }
        return -1
    }

    private fun inlines(): List<Inl> {
        val out = ArrayList<Inl>()
        root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.forEach { f ->
            val s = f.readText()
            Regex("""\binline fun\b""").findAll(s).forEach { m ->
                val p = s.indexOf('(', m.range.last)
                val pe = matching(s, p, '(', ')')
                if (p < 0 || pe < 0) return@forEach
                val sigText = s.substring(m.range.first, pe + 1)
                val name = Regex("""(\w+)\s*$""").find(s.substring(m.range.last + 1, p).trim())?.groupValues?.get(1) ?: "?"
                val rest = s.substring(pe + 1)
                val brace = rest.indexOf('{'); val eq = rest.indexOf('=')
                val body = if (brace >= 0 && (eq < 0 || brace < eq || rest.substring(0, brace).trim().startsWith(":"))) rest.substring(brace, matching(rest, brace, '{', '}') + 1) else rest.substringBefore('\n')
                out += Inl(f.name, name, sigText, body)
            }
        }
        return out
    }

    @Test fun theScanFindsTheKnownInlineFunctions() {
        val names = inlines().map { it.name }
        assertTrue("guard: $names", names.contains("guard"))
        assertTrue("guarded: $names", names.contains("guarded"))
    }

    @Test fun anInlineFunctionThatHandsALambdaOnDeclaresCrossinlineOrNoinline() {
        val handOn = listOf("thread(", "Thread(", "Runnable", "object:", "object :", ".execute(", ".submit(", ".schedule(", ".launch")
        for (i in inlines()) {
            val flatBody = i.body
            val leaks = handOn.filter { flatBody.contains(it) }
            if (leaks.isNotEmpty()) assertTrue("${i.file} ${i.name} passes its lambda on ($leaks) but declares no crossinline or noinline", i.sig.contains("crossinline") || i.sig.contains("noinline"))
        }
    }

    @Test fun uncaughtGuardCallsItsBlockDirectlyAndAllowsNonLocalReturn() {
        val g = inlines().first { it.name == "guard" && it.file == "LifecycleSeams.kt" }
        assertFalse("receivers use a bare return inside the block: it must stay a plain inline lambda", g.sig.contains("crossinline") || g.sig.contains("noinline"))
        val b = g.body.filterNot { it.isWhitespace() }
        assertTrue("block runs straight inside the try", b.startsWith("{try{block()}catch(e:Throwable){"))
        assertTrue("onFail runs inside its own try", b.contains("try{onFail(e)}catch(_:Throwable){}"))
    }

    @Test fun everyBareReturnInsideAGuardLambdaIsInAFunctionBodyNotAThread() {
        /* a guard lambda is inlined into the function that holds it: its `return` leaves that function. It must not sit inside thread{} or another lambda, where a bare return does not compile. */
        for (rel in listOf("vpn/Watchdog.kt", "vpn/YtVpnService.kt")) {
            val s = File(root, "com/ytfocus/app/$rel").readText()
            Regex("""Uncaught\.guard\(""").findAll(s).forEach { m ->
                val pe = matching(s, m.range.last, '(', ')')
                val open = s.indexOf('{', pe)
                val close = matching(s, open, '{', '}')
                val lambda = s.substring(open, close + 1)
                val bare = Regex("""\breturn\b(?!@)""").containsMatchIn(lambda.replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), ""))
                if (bare) {
                    val before = s.substring(0, m.range.first)
                    val fnStart = before.lastIndexOf("override fun ").coerceAtLeast(before.lastIndexOf("private fun "))
                    val between = before.substring(fnStart.coerceAtLeast(0))
                    assertFalse("$rel: a bare return inside a guard lambda that sits in thread{}", between.contains("thread(") || between.contains("Thread {") || between.contains("Thread("))
                }
            }
        }
    }
}
