package com.ytfocus.app.diag

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The file the Diagnostics page exports, for a bug report.
 *
 * It is built from the counters only: counts, timings, page types and a fingerprint of the keyword that matched. A title, a
 * channel name, a URL, a video id, an IP address and anything about the account never enter this object, so they cannot enter the
 * file; the one free text value (the keyword, the user's own rule) goes through [fingerprint] first, which keeps a first letter, a
 * length and six hex characters and masks whole anything that looks like a link, an address or a long opaque token.
 * DiagLogTest pins both halves: the fields that must be there and the shapes that must not.
 */
object DiagLog {
    /** The export is a page of text: anything longer means something grew that should not have. */
    const val MAX_BYTES = 4_096
    /** A keyword longer than this is not a word anybody types; treat it as an opaque token and mask it. */
    const val MAX_KEYWORD = 40

    data class Env(
        val appVersion: String,
        val versionCode: Int,
        val lang: String,
        val sdk: Int,
        val running: Boolean,
        val evidencePages: Int = 0,
        val evidenceJson: Int = 0,
        val evidenceSkipped: Int = 0)

    /** `YTFocus-diag-20261215-091645.txt`: sortable, no device name, no account, no page in it. */
    fun fileName(at: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "YTFocus-diag-" + STAMP.withZone(zone).format(Instant.ofEpochMilli(at)) + ".txt"

    fun text(s: DiagStats.Snapshot, env: Env, at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val b = StringBuilder(640)
        b.append("YTFocus diagnostics\n")
        b.append("app ").append(env.appVersion).append(" (").append(env.versionCode).append(")  lang ").append(env.lang)
            .append("  android ").append(env.sdk).append('\n')
        b.append("filter ").append(if (env.running) "running" else "stopped").append('\n')
        if (s.startedAt > 0L) b.append("session ").append(clock(s.startedAt, zone)).append(" to ").append(clock(at, zone))
            .append(" (").append(duration(at - s.startedAt)).append(")\n") else b.append("session no sample yet\n")
        b.append("pages filtered ").append(s.pages).append('\n')
        b.append("cards hidden ").append(s.hidden).append(" (keyword ").append(s.hiddenKeyword)
            .append(", rules ").append(s.hiddenToggle).append(")\n")
        val cur = s.current
        b.append("current page ").append(if (cur == null) "none" else cur.page.token + ", " + cur.hidden + " hidden").append('\n')
        if (s.recent.isNotEmpty()) b.append("recent pages ").append(s.recent.joinToString(", ") { it.page.token + " " + it.hidden }).append('\n')
        b.append("scans ").append(s.sweeps).append(", last ").append(s.lastMs).append(" ms, average ").append(s.avgMs)
            .append(" ms, max ").append(s.maxMs).append(" ms\n")
        val blk = s.block
        if (blk == null) b.append("last blocked none yet\n")
        else b.append("last blocked ").append(quote(fingerprint(blk.keyword))).append(" on ").append(blk.page.token)
            .append(", ").append(ago(at - blk.at)).append('\n')
        b.append("evidence ").append(env.evidencePages).append(" pages injected, ").append(env.evidenceJson)
            .append(" JSON answers filtered, ").append(env.evidenceSkipped).append(" skipped\n")
        b.append("privacy counts, timings, page types and a keyword fingerprint only. No video titles, channel names, URLs, ")
            .append("video ids, IP addresses or account data.\n")
        return b.toString()
    }

    /**
     * The keyword as [fingerprint] may show it: a link, an e-mail address, an IPv4 address or a long opaque token is masked whole,
     * because a keyword pasted from a URL is a page the user visited and this file leaves the phone. Everything else is returned
     * as typed here and is fingerprinted by [fingerprint]; nothing calls this for the file itself.
     */
    fun maskKeyword(k: String): String {
        /* one line, one value: a control character or a newline in a keyword would break the line it is written on */
        val t = k.map { if (it.code < 0x20 || it.code == 0x7f) ' ' else it }.joinToString("").split(' ')
            .filter { it.isNotEmpty() }.joinToString(" ")
        if (t.isEmpty()) return EMPTY
        if (t.length > MAX_KEYWORD) return MASK
        if (t.contains("://") || t.contains("www.") || t.contains('@')) return MASK
        if (IPV4.matches(t)) return MASK
        return t
    }

    /**
     * The keyword as it appears in the file: a fingerprint, never the word. The first letter, the length and six hex characters of
     * a SHA-256 let the user match the line against their own list, while a file that leaves the phone cannot be read back into the
     * rule. A one-letter rule keeps no letter at all; a link, an address or a long token stays masked whole.
     */
    fun fingerprint(k: String): String {
        val m = maskKeyword(k)
        if (m == MASK || m == EMPTY) return m
        val n = m.codePointCount(0, m.length)
        val h = sha6(m)
        return if (n == 1) "\u2026(" + n + ") " + h
        else String(Character.toChars(m.codePointAt(0))) + "\u2026(" + n + ") " + h
    }

    /** Six hex characters of a SHA-256 of the rule: enough to tell two rules apart in a bug report, not enough to read the rule. */
    private fun sha6(s: String): String {
        val d = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        val b = StringBuilder(6)
        for (i in 0 until 3) {
            val v = d[i].toInt() and 0xff
            b.append(HEX[v ushr 4]).append(HEX[v and 0x0f])
        }
        return b.toString()
    }

    private const val HEX = "0123456789abcdef"
    const val EMPTY = "<empty>"
    const val MASK = "<masked>"
    private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")
    private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss")

    private fun clock(at: Long, zone: ZoneId): String = CLOCK.withZone(zone).format(Instant.ofEpochMilli(at))

    /** `4 min 12 s`, `38 s`: a bug report reads these, so no milliseconds and no ISO-8601. */
    internal fun duration(ms: Long): String {
        val s = (ms.coerceAtLeast(0L)) / 1000
        return if (s < 60) "$s s" else "${s / 60} min ${s % 60} s"
    }

    internal fun ago(ms: Long): String {
        val s = (ms.coerceAtLeast(0L)) / 1000
        return when {
            s < 1 -> "just now"
            s < 60 -> "$s s ago"
            s < 3600 -> "${s / 60} min ago"
            else -> "${s / 3600} h ago"
        }
    }

    /** The keyword in the line, quoted; a quote inside it is dropped so the line cannot be broken by its own value. */
    private fun quote(k: String): String = "\"" + k.replace('"', '\'') + "\""
}
