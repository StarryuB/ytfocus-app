# Coroutines and background calls without a handler

Read from the code, not run on a device. Nothing here was compiled. Confidence is stated per row.
The earlier sweep (UNCAUGHT_SWEEP.md) covers the direct system calls. This file covers the coroutines in ui/ and the read helpers they call.

An exception that leaves a `scope.launch`, `lifecycleScope.launch` or `LaunchedEffect` with no handler reaches the thread's uncaught handler and ends the process. Only `Exception` is listed below. An `Error` (OutOfMemoryError) escapes every guard in the app and is out of scope.

## Reads run in coroutines

| Call | Can throw | API | Caught | Confidence |
| --- | --- | --- | --- | --- |
| AlwaysOn.status | nothing: prefs through SafePrefs, no Settings.Secure read (SecurityException on 12+ is why it is not used) | all | n/a | high |
| PrivateDns.read, PrivateDns.specifier | SecurityException, IllegalArgumentException from the settings provider | all | runCatching | high |
| HomeReads notifOn, bgRestricted, restrictBg | RuntimeException from the notification and activity services | all | runCatching | high |
| HomeReads filtersProblem (getPackageInfo) | NameNotFoundException | all | runCatching | high |
| Filters.lastSuccessMs, FilterStore.lastSuccess | IOException, NumberFormatException, SecurityException | all | try in lastSuccess | high |
| Filters.emptyAfterInit, Filters.lastOutcome | nothing: two volatile reads | all | n/a | high |
| isCaInstalledOrNull, caDaysLeft | KeyStore and certificate exceptions | all | catch Exception, runCatching | high |
| MainActivity isSetupDone (three launches) | ClassCastException in prefs, RuntimeException from the keystore read | all | SafePrefs, catch in isCaInstalled | medium |
| SetupReads.read: notifOk | nothing: checkSelfPermission | 33+ | n/a | high |
| SetupReads.read: batteryOk | NullPointerException if the power service were null, RuntimeException on a dead system server | all | no | low, see below |
| markSetupDone (prefs apply) | nothing: apply() queues the write and does not throw on a full disk | all | n/a | high |
| NotifNote.enabled | RuntimeException from the notification service | all | runCatching | high |
| ConnectivityManager getLinkProperties, activeNetwork in the service | SecurityException, NullPointerException on a null network | all | try in the netpoll and link-change threads | medium |

batteryOk is the one read with no guard. The power service exists on every device the app supports, and isIgnoringBatteryOptimizations has no documented throw. A throw needs a dead system server, where the process is killed anyway. This is a theoretical gap, no RED is added.

## Writes run in coroutines

| Call | Can throw | Caught | Confidence |
| --- | --- | --- | --- |
| Settings.setToggle, setKeywords, addTopic, addPreset, updateTopicById, removeTopicById, insertTopic, removeTopicIfEmptyById | IOException, any Exception in the transform | guarded() in each, CancellationException rethrown; the four a screen must report (setToggle, setKeywords, setWhitelist, setWantOn) and the topic editor's updateTopicById use guardedOr(), the same swallow that also answers whether the write landed | high |
| Filters.resetKeepingCopy, Filters.undoReset (Settings screen, Dispatchers.IO) | IOException on copy or restore | copyTo and restoreFrom catch Exception | high |
| CertScreen and SetupScreen export and install launches | IOException, ActivityNotFoundException | try with catch Exception | high |
| FocusRing interaction collect | nothing: it only sets state | n/a | high |
| TopicsUi focus requests | IllegalStateException when the node is not attached | runCatching | high |

## VpnService.protect() returning false

protect() returns false when the system refuses to exempt the socket. The result is not read in ProxyServer (two places), OriginPool (two), TcpBridge, and the three UDP and DNS paths in YtVpnService.

A socket that is not protected is routed by the normal rules. The tun is built with addAllowedApplication for the browser packages only, and no app is added to a disallowed list. The app's own package is not in the allowed list, so none of its sockets enter the tun, protected or not. A false result therefore cannot make traffic loop back into the tun. The result is not load-bearing, and no wrapper is added.

If a future change builds a tun that covers every app, the result must be read and the socket closed with an IOException. tools/uncaught-coroutine-test.js fails in that case.

Confidence: high for the current builder (one addAllowedApplication loop, no addDisallowedApplication). The OS behaviour of an app outside the allowed list is documented for per-app VPNs.

## Result

No unguarded path that can end the app was found with code evidence. No product code changed. The checker pins the two facts above so a later change cannot remove them silently.
