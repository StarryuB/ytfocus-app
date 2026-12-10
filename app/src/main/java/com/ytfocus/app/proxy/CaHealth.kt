package com.ytfocus.app.proxy

internal const val CA_WARN_DAYS = 30

/** caDaysLeft result when the CA could not be read. */
const val CA_DAYS_UNKNOWN = Int.MIN_VALUE

enum class CaNote { NONE, MISSING, PAUSED, EXPIRING, UNKNOWN }

/** What Home should say about the CA. [installed] is null until the store scan finishes. */
fun caNote(installed: Boolean?, daysLeft: Int, paused: Boolean): CaNote = when {
    installed == false -> CaNote.MISSING
    installed == null -> CaNote.NONE
    paused -> CaNote.PAUSED
    daysLeft == CA_DAYS_UNKNOWN -> CaNote.UNKNOWN
    daysLeft <= CA_WARN_DAYS -> CaNote.EXPIRING
    else -> CaNote.NONE
}
