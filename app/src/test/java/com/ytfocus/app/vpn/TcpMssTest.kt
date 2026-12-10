package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* lane/proxy-tcp: the client's MSS option decides how big a segment the bridge may send. Pure. */
class TcpMssTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun opts(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
    @Test fun mssIsFoundFirst() = assertEquals(1460, TcpUtil.mssOption(opts(2, 4, 0x05, 0xB4), 0, 4))
    @Test fun mssIsFoundAfterNopWindowScaleAndSack() = assertEquals(1360, TcpUtil.mssOption(opts(1, 3, 3, 7, 4, 2, 2, 4, 0x05, 0x50), 0, 10))
    @Test fun noOptionsOrNoMssIsNull() { assertNull(TcpUtil.mssOption(opts(), 0, 0)); assertNull(TcpUtil.mssOption(opts(1, 1, 1, 1), 0, 4)); assertNull(TcpUtil.mssOption(opts(3, 3, 7, 0), 0, 4)) }
    @Test fun endOfOptionListStops() = assertNull(TcpUtil.mssOption(opts(0, 2, 4, 5, 0xB4), 0, 5))
    @Test fun malformedOptionsNeverThrow() {
        assertNull(TcpUtil.mssOption(opts(2, 4, 5), 0, 3))      /* cut */
        assertNull(TcpUtil.mssOption(opts(3, 0, 2, 4, 5, 0xB4), 0, 6))   /* length 0 would loop for ever */
        assertNull(TcpUtil.mssOption(opts(5, 200), 0, 2))
        assertNull(TcpUtil.mssOption(opts(2, 3, 5, 0xB4), 0, 4)) /* MSS with a wrong length */
        for (n in 0..12) TcpUtil.mssOption(ByteArray(12) { (it * 37).toByte() }, 0, n)
    }
    @Test fun offsetAndLengthAreRespected() = assertEquals(1000, TcpUtil.mssOption(opts(9, 9, 2, 4, 0x03, 0xE8, 9), 2, 4))
    @Test fun sendMssIsTheSmallerOfOursAndTheClients() { assertEquals(1400, TcpUtil.sendMss(1460, 1400)); assertEquals(1200, TcpUtil.sendMss(1200, 1400)); assertEquals(1400, TcpUtil.sendMss(1400, 1400)) }
    @Test fun noMssMeans536() = assertEquals(536, TcpUtil.sendMss(null, 1400))
    @Test fun absurdlySmallMssIsRaisedToAFloor() { assertEquals(128, TcpUtil.sendMss(1, 1400)); assertEquals(128, TcpUtil.sendMss(0, 1400)) }
}
