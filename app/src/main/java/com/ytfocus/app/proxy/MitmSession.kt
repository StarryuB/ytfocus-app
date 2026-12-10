package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import java.io.BufferedInputStream
import java.net.Socket
import javax.net.ssl.SSLSocket

/** Time a browser gets to finish its TLS handshake. A client that connects and goes silent must not pin a thread forever. */
internal const val MITM_HANDSHAKE_MS = 15_000

/**
 * Terminate the browser's TLS with a forged leaf for [host] (the CONNECT authority, whatever SNI the client sends)
 * and relay its HTTP/1.1 requests. Throws on a failed or timed-out handshake; the caller closes [client].
 */
internal const val MITM_IDLE_MS = 120_000

/** Forging the leaf failed before any byte of the client's handshake was read, so the connection can still be tunnelled. */
internal class ForgeFailed(cause: Throwable) : Exception(cause.message, cause)

/** The client aborted or failed the TLS handshake (it does not trust our CA). */
internal class MitmHandshakeFailed(cause: Throwable) : Exception(cause.message, cause)

internal fun mitmServe(client: Socket, host: String, certs: Certs, origins: OriginPool, injector: HtmlProcessor, handshakeMs: Int = MITM_HANDSHAKE_MS, idleMs: Int = MITM_IDLE_MS, warmOrigin: Boolean = true, onHandshakeOk: () -> Unit = {}, writeStallMs: Long = MITM_WRITE_STALL_MS) {
    val t0 = System.nanoTime()
    /* the origin connection (TCP + TLS) is opened while the browser's own handshake and the leaf forging run, not after the request arrives */
    if (warmOrigin) origins.warm(host)
    val ctx = try { certs.serverContext(host) } catch (e: Exception) { throw ForgeFailed(e) }
    val t1 = System.nanoTime()
    val ssl = ctx.socketFactory.createSocket(client, host, 443, false) as SSLSocket
    ssl.useClientMode = false
    ssl.enabledProtocols = mitmProtocols(ssl.supportedProtocols)
    ssl.soTimeout = handshakeMs
    /* soTimeout is per read: a ClientHello dribbled one byte at a time would never time out, so the whole handshake gets one deadline */
    /* the deadline task, once running, ignores cancel(false): only this flag keeps it from closing a live socket */
    val hsDone = java.util.concurrent.atomic.AtomicBoolean(false)
    val hsKill = Watch.closeAfter(handshakeMs.toLong(), client) { hsDone.get() }
    try { handshakeOrThrow(ssl); hsDone.set(true) } finally { hsKill.cancel(false) }
    onHandshakeOk()
    /* not 0: a keep-alive connection the browser abandoned would hold its thread forever. Timeout throws, caller closes. */
    ssl.soTimeout = idleMs
    TtfbLog.i("TTFB mitm " + host + " forge=" + String.format(java.util.Locale.US, "%.1f", (t1 - t0) / 1e6) + "ms handshake=" + String.format(java.util.Locale.US, "%.1f", (System.nanoTime() - t1) / 1e6) + "ms")

    ssl.use { s ->
        val cin = BufferedInputStream(s.inputStream)
        /* a browser that stops reading would block a response write for ever (no write timeout): the watchdog closes the raw socket */
        val out = StallGuardOut(s.outputStream, writeStallMs) { try { client.close() } catch (_: Exception) {} }
        Watch.add(out)
        try {
            while (Http1.relay(cin, out, host, origins, injector, setReadTimeout = { ms -> try { s.soTimeout = ms ?: idleMs } catch (_: Exception) {} })) {
                /* keep-alive loop */
            }
        } finally { Watch.remove(out) }
    }
}

/** Only TLS 1.2 and 1.3 face the browser (the platform default may still enable 1.0 and 1.1). No modern protocol available: refuse, never fall back. */
internal fun mitmProtocols(supported: Array<String>): Array<String> {
    val ok = supported.filter { it == "TLSv1.2" || it == "TLSv1.3" }.toTypedArray()
    if (ok.isEmpty()) throw javax.net.ssl.SSLException("no TLS 1.2 or 1.3 available")
    return ok
}

/** True when the browser sent a certificate alert (it does not trust our CA). A dropped socket or a timeout is not one. */
internal fun isCertRejection(e: Throwable): Boolean {
    var t: Throwable? = e; var depth = 0
    while (t != null && depth++ < 6) {
        val m = (t.message ?: "").lowercase()
        if (m.contains("certificate_unknown") || m.contains("unknown_ca") || m.contains("bad_certificate")) return true
        t = t.cause
    }
    return false
}

internal fun handshakeOrThrow(ssl: SSLSocket) {
    try { ssl.startHandshake() } catch (e: javax.net.ssl.SSLException) { throw if (isCertRejection(e)) MitmHandshakeFailed(e) else e }
}
