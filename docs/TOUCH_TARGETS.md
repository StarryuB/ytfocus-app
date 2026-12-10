# Touch targets

Every element you can tap, its minimum size in dp computed from the source, at the
three system font scales (1.0, 1.3, 2.0). Android asks for 48 x 48 dp. Computed
from the code, not measured on a device; a source check guards the floors.

## The six shapes every touch point uses

| Shape | Where defined | Min height (dp) | Min width (dp) |
| --- | --- | --- | --- |
| Entry (a row) | HexAtoms.kt | 48 (floor; text can grow it) | full width |
| Toggle (a switch row; the whole row is the target, not the 38 x 23 thumb) | HexAtoms.kt | 48 (floor) | full width |
| BigButton | HexAtoms.kt | 52 (ButtonMinDp) | full width |
| Action (text button) | HexAtoms.kt | 48 | 48 |
| Back button | Page.kt | 48 (fixed box) | 48 |
| Text fields | TopicsUi.kt (name), HomeScreen.kt (keywords) | 48 (name); 112 / 137.2 / 196 at 1.0 / 1.3 / 2.0 (keywords, minLines 4) | full width |

One raw clickable exists outside these shapes: the "notifications are off" note on
Home (HomeScreen.kt). It carries its own heightIn(min = 48.dp). The source check
rejects any new raw clickable or toggleable outside the pinned shapes.

Font scale never shrinks a target: the floors are dp, and text only makes rows
taller. With the keyboard open the Keywords box can be capped to the space above
the keyboard; its floor there is 70 dp (2 lines + padding), still over 48.

## Per screen

Home: error actions (retry, reinstall certificate, VPN settings, get browser) are
Action; the status row, blocks, keywords, topics, certificate, always-on and
language rows and the topic-syntax help row are Entry; the per-source switches are
Toggle; the notifications note is the pinned raw clickable. All 48 dp or more.

Blocks: back button only. 48 x 48 dp.

Keywords: back button 48 x 48 dp; the keywords box is 112 / 137.2 / 196 dp tall at
font 1.0 / 1.3 / 2.0 (keyboard closed), floor 70 dp with the keyboard open.

Topics: the undo row, each topic row, each preset row and the add row are Entry
(48 dp); the editor's name field is 48 dp, the show/hide rows, the on switch, the
delete row and the syntax row are Entry or Toggle (48 dp).

Language and reset (Settings): the undo row, both language rows and the reset row
are Entry (48 dp).

Certificate: the install / reinstall button is a BigButton (52 dp).

Setup: allow, open settings, start, allow unrestricted and finish are BigButton
(52 dp); skip, try again, VPN settings and get browser are Action (48 dp).

Status: the certificate fallback row and every attention row (certificate missing
/ untrusted / expiring, always-on off, battery or data saver, no pages, filters
failed) are Entry (48 dp).

## Under 48 dp

None. Every touchable element is at or above 48 x 48 dp at font 1.0, 1.3 and 2.0,
so there is no element that needs a reason, and nothing to fix.
