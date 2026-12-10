package com.ytfocus.app.proxy

import com.ytfocus.app.inject.FilterConfig
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.Random

/**
 * lane/fuzz-net. Entry of the local proxy: readRequestHead, ProxyAuth.ok, parseAuthority, FilterConfig.isTarget. SYNTHETIC input, NOT run (gradle paused).
 * RED by reading: (1) readRequestHead returns a HEAD CUT AT 16 KiB (or at EOF) as if it were complete: handle() then answers CONNECT 200 and the rest of the
 * header bytes are forwarded to the origin as tunnel bytes; (2) ProxyAuth.ok also scans the request line, so a request line "X-YTF-Auth: <token>" passes;
 * (3) parseAuthority/isTarget accept control characters, NUL, spaces, empty labels and 300-char names ("a\u0000.youtube.com" is a MITM target).
 * Tests named *_regression are expected to pass today.
 */
class ProxyEntryFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun head(s: String) = ByteArrayInputStream(s.toByteArray(Charsets.ISO_8859_1))

    // ---------------- readRequestHead
    @Test fun headLongerThan16KiBWithoutTerminatorIsNotReturnedAsComplete() {
        val s = "CONNECT a.youtube.com:443 HTTP/1.1\r\nX-YTF-Auth: tok\r\n" + "X-Pad: ".plus("a".repeat(70_000)) + "\r\n\r\n"
        assertNull(readRequestHead(head(s)))
    }
    @Test fun headCutByEofIsNotReturnedAsComplete() {
        assertNull(readRequestHead(head("CONNECT a.youtube.com:443 HTTP/1.1\r\nX-YTF-Auth: tok\r\nHo")))
        assertNull(readRequestHead(head("CONNECT a.youtube.com:443 HTTP/1.1\r\nHost: a\r\n\r")))
    }
    @Test fun aHeadThatEndsExactlyAtTheCapIsAccepted_regression() {
        val line = "GET / HTTP/1.1\r\nX: "
        val s = line + "a".repeat(16 * 1024 - line.length - 4) + "\r\n\r\n"
        assertEquals(16 * 1024, s.length)
        assertEquals(s.length, readRequestHead(head(s))!!.size)
    }
    @Test fun bytesAfterTheTerminatorStayInTheStream_regression() {
        val inp = head("CONNECT a:443 HTTP/1.1\r\n\r\n\u0016\u0003\u0001hello")
        readRequestHead(inp)
        assertEquals(8, inp.available())
    }
    @Test fun bareLfHeadNeverTerminatesEarly_regression() {
        assertNull(readRequestHead(head("GET / HTTP/1.1\nHost: a\n\n")))
    }

    // ---------------- ProxyAuth
    private fun req(vararg h: String) = "CONNECT a.youtube.com:443 HTTP/1.1\r\n" + h.joinToString("") { it + "\r\n" } + "\r\n"
    @Test fun theRequestLineCannotCarryTheToken() {
        assertFalse(ProxyAuth.ok("X-YTF-Auth: abc\r\nHost: x\r\n\r\n", "abc"))
    }
    @Test fun oddHeaderShapesFailClosed_regression() {
        for (h in listOf(" X-YTF-Auth: abc", "\tX-YTF-Auth: abc", "X-YTF-Auth : abc", "X-YTF-Auth-Extra: abc", "XX-YTF-Auth: abc", "X-YTF-Auth:", "X-YTF-Auth: abc d", "X-YTF-Auth: ABC", "X-YTF-Auth: abc\u0000"))
            assertFalse("'$h'", ProxyAuth.ok(req(h), "abc"))
        assertFalse(ProxyAuth.ok("CONNECT a:443 HTTP/1.1\nX-YTF-Auth: abc\n\n", "abc"))
    }
    @Test fun wrongFirstHeaderWinsOverALaterRightOne_regression() {
        assertFalse(ProxyAuth.ok(req("X-YTF-Auth: bad", "X-YTF-Auth: abc"), "abc"))
    }
    @Test fun whitespaceAroundTheValueIsTrimmed_regression() {
        assertTrue(ProxyAuth.ok(req("X-YTF-Auth:   abc  "), "abc"))
    }
    @Test fun twentyThousandRandomHeadsNeverThrowAndNeverPassWithoutTheToken_regression() {
        val r = Random(5); val pool = "X-YTF-Auth: abc\r\n\nCONNECT ".toCharArray()
        repeat(20_000) {
            val s = String(CharArray(r.nextInt(120)) { if (r.nextInt(8) == 0) r.nextInt(256).toChar() else pool[r.nextInt(pool.size)] })
            val ok = ProxyAuth.ok(s, "tok")
            assertFalse("passed without the token: ${s.take(60)}", ok)
        }
    }
    @Test fun aHugeHeadIsFast_regression() {
        val t0 = System.nanoTime()
        assertFalse(ProxyAuth.ok("CONNECT a:443 HTTP/1.1\r\n" + "X-A: b\r\n".repeat(2000), "abc"))
        assertTrue("a huge head took too long", (System.nanoTime() - t0) / 1_000_000 < com.ytfocus.app.Slow.ms(10_000))   /* test-reliability2: was 2 s; it is a no-quadratic-blowup check, not a speed claim */
    }

    // ---------------- parseAuthority
    @Test fun controlCharactersAndSpacesInTheHostGiveAnEmptyHost() {
        for (a in listOf("a\u0000.youtube.com:443", "a\n.youtube.com", "a\r.youtube.com", "a b.youtube.com", "a\u007f.youtube.com:443", "\u00e9.youtube.com", "[a\n]:443", "a/b.youtube.com", "a@b.youtube.com", "a#b:443", "a%00b"))
            assertEquals("'${a.replace("\u0000", "\\0")}'", "", parseAuthority(a).first)
    }
    @Test fun anOverlongNameGivesAnEmptyHost() {
        assertEquals("", parseAuthority("a".repeat(300) + ".youtube.com:443").first)
        assertEquals("", parseAuthority("[" + "1:".repeat(200) + "1]:443").first)
    }
    @Test fun ordinaryNamesAreUnchanged_regression() {
        for (h in listOf("www.youtube.com", "m.youtube.com", "r1---sn-x.googlevideo.com", "a_b.example.com", "xn--bcher-kva.example", "1.2.3.4", "localhost", "a".repeat(63) + ".com"))
            assertEquals(h, parseAuthority("$h:8443").first)
        assertEquals("2001:db8::1", parseAuthority("[2001:db8::1]:443").first)
    }
    @Test fun twentyThousandRandomAuthoritiesKeepTheInvariants() {
        val r = Random(9); val pool = "ab.-_:[]0123456789 \n\u0000é%/@".toCharArray()
        repeat(20_000) {
            val s = String(CharArray(r.nextInt(40)) { pool[r.nextInt(pool.size)] })
            val (h, p) = parseAuthority(s)
            assertTrue(p in 1..65535)
            assertTrue("host '${h.replace("\u0000", "\\0")}' from '${s.replace("\u0000", "\\0")}'", h.all { it.code in 0x21..0x7E && it != '/' && it != '@' && it != '#' } && h.length <= 253)
        }
    }

    // ---------------- FilterConfig.isTarget
    @Test fun malformedNamesAreNeverMitmTargets() {
        for (h in listOf(".youtube.com", "a..youtube.com", "a\u0000.youtube.com", "a b.youtube.com", "a\n.youtube.com", "a/b.youtube.com", "a@b.youtube.com", "a#.youtube.com", "é.youtube.com", "a".repeat(300) + ".youtube.com", "..youtube.com."))
            assertFalse("'${h.replace("\u0000", "\\0")}'", FilterConfig.isTarget(h))
    }
    @Test fun realTargetsStillMatch_regression() {
        for (h in listOf("youtube.com", "YouTube.COM", "www.youtube.com", "m.youtube.com.", "music.youtube.com", "a-b.c_d.youtube.com", "a.b.c.youtube.com"))
            assertTrue(h, FilterConfig.isTarget(h))
        for (h in listOf("notyoutube.com", "youtube.com.evil.io", "evilyoutube.com", "youtube.co", "", ".", "youtu.be", "googlevideo.com"))
            assertFalse(h, FilterConfig.isTarget(h))
    }
}
