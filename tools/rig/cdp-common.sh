#!/bin/bash
# Shared CDP helper. source it: . /data/tmp/cdp-common.sh
# Needs: adb, curl, python3. Override ADB / CDP_SERIAL / CDP_PORT for tests.
# Does NOT touch config, keywords, VPN. Every call has a timeout.
ADB=${ADB:-adb}; CDP_SERIAL=${CDP_SERIAL:-127.0.0.1:5555}; CDP_PORT=${CDP_PORT:-9341}
CDP_WAIT=${CDP_WAIT:-30}
_sh(){ timeout 30 $ADB -s "$CDP_SERIAL" shell "$1" 2>&1 | tr -d '\r'; }
# print the devtools abstract socket name (without @) of a running browser, prefer chrome_devtools_remote
cdp_socket(){
  local socks; socks=$(_sh "grep -a -o '@[A-Za-z_]*devtools[A-Za-z_0-9]*' /proc/net/unix | sort -u")
  if echo "$socks" | grep -q '^@chrome_devtools_remote$'; then echo chrome_devtools_remote; return 0; fi
  local s; s=$(echo "$socks" | grep -m1 '^@' | tr -d '@')
  [ -n "$s" ] && { echo "$s"; return 0; }; return 1
}
cdp_pkg(){ _sh "pm list packages" | grep -i -m1 -E 'cromite|chromium' | sed 's/^package://'; }
_cdp_version(){ curl -s -m 5 "http://127.0.0.1:$CDP_PORT/json/version" | grep -q 'Browser'; }
cdp_up(){
  local sock pkg i
  sock=$(cdp_socket)
  if [ -z "$sock" ]; then
    pkg=$(cdp_pkg); [ -z "$pkg" ] && { echo "cdp_up: no Cromite package" >&2; return 2; }
    _sh "monkey -p $pkg -c android.intent.category.LAUNCHER 1" >/dev/null
    for i in $(seq 1 15); do sleep 2; sock=$(cdp_socket) && break; done
    [ -z "$sock" ] && { echo "cdp_up: no devtools socket after start" >&2; return 3; }
  fi
  timeout 15 $ADB -s "$CDP_SERIAL" forward --remove tcp:$CDP_PORT >/dev/null 2>&1
  timeout 15 $ADB -s "$CDP_SERIAL" forward tcp:$CDP_PORT localabstract:$sock >/dev/null 2>&1 \
    || { echo "cdp_up: forward failed ($sock)" >&2; return 4; }
  for i in $(seq 1 $((CDP_WAIT/2))); do _cdp_version && return 0; sleep 2; done
  echo "cdp_up: /json/version empty (socket=$sock port=$CDP_PORT)" >&2; return 5
}
# Own tab: cdp_tab_new [url] sets CDP_TAB; cdp_tab_close closes it. Use these instead of "first page"
# (the browser is shared and can hold many tabs from other lanes).
cdp_tab_new(){
  CDP_TAB=$(curl -s -m 8 -X PUT "http://127.0.0.1:$CDP_PORT/json/new?${1:-about:blank}" | python3 -c '
import sys,json
print(json.load(sys.stdin)["id"])') || { echo "cdp_tab_new: failed" >&2; return 1; }
  [ -n "$CDP_TAB" ] && export CDP_TAB
}
cdp_tab_close(){ [ -n "$CDP_TAB" ] && curl -s -m 8 "http://127.0.0.1:$CDP_PORT/json/close/$CDP_TAB" >/dev/null; unset CDP_TAB; }
# page id: CDP_TAB if set, else first page target (not recommended on a shared browser)
cdp_page(){
  [ -n "$CDP_TAB" ] && { echo "$CDP_TAB"; return 0; }
  curl -s -m 8 "http://127.0.0.1:$CDP_PORT/json" | python3 -c '
import sys,json
for t in json.load(sys.stdin):
    if t.get("type")=="page": print(t["id"]); break
else: sys.exit(1)'; }
# cdp_eval '<js expr>' [pageid] -> prints value, non-zero on error/empty
cdp_eval(){
  local expr=$1 pid=${2:-$(cdp_page)}
  [ -z "$pid" ] && { echo "cdp_eval: no page" >&2; return 1; }
  CDP_EXPR="$expr" CDP_PID="$pid" CDP_PORT="$CDP_PORT" timeout 45 python3 - <<'PY'
import os,sys,json,socket
socket.setdefaulttimeout(20)
sys.path.insert(0,os.environ.get('CDP_HELPER_DIR','/data/bn'))
from cdphelper import cdp
try:
    r=cdp(os.environ['CDP_PID'],'Runtime.evaluate',{'expression':os.environ['CDP_EXPR'],'returnByValue':True},mid=2,port=int(os.environ['CDP_PORT']))
    v=r.get('result',{}).get('result',{}).get('value')
    if v is None: print('cdp_eval: empty',json.dumps(r)[:200],file=sys.stderr); sys.exit(1)
    print(v)
except Exception as e:
    print('cdp_eval: err',e,file=sys.stderr); sys.exit(1)
PY
}
# cdp_nav <url> [sleep]
cdp_nav(){
  local pid; pid=$(cdp_page) || return 1
  CDP_URL="$1" CDP_PID="$pid" CDP_PORT="$CDP_PORT" timeout 30 python3 - <<'PY' || return 1
import os,sys,socket
socket.setdefaulttimeout(20)
sys.path.insert(0,os.environ.get('CDP_HELPER_DIR','/data/bn'))
from cdphelper import cdp
cdp(os.environ['CDP_PID'],'Page.navigate',{'url':os.environ['CDP_URL']},mid=1,port=int(os.environ['CDP_PORT']))
PY
  sleep "${2:-10}"
}
