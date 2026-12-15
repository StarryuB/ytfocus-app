# Boot, Always-on VPN and credential storage

What runs before the first unlock, what it reads, and the worst result of each step. Read from the manifest, the source and the Android documentation, not run on a device. Companion to BOOT_UPDATE_PATHS.md, which covers the start rules per Android version.

## Why nothing runs before the unlock

The app has no component marked `directBootAware`, no `LOCKED_BOOT_COMPLETED` receiver, and no call to `createDeviceProtectedStorageContext`. The system does not start components of such an app while the user is locked. Every storage the app uses is the default one, credential encrypted: it opens at the first unlock. `BOOT_COMPLETED` is delivered after that, so the receiver always finds its storage readable.

## Storage the app reads

| Name | Kind | Holds | First reader after boot |
| --- | --- | --- | --- |
| `ytf_watchdog` | SharedPreferences | armed flag, down count, alert flags | `BootReceiver`, then `Watchdog.isArmed` |
| `always_on` | SharedPreferences | Always-on and lockdown flags, with their time | `AlwaysOn.status` from the watchdog tick and Home |
| `ytf_setup` | SharedPreferences | setup state and the CA fingerprint | the service start, through `Certs` |
| `ytfocus_lang` | SharedPreferences | language | the first screen |
| `ytfocus_browsers` | SharedPreferences | the browser picker's choice (package names, one per line); absent = every installed browser | `YtVpnService`, before the tun is built; the Browsers page |
| `filesDir/ca` | files | the CA key and certificate | `ensureProxy` in the service start |
| `filesDir/filters` | files | the filter list store | the filter reader after the proxy is up |
| `filesDir/datastore/ytfocus_prefs.preferences_pb` | DataStore | settings | the proxy and Home |

## Steps

| Step | Storage touched | Worst result |
| --- | --- | --- |
| Power on, user locked | none: no component of the app runs | The filter is off. With Always-on and "Block connections without VPN", the system blocks the network for the same time, because it cannot bind the service while the user is locked. Android documentation and library knowledge, not tested. A change would need `directBootAware` and device protected copies of the armed flag, the CA and the filter store: not made |
| First unlock, Always-on is on | none yet | The system binds the service with the action `android.net.VpnService`. It counts as a system start |
| `BOOT_COMPLETED` arrives | `ytf_watchdog` read | Not armed: nothing. Armed: a start with the boot extra, or the 20 s alarm if the start is refused |
| Both starts reach the service | `always_on` written at the top of every `onStartCommand` | The first one that gets to the Main thread opens the run; the second finds the tunnel up and returns without opening. The Always-on flags are recorded by both, before the check |
| Service start | `ytf_setup`, `filesDir/ca` | The CA cannot be read: the start fails, a boot or system start retries after 20 s, and a system start also posts the CA notice |
| Proxy up, first request | `filesDir/filters`, DataStore | A damaged file falls back to the built in defaults or an empty store, as the existing storage paths say |
| Update of the app | same as boot | `MY_PACKAGE_REPLACED` runs after the process restarts, with the storage open |

## Limits

- Not traced on a device. The time between power on and unlock is system behaviour the app cannot shorten.
- The note on the system binding the service only after the unlock comes from the Android documentation, not from this repository. Medium confidence.
- High confidence that no code of the app runs while the user is locked: the manifest and the source were searched, and three tests pin the manifest.
