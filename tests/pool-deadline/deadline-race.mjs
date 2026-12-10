'use strict';
/* RED model for the handshake-deadline race between Watch.closeAfter and its callers
   (OriginPool.connect's origin TLS handshake, mitmServe's browser TLS handshake).

   The code under test:
     val hsKill = Watch.closeAfter(handshakeMs, plain)
     try { s.startHandshake() } finally { hsKill.cancel(false) }

   ScheduledThreadPoolExecutor semantics this model encodes:
   - schedule(task, ms): the task sits QUEUED until its fire time;
   - at the fire time the single executor thread takes it and it is RUNNING from that moment;
   - cancel(false): a QUEUED task is removed (removeOnCancelPolicy) and cancel returns true;
     a RUNNING task is left alone and cancel returns false, no interrupt is delivered;
   - a task body that started running runs to the end.

   The caller's sequence: startHandshake() returns at fireTime - epsilon; the connect thread then
   reaches `finally { hsKill.cancel(false) }`. If the executor thread picked the task up first,
   cancel(false) loses and the task closes a socket whose handshake ALREADY completed.

   Invariant checked: the deadline task never closes a socket after a successful handshake.
   Variants: "prefix" is the code as it was; "fixed" checks a handshake-done flag inside the task body. */

let failures = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS  ' : 'FAIL  ') + name + (detail ? '  (' + detail + ')' : ''));
  if (!cond) failures.push(name);
}

/* One attempt of the race. variant: 'prefix' | 'fixed'. executorFirst: which thread runs first after
   the handshake returns at deadline - epsilon. Returns the sequence and whether a live socket died. */
function attempt(variant, executorFirst) {
  let state = 'queued';              // task state in the executor
  let handshakeDone = false;         // startHandshake() has returned
  let doneFlag = false;              // the fix: set right after a successful handshake
  let closedLiveSocket = false;      // the task closed a socket whose handshake had completed
  let cancelResult = null;
  const seq = [];

  const taskBody = () => {
    if (variant === 'fixed' && doneFlag) { seq.push('task: done flag set, skip close'); return; }
    if (handshakeDone) closedLiveSocket = true;
    seq.push('task: plain.close()');
  };
  const fire = () => {               // the executor thread takes the task at its fire time
    if (state !== 'queued') { seq.push('executor: nothing queued'); return; }
    state = 'running';
    seq.push('executor: task RUNNING');
    taskBody();
    state = 'done';
  };
  const cancel = (interrupt) => {    // ScheduledFuture.cancel(false)
    if (state === 'queued') { state = 'cancelled'; seq.push('caller: cancel(false) -> true (removed)'); return true; }
    seq.push('caller: cancel(false) -> false (already ' + state + ', no interrupt)');
    return false;
  };

  // startHandshake() returns just before the deadline; the finally runs next on the caller thread
  handshakeDone = true;
  doneFlag = true;
  if (executorFirst) { fire(); cancelResult = cancel(false); }
  else { cancelResult = cancel(false); fire(); }
  return { seq, closedLiveSocket, cancelResult };
}

/* 1. lucky schedule: the caller cancels while the task is still queued. Both variants are clean. */
for (const v of ['prefix', 'fixed']) {
  const r = attempt(v, false);
  check(v + ' / caller-cancel-first: no live close', r.closedLiveSocket === false && r.cancelResult === true, r.seq.join(' | '));
}

/* 2. unlucky schedule: the executor thread starts the task first.
      prefix: cancel(false) returns false, the running task closes the live socket -> the invariant breaks (RED).
      fixed: the done flag inside the task body saves the socket (GREEN). */
const pre = attempt('prefix', true);
check('prefix / executor-first: THE RACE - a live socket is closed (RED)', pre.closedLiveSocket === true && pre.cancelResult === false, pre.seq.join(' | '));
const fix = attempt('fixed', true);
check('fixed  / executor-first: the done flag prevents the close (GREEN)', fix.closedLiveSocket === false && fix.cancelResult === false, fix.seq.join(' | '));

/* 3. the deadline still does its job: handshake NOT done at the fire time -> the task must close. */
for (const v of ['prefix', 'fixed']) {
  let state = 'queued'; let closed = false;
  const doneFlag = false; // handshake still in progress
  const taskBody = () => { if (v === 'fixed' && doneFlag) return; closed = true; };
  state = 'running'; taskBody(); state = 'done';
  check(v + ' / handshake overdue: the task still closes', closed === true);
}

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'all as expected: the race exists in the prefix code, the flag closes it');
process.exit(failures.length ? 1 : 0);
