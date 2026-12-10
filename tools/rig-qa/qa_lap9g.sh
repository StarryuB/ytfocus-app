exec 9>/tmp/rig.lock; flock 9
O=/tmp/fin/lap9g.txt; : > $O
bash /tmp/rig_vpn_ensure.sh >> $O 2>&1 || { echo NO-TUN0 >> $O; echo DONE >> $O; exit 1; }
timeout 900 python3 /tmp/fin/shots9.py >> $O 2>&1
bash /tmp/rig_vpn_ensure.sh >> $O 2>&1; bash /tmp/rig_state_check.sh lap9g >> $O 2>&1
echo DONE >> $O
