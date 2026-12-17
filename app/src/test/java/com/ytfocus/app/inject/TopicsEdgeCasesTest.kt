package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Kotlin side of tests/dom-regression/topics-edge-cases-model.mjs (24 cases). That model runs the real injection.js
 * matcher; as of 2026-12-17 it also runs again (its slices died when injection.js moved to packed keyword lists, so it
 * exited 2 before checking anything while this comment claimed a green table that had never been run). It now hands
 * cardBlocked both text forms, like the page, and its 24 expectations were regenerated from the page with --write.
 * Uses the real Topics.compile and JsonFilter.Blocker.blocks (the Kotlin twin of cardBlocked) on raw text.
 * A failure here = a JS/Kotlin parity bug. Not compiled or run by the author: no JVM on the rig.
 */
class TopicsEdgeCasesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun t(name: String, show: Boolean, kw: List<String>, ch: List<String> = emptyList(), enabled: Boolean = true) =
        Topic(name, show, enabled, kw, ch)
    private fun blocked(topics: List<Topic>, title: String, channel: String): Boolean {
        val cfg = Topics.compile(Config(), topics)
        /* blocks(String, String) builds both forms itself; norm() first would leave the exact form folded, so since the
           accent rule of 2026-12-17 an accented topic keyword could never match. Raw text in, as the page does. */
        return JsonFilter.Blocker(cfg).blocks(title, channel)
    }
    private fun eq(label: String, want: Boolean, topics: List<Topic>, title: String, channel: String) =
        assertEquals(label, want, blocked(topics, title, channel))

    /* Re-pinned 2026-12-17, rule named: an accented keyword matches its OWN accents only, an unaccented keyword folds
       every variant. So "nhạc" must miss "nhac lofi" (it used to hit: norm() folded both sides), "nhac" must still hit
       "Nhạc lofi" - that is the control an over-correction goes red on - and a show topic whose keyword is accented no
       longer rescues an unaccented title. Each answer below was read off the real page script with both text forms, not
       from the old table: 9 cases, 5 flipped, 3 unchanged, 1 added as the control. */
    @Test fun accentsAndFolds() {
        eq("hide nhạc vs nhac lofi", false, listOf(t("m", false, listOf("nhạc"))), "nhac lofi 2024", "X")
        eq("hide nhac vs Nhạc lofi", true, listOf(t("m", false, listOf("nhac"))), "Nhạc lofi 2024", "X")
        eq("hide =nhạc vs nhac", false, listOf(t("m", false, listOf("=nhạc"))), "nhac", "X")
        eq("hide =nhạc vs nhacccc", false, listOf(t("m", false, listOf("=nhạc"))), "nhacccc", "X")
        eq("show nhạc keeps nhac lofi", true, listOf(t("m", true, listOf("nhạc"))), "nhac lofi", "X")
        eq("show nhạc hides python", true, listOf(t("m", true, listOf("nhạc"))), "python", "X")
        eq("đá bóng vs Da bong", false, listOf(t("m", false, listOf("đá bóng"))), "Da bong hay", "X")
        eq("NFD keyword", false, listOf(t("m", false, listOf("nha\u0323c"))), "nhac", "X")
        eq("control: accented kw hits its own accent", true, listOf(t("m", false, listOf("nhạc"))), "Nhạc lofi 2024", "X")
    }

    @Test fun emptyAndDisabledTopics() {
        eq("empty show", false, listOf(t("e", true, emptyList())), "anything", "X")
        eq("empty hide", false, listOf(t("e", false, emptyList())), "anything", "X")
        eq("disabled show", false, listOf(t("d", true, listOf("python"), enabled = false)), "anything", "X")
        eq("empty show + real hide", true, listOf(t("e", true, emptyList()), t("h", false, listOf("spam"))), "spam here", "X")
        eq("no topics", false, emptyList(), "anything", "X")
    }

    @Test fun fiftyTopics() {
        val many = (0 until 25).map { t("s$it", true, listOf("showw$it")) } + (0 until 25).map { t("h$it", false, listOf("hidee$it")) }
        eq("show #24 visible", false, many, "x showw24 y", "C")
        eq("hide #24 hidden, hide wins over show #0", true, many, "x hidee24 showw0", "C")
        eq("unrelated hidden by Show-only", true, many, "nothing", "C")
    }

    @Test fun channelNameEqualsKeyword() {
        eq("hide =dev, channel DEV", true, listOf(t("h", false, listOf("=dev"))), "cool song", "DEV")
        eq("hide =dev, channel DEV's Expertise", true, listOf(t("h", false, listOf("=dev"))), "cool song", "DEV's Expertise")
        eq("show =dev, channel DEV", false, listOf(t("s", true, listOf("=dev"))), "cool song", "DEV")
        eq("hide channel list exact", true, listOf(t("h", false, emptyList(), listOf("=Some Channel"))), "x", "Some Channel")
        eq("hide channel list is whole-word: Some Channel 2 hidden", true, listOf(t("h", false, emptyList(), listOf("Some Channel"))), "x", "Some Channel 2")
        eq("hide channel list: Some Channels not a word hit", false, listOf(t("h", false, emptyList(), listOf("Some Channel"))), "x", "Some Channels")
        eq("show channel list keeps", false, listOf(t("s", true, emptyList(), listOf("=Some Channel"))), "x", "Some Channel")
        eq("hide wins over show", true, listOf(t("s", true, listOf("python")), t("h", false, emptyList()), t("h2", false, listOf("python"))), "python tut", "X")
    }
}
