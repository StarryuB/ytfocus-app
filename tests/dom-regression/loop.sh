#!/bin/sh
# One probe run per invocation; appends a one-line status to history.log.
cd "$(dirname "$0")" || exit 1
curl -s -o /dev/null -m 3 http://127.0.0.1:9223/json/version || {
  export INSTABOX_HEADLESS=1
  nohup chromium --headless=new --no-sandbox --disable-gpu --remote-debugging-port=9223 \
    --user-data-dir=/tmp/ytfchrome --window-size=412,900 about:blank > /tmp/chrome.log 2>&1 &
  sleep 4
}
TS=$(date -u +%Y%m%dT%H%M%SZ)
node run.mjs --cdp http://127.0.0.1:9223 --assets ../../app/src/main/assets > "results-run-$TS.log" 2>&1
RC=$?
echo "$TS rc=$RC $(tail -2 "results-run-$TS.log" | tr '\n' ' ')" >> history.log
exit $RC
