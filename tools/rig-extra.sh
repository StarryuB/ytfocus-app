#!/usr/bin/env bash
# YTFocus extra rig checks R1..R7 (docs/RIG_EXTRA_CHECKS.md). UNRUN: written without a device; every command is a first try.
# Usage:  tools/rig-extra.sh [R1 R2 ... | all]      (default: all the short checks R1 R2 R3 R5 R6 R7; R4 is long and opt-in: R4_RUN=1)
# Needs:  adb with exactly one device (or ADB="adb -s serial"), a ROOTED device or emulator (su), the app installed with setup done
#         (VPN permission granted, CA installed), a debug or release build of com.ytfocus.app. Run under the rig lock; restore the rig VPN after.
# Rules:  does not touch other apps' prefs or images, never sends an APK anywhere. It changes this app's prefs, appops, Wi-Fi state and alarms, and puts them back (trap).
# Result per check: PASS, FAIL (the behaviour the check guards is wrong), RECORD (numbers to write down, no verdict), SKIP (a precondition is missing, says which), ERROR (a command failed: read the output).
# Env: ADB, PKG, OUT (default /tmp/rig-extra-<time>), R5_PORT (the port the 1.0 build bound, default 8964), CYCLES (R6, default 200), R7_CYCLES (default 10), BROWSER (R7, default com.android.chrome), WAIT (seconds to let a start settle, default 8)
set -u
ADB=${ADB:-adb}
PKG=${PKG:-com.ytfocus.app}
SVC="$PKG/.vpn.YtVpnService"
# The port the 1.0 build bound. A current build binds a port the OS picks, so R5 holds this one to prove it no longer matters.
R5_PORT=${R5_PORT:-8964}
OUT=${OUT:-/tmp/rig-extra-$(date +%Y%m%d-%H%M%S)}
CYCLES=${CYCLES:-200}
R7_CYCLES=${R7_CYCLES:-10}
BROWSER=${BROWSER:-com.android.chrome}
WAIT=${WAIT:-8}
mkdir -p "$OUT"

# ---------- helpers ----------
say() { printf '%s\n' "$*" | tee -a "$OUT/log.txt"; }
fail() { say "  FAIL: $*"; exit 10; }
skip() { say "  SKIP: $*"; exit 20; }
record() { say "  RECORD: $*"; RECORDED=1; }
# root shell: the command goes through a file, so no quoting layers
rsh() { printf '%s\n' "$1" | $ADB shell "cat > /data/local/tmp/rx.sh" && $ADB shell "su -c 'sh /data/local/tmp/rx.sh'" 2>&1 | tr -d '\r'; }
# number of pending alarms of the app (a watchdog tick is a broadcast to WatchdogReceiver)
alarms() { $ADB shell dumpsys alarm 2>/dev/null | tr -d '\r' | grep -E "(RTC|ELAPSED)[A-Z_]* #[0-9]+: Alarm\{.*$PKG" | wc -l; }
# a posted notification of the app with this id
has_notif() { $ADB shell dumpsys notification --noredact 2>/dev/null | tr -d '\r' | grep -E "NotificationRecord.*pkg=$PKG .*id=$1 " | wc -l; }
fg_running() { $ADB shell dumpsys activity services "$PKG" 2>/dev/null | tr -d '\r' | grep -c "isForeground=true"; }
app_pid() { $ADB shell pidof "$PKG" 2>/dev/null | tr -d '\r' | awk '{print $1}'; }
user_start() { rsh "am start-foreground-service -n $SVC -a $PKG.START" >/dev/null; }
user_stop() { rsh "am startservice -n $SVC -a $PKG.STOP" >/dev/null; }
system_start() { rsh "am start-foreground-service -n $SVC -a android.net.VpnService" >/dev/null; }   # the action the system uses for Always-on
boot_start() { rsh "am broadcast -n $PKG/.vpn.BootReceiver -a android.intent.action.BOOT_COMPLETED" >/dev/null; }
kill9() { rsh "pkill -9 -f $PKG" >/dev/null || true; }
logs() { $ADB logcat -d -s YTFocus 2>/dev/null | tr -d '\r'; }
clear_logs() { $ADB logcat -c; }
settle() { sleep "$WAIT"; }
need_running() { user_start; settle; [ "$(fg_running)" -ge 1 ] || skip "the filter did not come up after a user start (VPN permission, CA, setup, or the intent): do the app setup first"; }

# ---------- checks ----------
r1() {   # a failed system start after an app force-stop must schedule its own retry
  say "R1 system start fails after a force-stop"
  trap 'rsh "chmod 644 /data/data/$PKG/files/ca/*" >/dev/null' EXIT
  need_running
  [ "$(alarms)" -ge 1 ] || skip "no watchdog tick after a user start: nothing to compare against (does the build arm the watchdog?)"
  rsh "chmod 000 /data/data/$PKG/files/ca/*" >/dev/null
  $ADB shell am force-stop "$PKG"; sleep 2
  [ "$(alarms)" -eq 0 ] || skip "a force-stop did not clear the alarm on this build, the premise does not hold"
  clear_logs; system_start; sleep "$WAIT"
  a=$(alarms); say "  alarms after the failed system start: $a; notification id 5 (lockdown): $(has_notif 5); id 2: $(has_notif 2)"
  [ "$a" -ge 1 ] || fail "no retry alarm after a failed system start"
  say "  note: with the CA still broken, wait 1 minute and check that alarms is still >= 1 (back-off): $(sleep 60; alarms)"
  rsh "chmod 644 /data/data/$PKG/files/ca/*" >/dev/null; trap - EXIT
  say "  after the CA is readable the next retry should bring the filter up; waiting 90 s"; sleep 90
  [ "$(fg_running)" -ge 1 ] || fail "the filter did not come back after the CA was repaired"
}
r2() {   # a refused startForeground on a never-armed system start must be alerted
  say "R2 foreground refused on an unarmed system start"
  trap '$ADB shell cmd appops set '"$PKG"' FOREGROUND_SERVICE allow >/dev/null 2>&1' EXIT
  user_stop; $ADB shell am force-stop "$PKG"
  rsh "rm -f /data/data/$PKG/shared_prefs/watchdog*.xml" >/dev/null
  $ADB shell cmd appops set "$PKG" FOREGROUND_SERVICE deny >/dev/null 2>&1 || skip "appops refused FOREGROUND_SERVICE deny on this Android version ($($ADB shell getprop ro.build.version.sdk | tr -d '\r')): use a debug switch"
  clear_logs; system_start; sleep "$WAIT"
  n=$(has_notif 2); say "  notification id 2: $n (api $($ADB shell getprop ro.build.version.sdk | tr -d '\r'))"
  [ "$n" -ge 1 ] || fail "no 'filter stopped' notification (id 2)"
}
r3() {   # a boot start killed before startForeground: is there a retry?
  say "R3 boot start killed before startForeground"
  need_running
  say "  alarms with the filter running: $(alarms)"
  found=0
  for d in 0.05 0.1 0.2 0.3 0.5; do
    kill9; sleep 3; clear_logs
    rsh "am broadcast -n $PKG/.vpn.BootReceiver -a android.intent.action.BOOT_COMPLETED; sleep $d; pkill -9 -f $PKG" >/dev/null
    sleep 1
    if logs | grep -q "ForegroundServiceDidNotStartInTime"; then say "  delay $d: ForegroundServiceDidNotStartInTime in the log (the crash path is real)"; found=1; fi
    a=$(alarms); say "  delay $d: alarms=$a"
    t0=$(date +%s); back=no
    while [ $(( $(date +%s) - t0 )) -lt 100 ]; do [ -n "$(app_pid)" ] && [ "$(fg_running)" -ge 1 ] && { back=yes; break; }; sleep 5; done
    record "delay $d: retry alarm present=$([ "$a" -ge 1 ] && echo yes || echo no), service back within 100 s=$back, did-not-start-in-time=$found"
    [ "$a" -ge 1 ] || [ "$back" = yes ] || { say "  no retry at delay $d: a fix is needed (schedule the fallback before startForegroundService returns)"; fail "no retry after a boot start killed early"; }
  done
}
r4() {   # Doze, standby, exact-alarm permission: numbers only
  [ "${R4_RUN:-0}" = 1 ] || skip "long (up to 30 min): run with R4_RUN=1"
  say "R4 Doze / standby / exact alarm"
  trap '$ADB shell dumpsys deviceidle unforce >/dev/null 2>&1; $ADB shell dumpsys battery reset >/dev/null 2>&1; $ADB shell am set-standby-bucket '"$PKG"' active >/dev/null 2>&1; $ADB shell cmd appops set '"$PKG"' SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1; $ADB shell cmd appops set '"$PKG"' USE_EXACT_ALARM allow >/dev/null 2>&1' EXIT
  need_running
  timed_return() {   # kill the service, seconds until it is back (max 1500)
    kill9; t0=$(date +%s)
    while [ $(( $(date +%s) - t0 )) -lt 1500 ]; do [ -n "$(app_pid)" ] && [ "$(fg_running)" -ge 1 ] && { echo $(( $(date +%s) - t0 )); return; }; sleep 5; done; echo ">1500"
  }
  $ADB shell dumpsys battery unplug >/dev/null; $ADB shell input keyevent 26; $ADB shell dumpsys deviceidle force-idle >/dev/null
  record "force-idle: service back after $(timed_return) s (write it in docs/KNOWN_LIMITS.md; a minute-scale claim is wrong under Doze)"
  $ADB shell dumpsys deviceidle unforce >/dev/null; $ADB shell am set-standby-bucket "$PKG" restricted
  need_running; $ADB shell dumpsys deviceidle force-idle >/dev/null
  record "restricted bucket: service back after $(timed_return) s"
  $ADB shell am set-standby-bucket "$PKG" active; $ADB shell dumpsys deviceidle unforce >/dev/null
  sdk=$($ADB shell getprop ro.build.version.sdk | tr -d '\r'); op=SCHEDULE_EXACT_ALARM; [ "$sdk" -ge 33 ] && op=USE_EXACT_ALARM
  out=$($ADB shell cmd appops set "$PKG" "$op" deny 2>&1 | tr -d '\r'); record "appops $op deny (api $sdk) answered: ${out:-ok}"
  need_running; a=$($ADB shell dumpsys alarm | tr -d '\r' | grep -E "Alarm\{.*$PKG" | head -3)
  record "alarm lines without the exact permission (should be a non-exact one): ${a:-none}"
  record "service back after kill without exact permission: $(timed_return) s; notification id 2 now: $(has_notif 2)"
  say "  the id 4 notice ('no restart alarm') needs both alarm calls to fail: cannot be forced here, the JVM model covers it"
}
r5() {   # the port the 1.0 build bound, held by another app: a current build must not care, it binds a port the OS picks
  say "R5 old fixed port $R5_PORT held by another app: the filter must still come up, on a port of its own"
  trap 'rsh "[ -f /data/local/tmp/rx_nc.pid ] && kill \$(cat /data/local/tmp/rx_nc.pid); rm -f /data/local/tmp/rx_nc.pid" >/dev/null 2>&1' EXIT
  need_running; user_stop; settle; kill9; sleep 3
  rsh "which nc || echo NONC" | grep -q NONC && skip "no nc on the device"
  rsh "nc -l -p $R5_PORT >/dev/null 2>&1 & echo \$! > /data/local/tmp/rx_nc.pid"; sleep 1
  say "  $R5_PORT: $(rsh "ss -ltn 2>/dev/null | grep -c ':$R5_PORT ' || true")  listener(s) (the nc must be one)"
  clear_logs; boot_start; sleep 6
  [ "$(fg_running)" -ge 1 ] || fail "the filter did not come up while $R5_PORT was held (a build that still bound a fixed port would fail here)"
  mine=$(rsh "ss -ltn 2>/dev/null | grep '127.0.0.1:' | grep -vc ':$R5_PORT ' || true")
  say "  loopback listeners on ports other than $R5_PORT: ${mine:-0} (the app's proxy is one of them)"
  [ "${mine:-0}" -ge 1 ] || fail "no loopback listener besides $R5_PORT: the proxy did not bind a port of its own"
  rsh "kill \$(cat /data/local/tmp/rx_nc.pid); rm -f /data/local/tmp/rx_nc.pid" >/dev/null; trap - EXIT
}
r6() {   # Stop/Start cycles around a link change: the filter must be up after every Start
  say "R6 $CYCLES Stop/Start cycles around a Wi-Fi toggle"
  trap 'rsh "svc wifi enable" >/dev/null 2>&1' EXIT
  need_running; off=0; tdl=0; clear_logs
  for i in $(seq "$CYCLES"); do
    rsh "svc wifi disable" >/dev/null
    sleep "0.$((RANDOM % 3 + 1))"; user_stop
    sleep "0.0$((RANDOM % 9 + 1))"; user_start
    sleep "0.$((RANDOM % 3 + 1))"; rsh "svc wifi enable" >/dev/null
    sleep 3
    [ "$(fg_running)" -ge 1 ] || { off=$((off + 1)); say "  cycle $i: filter OFF after the Start"; }
  done
  tdl=$(logs | grep -c "tearDown already done for this run" || true)
  sleep 120; final=$(fg_running)
  record "cycles=$CYCLES off-after-start=$off; 'tearDown already done' lines (gate refusing a stale caller)=$tdl; running after 2 min=$final"
  [ "$off" -eq 0 ] && [ "$final" -ge 1 ] || fail "$off cycles ended with the filter off (final running=$final)"
}
r7() {   # origin sockets must not pile up across Stop cycles
  say "R7 fd count across $R7_CYCLES Start/browse/Stop cycles"
  first=""; last=""
  for i in $(seq "$R7_CYCLES"); do
    user_start; settle
    for u in https://m.youtube.com https://www.youtube.com/feed/trending https://example.com https://www.wikipedia.org; do $ADB shell am start -a android.intent.action.VIEW -d "$u" "$BROWSER" >/dev/null 2>&1; sleep 3; done
    pid=$(app_pid); [ -n "$pid" ] || skip "the app process is not running after a start"
    before=$(rsh "ls /proc/$pid/fd | wc -l"); user_stop; sleep 2
    pid=$(app_pid); after=$([ -n "$pid" ] && rsh "ls /proc/$pid/fd | wc -l" || echo 0)
    say "  cycle $i: fds before Stop=$before after Stop=$after"
    [ -n "$first" ] || first=$after; last=$after
  done
  record "fds after the first Stop=$first, after the last=$last (before the fix: up to +32 per cycle until a GC)"
  [ "$last" -le $((first + 8)) ] || fail "descriptor count grew from $first to $last across $R7_CYCLES cycles"
}

# ---------- runner ----------
command -v "${ADB%% *}" >/dev/null || { echo "adb not found"; exit 2; }
n=$($ADB devices | tr -d '\r' | awk 'NR>1 && $2=="device"' | wc -l)
[ "$n" -eq 1 ] || { echo "need exactly one adb device, found $n (set ADB=\"adb -s <serial>\")"; exit 2; }
if ! rsh "id" | grep -q "uid=0"; then
  echo "NO ROOT: the service and receivers are not exported, so the shell uid cannot start them. Use an emulator image with su, or 'adb root'. Nothing was run."; exit 3
fi
$ADB shell pm list packages "$PKG" | tr -d '\r' | grep -q "package:$PKG\$" || { echo "$PKG is not installed"; exit 2; }
want=("$@"); [ ${#want[@]} -eq 0 ] || [ "${want[0]}" = all ] && want=(R1 R2 R3 R5 R6 R7 $([ "${R4_RUN:-0}" = 1 ] && echo R4))
say "rig-extra: device $($ADB shell getprop ro.product.model | tr -d '\r'), api $($ADB shell getprop ro.build.version.sdk | tr -d '\r'), out $OUT"
declare -A res; bad=0
for r in "${want[@]}"; do
  fn=$(echo "$r" | tr 'A-Z' 'a-z'); declare -F "$fn" >/dev/null || { echo "unknown check $r"; exit 2; }
  ( set -e; RECORDED=0; "$fn"; [ "${RECORDED:-0}" = 1 ] && exit 30 || exit 0 ) 2>&1 | tee "$OUT/$r.txt"
  case "${PIPESTATUS[0]}" in 0) res[$r]=PASS;; 10) res[$r]=FAIL; bad=1;; 20) res[$r]=SKIP;; 30) res[$r]=RECORD;; *) res[$r]="ERROR"; bad=1;; esac
done
say ""; say "== summary =="; for r in "${want[@]}"; do say "$r  ${res[$r]}"; done
say "(RECORD lines are numbers to copy into docs/RIG_EXTRA_CHECKS.md results; logs in $OUT)"
exit $bad
