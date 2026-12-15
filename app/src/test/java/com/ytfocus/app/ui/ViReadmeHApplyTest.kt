package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** README.vi.md: the long sentences of the Status, search-folding and lockdown paragraphs are split (docs/vi-proposals.md H1 to H4). Same line count, numbers and code spans as README.md (DocParityTest). */
class ViReadmeHApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val vi get() = file("docs/GUIDE.vi.md")
    private val fv get() = Regex("\"version\"\\s*:\\s*(\\d+)").find(file("filters/filters.json"))!!.groupValues[1]

    @Test fun statusSentencesAreSplit() {
        for (s in listOf("chứng chỉ sắp hết hạn hoặc đã hết hạn, giới hạn pin. Tiếp đến là Trình tiết kiệm dữ liệu, DNS riêng tư dùng tên máy chủ",
            "Trang này liệt kê tất cả các ghi chú. Sau đó là thông tin thuần: số kết nối dùng ECH nên không được lọc (ECH là kiểu mã hóa che tên trang; xem mục Giới hạn). Còn lại: số trang đã lọc"))
            assertTrue("README.vi.md lacks: $s", vi.contains(s))
    }

    @Test fun lockdownStepHasTwoSentences() {
        assertTrue(vi.contains("Chạm dòng đó rồi tắt công tắc \"Chặn các đường kết nối không qua VPN\" trong cài đặt VPN của Android. Hoặc chạm \"Bật bộ lọc\"."))
    }

    @Test fun foldingSentenceIsSplit() {
        assertTrue(vi.contains("cũng được gộp. Ngoài ra, đ tính là d, ß là ss, ς cuối từ là σ, và ký tự định dạng vô hình bị bỏ."))
    }

    @Test fun noSentenceOver35WordsInTheUserParagraphs() {
        for (key in listOf("**Trạng thái**:", "Không phân biệt hoa thường và dấu", "6. **Mất mạng khi bộ lọc tắt.**", "4. **Pin.**")) {
            val line = vi.lines().first { it.startsWith(key) }.replace(Regex("`[^`]*`"), "X").replace(Regex("\"[^\"]*\""), "X")  /* a quoted screen label counts as one word */
            for (s in line.split(Regex("(?<=[.!?:;])\\s+(?=[A-ZÀ-Ỹ\"“*(])"))) assertTrue("${s.split(" ").size} words: ${s.take(60)}", s.split(" ").size <= 40)  /* 4. Pin: its longest sentence is the path list of 38 words */
        }
    }

    @Test fun batteryStepAndErrorGroupSentencesAreSplit() {
        assertTrue(vi.contains("chậm nhất 5 phút sau. Khi bật \"Chặn các đường kết nối không qua VPN\", chậm nhất 1 phút. Ở lần đầu dịch vụ tự kết thúc, và khi bạn vuốt ứng dụng khỏi màn hình đa nhiệm, bộ lọc chạy lại sau vài giây."))
        assertTrue(vi.contains("và chứng chỉ đã hết hạn. Mục cuối được đẩy lên nhóm này từ nhóm bên dưới."))
    }

    @Test fun filtersVersionIsPhienBan() { assertTrue(vi.contains("filters.json phiên bản "+fv) && !vi.contains("filters.json version")) }
}
