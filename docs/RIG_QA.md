# Rig QA probes and probe_lint

The rig probes (`tools/rig-qa/lap8.py`, `qa136.py`, `qa136.sh`, `qa_lap9.sh`, and the other `tools/rig*` scripts) hold UI strings, element ids, classes and log texts copied from the app. When the app changes one of them, the probe does not fail loudly: it reports FAIL for a screen that is fine, or a false 0. Two real cases (z15/z19): `qa136.py` read `#ytf-js`, which `injection.js` removes on purpose, and `lap8.py` looked for the title "Chứng chỉ HTTPS", now "Chứng chỉ". `probe_lint.py` catches this on the host, with no device and no gradle.

## Run it
    python3 tools/rig-qa/probe_lint.py                 # exit 0 = no drift
    python3 tools/rig-qa/probe_lint.py --en-twins      # also fail on VI-only regexes (use before an EN rig run)
    python3 tools/rig-qa/probe_lint.py --self-test     # mutates a copy of the probes and checks every kind is flagged
    python3 tools/rig-qa/probe_lint.py --root DIR --probes DIR --extra 'GLOB' ...   # another checkout, other scripts
It also runs in `tools/run-parity.sh` (lint and self-test), and `tools/check-gates-test.py` checks that it is not green on an empty tree. It exits 1 if it checked fewer than 20 items (`YTF_MIN_PROBE_ITEMS`).

## What it checks (finding kinds)
| Kind | Probe text | Must be found in |
|---|---|---|
| ui, ui-anchored | lap8 regex alternatives; `^x$` means the exact string | `values/strings.xml`, `values-vi/strings.xml`, or `injection.js` (anchored: equal to one whole value) |
| id-missing, id-removed-by-injection.js | `getElementById('x')` | injection.js, injection.css or PageInjector.kt; and `x` must not be removed by `injection.js` itself (`me.id === 'x'`) |
| class-missing | `.ytf-*` selectors | injection.js or injection.css |
| notice-text | qa136 notice regex (VI and EN) | injection.js (`\uXXXX` decoded) |
| log-substring, log-tag | `for k in '...'` in qa_lap9.sh, `logs \| grep "..."`, `logcat -s TAG` | app/src/main/java (case-insensitive substring; tags as string literals) |
| log-regex | `re.compile(r'TAG\s*:\s*text')` in log parsers | tag literal and the leading text of the message in app/src/main/java |
| component, action, port | `$PKG/.X`, `$PKG.START`, `PROXY_PORT:-N` | AndroidManifest.xml, the action constants, any source file |
| no-en-twin (only with `--en-twins`) | a lap8 regex that matches a VI string | the same regex must also contain that string's EN value |

## Allowlists (in the file, each with a reason)
- `EXTERNAL_OK = {'QUIC'}`: lap8 C6 asserts that "QUIC" is NOT on Home (the note was dropped in 66e4407). An absence probe cannot require the text to exist.
- `SYSTEM_LOG_OK = {ForegroundServiceDidNotStart, ForegroundServiceDidNotStartInTime}`: Android system log text, grepped from the whole logcat; it never appears in app code.
- `ALT_MAP`: probe text that is the front of a longer string with a placeholder ("chưa được lọc: 0" for "Trang hiển thị chưa được lọc: %1$d"); the mapped part is what must exist.
Add to an allowlist only with a reason in the comment. A new entry that hides a real drift defeats the check.

## Add a probe
1. Put UI strings in a lap8-style regex literal `r'...'`, ids in `getElementById('...')`, classes as `'.ytf-...'`, log checks as `for k in '...'` or `logs | grep -c "..."`, so the lint can see them. Strings built in code (f-strings, concatenation) are not seen.
2. Run `probe_lint.py`; fix the probe to the app's current text, or the lint finding is a real app change to tell QA about.
3. If the probe has a new kind of reference (a new component, a new log tag), add a mutation for it to `self_test()` so it cannot go unchecked.
4. Absence probes: add the text to `EXTERNAL_OK` with the reason, as for QUIC.

## What it cannot see
Device-only results (rendering, rig state such as which topic is stored, timing, YouTube's own DOM like `ytm-video-with-context-renderer`), regexes with real regex syntax (skipped), and scripts that are not on this host. `tools/rig-qa/EXPECTATIONS.md` lists which lap8/qa136 expectations are device-only and which run on z15. lap8 is VI-locale by design (`--en-twins` lists the 15 VI-only regexes).
