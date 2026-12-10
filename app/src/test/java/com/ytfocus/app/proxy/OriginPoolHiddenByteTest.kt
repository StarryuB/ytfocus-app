package com.ytfocus.app.proxy

import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * A TLS socket's available() counts only bytes that are already decrypted. A record that has reached the socket but was not read yet shows 0 until a read
 * touches it. So "available() == 0" does not prove an idle socket is clean: only a read does. The fake models that: [hidden] bytes are readable but
 * invisible to available().
 */
class OriginPoolHiddenByteTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    class HiddenSsl(val host: String) : SSLSocket() {
        @Volatile var closedFlag = false
        @Volatile var hidden = 0
        @Volatile var eof = false
        @Volatile var timeoutMs = 30_000
        @Volatile var consumed = 0
        @Volatile var reads = 0
        private val ins = object : InputStream() {
            override fun read(): Int {
                if (closedFlag) throw java.io.IOException("closed")
                reads++
                if (hidden > 0) { hidden--; consumed++; return 0x41 }
                if (eof) return -1
                throw SocketTimeoutException("fake")
            }
            override fun available(): Int = if (closedFlag) throw java.io.IOException("closed") else 0
        }
        override fun getInputStream(): InputStream = ins
        override fun getOutputStream(): OutputStream = java.io.ByteArrayOutputStream()
        override fun close() { closedFlag = true }
        override fun isClosed(): Boolean = closedFlag
        override fun isInputShutdown(): Boolean = false
        override fun isOutputShutdown(): Boolean = false
        override fun setSoTimeout(timeout: Int) { timeoutMs = timeout }
        override fun getSoTimeout(): Int = timeoutMs
        override fun getSupportedCipherSuites(): Array<String> = arrayOf()
        override fun getEnabledCipherSuites(): Array<String> = arrayOf()
        override fun setEnabledCipherSuites(suites: Array<String>?) {}
        override fun getSupportedProtocols(): Array<String> = arrayOf()
        override fun getEnabledProtocols(): Array<String> = arrayOf()
        override fun setEnabledProtocols(protocols: Array<String>?) {}
        override fun getSession(): SSLSession = throw UnsupportedOperationException()
        override fun addHandshakeCompletedListener(listener: HandshakeCompletedListener?) {}
        override fun removeHandshakeCompletedListener(listener: HandshakeCompletedListener?) {}
        override fun startHandshake() {}
        override fun setUseClientMode(mode: Boolean) {}
        override fun getUseClientMode(): Boolean = true
        override fun setNeedClientAuth(need: Boolean) {}
        override fun getNeedClientAuth(): Boolean = false
        override fun setWantClientAuth(want: Boolean) {}
        override fun getWantClientAuth(): Boolean = false
        override fun setEnableSessionCreation(flag: Boolean) {}
        override fun getEnableSessionCreation(): Boolean = true
    }

    private class Rig {
        val now = AtomicLong(1_000_000)
        val made = ArrayList<HiddenSsl>()
        val pool = object : OriginPool(protect = { }, clock = { now.get() }) {
            override fun connect(host: String, port: Int): SSLSocket = HiddenSsl(host).also { made.add(it) }
        }
    }

    @Test fun aByteThatArrivedWhileIdleIsFoundEvenOnAYoungSocket() {
        val r = Rig(); val (s, _) = r.pool.borrow("h", 443); r.pool.giveBack("h", s)
        (s as HiddenSsl).hidden = 1; r.now.addAndGet(50)
        val (s2, reused) = r.pool.borrow("h", 443)
        assertFalse("unsolicited byte on an idle socket must disqualify it, whatever its age", reused); assertNotSame(s, s2); assertTrue(s.closedFlag)
    }
    @Test fun aByteAlreadyWaitingAtGiveBackIsFoundAtTheNextBorrow() {
        val r = Rig(); val (s, _) = r.pool.borrow("h", 443); (s as HiddenSsl).hidden = 2
        r.pool.giveBack("h", s)
        val (s2, reused) = r.pool.borrow("h", 443)
        assertFalse(reused); assertNotSame(s, s2); assertTrue(s.closedFlag)
    }
    @Test fun anOriginHangUpWhileIdleIsFoundOnAYoungSocket() {
        val r = Rig(); val (s, _) = r.pool.borrow("h", 443); r.pool.giveBack("h", s)
        (s as HiddenSsl).eof = true; r.now.addAndGet(10)
        assertFalse(r.pool.borrow("h", 443).second)
    }
    @Test fun aHealthySocketIsReusedAndItsStateIsUntouched() {
        val r = Rig(); val (s, _) = r.pool.borrow("h", 443); (s as HiddenSsl).timeoutMs = 30_000; r.pool.giveBack("h", s)
        r.now.addAndGet(20)
        val (s2, reused) = r.pool.borrow("h", 443)
        assertTrue(reused); assertSame(s, s2)
        assertEquals("the probe must not change the read timeout", 30_000, s.timeoutMs)
        assertEquals("the probe must not consume anything", 0, s.consumed)
        assertFalse(s.closedFlag)
    }
    @Test fun aSocketThatFailedTheProbeIsClosedNotKept() {
        val r = Rig(); val (s, _) = r.pool.borrow("h", 443); r.pool.giveBack("h", s)
        (s as HiddenSsl).hidden = 1
        r.pool.borrow("h", 443)
        assertTrue(s.closedFlag)
        assertEquals("only one probe read, never a drain loop", 1, s.reads)
    }
    @Test fun oneBorrowCostsOneShortProbeAtMost() {
        val r = Rig(); val (s, _) = r.pool.borrow("h", 443); r.pool.giveBack("h", s)
        r.pool.borrow("h", 443)
        assertEquals(1, (s as HiddenSsl).reads)
    }
}
