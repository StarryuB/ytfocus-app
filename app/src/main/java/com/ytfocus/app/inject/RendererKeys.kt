package com.ytfocus.app.inject

/**
 * The JSON renderer keys the JSON layer matches, grouped by what they mean to the filter.
 *
 * The built-in sets are the floor. A filter list may replace any group through filters.json ("renderers": {"shorts": [...],
 * "plainVideo": [...], "shortsLeaf": [...], "video": [...]}), and a group the list does not name keeps its built-in set, so
 * an older list can never switch the JSON layer off. JsonFilter reads these through getters, so a list that lands while the
 * app runs takes effect on the next page instead of needing a restart.
 */
object RendererKeys {
    /** The groups a list may override, in the order the parser accepts them. */
    val GROUPS = listOf("shorts", "plainVideo", "shortsLeaf", "video")

    val DEFAULT_SHORTS: Set<String> = setOf(
        "reelItemRenderer", "shortsLockupViewModel", "reelShelfRenderer"
    )
    /** Card kinds that always navigate to a watch page (the JSON side of injection.js's a[href*="/watch?v="] test). */
    val DEFAULT_PLAIN_VIDEO: Set<String> = setOf(
        "videoRenderer", "gridVideoRenderer", "compactVideoRenderer", "playlistVideoRenderer",
        "videoCardRenderer", "movieRenderer", "structuredDescriptionVideoLockupRenderer", "mediaLockupRenderer", "channelVideoPlayerRenderer"
    )
    /** Leaf renderers that only exist for Shorts; a section holding one is a Shorts shelf. */
    val DEFAULT_SHORTS_LEAF: Set<String> = setOf("reelItemRenderer", "shortsLockupViewModel", "reelShelfRenderer")
    val DEFAULT_VIDEO: Set<String> = setOf(
        "videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "videoWithContextRenderer",
        "playlistVideoRenderer", "lockupViewModel", "reelItemRenderer",
        "shortsLockupViewModel", "videoCardRenderer", "movieRenderer", "structuredDescriptionVideoLockupRenderer", "mediaLockupRenderer", "channelVideoPlayerRenderer", "compactRadioRenderer", "gridPlaylistRenderer", "endScreenVideoRenderer", "channelFeaturedVideoRenderer", "playlistPanelVideoRenderer"
    )

    @Volatile var shorts: Set<String> = DEFAULT_SHORTS
        private set
    @Volatile var plainVideo: Set<String> = DEFAULT_PLAIN_VIDEO
        private set
    @Volatile var shortsLeaf: Set<String> = DEFAULT_SHORTS_LEAF
        private set
    @Volatile var video: Set<String> = DEFAULT_VIDEO
        private set

    /** Applies the groups a list carries; every group it does not carry goes back to its built-in set. */
    fun applyFrom(m: Map<String, List<String>>) {
        shorts = m["shorts"]?.toSet()?.takeIf { it.isNotEmpty() } ?: DEFAULT_SHORTS
        plainVideo = m["plainVideo"]?.toSet()?.takeIf { it.isNotEmpty() } ?: DEFAULT_PLAIN_VIDEO
        shortsLeaf = m["shortsLeaf"]?.toSet()?.takeIf { it.isNotEmpty() } ?: DEFAULT_SHORTS_LEAF
        video = m["video"]?.toSet()?.takeIf { it.isNotEmpty() } ?: DEFAULT_VIDEO
    }
}
