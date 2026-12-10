#!/usr/bin/env bash
# Runs every a11y Node check and prints one line per file: OK, FAIL or SKIP. Exit 1 when any file fails.
# These are source-text and model checks. None of them runs the app, TalkBack, a font scale or a keyboard.
# Needs node. A test that needs jsdom uses NODE_PATH / JSDOM_PATH from the environment if they are set.
# A file that is not on this branch is SKIP (it lives on another lane); SKIP does not fail the run.
# Usage: tools/run-a11y-checks.sh [-v]     -v prints the output of a failing file
cd "$(dirname "$0")/.." || exit 2
command -v node >/dev/null || { echo "run-a11y-checks: node not found" >&2; exit 2; }
V=0; [ "$1" = "-v" ] && V=1
TESTS="
talkback-order-test.js
setup-progress-test.js
switch-access-test.js
error-semantics-test.js
keyboard-complete-test.js
esc-keyup-test.js
ime-vi-compose-test.js
ime-vi-vectors-test.js
font-scale-focus-test.js
font-scale-display-test.js
touch-targets-test.js
touch-targets-keywords-test.js
contrast-model-test.js
contrast-scan-test.js
dark-mode-switch-test.js
readme-attn-order-test.js
rotation-focus-restore-test.js
reduce-motion-timeouts-test.js
screen-titles-test.js
state-descriptions-test.js
keyboard-nav-more-test.js
landscape-split-test.js
orientation-test.js
localized-strings-audit-test.js
channel-descriptions-test.js
notification-alerts-test.js
gesture-targets-test.js
contrast-recheck-test.js
content-desc-test.js
font-scale-measure.js
reduced-motion-and-timing-test.js
error-recovery-paths-test.js
status-page-focus-test.js
topics-keywords-flow-test.js
setup-flow-test.js
a11y-device-checklist-test.js
keyboard-switch-voice-model-test.js
injected-ui-contrast-test.js
injection-contrast-test.js
notice-role-status-test.js
page-dark-sample-test.js
large-text-a11y-model-test.js
onstop-flush-scope-test.js
scope-cancel-sweep-test.js
service-edge-model-test.js
notif-permission-edge-test.js
process-death-restore-edge-test.js
ipc-edge-test.js
talkback-live-region-edge-test.js
dynamic-type-edge-test.js
voice-access-duplicate-names-test.js
ime-telex-timeline-test.js
keyboard-dpad-nav-test.js
notification-a11y-edge-test.js
vi-a11y-wording-test.js
talkback-plan-test.js
text-box-input-model-test.js
manifest-exposure-test.js
setup-exits-table-test.js
rtl-mirroring-audit-test.js
settings-language-page-states-test.js
ime-keywords-landscape-test.js
touch-target-rig-model-test.js
vi-diacritics-render-test.js
rotation-state-audit-test.js
focus-order-table.js
focus-sequence-model.js
"
ok=0; bad=0; skip=0; checks=0
for t in $TESTS; do
  f="tools/$t"
  if [ ! -f "$f" ]; then echo "SKIP $t (not on this branch)"; skip=$((skip+1)); continue; fi
  out=$(timeout 120 node "$f" 2>&1); rc=$?
  n=$(printf '%s\n' "$out" | grep -c '^ok')
  if [ $rc -eq 0 ] && ! printf '%s\n' "$out" | grep -q '^FAIL'; then
    echo "OK   $t ($n ok lines)"; ok=$((ok+1)); checks=$((checks+n))
  else
    echo "FAIL $t (exit $rc, $(printf '%s\n' "$out" | grep -c '^FAIL') FAIL lines)"; bad=$((bad+1))
    [ $V -eq 1 ] && printf '%s\n' "$out" | grep -v '^ok' | head -20 | sed 's/^/     /'
  fi
done
echo "files: $ok OK, $bad FAIL, $skip SKIP; $checks ok lines in the OK files"
[ $bad -eq 0 ]
