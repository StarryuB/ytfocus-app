package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** 38 mixed EN/VI titles (accented and unaccented): each must match exactly the presets listed, so presets neither block nor keep by accident. */
class PresetCorpusTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val cases = listOf(
        "Học lập trình Python cho người mới bắt đầu" to setOf("code","study"),
        "Hoc lap trinh C++ co ban" to setOf("code","study"),
        "Kotlin Coroutines Explained" to setOf("code"),
        "React vs Vue in 2026" to setOf("code"),
        "Reaction video: my friend tries spicy noodles" to setOf("drama"),
        "Tiếng Anh giao tiếp cho người đi làm" to setOf("study"),
        "Bài giảng Toán 12: Đạo hàm" to setOf("study"),
        "Of course I love pasta! Cooking vlog" to setOf(),
        "The YouTube algorithm explained for creators" to setOf(),
        "Avengers Endgame ending explained" to setOf(),
        "Minecraft survival tập 1" to setOf("games"),
        "Liên Quân Mobile: leo rank" to setOf("games"),
        "Chơi game cả ngày" to setOf("games"),
        "Ngôn ngữ lập trình Rust cho người mới" to setOf("code"),
        "Cách học tiếng Nhật hiệu quả" to setOf("study"),
        "Học tập cùng tôi: study with me 2 giờ" to setOf("study"),
        "Nhạc Lofi chill để học bài" to setOf("study"),
        "Rock concert live 2026" to setOf(),
        "Sốc! Nghệ sĩ bị tố gian lận" to setOf("drama"),
        "Tin nóng hôm nay: giá vàng" to setOf(),
        "Review điện thoại Android mới nhất" to setOf() /* android !phone !dien thoai !review excludes it (43042ef) */,
        "Dọn dẹp nhà cửa cùng tôi" to setOf(),
        "Hướng dẫn nấu phở bò" to setOf(),
        "Linux terminal tips" to setOf("code"),
        "Giải thuật sắp xếp: thuật toán quicksort" to setOf("code"),
        "Developer salary in Vietnam" to setOf(),
        "Dev đi làm: một ngày của lập trình viên" to setOf("code"),
        "Valorant ranked highlights" to setOf("games"),
        "Địa lý Việt Nam: sông ngòi" to setOf(),
        "IELTS Speaking Band 8 tips" to setOf("study"),
        "Prank gone wrong" to setOf("drama"),
        "Học viện cảnh sát: phim hay" to setOf(),
        "Phản ứng của dân mạng về scandal mới" to setOf("drama"),
        "Gitlab vs GitHub" to setOf(),
        "Git rebase tutorial" to setOf("code","study"),
        "Football highlights: gameweek 15" to setOf(),
        "Python Anywhere hosting review" to setOf("code"),
        "Walkthrough: Elden Ring boss" to setOf("games")
    )
    @Test fun presetsMatchExpectedTitles() {
        for ((title, want) in cases) {
            val n = JsonFilter.norm(title)
            val got = Presets.all.filter { p -> p.keywords.any { JsonFilter.Kw(it).matches(n) } }.map { it.id }.toSet()
            assertEquals(title, want, got)
        }
    }
}
