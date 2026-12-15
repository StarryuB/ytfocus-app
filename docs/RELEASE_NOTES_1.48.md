# YTFocus 1.48 release notes (DRAFT)

Changes between the previous build and this one. versionCode 58, versionName 1.48.

## Changes
- The interface starts in English on every device; Vietnamese is still a choice in Settings and is kept. (`L10nDefaultEnChoiceTest`: a vi-rVN device with nothing chosen gets "en", after choosing vi it gets "vi" and keeps it.)
- Settings has a Topics row that opens the Topics screen; the Home card stays. (`A11ySweep13Test`, `keyboard-nav-more-test.js`: the row is a fifth Entry in the Tab order.)
- Setup is three screens instead of four: notifications and the battery exemption share screen 1, then the certificate, then the VPN. The wizard closes itself once the filter runs. (`SetupFlowTest`, `SetupSkipCertTest`, `WizardFlowOracleTest`, `RecreateRestoreTest`.)
- Hide Home Feed works on mobile again: `ytm-browse` no longer carries `page-subtype`, so the three rules that keyed on it matched 0 elements and were removed; the page-type rules (`html.ytf-hide-home[data-ytf-page="home"]`) match the real element and hide the grid. (`css-sync-test.js`, `header-search-test.js`, fixture `tests/dom-regression/fixtures/home.html.gz`.)
- The "Results hidden" page names the filter that actually hid the results: keyword, topic, or both, in English and Vietnamese. (tested then by a dedicated node check, removed in 1.53 together with the page itself: three states x two languages, plus the Kotlin side that records the cause.)
- The filter comes back on its own when the app is opened after the process was killed: the last choice is remembered and the service is started again, so no tap is needed. Force-stop is still the one case Android does not let an app undo. (`AutoStartTest`, `FgsPathsPinTest`.)

## Not verified on a real phone
- The auto-start after a kill, the English default on a Vietnamese device, and the new "Results hidden" wording are checked by JVM and node tests on this tree only.

## Build
- RC19 was built from d054f157. Main later moved to 60b6cdf7, which only adds the publish gate in `tools/` and `docs/`; no app code changed between the two, so the RC19 APK still matches main's app code.
