# Language switch audit

What an EN to VI switch (and back) does while the app runs. The pick writes the choice
and recreates the activity; the activity and the service both wrap their base context
through L10n, so every screen string re-reads in the new language on the next frame.
Nothing composes strings before the recreate, and no text is cached: error state travels
as R.string ids (lastError is an Int, never a string).

| what | follows the switch? |
|---|---|
| every screen string | yes, at once, via recreate |
| error lines (lastError, serviceError) | yes: stored as string ids, resolved at display |
| running notification | yes: the pick sends ACTION_REFRESH_NOTIF and the notification is rebuilt through a fresh L10n.wrap |
| already-posted alert notifications | no: they keep their language until posted again (cosmetic) |
| notification channel names | no: Android fixes a channel name at creation (cosmetic, system settings only) |
| Presets section names | yes: rendered from stringResource at display; Add/Added keys on the preset id |
| topic names (typed, default or preset-added) | no: baked at creation, the name is the user’s data |

## Topic names are baked at creation

Add stores Topic(newName) in the language of the moment ("New topic" under EN, "Chủ đề mới"
under VI). displayName shows the stored name whenever it is not blank, so an EN-created
topic still reads "New topic" after the switch to VI, and a VI-created one still reads
"Chủ đề mới" in EN. Assessment: this reads as correct, not a bug. Once a topic exists its
name is user data the user may already recognize; silently renaming it on a language switch
would be worse. If the placeholder should follow the language instead, the change is to
store an empty name and let displayName fill the current default; that also changes the
editor (the box starts blank with a placeholder) and the untouched-drop, so it is listed
for the user, not done.

## The one gap this audit found is fixed

The untouched drop on leaving the editor compared the name against only the current
language’s default, so an untouched topic created under EN survived Add + Back once the
app ran in VI (and vice versa). It now accepts both languages’ defaults; see
docs/UNTOUCHED_DROP_BILINGUAL.md.

Check rows (tools/settings-language-switch.js):

- GREEN L1: a language pick writes the choice and recreates the activity; both the activity and the service wrap their base context through L10n, so every stringResource re-reads in the new language on the next frame. No string is composed before the recreate
- GREEN L2: no string is cached as text: the service keeps lastError as an R.string id (never a string), so Home and the wizard resolve it in the current language after a switch
- GREEN L3: the running notification follows the switch: the pick handler sends ACTION_REFRESH_NOTIF, and every notification is built through a fresh L10n.wrap(this), never the frozen attachBaseContext one
- ok L4: two things keep the old language, both cosmetic: an already-posted alert (filter stopped, consent) until it is posted again, and notification channel names, which Android fixes at channel creation. Neither is read inside the app
- GREEN L5: the default name is baked at creation: Add stores Topic(newName) in the language of the moment, and displayName shows the stored name whenever it is not blank. Created under EN, a topic shows "New topic" in VI; created under VI it shows "Chủ đề mới" in EN. The name is the user’s data, not re-localized
- GREEN L6: the untouched default-named topic drop accepts either language’s default, so an untouched topic created under EN is still dropped on leave after the app runs in VI, and vice versa
- GREEN L7: the Presets section renders its names from stringResource at display time, so it follows the switch both ways, and the Add/Added state keys on the stored preset id, not the name. A topic added from a preset keeps the name it was added with, same rule as L5
- GREEN L8: a stored language the app does not ship reads as the fallback: Languages.byTag returns the first shipped entry for anything unknown (null included), L10n.current uses it, a missing choice and a damaged prefs file both land on the same default, and current() cannot throw out of attachBaseContext
