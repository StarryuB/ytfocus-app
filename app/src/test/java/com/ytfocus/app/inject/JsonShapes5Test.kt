package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Linked-video renderers inside a video description / watch page: judged by title like any video. */
class JsonShapes5Test {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun run(c: Config, json: String): String { FilterConfig.update(c); return JsonFilter.process(json) }
    private fun t(s: String) = """{"simpleText":"$s"}"""

    @Test fun structuredDescriptionVideoLockup() {
        val out = run(Config(keywords = listOf("badword")),
            """{"items":[{"structuredDescriptionVideoLockupRenderer":{"videoId":"a","title":${t("badword clip")}}},{"structuredDescriptionVideoLockupRenderer":{"videoId":"b","title":${t("goodtitle clip")}}}]}""")
        assertFalse(out.contains("badword")); assertTrue(out.contains("goodtitle")); JSONObject(out)
    }

    @Test fun mediaLockup() {
        val out = run(Config(keywords = listOf("badword")),
            """{"items":[{"mediaLockupRenderer":{"title":${t("badword clip")}}},{"mediaLockupRenderer":{"title":${t("goodtitle clip")}}}]}""")
        assertFalse(out.contains("badword")); assertTrue(out.contains("goodtitle")); JSONObject(out)
    }

    @Test fun showOnlyDropsNonMatchingLinkedVideos() {
        val out = run(Config(keywords = emptyList(), showKeywords = listOf("kotlin")),
            """{"items":[{"mediaLockupRenderer":{"title":${t("kotlin intro")}}},{"mediaLockupRenderer":{"title":${t("cooking show")}}}]}""")
        assertTrue(out.contains("kotlin intro")); assertFalse(out.contains("cooking show"))
    }
}
