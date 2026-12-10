package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** REAL shape (tests/dom-regression/fixtures/search.html.gz): contents.sectionListRenderer.contents[1].universalWatchCardRenderer
 *  {header, callToAction.watchCardHeroVideoRenderer{navigationEndpoint.watchEndpoint.playlistId=RD..., callToActionButton label "YouTube Mix"}}.
 *  hideMixes removes the Mix hero and keeps the card header (artist info). A non-RD hero stays. */
class SearchMixHeroTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun hero(pl: String) = "{\"watchCardHeroVideoRenderer\":{\"navigationEndpoint\":{\"watchEndpoint\":{\"videoId\":\"xVf4Zk8CBj0\",\"playlistId\":\"$pl\"}},\"callToActionButton\":{\"callToActionButtonRenderer\":{\"label\":{\"runs\":[{\"text\":\"YouTube Mix\"}]}}}}}"
    private fun data(pl: String) = "{\"contents\":{\"sectionListRenderer\":{\"contents\":[{\"itemSectionRenderer\":{}},{\"universalWatchCardRenderer\":{\"header\":{\"watchCardRichHeaderRenderer\":{\"title\":{\"simpleText\":\"Some Artist\"}}},\"callToAction\":${hero(pl)}}}]}}}"

    @Test fun hideMixesDropsTheRdHeroKeepsHeader() {
        FilterConfig.update(Config(hideMixes = true))
        val out = JsonFilter.processInitialData(data("RDEMB4pXSfqexQjAYE27XBWebA"))
        assertFalse(out, out.contains("watchCardHeroVideoRenderer")); assertTrue(out.contains("Some Artist"))
    }
    @Test fun mixesAllowedKeepsHero() {
        FilterConfig.update(Config(hideMixes = false))
        assertTrue(JsonFilter.processInitialData(data("RDEMB4pXSfqexQjAYE27XBWebA")).contains("watchCardHeroVideoRenderer"))
    }
    @Test fun nonRdHeroStays() {
        FilterConfig.update(Config(hideMixes = true))
        assertTrue(JsonFilter.processInitialData(data("PLabc")).contains("watchCardHeroVideoRenderer"))
    }
}
