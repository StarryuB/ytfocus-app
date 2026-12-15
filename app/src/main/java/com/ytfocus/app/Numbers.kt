package com.ytfocus.app

import java.text.NumberFormat
import java.util.Locale

/* A count as the app language writes it: 1,234 in English, 1.234 in Vietnamese, and whatever digits and separators
   the language uses once a third one is added (Arabic-Indic digits, a narrow no-break space in French).

   Only a count built in Kotlin needs this. A %d inside a string resource is already formatted by the resource's own
   locale, so R.string.* stays as it is; a "$n" in Kotlin is ASCII digits with no grouping in every language. */
object Numbers {
    /** [tag] is a language tag from Languages; an unknown tag formats as the fallback language. */
    fun count(tag: String?, n: Int): String =
        NumberFormat.getIntegerInstance(Locale.forLanguageTag(Languages.byTag(tag).tag)).format(n.toLong())
}
