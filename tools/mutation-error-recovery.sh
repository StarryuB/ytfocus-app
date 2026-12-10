#!/bin/bash
# a11y-error-recovery-paths mutation proof: each edit of a COPY must turn tools/error-recovery-paths-test.js red; the control copy stays green.
cd "$(dirname "$0")/.."
run() { # name file old new
  rm -rf /tmp/mt2; mkdir -p /tmp/mt2/tools /tmp/mt2/app/src/main; cp tools/error-recovery-paths-test.js /tmp/mt2/tools/; cp -r app/src/main/java /tmp/mt2/app/src/main/
  python3 - "$2" "$3" "$4" <<'PY'
import sys
p='/tmp/mt2/app/src/main/java/com/ytfocus/app/'+sys.argv[1]; old,new=sys.argv[2],sys.argv[3]
s=open(p,encoding='utf8').read()
if old: assert old in s,old; s=s.replace(old,new,1)
open(p,'w',encoding='utf8').write(s)
PY
  r=$(node /tmp/mt2/tools/error-recovery-paths-test.js 2>&1); echo "$1: FAIL lines=$(echo "$r"|grep -c '^FAIL') | $(echo "$r"|tail -1)"
}
run "control (no edit)" ui/HomeScreen.kt "" ""
run "main button loses its focus requester" ui/HomeScreen.kt ", mod = Modifier.focusRequester(startFocus)" ""
run "Retry no longer remembers the tap" ui/HomeScreen.kt "{ retryTapped = true; startFilter() }" "{ startFilter() }"
run "focus is not requested" ui/HomeScreen.kt "if (retryTapped) runCatching { startFocus.requestFocus() }; " ""
run "BigButton drops mod" ui/HexAtoms.kt ".then(mod).clip(" ".clip("
run "Retry action removed for vpn_failed" ui/HomeAttention.kt "vpn_failed -> ErrorAction.RETRY" "vpn_failed -> ErrorAction.NONE"
run "browser_missing loses its action" ui/HomeAttention.kt "com.ytfocus.app.R.string.browser_missing -> if (lockdownOff) ErrorAction.OPEN_VPN_SETTINGS else ErrorAction.GET_BROWSER" "com.ytfocus.app.R.string.browser_missing -> ErrorAction.NONE"
run "error line no longer polite live" ui/HomeScreen.kt "startError?.let { Label(stringResource(it), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }" "startError?.let { Label(stringResource(it), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE) }"
run "second announcement for the error" ui/HomeScreen.kt "val startError = startErrorLine(isRunning, denied, vpnError)" "val startError = startErrorLine(isRunning, denied, vpnError); view0.announceForAccessibility(\"x\")"
run "service sets a new error id" vpn/YtVpnService.kt "lastError.value = R.string.ca_failed" "lastError.value = R.string.vpn_unknown_new"
run "Reinstall action moved above the message" ui/HomeScreen.kt "        startError?.let { Label(" "        if (errorAction(startError) == ErrorAction.OPEN_CERT) Action(stringResource(R.string.cert_reinstall)) { openCert() }
        startError?.let { Label("
run "Action loses 48 dp" ui/HexAtoms.kt "Box(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).spaceActivates(onClick)" "Box(Modifier.heightIn(min = 40.dp).widthIn(min = 48.dp).spaceActivates(onClick)"
