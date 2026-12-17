# Perf harness

Three backends, one budget file, one gate. Every number is measured, none is estimated, and **the app is not
changed for any of it**: the filter file under test is the product one.

| file | what it measures | where it runs |
|---|---|---|
| `host-bench.mjs` | real headless Chrome, real `injection.js`, YouTube-shaped fixture: first sweep of a 500-card feed, how long a card takes to disappear after the page mutates, 2000 appended cards, long tasks, JS heap growth, DOM nodes | any linux with Chrome + node 22 (CI) |
| `device-page-bench.py` | the same numbers on a real Android browser: a fixture served over local HTTP, opened on the device, read back over CDP | the rig, over adb |
| `device-perf.py` | the app itself on a real Android: Home cold start (`am start -W`), app PSS, frame stats | the rig, over adb |
| `profile-cold.mjs` | self time per function during the cold sweep (where to optimise next) | dev machine |
| `gate.mjs` | compares a result file to `budgets.json`; exits 1 on any breach | CI and the rig |
| `budgets.json` | the ceilings, each with the measured baseline it was set from | - |

## How the page numbers are collected

The fixture carries an **observer**, not the app: a `MutationObserver` on the class the filter sets on a hidden
card, and a `PerformanceObserver` for long tasks. The bench reads the observer's timestamps over CDP. Nothing is
added to `injection.js`; the filter runs exactly as it ships.

- `cold_sweep_ms`: from the moment the filter script starts (a marker set just before it) to the last blocked
  card of the first sweep being hidden. It includes parsing the script, so it is larger than the sweep alone and
  comparable between builds, not with numbers measured another way.
- `hide_latency`: for each hide, the time since the most recent mutation that could have caused it. This is the
  delay a person can actually see: the card changed, and this long later it was gone.

`device-page-bench.py` measures the script on device hardware. The app's proxy and TLS are **not** in that path
(the fixture is local HTTP), so its numbers are never mixed with a through-the-proxy run.

## Running

```sh
# host, 3 reps, median -> JSON, then gate
node tools/perf/host-bench.mjs --reps 3 --churn-secs 4 --out perf-host.json
node tools/perf/gate.mjs --results perf-host.json

# device page numbers (rig): the device must reach the host over the docker bridge
ADB="adb -s 127.0.0.1:5555" tools/perf/device-page-bench.py --runs 3 --out perf-devpage.json
node tools/perf/gate.mjs --results perf-devpage.json

# device app numbers (rig)
ADB="adb -s 127.0.0.1:5555" tools/perf/device-perf.py --reps 3 --out perf-dev.json
```

`host-bench.mjs` needs no npm packages (node 22 has `WebSocket`); it launches `$CHROME` (default `google-chrome`)
headless against a fixture built from the real `filters/filters.json` and the real `injection.js`.

Chrome starts with `--remote-debugging-port=0` and the bench reads the port Chrome actually bound from
`<user-data-dir>/DevToolsActivePort`; it never picks a port itself, because a port picked here and closed again can be
taken by anything in between, and Chrome then dies on `bind()` while the bench waits on a port nobody listens on.
The wait is bounded (`YTF_CDP_START_MS`, default 30000 ms) and a timeout fails the run with the state it saw: Chrome
gone with its exit code, no `DevToolsActivePort`, a port nothing accepts on, or a port that accepts but never answers
`/json/version` - followed by Chrome's own stderr. A runner that cannot start Chrome is a red gate, never a skip.

## Rig rules this harness follows

One job at a time (`flock /tmp/rig.lock`). `device-perf.py` force-stops the app to time a cold start, which drops
the VPN, so it relaunches the app afterwards and prints `vpn_up`; a run with `vpn_up=0` must not be read as a
result. Nothing here changes a preference, a keyword or a filter list, and nothing installs anything: point the
harnesses at whatever build is already on the device.

## Budgets

A budget is a ceiling with the baseline it was set from, and the margin is written down in `budgets.json`
(2x on CI runners, which are slower and shared; 1.5x on the rig). A metric whose budget exists but whose result
is missing fails the gate: a harness that stopped measuring must not read green. Raising a limit needs the
measured number that justifies it, in the same PR.
