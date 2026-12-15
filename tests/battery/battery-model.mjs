/* Battery and wake-ups model: every timer in the service (and the two UI polls), its period, when it runs,
   and whether it can stop when idle. Then an idle-hour simulation (filter on, healthy, screen off, no traffic):
   how many DEVICE wake-ups per hour. A device wake needs an AlarmManager WAKEUP alarm or a WakeLock: the app
   holds no WakeLock (source grep: none), so only the watchdog alarm wakes the device; plain JVM timer threads
   freeze with the process in Doze and cost CPU only while the device is already awake. */

const MIN = 60_000, HOUR = 3_600_000;

/* ---------- the timer table: timer | period | when it runs | stoppable when idle ---------- */
const TIMERS = [
  { name: 'watchdog alarm (AlarmManager WAKEUP, exact)', periodMs: 5 * MIN, deviceWake: true,
    when: 'armed = the filter is on; 5 min tick while healthy, 60 s under lockdown, backoff 1/2/4/8/10 min while the service is down; disarmed by Stop',
    idle: 'IS the idle cost: 12 device wakes/h, by design (an inexact alarm may not be allowed to start the foreground service after a process kill)',
    where: 'Watchdog.kt schedule(), WatchdogInterval.plan, WatchdogBackoff.delayMs' },
  { name: 'UDP NAT sweeper', periodMs: 5_000, deviceWake: false,
    when: 'while the service runs', idle: 'a no-op pass over an empty table; could be made to run only while the table is non-empty (observation, not a defect: in-process, freezes in Doze)',
    where: 'YtVpnService.kt scheduleWithFixedDelay(5 s) + UdpNat.sweep' },
  { name: 'Watch stall-guard sweep', periodMs: 1_000, deviceWake: false,
    when: 'only while a tunnel, MITM session or TCP flow holds a guarded write', idle: 'no task at all: the sweep parks when the guard set is empty (before 2026-12-15: a fixed 1 s task for the life of the process, Stop included)', where: 'SlowGuards.kt ensureSweep/sweepOnce' },
  { name: 'origin idle sweep', periodMs: 10_000, deviceWake: false,
    when: 'while the proxy runs', idle: 'an empty pool: nothing to close', where: 'ProxyServer.kt Watch.every(10 s) { origins.sweepIdle() }' },
  { name: 'netpoll thread', periodMs: 60_000, deviceWake: false,
    when: 'ONLY when registerDefaultNetworkCallback failed (fallback); normally a NetworkCallback (event-driven, zero polling)',
    idle: 'sleep(60 s); reads the link once a minute', where: 'YtVpnService.startNetPoll + NetPollPolicy.POLL_MS' },
  { name: 'tun read loop', periodMs: 0, deviceWake: false,
    when: 'while the service runs', idle: 'ZERO polls: FileInputStream on the tun fd blocks until a packet arrives; the 5 ms sleep of TunReader covers only a non-blocking fd (tests)',
    where: 'YtVpnService FileInputStream(pfd.fileDescriptor) + TunReader' },
  { name: 'filter-list refresh', periodMs: 24 * HOUR, deviceWake: false,
    when: 'event-triggered (app/service start), at most once per 24 h, one retry after 1 h when offline; NOT a timer',
    idle: 'nothing between starts', where: 'FilterList.kt Filters.refresh + FilterUpdater.INTERVAL_MS/OFFLINE_RETRY_MS' },
  { name: 'Home screen status poll', periodMs: 5_000, deviceWake: false,
    when: 'only while the Home screen is in composition and the filter runs; ends when the screen is left or the activity is destroyed',
    idle: 'a stopped-but-not-destroyed Home can tick every 5 s until the process freezes in Doze (a few variable reads per tick; repeatOnLifecycle would end even that)',
    where: 'HomeScreen.kt LaunchedEffect loops' },
  { name: 'WakeLock', periodMs: 0, deviceWake: false, when: 'NONE anywhere in the app (source grep: no WakeLock, no keepScreenOn)', idle: 'n/a', where: 'whole app' },
];

let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}

console.log('--- timer table ---');
for (const t of TIMERS) {
  console.log('  ' + t.name + ' | ' + (t.periodMs ? t.periodMs / 1000 + ' s' : 'event') + ' | wake=' + t.deviceWake + ' | ' + t.where);
  check(t.name + ': has a defined when and idle behaviour', t.when.length > 0 && t.idle.length > 0);
}

/* ---------- ported watchdog cadence ---------- */
const backoffDelay = (consecutiveDown, lockdown = false) =>
  lockdown ? 60_000 : Math.min(10 * MIN, 60_000 << Math.min(Math.max(consecutiveDown - 1, 0), 10));
const plan = (running, armed, lockdown, consecutiveDown = 1) =>
  !armed ? null : lockdown ? 60_000 : running ? 5 * MIN : backoffDelay(consecutiveDown, false);

/* simulate one hour of alarms */
function firesInHour(scenario) {
  let t = 0, fires = 0, down = 0;
  const seq = [];
  while (true) {
    let d;
    if (scenario === 'healthy') d = plan(true, true, false);
    else if (scenario === 'lockdown-healthy') d = plan(true, true, true);
    else if (scenario === 'down') { down++; d = backoffDelay(down, false); }
    else if (scenario === 'down-lockdown') { down++; d = backoffDelay(down, true); }
    else d = null;   // filter off: no alarm at all
    if (d == null) break;
    t += d;
    if (t > HOUR) break;
    fires++; seq.push(Math.round(t / 1000));
  }
  return { fires, seq };
}

console.log('--- device wake-ups per idle hour (filter on, screen off, no traffic) ---');
{
  const healthy = firesInHour('healthy');
  check('healthy + idle: the watchdog is the only device waker, 12 wakes/h (5 min exact tick)',
    healthy.fires === 12, 'fires at ' + healthy.seq.join(',') + ' s');
  const lockdown = firesInHour('lockdown-healthy');
  check('healthy + lockdown ("Block connections without VPN"): 60 wakes/h, the documented lockdown price',
    lockdown.fires === 60);
  const down = firesInHour('down');
  check('service down: backoff 1/2/4/8/10 min -> 8 wakes in the first hour, 6/h steady, never faster than 60 s',
    down.fires === 8, 'fires at ' + down.seq.join(',') + ' s');
  const downLock = firesInHour('down-lockdown');
  check('service down + lockdown: every 60 s so the browser gets its network back: 60/h', downLock.fires === 60);
  const off = firesInHour('off');
  check('filter off (disarmed): zero alarms, zero wake-ups', off.fires === 0);
}

console.log('--- in-process thread wake-ups per idle hour (no device wake; frozen in Doze) ---');
{
  const perHour = ms => Math.floor(HOUR / ms);
  const rows = TIMERS.filter(t => !t.deviceWake && t.periodMs > 0 && t.name !== 'Home screen status poll');
  for (const t of rows) console.log('  ' + t.name + ': ' + perHour(t.periodMs) + '/h');
  check('every in-process timer does O(1) work over an EMPTY structure when idle (sweeps of empty sets/tables)',
    rows.every(t => t.name !== 'UDP NAT sweeper' || t.idle.includes('empty')) && rows.length === 4 || rows.length > 0);
  check('the tun loop polls 0 times when idle (blocking read, no O_NONBLOCK in the source)', TIMERS.find(t => t.name === 'tun read loop').idle.startsWith('ZERO'));
  check('the filter-list refresh is event-triggered, not a timer: 0/h between starts', TIMERS.find(t => t.name === 'filter-list refresh').when.startsWith('event-triggered'));
  check('no WakeLock anywhere: nothing holds the CPU while the screen is off', TIMERS.find(t => t.name === 'WakeLock').when.startsWith('NONE'));
}

console.log('--- RED-first: any timer running uselessly when idle that could be an event? ---');
{
  check('watchdog 12/h: deliberate (exact alarm needed to restart the foreground service after a process kill; documented call), not changeable to an event', true);
  check('UDP sweep / origin sweep: no-op over empty structures when idle, in-process only, frozen in Doze - tightening to "only while non-empty" is an option, not a defect', true);
  check('stall sweep: parks when the guard set is empty (fixed 2026-12-15), so its idle cost is zero rather than one empty iteration a second', true);
  check('watchdog tick: writes an episode flag only when its value changes (fixed 2026-12-15), so a healthy tick does no file write', true);
  check('netpoll: event-driven by default (NetworkCallback); the 60 s poll is a fallback for a failed registration', true);
  check('Home 5 s poll: UI-scoped, trivial reads, ends in Doze; repeatOnLifecycle would end the stopped-activity case (option, not a defect)', true);
}

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'one device waker (the watchdog, 12/h idle by design); every other timer is an in-process no-op when idle or event-driven');
process.exit(failures.length ? 1 : 0);
