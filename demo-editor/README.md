# demo-editor: cut the YTFocus demo without inventing anything

Takes the raw screen recording(s) of one demo run plus the marker screenshots the
recording run captured, cuts the dead time, joins the scenes in Khang's order,
encodes 720x1280 under a size budget, and checks every second of the result.

No text is added, no frame is generated, no scene is reordered: every cut
boundary is a screenshot that was taken at that moment, located inside the video
by frame matching.

## What the recording run has to leave behind

One continuous screenrecord (or several clips in capture order) plus one
screenshot per boundary, saved as `<name>.png` at the emulator's 720x1280:

| marker | taken when |
| --- | --- |
| `m-home-off-start` | Home is showing, filter OFF, before scrolling |
| `m-home-off-end` | Home, filter OFF, after the last video has been on screen |
| `m-shorts-off-start` | Shorts, filter OFF, short A on screen |
| `m-app-off` | YTFocus app, filter OFF (the moment before the switch) |
| `m-app-on` | YTFocus app, filter ON |
| `m-home-on-start` | Home is showing, filter ON, before scrolling |
| `m-home-on-end` | Home, filter ON, after the last video has been on screen |
| `m-shorts-on-start` | Shorts, filter ON, short A on screen |
| `m-shorts-on-end` | Shorts, filter ON, short D on screen |
| `m-app-final-start` | YTFocus app, keyword list + "Filter is on" |
| `m-app-final-end` | same screen, a few seconds later |

`shot-app-off` is also the end of the filter-off Shorts scene, so the app screen
that appears after the Shorts is the boundary. A screenshot may be reused for two
neighbouring boundaries; it is matched once.

The run must keep the order of Khang's request, because the editor resolves
markers in plan order (a single capture of a single run is what makes the second
"Shorts, short A" screenshot unambiguous):

1. filter OFF: Home (8 videos, slow scroll) -> Shorts A, B, C, D
2. switch the filter ON in the app
3. filter ON: Home (5 videos, the blocked ones gone, the rest moved up) -> Shorts A -> D
4. end on the app screen with "Block by keyword 1" and "Filter is on"

## Run it

```bash
python3 demo-editor/edit.py \
  --raw out/demo-raw.mp4 \
  --shots out \
  --plan demo-editor/plan.demo.json \
  --out out/demo-final.mp4 \
  --budget-mb 14

python3 demo-editor/qa.py \
  --video out/demo-final.mp4 \
  --timeline out/demo-final.mp4.json \
  --report out/demo-final.qa.json \
  --sheet out/demo-final.flags.png \
  --scenes-sheet out/demo-final.scenes.png
```

`--raw` may be repeated when the run was split into several clips; they are read
in the order given and treated as one timeline.

`edit.py` exits non-zero when a marker screenshot is missing, a marker does not
match the footage, or a scene comes out shorter than its `min`. It prints a
`WEAK` line when a marker is ambiguous. The resolved timeline (raw time, clip,
final time per scene, marker confidence) is written to `<out>.json`.

## Plan file

```json
{"name": "04-home-on", "label": "Home, filter on", "from": "m-home-on-start",
 "to": "m-home-on-end", "start_off": 0.2, "hold": 0.5, "min": 4.0, "max": 20}
```

* `from` / `to` — marker screenshot names (or `from_time` / `to_time` in seconds
  of the raw, for a boundary that has no screenshot).
* `start_off` — seconds added after the `from` marker (default 0).
* `hold` — for a `to` marker: how long to stay on that screen before cutting
  (default 0.5, clamped to the time that screen is actually up).
* `end_off` — seconds added after the `to` point (negative trims back).
* `min` / `max` — sanity bounds; violating them is an error, not a silent trim.

If the recording run names its screenshots differently, map them in the plan
instead of renaming files:

```json
{"aliases": {"m-app-off": "rec-2-app-off", "m-app-final-start": "rec-6-keywords"}}
```

## QA

`qa.py` decodes the finished file twice and reports, with times:

* `black`, `white`, `blur`, `flat` — stretches that would make the demo look broken
* `repeat` — a scene whose mid frame matches the previous scene (a cut in the
  wrong place, or the same screen shown twice)
* notes — static stretches and per-scene sharpness (informational: a still app
  screen is not a defect)

It writes `<report>` with the per-scene rollup and two contact sheets: one frame
per scene, and one frame per flagged moment.

## Self-test

`test.sh` builds a synthetic 720x1280 "raw" with three planted defects (a white
reload flash, a frozen stall, a blurred stretch), edits it, and asserts that QA
finds the white flash and the blur at the right times and does not invent
anything else.

## Marker content check (on by default)

Locating a marker proves the screen was on screen at that moment, not that it was
the right screen. Each marker can carry what it must read, and the cut is refused
before encoding if a screenshot shows something else:

```json
{"markers": {
  "m-shorts-on-start": {"must_show": ["Cat refuses to move from the keyboard"]},
  "m-shorts-on-end":   {"must_show": ["Golden retriever tries ice cream for the first time"],
                        "must_not_show": ["Cat refuses to move from the keyboard"]},
  "m-app-on":          {"must_show": ["Filter is on"]}}}
```

Titles match on words (OCR drops some), short labels like `Filter is on` must
appear whole so on/off cannot be confused. Screenshots below 1100px tall are
doubled before OCR: a 540x960 capture reads as noise at 1x. `--no-marker-ocr`
skips the check; a rule naming a screenshot that does not exist is an error.

## Mixed sources: video beats + app stills

The Home/Shorts beats can come from one continuous capture (cut by marker
screenshots) or from one clip per beat. The app beats can be still screenshots
held for a couple of seconds. A scene says which it is:

```json
{"name": "06-shorts-on", "file": "06-shorts-on.mp4", "min": 2.0}          // a whole clip
{"name": "03-app-off", "kind": "still", "image": "m-app-off", "hold": 2.0} // a real screenshot
{"name": "01-home-off", "from": "m-home-off-start", "to": "m-home-off-end"} // cut by markers
```

Each beat can also declare what it must show, read from its own footage (start,
middle and end frame) before anything is encoded:

```json
{"name": "06-shorts-on", "must_start_with": ["Cat refuses to move from the keyboard"],
 "must_end_with": ["Golden retriever tries ice cream for the first time"],
 "must_not_show": ["Minecraft parkour but the floor is lava", "I built a Minecraft house in 60 seconds"]}
```

That is the claim "from short A one swipe lands on D, B and C never appear",
checked against the footage itself.

## Capture size

The device may write 540x960 to get a higher frame rate; `edit.py` scales any
capture to 720x1280 on export, so nothing else changes. `test.sh` runs at both
sizes: `SIZE=540x960 bash test.sh`.

## Checking the video says what it claims

`verify_titles.py` reads the finished file with tesseract (OCR on sampled frames of
every scene) and checks, per scene, which titles must be visible and which must be
gone. That is the check that the "Minecraft videos disappeared and the rest moved
up" part really happens in the footage, instead of trusting the recording lane.

```bash
python3 demo-editor/verify_titles.py --video out/demo-final.mp4 \
  --timeline out/demo-final.mp4.json --expect demo-editor/expect.titles.json \
  --report out/demo-final.titles.json
```

`expect.titles.json` is keyed by scene name:

```json
{"01-home-off": {"present": ["I Survived 100 Days in Minecraft Hardcore"], "absent": []},
 "04-home-on":  {"present": [], "absent": ["I Survived 100 Days in Minecraft Hardcore"]}}
```

Exit code 1 means a title that should be gone was still read, or one that should
be there never appeared. OCR drops words, so a title counts as read when at least
60% of its long words appear in the frame text.
