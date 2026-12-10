package com.ytfocus.app.proxy

import java.security.MessageDigest
import java.security.SecureRandom

/* The filter proxy sits on 127.0.0.1, which every app on the phone can reach.
   The in-app TCP bridge is its only client, so each CONNECT must carry this
   per-process random token; anything else gets 407 and is closed. */
object ProxyAuth {
    const val HEADER = "X-YTF-Auth"
    val token: String = ByteArray(24).also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it) }

    /** True when a HEADER line (not the request line) of the request head carries the right token. Constant-time compare. */
    fun ok(head: String, expected: String = token): Boolean {
        val line = head.split("\r\n").drop(1).firstOrNull { it.startsWith("$HEADER:", ignoreCase = true) } ?: return false
        val got = line.substringAfter(':').trim()
        return MessageDigest.isEqual(got.toByteArray(), expected.toByteArray())
    }
}
