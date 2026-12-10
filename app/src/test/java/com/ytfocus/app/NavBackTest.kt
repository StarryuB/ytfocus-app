package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/back-stack. The certificate page can be opened from Home and from Status; Back (and its arrow) always went to Home, so a user who came
 * from Status lost their place. RED: NavBack does not exist. NOT RUN (no gradle by instruction).
 */
class NavBackTest {
    @get:org.junit.Rule val testTimeout = TestTimeoutRule()

    @Test fun certGoesBackToWhereItWasOpenedFrom() {
        assertEquals("status", NavBack.target("cert", certFrom = "status"))
        assertEquals("home", NavBack.target("cert", certFrom = "home"))
    }
    @Test fun otherPagesKeepTheirParent() {
        assertEquals("topics", NavBack.target("topic", certFrom = "status"))
        for (s in listOf("status", "blocks", "topics", "keywords", "settings", "home")) assertEquals("home", NavBack.target(s, certFrom = "status"))
    }
    @Test fun onlyStatusAndHomeAreValidCertParents() {
        assertEquals("home", NavBack.target("cert", certFrom = "setup"))
        assertEquals("home", NavBack.target("cert", certFrom = ""))
    }
    @Test fun mainActivityUsesIt() {
        val f = java.io.File("src/main/java/com/ytfocus/app/MainActivity.kt").let { if (it.exists()) it else java.io.File("app/src/main/java/com/ytfocus/app/MainActivity.kt") }
        val s = f.readText()
        assertTrue(s.contains("NavBack.target(screen, certFrom, topicsFrom)"))
        assertTrue(s.contains("certFrom = \"status\""))
        assertTrue(s.contains("CertScreen(back = { screen = NavBack.target(\"cert\", certFrom) })"))
    }
}
