# Settings toggles: write order, persistence, effect, defaults

Every Blocks-page toggle, four questions:

1. Write order: the switch state is the DataStore flow, not a local copy. A tap launches
   Settings.setToggle (a guarded edit; unknown keys are refused) and the switch flips when
   the stored value comes back. Write first, UI after.
2. Process death: the value is in DataStore; the service re-reads the strict config flow at
   every start before filtering, and the page re-collects on open.
3. Effect: the service follows the config flow while it runs; every change bumps the
   payload version, so the next YouTube page load uses the new toggles. No restart, and
   nothing to disclose per toggle. An already-loaded page keeps the old script until it
   reloads, because injection happens at page load. A failed store read keeps the last
   good config instead of loosening the filter to defaults.
4. Defaults: the UI starts from Config() and a missing store key falls back to the same
   Config() default, so the first frame cannot disagree with the code.

| toggle | default |
|---|---|
| hideHome | on |
| hideSidebar | on |
| hideRecommended | on |
| hideChat | on |
| hidePlaylist | on |
| hideFundraiser | on |
| hideEndscreen | on |
| hideEndcards | on |
| hideShorts | on |
| hideComments | on |
| hideMixes | on |
| hideMerch | on |
| hideVideoInfo | on |
| hideHeader | on |
| hideNotifications | on |
| hideInapt | on |
| hideExplore | on |
| hideMoreFromYouTube | on |
| hideSubscriptions | on |
| hideInaptShelves | off |
| hideActionBar | off |
| hideChannelBar | off |
| hideDescription | off |
| hideCommentAvatars | off |
| redirectHomeToSubs | off |
| disableAutoplay | on |
| disableAnnotations | on |
| filterComments | off |
| showOnChannels | off |

One dependent pair: while redirectHomeToSubs is on, hideSubscriptions is disabled with the
reason shown (the redirect lands on Subscriptions); the stored value is untouched and comes
back when the redirect goes off. Topic enable switches and keyword lists ride the same
flow (Topics.compile folds them into the Config), so they follow every answer above.

Check rows (tools/settings-toggles-persist.js):

- GREEN T1: write first, UI follows: the switch state is the DataStore flow (collectAsState), and a tap only launches Settings.setToggle; the toggle flips when the stored value comes back, not optimistically
- GREEN T2: one set everywhere: the page groups, the labels, the store field list (`Config.TOGGLE_FIELDS`, 30 in this build), the valueOf/with mapping and the Config defaults all name the same fields, so no toggle can be shown but never stored, or stored but never shown. The Home page carries every toggle except the channel whitelist switch, which is switched on the Channels page and has its own label there (`tools/settings-toggles-persist.js`, `offHomePage`)
- GREEN T3: survives a process death: the write is a guarded DataStore edit (junk keys refused), and the service re-reads the strict config flow at every start (2 s budget) before filtering
- GREEN T4: no restart needed: the service follows the config flow and FilterConfig.update bumps the payload version on every change, so the next page load filters with the new toggles; an already-loaded YouTube page keeps the old script until it reloads (injection is per page load). A failed store read keeps the last good config, never a loosened default
- GREEN T5: defaults match at first open: the UI starts from Config(), and a missing key in the store falls back to the same Config() default (21 on, 8 off), so the first frame can never disagree with the code defaults
- GREEN T6: hideSubscriptions is disabled with a stated reason while redirectHomeToSubs is on (and the redirect row carries the note); the stored value is not changed, so turning the redirect off restores the user's choice
