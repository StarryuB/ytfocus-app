package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom

/* RFC 5280 ub-common-name is 64: a host longer than that (a valid DNS name is up to 253) must still get a leaf. The SAN carries the full name. */
class LongHostLeafTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun hostLongerThan64CharsStillGetsALeafWithTheFullSan() {
        val d = java.nio.file.Files.createTempDirectory("ytf").toFile()
        val ca = generateCa(d, java.io.File(d, "k"), java.io.File(d, "c"))
        val host = "x".repeat(60) + ".studio.youtube.com"
        assertTrue(host.length > 64)
        val (_, leaf) = forgeLeaf(ca.cert, ca.key, host, SecureRandom())
        assertTrue(leaf.subjectAlternativeNames.any { it[1] == host })
        leaf.verify(ca.cert.publicKey)
    }
}
