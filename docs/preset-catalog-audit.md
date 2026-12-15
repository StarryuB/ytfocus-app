# Preset catalog audit

Source: Presets.kt builtin == filters/filters.json (pinned by tools/preset-catalog-docs-test.js). 4 presets, keywords only: no preset has a channel list (so no stale channel).

| id | mode | keywords | README / UI name |
| --- | --- | --- | --- |
| code | Show only | 72 | Programming / Lập trình |
| study | Show only | 107 | Study / Học tập |
| games | Hide | 38 | Games / Game |
| drama | Hide | 21 | Drama and clickbait / Drama và câu view |

Docs that match: README "Presets:" line (names and modes), README games exclusions (dev, devlog, engine, unity, unreal, godot, code, coding, programming, python, lam, jam, tutorial), "geometry nodes" and "blueprint" in code, no bare "blender". Fixed in this audit: README size-limits text said a 101st topic is written and cut (append refuses it since Topics.append; the Add row is hidden at the cap) and did not mention the per-box 256 KiB budget.

Outdated, not fixed (an image): docs/screenshots/dark-topics-en.jpg shows preset rows as "Programming / Show only"; the app now writes "Only show: Programming" (string preset_only_show, a5805fb). Retake on a rig.

## Too-broad plain keywords (proposals only, changing a preset is the owner's decision)

Measured with the engine (vi-keyword-model.cjs, titles invented to show the mechanism; the corpus numbers for `on thi` are in docs/vi-proposals.md G):
- study `on thi` (substring): "Con thien nga" (c-on thi-en), "Don thieu nhi", "Ton thi nhan" all HIT. Proposal `=on thi` (already in G).
- study `de thi`: "Made things worse" HIT (ma-de thi-ngs). Proposal `=de thi`.
- study `mon sinh`: "Mon sinh nhat vui" HIT. Proposal `=mon sinh`.
- code `ai agent`: "Thai agent interview" HIT (th-ai agent). Proposal `=ai agent`.
- games `gaming`: "Gaming chair review" HIT (reasonable); known football-channel FP in G/I.
- shortest plain keyword is `pubg` (4), no FP on the corpus. 1-2 character keywords: none (shortest tokens are whole-word `=c#`, `=ea fc`, `=li 10`).
- code `android` hits phone-review titles only through `!phone !dien thoai !review`: "Best Android launcher" HIT as intended.
Not wrong on purpose: drama `scandal`, `feud`, `prank`; games `zelda`, `speedrun`.

Each proposal needs: filters.json (version > 15), Presets.kt, tools/preset-excl-test.js rows, then excl-test, fp-test, preset-matrix, preset-quality-evidence-test.mjs, tools/corpus/run.js, and the guard tsv (tests/dom-regression/preset-guard-titles.tsv).
