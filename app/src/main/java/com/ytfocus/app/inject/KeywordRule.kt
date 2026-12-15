package com.ytfocus.app.inject

/**
 * Line syntax of the keyword box and of a topic's keyword box, and the limits a line has to respect.
 * injection.js (parseKw / parseList) implements the same table; ParityCorpusTest and tests/dom-regression/kw-rules-test.mjs hold the two together.
 *
 *   word / two words      contains (the default when the box matches whole words is off)
 *   ~word                 contains, even when the box matches whole words by default
 *   =word                 whole word: the characters on both sides are not letters, digits or marks
 *   ^word                 the title or the channel starts with it
 *   re:pattern            regular expression, run on the normalised text (lowercase, accents folded)
 *   ... !word             exclusion: the line does not block a text that also matches "word"
 *   ... !=word            exclusion, whole word
 *   #@Channel             every line after it belongs to that channel until the next #@ line
 *   #@                    back to every channel
 *
 * A "#" that is not "#@" is an ordinary keyword character (people block "#shorts"), so the box has no comment lines;
 * the import/export file format has them (see KeywordIo).
 */
object KeywordRule {
    /** A pattern longer than this is refused: a keyword line is at most 200 characters and a regex is meant to be short. */
    const val MAX_REGEX_PATTERN = 120
    /** A regular expression is not run on a text longer than this (card titles and channel names are short; this bounds the work per card). */
    const val MAX_REGEX_TEXT = 400
    /** More regex lines than this are ignored, so a pasted list cannot make every card pay for hundreds of patterns. */
    const val MAX_REGEX_RULES = 50
    const val REGEX_PREFIX = "re:"
    /** "ch:Name": block every video of that channel, whatever its title (the box's own channel rule; Topics have their own list). */
    const val CHANNEL_PREFIX = "ch:"
    const val SCOPE_PREFIX = "#@"
    /** A single evaluation of a pattern that takes longer than this is refused from then on: the card is judged as if the line were not there. */
    @Volatile var regexSingleBudgetMs: Double = 8.0
    /** Patterns refused for running too long, in the order they were refused (bounded). The UI can say how many lines are off. */
    val disabledPatterns = java.util.concurrent.ConcurrentLinkedQueue<String>()
    fun reportSlowPattern(pattern: String) { if (disabledPatterns.size < 100) disabledPatterns.add(pattern) }
    fun clearSlowPatterns() { disabledPatterns.clear() }
    /** The scope that means "every channel" (a "#@" line with nothing after it). */
    const val SCOPE_ALL = ""

    enum class Issue {
        /** The pattern does not compile: the line never matches, the editor says so. */
        INVALID_PATTERN,
        /** A nested quantifier such as (a+)+ backtracks exponentially on a near miss: refused, see [isUnsafe]. */
        UNSAFE_PATTERN,
        /** More than [MAX_REGEX_RULES] regex lines: the rest is ignored. */
        TOO_MANY_PATTERNS
    }

    /** (a+)+, (a*)*, ([a-z]+)* and friends: a group that already quantifies, quantified again. Linear time, no backtracking of its own. */
    private val NESTED_QUANTIFIER = Regex("\\([^()]*[*+][^()]*\\)\\s*[*+]")
    /** A backreference can turn any pattern into a long backtrack; the keyword box does not need them. */
    private val BACKREFERENCE = Regex("\\\\[1-9]")

    /** True when [pattern] is refused for the page and the JSON filter: it can backtrack exponentially on a title that nearly matches. */
    fun isUnsafe(pattern: String): Boolean = NESTED_QUANTIFIER.containsMatchIn(pattern) || BACKREFERENCE.containsMatchIn(pattern)

    fun compile(pattern: String): Regex? = try {
        Regex(pattern)
    } catch (_: Throwable) {
        null   /* PatternSyntaxException, and a StackOverflowError on a deeply nested pattern */
    }

    /** Why [pattern] cannot be used, or null when it can. [count] is how many regex lines came before it. */
    fun patternIssue(pattern: String, count: Int = 0): Issue? = when {
        pattern.isBlank() -> Issue.INVALID_PATTERN
        pattern.length > MAX_REGEX_PATTERN -> Issue.INVALID_PATTERN
        isUnsafe(pattern) -> Issue.UNSAFE_PATTERN
        compile(pattern) == null -> Issue.INVALID_PATTERN
        count >= MAX_REGEX_RULES -> Issue.TOO_MANY_PATTERNS
        else -> null
    }

    /** The channel a "ch:" line blocks, normalised; null when the line is not a channel rule. */
    fun channelOf(line: String, viIy: Boolean = false): String? {
        val s = line.trim()
        if (!s.startsWith(CHANNEL_PREFIX)) return null
        val name = JsonFilter.norm(s.substring(CHANNEL_PREFIX.length).trim().trimStart('=', '^'), viIy)
        return name.ifEmpty { null }
    }

    /** The channel names a box blocks outright ("ch:" lines), in order, duplicates dropped. */
    fun channelLines(lines: List<String>, viIy: Boolean = false): List<String> {
        val out = LinkedHashSet<String>()
        for (l in lines) channelOf(l, viIy)?.let { out.add(it) }
        return out.toList()
    }

    /** The channel a "#@" line scopes to, normalised; null when the line is not a scope line. */
    fun scopeOf(line: String, viIy: Boolean = false): String? {
        val s = line.trim()
        if (!s.startsWith(SCOPE_PREFIX)) return null
        return JsonFilter.norm(s.substring(SCOPE_PREFIX.length).trim(), viIy)
    }

    /**
     * The keyword box as rules. A "#@Channel" line sets the scope of the lines after it, a blank scope line puts them back to
     * every channel, and a line the matcher cannot use is dropped (an empty phrase, a refused pattern). The order of the lines
     * does not matter to matching; it only decides which scope a line belongs to.
     */
    fun parseLines(lines: List<String>, defaultWord: Boolean = false, allowRegex: Boolean = true, viIy: Boolean = false): List<JsonFilter.Kw> {
        var scope = SCOPE_ALL
        var regex = 0
        val out = ArrayList<JsonFilter.Kw>(lines.size)
        for (raw in lines) {
            scopeOf(raw, viIy)?.let { scope = it; return@let }
            if (raw.trim().startsWith(SCOPE_PREFIX)) continue
            if (raw.trim().startsWith(CHANNEL_PREFIX)) continue   /* a "ch:" line is a channel rule (or an empty one), never a keyword */
            val kw = JsonFilter.Kw(raw, scope, defaultWord, allowRegex, viIy)
            if (!kw.enabled) continue
            if (kw.mode == 3) { if (regex >= MAX_REGEX_RULES) continue; regex++ }
            out.add(kw)
        }
        return out
    }
}
