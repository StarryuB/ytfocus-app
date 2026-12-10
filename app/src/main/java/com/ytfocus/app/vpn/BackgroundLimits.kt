package com.ytfocus.app.vpn

/** System limits that can stop the filter from staying up or restarting; Home says which one and where to lift it. */
object BackgroundLimits {
    enum class Note { NONE, BATTERY, DATA_SAVER }
    /** ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED: Data Saver is on and this app is not whitelisted. */
    const val DATA_SAVER_ENABLED = 3

    /** [restricted]: ActivityManager.isBackgroundRestricted (the user chose "Restricted" battery use). Battery wins: it can kill the filter and block the watchdog's restart. */
    fun pick(restricted: Boolean, dataSaverStatus: Int, running: Boolean, watchdogArmed: Boolean): Note = when {
        restricted && (running || watchdogArmed) -> Note.BATTERY
        running && dataSaverStatus == DATA_SAVER_ENABLED -> Note.DATA_SAVER
        else -> Note.NONE
    }
}
