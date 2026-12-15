package com.ytfocus.app.diag

/**
 * One diagnostics sample from the page script.
 *
 * The script sends it as a beacon to `/__ytf_diag?v=1&...` on the YouTube origin; the proxy answers it and never forwards it
 * (Http1, next to the canary). The key set is closed on purpose: [DiagParse.KEYS] names every value this channel accepts, so a
 * title, a URL, a channel name or a video id cannot travel through it even if something on the page tried to send one.
 * [DiagParse.parse] drops the keys it does not know, clamps every number and cuts the keyword short. Pure Kotlin, so every rule
 * here is JVM-tested (DiagReportTest).
 */
data class DiagReport(
    val page: DiagPage,
    /** Which document the page is on: a new number means a new page (a reload), a different [page] means a SPA navigation. */
    val pageLoad: Int,
    /** Cards hidden on this page so far (keyword + rules). */
    val hidden: Int,
    val hiddenKeyword: Int,
    val hiddenToggle: Int,
    /** Sweeps run on this page, and the time they took together (ms), for the average. */
    val sweeps: Int,
    val sweepMs: Int,
    val lastMs: Int,
    val maxMs: Int,
    val block: DiagBlock?,
    val at: Long)

/** The keyword that blocked the most recent card, where, and when. The keyword is the user's own rule; nothing else about the card is known here. */
data class DiagBlock(val keyword: String, val page: DiagPage, val at: Long)

/** The page types the script can report. [OTHER] covers everything the script does not name (and anything a payload made up). */
enum class DiagPage(val token: String) {
    HOME("home"), SEARCH("search"), FEED("feed"), WATCH("watch"), SHORTS("shorts"),
    CHANNEL("channel"), PLAYLIST("playlist"), OTHER("other");

    companion object {
        fun of(token: String?): DiagPage = values().firstOrNull { it.token == token } ?: OTHER
    }
}

object DiagParse {
    /** A longer target is not a beacon: refuse instead of parsing a page's worth of text. */
    const val MAX_TARGET = 1024
    /** A count above this is a broken page, not a count; clamping keeps every sum inside an Int. */
    const val MAX_COUNT = 10_000_000
    const val MAX_KEYWORD = 64
    /** Older than this and it is not "the last one" any more (a tab restored from the background). */
    const val MAX_BLOCK_AGE_MS = 24L * 60 * 60 * 1000
    private const val MAX_PAIRS = 16

    /** Every key the channel accepts. A payload key that is not here is dropped, never stored and never logged. */
    val KEYS: Set<String> = setOf("v", "pl", "pg", "hd", "kw", "tg", "sw", "st", "sl", "sx", "bk", "bpg", "bat")

    /** Null when this is not one of our beacons (no `v=1`, no query, too long). */
    fun parse(target: String, now: Long): DiagReport? {
        if (target.length > MAX_TARGET) return null
        val q = target.substringAfter('?', "")
        if (q.isEmpty()) return null
        val m = HashMap<String, String>(MAX_PAIRS * 2)
        for (pair in q.split('&')) {
            if (pair.isEmpty()) continue
            val k = pair.substringBefore('=')
            if (k !in KEYS || m.containsKey(k)) continue
            if (m.size >= MAX_PAIRS) break
            m[k] = pair.substringAfter('=', "")
        }
        if (m["v"] != "1") return null
        return DiagReport(
            page = DiagPage.of(m["pg"]),
            pageLoad = num(m["pl"]),
            hidden = num(m["hd"]),
            hiddenKeyword = num(m["kw"]),
            hiddenToggle = num(m["tg"]),
            sweeps = num(m["sw"]),
            sweepMs = num(m["st"]),
            lastMs = num(m["sl"]),
            maxMs = num(m["sx"]),
            block = block(m, now),
            at = now)
    }

    private fun block(m: Map<String, String>, now: Long): DiagBlock? {
        val kw = keyword(m["bk"]) ?: return null
        val at = epoch(m["bat"])
        if (at <= 0L || at > now + 60_000L || now - at > MAX_BLOCK_AGE_MS) return null
        return DiagBlock(kw, DiagPage.of(m["bpg"]), at)
    }

    /** Digits only, at most 7 of them: anything else reads as 0, and nothing can overflow. */
    internal fun num(v: String?): Int {
        if (v == null || v.isEmpty() || v.length > 7) return 0
        for (c in v) if (c < '0' || c > '9') return 0
        return v.toInt().coerceAtMost(MAX_COUNT)
    }

    /** Epoch milliseconds: 13 digits at most, digits only, else 0 (a block with no time is no block). */
    internal fun epoch(v: String?): Long {
        if (v == null || v.isEmpty() || v.length > 13) return 0L
        var x = 0L
        for (c in v) { if (c < '0' || c > '9') return 0L; x = x * 10 + (c - '0') }
        return x
    }

    /** The keyword as the page sent it: percent-decoded, control characters dropped, whitespace collapsed, cut to [MAX_KEYWORD]. */
    internal fun keyword(raw: String?): String? {
        if (raw == null || raw.isEmpty()) return null
        val d = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        val b = StringBuilder(minOf(d.length, MAX_KEYWORD))
        var pendingSpace = false
        for (c in d) {
            if (c.isWhitespace() || c.code < 0x20 || c.code == 0x7f) { pendingSpace = b.isNotEmpty(); continue }
            if (pendingSpace) { b.append(' '); pendingSpace = false }
            b.append(c)
            if (b.length >= MAX_KEYWORD) break
        }
        return b.toString().trim().ifEmpty { null }
    }
}
