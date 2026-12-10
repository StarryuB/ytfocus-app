package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Final read of README.vi.md as a 16-year-old: the sentences over 35 words are listed in docs/vi-proposals.md section H (no README change yet: the merged README is not on origin). */
class ViReadmeFinalReadTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()

    @Test fun sectionHListsTheLongSentences() {
        val p = file("docs/vi-proposals.md")
        val h = p.substring(p.indexOf("## H. Đọc README.vi.md lần cuối"))
        for (k in listOf("H1.", "H2.", "H3.", "H4.", "H5.")) assertTrue("missing $k", h.contains("| ${k.trimEnd('.')} |") || h.contains(k))
        assertTrue(h.contains("chưa có bản README ghép") && h.contains("không sửa README.vi.md"))
    }
}
