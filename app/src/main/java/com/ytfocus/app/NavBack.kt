package com.ytfocus.app

/** Where Back goes from a page. The certificate page returns to the page that opened it (Home or Status). */
object NavBack {
    fun target(screen: String, certFrom: String, topicsFrom: String = "home"): String = when (screen) {
        "topic" -> "topics"
        "topics" -> topicsFrom
        "cert" -> if (certFrom == "status") "status" else "home"
        "diag" -> "settings"
        else -> "home"
    }
}
