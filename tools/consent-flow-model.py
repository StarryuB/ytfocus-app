#!/usr/bin/env python3
"""Model of the VPN consent paths (Home + notification), written from the z20 code. Run: python3 tools/consent-flow-model.py
State: consent (system holds it), running, denied (Home rememberSaveable), startReq (NotifTargets.startRequested).
Each path is one function from the code; scenarios are event sequences. Prints the end state and flags a stuck or stale result.
HOME_CLEARS_DENIED_ON_START mirrors the one-line change: startFilter sets denied=false first (SetupScreen.onVpn already does)."""
import itertools, sys
HOME_CLEARS_DENIED_ON_START = len(sys.argv) > 1 and sys.argv[1] == "fix"
GUARD_LAUNCH = HOME_RECHECKS_RUNNING = HOME_CLEARS_DENIED_ON_START   # "fix" = both Home changes: denied reset and try/catch around launch()
class S:
    def __init__(s): s.consent=False; s.running=False; s.denied=False; s.startReq=False; s.dialog=0; s.revoked_alert=False; s.crashed=False; s.no_dialog=False; s.starts_while_running=0
    def start_filter(s):                       # HomeScreen.startFilter
        if s.running: s.starts_while_running+=1   # startFilter has no isRunning check; the service ignores it (StartGate.step NOTHING)
        if HOME_CLEARS_DENIED_ON_START: s.denied=False
        if not s.consent: s.dialog+=1          # vpnPerm.launch(prep)
        else: s.running=True                   # startForegroundService
    def dialog_result(s, ok):                  # ConsentPolicy: only RESULT_OK grants
        assert s.dialog>0; s.dialog-=1
        if ok: s.denied=False; s.consent=True; s.running=True
        else: s.denied=True
    def stop(s): s.running=False
    def revoke(s): s.consent=False; s.running=False; s.revoked_alert=True      # onRevoke (other VPN or Settings): alert with start tap
    def other_vpn_took_over(s): s.revoke()
    def rotate(s): pass                        # denied is rememberSaveable, launcher result is restored: state is kept
    def alert_tap(s, setup_done=True):         # MainActivity.takeStartExtra -> launchAction(start, setupDone, running)
        if setup_done and not s.running: s.startReq=True
    def home_composed(s):                      # LaunchedEffect(startRequested): takeStartRequest -> startFilter
        if s.startReq:
            s.startReq=False
            if HOME_RECHECKS_RUNNING and s.running: return   # `takeStartRequest() && !isRunning`: the flag is consumed, no start
            s.start_filter()
    def grant_elsewhere(s): s.consent=True     # always-on set up in system Settings
    def start_filter_nodialog(s):              # device without the VPN confirmation activity: launch() throws ActivityNotFoundException
        if HOME_CLEARS_DENIED_ON_START: s.denied=False
        if not s.consent:
            if GUARD_LAUNCH: s.no_dialog=True
            else: s.crashed=True
        else: s.running=True
    def watchdog_start(s): s.running=True      # the watchdog restarts the filter while the user is elsewhere
    def shown_error(s): return "vpn_failed" if (s.no_dialog and not s.running) else "vpn_denied" if (s.denied and not s.running) else None
def run(name, events):
    s=S(); log=[]
    for e in events:
        a=e[0]; arg=e[1:]; getattr(s,a)(*arg); log.append(a+("("+",".join(map(str,arg))+")" if arg else ""))
    print("%-34s %s -> running=%s consent=%s dialogs=%d error=%s" % (name, " ".join(log), s.running, s.consent, s.dialog, s.shown_error())); return s
bad=0
def expect(s, cond, why):
    global bad
    if not cond: bad+=1; print("   PROBLEM:", why)
# 1 first run, user accepts
s=run("first run, OK", [("start_filter",),("dialog_result",True)]); expect(s, s.running and not s.denied, "should run")
# 2 cancel, retry, accept
s=run("CANCELED then retry OK", [("start_filter",),("dialog_result",False),("start_filter",),("dialog_result",True)]); expect(s, s.running and s.shown_error() is None, "retry must reach consent again")
# 3 CANCELED: error shown, retry possible
s=run("CANCELED", [("start_filter",),("dialog_result",False)]); expect(s, s.shown_error()=="vpn_denied" and s.dialog==0, "denied line, no loop")
# 4 revoked, then start from the alert tap while Home is open
s=run("revoked, alert tap, Home", [("start_filter",),("dialog_result",True),("revoke",),("alert_tap",),("home_composed",),("dialog_result",True)]); expect(s, s.running, "alert tap must reach consent")
# 5 other VPN took over: same as revoke
s=run("other VPN, big button", [("start_filter",),("dialog_result",True),("other_vpn_took_over",),("start_filter",),("dialog_result",True)]); expect(s, s.running, "must re-enter consent")
# 6 rotation while the dialog is open
s=run("rotate during dialog", [("start_filter",),("rotate",),("dialog_result",True)]); expect(s, s.running, "result must not be lost")
# 7 alert tap from a cold app: startReq waits for Home
s=run("alert tap cold, Home later", [("alert_tap",),("home_composed",),("dialog_result",True)]); expect(s, s.running, "start request must be taken")
# 8 CANCELED, consent then granted elsewhere (always-on in Settings), start, stop: stale error?
s=run("CANCELED, grant elsewhere, stop", [("start_filter",),("dialog_result",False),("grant_elsewhere",),("start_filter",),("stop",)]); expect(s, s.shown_error() is None, "a stale 'vpn_denied' shows after Stop although the user started it without a refusal")
# 9 CANCELED then alert tap with consent already there
s=run("CANCELED, grant elsewhere, alert", [("start_filter",),("dialog_result",False),("grant_elsewhere",),("alert_tap",),("home_composed",),("stop",)]); expect(s, s.shown_error() is None, "same stale line through the alert path")
# 10 device without the confirmation activity
s=run("no dialog activity", [("start_filter_nodialog",)]); expect(s, not s.crashed and s.shown_error()=="vpn_failed", "launch() throws ActivityNotFoundException: the app ends instead of showing a line")
# 11 alert tapped while Settings is open, the watchdog restarts the filter, user returns to Home
s=run("late start request", [("alert_tap",),("watchdog_start",),("home_composed",)]); print("   start intents sent while running = %d (the service ignores them: StartGate.step NOTHING, which returns before any startForeground call)" % s.starts_while_running); expect(s, s.starts_while_running == 0, "Home sends a second START intent although the filter already runs")
print("PROBLEMS: %d%s" % (bad, " (with the one-line fix)" if HOME_CLEARS_DENIED_ON_START else ""))
sys.exit(1 if bad else 0)
