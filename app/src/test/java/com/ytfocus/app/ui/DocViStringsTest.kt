package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Vietnamese docs quote the app's own Vietnamese words: every quoted phrase with Vietnamese letters is a values-vi string, or one of the few listed exceptions. */
class DocViStringsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val xml = file("src/main/res/values-vi/strings.xml")
    private fun norm(s: String) = s.replace(Regex("""%\d?\$?[ds]"""), "N").replace(Regex("""\s+"""), " ").trim()
    private val strings: List<String> = Regex("""<(?:string|item)[^>]*>(.*?)</(?:string|item)>""", RegexOption.DOT_MATCHES_ALL).findAll(xml)
        .map { it.groupValues[1].replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n") }.toList()
    private val known = strings.flatMap { listOf(norm(it), norm(it.replace("%1\$d", "2000").replace("%2\$d", "200"))) }.toSet()
    private val diacritics = Regex("[ăâđêôơưàáạảãèéẹẻẽìíịỉĩòóọỏõùúụủũỳýỵỷỹ]", RegexOption.IGNORE_CASE)
    /** Not app strings: Android's own switch name, the page text injection.js shows, the checklist's meta phrases, and the short name of a switch. */
    private val exceptions = setOf("Chặn các đường kết nối không qua VPN", "Sử dụng nhà cung cấp dịch vụ hiện tại của bạn", "Video không khả dụng", "Kết quả đã bị ẩn", "không có địa chỉ", "chưa kiểm chứng", "Kết quả không liên quan", "bước N trên 3", "Bước N trong 3", "Bước 2 trong 3")

    @Test fun everyQuotedViewPhraseIsAnAppString() {
        for (p in listOf("README.vi.md", "docs/RELEASE_NOTES_1.0.vi.md", "docs/RC_CHECKLIST.vi.md")) file(p).lines().forEachIndexed { i, raw ->
            val line = raw.replace(Regex("`[^`]*`"), "")
            for (m in Regex("\"([^\"]+)\"").findAll(line)) {
                val q = norm(m.groupValues[1].replace("<tên>", "%1\$s")).trimEnd('.', ':')
                if (q.length < 4 || !diacritics.containsMatchIn(q) || q in exceptions) continue
                assertTrue("$p:${i + 1}: \"$q\" is not a values-vi string", known.any { q == it || q == it.trimEnd('.') || q in it })
            }
        }
    }

    @Test fun deletedAndUndoNotesAreAsTheAppSaysThem() {
        val fmt = Regex("""name="topic_deleted">(.*?)</string>""").find(xml)!!.groupValues[1]
        assertTrue(fmt == "Đã xóa %1\$s")
        val c = file("docs/RC_CHECKLIST.vi.md")
        assertTrue("Đã xóa <tên>" in c && "Đã xóa:" !in c)
    }

    @Test fun videoUnavailablePageTextIsInTheScript() {
        assertTrue(file("src/main/assets/injection.js").contains("Video không khả dụng"))
    }

    @Test fun resultsHiddenNoticeTextIsInTheScript() {
        assertTrue(file("src/main/assets/injection.js").contains("vi ? 'Kết quả đã bị ẩn' : 'Results hidden'"))
    }
}
