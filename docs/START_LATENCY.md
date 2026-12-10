# From Start to a usable tunnel: what blocks the main thread

Read from the code, not run on a device. Nothing was compiled or timed. Every time below is an estimate for a mid-range phone with flash storage, not a measurement. Confidence is stated per row.

The system allows 10 s from startForegroundService to startForeground, about 20 s for onStartCommand to return, and 5 s of main thread block for an input ANR when the app has a window.

## Sequence

| # | Step | Thread | Blocks on | Estimate | Bound | Confidence |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | Home: VpnService.prepare, startForegroundService | main | one binder call | under 20 ms | none needed | medium |
| 2 | Service onCreate: Filters.init (cache read, signature check, parse) | main | disk, CPU | 10 to 80 ms | none | medium |
| 3 | onCreate: first settings read, runBlocking | main | DataStore file read | 5 to 50 ms | 2 s timeout, then defaults | high |
| 4 | onCreate: Filters.refresh | its own thread | network | none on main | own thread | high |
| 5 | onStartCommand: AlwaysOn.record (API 29+) | main | commit(), one fsync, the time stamp always changes | 5 to 50 ms | none | medium |
| 6 | onStartCommand: new notification, startForeground | main | binder | under 30 ms | 10 s system limit | high |
| 7 | ensureProxy: CA file read, key check, injection assets (about 70 KB) | main | disk, one RSA-2048 sign and verify | 30 to 150 ms | none | medium |
| 7b | same, first run with no CA yet (key generation) | main | CPU | 0.3 to 3 s, rare: Setup makes the CA first | none | low |
| 8 | browser package checks, addAllowedApplication | main | PackageManager binder | under 50 ms | none | medium |
| 9 | VpnService.prepare, establish | main | binder, may wait for the system VPN stack | 50 to 300 ms | none | medium |
| 10 | markVpnRan commit | main | no disk write when the value is already true | under 5 ms | none | medium |
| 11 | Watchdog.arm: prefs commit, AlarmManager | main | one fsync, binder | 5 to 50 ms | none | medium |
| 12 | tun thread start, proxy bind on its thread | other threads | ServerSocket bind | under 10 ms | own thread | high |
| 13 | prewarm of two leaf certs and two origin connections | its own thread | CPU, network | after the tunnel is usable | own thread | high |

Main thread total on a normal start: about 150 to 700 ms. The worst bounded case adds the 2 s of step 3. No step blocks longer than 5 s unless the device is very slow or the CA is generated (7b), and that case stays under the 10 s and 20 s service limits with room.

## Sequential, not needed in that order

Step 7 (CA and proxy objects) does not depend on step 9 (establish) and could overlap with it on another thread. Gain: about 30 to 150 ms. Not done: the start path relies on the current order for its failure handling (a refused CA ends before a tun exists), and the gain is small.

## Stop path

tearDown on the main thread (Stop intent, onRevoke, onDestroy) joins the tun thread for at most 500 ms. proxy.stop() closes sockets and shuts the pool down without waiting.

## Result

No unbounded or certain-ANR call found on the main thread in ui/ or onStartCommand. The UI reads that touch disk or the system (HomeReads, CA scan, setup scan) already run on Dispatchers.IO or Default. What can grow is the number of synchronous prefs writes (commit) on the start path. tools/start-latency-test.js lists the files and counts that exist now, requires a timeout on every runBlocking, and pins the order startForeground, ensureProxy, establish and the bounded tun join.
