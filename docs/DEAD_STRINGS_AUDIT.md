# Dead strings audit

Which string ids are unreferenced, single-language or duplicate-text. Nothing here is
deleted or merged: removing a string is the user’s decision. The check in
tools/dead-strings-audit.js fails the moment any NEW id joins one of these sets.

Counts: each language holds 181 strings and 9 plurals (190 entries), the
same ids on both sides. No dynamic string lookup exists in the app (no getIdentifier), so
a grep over R.string/R.plurals, @string/ and quoted pins is the whole reference set.

## Unreferenced (dead) ids

None.

## Referenced only outside app Kotlin

`app_name`.

## Present in only one language

Missing in EN: none. Missing in VI: none.

## Duplicate text

| language | ids | shared text |
|---|---|---|
| EN | cert_title = setup_cert | Certificate |
| EN | topic_on = always_on_on | On |
| EN | topic_off = always_on_off | Off |
| EN | vpn_try_again = retry_action | Try again |
| VI | start_filter = setup_t3 | Bật bộ lọc |
| VI | cert_title = setup_cert | Chứng chỉ |
| VI | cert_install = setup_t2 | Cài chứng chỉ |
| VI | setup_start = topic_on | Bật |
| VI | topics_title = topic_edit_title | Chủ đề |
| VI | vpn_try_again = retry_action | Thử lại |

## Check rows

- GREEN D1: every string id in values/strings.xml is referenced from Kotlin, a doc or a tool pin; there is no dead string
- ok D2: 1 id(s) live only outside app Kotlin (manifest or a doc/tool pin), all recorded: app_name
- GREEN D3: EN and VI hold the same 160 string ids plus the same plurals; no id exists in only one language
- GREEN D4: EN: 4 duplicate-text group(s), all recorded: cert_title = setup_cert; always_on_on = topic_on; always_on_off = topic_off; retry_action = vpn_try_again. Kept, not merged (a merge is the user’s call)
- GREEN D5: VI: 6 duplicate-text group(s), all recorded: setup_t3 = start_filter; cert_title = setup_cert; cert_install = setup_t2; setup_start = topic_on; topic_edit_title = topics_title; retry_action = vpn_try_again. Kept, not merged (a merge is the user’s call)
