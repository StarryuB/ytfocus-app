# Colour contrast

Measured with `python3 tools/contrast-scan.py` (WCAG 2.x relative luminance) on `values/colors.xml` and `values-night/colors.xml`. The check `tools/contrast-scan-test.js` runs it with `--check` and fails if a pair below drops under its minimum.

Minimums: text 4.5:1 (3:1 only for large text, none is used), parts of controls (switch track and outline, focus ring) 3:1. Decorative fills and separators have no minimum.

Text is only drawn in `ink`, `quiet`, and `page` (on the `ink` button). The keyword-lint lines read as notes in `quiet`, like every other note, so there is no warn colour. The pairs the code uses:

| Pair | Light | Night | Minimum |
| --- | --- | --- | --- |
| ink on page | 16.50 | 17.20 | 4.5 |
| ink on sheet | 15.24 | 14.55 | 4.5 |
| quiet (notes) on page | 6.32 | 8.84 | 4.5 |
| quiet (notes) on sheet | 5.84 | 7.48 | 4.5 |
| page on ink (button label) | 16.50 | 17.20 | 4.5 |
| switch track ink on sheet | 15.24 | 14.55 | 3 |
| switch off outline quiet on sheet | 5.84 | 7.48 | 3 |
| focus ring ink on page / sheet | 16.50 / 15.24 | 17.20 / 14.55 | 3 |

No pair is below its minimum, so no colour was changed.

States (same script, section "states"). A press draws the ink colour at 10 % over the item; the focus ring is 2 dp ink; a disabled switch row is drawn at 50 % opacity.

| State | Light | Night | Minimum |
| --- | --- | --- | --- |
| pressed: ink text on sheet / page | 12.54 / 13.55 | 10.86 / 13.31 | 4.5 |
| pressed: quiet note on sheet / page | 4.80 / 5.19 | 5.58 / 6.84 | 4.5 |
| pressed: button label (overlay is ink on ink) | 16.50 | 17.20 | 4.5 |
| focus ring on a pressed sheet | 12.54 | 10.86 | 3 |
| disabled: ink title at 50 % on sheet / page | 3.22 / 3.26 | 4.67 / 4.97 | none (inactive) |
| disabled: quiet note at 50 % on sheet / page | 2.13 / 2.20 | 2.94 / 3.09 | none (inactive) |

Pressed and focused pass their minimums, so no colour was changed. The quiet note on a pressed card in the light theme has the least room (4.80 against 4.5). Disabled text is below 4.5 in both themes, except the ink title at night on the page and on the sheet (4.97 / 4.67); WCAG 1.4.3 exempts inactive components, and the reason a switch is disabled is also spoken through its state description.

Not required to meet a minimum, and low on purpose:
- Switch off fill `modifier` on sheet (1.34 light, 1.73 night): the outline (5.84 / 7.48) shows the state.
- Separators `rule` on sheet (1.22 / 1.35) and the hairline `rule` on page (1.32 / 1.60): decorative; the text carries the meaning. The wizard's step bars are gone (the step count is header text now), so no bar is measured here.
- A disabled switch is drawn at half opacity. WCAG exempts inactive components. Measured on sheet: ink 3.22 light / 4.67 night, quiet 2.13 / 2.94.

Not measured by this script: the launcher and notification icons (system drawn), text over images or video (the app draws none), and colours the system adds (status bar, dialogs, Android settings pages).

Unused colours: `key` and `ic_launcher_background` are defined but drawn nowhere. If `key` is ever reused, its would-be ratios are pinned in the same check: as a surface it passes with ink and quiet text in both themes (light 17.10 / 6.55, night 11.21 / 5.76); as text on page or sheet it is invisible (1.04-1.53), so that use is never allowed.
