package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* A CA that is replaced while the proxy runs (the old one expired, or its files were rewritten) makes every earlier handshake rejection stale:
   they were judged against the old CA. A pause tripped by them must end, or the host stays passed through blind for up to 60 minutes. */
class CertsCaChangeClearsPolicyTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun tmp() = File.createTempFile("ytfcachg", "").let { it.delete(); it.mkdirs(); it }
    private val h = "www.youtube.com"

    @Test fun newCaEndsThePauseTrippedByTheOldOne() {
        val d1 = tmp(); val d2 = tmp()
        val old = generateCa(d1, File(d1, "k"), File(d1, "c"))
        val fresh = generateCa(d2, File(d2, "k"), File(d2, "c"))
        var cur = old
        val certs = Certs(old, source = { cur })
        val p = MitmFailPolicy()
        val saved = CaTrustState.policy
        CaTrustState.policy = p
        try {
            val now = System.currentTimeMillis()
            repeat(3) { p.recordHandshakeFailure(h, now) }
            assertTrue("setup: three rejections must pause the host", p.shouldTunnel(h, now))
            cur = fresh
            certs.serverContext(h)   /* the forge notices the new CA */
            assertFalse("the pause from the old CA is still on", p.shouldTunnel(h, now))
            assertTrue(p.tunnelledHosts(now).isEmpty())
        } finally { CaTrustState.policy = saved }
    }

    @Test fun sameCaKeepsThePause() {
        val d1 = tmp()
        val m = generateCa(d1, File(d1, "k"), File(d1, "c"))
        val certs = Certs(m, source = { m })
        val p = MitmFailPolicy()
        val saved = CaTrustState.policy
        CaTrustState.policy = p
        try {
            val now = System.currentTimeMillis()
            repeat(3) { p.recordHandshakeFailure(h, now) }
            certs.serverContext(h)
            assertTrue("an unchanged CA must not end a pause", p.shouldTunnel(h, now))
        } finally { CaTrustState.policy = saved }
    }
}
