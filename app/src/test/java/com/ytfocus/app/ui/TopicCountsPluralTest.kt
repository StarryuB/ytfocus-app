package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** "1 keyword" / "1 channel" in English: the counts come from plurals, not one string with a fixed plural. */
class TopicCountsPluralTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun xml(dir: String) = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }.readText()
    private fun items(x: String, name: String): Map<String, String> {
        val block = Regex("<plurals name=\"$name\">(.*?)</plurals>", RegexOption.DOT_MATCHES_ALL).find(x)?.groupValues?.get(1) ?: return emptyMap()
        return Regex("<item quantity=\"(\\w+)\">(.*?)</item>").findAll(block).associate { it.groupValues[1] to it.groupValues[2] }
    }

    @Test fun englishHasSingularAndPlural() {
        val x = xml("values")
        assertEquals("%d keyword", items(x, "topic_n_keywords")["one"])
        assertEquals("%d keywords", items(x, "topic_n_keywords")["other"])
        assertEquals("%d channel", items(x, "topic_n_channels")["one"])
        assertEquals("%d channels", items(x, "topic_n_channels")["other"])
    }
    @Test fun vietnameseKeepsItsWords() {
        val x = xml("values-vi")
        assertEquals("%d từ khóa", items(x, "topic_n_keywords")["other"]); assertEquals("%d từ khóa", items(x, "topic_n_keywords")["one"])
        assertEquals("%d kênh", items(x, "topic_n_channels")["other"])
    }
    @Test fun summaryJoinsTheTwoParts() {
        for (d in listOf("values", "values-vi"))
            assertTrue(d, xml(d).contains("<string name=\"topic_counts\">%1\$s, %2\$s</string>"))
    }
}
