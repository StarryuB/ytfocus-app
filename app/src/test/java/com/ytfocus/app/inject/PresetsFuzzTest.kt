package com.ytfocus.app.inject

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** lane/fuzz-ytf, critic #26 (Vietnamese preset false positives). SYNTHETIC titles. Written, NOT yet run (gradle paused). */
class PresetsFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun hides(id: String, title: String): Boolean {
        val p = Presets.builtin.first { it.id == id }
        val t = JsonFilter.norm(title)
        return p.keywords.map { JsonFilter.Kw(it) }.any { it.phrase.isNotEmpty() && it.matches(t) }
    }
    @Test fun gamesNoLongerHidesCommonPhraseLienQuan() {
        assertFalse(hides("games", "Những điều liên quan đến thuế thu nhập"))
        assertFalse(hides("games", "Tin tức liên quan"))
    }
    @Test fun gamesStillHidesLienQuanMobile() {
        assertTrue(hides("games", "Liên Quân Mobile mùa mới"))
        assertTrue(hides("games", "Highlight liên quân mobile"))
    }
    @Test fun dramaNoLongerHidesTitlesStartingWithSoc() {
        for (t in listOf("Sóc Trăng du lịch", "soccer highlights", "social media tips", "socket programming")) assertFalse(t, hides("drama", t))
    }
    @Test fun dramaStillHidesDramaScandalPrank() {
        for (t in listOf("Drama showbiz hôm nay", "Scandal lớn", "Prank bạn thân", "Phản ứng gay gắt phan ung")) assertTrue(t, hides("drama", t))
    }
    @Test fun dramaWordDoesNotHideMelodrama() {
        for (t in listOf("Melodrama explained: why it works", "Melodrama movie review", "Melodramatic piano cover")) assertFalse(t, hides("drama", t))
        assertTrue(hides("drama", "Reality TV dramas ranked"))
    }
    @Test fun ambiguousPresetWordsKeepTheirTopicOnly() {
        for ((id, t) in listOf("code" to "Java coffee beans from Indonesia", "code" to "Minecraft Java Edition survival #java", "code" to "Dart board game night",
            "code" to "Monty Python best sketches", "code" to "Python snake rescued in Florida", "games" to "Walkthrough of my new apartment",
            "games" to "Hotel room walkthrough and tour", "games" to "Hades and Persephone: Greek mythology explained", "drama" to "Exposed wiring danger in old houses")) assertFalse(t, hides(id, t))
        for ((id, t) in listOf("code" to "Java tutorial for beginners", "code" to "Dart programming language tutorial", "code" to "Python tutorial for beginners",
            "games" to "Elden Ring boss walkthrough", "games" to "Hades best build guide", "drama" to "Exposed: the YouTuber who lied to fans")) assertTrue(t, hides(id, t))
    }
    @Test fun dramaKeepsKDramaHiddenByDesign() { assertTrue(hides("drama", "K-drama hay nhất 2026")) }
    @Test fun studyHidesHocButNotVienOrDuong() {
        assertTrue(hides("study", "Học tiếng Anh cơ bản"))
        assertFalse(hides("study", "Học viện Cảnh sát"))
        assertFalse(hides("study", "Học đường tuổi 17"))
    }
    @Test fun studyHidesExamAndLectureTitlesWithOrWithoutAccents() {
        for (t in listOf("Ôn thi THPT quốc gia", "on thi dai hoc", "Bài giảng Toán 12", "Full course Python", "IELTS 7.0 tips")) assertTrue(t, hides("study", t))
    }
}
