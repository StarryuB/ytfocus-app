package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.util.Random
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket

/* In-memory pool tests (no TLS, no network). SYNTHETIC sockets. Written RED first for the available()/sweep checks; see commit message for run status. */
class OriginPoolProbeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    class FakeSsl(val host: String, val gen: Int) : SSLSocket() {
        @Volatile var closedFlag = false
        @Volatile var madeAtOp = -1   /* the loop index when the pool created it (diagnostic) */
        val madeBy: List<String> = Throwable().stackTrace.drop(1).take(8).map { it.toString() }
        @Volatile var closedBy: List<String>? = null
        @Volatile var pending = 0
        @Volatile var eof = false
        @Volatile var inShut = false
        @Volatile var outShut = false
        private val ins = object : InputStream() {
            override fun read(): Int {
                if (closedFlag) throw java.io.IOException("closed")
                if (pending > 0) { pending--; return 0x41 }
                if (eof) return -1
                throw SocketTimeoutException("fake")
            }
            override fun available(): Int = if (closedFlag) throw java.io.IOException("closed") else pending
        }
        override fun getInputStream(): InputStream = ins
        override fun getOutputStream(): OutputStream = java.io.ByteArrayOutputStream()
        override fun close() { if (!closedFlag) closedBy = Throwable().stackTrace.drop(1).take(4).map { it.toString() }; closedFlag = true }
        override fun isClosed(): Boolean = closedFlag
        override fun isInputShutdown(): Boolean = inShut
        override fun isOutputShutdown(): Boolean = outShut
        override fun setSoTimeout(timeout: Int) {}
        override fun getSoTimeout(): Int = 0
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

    class Rig {
        val now = AtomicLong(1_000_000)
        var gen = 0
        @Volatile var op = 0
        val made = ArrayList<FakeSsl>()
        val pool = object : OriginPool(protect = { }, clock = { now.get() }) {
            override fun connect(host: String, port: Int): SSLSocket = FakeSsl(host, gen).also { it.madeAtOp = op; made.add(it) }
        }
    }

    @Test fun pendingBytesAtGiveBackNotPooled() {
        val r = Rig()
        val (s, _) = r.pool.borrow("h", 443)
        (s as FakeSsl).pending = 3
        r.pool.giveBack("h", s)
        val (s2, reused) = r.pool.borrow("h", 443)
        assertFalse("socket with unread bytes was handed out again", reused)
        assertNotSame(s, s2)
        assertTrue(s.closedFlag)
    }
    @Test fun bytesArrivingWhileIdleUnder1sRejected() {
        val r = Rig()
        val (s, _) = r.pool.borrow("h", 443); r.pool.giveBack("h", s)
        (s as FakeSsl).pending = 1; r.now.addAndGet(200)
        val (s2, reused) = r.pool.borrow("h", 443)
        assertFalse(reused); assertNotSame(s, s2)
    }
    @Test fun eofAfterRecheckWindowRejected() {
        val r = Rig()
        val (s, _) = r.pool.borrow("h", 443); r.pool.giveBack("h", s)
        (s as FakeSsl).eof = true; r.now.addAndGet(1500)
        assertFalse(r.pool.borrow("h", 443).second)
    }
    @Test fun closeNotifyReceivedAtGiveBackNotPooled() {
        val r = Rig()
        val (s, _) = r.pool.borrow("h", 443); (s as FakeSsl).inShut = true
        r.pool.giveBack("h", s)
        assertFalse(r.pool.borrow("h", 443).second)
    }
    @Test fun closeNotifyWhileIdleRejected() {
        val r = Rig()
        val (s, _) = r.pool.borrow("h", 443); r.pool.giveBack("h", s)
        (s as FakeSsl).inShut = true
        assertFalse(r.pool.borrow("h", 443).second)
    }
    @Test fun expiredIdleOfOtherHostClosedByLaterGiveBack() {
        val r = Rig()
        val (a, _) = r.pool.borrow("a", 443); r.pool.giveBack("a", a)
        r.now.addAndGet(31_000)
        val (b, _) = r.pool.borrow("b", 443); r.pool.giveBack("b", b)
        assertTrue("an idle socket past its TTL for a host never visited again stays open", (a as FakeSsl).closedFlag)
    }
    @Test fun totalIdleCappedAt32OldestEvicted() {
        val r = Rig()
        val socks = (0 until 40).map { i -> val (s, _) = r.pool.borrow("h$i", 443); r.now.addAndGet(10); s as FakeSsl }
        socks.forEachIndexed { i, s -> r.pool.giveBack("h$i", s); r.now.addAndGet(10) }
        val open = socks.count { !it.closedFlag }
        assertEquals(32, open)
        for (i in 0 until 8) assertTrue("oldest idle socket $i must be evicted first", socks[i].closedFlag)
        for (i in 8 until 40) assertFalse(socks[i].closedFlag)
    }

    @Test fun reuseWhenHealthy() {
        val r = Rig()
        val (s, _) = r.pool.borrow("h", 443); r.pool.giveBack("h", s)
        r.now.addAndGet(5_000)
        val (s2, reused) = r.pool.borrow("h", 443)
        assertTrue(reused); assertSame(s, s2)
    }

    @Test fun randomOps50k() {
        val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
        val n = com.ytfocus.app.FuzzSize.cases()
        val rnd = Random(seed)
        val r = Rig()
        val hosts = listOf("a", "b", "c", "d")
        val held = ArrayList<FakeSsl>()
        val fails = ArrayList<String>()
        fun fail(i: Int, m: String) { if (fails.size < 20) fails.add("seed=$seed op=$i $m") }
        for (i in 0 until n) {
            r.op = i
            when (rnd.nextInt(12)) {
                0, 1, 2 -> { val h = hosts[rnd.nextInt(hosts.size)]; val fresh = rnd.nextInt(10) == 0
                    val (s, reused) = r.pool.borrow(h, 443, fresh); s as FakeSsl
                    if (s.host != h) fail(i, "socket of ${s.host} returned for $h")
                    if (held.any { it === s }) fail(i, "socket handed out twice")
                    if (fresh && reused) fail(i, "fresh=true returned a pooled socket")
                    if (reused) {
                        if (s.closedFlag) fail(i, "closed socket reused")
                        if (s.gen != r.gen) fail(i, "old-generation socket reused (gen ${s.gen} != ${r.gen})")
                        if (s.inShut || s.outShut) fail(i, "shut-down socket reused")
                        if (s.pending > 0) fail(i, "socket with pending bytes reused")
                    }
                    held.add(s) }
                3, 4, 5 -> if (held.isNotEmpty()) { val s = held.removeAt(rnd.nextInt(held.size)); r.pool.giveBack(s.host, s) }
                6 -> r.now.addAndGet(rnd.nextInt(3000).toLong())
                7 -> if (rnd.nextInt(8) == 0) r.now.addAndGet(31_000L)
                8 -> { r.pool.clear(); r.gen++ }
                9 -> if (held.isNotEmpty()) { held[rnd.nextInt(held.size)].apply { if (rnd.nextBoolean()) closedFlag = true else eof = true } }
                10 -> { val c = r.made.filter { !it.closedFlag && it !in held }; if (c.isNotEmpty()) c[rnd.nextInt(c.size)].apply { when (rnd.nextInt(3)) { 0 -> pending = 1 + rnd.nextInt(5); 1 -> eof = true; else -> inShut = true } } }
                11 -> if (held.isNotEmpty()) { held[rnd.nextInt(held.size)].inShut = rnd.nextBoolean() }
            }
            if (i % 64 == 0) { val tot = r.made.count { !it.closedFlag && it !in held }; if (tot > OriginPool.MAX_IDLE_TOTAL) fail(i, "$tot idle sockets in pool (total cap ${OriginPool.MAX_IDLE_TOTAL})") }
            if (i % 64 == 0) for (h in hosts) {
                val inPool = r.made.count { it.host == h && !it.closedFlag && it !in held }
                if (inPool > 8) fail(i, "host $h has $inPool idle sockets in pool (cap 8)")
            }
        }
        /* nothing leaks: after clear() every socket we do not hold is closed */
        r.pool.clear()
        val leaked = r.made.count { !it.closedFlag && it !in held }
        if (leaked != 0) {
            fail(n, "$leaked sockets left open after clear() that no client holds; poolGen=${r.gen} idleCount=${r.pool.idleCount()} made=${r.made.size} held=${held.size}")
            for (s in r.made.filter { !it.closedFlag && it !in held }.take(8)) fails.add("  open: #${r.made.indexOf(s)} host=${s.host} gen=${s.gen} madeAtOp=${s.madeAtOp} pending=${s.pending} eof=${s.eof} inShut=${s.inShut} outShut=${s.outShut} madeBy=${s.madeBy.take(4)}")
        }
        assertTrue("pool invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }
}
