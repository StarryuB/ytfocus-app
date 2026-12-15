package com.ytfocus.app.vpn

/* The VPN consent is an app-op (ACTIVATE_VPN) and the system can take it back without telling the app:
   a reboot resets it for apps that are not the always-on VPN, and the unused-app revocation does the
   same. A start then fails before establish(), the browser connects unfiltered, and the user believes
   the filter is still on.

   The armed flag cannot carry that intent: it also means "an alarm is pending", and no alarm can bring
   a consent back without a screen. So the user's "on" is kept apart (Watchdog.wantsOn), the retry is
   disarmed, and the app-op itself is read to find out when a start is worth trying again. That read is
   one binder call: it needs no service start, no notification and no exact alarm. */
internal object ConsentGate {
    /** AppOpsManager modes: MODE_ALLOWED 0, MODE_IGNORED 1, MODE_ERRORED 2, MODE_DEFAULT 3. */
    const val MODE_ALLOWED = 0
    const val MODE_IGNORED = 1
    const val MODE_ERRORED = 2

    enum class Op { GRANTED, RESET, UNKNOWN }
    enum class Verdict { START, WAIT }

    /** Only a mode that says "blocked" takes the short path. MODE_DEFAULT is not proof of a reset (the
     *  default for this op is allow) and a mode we could not read is unknown, so both fall through to
     *  VpnService.prepare() inside the service, which is the authoritative check. */
    fun op(mode: Int?): Op = when (mode) {
        MODE_ALLOWED -> Op.GRANTED
        MODE_IGNORED, MODE_ERRORED -> Op.RESET
        else -> Op.UNKNOWN
    }

    /** A blocked app-op means a start cannot succeed: skip it instead of starting a service only to fail. */
    fun verdict(op: Op): Verdict = if (op == Op.RESET) Verdict.WAIT else Verdict.START

    /** While the app-op is blocked, ask again on this cadence. Inexact on purpose: a consent that comes
     *  back within a quarter of an hour is soon enough, and an alarm that usually finds nothing to do must
     *  not need the exact-alarm permission (or spend the one exact slot the restart itself uses). */
    const val PROBE_MS = 15 * 60_000L

    /** The probe cadence while the op is blocked, null when the normal start path applies. */
    fun probeDelayMs(op: Op): Long? = if (op == Op.RESET) PROBE_MS else null
}
