# Outbound network paths

Every connection the app makes for itself, outside the proxy that carries the user's own traffic. Read from the source, not run on a device. There is no opencode or ACP connection in this app, and there is no app update check: the filter list is the only thing the app downloads.

## Calls

| Call | Where | Timeouts and limits | Failure behaviour |
| --- | --- | --- | --- |
| Filter list `filters.json` from the main mirror, then the jsDelivr mirror | `HttpFilterFetcher.get`, `FilterUpdater.update` | connect 10 s, read 10 s, 30 s total deadline per fetch (a daemon timer closes the connection, so a slow drip or a stuck header read ends), body at most `FilterList.MAX_BYTES` (1 MB), strict UTF-8 | A non-200 status, a short or long body, a bad encoding or any exception is a failure and the next mirror is tried |
| Signature `.sig` of the same URL | `HttpFilterFetcher.get` (inside the same deadline) | at most 4096 bytes, same limits | A missing or invalid signature is a rejection: the body is not parsed, saved or applied, and the next mirror is tried |
| Latest commit of the filter repository (GitHub API), then the pinned jsDelivr URL | `FilterSources.pinnedUrls`, only when a mirror could not say what main holds: it failed, was cut off, answered something that is not a list, or was rejected. Not when the mirrors answered a valid list (even an older one: that IS main), and never after a 304 | same as above | No commit id found: no fallback, the attempt ends as offline or rejected |

The tun, the DNS relay and the origin connections are the user's own traffic, made from protected sockets. They are not part of this list.

## Retry and gates

- No retry inside one attempt except the next mirror and the pinned fallback.
- A normal attempt runs at most once per 24 hours (`FilterUpdater.INTERVAL_MS`). After an offline or rejected attempt the next one waits `FilterUpdater.OFFLINE_RETRY_MS` (1 hour). The process also keeps its own 1 hour floor (`lastAttemptMs`) in case the stamp file cannot be written.
- A forced refresh (the Home button, opening the app) skips the gates. One refresh runs at a time (`inFlight`).
- A refresh that started before "Reset filter list" does not bring its download back (`ResetGuard`).

## Results

| Result | Outcome | Next attempt |
| --- | --- | --- |
| 200, valid signature, parses, version above the floor | `UPDATED`, saved as the current pair, the previous pair kept | 24 h |
| 304 with a stored ETag | `UNCHANGED` | 24 h |
| 304 without an ETag | failure (a protocol error) | next mirror |
| 200 with a list at exactly our version | `UNCHANGED`; the next mirror and then the pinned copy are still asked (a mirror can be stale) | 24 h |
| 200 with a signed list older than ours (the publisher is behind) | `STALE`; nothing saved, and the refresh does not stamp `lastSuccess`, so the 14 day row counts from the last list that actually arrived | 24 h |
| 4xx, 5xx, timeout, offline, DNS failure, cut body | failure on every mirror: `OFFLINE` | 1 h |
| Corrupt JSON, bad signature, hostile content | `REJECTED`, nothing saved | 1 h |
| 200 whose body is not JSON at all (a captive portal page, a proxy error line, an empty body, a cut transfer, over the cap) | not a list at all: the signature is not consulted and this is not a rejection, the mirror counts as failed -> `OFFLINE`, so no filter-list row accuses the list of a network fault | 1 h |
| 200 whose body is JSON but not an object (`null`, `[]`, `42`, `"x"`, `true`) | `REJECTED`: something answered with JSON and a filter list is always an object, so the body is a list attempt that is wrong | 1 h |
| The fetcher throws something that is not an exception (heap error, a bug), or the fallback resolver throws | `OFFLINE` (see below) | 1 h |

Offline, the bundled list or the last good cached pair keeps working. Home shows a failed refresh from the last outcome.

## Fixed

A throwable that is not an `Exception` (heap exhausted while reading a body) or an exception from a fetcher or from the fallback resolver left `FilterUpdater.update` and ended the refresh thread without a catch. An uncaught throwable on any thread ends the app process, and the VPN service is in that process, so the filter would drop until the watchdog restarted it. Now `FilterUpdater.update` counts it as an offline attempt (with the 1 hour wait), and the refresh thread catches anything that still escapes.

## Gaps

Not changed, low value: there is no per-attempt backoff beyond the 1 hour wait, and the 30 second deadline is per fetch, so one attempt that fails slowly on every URL can take about two and a half minutes on a background thread (two mirrors, the GitHub API and the pinned copy).
