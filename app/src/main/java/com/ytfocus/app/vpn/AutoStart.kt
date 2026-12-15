package com.ytfocus.app.vpn

/** Whether opening the app brings the filter back up without a tap.
 *
 *  Only the user's own last choice counts: pressing Stop is remembered as off, so a later open does not fight the user.
 *  Setup must be finished (a filter without the CA filters nothing) and the service must not already be running.
 *  A force-stop is the one case Android does not allow anyone to undo; opening the app is then the first chance
 *  (the owner 2026-12-10: "mở lại app VPN không tự lên, phải bấm tay"). */
object AutoStart {
    /** wantOn: true = the user left it on, false = the user pressed Stop, null = never chosen (a fresh install).
     *  A finished setup is itself the choice, so the first open after setup starts the filter like any later open
     *  (rig 2026-12-10: install-over + first open left the tun down while Home said the filter was on). */
    fun shouldStart(wantOn: Boolean?, running: Boolean, setupDone: Boolean): Boolean = setupDone && !running && wantOn != false
}

/** The session's setup state: onCreate reads it once, so a wizard that finishes inside the same session has to be adopted
 *  on the next resume or the auto-start branch cannot run until the app is opened again. True is sticky. */
internal fun setupStateAfterResume(current: Boolean?, fast: Boolean?): Boolean? = if (current == true) true else fast
