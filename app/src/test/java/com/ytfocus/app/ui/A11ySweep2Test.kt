package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TalkBack and keyboard on the screens added lately: Status rows, Topics rows, Blocks sections, Cert.
 * Text scans of the sources and string resources (no Compose run).
 */
class A11ySweep2Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private fun ui(n: String) = file("src/main/java/com/ytfocus/app/ui/$n", "app/src/main/java/com/ytfocus/app/ui/$n").readText()
    private fun res(d: String) = file("src/main/res/$d/strings.xml", "app/src/main/res/$d/strings.xml").readText()

    /* a disabled switch says why: TalkBack reads stateDescription, a grey switch alone says "dimmed" */
    @Test fun disabledToggleHasAReason() {
        val atoms = ui("HexAtoms.kt")
        val sig = Regex("""fun Toggle\([^)]*\)""").find(atoms)!!.value
        assertTrue("Toggle needs a disabledReason parameter", sig.contains("disabledReason"))
        assertTrue("Toggle must set stateDescription when disabled", Regex("""!enabled[\s\S]{0,120}stateDescription|stateDescription[\s\S]{0,120}!enabled""").containsMatchIn(atoms))
        val topics = ui("TopicsUi.kt")
        assertTrue("the topic On switch passes the reason", topics.contains("disabledReason = stringResource(R.string.topic_on_disabled)"))
        for (d in listOf("values", "values-vi")) assertTrue("$d topic_on_disabled", res(d).contains("name=\"topic_on_disabled\""))
        /* read by key: the wording belongs to the VI lane; the pin is that the VI text exists and is its own translation */
        run { val vi = Regex("""name="topic_on_disabled">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(res("values-vi"))!!.groupValues[1].trim(); val en = Regex("""name="topic_on_disabled">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(res("values"))!!.groupValues[1].trim(); assertTrue("vi topic_on_disabled", vi.isNotBlank() && vi != en) }
    }

    /* Status and Home: one polite live region per row, not one over the whole card (one change re-reads every row) */
    @Test fun attentionRowsAnnounceOneByOne() {
        val h = ui("HomeScreen.kt")
        val problems = ArrayList<String>()
        Regex("""Card\(Modifier\.semantics \{ liveRegion = LiveRegionMode\.Polite \}\) \{\s*\n\s*(list|pick\.rows)""").findAll(h).forEach { problems += "card-level live region over attention rows" }
        assertEquals(problems.joinToString("\n"), 0, problems.size)
        assertTrue("AttentionRow call sits in a per-row live region", Regex("""liveRegion = LiveRegionMode\.Polite \}\)? ?\{?\s*\n?\s*AttentionRow\(""").containsMatchIn(h) || h.contains("AttentionLive("))
    }

    /* Blocks: every group has a heading; Cert: the state line comes before the body */
    @Test fun blocksSectionsAreHeadingsAndCertLineIsFirst() {
        assertTrue(Regex("""Section\(caption: String\?[\s\S]{0,400}heading\(\)""").containsMatchIn(ui("Page.kt")))
        assertTrue(ui("HomeScreen.kt").contains("TOGGLE_GROUPS.forEach { (captionRes, fields) ->") && ui("HomeScreen.kt").contains("Section(stringResource(captionRes))"))
        val c = ui("CertScreen.kt")
        assertTrue(c.indexOf("if (line != null) Label") in 1 until c.indexOf("R.string.cert_body"))
    }

    /* Blocks: the ignored switch (Hide Subscriptions page while Home redirect is on) says why TalkBack-wise */
    @Test fun ignoredBlocksToggleHasAReason() {
        val h = ui("HomeScreen.kt")
        assertTrue("Blocks Toggle passes disabledReason", Regex("""Toggle\(title[^\n]*disabledReason = stringResource\(R\.string\.t_ignored_reason\)""").containsMatchIn(h))
        for (d in listOf("values", "values-vi")) assertTrue("$d t_ignored_reason", res(d).contains("name=\"t_ignored_reason\""))
        /* read by key: the wording belongs to the VI lane; the pin is that the VI text exists and is its own translation */
        run { val vi = Regex("""name="t_ignored_reason">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(res("values-vi"))!!.groupValues[1].trim(); val en = Regex("""name="t_ignored_reason">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(res("values"))!!.groupValues[1].trim(); assertTrue("vi t_ignored_reason", vi.isNotBlank() && vi != en) }
    }
}
