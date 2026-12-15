#!/usr/bin/env bash
# Self-test: build a synthetic raw with planted defects, edit it, and assert that
# QA finds exactly the defects that survived the cut, that the marker content
# check passes on a good capture, and that it refuses a capture whose markers
# show the wrong screen.
#   SIZE=540x960 bash test.sh     # same test at the capture size the lane uses now
set -euo pipefail
cd "$(dirname "$0")"
WORK=${WORK:-/tmp/editor-selftest}
SIZE=${SIZE:-720x1280}
rm -rf "$WORK"; mkdir -p "$WORK"

echo "== 1. synthetic raw + markers ($SIZE)"
python3 make_sample.py --out "$WORK/raw.mp4" --shots "$WORK/shots" --size "$SIZE"

echo "== 2. cut / order / encode"
python3 edit.py --raw "$WORK/raw.mp4" --shots "$WORK/shots" --plan plan.sample.json \
                --out "$WORK/final.mp4" --budget-mb 3

echo "== 3. QA"
python3 qa.py --video "$WORK/final.mp4" --timeline "$WORK/final.mp4.json" \
              --report "$WORK/final.qa.json" --sheet "$WORK/flags.png" \
              --scenes-sheet "$WORK/scenes.png" --tmp "$WORK/qa"

echo "== 4. a marker that shows the wrong screen must be refused"
python3 - "$WORK" <<'PY'
import json, sys
work = sys.argv[1]
p = json.load(open("plan.sample.json"))
p["markers"]["shot-shorts-on-a"] = {"must_show": ["Golden retriever tries ice cream for the first time"]}
json.dump(p, open(f"{work}/bad-plan.json", "w"), indent=2)
PY
if python3 edit.py --raw "$WORK/raw.mp4" --shots "$WORK/shots" --plan "$WORK/bad-plan.json" \
        --out "$WORK/should-not-exist.mp4" --budget-mb 3 > "$WORK/bad.log" 2>&1; then
  echo "FAIL: the wrong-screen marker was accepted"; exit 1
else
  grep -q "should show" "$WORK/bad.log" && echo "refused as it should: $(grep -m1 'should show' "$WORK/bad.log" | cut -c1-90)"
fi

echo "== 5. assertions"
python3 - "$WORK" <<'PY'
import json, sys
work = sys.argv[1]
qa = json.load(open(f"{work}/final.qa.json"))
tl = json.load(open(f"{work}/final.mp4.json"))
flags = qa["flags"]
assert qa["info"]["width"] == 720 and qa["info"]["height"] == 1280, qa["info"]
assert qa["info"]["size"] <= 3 * 1024 * 1024, "over budget"
assert len(tl["scenes"]) == 6, "expected 6 scenes"
assert [s["name"] for s in tl["scenes"]] == ["01-home-off", "02-shorts-off", "03-toggle-on",
                                             "04-home-on", "05-shorts-on", "06-app-final"]

def has(kind, lo, hi):
    return [f for f in flags if f["reason"].startswith(kind) and f["end"] > lo and f["start"] < hi]

assert has("white", 11.5, 13.5), f"white flash not found: {flags}"
assert has("blur", 21.0, 23.2), f"blur not found: {flags}"
assert not has("repeat", 0, 1e9), f"false repeat flag: {flags}"
assert not has("flat", 0, 1e9), f"false flat flag: {flags}"
assert not has("black", 0, 1e9), f"false black flag: {flags}"
assert not has("white", 0, 11.5) and not has("white", 13.5, 1e9), f"false white flag: {flags}"
print("selftest OK:", len(flags), "defects,", len(tl["scenes"]), "scenes,",
      round(qa["info"]["size"] / 1e6, 2), "MB")
PY
