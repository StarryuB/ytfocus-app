#!/bin/sh
# rig-vpn-lifecycle: measure how long the filter takes to come back in the four lifecycle cases, and how much
# battery it costs while it runs. One run prints one markdown row and appends it to tests/lifecycle/results.md.
#
# Needs: adb on PATH, a device or emulator with the app installed and the filter running, and root for the kill
# and doze cases (`adb root`, the emulator allows it). The device clock is used for every timestamp, so host and
# device time zones do not matter.
#
# Usage:
#   sh tools/rig-vpn-lifecycle.sh --scenario consent|reboot|kill|net|doze|battery --label before|after
#       [--serial SERIAL] [--out FILE] [--apk PATH] [--minutes N] [--timeout SECONDS]
#
# --apk PATH       install that apk first (adb install -r), so a "before" run can measure the previous build
# --minutes N      battery case: length of the idle soak (default 30)
# --timeout SEC    give up waiting for the filter after this many seconds (default 1200, the consent probe is 15 min)
# --out FILE       results file to append to (default tests/lifecycle/results.md)
#
# Nothing here decides whether the app is correct: it reports what the device did.

set -u

PKG=com.ytfocus.app
SCENARIO=""
LABEL=""
SERIAL=""
OUT=tests/lifecycle/results.md
APK=""
MINUTES=30
TIMEOUT=1200

die() { echo "rig-vpn-lifecycle: $*" >&2; exit 2; }

while [ $# -gt 0 ]; do
  case "$1" in
    --scenario) SCENARIO=${2:-}; shift 2 ;;
    --label) LABEL=${2:-}; shift 2 ;;
    --serial) SERIAL=${2:-}; shift 2 ;;
    --out) OUT=${2:-}; shift 2 ;;
    --apk) APK=${2:-}; shift 2 ;;
    --minutes) MINUTES=${2:-}; shift 2 ;;
    --timeout) TIMEOUT=${2:-}; shift 2 ;;
    -h|--help) sed -n '2,25p' "$0"; exit 0 ;;
    *) die "unknown argument: $1" ;;
  esac
done
[ -n "$SCENARIO" ] || die "--scenario is required"
[ -n "$LABEL" ] || die "--label is required"

ADB="adb"
[ -n "$SERIAL" ] && ADB="adb -s $SERIAL"

sh_() { $ADB shell "$@" 2>/dev/null | tr -d '\r'; }

now_ms() {
  ms=$(sh_ 'date +%s%3N' | head -1)
  case "$ms" in
    ''|*[!0-9]*) echo $(( $(sh_ 'date +%s' | head -1) * 1000 )) ;;
    *) echo "$ms" ;;
  esac
}

tun_up() { sh_ 'ip -o link show' | grep -q 'tun[0-9]'; }
app_pid() { sh_ "pidof $PKG" | tr -d ' \n'; }

# wait_up <deadline_ms>: poll until the tun is up, print the elapsed seconds, exit 1 on timeout
wait_up() {
  deadline=$1
  while :; do
    if tun_up; then
      echo $(( ( $(now_ms) - START ) / 1000 ))
      return 0
    fi
    [ "$(now_ms)" -ge "$deadline" ] && return 1
    sleep 1
  done
}

mark() { printf '%s\n' "--- $*"; }

[ -n "$APK" ] && { mark "installing $APK"; $ADB install -r "$APK" >/dev/null || die "install failed"; }

tun_up || die "the filter is not up: start it in the app before measuring (scenario $SCENARIO)"

deadline=$(( $(now_ms) + TIMEOUT * 1000 ))
NOTE=""
SECONDS_TAKEN=""

case "$SCENARIO" in
  consent)
    # The reported case: the system takes the app-op back. Block it, kill the process so a start has to happen,
    # count what the app does while it is blocked, then allow it again and time the recovery with no app open.
    mark "blocking ACTIVATE_VPN and killing the process"
    sh_ "cmd appops set $PKG ACTIVATE_VPN ignore"
    sh_ "su 0 kill -9 $(app_pid)"
    BLOCKED_AT=$(now_ms)
    sleep 90
    starts=$(sh_ "logcat -d -s YTFocus | grep -c 'start: consent missing'" | head -1)
    NOTE="starts-while-blocked=${starts:-?}"
    mark "allowing ACTIVATE_VPN again (nothing is opened)"
    sh_ "cmd appops set $PKG ACTIVATE_VPN allow"
    START=$(now_ms)
    if SECONDS_TAKEN=$(wait_up "$deadline"); then :; else SECONDS_TAKEN="timeout"; fi
    NOTE="$NOTE blocked-for=$(( (START - BLOCKED_AT) / 1000 ))s"
    ;;
  reboot)
    mark "rebooting"
    $ADB reboot >/dev/null
    $ADB wait-for-device >/dev/null
    # the filter can only start after the first unlock; BOOT_COMPLETED is the marker the app waits for
    for _ in $(seq 1 600); do
      [ "$(sh_ 'getprop sys.boot_completed' | head -1)" = "1" ] && break
      sleep 1
    done
    START=$(now_ms)
    if SECONDS_TAKEN=$(wait_up "$deadline"); then :; else SECONDS_TAKEN="timeout"; fi
    NOTE="measured from sys.boot_completed=1"
    ;;
  kill)
    mark "killing the app process (no force-stop: the system may restart it)"
    pid=$(app_pid)
    [ -n "$pid" ] || die "the app is not running"
    sh_ "su 0 kill -9 $pid"
    START=$(now_ms)
    if SECONDS_TAKEN=$(wait_up "$deadline"); then :; else SECONDS_TAKEN="timeout"; fi
    NOTE="pid $pid"
    ;;
  net)
    mark "dropping every network, then bringing it back"
    sh_ "svc wifi disable"
    sh_ "svc data disable"
    sleep 10
    down=$(tun_up && echo yes || echo no)
    sh_ "svc wifi enable"
    sh_ "svc data enable"
    START=$(now_ms)
    if SECONDS_TAKEN=$(wait_up "$deadline"); then :; else SECONDS_TAKEN="timeout"; fi
    NOTE="tun up while the network was gone: $down (a handover keeps the tun; this case times the sockets' reset, not a restart)"
    ;;
  doze)
    mark "entering Doze and killing the process"
    sh_ "dumpsys deviceidle force-idle"
    sleep 5
    sh_ "su 0 kill -9 $(app_pid)"
    START=$(now_ms)
    if SECONDS_TAKEN=$(wait_up "$deadline"); then :; else SECONDS_TAKEN="timeout"; fi
    sh_ "dumpsys deviceidle unforce"
    NOTE="device idle for the whole wait"
    ;;
  battery)
    mark "idle soak of $MINUTES min with the filter running"
    sh_ "dumpsys batterystats --reset"
    sleep $(( MINUTES * 60 ))
    stats=$(sh_ "dumpsys batterystats $PKG" | grep -E 'Uid u0a[0-9]+:|Total cpu time|Wake lock' | head -5)
    SECONDS_TAKEN=$(( MINUTES * 60 ))
    NOTE=$(printf '%s' "$stats" | tr '\n' ';' | cut -c1-200)
    ;;
  *) die "unknown scenario: $SCENARIO (consent, reboot, kill, net, doze, battery)" ;;
esac

row="| $SCENARIO | $LABEL | $SECONDS_TAKEN | $NOTE |"
printf '%s\n' "$row"
{
  printf '%s\n' "$row"
} >> "$OUT"
printf '%s\n' "appended to $OUT"
