package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.BufferedInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * JVM-only relay throughput (no Android, loopback, SYNTHETIC bytes). NOT COMPILED, NOT RUN.
 * Skipped unless the environment variable YTF_BENCH is set, so the normal suite never pays for it.
 * Run (one class, coordinator only):  YTF_BENCH=1 ./gradlew :app:testDebugUnitTest --tests 'com.ytfocus.app.proxy.ProxyRelayBenchTest' -i
 * Optional env: YTF_BENCH_MIB (single stream size, default 64), YTF_BENCH_PAR (parallel streams, default 20), YTF_BENCH_PAR_MIB (size of each, default 16),
 *               YTF_BENCH_RUNS (default 3), YTF_BENCH_FLOOR_MBPS (fail below this median, default 0 = report only),
 *               YTF_BENCH_SIZES (comma sizes for the single-stream sweep and the ttfb lines, default "1,16,64").
 * Each case runs RUNS times; the median MB/s (MiB per second of wall time, System.nanoTime) is printed as "BENCH name: median X MiB/s (runs: a, b, c)".
 * The sweep tests print one such line per size; ttfbSweep prints "BENCH ttfb name: median X ms (runs: ...)", the ms from run start
 * to the first byte at the reader (for the relay that includes the origin connect and the answer head).
 * No threshold is pinned in the existing tests (they only print), so the default is report-only; set YTF_BENCH_FLOOR_MBPS to turn a number into a gate.
 * YTF_SLOW_FACTOR scales only the test deadlines (TestTimeoutRule, Slow.ms), never the measured path: a slow-factor sweep (1, 3, 5)
 * must leave the medians unchanged; a drift means machine load, not the factor, moved them.
 * The loopback socket, not the relay, can be the limit: compare the plain-copy "baseline" line first.
 */
class ProxyRelayBenchTest {
    @get:Rule val isolated = IsolatedFilterState()
    @get:Rule val proxyState = ProxyStateRule()

    private fun env(k: String, d: Long) = System.getenv(k)?.toLongOrNull() ?: d
    private val MIB = 1024L * 1024
    private val runs = env("YTF_BENCH_RUNS", 3).toInt()
    private val floor = env("YTF_BENCH_FLOOR_MBPS", 0)

    private class Pair2(val a: Socket, val b: Socket)
    /* soTimeout on every loopback socket: a stalled flow must fail with SocketTimeoutException, never block a read for ever */
    private fun loop(): Pair2 = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { ss ->
        val a = Socket(InetAddress.getByName("127.0.0.1"), ss.localPort); val b = ss.accept()
        a.soTimeout = 10_000; b.soTimeout = 10_000
        Pair2(a, b)
    }
    private fun drain(i: InputStream, n: Long, onFirst: () -> Unit = {}): Long { val buf = ByteArray(256 * 1024); var t = 0L; var seen = false; while (t < n) { val r = i.read(buf); if (r < 0) break; if (!seen) { seen = true; onFirst() }; t += r }; return t }
    private fun closeAll(vararg s: Socket) = s.forEach { try { it.close() } catch (_: Exception) {} }

    private fun report(name: String, mibPerRun: Double, secs: List<Double>) {
        val rates = secs.map { mibPerRun / it }.sorted(); val med = rates[rates.size / 2]
        println("BENCH $name: median %.1f MiB/s (runs: %s)".format(med, secs.joinToString(", ") { "%.1f".format(mibPerRun / it) }))
        if (floor > 0) assertTrue("$name median %.1f MiB/s is under the floor $floor".format(med), med >= floor)
    }
    private fun reportMs(name: String, vals: List<Double>) {
        val s = vals.sorted(); val med = s[s.size / 2]
        println("BENCH $name: median %.1f ms (runs: %s)".format(med, vals.joinToString(", ") { "%.1f".format(it) }))
    }
    private fun <T> median(block: () -> Double): List<Double> = (1..runs).map { block() }

    /* one run = n parallel flows of size bytes each; returns wall seconds; ttfbMs[0], when given, is the ms from run start to the first byte at reader 0 */
    private fun tunnelRun(n: Int, size: Long, ttfbMs: DoubleArray? = null): Double {
        val payload = ByteArray(256 * 1024) { (it * 31).toByte() }
        val pairs = (0 until n).map { Triple(loop(), loop(), 0) }   /* browser side, origin side */
        val tunnels = pairs.map { (br, og, _) -> thread(isDaemon = true) { Tunnel.run(br.b, br.b.getInputStream(), og.b) } }
        val writers = pairs.map { (_, og, _) -> thread(isDaemon = true) { try { var left = size; val o = og.a.getOutputStream(); while (left > 0) { val k = minOf(left, payload.size.toLong()).toInt(); o.write(payload, 0, k); left -= k }; o.flush() } catch (_: Exception) {} finally { try { og.a.shutdownOutput() } catch (_: Exception) {} } } }
        val got = LongArray(n)
        val first = LongArray(n)
        val t0 = System.nanoTime()
        val readers = pairs.mapIndexed { i, (br, _, _) -> thread(isDaemon = true) { got[i] = drain(BufferedInputStream(br.a.getInputStream(), 256 * 1024), size) { first[i] = System.nanoTime() } } }
        readers.forEachIndexed { i, r ->
            r.join(60_000)
            if (r.isAlive) { closeAll(pairs[i].first.a, pairs[i].first.b, pairs[i].second.a, pairs[i].second.b); r.join(5_000); fail("flow $i stalled: ${got[i]}/$size bytes after 60 s") }
        }
        val secs = (System.nanoTime() - t0) / 1e9
        writers.forEach { it.join(5000) }
        for (i in 0 until n) assertEquals("flow $i delivered", size, got[i])
        if (ttfbMs != null) ttfbMs[0] = if (first[0] != 0L) (first[0] - t0) / 1e6 else Double.NaN
        pairs.forEach { (br, og, _) -> closeAll(br.a, br.b, og.a, og.b) }
        tunnels.forEach { it.join(15_000) }
        return secs
    }

    /* the same bytes without the proxy: one socket pair, so the loopback limit is known */
    private fun baselineRun(size: Long): Double {
        val p = loop(); val payload = ByteArray(256 * 1024)
        val w = thread(isDaemon = true) { try { var left = size; val o = p.b.getOutputStream(); while (left > 0) { val k = minOf(left, payload.size.toLong()).toInt(); o.write(payload, 0, k); left -= k }; o.flush() } catch (_: Exception) {} finally { try { p.b.shutdownOutput() } catch (_: Exception) {} } }
        val t0 = System.nanoTime(); val got = drain(p.a.getInputStream(), size); val secs = (System.nanoTime() - t0) / 1e9
        w.join(5000); closeAll(p.a, p.b); assertEquals(size, got); return secs
    }

    /* Http1.relay of a streamed body (octet-stream over the rewrite cap, so it takes the streamed path) into a loopback socket that is drained */
    private fun relayRun(n: Int, size: Long, ttfbMs: DoubleArray? = null): Double {
        val body = ByteArray(size.toInt()) { (it * 31).toByte() }
        val req = "GET /youtubei/v1/browse HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
        FakeTlsOrigin { s, _, _ -> FakeTlsOrigin.respond(s, "application/octet-stream", body) }.use { o ->
            val pool = o.pool()
            val clients = (0 until n).map { loop() }
            val got = LongArray(n)
            val first = LongArray(n)
            val t0 = System.nanoTime()
            val relays = clients.map { c -> thread(isDaemon = true) { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), c.b.getOutputStream(), "www.youtube.com", pool, com.ytfocus.app.inject.HtmlProcessor { h, _, _ -> h }) } catch (_: Exception) {} finally { try { c.b.shutdownOutput() } catch (_: Exception) {} } } }
            val readers = clients.mapIndexed { i, c -> thread(isDaemon = true) { got[i] = drain(BufferedInputStream(c.a.getInputStream(), 256 * 1024), Long.MAX_VALUE) { first[i] = System.nanoTime() } } }
            readers.forEachIndexed { i, r ->
                r.join(60_000)
                if (r.isAlive) { closeAll(clients[i].a, clients[i].b); r.join(5_000); fail("client $i stalled: ${got[i]} bytes after 60 s") }
            }
            val secs = (System.nanoTime() - t0) / 1e9
            relays.forEach { it.join(5000) }
            for (i in 0 until n) assertTrue("client $i got the body (${got[i]} bytes)", got[i] >= size)   /* head bytes come on top */
            if (ttfbMs != null) ttfbMs[0] = if (first[0] != 0L) (first[0] - t0) / 1e6 else Double.NaN
            clients.forEach { closeAll(it.a, it.b) }
            return secs
        }
    }

    /* one test per case: the proxy state rules put a 120 s deadline on each test, so a case must fit in it (3 runs of 64 MiB or 20 x 16 MiB are seconds on loopback) */
    private fun gate() = assumeTrue("set YTF_BENCH=1 to run", System.getenv("YTF_BENCH") != null)
    private val one get() = env("YTF_BENCH_MIB", 64)
    private val par get() = env("YTF_BENCH_PAR", 20).toInt()
    private val parMib get() = env("YTF_BENCH_PAR_MIB", 16)
    private val sizes: List<Long> get() = (System.getenv("YTF_BENCH_SIZES") ?: "1,16,64").split(',').mapNotNull { it.trim().toLongOrNull() }.filter { it > 0 }.ifEmpty { listOf(1L, 16L, 64L) }

    @Test fun baselineLoopback() { gate(); report("baseline loopback 1x${one}MiB", one.toDouble(), median<Double> { baselineRun(one * MIB) }) }
    @Test fun tunnelSingle() { gate(); report("Tunnel 1x${one}MiB", one.toDouble(), median<Double> { tunnelRun(1, one * MIB) }) }
    @Test fun tunnelParallel() { gate(); report("Tunnel ${par}x${parMib}MiB (aggregate)", (par * parMib).toDouble(), median<Double> { tunnelRun(par, parMib * MIB) }) }
    @Test fun relaySingle() { gate(); report("Http1.relay 1x${one}MiB", one.toDouble(), median<Double> { relayRun(1, one * MIB) }) }
    @Test fun relayParallel() { gate(); report("Http1.relay ${par}x${parMib}MiB (aggregate)", (par * parMib).toDouble(), median<Double> { relayRun(par, parMib * MIB) }) }
    @Test fun tunnelSingleSweep() { gate(); for (sz in sizes) report("Tunnel sweep 1x${sz}MiB", sz.toDouble(), median<Double> { tunnelRun(1, sz * MIB) }) }
    @Test fun relaySingleSweep() { gate(); for (sz in sizes) report("Http1.relay sweep 1x${sz}MiB", sz.toDouble(), median<Double> { relayRun(1, sz * MIB) }) }
    @Test fun ttfbSweep() {
        gate()
        for (sz in sizes) {
            val h = DoubleArray(1)
            reportMs("ttfb Tunnel 1x${sz}MiB", (1..runs).map { tunnelRun(1, sz * MIB, h); h[0] })
            reportMs("ttfb Http1.relay 1x${sz}MiB", (1..runs).map { relayRun(1, sz * MIB, h); h[0] })
        }
    }
}
