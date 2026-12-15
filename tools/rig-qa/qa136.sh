# QA 1.36: E1,E2x5,N8,E3x3,E6. ~14 min. Output /tmp/fin/qa136.txt. flock inside; run with bash. Needs tun0.
exec 9>/tmp/rig.lock; flock 9
D='docker exec the build machine-android'; O=/tmp/fin/qa136.txt; : > $O
bash /tmp/rig_vpn_ensure.sh >> $O 2>&1 || { echo NO-TUN0 >> $O; echo DONE >> $O; exit 1; }
adb -s 127.0.0.1:5555 shell dumpsys package com.ytfocus.app | grep versionName | head -1 >> $O
adb -s 127.0.0.1:5555 shell am start -a android.intent.action.VIEW -d https://m.youtube.com/ -p org.cromite.cromite >/dev/null 2>&1; sleep 6
adb -s 127.0.0.1:5555 shell dumpsys activity activities | grep -m1 topResumedActivity >> $O
adb -s 127.0.0.1:5555 forward tcp:9341 localabstract:chrome_devtools_remote
python3 /tmp/fin/qa136.py >> $O 2>&1
bash /tmp/rig_vpn_ensure.sh >> $O 2>&1; bash /tmp/rig_state_check.sh qa136 >> $O 2>&1
echo DONE >> $O
