package com.ytfocus.app.inject

import android.content.Context

/** Builds the <style>+<script> payload once per config version and splices it into HTML pages. */
/** What the proxy needs from the page injector (a seam so the relay can be tested without Android). */
fun interface HtmlProcessor { fun process(html: String, host: String, exemptShow: Boolean): String }

/** Version and value in one immutable snapshot, so a reader never pairs a new version with an old value. */
internal class VersionedCache {
    private class Snap(val version: Int, val value: String)
    @Volatile private var snap: Snap? = null
    fun get(version: Int, build: () -> String): String {
        snap?.let { if (it.version == version) return it.value }
        val v = build()
        snap = Snap(version, v)
        return v
    }
}

class PageInjector(ctx: Context) : HtmlProcessor {

    private val bundledCss: String = ctx.assets.open("injection.css").bufferedReader().use { it.readText() }
    private val jsTemplate: String = ctx.assets.open("injection.js").bufferedReader().use { it.readText() }

    private val bundledList: FilterList? by lazy {
        try { FilterList.parse(ctx.assets.open("filters.json").bufferedReader().use { it.readText() }) } catch (_: Exception) { null }
    }
    private fun bundledSelectors(): String? = bundledList?.selectorsJson

    private val cache = VersionedCache()

    init { SelectorHealth.init(ctx.filesDir) }   /* selector-health samples and ledger live under filesDir/selector-health */

    private fun payload(): String {
        val v = FilterConfig.version
        return cache.get(v) { build() }
    }

    private fun build(): String {
        val fl = Filters.current
        val css = if (fl.version > 0) fl.css else bundledCss
        val js = jsTemplate.replace("__YTF_SELECTORS__", Filters.effectiveSelectors(fl, bundledSelectors())).replace("__YTF_CONFIG__", FilterConfig.current.toJson())
        val p = "<style id=\"ytf-css\">$css</style>\n<script id=\"ytf-js\">$js</script>\n"
        return p
    }

    override fun process(html: String, host: String, exemptShow: Boolean): String {
        if (!FilterConfig.isTarget(host)) return html
        Filters.refresh()
        val filtered = filterEmbedded(html, exemptShow)
        val p = payload()
        return splice(filtered, p)
    }

    companion object {
        /** filterEmbedded that says when the embedded ytInitialData was NOT filtered: too deep, or the assignment was not found / cut off / not JSON. */
        internal fun filterEmbeddedCounted(html: String, exemptShow: Boolean, onSkipped: () -> Unit): String {
            var out = html
            val cfg = FilterConfig.current
            if (cfg.needsJsonFilter() && out.contains("ytInitialData")) {
                var ran = false
                out = EmbeddedJson.rewriteVar(out, "ytInitialData") {
                    val o = JsonFilter.processInitialDataChecked(it, exemptShow)
                    /* text this filter cannot use (cut off, not JSON at all, or nested past MAX_WALK_DEPTH) is NOT the assignment:
                       the scan keeps looking for the real one. An earlier mention such as `ytInitialData = {` in a <title>, a
                       comment or an attribute can have its brace closed by a `}` further down the page (a `}` inside a
                       single-quoted JS string, a regex or an HTML comment); taking that as the assignment swallowed the real
                       ytInitialData and left the whole page unfiltered (MentionBeforeDataTest). A page whose only assignment is
                       unreadable is still one skip: the firstAssignment test below counts it, as it did before. */
                    if (!o.filtered) throw EmbeddedJson.NotJson()
                    ran = true
                    o.text
                }
                if (!ran && EmbeddedJson.firstAssignment(out, "ytInitialData") >= 0) onSkipped()   /* a real assignment that could not be filtered; a mere mention is not a skip */
            }
            /* same rule for the player blob; only asked when one of its three switches is on, so a page with all three off is
               not scanned for a second assignment at all */
            if (out.contains("ytInitialPlayerResponse") && (cfg.hideEndscreen || cfg.hideEndcards || cfg.disableAutoplay)) {
                out = EmbeddedJson.rewriteVar(out, "ytInitialPlayerResponse") {
                    val o = JsonFilter.processPlayerChecked(it)
                    if (!o.filtered) throw EmbeddedJson.NotJson()
                    o.text
                }
            }
            return out
        }

        /** Puts [payload] before the real </head>: one that sits inside a <script>/<style> body or a comment is skipped
            (YouTube inlines JS strings containing "</head>"). No real closing tag: payload goes first. */
        fun splice(html: String, payload: String): String {
            val i = headClose(html)
            if (i >= 0) return html.substring(0, i) + payload + html.substring(i)
            /* no real </head> (its end tag is optional): keep a leading doctype first, or the page falls into quirks mode */
            val e = doctypeEnd(html)
            if (e < 0) return if (html.startsWith("\uFEFF")) "\uFEFF" + payload + html.substring(1) else payload + html
            return html.substring(0, e) + payload + html.substring(e)
        }

        /** End of a leading doctype, looking past a BOM, whitespace and comments (all legal before it); -1 when the page has none. */
        internal fun doctypeEnd(html: String): Int {
            var i = 0
            while (i < html.length) {
                val c = html[i]
                if (c == '\uFEFF' || c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u000C') { i++; continue }
                if (html.startsWith("<!--", i)) { val e = html.indexOf("-->", i + 4); if (e < 0) return -1; i = e + 3; continue }
                break
            }
            if (!html.startsWith("<!doctype", i, ignoreCase = true)) return -1
            val g = html.indexOf('>', i)
            return if (g < 0) -1 else g + 1
        }

        /** Elements the parser keeps inside <head> (HTML "in head" insertion mode). Any other start tag, custom elements included, closes the head implicitly. */
        private val HEAD_OK = setOf("html", "head", "base", "basefont", "bgsound", "link", "meta", "title", "noscript", "noframes", "style", "script", "template")
        private fun nameAt(html: String, k: Int): String {
            var e = k
            while (e < html.length && (html[e] in 'a'..'z' || html[e] in 'A'..'Z' || html[e] in '0'..'9' || html[e] == ':' || html[e] == '_' || html[e] == '-')) e++
            return html.substring(k, e).lowercase()
        }

        /** Where the payload goes: the real </head>, or, when an explicit <head> is closed earlier by an element that cannot live in it
            (YouTube desktop: <custom-style>), the start of that element, so the payload stays inside the head. Unsure: the real </head>. */
        internal fun headClose(html: String): Int {
            var i = 0
            var bangEnd = Int.MIN_VALUE   /* the "--!>" cursor: looked for once per scan, and only when a comment is met */
            var st = 0                    /* 0: before <head>, 1: inside an explicit <head>, -1: not sure (old behaviour) */
            var cand = -1                 /* first element that closed the head implicitly: used only when a real </head> follows (else the old fallback) */
            var supp: String? = null      /* inside <noscript> (raw text with scripting on) or <template>: no implicit-close detection */
            var depth = 0
            while (true) {
                i = html.indexOf('<', i)
                if (i < 0) return -1
                if (html.startsWith("<!--", i)) {
                    /* HTML: "<!-->" and "<!--->" are whole (empty) comments; otherwise it ends at the first "-->" or "--!>" */
                    if (html.startsWith("<!-->", i)) { i += 5; continue }
                    if (html.startsWith("<!--->", i)) { i += 6; continue }
                    val a = html.indexOf("-->", i + 4)
                    /* "--!>" is rare, so looking for it again per comment made the scan quadratic: every comment paid a whole-document
                       scan that returned -1 (50 000 comments on a 1 M page: 4.5 s). One cursor for the whole scan, advanced past the
                       comments already read: a page without one pays a single scan, and a page with no comment pays none. */
                    if (bangEnd == Int.MIN_VALUE) { bangSearches.incrementAndGet(); bangEnd = html.indexOf("--!>") }
                    while (bangEnd in 0 until i + 4) { bangSearches.incrementAndGet(); bangEnd = html.indexOf("--!>", bangEnd + 4) }
                    val b = bangEnd
                    val e = if (a < 0) b else if (b < 0) a else minOf(a, b)
                    if (e < 0) return -1; i = e + (if (e == b) 4 else 3); continue
                }
                if (html.startsWith("</head", i, ignoreCase = true)) {
                    val c = html.getOrNull(i + 6)
                    if (c == '>' || c == null || c.isWhitespace()) return if (cand >= 0) cand else i
                }
                val n1 = html.getOrNull(i + 1)
                if (n1 == '!' || n1 == '?' || (n1 == '/' && html.getOrNull(i + 2).let { it != null && it != '>' && !(it in 'a'..'z' || it in 'A'..'Z') })) {
                    /* bogus comment (CDATA outside foreign content, <?pi?>, <!x>, </ x>): the parser ends it at the first ">" */
                    val g = html.indexOf('>', i + 2); if (g < 0) return -1; i = g + 1; continue
                }
                if (n1 == '/' && html.getOrNull(i + 2)?.let { it in 'a'..'z' || it in 'A'..'Z' } == true) {
                    /* an end tag other than </head>: its attributes are ignored and it ends at the first ">" */
                    if (supp != null && nameAt(html, i + 2) == supp && --depth == 0) supp = null
                    val g = html.indexOf('>', i + 2); if (g < 0) return -1
                    /* the parser reads quoted attribute values in end tags, this scan stops at the first ">": not sure where the head ends, so stop looking for an implicit close */
                    if (st == 1 && (html.indexOf('"', i).let { it in 0 until g } || html.indexOf('\'', i).let { it in 0 until g })) st = -1
                    i = g + 1; continue
                }
                if (n1?.let { it in 'a'..'z' || it in 'A'..'Z' } != true) { i++; continue }
                val nm = nameAt(html, i + 1)
                if (supp != null) { if (nm == supp) depth++ }
                else if (st == 0) { if (nm == "head") st = 1 else if (nm != "html") st = -1 }
                else if (st == 1) {
                    if (nm !in HEAD_OK) { cand = i; st = -1 }   /* the parser closed the head right here: the payload goes before this element (if a real </head> follows) */
                    else if (nm == "noscript" || nm == "template") { supp = nm; depth = 1 }
                }
                /* a start tag: skip to its end, so a ">" or "</head>" inside a quoted attribute value is not a tag */
                val gt = tagEnd(html, i)
                if (gt < 0) return -1
                val raw = rawTextTag(html, i)
                if (raw != null) {
                    val e = if (raw == "script") scriptEnd(html, gt + 1) else html.indexOf("</$raw", gt, ignoreCase = true)
                    if (e < 0) return -1
                    i = e + 2 + raw.length; continue
                }
                i = gt + 1
            }
        }

        private val bangSearches = java.util.concurrent.atomic.AtomicInteger(0)
        /** How many "--!>" lookups headClose has made since the process started: one per page, not one per comment (a test pins it). */
        fun bangSearches(): Int = bangSearches.get()

        /** Index of the "</script" that ends a script whose body starts at [from], following the HTML script-data states:
            "<!--" escapes, "<script" inside an escape double-escapes, and in that state "</script" does not end the element. -1 when unterminated. */
        internal fun scriptEnd(html: String, from: Int): Int {
            var st = 0; var j = from
            fun delim(c: Char?) = c == null || c == '>' || c == '/' || c.isWhitespace()
            while (j < html.length) {
                val c = html[j]
                if (c != '<' && c != '-') { j++; continue }
                if (st == 0 && html.startsWith("<!--", j)) { j += 4; while (j < html.length && html[j] == '-') j++; st = if (html.getOrNull(j) == '>') 0 else 1; continue }
                if (st != 0 && html.startsWith("-->", j)) { st = 0; j += 3; continue }
                if (html.startsWith("</script", j, ignoreCase = true) && delim(html.getOrNull(j + 8))) { if (st == 2) { st = 1; j += 8; continue }; return j }
                if (st == 1 && html.startsWith("<script", j, ignoreCase = true) && delim(html.getOrNull(j + 7))) { st = 2; j += 7; continue }
                j++
            }
            return -1
        }

        /** Index of the ">" that ends the start tag at [i]; quotes count only right after "=". -1 when unterminated. */
        private fun tagEnd(html: String, i: Int): Int {
            var k = i + 1
            while (k < html.length) {
                val c = html[k]
                if (c == '>') return k
                if (c == '"' || c == '\'') {
                    var p = k - 1
                    while (p > i && html[p].isWhitespace()) p--
                    if (html[p] == '=') { val e = html.indexOf(c, k + 1); if (e < 0) return -1; k = e + 1; continue }
                }
                k++
            }
            return -1
        }

        /** Elements whose content is raw text or RCDATA: a "</head>" inside is data, not a tag. */
        private fun rawTextTag(html: String, i: Int): String? {
            for (t in arrayOf("script", "style", "textarea", "title", "xmp", "iframe", "noembed", "noframes")) {
                if (html.startsWith("<$t", i, ignoreCase = true)) {
                    val c = html.getOrNull(i + 1 + t.length)
                    if (c == '>' || c == '/' || (c != null && c.isWhitespace())) return t
                }
            }
            return null
        }
    }

    /** Data-level filtering of the JSON blobs YouTube embeds in its HTML. */
    private fun filterEmbedded(html: String, exemptShow: Boolean = false): String =
        filterEmbeddedCounted(html, exemptShow) { InjectEvidence.tracker.jsonSkipped() }

}
