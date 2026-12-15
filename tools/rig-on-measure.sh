#!/bin/sh
# lane/rc-browsers: the measurement the shared rig could not finish (its adb kept dropping).
# The emulator image cannot walk the app onboarding with scripted taps, so this marks setup done in the app own
# SharedPreferences (ytf_setup/ran, the flag SetupFlow.hasRun reads), grants the ACTIVATE_VPN appop and starts the
# service. Then it flips the Vivaldi switch off and on and prints the kernel routing rules for each uid after every
# step: Android routes a VPN-included uid into the tun table, so a uid with no rule is not filtered at all.
set -u
SERIAL=${SERIAL:-emulator-5554}
ADB="adb -s $SERIAL"
APP=com.ytfocus.app
say() { echo "RIG $*"; }
tap() { python3 tools/rig_tap.py "$1" "$SERIAL" || true; }
uid_of() { $ADB shell pm list packages -U | grep "package:$1 " | grep -o "uid:[0-9]*" | cut -d: -f2; }
rules() { $ADB shell ip rule show | grep -c "uidrange $1-$1"; }
tun() { $ADB shell ip -o link show 2>/dev/null | grep -cE ': tun[0-9]+:'; }  # tunl0 is a kernel default and must not count
show() { say "rules $1: cromite(uid $U_CROMITE)=$(rules $U_CROMITE) vivaldi(uid $U_VIVALDI)=$(rules $U_VIVALDI)"; $ADB shell ip rule show | grep -E "uidrange ($U_CROMITE|$U_VIVALDI)-" || say "  (no rule for either uid)"; }
say "device: sdk=$($ADB shell getprop ro.build.version.sdk) abi=$($ADB shell getprop ro.product.cpu.abi)"
$ADB install -r -d app/build/outputs/apk/debug/app-debug.apk | tail -1
$ADB install -r -d /tmp/cromite.apk | tail -1
$ADB install -r -d /tmp/vivaldi.apk | tail -1
U_APP=$(uid_of $APP); U_CROMITE=$(uid_of org.cromite.cromite); U_VIVALDI=$(uid_of com.vivaldi.browser)
say "uids: app=$U_APP cromite=$U_CROMITE vivaldi=$U_VIVALDI"
# One launch generates the per-device CA; then mark setup done and stop the app so the flag is read fresh.
$ADB shell am start -n $APP/.MainActivity >/dev/null 2>&1
sleep 8
$ADB shell am force-stop $APP
$ADB root >/dev/null 2>&1
sleep 2
FLAG=$(printf "%s" "<map><boolean name="ran" value="true" /></map>")
$ADB shell "mkdir -p /data/data/$APP/shared_prefs; echo "$FLAG" > /data/data/$APP/shared_prefs/ytf_setup.xml; chown $U_APP:$U_APP /data/data/$APP/shared_prefs/ytf_setup.xml; chmod 660 /data/data/$APP/shared_prefs/ytf_setup.xml; cat /data/data/$APP/shared_prefs/ytf_setup.xml"
$ADB shell appops set $APP ACTIVATE_VPN allow && say "ACTIVATE_VPN allowed"
$ADB shell ls /data/data/$APP/files/ca/ 2>/dev/null
$ADB shell am start -n $APP/.MainActivity >/dev/null 2>&1
sleep 6
$ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
say "screen: $($ADB shell cat /sdcard/ui.xml | grep -o "text=.\{0,30\}" | head -6 | tr "
" " ")"
tap "Turn filter on"
sleep 3
tap "OK"
sleep 10
say "tun after start: $(tun)"
if [ "$(tun)" = "0" ]; then
  say "service did not come up; trying a direct start"
  $ADB shell am start-foreground-service -n $APP/.vpn.YtVpnService -a $APP.START >/dev/null 2>&1
  sleep 10
  say "tun after direct start: $(tun)"
fi
say "app log:"
$ADB logcat -d -s YTFocus | tail -25
show "both switches on (fresh install, nothing chosen)"
tap "Browsers"
sleep 3
tap "Vivaldi"
sleep 6
say "prefs after switching Vivaldi off: $($ADB shell run-as $APP cat shared_prefs/ytfocus_browsers.xml 2>/dev/null | grep -o "name=.enabled.>[^<]*")"
sleep 12
show "Vivaldi switched OFF"
tap "Vivaldi"
sleep 6
say "prefs after switching Vivaldi back on: $($ADB shell run-as $APP cat shared_prefs/ytfocus_browsers.xml 2>/dev/null | grep -o "name=.enabled.>[^<]*")"
sleep 20
show "Vivaldi switched back ON (20 s)"
sleep 50
show "Vivaldi switched back ON (70 s, after the 60 s rate limit)"
