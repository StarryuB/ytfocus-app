# Untouched topic drop, both languages

Add opens the editor on a fresh topic named by the current language's default ("New topic"
under EN, "Chủ đề mới" under VI); leaving without touching anything drops it, so Add + Back
leaves no empty rows. The name is baked at creation, so before this fix the drop compared
against only the current language's default: an untouched topic created under EN survived
Add + Back once the app ran in VI, and vice versa.

Fix: the drop accepts both languages' defaults (removeIfEmpty takes the current default and
the other language's default; the editor reads the other one through a configuration
context for the opposite locale). No new strings, no storage change, no design change: a
typed name, any keyword or channel, and presets still never count as untouched.

Check rows (tools/settings-untouched-drop-bilingual.js):

- GREEN U1: the untouched test accepts either language's default name: blank, or the current default, or the other language's default (t.name == defaultName || t.name == altDefault)
- GREEN U2: Settings carries both defaults through the store and the facade (altDefault defaults to defaultName, so single-language callers keep their meaning)
- GREEN U3: the topic editor builds the other language's default through a configuration context for the opposite locale and passes both defaults to the drop
- GREEN U4: model of the pinned condition: an untouched default-named topic is dropped after a language switch in both directions, and a typed name, a keyword or a preset is always kept
