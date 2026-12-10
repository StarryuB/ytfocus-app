package com.ytfocus.app.proxy

/** Body of a relayed answer as the browser would see it: de-chunked when the relay answered with Transfer-Encoding: chunked (HTML streamed head-first), else the bytes after the head. */
internal fun clientBody(bytes: ByteArray): ByteArray {
    val s = String(bytes, Charsets.ISO_8859_1)
    val i = s.indexOf("\r\n\r\n")
    if (i < 0) return ByteArray(0)
    var p = i + 4
    if (!s.substring(0, i).contains("Transfer-Encoding: chunked", true)) return bytes.copyOfRange(p, bytes.size)
    val out = java.io.ByteArrayOutputStream()
    while (true) {
        val e = s.indexOf("\r\n", p); if (e < 0) break
        val n = s.substring(p, e).trim().toInt(16); p = e + 2
        if (n == 0) break
        out.write(bytes, p, n); p += n + 2
    }
    return out.toByteArray()
}
internal fun clientIsChunked(bytes: ByteArray): Boolean = String(bytes, Charsets.ISO_8859_1).substringBefore("\r\n\r\n").contains("Transfer-Encoding: chunked", true)
