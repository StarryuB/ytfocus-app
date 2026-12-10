package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class PresetsTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun feed(vararg v: String) = """{"contents":[""" + v.joinToString(",") {
        """{"videoRenderer":{"title":{"runs":[{"text":"$it"}]},"ownerText":{"runs":[{"text":"c"}]}}}"""
    } + "]}"
    private fun kept(id: String, vararg titles: String): List<String> {
        val p = Presets.all.first { it.id == id }
        FilterConfig.update(Topics.compile(Config(hideShorts = false, hideMixes = false, hidePlaylist = false), listOf(Topic(id, p.show, true, p.keywords))))
        val a = JSONObject(JsonFilter.process(feed(*titles))).getJSONArray("contents")
        return (0 until a.length()).map { a.getJSONObject(it).getJSONObject("videoRenderer").getJSONObject("title").getJSONArray("runs").getJSONObject(0).getString("text") }
    }
    @Test fun codeKeepsProgrammingOnly() {
        assertEquals(listOf("Học Lập Trình Kotlin cơ bản", "Python tutorial"),
            kept("code", "Học Lập Trình Kotlin cơ bản", "Mèo con dễ thương", "Python tutorial", "New device review"))
    }
    @Test fun gamesHidesGames() {
        assertEquals(listOf("Nấu ăn", "Video liên quan hôm nay", "Tin liên quan đến vụ án"),
            kept("games", "Minecraft tập 1", "Nấu ăn", "Liên Quân Mobile mùa mới", "Liên Minh Huyền Thoại: meta mới", "Video liên quan hôm nay", "Tin liên quan đến vụ án"))
    }
    @Test fun gamesKeepsSlangLol() {
        assertEquals(listOf("LOL that was funny"), kept("games", "LOL that was funny"))
    }
    @Test fun dramaHidesDramaKeepsLookAlikes() {
        val keep = listOf("Sóc Trăng du lịch", "Soccer highlights", "Social media tips", "Socket programming", "Chăm sóc da mùa đông", "Sóc nâu ăn hạt dẻ")
        assertEquals(keep, kept("drama", *(keep + listOf("SỐC: sự thật vụ việc", "Drama alert: couple exposes ex", "Gây sốc: bóc phốt", "K-drama OST playlist", "Phim drama Hàn Quốc hay")).toTypedArray()))
    }
    @Test fun gamesKeepsFootballFifa() {
        assertEquals(listOf("FIFA World Cup 2026 highlights"), kept("games", "FIFA World Cup 2026 highlights", "FIFA 24 career mode"))
    }
    @Test fun codeKeepsAndroidDevNotPhoneReviews() {
        assertEquals(listOf("Android Studio tutorial"), kept("code", "Review điện thoại Android mới", "Android Studio tutorial", "Android phone vs iPhone camera test"))
    }
    @Test fun studyKeepsLessonsOnly() {
        assertEquals(listOf("Bài giảng toán lớp 9"), kept("study", "Bài giảng toán lớp 9", "Học viện Cảnh sát", "Mèo con dễ thương", "Vật lý trị liệu đau lưng"))
    }
}
