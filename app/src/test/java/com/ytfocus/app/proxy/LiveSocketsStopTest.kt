package com.ytfocus.app.proxy

import java.net.Socket
import org.junit.Assert.*
import org.junit.Test

/**
 * stop() sets the flag, then closes the tracked client sockets. A connection accepted just before that adds itself AFTER closeAll ran: with a plain add it stays open and untracked.
 * addOrClose checks the flag after adding, so one of the two sides always closes it. Unconnected sockets stand in for clients. NOT COMPILED, NOT RUN by the author.
 */
class LiveSocketsStopTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun plainAddAfterCloseAllLeavesTheClientOpen() {
        val live = LiveSockets(); val c = Socket()
        live.closeAll(); live.add(c)
        assertFalse("old order: stop first, add later: nobody closes it", c.isClosed); c.close()
    }
    @Test fun addOrCloseAfterTheStopFlagClosesIt() {
        val live = LiveSockets(); val c = Socket()
        assertFalse(live.addOrClose(c) { true })
        assertTrue(c.isClosed); assertEquals(0, live.size)
    }
    @Test fun addBeforeTheStopIsClosedByCloseAll() {
        val live = LiveSockets(); val c = Socket(); var stopped = false
        assertTrue(live.addOrClose(c) { stopped }); assertEquals(1, live.size)
        stopped = true; live.closeAll()
        assertTrue(c.isClosed); assertEquals(0, live.size)
    }
    @Test fun closeAllRemovesEachSocketItClosesNotTheWholeSet() {
        val live = LiveSockets(); val a = Socket(); val b = Socket()
        live.add(a); live.add(b); live.closeAll()
        assertTrue(a.isClosed && b.isClosed); assertEquals(0, live.size)
    }
}
