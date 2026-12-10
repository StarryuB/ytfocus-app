package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class DnsUtilTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun q(type: Int, edns: Boolean): ByteArray {
        val name = byteArrayOf(3,'w'.code.toByte(),'w'.code.toByte(),'w'.code.toByte(),0)
        var b = byteArrayOf(0x12,0x34,1,0,0,1,0,0,0,0,0,if (edns) 1 else 0) + name +
            byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
        if (edns) b += byteArrayOf(0,0,41,16,0,0,0,0,0,0,0)
        return b
    }
    @Test fun httpsGetsNodataWithoutTrailingEdns() {
        val r = DnsUtil.nodataFor(q(65, true))!!
        assertEquals(12 + 5 + 4, r.size)
        assertEquals(0x81, r[2].toInt() and 0xFF); assertEquals(0x80, r[3].toInt() and 0xFF)
        for (k in 6..11) assertEquals(0, r[k].toInt())
        assertEquals(0x12, r[0].toInt())
    }
    @Test fun svcbFiltered() { assertNotNull(DnsUtil.nodataFor(q(64, false))) }
    @Test fun aRecordPassesThrough() { assertNull(DnsUtil.nodataFor(q(1, true))) }
    @Test fun aaaaPassesThrough() { assertNull(DnsUtil.nodataFor(q(28, false))) }
    @Test fun shortOrMultiQuestionIgnored() {
        assertNull(DnsUtil.nodataFor(ByteArray(10)))
        val m = q(65,false); m[5] = 2; assertNull(DnsUtil.nodataFor(m))
    }
}
