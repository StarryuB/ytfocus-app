package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

/* RED before the fix: a server_name with one trailing dot gave no name, so FlowRoute.of(null) = DIRECT and a YouTube flow skipped the filter.
   Now the dot is dropped and the name goes on (also into "CONNECT name:port"). NOT COMPILED, NOT RUN. */
class TcpUtilTrailingDotTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun w16(o: ByteArrayOutputStream, v: Int) { o.write(v shr 8); o.write(v) }
    private fun hello(name: String): ByteArray {
        val nm = name.toByteArray(Charsets.ISO_8859_1)
        val l = ByteArrayOutputStream().apply { write(0); w16(this, nm.size); write(nm) }
        val d = ByteArrayOutputStream().apply { w16(this, l.size()); write(l.toByteArray()) }
        val e = ByteArrayOutputStream().apply { w16(this, 0); w16(this, d.size()); write(d.toByteArray()) }
        val b = ByteArrayOutputStream().apply { w16(this, 0x0303); write(ByteArray(32)); write(0); w16(this, 2); w16(this, 0x1301); write(1); write(0); w16(this, e.size()); write(e.toByteArray()) }
        val body = b.toByteArray()
        return ByteArrayOutputStream().apply { write(1); write(body.size shr 16); w16(this, body.size and 0xFFFF); write(body) }.toByteArray()
    }
    @Test fun oneTrailingDotIsTheSameName() {
        assertEquals("www.youtube.com", TcpUtil.parseSni(hello("www.youtube.com.")))
        assertEquals("WWW.YouTube.COM", TcpUtil.parseSni(hello("WWW.YouTube.COM.")))
        assertEquals(FlowRoute.PROXY, FlowRoute.of(TcpUtil.parseSni(hello("www.youtube.com.")), true))
    }
    @Test fun otherDotShapesStayMalformed() {
        for (n in listOf(".", "..", "a.com..", "a..com.", ".a.com", "a.com. ", "-a.com.")) assertNull("'$n'", TcpUtil.parseSni(hello(n)))
    }
    @Test fun withoutTheDotNothingChanges() { assertEquals("m.youtube.com", TcpUtil.parseSni(hello("m.youtube.com"))) }
}
