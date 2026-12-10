# Dialog, snackbar and text box text

Source search over app/src/main/java and the Entry and text box measures in tools/vi-largefont-measure.py ("Text boxes and the keyboard" section). Pillow estimate, not a device run.

- Toast, Snackbar, AlertDialog, Popup and DropdownMenu are not used anywhere. Two comments say so for the export error (a line on the screen, not a Toast). The notices that act like a snackbar are Entry rows in a Card: "Deleted <topic>" with "Undo" (Topics) and "Filter list was reset" with "Undo" (Language page). They wrap and stack under the rules in docs/TEXT_OVERFLOW_HOME_AND_SETUP.md, are polite live regions, and stay for at least 5 seconds (longer when the system "Time to take action" is longer).
- The only placeholder is the empty Keywords box hint (keywords_hint, 3 short lines). It is drawn inside the box, so the box grows if it were longer; at font 2.0 it is 3 lines in a box that is 4 lines high. The topic boxes have no placeholder.
- Text boxes get their spoken name from the heading above them. A contentDescription on a box would replace the typed text for TalkBack, so none is set on purpose (TextFieldRulesTest, A11ySemanticsTest, docs/A11Y.md).
- Keyboard: the page column scrolls and takes the keyboard height as padding (safeDrawingPadding, which already includes the keyboard, then imePadding, which adds nothing more because the first one consumes the inset). With a keyboard of 300 dp the room above it is 196 dp on a 568 dp tall phone and 268 dp on a 640 dp tall one; one text line with its padding is 49 dp at font 1.0 and 70 dp at 2.0, so it fits. In landscape on a 320 dp tall screen with a 200 dp keyboard the room is 72 dp, which fits one line at 2.0 (70 dp) with 2 dp spare. The keyboard height is an assumption.
- Not verified: that the focused box scrolls into view on a device, and whether a keyboard in landscape takes the whole screen (extract mode).

No hole found, so no code change. HomeScreen and TopicsUi have no Toast, no dialog, no popup; a guard test keeps it that way.
