package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Vietnamese wording rules on top of the key/placeholder parity tests: one term per thing, one quote style, narrow rows stay short. */
class ViTerminologyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(dir: String) = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }.readText()
    private fun load(dir: String) = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).findAll(file(dir)).associate { it.groupValues[1] to it.groupValues[2] }
    private val en = load("values")
    private val vi = load("values-vi")

    @Test fun viUsesCurlyQuotesOnly() {
        val bad = vi.filter { it.value.contains("\\\"") }.keys
        assertTrue("straight quotes in vi: $bad", bad.isEmpty())
    }

    /** Keyword is "từ khóa" everywhere (not "từ khoá"); the Vietnamese tone mark sits on the o in every "hóa/khóa/xóa/mã hóa". */
    @Test fun oneToneMarkSpelling() {
        val bad = vi.filter { Regex("""(kho|ho|xo|ngo)á|\bkhoá|\bhoá""", RegexOption.IGNORE_CASE).containsMatchIn(it.value) || it.value.contains("khoá") || it.value.contains("hoá") || it.value.contains("xoá") }.keys
        assertTrue("write khóa/hóa/xóa: $bad", bad.isEmpty())
    }

    @Test fun appIsUngDung() {
        val bad = vi.filter { it.key != "app_name" && Regex("""\bapp\b""", RegexOption.IGNORE_CASE).containsMatchIn(it.value) }.keys
        assertTrue("write 'ứng dụng', not 'app': $bad", bad.isEmpty())
    }

    @Test fun dataSaverIsTrinhTietKiemDuLieu() {
        for ((k, v) in vi) for (m in Regex("""tiết kiệm dữ liệu""", RegexOption.IGNORE_CASE).findAll(v))
            assertTrue("$k: 'tiết kiệm dữ liệu' must be 'Trình tiết kiệm dữ liệu'", v.substring(0, m.range.first).endsWith("Trình ") || v.substring(0, m.range.first).endsWith("trình "))
    }

    @Test fun certificateScreenIsTrang() =
        assertTrue(vi.none { it.value.contains("màn Chứng chỉ") || it.value.contains("màn hình Chứng chỉ") })

    @Test fun filterVersusFilterList() {
        assertEquals("Danh sách lọc", vi.getValue("filters_title"))
        assertTrue("the Status row is titled Danh sách lọc, its note must not repeat 'bộ lọc'", !vi.getValue("attn_filters_failed").contains("bộ lọc"))
        assertTrue("EN note must not repeat 'Filter list'", !en.getValue("attn_filters_failed").contains("Filter list"))
    }

    @Test fun narrowRowsStayWithinThirtyPercentOfEnglish() {
        val bad = en.filter { (k, e) -> k != "attn_data_saver" /* VI must say 'có thể' like EN 'may'; Trình tiết kiệm dữ liệu is fixed by the terminology table */ && e.length <= 100 && vi.getValue(k).length > 24 && vi.getValue(k).length > e.length * 1.3 }.keys
        assertTrue("vi much longer than en: $bad", bad.isEmpty())
    }

    @Test fun attentionNotesAreAtMost45Chars() {
        for ((k, v) in en) if (k.startsWith("attn_") && k != "attn_proxy") { assertTrue("en $k", v.length <= 45); assertTrue("vi $k", vi.getValue(k).length <= 45) }
    }

    @Test fun togglesAndTitlesHaveNoFinalPeriod() {
        val titles = en.keys.filter { (it.startsWith("t_") && it != "t_redirectNote") || Regex("setup_t\\d").matches(it) || it.endsWith("_title") }
        for (k in titles) { assertTrue("en $k", !en.getValue(k).trimEnd().endsWith(".")); assertTrue("vi $k", !vi.getValue(k).trimEnd().endsWith(".")) }
    }

    @Test fun noThreeDotsInVi() = assertTrue(vi.none { it.value.contains("...") })

    @Test fun viPluralsHaveOther() {
        val re = Regex("""<plurals name="([^"]+)"[^>]*>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
        for (m in re.findAll(file("values-vi"))) assertTrue("vi plural ${m.groupValues[1]} needs 'other'", m.groupValues[2].contains("quantity=\"other\""))
    }

    @Test fun noGreaterThanArrowsInSteps() {
        for ((k, v) in en + vi.mapKeys { "vi_" + it.key }) assertTrue("$k: ' > ' is read aloud badly, use commas", !v.contains(" > ") && !v.contains("&gt;"))
    }

    @Test fun quotesAreEscapedNotEntities() {
        for ((k, v) in en + vi.mapKeys { "vi_" + it.key }) assertTrue("$k: use \\\" (aapt keeps it), not &quot;", !v.contains("&quot;"))
    }

    @Test fun secureDnsLabelHasOneSpellingAndIsQuoted() {
        // English quotes Chrome's English label; Vietnamese quotes Chrome's Vietnamese label (Chrome Help hl=vi: "Sử dụng DNS bảo mật").
        for ((n, d, label) in listOf(Triple("en", en, "Use secure DNS"), Triple("vi", vi, "Sử dụng DNS bảo mật"))) {
            val all = d.filterKeys { it in setOf("status_doh_hint", "cert_cromite_hint") }
            for ((k, v) in all) {
                assertTrue("$n $k names '$label' (the Chrome label)", v.contains(label))
                assertTrue("$n $k: bare 'Secure DNS' label", !Regex("(?<!Use )[Ss]ecure DNS").containsMatchIn(v.replace("Use secure DNS", "")))
            }
            assertTrue("$n status_doh_hint quotes the label", Regex("[“\\\\\"]" + label).containsMatchIn(d.getValue("status_doh_hint")))
        }
        for ((k, v) in vi) assertTrue("vi $k keeps no English Chrome label", !v.contains("Use secure DNS"))
    }

    @Test fun certInstallFailedPointsToSearchNotOneAndroidPath() {
        assertTrue(en.getValue("cert_install_failed").contains("search"))
        assertTrue(vi.getValue("cert_install_failed").contains("tìm"))
    }

    /** BigButton labels sit on one 52dp button: they must fit a narrow phone without wrapping the whole sentence. */
    @Test fun buttonLabelsAreShortAndNameTheirObject() {
        for (k in listOf("stop_in_vpn_settings", "cert_install_settings")) {
            assertTrue("en $k <= 32", en.getValue(k).length <= 32)
            assertTrue("vi $k <= 32", vi.getValue(k).length <= 32)
        }
        assertTrue(en.getValue("cert_install_settings").lowercase().contains("certificate"))
        assertTrue(vi.getValue("cert_install_settings").lowercase().contains("chứng chỉ"))
        assertTrue(en.getValue("stop_in_vpn_settings").contains("VPN settings") && vi.getValue("stop_in_vpn_settings").contains("cài đặt VPN"))
    }

    @Test fun noWordRepeatedBackToBackInVi() {
        for ((k, v) in vi) assertTrue("$k repeats a phrase: ${v.take(60)}", !Regex("""(\b\p{L}+ \p{L}+) \1\b""", RegexOption.IGNORE_CASE).containsMatchIn(v) && !Regex("""\b(\p{L}{2,}) \1\b""", RegexOption.IGNORE_CASE).containsMatchIn(v))
    }

    /** Narrow rows at 200% font: no vi string over 20 chars may be more than 40% longer than its en. */
    @Test fun viNeverMoreThan40PercentLongerThanEn() {
        val bad = en.filter { (k, e) -> k != "attn_data_saver" && vi.getValue(k).length > 20 && vi.getValue(k).length > e.length * 1.4 }.keys
        assertTrue("vi too long vs en: $bad", bad.isEmpty())
    }

    /** Words an ordinary user does not know. Only the proxy row may say proxy: Wi-Fi settings call it that. */
    @Test fun noNetworkJargonInShownText() {
        val banned = Regex("""\b(MITM|SNI|TLS|SSL|handshake|man-in-the-middle|DNS-over-HTTPS|DoH|flags?)\b|HTTPS (certificate|chứng chỉ)|Chứng chỉ HTTPS|\bcờ\b""", RegexOption.IGNORE_CASE)
        for ((k, v) in en + vi.mapKeys { "vi_" + it.key }) {
            val shown = v.replace("chrome://flags", "")
            assertTrue("$k: jargon in ${v.take(70)}", !banned.containsMatchIn(shown))
        }
        for ((k, v) in en + vi.mapKeys { "vi_" + it.key }) if (!k.endsWith("attn_proxy")) assertTrue("$k says proxy", !v.contains("proxy", ignoreCase = true))
    }
}
