# Start paths

What `onStartCommand` does on the way from a start request to a running filter, and where each failure ends. Read from the source, not run on a device. The foreground deadline is in FGS_PATHS.md.

## Threading

Every start intent runs on the main thread, so two start requests never interleave: the second one runs after the first has returned. The opening path (CA load, proxy bind, `establish`) starts no thread of its own before the tun exists. The only parallel actors are the recovery thread, the revoke callback and the network callbacks, and each of them is gated by the run epoch (`StartRace.startStillCurrent`) and by `TearDownGate`.

## Paths

| Situation | What happens | Ends with |
| --- | --- | --- |
| Two starts in a row (user taps twice, watchdog and user, always-on and user) | The second sees a tun already open (`StartGate.Step.NOTHING`) and returns before it re-arms the teardown gate, bumps the generation or replaces the DNS pool | The first run continues untouched |
| A start while a Stop is still tearing down | The Stop ran on the main thread first, so the start opens a new run; a teardown still finishing for the old run does not finish the new one (`StartRace.tearDownMayFinish`) | A new run |
| VPN consent missing (user start after a reset, always-on start after boot, watchdog or boot restart) | `notifyConsentMissing` (id 3), `Watchdog.disarm` (nobody but the user can fix it), error on Home, `failStart`; the choice stays (`Watchdog.wantsOn`) and `ConsentGate.PROBE_MS` reads the app-op again every 15 min | Filter off; under lockdown also the network blocked alert (id 5) because the watchdog is off |
| Consent screen on a user start | Home asks for consent first and starts the service only after it is granted | Start with consent |
| Network changes before `establish` | The tun is built for the network read just before; an unknown network builds the dual-stack tun (IPv6 cannot go around it) | Rebuild below if it was wrong |
| Network changes between `establish` and the tun loop | `tunRunning` is set, then the link is read again and checked; after `Watchdog.arm` it is checked a second time, because the rebuild needs an armed watchdog | If the IPv4 state differs the service tears down and the watchdog restarts it in `RebuildGate.RESTART_MS` |
| A tear down by another thread during the start | Checked twice (before and after the network callback is registered). The start closes what it opened (`abortStaleStart`) and, for a boot, update or system start, schedules a retry | No leaked tun |
| No browser, unreadable CA, tun refused, proxy not usable | `failStart`: retry only for boot or system starts while armed (20 s, 60 s for no browser), lockdown alert when nothing will retry, then tear down | Filter off, Home shows the error |

## Notes

- The "system start" flag is true for a null intent, so the watchdog and boot starts, which carry only extras, count as system starts for the retry and alert policies.
- A start that fails for lack of consent disarms the watchdog before `failStart`, so its policies see the disarmed state: no retry loop, and the lockdown alert fires when lockdown is recorded.
- A second start intent sets the same flags a first one did and nothing else, so the "system start" flag can change while a run is up; it is read again by the next start and by failure paths only.

## Gaps

None found that needs a change. Not covered: a user pressing Start in the short window while a recovery thread is still tearing down a crashed run (Home shows Start only once `isRunning` is false, so the window needs a second start source such as the watchdog).
