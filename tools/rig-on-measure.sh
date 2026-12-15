#!/bin/sh
# lane/rc-browsers: the measurement the shared rig could not finish (its adb kept dropping).
# On a fresh API 34 emulator: install this build plus two official x86_64 browsers, start the filter,
# then flip the Vivaldi switch off and on again, printing the kernel routing rules for each uid after
# every step. `ip rule show` is the ground truth for "the VPN covers this app": Android routes a
# VPN-included uid into the tun table, so a uid with no rule is not filtered at all.
set -u
SERIAL="${SERIAL:-emulator-5554}"
ADB="adb -s $SERIAL"
TAP="python3 tools/rig_tap.py"
say() { echo "RIG $*"; }
tap() { $TAP "$1" "$SERIAL" || true; }
rules() { $ADB shell ip rule show | grep -c "uidrange $1-$1"; }
show() {
  say "rules $1: cromite(uid $U_CROMITE)=$(rules "$U_CROMITE") vivaldi(uid $U_VIVALDI)=$(rules "$U_VIVALDI")"
  $ADB shell ip rule show | grep -E "uidrange ($U_CROMITE|$U_VIVALDI)-" || say "  (no rule for either uid)"
}

say "device: $($ADB shell getprop ro.build.version.sdk) abi=$($ADB shell getprop ro.product.cpu.abi)"
$ADB install -r -d app/build/outputs/apk/debug/app-debug.apk | tail -1
$ADB install -r -d /tmp/cromite.apk | tail -1
$ADB install -r -d /tmp/vivaldi.apk | tail -1
U_CROMITE=$($ADB shell dumpsys package org.cromite.cromite | grep -m1 userId= | tr -dc 0-9)
U_VIVALDI=$($ADB shell dumpsys package com.vivaldi.browser | grep -m1 userId= | tr -dc 0-9)
say "uids: cromite=$U_CROMITE vivaldi=$U_VIVALDI"
$ADB shell pm list packages | grep -e cromite -e vivaldi

# First run: the wizard. Skip what can be skipped; the certificate is not needed for a routing measurement.
$ADB shell am start -n com.ytfocus.app/.MainActivity >/dev/null 2>&1
sleep 8
tap "Not now"; sleep 2
tap "ALLOW"; sleep 2
tap "Not now"; sleep 2
tap "Not now"; sleep 2
tap "Turn on"; sleep 4
tap "OK"; sleep 3
tap "Done"; sleep 3

# Home: start the filter (again if the wizard already did).
tap "Turn filter on"; sleep 4
tap "OK"; sleep 8
say "tun0=$($ADB shell ip -o link show 2>/dev/null | grep -c tun0)"
show "both switches on (fresh install, nothing chosen)"

# Browsers page: one switch per installed browser.
tap "Browsers"; sleep 3
tap "Vivaldi"; sleep 6
say "prefs after switching Vivaldi off: $($ADB shell run-as com.ytfocus.app cat shared_prefs/ytfocus_browsers.xml 2>/dev/null | tr -d '\n' | tail -c 120)"
sleep 12
show "Vivaldi switched OFF"

# The other direction: the bug fixed in b7e2fda (the row was disabled while it was the only one off).
tap "Vivaldi"; sleep 6
say "prefs after switching Vivaldi back on: $($ADB shell run-as com.ytfocus.app cat shared_prefs/ytfocus_browsers.xml 2>/dev/null | tr -d '\n' | tail -c 120)"
sleep 20
show "Vivaldi switched back ON (20 s: first rebuild)"
sleep 50
show "Vivaldi switched back ON (70 s: after the 60 s rebuild rate limit)"
