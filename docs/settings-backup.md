# Settings backup and restore

Every setting the app keeps travels in one JSON file: every block toggle in `Config.TOGGLE_FIELDS` (30 in this build), the keyword box, the
topics, the language and the filter switch. The Language page has three rows for it: save the settings
to a file, load a file back, reset everything to defaults.

- **Save** writes `Downloads/YTFocus-settings-<yyyyMMdd-HHmm>.json`. The newest 6 of the app's files
  stay in Downloads; older ones are dropped on every save.
- **Load** reads the picked file, migrates it if an older build wrote it, and replaces every stored
  setting in one write. Before it writes, the settings being replaced go to
  `Downloads/YTFocus-settings-before-import-<yyyyMMdd-HHmm>.json`, so an import can be undone by
  loading that file: no second feature is needed to get the old settings back.
- **Reset** puts every toggle back at its default and empties the keyword box and the topics. It keeps
  the filter switch as it was (resetting the settings must not stop the filter behind the user's back)
  and resets the language to English. It asks for a second tap before it does anything.

## The document

Schema 3, the shape this build writes:

```json
{
  "app": "ytfocus",
  "kind": "settings",
  "schema": 3,
  "exportedAt": "2026-12-15T02:10:00Z",
  "appVersion": "1.48",
  "settings": {
    "toggles": { "hideHome": true, "hideSidebar": true, "hideShorts": false },
    "keywords": "skibidi\n=roblox\n^review",
    "topics": [
      { "name": "Games", "show": false, "enabled": true, "keywords": ["minecraft"],
        "channels": ["TED"], "preset": "games", "id": "t1" }
    ],
    "language": "vi",
    "wantOn": true
  }
}
```

- `toggles` carries every name in `Config.TOGGLE_FIELDS` (30 in this build). A name the file does not carry takes its
  default; a name this build does not know is ignored, so a field added by a later build costs nothing.
- `keywords` is the keyword box text as typed (one keyword per line, with the `=`, `!` and `^` forms).
  It is cut to what the box stores (2000 lines inside 256 KB) on the way in.
- `topics` is the app's own topic list (`Topics.toJson`). Topics beyond the 100-topic cap are dropped
  and the drop is reported.
- `language` is `en` or `vi`; `wantOn` is the filter switch the app brings back when it opens. A file
  that does not say one of them (schema 1 and 2) leaves the install's own choice alone.

## Migration table

A file is migrated one version at a time, in order, before anything is read from it. A file from a
newer build than this one is refused whole: its fields may mean something this build does not know, and
a half-read restore looks like a successful one that lost settings.

| From | To | What changed | The step does | Test |
| --- | --- | --- | --- | --- |
| 1 | 2 | Topics were added. A schema-1 file has no `topics` key. | Adds an empty `topics` list, so every later step and the reader see the same fields. Nothing else moves. | `SettingsBackupMigrationTest.schema1FileGivesTogglesKeywordsAndNothingElse`, `v1to2AddsAnEmptyTopicListAndKeepsEverythingElse` |
| 2 | 3 | The fields moved under `settings`, and the document now names its app and kind. Topics gained `id` and `enabled`; `language` and `wantOn` are new. | Wraps `toggles`, `keywords` and `topics` under `settings` and adds `app`/`kind`. Language and the switch stay absent, so an old file never switches a user's language or starts the filter. A topic without `enabled` reads as on; a topic without an `id` gets a stable one from its position. | `SettingsBackupMigrationTest.schema2TopicsAreReadWithTheirDefaultsAndIds`, `v2to3WrapsTheFieldsAndNamesTheDocument`, `aSchema2FileWithoutTopicsReadsAsNoTopics` |

A new schema version is a shape an installed build writes, so the table only grows: bump
`SettingsBackup.SCHEMA`, add a `migrate` case, and add its row here with the test that walks it.

## What is refused, and what a refusal does

Nothing is written when a file is refused: the install stays exactly as it was.

| Refusal | When | Line on the screen |
| --- | --- | --- |
| `NotJson` | Not JSON at all (a truncated or hand-broken file). | that file is not a backup |
| `NotYtfocus` | JSON, but not this app's: another `app` or `kind`, or a `schema` number with none of the app's fields. | that file is not a backup |
| `NoSchema` | No `schema` number, or one below 1. | that file is not a backup |
| `FutureSchema` | `schema` above this build's. | that backup is from a newer version |
| `Damaged` | A known field has the wrong type (a toggle that is not true/false, topics that cannot be read, an unknown language), an empty file, a file that cannot be read at all, or a schema-3 file that carries fewer than 15 toggles. | that backup is damaged |
| `TooLarge` | Over 8 MB, refused before it is parsed. | that file is too large |
| `WriteFailed` | The store or Downloads refused the write. | could not save the file |

The size cap is ten times the largest settings a person can build (2000 keyword lines plus 100 topics
come to about 1 MB), so no file this app writes is refused by its own import.

### A file that lost some of its toggles

This build's own export always writes every toggle in `Config.TOGGLE_FIELDS`, so a schema-3 file with fewer is hand-cut or
damaged. Two outcomes, and neither is silent:

| Toggles in the file | What happens | Line on the screen |
| --- | --- | --- |
| 15 or more, fewer than all | It imports. The toggles it does not carry take their defaults. | "Settings loaded. N settings were not in the file, so they are back at their defaults." |
| under 15 | Refused whole, as `Damaged` with the detail `incomplete: only N of M toggles`, M being `Config.TOGGLE_FIELDS.size`. Nothing is written. | that backup is damaged |

A restore replaces the settings, it does not merge them, so a hand-trimmed file used to reset the
missing toggles quietly. The count on the screen is what closes that hole
(`SettingsBackupMigrationTest.aSchema3FileMissingThreeTogglesImportsAndNamesThem`,
`...MissingMoreThanHalfIsRefusedWhole`). A schema-1 or schema-2 file is a real file from an older
build and is migrated, not held to this rule.

Topics the app's own cap drops are reported on the same line ("Only 100 of 150 topics fit the app
limit"), not only in the code: `BackupOutcome.Imported.topicsCutFrom` carries the count.

## A damaged stored file

Separate from a damaged backup file: the app's own preferences file can be torn by a crash or a full
disk. It is already handled before any of this: the damaged bytes are kept as
`ytfocus_prefs.corrupt-<ms>` (newest 3), the file is replaced from the good copy `ytfocus_prefs.bak`
when there is one, and the app starts from defaults otherwise. A restore after that repairs the
settings from the backup file, and `SettingsBackupApplyTest.aRestoreOverADamagedFileLeavesTheBackupsSettings`
walks that path.

## Limits

| Thing | Limit | Where |
| --- | --- | --- |
| File size | 8 MB, checked before the parse | `SettingsBackup.MAX_BYTES` |
| Keyword lines | 2000 lines inside 256 KB | `KeywordText` |
| Topics | 100 | `Topics.MAX_TOPICS` |
| Files kept in Downloads | 6 (newest) | `SettingsBackupIo.KEEP` |

## Cost

One tap each, measured on the JVM (`SettingsBackupPerfTest`, the largest settings a user can build:
2000 keyword lines and 100 topics of 200 keywords):

| Step | Budget | Measured |
| --- | --- | --- |
| Export | 1500 ms | see the test's printed line in the CI log |
| Read (parse and migrate) | 1500 ms | see the test's printed line in the CI log |
| Apply (one store write) | 3000 ms | see the test's printed line in the CI log |
