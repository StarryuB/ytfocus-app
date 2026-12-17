package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** values-vi/strings.xml keeps one word per idea, one way of addressing the reader, curly quotes and short buttons (docs/vi-proposals.md section M lists what is still open). */
class ViStringsConsistencyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val all: Map<String, String> get() {
        val x = file("src/main/res/values-vi/strings.xml")
        val one = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(x).map { it.groupValues[1] to it.groupValues[2] }
        val many = Regex("<plurals name=\"([^\"]+)\">(.*?)</plurals>", RegexOption.DOT_MATCHES_ALL).findAll(x).flatMap { m -> Regex("<item[^>]*>(.*?)</item>").findAll(m.groupValues[2]).mapIndexed { i, it -> "${m.groupValues[1]}.$i" to it.groupValues[1] } }
        return (one + many).toMap()
    }

    @Test fun oneWordPerIdea() {
        assertTrue(all.size >= 190)
        for ((k, v) in all) assertTrue("$k: $v", !Regex("(?<!\\w)(bấm|nhấn|nhấp|app|website)(?!\\w)|trang web|chứng nhận|khoá|hoá|toá|[Hh]oá").containsMatchIn(v))
        assertEquals(listOf("t_hideChat"), all.filter { Regex("(?<!\\w)chat(?!\\w)").containsMatchIn(it.value) }.keys.toList())
    }

    @Test fun oneWayOfAddressingTheReader() {
        for ((k, v) in all) assertTrue("$k: $v", !Regex("(?<!\\w)(anh|chị|em|mình|tôi|quý)(?!\\w)").containsMatchIn(v))
        assertEquals(setOf("cert_body", "setup_b1", "home_notifications_off", "home_cert_expiring.0", "topics_full"), all.filter { Regex("(?<!\\w)[Bb]ạn(?!\\w)").containsMatchIn(it.value) }.keys)
    }

    @Test fun hayAndChamAreNotMixed() {
        val hay = all.filter { Regex("(?<!\\w)[Hh]ãy(?!\\w)").containsMatchIn(it.value) }
        assertEquals(9, hay.size)
        for ((k, v) in hay) assertTrue("$k mixes Hãy and Chạm: $v", !v.contains("Chạm"))
        assertEquals(12, all.filter { it.value.contains("Chạm") }.size)
    }

    @Test fun quotesAreCurlyAndButtonsAreShort() {
        for ((k, v) in all) assertTrue("$k has a straight quote: $v", !v.replace("\\\"", "\"").replace("\\'", "'").let { it.contains('"') || it.contains('\'') })
        for (k in listOf("start_filter", "stop_filter", "stop_vpn", "cert_install", "setup_allow", "setup_open_settings", "setup_start", "setup_finish", "setup_skip", "topics_add", "topic_delete", "topic_undo", "vpn_try_again", "retry_action", "cert_reinstall", "browser_get", "setup_vpn_settings", "setup_allow_unrestricted", "stop_in_vpn_settings", "back_label"))
            assertTrue("$k too long: ${all[k]}", all[k]!!.length <= 21)
    }
}
