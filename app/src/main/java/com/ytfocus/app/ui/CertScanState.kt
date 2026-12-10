package com.ytfocus.app.ui

/** One rule for what Home and Status believe about "our CA is in the store" after a scan: an unreadable scan (null) keeps what was known. */
internal object CertScanState {
    @Volatile private var known: Boolean? = null
    internal fun reset() { known = null }
    /** [scan] the new answer (null: the store could not be read), [was] what this page knew. Precedence: this scan, then what this page knew, then what any page last learned. Null only when nothing was ever read. */
    fun update(scan: Boolean?, was: Boolean?): Boolean? = (scan ?: (if (was == false || known == false) false else was ?: known)).also { if (it != null) known = it }
}
