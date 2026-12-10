# YTFocus status (2026-12-07)

- main: c620515 (v1.27 vc37: selector-evidence 74af2fc filters v7 + channel-card 2b24cef filters v9 + plurals ff57b52 + continuation a6cb163 + test fixes caa9f13/0e8f786 + run-full-tests.sh). Suite: JVM 475/0/0; fixture 15, signed-in 31, fi 28, kwadv 15, kw-boundary 25, vi-kw 82, kw-script 11, shorts-skip, shorts-overlay 4, rich-item 8, perf-scan, real-cards, data-evidence, comments-panel, channel-card-show, hero-card, fill, channel. FULLDONE.
- Current RC: 1.48 vc58 on the premerge lanes. A rig z15 build (1.39 vc49) ran on an Android 14 container: T12c PASS, ON matrix 5/7 PASS; still open: P=60/P=290, physical device, Chrome, Samsung. JVM laps up to 24 on z16..z20 (32-40 red per lap; lap 24 on z20 53e443c1 pending). Details: docs/RC_STATUS.md. Last fully recorded suite: 1.27 (JVM 475/0/0, see above).
- Latest APK: 1.27 vc37 (main c620515), rig-a /data/ytfocus/ytf-127.apk, rig /tmp/ytf-127.apk (full sha256 is with the APK on rig-a; the truncated hashes previously listed here were removed). Prev: 1.26 vc36. Prev: 1.25 vc35. Prev: 1.24 vc34.
- Warning: between 03:16 and 03:25 on 2026-12-07 another job overwrote the rig prefs (topics: Games deleted, Programming changed); see the 03:27 entry below.
- Merged since 1.21: watch-review cf1ee8d, screen-audit b69f9cb, signed-in r2 b4d0dc7 (channel context from browseId; filters.json v5), l10n-service d304b7f (VI foreground notification refresh), docs-unify 6093fe7 (23 toggles, BUGS_FIXED #29, TESTING.md header).
- Not in an APK yet: everything above (the latest built APK is 1.27).
- Known unverified list: see TESTING.md.

## 2026-12-07 05:50 +07 - 1.27 len main, dang cai rig
- Merge 4 lane: selector-evidence 74af2fc (filters v7), channel-card f1ce781+2b24cef (v8+v9), plurals ff57b52 (+fix test caa9f13, 0e8f786), continuation a6cb163. Suite xanh JVM 475/0/0 + jsdom 19/19. plurals red-first xac minh (3 test fail tren main 5a9bed4).
- Gradle caches rig-a bi xoa ~05:21 (modules-2 + app/build mat, thu pham chua ro - nghi lane agent don disk qua tay) -> re-seed online xong. Canh bao: khong xoa the Gradle cache.
- Rig: chain127 (install -r 1.27 -> restore_baseline -> rig_state_check -> kw6) + chain127b (EN Topics plural + shorts-skip CDP, cho version>=1.27) dang xep trong hang lock. q18 poll se ban job18 cho Hex-parity khi 1.27 len.

## 2026-12-07 03:27 +07 - rig khoi lai + KWCHECK xanh
- rigfix126: Home render OK, lang VI, tun0 UP, keywords french/asmr/prank/cooking + frenchgame MISS, 1.26, CA OK.
- kw6 (show.py qua CDP): kotlin-search 13/13 visible; french-toast-search visible=0 hiddenCls=1; home 0 cards (show-only Programming); ytfJs=true. KWCHECK = PASS.
- Prefs drift: (a) 680b13->34b6a40e chi la app re-serialize protobuf, noi dung logic giong fixture (decode tung field). (b) 03:16-03:25 co nguoi viet lai topics: Games BI XOA, Programming -> preset code day du (Lap trinh, 40 kw). Job chay trong khung do: ui6.sh (lane-shorts).
- pixel126 loi syntax (script toi) -> da sua, requeue. Hang: cont/rigjob (dang chay) -> measjob -> c17inner -> ui7 -> pixel126 -> cc-job -> e2e16 -> ttfb_inner3 -> job15.

## 2026-12-07 04:16 +07 - baseline restored, pixel126 half-done
- restore_baseline: prefs ve dung baseline theo DECODE (keywords 4, Games show=0, Programming show=1, lang=vi, hide flags dung). Byte-sha KHONG dung duoc lam chuan (app tu serialize lai); chuan moi = /data/tmp/rig-baseline.decoded + prefs_decode.py (da normalize default 0).
- pixel126: helper text da mat tren trang Keyword VI (anh xac nhan). Placeholder chua ket luan: clear_field de sot chu (cursor giua field) -> pixel127 (MOVE_END + DEL + verify rong) da xep hang.
- Merge selector-audit 4b7ecb2 + changelog 687920a, suite xanh (JVM 472/0/0 + jsdom full), khong bump version.
- Hang rig gap: flock khong FIFO (job bi bo qua) + cc-job.sh tu deadlock (flock long flock). Luat moi: script tu flock thi launch truc tiep, khong boc flock ngoai.

## 2026-12-07 04:57 +07 - placeholder 1.26 VERIFIED
- pixel128: placeholder 3 dong VI (skibidi / =game / ^danh gia) hien dung o field rong, font 1.0 + 2.0, khong clipping. Cach: prefs_edit.py xoa key keywords khoi prefs (khong qua IME). Keyword UI 1.26 du acceptance: helper cu mat + placeholder moi dung.
- Thu pham lam nhiem prefs: lane-shorts ui3/ui4/ui5 (kw add go 'input text game' noi tiep, khong clear) -> 'frenchgamegamegame'; ui6 blind fixed-coord taps -> topics drift. Da bao parent.
- diag.mjs (consent lane) treo 25 phut (ep_poll, 0.14s CPU) -> da kill; script can timeout.
