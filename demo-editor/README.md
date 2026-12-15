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
