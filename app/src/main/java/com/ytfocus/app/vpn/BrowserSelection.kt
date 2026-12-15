package com.ytfocus.app.vpn

/**
 * Which installed browsers the tun covers. Pure (no Android types): the picker, the service and the tests all ask this one
 * object, so "the filter covers what the user turned on, and never nothing" has a single definition.
 */
object BrowserSelection {
    /** A stored choice, or null when there is none: a fresh install, a build from before the picker, or a damaged value.
     *  The stored form is the package names joined by "\n" (package names contain no newline), which reads back as a set. */
    fun decode(stored: String?): Set<String>? =
        stored?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()?.takeIf { it.isNotEmpty() }

    fun encode(chosen: Set<String>): String = chosen.filter { it.isNotBlank() }.sorted().joinToString("\n")

    /** What the tun covers: the chosen packages that are installed, in catalog order.
     *  Nothing chosen (never asked, or every chosen browser has since been uninstalled) reads as every installed browser:
     *  a tun that covers no app filters nothing while telling the user it is on. */
    fun effective(chosen: Set<String>?, installed: List<String>): List<String> {
        if (installed.isEmpty()) return emptyList()
        val picked = installed.filter { chosen == null || it in chosen }
        return picked.ifEmpty { installed }
    }

    /** The set to store after the user flips one row. Turning off the last remaining browser is refused (the filter would cover nothing). */
    fun toggle(chosen: Set<String>?, installed: List<String>, pkg: String, on: Boolean): Set<String> {
        val base = effective(chosen, installed).toSet()
        if (on) return base + pkg
        if (pkg !in base || base.size <= 1) return base
        return base - pkg
    }

    /** A row may be turned off only while another one stays on (the picker greys the last switch and says why). */
    fun canTurnOff(chosen: Set<String>?, installed: List<String>, pkg: String): Boolean {
        val base = effective(chosen, installed)
        return pkg in base && base.size > 1
    }

    /** Whether the picker's switch for [pkg] can be flipped at all. Turning a browser ON is always allowed; the only
     *  switch that is held is the last one that is on (off would leave the filter covering nothing). The rig on
     *  2026-12-15 caught the earlier rule (on, or more than one chosen) greying out an OFF browser whenever it was the
     *  only one left on the phone: after switching Vivaldi off, its own switch could not switch it back on. */
    fun rowEnabled(chosen: Set<String>?, installed: List<String>, pkg: String): Boolean =
        if (pkg in effective(chosen, installed)) canTurnOff(chosen, installed, pkg) else true

    /** The tun must be rebuilt when the covered set changes: a browser was installed, removed, enabled, disabled, or the user flipped a row. */
    fun needsRebuild(established: Set<String>, now: Set<String>): Boolean = established != now
}
