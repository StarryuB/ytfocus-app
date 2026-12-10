#!/bin/bash
# a11y-status-page-focus mutation proof: each edit of a COPY must turn tools/status-page-focus-test.js red; the control copy stays green.
cd "$(dirname "$0")/.."
run() { # name file old new
  rm -rf /tmp/mt3; mkdir -p /tmp/mt3/tools /tmp/mt3/app/src/main; cp tools/status-page-focus-test.js /tmp/mt3/tools/; cp -r app/src/main/java /tmp/mt3/app/src/main/
  python3 - "$2" "$3" "$4" <<'PY'
import sys
p='/tmp/mt3/app/src/main/java/com/ytfocus/app/'+sys.argv[1]; old,new=sys.argv[2],sys.argv[3]
s=open(p,encoding='utf8').read()
if old: assert old in s,old; s=s.replace(old,new,1)
open(p,'w',encoding='utf8').write(s)
PY
  r=$(node /tmp/mt3/tools/status-page-focus-test.js 2>&1); echo "$1: $(echo "$r"|grep -c '^FAIL') FAIL | $(echo "$r"|tail -1)"
}
run "control (no edit)" ui/Page.kt "" ""
run "Back box loses the requester" ui/Page.kt ".then(if (backFocus != null) Modifier.focusRequester(backFocus) else Modifier)" ""
run "requester placed after clickable" ui/Page.kt ".then(if (backFocus != null) Modifier.focusRequester(backFocus) else Modifier).spaceActivates(back).clickable(role = Role.Button, onClick = back)" ".spaceActivates(back).clickable(role = Role.Button, onClick = back).then(if (backFocus != null) Modifier.focusRequester(backFocus) else Modifier)"
run "Back target shrinks to 40 dp" ui/Page.kt "Box(Modifier.size(48.dp)" "Box(Modifier.size(40.dp)"
run "focus is not requested" ui/HomeScreen.kt "if (tryHeld) runCatching { backFocus.requestFocus() }; " ""
run "focus requested even when it moved on" ui/HomeScreen.kt "if (tryHeld) runCatching" "runCatching"
run "held state also written when the row leaves" ui/HomeScreen.kt "if (filtersStillBad) tryHeld = it.hasFocus" "tryHeld = it.hasFocus"
run "second announcement" ui/HomeScreen.kt "view.announceForAccessibility(filtersUpdated) }" "view.announceForAccessibility(filtersUpdated); view.announceForAccessibility(filtersUpdated) }"
run "rowMod on a second row" ui/HomeScreen.kt "Attn.NO_PAGES -> Entry(stringResource(R.string.setup_cert), note = stringResource(R.string.attn_no_pages), action = openCert)" "Attn.NO_PAGES -> Entry(stringResource(R.string.setup_cert), note = stringResource(R.string.attn_no_pages), action = openCert, mod = rowMod)"
run "another page passes a backFocus" ui/TopicsUi.kt "PageScaffold(stringResource(R.string.topics_title), back) {" "PageScaffold(stringResource(R.string.topics_title), back, backFocus) {"
run "HomeNoticeLabel drawn outside AttentionRow" ui/HomeScreen.kt "fun StatusPage(back: () -> Unit, openCert: () -> Unit = {}) {" "fun StatusPage(back: () -> Unit, openCert: () -> Unit = {}) { val zz = 0; /* HomeNoticeLabel(n, ev, dns) */"
run "AttentionLive stops merging" ui/HomeScreen.kt "semantics(mergeDescendants = true) { if (!quiet) liveRegion = LiveRegionMode.Polite }" "semantics { if (!quiet) liveRegion = LiveRegionMode.Polite }"
run "AttentionRow call outside AttentionLive" ui/HomeScreen.kt "key(a) { AttentionLive(quiet = attnIsCounter(a)) { AttentionRow(" "key(a) { run { AttentionRow("
