# Settings storage: what happens when the file is damaged, full or old

What the app keeps: toggles, the keyword box and topics in a DataStore file (filesDir/datastore/ytfocus_prefs.preferences_pb), the language in SharedPreferences (ytfocus_lang), and a few small flags in other SharedPreferences (setup, watchdog, always-on).

How this was checked: `tools/settings-store-model.js` is a node port of the DataStore handling in Settings.kt (corruption handler, guarded edits, topic edits refused on unreadable text) over an in-memory disk. It was read from the Kotlin and was NOT run against it (Kotlin is not compiled or run). The protobuf file is a JSON text in the model. `tools/settings-store-model-test.js` runs every row and fails if the table below differs from the model output. The second table is read from the code only and is not pinned by the model.

Cloud backup and device transfer are switched off (allowBackup=false and data_extraction_rules.xml exclude every domain), so a reinstall or a new phone starts with defaults. That is by design.

## Modelled situations

<!-- table:begin -->
| Situation | Behaviour | What the user sees | Data lost? |
|---|---|---|---|
| Settings file damaged, no good copy (first start after install, or before this change) | defaults load; damaged bytes kept as prefs.corrupt-N (newest 3); topics gone, keywords gone | empty topics and keywords, toggles at their defaults, no message | YES, all of it |
| Settings file damaged, good copy from an earlier start exists | the good copy is loaded and written back; damaged bytes kept as prefs.corrupt-N; topics back, keywords back | the settings as of the last app start | only edits since the last start |
| Settings file and good copy both damaged | defaults load; the bad copy is not used and not overwritten by a damaged file | empty topics and keywords, no message | YES, all of it |
| Settings file empty (0 bytes) | valid empty store, no damaged copy is made; the good copy is not overwritten (checked) | defaults | no, the good copy stays |
| Disk full or read-only on an edit | the edit is dropped and logged, nothing thrown; file unchanged (checked); returns false | the old value on the next read, no message | the new edit only |
| Topics text unreadable inside a readable file | reads as no topics; add/edit/remove refused (add returns -1); raw text kept untouched | no topics, and new topics cannot be added, no message | no, but invisible and blocked |
| Damaged five times in a row | 3 damaged copies kept (newest 3) | defaults or the good copy | older damaged copies |
<!-- table:end -->

How the good copy works: when the store is opened and the file reads and is not empty, it is copied to ytfocus_prefs.bak (written to a temp file, then renamed). A damaged or empty file never replaces it. When the file is damaged, the damaged bytes are kept as ytfocus_prefs.corrupt-N, the good copy is loaded if it reads, and the store is written from it. Known limit: edits made after the last app start are not in the copy, so they are lost when the file is damaged in the same session. The app shows no message about a recovery or a reset; a notice needs a new user string.

## Read from the code, not run

| Situation | Behaviour | Data lost? |
|---|---|---|
| A toggle stored with another type (hand edit, other build) | read as the default for that toggle (`as? Boolean`); the next write replaces it | only that toggle |
| A new toggle key in a newer build | reads as its default until written | no |
| A toggle key that a later build no longer reads | stays in the file unused; setToggle refuses names outside the toggle list | no |
| A toggle key renamed | its value is lost (the file says key names are a stored format) | yes, which is why the rule is never to rename |
| Keywords over 2000 lines or 200 characters per line | cut when saved (KeywordText.clamp); KeywordText.overLimit exists so the UI can say so | the part over the limit |
| More than 100 valid topics in the stored text | only the first 100 are read, and the next topic edit writes only those | topics 101 and later |
| Stored topic entries that are not objects | skipped when read, gone after the next topic edit | the junk entries |
| Topic fields a newer build wrote | this build writes only the fields it knows, so they are gone after its next topic edit | yes, on a downgrade |
| Topic without an id (old install) | gets "L" plus its position when read; stored at the first write | no |
| SharedPreferences value of another type | SafePrefs returns the default and the next write replaces it | that flag only |
| Language value not "vi" or "en" | English; no value stored: English, whatever the device language is (changed 2026-12-10: it used to follow the device); wrong type: English | no |
| SharedPreferences XML damaged | platform behaviour, not code in this app and not checked here | not checked |
| Process killed during a DataStore write | DataStore writes a temp file and renames it; StoreKillChild and SettingsStoreHostileTest cover it, not run here | not checked |
