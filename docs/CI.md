# CI (.github/workflows/ci.yml)

Two suites, each split into shards that run on their own runners, plus one coverage job per suite that proves the
shards together ran everything. The pipeline's wall clock is the slowest shard, not the sum of every check. Nothing
is skipped, filtered down or given a longer timeout to get there.

## Jobs

| Job | What it runs | Shards |
| --- | --- | --- |
| `node-checks i/8` | `sh tools/run-node-checks.sh .` with `NODE_CHECKS_SHARD=i` and `NODE_CHECKS_SHARDS=8` | 8 |
| `node-checks total (coverage)` | diffs the union of the shard name files against `sh tools/run-node-checks.sh --list .`, then enforces `tools/NODE_CHECKS_MIN.pin` over the total | 1 |
| `gradle-unit-tests i/4` | `gradle testDebugUnitTest` filtered to the classes `tools/gradle-shard-classes.py` hands shard i | 4 |
| `gradle-unit-tests solo` | `gradle testDebugUnitTest` filtered to `tools/gradle-solo-classes.txt`: the classes that measure time or throughput against the machine they run on, run alone | 1 |
| `gradle-unit-tests total (coverage)` | `tools/gradle-shard-classes.py --verify`: the union of the shard class lists must equal the tree, and every concrete class whose file declares `@Test` must have a JUnit result | 1 |

Node checks are dealt round-robin over their list (check *i* goes to shard *i* mod 8), which spreads the handful of
slow ones (`broken-input-sweep`, `shorts-sweep`, `sweep-budget`, the fuzz sweeps) over different runners. File size
is no guide to run time: a 2.6 KB check can take a minute.

## How a new check lands in a shard

Nothing to do, and no per-shard file list in the workflow: a list is the thing that silently drops a check.

- A new `tools/*-test.js` (or `app/src/test/*-test.js`) is picked up by the same globs as before, printed by
  `--list`, and the coverage job fails if the shards did not run it exactly once.
- A new JVM test class is picked up by `tools/gradle-shard-classes.py`, which walks `app/src/test/java` and gives
  every top-level `class`/`object` to exactly one shard, balanced by `@Test` count. It reads the declared class name,
  not the file name: 42 test files are named `ytf-Something.kt` and declare `Something`.
- A file whose `@Test` sits in a class the split cannot see (no top-level `class`/`object` in column 0) fails
  `--verify` on purpose, rather than quietly losing the class.
- A class that measures time or throughput goes in `tools/gradle-solo-classes.txt` (one FQCN per line,
  comment why). The split takes it out of every shard and the solo job runs it with no neighbours. A
  name in that file that the tree does not have fails `--verify`, so the file cannot rot silently.
- The Gradle `Test` block is not part of this: `maxParallelForks` stays 1 (process-wide relay state) and
  `YTF_SLOW_FACTOR` stays 2. Sharding happens between jobs, never inside one.

## Reading a red run

- A red shard is a real red: that shard ran its slice and something in it failed.
- The two coverage jobs print their failure lines as check-run annotations, and a red node shard prints the `FAIL`
  lines of its own log the same way, so the missing check, the failing check or the failing test class can be read
  from the run page (or the check-runs API) without opening the log.
- Each node shard's log carries `TIME <ms> <check>` per check (`NODE_CHECKS_TIMING=1`). When one shard is much slower
  than the others, that is where to look.

## Tests that read process-wide state

Some JVM tests take a baseline of a process-wide counter at the start and assert it comes back:
`/proc/self/fd` (open descriptors), `Thread.activeCount()`, thread names, `/proc/self/status`
(VmRSS and Threads), and `Runtime.totalMemory() - freeMemory()`. A shard changes which classes share
a JVM, and how fast that JVM runs, so one of these can go red without any code change. The ones in
this tree today:

- `vpn/TcpBridgeCoreTest.kt` — fd count (302, 381 `fd0+6`, 720 `fd0+40`), `Thread.activeCount`
  (214-222 `th0+5`, 361 `th0+3`), thread names `ytf-tcp-up` (379) and idle `ytf-tcp` <= 8 (397),
  VmRSS/Threads from `/proc/self/status` (384, 389-400)
- `proxy/MitmTlsTest.kt` — fds <= `fd0+2` (244), threads <= `th0+3` (245), through `StableBaseline`
- `proxy/RelayLeakTest.kt` — fds back to baseline (132-136), peak <= `fd0+40`, heap delta (104)
- `proxy/RelayFuzzTest.kt` — `fds() - before <= 6` (275)
- `proxy/RelayLimitsTest.kt` — heap growth against `maxMemory` (162, 202, 419, 496)
- `proxy/HeapScaleRealTest.kt` — sizes itself from `maxMemory` (127, 151)
- `inject/ExtremeRewriteTest.kt` (35) and `inject/JsonShapes2Test.kt` (77-82) — heap delta
- `com/ytfocus/app/StableBaseline.kt` — the helper that waits for the thread count to settle

When one of them goes red after a shard change, read it against a run with the same class set (the
same shard layout), not against an older single-job run: a different neighbour set, or a JVM that
runs the same class faster, can flip them with no code change.

A shard running *faster* can be the cause, not only a slower one. The first sharded CI run was red
in `TcpBridgeCoreTest.maxFlowsConnectedFlowsOpenedAndResetTenTimesLeakNothing` ("round 3: all 256
connected upstream (513)"), and nothing was leaking: `TcpBridge`'s worker pool is
`ThreadPoolExecutor(0, MAX_FLOWS = 256, keep-alive 10 s, SynchronousQueue)`, which holds a slot for an
*idle* worker, so after a full burst of 256 flows a new flow is refused with a RST until those idle
workers expire. The test closes 256 flows per round and opens the next 256 straight away, and its
simulated client never retransmits a SYN, so a round that arrives inside the 10 s window stalls. In
the single-job suite the rounds took long enough for the workers to expire; a shard runs the class
faster, the rounds come sooner, and the cap is hit. Two runs in two different shards failed with the
same round and the same 513, which is what made it a deterministic effect of the faster run rather
than load.

Two tests in `TcpBridgeCoreTest` only run under the gradle test task:
`orderlyCloseDoesNotLingerTwoSeconds` and
`aClientThatNeverAnswersTheOriginsFinHoldsTheFlowAboutTwoSecondsNotLonger` fail with an NPE at
`c.syn()!!` when the class is run ad hoc (a direct JUnit run), and pass through `gradle
testDebugUnitTest`. Read a red there as "ran it the wrong way" before reading it as a regression.

## Compile once instead of four times: measured, rejected

Each gradle shard compiles the test source set, so the same compile runs on four runners. That is four times the CPU
minutes, not four times the wall clock: the shards compile in parallel, so the pipeline pays one compile, and the
Gradle build cache (`gradle/actions/setup-gradle`) serves it on a run whose app sources did not change.

Measured on run 49560684597 (2026-12-15, 4 gradle shards): shards 3 and 4 ran 210 classes each with a 3.63 and
3.67 minute test step, so compile inside a shard is a fraction of a minute, not the ~3 minutes a cold estimate
assumed. A job that compiles once and hands the classes to the shards would serialize compile -> upload -> download
-> test; at these numbers that is equal or slower, and it buys a large artifact plus a build that has to be told to
skip its own compile tasks. Do not try it again without new numbers.
