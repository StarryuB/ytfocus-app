#!/usr/bin/env bash
# Mutation proof for tools/gesture-targets-test.js: copies ui/ to /tmp/mt, injects one fake gesture or target per run, and the test must go red. The last run is a control and must stay green. Needs node and python3.
cd "$(dirname "$0")/.."
run(){ # name, python-edit-code
  rm -rf /tmp/mt; mkdir -p /tmp/mt/tools /tmp/mt/app/src/main/java/com/ytfocus/app
  cp tools/gesture-targets-test.js /tmp/mt/tools/; cp -r app/src/main/java/com/ytfocus/app/ui /tmp/mt/app/src/main/java/com/ytfocus/app/
  python3 - "$2" <<'PY'
import sys
p='/tmp/mt/app/src/main/java/com/ytfocus/app/ui/'+sys.argv[1].split('|')[0]
old,new=sys.argv[1].split('|')[1],sys.argv[1].split('|')[2]
s=open(p,encoding='utf8').read(); assert old in s,(old); open(p,'w',encoding='utf8').write(s.replace(old,new,1))
PY
  r=$(node /tmp/mt/tools/gesture-targets-test.js 2>&1); echo "$1: exit=$? FAIL lines=$(echo "$r"|grep -c '^FAIL') $(echo "$r"|tail -1)"; echo "$r"|grep '^FAIL'|cut -c1-110
}
run "pointerInput" "HexAtoms.kt|fun BigButton(text: String, mod: Modifier = Modifier, onClick: () -> Unit) {|fun BigButton(text: String, mod: Modifier = Modifier, onClick: () -> Unit) { val z = Modifier.pointerInput(Unit) {}"
run "combinedClickable" "HexAtoms.kt|.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp)|.combinedClickable(onLongClick = {}, onClick = onClick).padding(horizontal = 12.dp)"
run "onLongClick label" "HexAtoms.kt|fun Action(text: String, onClick: () -> Unit) {|fun Action(text: String, onClick: () -> Unit) { val q = onLongClick"
run "horizontalScroll" "Page.kt|.verticalScroll(rememberScrollState())|.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())"
run "7th clickable" "SetupScreen.kt|Row(Modifier.fillMaxWidth().testTag(\"wizard_progress\")|Row(Modifier.fillMaxWidth().clickable { }.testTag(\"wizard_progress\")"
run "click on switch graphic" "HexAtoms.kt|Box(Modifier.size(38.dp, 23.dp)|Box(Modifier.size(38.dp, 23.dp).clickable { }"
run "two Actions on a line" "SetupScreen.kt|Action(stringResource(R.string.setup_skip)) { onSkip() }|Action(stringResource(R.string.setup_skip)) { onSkip() }; Action(stringResource(R.string.setup_skip)) { onSkip() }"
run "no mutation (control)" "Page.kt|Alignment.TopCenter|Alignment.TopCenter"
