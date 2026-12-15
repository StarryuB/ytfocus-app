# strings-xml-audit

Base: z20 (53e443c1eff268281dde1a11434ef99a5c7f0ab8). Pin: `tools/strings-xml-audit-test.js` (19 PASS, 5 mutation). Reads files only, does not run the app. No definite defect, so there was no RED-first.

Scope: `values/strings.xml` (195 items) and `values-vi/strings.xml` (191 items), covering string, plurals and string-array. There are only 2 strings files (no other language).

| Check | Result |
|---|---|
| Duplicate keys | none |
| Missing translation | none. 4 items exist in EN only: the "one" form of 4 plurals (home_cert_expiring, attn_cert_expiring, status_n_more, status_ech); the Vietnamese file has only "other", and VI has "other" for all 4 of those plurals |
| Keys only in VI | none |
| Unused | none (every name is referenced from code or XML) |
| %s/%d agree between EN and VI | every shared key agrees (same placeholder set, including the %1$d form) |
| Mixed placeholder types, or two plain placeholders | none |
| Odd characters (control, NBSP, zero-width, replacement, double space, leading or trailing space, unescaped apostrophe, bare &) | none |
| Not ASCII in EN | only language_vi and topic_syntax_hint (Vietnamese on purpose) |
| Curly quotes “ ” | none in EN; 10 VI strings use them (the same house style as docs/GUIDE.md), not a defect |
| VI identical to EN | only app_name and language_en (intended) |
| EN values that repeat | cert_title and setup_cert ("Certificate"), vpn_try_again and retry_action ("Try again"), and the two forms of status_n_more: the same words, not a defect (each use site was not examined) |

Not checked: meaning and translation quality (structure only), what it looks like on a device, string length on a small screen outside the notification area (another lane covers it), the strings quoted in documents versus strings.xml beyond NOTIFICATIONS.md (a separate lane covers that).
