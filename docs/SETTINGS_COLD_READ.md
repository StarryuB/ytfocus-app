# Settings read at service start: the 2 s window

`YtVpnService.onCreate` reads the saved settings with a 2 s limit (`withTimeoutOrNull(2_000L)`), on the main thread, before the proxy exists. If the store answers later, `FilterConfig.current` holds the built-in defaults until it does. Read from the source, not run on a phone. `SettingsColdReadWindowTest` models it with a shared data flow like the real DataStore.

## What the defaults are

`Config()`: 21 toggles on (the 19 hide toggles from Home to Subscriptions, plus `disableAutoplay` and `disableAnnotations`), 8 toggles off (`hideInaptShelves`, `hideActionBar`, `hideChannelBar`, `hideDescription`, `hideCommentAvatars`, `redirectHomeToSubs`, `filterComments`, `showOnChannels`), and no keywords, hidden channels, show-only keywords or show-only channels.

## What a page served in the window shows

| Setting the user saved | In the window | Direction |
| --- | --- | --- |
| A hide toggle turned off (for example comments) | Hidden anyway | Hides too much |
| A toggle turned on that is off by default (for example the action bar) | Shown | Hides too little |
| Keywords, hidden channels, topics, show-only lists | Not applied | Hides too little |
| The structural hides that are on by default (Shorts, mixes, playlists) | Applied: `needsJsonFilter` is true for the defaults | Correct |

The window is never a pass-through. The proxy does not serve before `onCreate` returns, so the window is at most the time the store takes after the 2 s limit, plus the rest of the start.

## After the value arrives

- The follower (`followConfig`, strict flow) collects the same store and calls `FilterConfig.update`. That sets `current` and moves `version`, so the injected payload is rebuilt for the next page (`VersionedCache`). The JSON filter and the response path read `FilterConfig.current` once per response, so the next response already uses the stored value.
- A page that was already served keeps the config embedded in it (`var CFG = __YTF_CONFIG__` in `injection.js`; no later fetch of the config was found). YouTube moves between pages without a reload, so such a page keeps the defaults until the next full load. This is the same as editing a setting while a tab is open.

## Limits

- Not run. The model uses a shorter limit than 2 s to stay fast; the constant is pinned by `OnCreateGuardTest`.
- A read error in the timed read (not a slow read) gives the defaults through `configFlow` (it emits an empty store). In a fresh process that is the same value `FilterConfig` already has. In a process that still holds a good value, a second service start with a failing first read would replace it until the follower collects again (250 ms, doubling to 30 s). DataStore serves later reads from memory, so this was not found reachable.
- Not changed. A change that held the first page until the store answers would trade a short wrong page for a delay at start; that is the owner's call.

Confidence: high on the defaults and on the apply path, medium on how long the real store takes after a cold start (not measured).
