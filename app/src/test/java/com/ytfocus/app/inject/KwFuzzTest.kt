package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.GZIPInputStream

/**
 * Property test: JsonFilter.Kw against expected results produced by an independent
 * reference written from the keyword spec (tools/fuzz/ref.py, Python unicodedata).
 * Fixture rows: hex(title) TAB hex(keyword line) TAB 1 | 0 | N (N = line is ignored).
 * Regenerate with tools/fuzz/make-fixture.py.
 */
class KwFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun unhex(s: String) = String(ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }, Charsets.UTF_8)

    @Test fun matcherAgreesWithReference() {
        val stream = javaClass.classLoader!!.getResourceAsStream("kw-fuzz.tsv.gz")!!
        val bad = ArrayList<String>()
        var n = 0
        GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).forEachLine { line ->
            val f = line.split('\t')
            val title = unhex(f[0]); val kwLine = unhex(f[1]); val exp = f[2]
            val kw = JsonFilter.Kw(kwLine)
            val got = if (kw.phrase.isEmpty()) "N" else if (kw.matches(JsonFilter.norm(title))) "1" else "0"
            n++
            if (got != exp && bad.size < 20) bad.add("kw=${kwLine.toByteArray().joinToString("") { "%02x".format(it) }} exp=$exp got=$got")
        }
        assertTrue("rows=$n", n > 20000)
        assertEquals("mismatches vs reference: $bad", 0, bad.size)
    }
}
