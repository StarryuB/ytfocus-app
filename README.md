# YTFocus

YTFocus is an Android app that filters youtube.com inside your browser. Videos whose title or channel matches a word you choose never appear, and the parts of YouTube you would rather not see stay hidden.

![YTFocus home screen, page element toggles, and topics](docs/screenshots/hero.png)

## How it works

- YTFocus runs a local VPN that takes the traffic of Chrome and Cromite only. Inside the app only youtube.com is decrypted and rewritten; every other site passes through untouched
- the filter rewrites the page before it is drawn: matching videos are removed and the sections you turned off are hidden
- the only thing the app downloads for itself is its filter list; other sites, other apps and the video streams pass through untouched
- a blocked video is hidden before it is shown, so it does not flash on screen first

## What it does

- **Block by keyword**: a video disappears when its title or channel name matches a line you wrote. Case is ignored. An accented keyword matches its own accents only (`má` does not match `ma`), and the two spellings of one word with the tone on either vowel still match (`hoà` = `hòa`); a keyword without accents matches every accent variant. `=word` matches the whole word and `^text` the start of a title.
- **Only these channels**: a channel whitelist. When it is on, a video stays only if its channel is on the list; everything else is hidden. It runs beside the other rules, never instead of them, so a keyword still hides a whitelisted channel. Names are compared ignoring case and runs of spaces, with the suffixes a channel carries on YouTube dropped (` - Topic`, `VEVO`), so `Blender`, `blender` and `Blender - Topic` are the same channel. A card whose channel cannot be read is left alone: a leak is better than hiding a channel you wanted.
- **Hide page elements**: one switch per part of YouTube, from Shorts and the home feed through comments, live chat, end screens, mixes and merch. A switch applies as you flip it.
- **Topics**: a list of keywords and channels with a mode. *Hide* removes matching videos; *Show only* keeps them and hides the rest. Presets for programming, study, games and drama, and you can add your own.
- **Status**: the home screen says what needs attention, such as a certificate the browser does not trust or a battery setting that will stop the filter, instead of leaving you to guess why a page looks wrong.
- **One site only**: youtube.com and its subdomains are decrypted and rewritten. Every other site in the same browser, banks included, is an encrypted tunnel.
- **Light and dark theme.**

## Install

1. Install the APK (Android 11 or newer) and open YTFocus.
2. Follow the setup wizard: notifications, certificate, filter, battery. YTFocus makes its own certificate on the phone and opens the Android screen where you install it. That is a one-time step per phone.
3. Turn the filter on and accept Android's VPN prompt.
4. Turn on the browsers you use in YTFocus, then open YouTube in one of them.

## Downloads

The APK is attached to the [latest release](https://github.com/StarryuB/ytfocus-app/releases).

## Limits

- Only the browsers you turn on in YTFocus are filtered: Chrome (stable, Beta, Dev, Canary), Cromite, Brave, Edge, Vivaldi, Samsung Internet, Opera and Firefox. The YouTube app is never filtered.
- Only youtube.com and its subdomains are filtered. Videos embedded in other sites are not.
- Android requires you to install the certificate yourself, once per phone.
- The filter follows YouTube's page structure. When YouTube changes it, some videos can stay visible until the app is updated, and the Status page says so when it happens.
- The certificate is valid for youtube.com only, and its key stays in the app's private storage.
- A work profile or a second Android user is not filtered: Android allows one VPN per profile.
- Most checks ran on an Android 14 emulator with Cromite. Some paths, including the manual certificate install and playback with a signed-in account, have not been checked on a physical phone.

More detail: [docs/KNOWN_LIMITS.md](docs/KNOWN_LIMITS.md), [docs/GUIDE.md](docs/GUIDE.md) and [TESTING.md](TESTING.md).

## Privacy

No account, no analytics, no ads and no crash reporting.

- **Settings, keywords and topics.** They stay in the app's private storage. Backup writes them to a JSON file in Downloads, and an import first writes the settings it is about to replace there too, so a restore can be undone. Nothing is uploaded.
- **Filter list.** The app checks GitHub every time you open it, and otherwise at most once a day (once an hour after a failed try). That request carries no keywords, settings or app ids; GitHub and jsDelivr still see your IP address and the headers Android adds.
- **DNS.** While the filter is on, the app sets the VPN's DNS server to 8.8.8.8 and forwards the browser's lookups to Google DNS (8.8.8.8), then Cloudflare (1.1.1.1), then the DNS servers of your network, in plain unencrypted DNS. Those servers see every domain the browser looks up, not only youtube.com: all of your browsing. The app also blocks well-known DNS-over-HTTPS host names and addresses, so the browser cannot keep its lookups private from the filter by switching to Secure DNS.
- **youtube.com.** The filter sees the page it rewrites, including your YouTube cookies if you are signed in; it does not store them or send them anywhere.
- **Certificate.** Installing it writes the certificate, not its key, to Downloads.

## Build from source

Needs JDK 17 or newer, the Android SDK with platform 36, and Gradle 8.14.3. The repository has no wrapper, so install Gradle yourself.

```
gradle assembleDebug
gradle testDebugUnitTest
```

A release build has to be signed with your own key.

## License

MIT. Third-party notices are in `app/src/main/assets/licenses/`.
