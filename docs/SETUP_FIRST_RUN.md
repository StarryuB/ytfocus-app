# First install, from the first open to a working filter (audit 2026-12-08, no defect)

What a brand-new user walks through, step by step, and what happens on every refusal, exit and
reopen. Read from the source; every behavior named here is pinned by a test. Companion docs:
SETUP_BACK_NAV.md (Back behavior), UPGRADE_MIGRATION.md (what an upgrade keeps).

## The measured first run (rig, 2026-12-14, 1.67 vc77)

Five taps from opening the app to a filter that runs: Allow notifications (the step's button), Allow in the
system dialog, Not now for the battery exemption, Turn on, OK in the VPN dialog. The certificate step is not a
tap in the app: it sends the user to Settings and comes back on its own once the store has the CA. After the CA
is installed the browser must be closed and reopened once, or its first page is not filtered (measured: css=0 on
the page opened right after the install, css=1 on the same page after a force-stop and reopen); the wizard says
so on the certificate step. Not now on the battery exemption leaves the app off the deviceidle whitelist, so Doze
may pause the filter; the wizard says so under that skip.

## The gate

MainActivity computes isSetupDone before composing anything - no frame is drawn until the scan
answered, so the first screen is never wrong (MainActivity.kt:95). Not done: the wizard. Done:
Home. A finished setup cannot come back and Setup is never a Back target (SetupBackNavTest).

## The steps and their order

NOTIF (1) → CERT (2) → VPN (3) → BATTERY (4) → DONE (SetupFlow.kt:7-11; the progress bar counts
four, the done screen is not a step, SetupFlow.kt:14). The order is load-bearing:

- Notifications first: the cheapest permission, and its body says why ("So you know if the
  filter stops.", strings.xml:73).
- Certificate BEFORE VPN: the first filter start then actually filters. VPN first would make the
  first run blind (no CA, every connection passed through unfiltered).
- Battery last: optional; the filter already works without it.

## Resume: there is no saved position

The current step is never stored - it is recomputed from live system state (permission granted,
CA present, filter running, battery flag) plus the skip choices on every open
(SetupScreen.kt:162 (step), WizardStateTest.theStepItselfIsNeverStoredOnlyDerived,
stepIsAPureFunctionOfSystemStateAndSkips). Closing the app mid-wizard and reopening lands on the
first incomplete step, by construction. The skip choices are kept in the `ytf_setup` prefs
(`SetupFlow.markSkipped`, read back in `SetupReads.read`), so a Not now survives a rotation, a
process death and closing the app; they are spent when the setup finishes (`SetupFlow.finishSkips`),
and the notification one becomes "already asked" so the Home frame does not repeat the dialog. A skipped notification step does not bounce the user back to step 1,
and the post-setup notification request does not fire after that skip
(`SetupFlow.shouldAskNotifications`, once per install). The certificate screen's own
resume is pinned by ytf-CertScreenResumeTest.

## Every refusal path

- Notifications refused: counted (SetupScreen.kt:151). After two refusals the system stops
  asking, so the step grows an Open settings action that lands on the app's notification page
  (SetupScreen.kt:249). Skip leaves the step at any time.
- Certificate: the direct install intent runs first; on OEMs without it the app falls back to
  Security settings and shows per-OEM steps plus failure lines (cert install/export failed),
  all announced to TalkBack. Skip exists for MDM / no-lock-screen devices; Home then keeps
  saying the certificate is needed.
- VPN consent refused: only RESULT_OK grants (ConsentPolicy.kt:10 (of)); a refusal shows a
  "denied" line with Try again (the same consent intent re-asked), and after two refusals a
  VPN-settings shortcut appears (SetupScreen.kt:281). The line goes stale on purpose once the
  filter runs (SetupScreen.kt:342 (deniedStillShown)). A service that refuses to start shows
  the reason, and when the reason is the missing browser a Get button opens the store
  (SetupScreen.kt:289-290; browserMissingAction).
- Chrome not installed: the Get button tries market:// first and falls back to the Play web
  URL (SetupScreen.kt:216 (onGetBrowser)); pinned by BrowserMissingActionTest.
- Battery: opens the app's own details page first (it carries "Unrestricted"), falls back to
  the battery-optimization list, and if neither opens the step skips itself
  (SetupScreen.kt:189-195). Not now under it says what it costs
  (setup_skip_battery_note): without the exemption Doze can pause the filter while the screen is off.

## The VPN step: no plain Skip, but never a dead end

VPN (step 3) has no plain Skip: the app IS the filter, so the normal path is to turn it on.
It is not a dead end either (fixed 2026-12-14, lane/wizard-fix): as soon as the step shows a
refusal or a failed start (VPN permission refused, `establish()` returned null because another
VPN holds the device or a policy blocks it, the service refused to start), a Not now appears and
finishes the setup. Home is then reachable with the big Turn on button and the same error line,
so the app can be set up and the filter turned on later. Before a start was attempted there is no
skip, and system Back still exits the app from the wizard
(SetupBackNavTest.systemBackExitsOnHomeAndSetup, theWizardHasNoBackAffordance), nothing is
half-applied, and the next open resumes on the same step.

## Done

The last screen says "Open YouTube in Chrome or Cromite." (strings.xml:81) and Finish writes
setup-done off the main thread, then closes (SetupScreen.kt:205 (onFinish)). Home then shows the
running status line and the rows (Status, Blocks, Keywords, Topics, Certificate, Settings); the
attention card appears only when something needs it, at most two rows (HomeScreen.kt:274). There
is no "add a keyword" nudge on Home itself - the hint lives on the Keywords page when the box is
empty (HomeScreen.kt:407). With no keywords and no topics the filter runs but hides nothing;
that is a design choice, not a stuck state.

## Whole-flow proof

WizardFlowOracleTest fuzzes the flow: invariants hold for every seed and event sequence (:40),
every start state reaches the end (:92), a fresh install is never done (:87), and a replaced CA
reopens the wizard at the CA step only (:78). An upgrade that already has the CA and ran the
filter counts as set up (SetupFlow.kt:78 (shouldMigrate), :34 (hasRun)).

## Result against the RED criterion

No step can wedge: every refusal has a retry plus a settings fallback and, except VPN, a Skip;
the unskippable VPN step is escapable with system Back and resumes cleanly. No RED.
