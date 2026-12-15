#!/bin/sh
# lane/rc-browsers: the measurement the shared rig could not finish (its adb kept dropping).
# On a fresh API 34 emulator: install this build plus two official x86_64 browsers, start the filter,
# then flip the Vivaldi switch off and on again, printing the kernel routing rules for each uid after
# every step. `ip rule show` is the ground truth for "the VPN covers this app": Android routes a
# VPN-included uid into the tun table, so a uid with no rule is not filtered at all.
set -u
SERIAL="${SERIAL:-emulator-5554}"
ADB="adb -s $SERIAL"
say() { echo "RIG $*"; }
tap() { python3 tools/rig_tap.py "$1" "$SERIAL" || true; }
screen_has() { $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && $ADB shell cat /sdcard/ui.xml | grep -q "text=\"$1\""; }
uid_of() { $ADB shell pm list packages -U | grep "package:$1 " | grep -o 'uid:[0-9]*' | cut -d: -f2; }
rules() { $ADB shell ip rule show | grep -c "uidrange $1-$1"; }
show() {
  say "rules $1: cromite(uid $U_CROMITE)=$(rules "$U_CROMITE") vivaldi(uid $U_VIVALDI)=$(rules "$U_VIVALDI")"
  $ADB shell ip rule show | grep -E "uidrange ($U_CROMITE|$U_VIVALDI)-" || say "  (no rule for either uid)"
}
# Walk whatever the wizard shows until Home is up: the steps differ when a certificate is already installed.
to_home() {
  i=0
  while [ $i -lt 14 ]; do
    i=$((i+1))
    if screen_has "Turn filter on" || screen_has "Turn filter off"; then return 0; fi
    tap "Not now"; sleep 1
    tap "Done"; sleep 1
    tap "ALLOW"; sleep 1
    tap "Skip"; sleep 1
  done
  return 1
}

say "device: sdk=$($ADB shell getprop ro.build.version.sdk) abi=$($ADB shell getprop ro.product.cpu.abi)"
$ADB install -r -d app/build/outputs/apk/debug/app-debug.apk | tail -1
$ADB install -r -d /tmp/cromite.apk | tail -1
$ADB install -r -d /tmp/vivaldi.apk | tail -1
$ADB shell pm list packages | grep -e cromite -e vivaldi -e com.android.chrome
U_CROMITE=$(uid_of org.cromite.cromite)
U_VIVALDI=$(uid_of com.vivaldi.browser)
say "uids: cromite=$U_CROMITE vivaldi=$U_VIVALDI"

$ADB shell am start -n com.ytfocus.app/.MainActivity >/dev/null 2>&1
sleep 8
if to_home; then say "at Home"; else say "wizard did not reach Home"; fi
tap "Turn filter on"; sleep 3
tap "OK"; sleep 10
if [ "$($ADB shell ip -o link show 2>/dev/null | grep -c tun0)" = "0" ]; then
  # The wizard can leave the filter unstarted on a fresh image. ACTIVATE_VPN is the appop the VPN consent sets, so granting
  # it lets the service build the tun without the dialog; the measurement is about routing, not about the dialog.
  say "starting the service directly (appops ACTIVATE_VPN allow)"
  $ADB shell appops set com.ytfocus.app ACTIVATE_VPN allow
  $ADB shell am start-foreground-service -n com.ytfocus.app/.vpn.YtVpnService -a com.ytfocus.app.START >/dev/null 2>&1
  sleep 10
fi
say "tun0=$($ADB shell ip -o link show 2>/dev/null | grep -c tun0)"
show "both switches on (fresh install, nothing chosen)"
if [ "$($ADB shell ip -o link show 2>/dev/null | grep -c tun0)" = "0" ]; then
  say "filter did not start; app log follows"
  $ADB logcat -d -s YTFocus | tail -20
fi

# Browsers page: one switch per installed browser.
tap "Browsers"; sleep 3
tap "Vivaldi"; sleep 6
say "prefs after switching Vivaldi off: $($ADB shell run-as com.ytfocus.app cat shared_prefs/ytfocus_browsers.xml 2>/dev/null | grep -o 'name="enabled">[^<]*')"
sleep 12
show "Vivaldi switched OFF"

# The other direction: the bug fixed in b7e2fda (the row was disabled while it was the only one off).
tap "Vivaldi"; sleep 6
say "prefs after switching Vivaldi back on: $($ADB shell run-as com.ytfocus.app cat shared_prefs/ytfocus_browsers.xml 2>/dev/null | grep -o 'name="enabled">[^<]*')"
sleep 20
show "Vivaldi switched back ON (20 s: first rebuild)"
sleep 50
show "Vivaldi switched back ON (70 s: after the 60 s rebuild rate limit)"
