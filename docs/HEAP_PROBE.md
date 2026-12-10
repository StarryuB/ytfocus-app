# Heap probe (rig)

Goal: replace the theory numbers in `docs/MEMORY.md` with measured ones. Targets from that file: Java heap allocated at most 40% of the device heap limit (102 MiB of 256), threads at most about 1000, fds at most 1008 (original target 900).

**Status:** `tools/heap-probe-test.js` checks the parser and the report on synthetic text. The rig agent reports (via main; I did not see the raw output) that the parser matched a real `dumpsys meminfo`: Native Heap 128212/97732, Dalvik Heap 12374/4182, PSS 66423. `kill -10`, the `create_new_tab` extra, `/proc/<pid>/fd` access and `am dumpheap` are still unverified on a device.

## Run (rig agent, with the APK built by the coordinator)
1. One device on adb, filter ON, app running. `adb shell pm list packages | grep ytfocus` to confirm the id (default `com.ytfocus.app`, set `PKG=` otherwise).
2. `node tools/heap-probe-test.js` (host, must print ok).
3. `TABS="5 10 20" DUMP=1 tools/heap-probe.sh` (about 6 minutes). `BROWSER=` empty means `org.cromite.cromite` when installed, else `com.android.chrome`; `URLS=file` for your own list. On the rig: `ADB="adb -s 127.0.0.1:5555"`, run it under the rig lock, then restore the VPN: `flock /tmp/rig.lock tools/heap-probe.sh; rig_vpn_ensure.sh` (names as the rig agent uses them; adjust).
4. Read `heap-probe-out/<time>/report.md`: one row per sample, then PASS / FAIL / CHECK / UNKNOWN lines. UNKNOWN means the number could not be read on this build, never a guess.

## What it measures
- Java heap: the `Dalvik Heap` row, columns Heap Size / Heap Alloc / Heap Free. The verdict uses Heap Alloc (same quantity as `Runtime.totalMemory - freeMemory`). The `Java Heap:` line in App Summary is Private Dirty, NOT a heap size: the script records it as `javaHeapKb` but never judges on it. Reading `Debug.getNativeHeapAllocatedSize` from inside the app would need a code change, so the probe uses the `Native Heap` alloc column of the same `dumpsys meminfo` instead.
- Threads: `Threads:` in `/proc/<pid>/status`. FDs: `ls /proc/<pid>/fd`. If the shell user is denied, it tries `run-as` (debuggable builds only), else reports null.
- After the tabs are closed: baseline compare for leaks. The limits (10 MiB, 20 threads, 20 fds) are my choice, not a spec.

## Not covered (do by hand)
- 6 parallel big JSON answers (4 MiB) and a 6 MiB HTML page: need a test origin that serves them; the tabs only produce real YouTube traffic. Run the probe again while that load runs.
- The hprof is for finding what holds the heap (byte[] / char[] under BodyHold, TailBuffer, Certs, OriginPool). Convert with `hprof-conv`, open in Android Studio or MAT.
- If the app process dies in the run, the script exits 3: look in logcat for OutOfMemoryError and `pthread_create` (the thread-start failure path).
