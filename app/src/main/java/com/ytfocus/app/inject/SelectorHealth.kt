package com.ytfocus.app.inject

import com.ytfocus.app.Dbg
import java.io.File
import java.time.Instant

/** One selector-health report from the page script (POST /__ytf_health, answered by the proxy itself, never forwarded upstream).
 *
 *  The page script counts every selector group on each sweep and reports a group that fell to zero while the page still had the
 *  content that group describes: that is what a YouTube rename looks like from inside the page. The report carries the count from
 *  the sweep before ([Report.delta]), so a group that stops matching between two loads is visible, not only one that never matched.
 *
 *  Parsing and the store are plain JVM code, so both are testable without Android; [init] is the only place that needs a directory. */
object SelectorHealth {
    /** Bumped when the query the page script sends changes: an older page's report is ignored instead of being misread. */
    const val SCHEMA = 1
    /** The page script caps its sample at 24 KiB and the proxy reads a request body up to SMALL_BODY (32 KiB) into memory. */
    const val SAMPLE_MAX = 24 * 1024
    /** Samples kept for analysis, newest win; the oldest goes first. */
    const val SAMPLES_MAX = 8
    private val PAGES = setOf("home", "feed", "search", "watch", "other")

    data class Report(val group: String, val primary: Int, val chosen: Int, val delta: Int, val page: String, val hash: String, val sampleBytes: Int, val hidden: Int = 0)

    /** Parse "/__ytf_health?v=1&g=containers&p=0&c=31&dp=-2&pg=search&h=1a2b3c4d&n=9000". Null when it is not a report this build understands. */
    fun parse(target: String): Report? {
        val q = target.substringAfter('?', "")
        if (q.isEmpty()) return null
        val m = HashMap<String, String>(8)
        for (kv in q.split('&')) {
            val i = kv.indexOf('=')
            if (i <= 0 || i > 3) continue          /* one-letter keys only: anything else is not this beacon */
            val k = kv.substring(0, i)
            val v = kv.substring(i + 1)
            /* a value this beacon never writes (percent-encoded junk, a space, a URL) means this is not our beacon at all: the
               whole report is refused. Dropping the value instead would let a crafted request through with page="other" and a zero
               count, which reads like a real "everything is fine" report. */
            if (v.length > 16) return null
            if (!v.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
            m[k] = v
        }
        if (m["v"] != SCHEMA.toString()) return null
        val group = m["g"] ?: return null
        if (group !in InjectEvidence.HEALTH_GROUPS) return null
        val page = m["pg"] ?: "other"
        if (page !in PAGES) return null
        return Report(group, num(m["p"]), num(m["c"]), num(m["dp"], 0, true), page, m["h"] ?: "", num(m["n"]), num(m["hid"]))
    }

    /** A count from the query: digits only and clamped, so a crafted beacon cannot put a negative or huge number in the ledger. */
    private fun num(s: String?, def: Int = 0, signed: Boolean = false): Int {
        if (s.isNullOrEmpty()) return def
        val neg = signed && s.startsWith('-')
        val t = if (neg) s.substring(1) else s
        if (t.isEmpty() || !t.all { it in '0'..'9' }) return def
        val v = t.toLongOrNull() ?: return def
        val clamped = if (v > 1_000_000L) 1_000_000L else v
        return (if (neg) -clamped else clamped).toInt()
    }

    @Volatile private var dir: File? = null

    /** Called once at startup with the app's private files dir (PageInjector has the context). Without it a report still reaches the
     *  in-memory ledger and the Home line, but no sample is written. */
    fun init(filesDir: File) {
        val d = File(filesDir, "selector-health")
        try { d.mkdirs() } catch (_: Exception) { }
        dir = if (d.isDirectory) d else null
    }

    fun dir(): File? = dir

    /** Keep the sample the page sent, with a first line a person can read: what died, whether it was recovered, what was hidden.
     *  One file per page (group + hash), the newest [SAMPLES_MAX] kept. Returns the file written, or null when there is nothing to write. */
    @Synchronized fun record(r: Report, body: ByteArray, now: Long): File? {
        val d = dir ?: return null
        Dbg.i("YTF-HEALTH", line(r, now))   /* the same line, for a developer reading logcat */
        if (body.isEmpty() || body.size > SAMPLE_MAX) return null
        return try {
            val f = File(d, sampleName(r))
            if (!f.exists()) { f.writeBytes(header(r, now) + body); trim(d) } else { f.setLastModified(now) }
            f
        } catch (_: Exception) { null }
    }

    /** One readable line: the verdict, the counts, the page and the sample it belongs to. */
    fun line(r: Report, now: Long): String {
        /* comments load lazily, so a corpus of real pages has no page where they are rendered: a comments group at 0 is
           "not verifiable from the captures yet", not evidence that YouTube removed it */
        val verdict = when {
            r.primary > 0 -> "OK"
            r.chosen > 0 -> "RECOVERED"
            r.group == "comments" -> "UNVERIFIED"
            else -> "DEAD"
        }
        return Instant.ofEpochMilli(now).toString() + "  " + r.group.padEnd(12) + " " + verdict.padEnd(9) +
            " primary=" + r.primary + " recovered=" + r.chosen + " hidden=" + r.hidden + " page=" + r.page +
            (if (r.sampleBytes > 0) " sample=" + sampleName(r) else "")
    }

    /** The evidence line travels with the sample, as an HTML comment, so the file explains itself. */
    private fun header(r: Report, now: Long): ByteArray = ("<!-- ytf selector health: " + line(r, now) + " -->\n").toByteArray()

    /** The name of the sample file for this report: group + hash, so the same page twice is one file. */
    fun sampleName(r: Report): String = r.group + "-" + (r.hash.ifEmpty { "nohash" }) + ".html"

    /** Samples: the newest [SAMPLES_MAX] are kept. Only files this store names are touched. */
    private fun trim(d: File) {
        try {
            val files = d.listFiles { f -> f.isFile && f.name.endsWith(".html") }?.sortedBy { it.lastModified() } ?: return
            if (files.size <= SAMPLES_MAX) return
            for (f in files.take(files.size - SAMPLES_MAX)) f.delete()
        } catch (_: Exception) { }
    }
}
