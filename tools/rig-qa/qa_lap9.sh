# QA lap 9 on APK z15 (vc49, 1.39). Order: version gate -> lap8.py (UI) -> qa136.py (pages, fd sampling) -> logcat counts -> state_check.
# ~22 min. Log /tmp/fin/lap9.txt (DONE last). flock inside: run `bash /tmp/fin/qa_lap9.sh`. No pref changes, no force-stop, no pm clear.
exec 9>/tmp/rig.lock; flock 9
O=/tmp/fin/lap9.txt; : > $O; A='adb -s 127.0.0.1:5555'; D='docker exec the build machine-android'
bash /tmp/rig_vpn_ensure.sh >> $O 2>&1 || { echo NO-TUN0 >> $O; echo DONE >> $O; exit 1; }
VC=$($A shell dumpsys package com.ytfocus.app | grep -m1 -o 'versionCode=[0-9]*' | cut -d= -f2)
VN=$($A shell dumpsys package com.ytfocus.app | grep -m1 -o 'versionName=[^ ]*' | cut -d= -f2)
echo "versionCode=$VC versionName=$VN (want 49 / 1.39)" >> $O
if [ "$VC" != "49" ]; then echo "RES GATE NOT-RUN versionCode=$VC != 49: whole job skipped" >> $O; echo DONE >> $O; exit 0; fi
echo "RES GATE PASS vc49" >> $O
$A logcat -c
fd(){ $D sh -c 'P=$(pidof com.ytfocus.app); [ -n "$P" ] && ls /proc/$P/fd | wc -l' 2>/dev/null | tr -d '\r\n '; }
echo "fd-start $(fd)" >> $O
echo "== lap8 (UI)" >> $O
timeout 400 python3 /tmp/fin/lap8.py >> $O 2>&1
$A pull /sdcard/lap8.png /tmp/fin/lap9.png >/dev/null 2>&1
echo "fd-after-ui $(fd)" >> $O
echo "== qa136 (pages), fd sampled every 15s" >> $O
$A shell am start -a android.intent.action.VIEW -d https://m.youtube.com/ -p org.cromite.cromite >/dev/null 2>&1; sleep 6
$A shell dumpsys activity activities | grep -m1 topResumedActivity >> $O
$A forward tcp:9341 localabstract:chrome_devtools_remote
rm -f /tmp/fin/fd9.txt; touch /tmp/fin/fd9.run
( while [ -f /tmp/fin/fd9.run ]; do echo "$(date +%T) $(fd)" >> /tmp/fin/fd9.txt; sleep 15; done ) &
SP=$!
timeout 1100 python3 /tmp/fin/qa136.py >> $O 2>&1
rm -f /tmp/fin/fd9.run; sleep 1; kill $SP 2>/dev/null
FIRST=$(head -1 /tmp/fin/fd9.txt | awk '{print $2}'); LAST=$(tail -1 /tmp/fin/fd9.txt | awk '{print $2}'); MAX=$(awk '{print $2}' /tmp/fin/fd9.txt | sort -n | tail -1)
echo "fd-samples n=$(wc -l < /tmp/fin/fd9.txt) first=$FIRST last=$LAST max=$MAX" >> $O
if [ -n "$FIRST" ] && [ -n "$LAST" ]; then [ "$LAST" -le $((FIRST+8)) ] && echo "RES R7light PASS fd last<=first+8 ($FIRST->$LAST, max $MAX)" >> $O || echo "RES R7light FAIL fd grew $FIRST->$LAST (max $MAX)" >> $O; else echo "RES R7light NOT-RUN no fd samples" >> $O; fi
echo "== logcat counts (RECORD)" >> $O
# Since z15 most app logs go through Dbg (Dbg.kt), which logs only when the APK is FLAG_DEBUGGABLE; ProxyLog uses tag YTF-PROXY, not YTFocus.
# On a release APK these counts are 0 because nothing is logged, not because nothing happened: record the flag next to them.
$A shell dumpsys package com.ytfocus.app | grep -m1 -o 'DEBUGGABLE' | sed 's/^/RECORD apk flag /' >> $O; $A shell dumpsys package com.ytfocus.app | grep -q DEBUGGABLE || echo "RECORD apk NOT debuggable: Dbg logs (life:, YTF-PROXY, tunnel) are silent, logcat counts below are not evidence" >> $O
L=$($A logcat -d -s YTFocus YTF-PROXY 2>/dev/null)
for k in 'tearDown' 'stale' 'ForegroundServiceDidNotStart' 'start: accept'; do echo "RECORD logcat '$k' $(echo "$L" | grep -c -i "$k")" >> $O; done
$A logcat -d 2>/dev/null | grep -c 'ForegroundServiceDidNotStartInTime' | sed 's/^/RECORD system ForegroundServiceDidNotStartInTime /' >> $O
bash /tmp/rig_vpn_ensure.sh >> $O 2>&1; bash /tmp/rig_state_check.sh lap9 >> $O 2>&1
echo DONE >> $O
