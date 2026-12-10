package com.ytfocus.app.inject

/**
 * Source URL helpers for the downloadable filter list.
 *
 * Why this exists: jsDelivr `@main` is cached per PoP and can serve mixed-age files after a push
 * (observed 2026-12-05: fresh `filters.json.sig` with a stale `filters.json`, signature fails).
 * A commit-pinned jsDelivr URL is immutable, so its json and .sig always match. It cannot know the
 * latest commit by itself, so the sha comes from the GitHub API and the pinned URL is used only as
 * a fallback after the plain mirrors failed or were rejected.
 */
object FilterSources {
    const val COMMITS_API = "https://api.github.com/repos/StarryuB/ytfocus-filters/commits/main"
    private val SHA = Regex("\\\"sha\\\"\\s*:\\s*\\\"([0-9a-f]{40})\\\"")

    /** Pinned jsDelivr filters.json URL for commit [sha]; `.sig` is fetched by the fetcher from the same pinned base. */
    fun pinnedUrl(sha: String) = "https://cdn.jsdelivr.net/gh/StarryuB/ytfocus-filters@$sha/filters.json"

    /** Latest main-branch commit sha, or null when the API is unreachable or the body has no sha. */
    fun latestSha(fetcher: FilterFetcher, apiUrl: String = COMMITS_API): String? {
        val r = fetcher.get(apiUrl, null)
        if (r !is FilterFetcher.R.Ok) return null
        return SHA.find(r.body)?.groupValues?.get(1)
    }

    /** The pinned fallback URL list. Resolve lazily, only when the plain mirrors failed or were rejected. */
    fun pinnedUrls(fetcher: FilterFetcher): List<String> =
        latestSha(fetcher)?.let { listOf(pinnedUrl(it)) } ?: emptyList()
}
