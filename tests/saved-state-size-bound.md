# Saved-state size ceiling (arithmetic, no device run)

Facts from code (TopicsUi.kt, HomeScreen.kt, KeywordText.kt):
- Topic editor saves 3 boxes: name, keywords, channels. Each box = 2 copies: the String state (kw/ch/name) and the TextFieldValue.Saver text (tfv).
- Keywords page saves 3 copies of one box: keywords, kwCommitted, tfv.
- Only one screen is composed at a time (MainActivity `screen`), so the worst case is one screen, not the sum.
- The boxes have NO input cap. KeywordText caps (2000 lines x 200 code points) apply only when the text is WRITTEN to DataStore, not to the draft.
- A Bundle String is written as UTF-16 in the Parcel: 2 bytes per char. Binder transaction buffer: about 1 MB per process, shared by all in-flight transactions.

Ceiling:
- After the cap: 2000 lines x (200 code points x up to 2 chars + 1 newline) = 802,000 chars = 1.6 MB for ONE copy.
- Typical big paste: 2000 lines x 20 chars = 40,000 chars = 80 KB per copy. Topic editor: keywords 2 copies + channels 2 copies = 320 KB if both are that big (keywords alone 160 KB).
- Keywords page, 3 copies of 40,000 chars = 240 KB.
- Without any cap the ceiling is the paste size itself (a clipboard holds MBs).
So the theoretical ceiling is well over 200 KB, and over 1 MB for one worst-case box. RISK EXISTS.

Failure: the Activity's saved state is sent to the system at onStop. On Android 7+ (targetSdk 24+) an oversize Bundle throws TransactionTooLargeException from the stop path and crashes the app; on older targets it only logged (from knowledge of the platform, not verified on the rig).

Proposal N: 20,000 chars per saved copy (40 KB). Worst screen: Keywords page 3 x 40 KB = 120 KB; topic editor 4 x 40 KB + name (cap 200) = about 160 KB; both under 200 KB. A longer draft is not put in the Bundle; ON_STOP and leave already flush the text to DataStore, so only a process death inside the 300 ms debounce with a draft over 20k chars loses text.
Alternative: drop the duplicate String copies and derive them from tfv (halves it) in addition to the bound.
