# Strings audit against the spec (proposals only)

Source: app/src/main/res/values/strings.xml and values-vi/strings.xml, checked with `python3 tools/strings-audit.py`; spec terms from docs/GLOSSARY.vi.md and docs/GUIDE.md. No string is changed here.

## Checked, no deviation

| check | result |
|---|---|
| every EN key has a VI key and the reverse | 190 and 190, none missing |
| format specifiers (%s, %d, %1$d) match per key | match; the only count differences are plurals, where VI has one form (`other`) and EN has two |
| left-over placeholders (TODO, lorem, FIXME, XXX, TBD, ???) | none |
| leading or trailing space, double space, three dots | none |
| same text in EN and VI | app_name, language_en, language_vi, topic_counts only (names and a format) |

## Deviations (proposals, not applied)

| # | where | now | issue | proposal |
|---|---|---|---|---|
| 1 | EN reset_filters, filters_reset_done, filters_updated | "Reset filters", "Filters reset", "Filters updated" | One thing has two names in EN. The page is "Filter list" (filters_title) and "filter" means the service ("Turn filter on", "Filter is on"). VI is consistent and matches the glossary (danh sách lọc). | "Reset filter list", "Filter list reset", "Filter list updated". README and docs/GUIDE.vi.md mention "Reset filters" and would change with it. |
| 2 | EN setup_b3 against VI setup_b3 | EN "Android asks once. Tap OK." VI "Android hỏi một lần về VPN trên máy. Chạm OK." | The two languages say different things: only VI says the prompt is about a VPN. | EN "Android asks once about a VPN on this device. Tap OK." |
| 3 | VI always_on_off against topic_off | "Đang tắt" and "Tắt" | EN uses "Off" for both. VI has two forms for the same state label. | "Tắt" for both, or "Đang tắt" for both. Needs a pick. |
| 4 | EN and VI stop_vpn against stop_filter | "Stop" and "Turn filter off" (Dừng, Tắt bộ lọc) | Two names for ending the filter. "Stop" is the name of the notification action and README uses it for that. Same in both languages, so not a mismatch. | None. Listed so the choice is on record. |
| 5 | vpn_try_again and retry_action | both "Try again" / "Thử lại" | Two keys with the same text in both languages. No visible issue. | Merge the keys only if a string change is already open. |

Not found: a concept called two names in EN or VI other than row 1, 3 and 4; a string that does not appear in both languages.
