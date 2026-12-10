# Back navigation audit

One screen state, no back stack: MainActivity holds the current screen name, the system
BackHandler is disabled on Home and on the setup wizard, and every other screen asks
NavBack.target where Back goes. The UI back arrow and the system Back press run the same
callback (PageScaffold installs BackHandler(onBack = back)), so they can never disagree.

| screen | UI back arrow | system Back |
|---|---|---|
| Home | (no arrow) | exits the app |
| Setup, any step 1-4 and done | (no arrow) | exits the app |
| Settings (language) | Home | Home |
| Blocks, Topics, Keywords, Status | Home | Home |
| Topic editor | Topics | Topics |
| Certificate | the page that opened it (Home or Status) | same |

Setup specifics:

- The wizard is not a stack. The step is derived from system state
  (stepFor(notifications, certificate, filter running, battery, skip flags)), so there is
  no "back to step 1" to go to: Back on step 2 or 3 leaves the app, and reopening resumes
  at the first unmet step. Skip flags are one-way for the session.
- A completed setup can never come back: finish goes straight to Home, the start-screen
  gate (NotifTargets.screenFor) returns "setup" only while setupDone is false, and
  NavBack never returns "setup", so no Back press from Home lands in a finished wizard.
- screen and certFrom are rememberSaveable: a rotation keeps the page and its Back target.

Check rows (tools/setup-back-nav.js):

- GREEN B1: system Back exits the app on Home and on every setup step: the one BackHandler is disabled exactly when screen is "home" or "setup"; every other screen asks NavBack.target
- GREEN B2: page Back targets: Topic editor -> Topics, Cert -> the page that opened it (Status or Home), Settings/Blocks/Topics/Keywords/Status -> Home; "setup" is never a Back target
- GREEN B3: the wizard has no back arrow on any step (PageScaffold is called without a back) and no BackHandler of its own, so Back on step 2 or 3 leaves the app, it does not walk to an earlier step
- GREEN B4: the wizard step is derived from system state (stepFor(notif, cert, running, battery, skips)), not walked: reopening the app mid-setup resumes at the first unmet step; skip flags are one-way for the session
- GREEN B5: a completed setup can never come back: finish goes straight to Home, and the start-screen gate returns "setup" only while setupDone is false; combined with B2, no Back press lands in a finished wizard
- GREEN B6: screen and certFrom are rememberSaveable, so a rotation keeps the page and its Back target (Cert still returns to Status or Home after a recreate)
- GREEN B7: the back arrow and the system Back press are the same callback (PageScaffold installs BackHandler(onBack = back)): Settings goes Home by either, no divergence between arrow and gesture
