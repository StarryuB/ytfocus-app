package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject

/** The 20 Unhook-style toggles + keyword list. Defaults match the user's requested list (all on). */
data class Config(
    val hideHome: Boolean = true,
    val hideSidebar: Boolean = true,
    val hideRecommended: Boolean = true,
    val hideChat: Boolean = true,
    val hidePlaylist: Boolean = true,
    val hideFundraiser: Boolean = true,
    val hideEndscreen: Boolean = true,
    val hideEndcards: Boolean = true,
    val hideShorts: Boolean = true,
    val hideComments: Boolean = true,
    val hideMixes: Boolean = true,
    val hideMerch: Boolean = true,
    val hideVideoInfo: Boolean = true,
    val hideHeader: Boolean = true,
    val hideNotifications: Boolean = true,
    val hideInapt: Boolean = true,
    val hideExplore: Boolean = true,
    val hideMoreFromYouTube: Boolean = true,
    val hideSubscriptions: Boolean = true,
    val hideInaptShelves: Boolean = false,
    val hideActionBar: Boolean = false,
    val hideChannelBar: Boolean = false,
    val hideDescription: Boolean = false,
    val hideCommentAvatars: Boolean = false,
    val redirectHomeToSubs: Boolean = false,
    val disableAutoplay: Boolean = true,
    val disableAnnotations: Boolean = true,
    val filterComments: Boolean = false,
    /** true (default): Show-only topics apply on channel pages too (/@x, /channel/, /c/, /user/); off exempts them (the owner's call, 2026-12-05). */
    val showOnChannels: Boolean = true,
    val keywords: List<String> = emptyList(),
    /** Only videos from the channels in [whitelist] stay; runs beside the hide rules, never instead of them. */
    val whitelistOn: Boolean = false,
    val whitelist: List<String> = emptyList(),
    val hideChannels: List<String> = emptyList(),
    val showKeywords: List<String> = emptyList(),
    val showChannels: List<String> = emptyList()
) {
    /* the whitelist is a reason to run the JSON layer too: with no keywords it is the only rule that cuts cards, and without
       this the proxy and PageInjector would leave ytInitialData untouched while the DOM layer still hid them */
    fun needsJsonFilter(): Boolean =
        keywords.isNotEmpty() || hideChannels.isNotEmpty() || showKeywords.isNotEmpty() || showChannels.isNotEmpty() ||
            (whitelistOn && whitelist.isNotEmpty()) || hideShorts || hideMixes || hidePlaylist || hideInaptShelves

    fun toJson(): String {
        val o = JSONObject()
        o.put("hideHome", hideHome); o.put("hideSidebar", hideSidebar)
        o.put("hideRecommended", hideRecommended); o.put("hideChat", hideChat)
        o.put("hidePlaylist", hidePlaylist); o.put("hideFundraiser", hideFundraiser)
        o.put("hideEndscreen", hideEndscreen); o.put("hideEndcards", hideEndcards)
        o.put("hideShorts", hideShorts); o.put("hideComments", hideComments)
        o.put("hideMixes", hideMixes); o.put("hideMerch", hideMerch)
        o.put("hideVideoInfo", hideVideoInfo); o.put("hideHeader", hideHeader)
        o.put("hideNotifications", hideNotifications); o.put("hideInapt", hideInapt)
        o.put("hideExplore", hideExplore); o.put("hideMoreFromYouTube", hideMoreFromYouTube)
        o.put("hideSubscriptions", hideSubscriptions)
        o.put("hideInaptShelves", hideInaptShelves)
        o.put("hideActionBar", hideActionBar)
        o.put("hideChannelBar", hideChannelBar)
        o.put("hideDescription", hideDescription)
        o.put("hideCommentAvatars", hideCommentAvatars)
        o.put("redirectHomeToSubs", redirectHomeToSubs)
        o.put("disableAutoplay", disableAutoplay); o.put("disableAnnotations", disableAnnotations)
        o.put("filterComments", filterComments)
        o.put("showOnChannels", showOnChannels)
        /* the lists travel parsed (JsonFilter.packForPage): the page must not normalise every line again on each load, and a
           second copy of the same list would double the injected config (ConfigFlowSurvivesRedTest holds it under 1 MiB) */
        /* kwp tells the page the four lists are already canonical lines: it splits them instead of normalising every line again */
        o.put("kwp", 1)
        o.put("keywords", JsonFilter.packForPage(keywords, false))
        o.put("hideChannels", JsonFilter.packForPage(hideChannels, true))
        o.put("showKeywords", JsonFilter.packForPage(showKeywords, false))
        o.put("showChannels", JsonFilter.packForPage(showChannels, true))
        /* the channel whitelist is a list of names, not keyword rules: it travels raw like the box holds it, and the page
           normalises each name with the one rule the matcher uses (whiteName, the mirror of JsonFilter.whiteName) */
        o.put("whitelistOn", whitelistOn)
        o.put("whitelist", JSONArray(whitelist))
        /* spliced into <script>: "<!--<script>" in a keyword puts the HTML parser in double-escaped state and swallows the page; "<" only occurs inside strings */
        return o.toString().replace("<", "\\u003c")
    }

    companion object {
        val TOGGLE_FIELDS = listOf(
            "hideHome", "hideSidebar", "hideRecommended", "hideChat", "hidePlaylist",
            "hideFundraiser", "hideEndscreen", "hideEndcards", "hideShorts", "hideComments",
            "hideMixes", "hideMerch", "hideVideoInfo", "hideHeader", "hideNotifications",
            "hideInapt", "hideExplore", "hideMoreFromYouTube", "hideSubscriptions",
            "hideInaptShelves", "hideActionBar", "hideChannelBar", "hideDescription", "hideCommentAvatars", "redirectHomeToSubs",
            "disableAutoplay", "disableAnnotations", "filterComments", "showOnChannels", "whitelistOn"
        )
        /** The page script skips hideSubscriptions while the Home redirect is on (Subscriptions is the landing page). The stored value is not changed. */
        fun isIgnored(c: Config, field: String): Boolean = field == "hideSubscriptions" && c.redirectHomeToSubs

        fun valueOf(c: Config, field: String): Boolean = when (field) {
            "hideHome" -> c.hideHome; "hideSidebar" -> c.hideSidebar
            "hideRecommended" -> c.hideRecommended; "hideChat" -> c.hideChat
            "hidePlaylist" -> c.hidePlaylist; "hideFundraiser" -> c.hideFundraiser
            "hideEndscreen" -> c.hideEndscreen; "hideEndcards" -> c.hideEndcards
            "hideShorts" -> c.hideShorts; "hideComments" -> c.hideComments
            "hideMixes" -> c.hideMixes; "hideMerch" -> c.hideMerch
            "hideVideoInfo" -> c.hideVideoInfo; "hideHeader" -> c.hideHeader
            "hideNotifications" -> c.hideNotifications; "hideInapt" -> c.hideInapt
            "hideExplore" -> c.hideExplore; "hideMoreFromYouTube" -> c.hideMoreFromYouTube
            "hideSubscriptions" -> c.hideSubscriptions
            "hideInaptShelves" -> c.hideInaptShelves
            "hideActionBar" -> c.hideActionBar
            "hideChannelBar" -> c.hideChannelBar
            "hideDescription" -> c.hideDescription
            "hideCommentAvatars" -> c.hideCommentAvatars
            "redirectHomeToSubs" -> c.redirectHomeToSubs
            "disableAutoplay" -> c.disableAutoplay; "disableAnnotations" -> c.disableAnnotations
            "filterComments" -> c.filterComments
            "showOnChannels" -> c.showOnChannels
            "whitelistOn" -> c.whitelistOn
            else -> false
        }
        fun with(c: Config, field: String, v: Boolean): Config = when (field) {
            "hideHome" -> c.copy(hideHome = v); "hideSidebar" -> c.copy(hideSidebar = v)
            "hideRecommended" -> c.copy(hideRecommended = v); "hideChat" -> c.copy(hideChat = v)
            "hidePlaylist" -> c.copy(hidePlaylist = v); "hideFundraiser" -> c.copy(hideFundraiser = v)
            "hideEndscreen" -> c.copy(hideEndscreen = v); "hideEndcards" -> c.copy(hideEndcards = v)
            "hideShorts" -> c.copy(hideShorts = v); "hideComments" -> c.copy(hideComments = v)
            "hideMixes" -> c.copy(hideMixes = v); "hideMerch" -> c.copy(hideMerch = v)
            "hideVideoInfo" -> c.copy(hideVideoInfo = v); "hideHeader" -> c.copy(hideHeader = v)
            "hideNotifications" -> c.copy(hideNotifications = v); "hideInapt" -> c.copy(hideInapt = v)
            "hideExplore" -> c.copy(hideExplore = v); "hideMoreFromYouTube" -> c.copy(hideMoreFromYouTube = v)
            "hideSubscriptions" -> c.copy(hideSubscriptions = v)
            "hideInaptShelves" -> c.copy(hideInaptShelves = v)
            "hideActionBar" -> c.copy(hideActionBar = v)
            "hideChannelBar" -> c.copy(hideChannelBar = v)
            "hideDescription" -> c.copy(hideDescription = v)
            "hideCommentAvatars" -> c.copy(hideCommentAvatars = v)
            "redirectHomeToSubs" -> c.copy(redirectHomeToSubs = v)
            "disableAutoplay" -> c.copy(disableAutoplay = v); "disableAnnotations" -> c.copy(disableAnnotations = v)
            "filterComments" -> c.copy(filterComments = v)
            "showOnChannels" -> c.copy(showOnChannels = v)
            "whitelistOn" -> c.copy(whitelistOn = v)
            else -> c
        }
    }
}

object FilterConfig {
    @Volatile var current: Config = Config()
        private set
    private val versionCounter = java.util.concurrent.atomic.AtomicInteger()
    /** Atomic: two writers (list refresh thread, settings follower) must each move it, or the later payload can stay stale. */
    val version: Int get() = versionCounter.get()

    /** The filter list changed: rebuild the injected payload. */
    fun reload() { versionCounter.incrementAndGet() }

    fun update(c: Config) {
        current = c
        versionCounter.incrementAndGet()
    }

    private val HOST_OK = Regex("[a-z0-9_-]+(\\.[a-z0-9_-]+)*")

    /** Only youtube.com pages are decrypted; everything else is tunneled untouched. */
    fun isTarget(host: String): Boolean {
        if (host.any { it.code > 127 }) return false   /* lowercase() turns U+212A (Kelvin sign) into an ASCII k: a non-ASCII name is never a certificate subject here */
        val h = host.lowercase().removeSuffix(".")
        if (h.length > 253 || !HOST_OK.matches(h)) return false   /* no NUL, spaces, empty labels or non-ASCII: such a name is never a certificate subject */
        return h == "youtube.com" || h.endsWith(".youtube.com")
    }
}