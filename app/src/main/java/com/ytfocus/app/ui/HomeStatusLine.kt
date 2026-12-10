package com.ytfocus.app.ui

/** The Home status line. "On" is only said when the filter can really filter: a detected Wi-Fi proxy means YouTube is not filtered, so that reads as "on, nothing filtered yet". */
enum class StatusLine { ON, NEEDS_CERT, ON_IDLE, OFF, CHECKING }

internal fun homeStatusLine(running: Boolean, certInstalled: Boolean?, paused: Boolean, warnNoPages: Boolean, proxy: Boolean = false): StatusLine =
    if (!running) StatusLine.OFF
    else if (certInstalled == false || paused) StatusLine.NEEDS_CERT
    else if (certInstalled == null) StatusLine.CHECKING   /* the scan has not answered: say so with the existing "Checking" text instead of "on" */
    else if (warnNoPages || proxy) StatusLine.ON_IDLE
    else StatusLine.ON
