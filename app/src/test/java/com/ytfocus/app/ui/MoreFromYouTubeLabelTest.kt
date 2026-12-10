package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Settings labels stay compact (no helper text in the label): the label is just the YouTube section name. */
class MoreFromYouTubeLabelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun label(dir: String): String =
        Regex("<string name=\"t_hideMoreFromYouTube\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .find(File("src/main/res/$dir/strings.xml").readText())!!.groupValues[1]

    @Test fun englishLabelIsCompact() { val l = label("values"); assertTrue(l, l.contains("More from YouTube") && !l.contains("(") && l.length <= 40) }
    @Test fun vietnameseLabelIsCompact() { val l = label("values-vi"); assertTrue(l, l.contains("Thêm từ YouTube") && !l.contains("(") && l.length <= 40) }
}
