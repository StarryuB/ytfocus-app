package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject

/** A topic: keywords + channels with a mode. SHOW = only matching videos stay; HIDE = matching videos go. */
data class Topic(
    val name: String,
    val show: Boolean = false,
    val enabled: Boolean = true,
    val keywords: List<String> = emptyList(),
    val channels: List<String> = emptyList(),
    /** Id of the preset this topic was added from, so the preset list stays right when the language changes. */
    val preset: String = "",
    /** Stable identity (survives edits, deletes elsewhere and Undo); blank only on a Topic built in code and not yet stored. */
    val id: String = ""
) {
    /** Equality is by content, not by id: the id is identity metadata (a fresh copy of the same topic is still "the same topic" to every content check). Find a topic by id with [Topics.replaceById]. */
    override fun equals(other: Any?): Boolean = other is Topic && name == other.name && show == other.show && enabled == other.enabled &&
        keywords == other.keywords && channels == other.channels && preset == other.preset
    override fun hashCode(): Int = listOf(name, show, enabled, keywords, channels, preset).hashCode()
}

object Topics {
    /** The three text fields the editor debounces. Mode and On/Off are written on their own and never by this. */
    data class TopicText(val name: String, val keywords: List<String>, val channels: List<String>)

    /** Applies pending text to the STORED topic, so a later mode or On/Off change is not rolled back. */
    fun mergeText(stored: Topic, t: TopicText): Topic = stored.copy(name = capCp(KeywordText.cleanName(t.name), MAX_NAME_CHARS),
        keywords = t.keywords.map { KeywordText.line(it) }.filter { it.isNotEmpty() }.take(KeywordText.MAX_LINES),
        channels = t.channels.map { KeywordText.line(it) }.filter { it.isNotEmpty() }.take(KeywordText.MAX_LINES))
    /** Caps for stored topics (same size as the keyword box: KeywordText). Hostile or runaway JSON cannot grow the injected config without bound. */
    const val MAX_TOPICS = 100
    /** True when no topic can be added: the UI hides Add and Presets instead of letting them do nothing. */
    fun atCap(n: Int): Boolean = n >= MAX_TOPICS
    const val MAX_COMPILED = 20_000
    /** One compiled list goes into EVERY page as JSON: its size is capped too (chars of the lines + 3 for quotes and comma), not only its line count (20000 x 200 chars x 4 lists = 16 MB). */
    const val MAX_COMPILED_CHARS = 256 * 1024
    internal fun capChars(l: List<String>): List<String> {
        var used = 0L; var n = 0
        for (s in l) { used += s.length + 3; if (used > MAX_COMPILED_CHARS) break; n++ }
        return if (n == l.size) l else l.subList(0, n)
    }
    /** Elements looked at when reading a stored list (valid ones stop at MAX_TOPICS). */
    const val MAX_SCAN = 1000
    const val MAX_NAME_CHARS = 200
    const val MAX_PRESET_CHARS = 64
    const val MAX_ID_CHARS = 64
    /** Names, preset ids and ids are cut at a cluster boundary (never inside an NFD letter or an emoji sequence), as the keyword box does. */
    private fun capCp(x: String, n: Int): String = KeywordText.cut(x, n)

    private fun cut(l: String): String = KeywordText.cut(l).trim()

    fun toJson(list: List<Topic>): String {
        val a = JSONArray()
        for (t in list) a.put(JSONObject().put("name", t.name).put("show", t.show).put("enabled", t.enabled)
            .put("keywords", JSONArray(t.keywords)).put("channels", JSONArray(t.channels)).put("preset", t.preset).put("id", t.id))
        return a.toString()
    }

    /** Stored JSON as a list for display and filtering: unreadable JSON reads as no topics. Never use it to decide a write: see [parse]. */
    fun fromJson(s: String?): List<Topic> = parse(s) ?: emptyList()

    /** The stored list for an EDIT: null when the stored text is present but cannot be parsed. An edit then leaves the stored text as it is (writing back the empty fallback would destroy the user's topics for good; a later build can still read them). */
    private fun stored(s: String?): List<Topic>? = if (s.isNullOrBlank()) emptyList() else parse(s)

    /** null: the text is not readable topics JSON (torn write, hand edit). Blank or null is a valid empty list. A writer must not replace unreadable JSON with its own result. */
    fun parse(s: String?): List<Topic>? {
        if (s.isNullOrBlank()) return emptyList()
        return try {
            val a = JSONArray(s.trimStart('\uFEFF'))   /* a UTF-8 byte-order mark from an editor or a restore is not part of the JSON */
            /* the cap counts topics, not elements: junk entries (null, numbers, {}) in front must not use up the slots; the scan itself is bounded */
            val seen = HashSet<String>()
            (0 until minOf(a.length(), MAX_SCAN)).asSequence().mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                fun list(k: String): List<String> {
                    val arr = o.optJSONArray(k) ?: return emptyList()
                    /* strings only: Android's optString turns JSONObject.NULL into the word "null" and numbers/objects into text */
                    return (0 until arr.length()).mapNotNull { (arr.opt(it) as? String)?.let { s -> KeywordText.line(s) } }.filter { it.isNotEmpty() }.take(KeywordText.MAX_LINES)
                }
                fun str(k: String, n: Int): String = capCp((o.opt(k) as? String) ?: "", n)
                /* no stored id (an old install) or a repeated one: "L"+array position, so the same stored text always reads the same ids; the first write stores them */
                var id = str("id", MAX_ID_CHARS).trim()
                if (id.isEmpty() || !seen.add(id)) { id = "L$i"; var k = 0; while (!seen.add(id)) id = "L$i-${++k}" }
                Topic(str("name", MAX_NAME_CHARS), o.optBoolean("show", false), o.optBoolean("enabled", true),
                    list("keywords"), list("channels"), str("preset", MAX_PRESET_CHARS), id)
            }.take(MAX_TOPICS).toList()
        } catch (_: Throwable) { null }   /* Throwable: very deep nesting is a StackOverflowError in the parser */
    }

    /** Edits applied to the stored JSON at write time (inside the DataStore transaction), never to a list a screen read earlier. */
    fun append(json: String?, t: Topic): String { val l = stored(json) ?: return json!!; if (l.size >= MAX_TOPICS) return toJson(l); return toJson(l + fresh(l, t)) }   /* a 101st topic would be written and never read: refuse at the cap */
    /** [t] with an id no topic in [l] has (its own when it is free and not blank). */
    private fun fresh(l: List<Topic>, t: Topic): Topic =
        if (t.id.isNotBlank() && l.none { it.id == t.id }) t
        else t.copy(id = generateSequence { java.util.UUID.randomUUID().toString().take(12) }.first { n -> l.none { it.id == n } })
    /** Replaces the topic with this id, wherever it is now: an editor that opened a topic earlier cannot land on another one after a delete, Undo or add. A gone id changes nothing. The id itself is kept. */
    fun replaceById(json: String?, id: String, f: (Topic) -> Topic): String {
        val l = (stored(json) ?: return json!!).toMutableList()
        val i = l.indexOfFirst { it.id == id }
        if (i >= 0) l[i] = f(l[i]).copy(id = l[i].id)
        return toJson(l)
    }
    fun replaceAt(json: String?, index: Int, f: (Topic) -> Topic): String {
        val l = (stored(json) ?: return json!!).toMutableList()
        if (index in l.indices) l[index] = f(l[index])
        return toJson(l)
    }
    /** Undo of a delete is possible: the list is not full and, for a preset topic, its preset was not added again meanwhile (addPreset allows one topic per preset id). */
    fun canRestore(l: List<Topic>, t: Topic): Boolean = !atCap(l.size) && (t.preset.isEmpty() || l.none { it.preset == t.preset })
    /** Puts [t] back at [index] (clamped to 0..size): the Undo of a delete. Unreadable stored topics are left alone. */
    fun insertAt(json: String?, index: Int, t: Topic): String {
        val l = stored(json) ?: return json!!
        if (!canRestore(l, t)) return toJson(l)
        l.toMutableList().let { m -> m.add(index.coerceIn(0, m.size), fresh(l, t)); return toJson(m) }
    }
    fun removeAt(json: String?, index: Int): String { val l = stored(json) ?: return json!!; return toJson(l.filterIndexed { i, _ -> i != index }) }
    /** Drops the topic at [index] when it is still an untouched default-named topic: blank, or either language's default ("New topic" under EN, "Chủ đề mới" under VI: the name is baked at creation, so a topic made before a language switch is still the untouched default), no keywords, no channels, not a preset. */
    fun removeIfEmpty(json: String?, index: Int, defaultName: String, altDefault: String = defaultName): String {
        val l = stored(json) ?: return json!!
        val t = l.getOrNull(index) ?: return toJson(l)
        val untouched = t.preset.isEmpty() && t.keywords.isEmpty() && t.channels.isEmpty() &&
            (KeywordText.cleanName(t.name).isEmpty() || t.name == defaultName || t.name == altDefault)
        return toJson(if (untouched) l.filterIndexed { i, _ -> i != index } else l)
    }
    /** [removeIfEmpty] for the topic with this id: another topic put in front while the editor was open cannot shift it onto a different one. */
    fun removeIfEmptyById(json: String?, id: String, defaultName: String, altDefault: String = defaultName): String {
        val l = stored(json) ?: return json!!
        val i = l.indexOfFirst { it.id == id }
        return if (i < 0) toJson(l) else removeIfEmpty(toJson(l), i, defaultName, altDefault)
    }
    /** Removes the topic with this id, wherever it is now (the editor's Delete after the list changed under it). A gone id changes nothing. */
    fun removeById(json: String?, id: String): String { val l = stored(json) ?: return json!!; return toJson(l.filter { it.id != id }) }
    /** Where the topic with this id is now, or -1: the Undo puts it back there. */
    fun indexOfId(json: String?, id: String): Int = stored(json)?.indexOfFirst { it.id == id } ?: -1
    /** The title a row shows: a name of only spaces, control or zero-width characters reads as no name (an invisible title cannot be tapped or heard). */
    fun displayName(name: String, default: String): String = KeywordText.cleanName(name).ifEmpty { default }
    fun addPreset(json: String?, name: String, p: Preset): String {
        val l = stored(json) ?: return json!!
        /* by preset id only: a custom topic that happens to have the same name must not stop the preset (it gets its own name below) */
        if (l.any { it.preset == p.id } || l.size >= MAX_TOPICS) return toJson(l)
        val base = KeywordText.cleanName(name).ifEmpty { p.id }
        var n = base; var k = 1
        while (l.any { it.name.equals(n, ignoreCase = true) }) n = "$base ${++k}"
        return toJson(l + fresh(l, Topic(n, p.show, true, p.keywords, preset = p.id)))
    }

    /** Folds enabled topics into the effective filter lists of [base]. */
    fun compile(base: Config, topics: List<Topic>): Config {
        val on = topics.filter { it.enabled }
        val hide = on.filter { !it.show }
        val show = on.filter { it.show }
        /* a line repeated in several topics counts once (KeywordText.dedupe rules: first spelling stays, accents stay distinct), so repeats do not use up the 20,000-line / 256 KiB cap */
        fun cap(src: Sequence<String>): List<String> = capChars(KeywordText.dedupeSeq(src).take(MAX_COMPILED).toList())
        return base.copy(
            keywords = cap(base.keywords.asSequence() + hide.asSequence().flatMap { it.keywords.asSequence() }),
            hideChannels = cap(hide.asSequence().flatMap { it.channels.asSequence() }),
            showKeywords = cap(show.asSequence().flatMap { it.keywords.asSequence() }),
            showChannels = cap(show.asSequence().flatMap { it.channels.asSequence() })
        )
    }
}
