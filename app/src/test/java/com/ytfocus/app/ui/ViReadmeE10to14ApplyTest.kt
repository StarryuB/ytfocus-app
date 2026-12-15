package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** the owner's call (through Main): README.vi.md small wording fixes E10 to E14 (docs/vi-proposals.md section E). Wording only. */
class ViReadmeE10to14ApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val r: String by lazy { listOf(File("docs/GUIDE.vi.md"), File("../README.vi.md"), File("app/README.vi.md")).first { it.isFile }.readText() }
    private fun has(vararg s: String) { for (x in s) assertTrue("README.vi.md lacks: $x", r.contains(x)) }
    private fun not(vararg s: String) { for (x in s) assertTrue("README.vi.md still has: $x", !r.contains(x)) }

    @Test fun e10EnglishScreenshotsSayEnglish() {
        has("![Màn hình chính, tối (giao diện tiếng Anh)](docs/screenshots/dark-home-en.jpg)", "![Chủ đề, tối (giao diện tiếng Anh)](docs/screenshots/dark-topics-en.jpg)")
        not("![Màn hình chính, tối](", "![Chủ đề, tối](")
    }
    @Test fun e11HexStyle() { has("bảng màu tối kiểu Hex"); not("giống Hex") }
    @Test fun e12Multiplication() { has("tối đa 2000 dòng × 200 ký tự"); not("2000 dòng x 200") }
    @Test fun e13RelayAndChunkedExplained() {
        has("Bộ chuyển tiếp (relay) xử lý tối đa 128", "câu trả lời chia khối (chunked) trên 16 MiB", "Bộ chuyển tiếp trả NXDOMAIN")
        not("Relay xử lý", "Relay trả", "câu trả lời chunked")
        assertTrue("no bare Relay left", !Regex("\\bRelay\\b").containsMatchIn(r))
    }
    @Test fun e14AppIgnoresUnsignedList() { has("ứng dụng bỏ qua nó"); not("máy bỏ qua nó") }
}
