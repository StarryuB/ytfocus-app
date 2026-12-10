package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* Source test: the tun must not let an app side-step it. Builder.allowBypass lets apps use
   bindProcessToNetwork to leave the VPN (developer.android.com VpnService.Builder#allowBypass);
   nothing in YTFocus needs that, so the call must not be present (comments excluded). */
class BypassTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun serviceDoesNotCallAllowBypass() {
        val src = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readLines()
            .filterNot { it.trim().startsWith("/*") || it.trim().startsWith("*") || it.trim().startsWith("//") }
            .joinToString("\n")
        assertFalse(src.contains("allowBypass("))
    }
}
