package com.ytfocus.app.inject

import com.ytfocus.app.proxy.Http1
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Base64

/**
 * NOT COMPILED, NOT RUN (gradle gate). The vectors in tests/fixtures/splice-vectors.json are written by tests/dom-regression/splice-vectors-gen.mjs
 * from splice-replica.mjs (a line-by-line JS port of PageInjector.headClose/doctypeEnd/splice and Http1.utf8Rewritable). Any mismatch here is a
 * behaviour difference between the replica and the Kotlin: it names the vector. New test, no overlap: SpliceBomTest/SpliceDoctypeTest pin a few
 * hand cases, this runs 671 splice + 29 utf8Rewritable vectors from one shared file.
 */
class SpliceVectorsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val root = JSONObject(File("../tests/fixtures/splice-vectors.json").readText(Charsets.UTF_8))

    @Test fun headCloseDoctypeEndAndSpliceMatchTheReplica() {
        val payload = root.getString("payload")
        val a = root.getJSONArray("splices")
        val bad = ArrayList<String>()
        for (n in 0 until a.length()) {
            val v = a.getJSONObject(n); val html = v.getString("html")
            fun chk(what: String, want: Any, got: Any) { if (want != got) bad.add("#$n $what want=$want got=$got html=${html.take(100).replace("\n", "\\n")}") }
            chk("headClose", v.getInt("headClose"), PageInjector.headClose(html))
            chk("doctypeEnd", v.getInt("doctypeEnd"), PageInjector.doctypeEnd(html))
            chk("splice", v.getString("splice"), PageInjector.splice(html, payload))
        }
        assertEquals("replica and Kotlin disagree on " + bad.size + " checks:\n" + bad.take(20).joinToString("\n"), 0, bad.size)
    }

    @Test fun utf8RewritableMatchesTheReplica() {
        val a = root.getJSONArray("utf8")
        val bad = ArrayList<String>()
        for (n in 0 until a.length()) {
            val v = a.getJSONObject(n)
            val got = Http1.utf8Rewritable(v.getString("ctype"), Base64.getDecoder().decode(v.getString("bodyB64")))
            if (got != v.getBoolean("rewritable")) bad.add(v.getString("name") + " want=" + v.getBoolean("rewritable") + " got=" + got)
        }
        assertEquals("replica and Kotlin disagree: " + bad, 0, bad.size)
    }
}
