package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* The dribble defense of the browser handshake: a per-read soTimeout never fires on a ClientHello fed one byte at a time
   (each 1-byte read is a fresh, fast read), so the 15 s total deadline is the only thing that ends it - and once the
   deadline task started running, cancel(false) cannot stop it, so the done-flag guard is the only thing keeping it
   off a live socket. Both halves are pinned in flat source form. */
class MitmDeadlinePinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun mitmServeKeepsTheTotalHandshakeDeadlineAndItsGuard() {
        val s = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/MitmSession.kt")
        assertTrue("the whole browser handshake is under one total deadline", s.contains("Watch.closeAfter(handshakeMs.toLong(),client){hsDone.get()}"))
        assertTrue("the deadline task checks the done flag (a running task ignores cancel(false))", s.contains("try{handshakeOrThrow(ssl);hsDone.set(true)}finally{hsKill.cancel(false)}"))
        val g = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/SlowGuards.kt")
        assertTrue("closeAfter evaluates the guard inside the task body", g.contains("ex.schedule({if(!unless())try{s.close()}catch(_:Exception){}}"))
    }
}
