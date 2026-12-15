package com.ytfocus.app

/* The languages the app ships. This list is the one place a language is named: L10n reads it for the stored choice,
   the Settings picker builds one row per entry, and the Home row shows the current entry's name.

   Adding a language (docs/I18N.md has the full checklist):
   1. res/values-<tag>/strings.xml with every key of res/values/strings.xml (LanguagesResourceParityTest says which are missing);
   2. a language_<tag> name in every strings.xml, written in that language ("English", "Tiếng Việt");
   3. one Lang line in `all` below.
   Nothing else changes: no screen names a language, no test pins a count of languages.
   tools/strings-xml-audit-test.js fails when a values-* folder and this list disagree. */
object Languages {
    /** [tag] names res/values-<tag> and is the stored choice; [labelRes] names the language in that language. */
    data class Lang(val tag: String, val labelRes: Int)

    /** First entry is the fallback: a stored tag that is not in this list reads as it. The order is the order Settings lists. */
    val all: List<Lang> = listOf(
        Lang("en", R.string.language_en),
        Lang("vi", R.string.language_vi),
        Lang("es", R.string.language_es),
    )

    val fallback: Lang get() = all[0]

    /** Every tag, in list order. */
    val tags: List<String> get() = all.map { it.tag }

    /** The entry for a stored tag; anything unknown (damaged file, another build, null) is the fallback. */
    fun byTag(tag: String?): Lang = all.firstOrNull { it.tag == tag } ?: fallback

    /** The name of a language, in that language. */
    fun labelRes(tag: String?): Int = byTag(tag).labelRes
}
