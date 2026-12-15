package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * README states the profile model and the Incognito answer: the filter covers only the
 * user or profile YTFocus is installed in (a work profile, a second Android user, Private Space and
 * dual-app clones are outside it), and Incognito tabs are filtered like normal tabs.
 * RED: the README lines named only the work profile and said nothing about Incognito. NOT run.
 */
class ReadmeProfileModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun f(name: String) = listOf(File(name), File("../$name"), File("app/$name")).first { it.isFile }.readText()

    @Test fun profileModelIsStated() {
        for (n in listOf("work profile", "second Android user", "Private Space", "dual-app clone")) assertTrue("README.md: $n", f("docs/GUIDE.md").contains(n))
    }
    @Test fun incognitoIsStated() {
        assertTrue(f("docs/GUIDE.md").contains("Incognito tabs are filtered"))
    }
}
