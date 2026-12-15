package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The guide names the Reset filter list row and the two alert titles exactly as strings.xml spells them. */
class ReadmeStringSyncTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun s(dir: String, k: String) = Regex("name=\"$k\">(.*?)</string>").find(file("src/main/res/$dir/strings.xml"))!!.groupValues[1]

    @Test fun readmesUseTheRealStrings() {
        for ((readme, dir) in listOf("docs/GUIDE.md" to "values")) {
            val r = file(readme)
            for (k in listOf("reset_filters", "alert_stopped_title", "alert_noalarm_title")) assertTrue("$readme does not name $k: ${s(dir, k)}", r.contains(s(dir, k)))
        }
    }

}
