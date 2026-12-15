#!/usr/bin/env bash
# Cut the demo from whatever the editor workflow published to demo/editor-out.
# Usage: bash cut_from_branch.sh [workdir]
set -euo pipefail
WORK=${1:-/tmp/editor-run}
REPO=${REPO:-https://github.com/StarryuB/ytfocus-app.git}
HERE=$(cd "$(dirname "$0")" && pwd)

rm -rf "$WORK"; mkdir -p "$WORK"
git clone --depth 2 --branch demo/editor-out "$REPO" "$WORK/src"
OUT="$WORK/src/out"
RAW="$OUT/raw-demo.mp4"
[ -s "$RAW" ] || { echo "no raw-demo.mp4 in out/ yet; contents:"; ls -la "$OUT"; exit 1; }

ARGS=(--raw "$RAW")
python3 "$HERE/edit.py" "${ARGS[@]}" --shots "$OUT" --plan "${PLAN:-$HERE/plan.demo.json}" \
  --out "$WORK/demo-final.mp4" --budget-mb "${BUDGET:-14}"
python3 "$HERE/qa.py" --video "$WORK/demo-final.mp4" --timeline "$WORK/demo-final.mp4.json" \
  --report "$WORK/demo-final.qa.json" --sheet "$WORK/flags.png" \
  --scenes-sheet "$WORK/scenes.png" --tmp "$WORK/qa"
python3 "$HERE/verify_titles.py" --video "$WORK/demo-final.mp4" \
  --timeline "$WORK/demo-final.mp4.json" --expect "$HERE/expect.titles.json" \
  --report "$WORK/demo-final.titles.json" --tmp "$WORK/titles" || true
echo "done -> $WORK"
