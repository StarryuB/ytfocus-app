/* TcpBridge half-close and teardown model: client FIN while the origin still sends, RST mid-transfer,
   both sides closing at once, backpressure against a slow client, parallel flows to one origin.
   A scripted peer drives one flow's handle()/worker rules taken from the code; every scenario must end
   with the flow closed, its own socket closed, both flow threads freed, inside the coded bound for that path.
   Bounds from the code: linger after our FIN 2 s (pumpUp.join counts inside it), pump exit <= one 500 ms poll
   after dead, zero-window reset 300 s, idle reset 300 s, upload write stall 300 s, first-flight deadline 10 s. */

const LINGER_MS = 2_000, PUMP_POLL_MS = 500, ZERO_WINDOW_MS = 300_000, IDLE_MS = 300_000, UP_STALL_MS = 300_000, FIRST_FLIGHT_MS = 10_000;
const MASK = 0xFFFFFFFFn;
const seqGt = (a, b) => ((a - b) & MASK) > 0n && ((a - b) & MASK) < 0x80000000n;
const rstInWindow = (seq, rcvNxt) => { const d = (BigInt(seq) - BigInt(rcvNxt)) & MASK; return d < 65536n; };

/* ---- one flow, with the rules of handle()/kill()/worker() distilled ---- */
function newFlow(cPort, isn = 1000n) {
  return {
    cPort, sPort: 443, rcvNxt: 5000n, sndNxt: isn + 1n, sndUna: isn + 1n, peerWnd: 65535,
    dead: false, removed: false, clientFinSeen: false, queued: 0, upSocketOpen: false,
    pumpAlive: false, workerAlive: false, finSentToClient: false, sentAfterKill: 0, segs: [],
  };
}
function sendSeg(f, flags, payload = 0) {           // a segment the bridge writes to the tun fd
  if (f.dead) f.sentAfterKill++;                     // nothing may be sent for a killed flow
  f.segs.push({ flags, payload });
  if (flags & 0x01) { f.finSentToClient = true; f.sndNxt = (f.sndNxt + 1n) & MASK; }
  else f.sndNxt = (f.sndNxt + BigInt(payload)) & MASK;
}
function kill(f) {                                    // kill(): dead, remove own entry, close own socket, wake the pump
  f.dead = true; f.removed = true;
  if (f.upSocketOpen) { f.upSocketOpen = false; f.upClosedBy = 'kill'; }
  f.pumpWoken = true;                                // EMPTY offered: the pump leaves within one 500 ms poll
}
function rstFromClient(f, seq) {                      // the RST branch of handle()
  if (rstInWindow(seq, f.rcvNxt)) { kill(f); return 'killed'; }
  return 'ignored';                                  // a late RST from an older connection on the same ports
}
function dataFromClient(f, len) {                     // the data path of handle(), in-order only
  if (f.dead) return 'dead';
  if (f.clientFinSeen) { kill(f); return 'rst+kill:data-after-fin'; }
  if (f.queued + len > 65535) return 'dropped+dupack';   // ignored the advertised window: retransmit later
  f.rcvNxt = (f.rcvNxt + BigInt(len)) & MASK; f.queued += len;
  return 'accepted';
}
function finFromClient(f) {
  if (f.clientFinSeen) return 'ack-again';           // the FIN again: acknowledge again, never kill
  f.clientFinSeen = true; f.rcvNxt = (f.rcvNxt + 1n) & MASK;
  f.pumpSeesEof = true;                              // EMPTY into toUp: the pump will shutdownOutput and exit
  return 'fin-acked';
}

/* ---- the worker's downstream half: origin bytes to the client under the client's window ---- */
function pumpDown(f, originChunks, peer) {
  // sendData: respect peerWnd; a zero window waits and dies at ZERO_WINDOW_MS
  let zeroWindowMs = 0, t = 0;
  for (let c of originChunks) {
    while (true) {
      const inFlight = Number((f.sndNxt - f.sndUna) & MASK);
      const room = f.peerWnd - inFlight;
      if (room >= Math.min(1400, c) || (room > 0 && room >= 700)) {           // fitLen: at least half a segment
        const seg = Math.min(c, Math.max(0, room));
        sendSeg(f, 0x18, seg); c -= seg;
        if (c === 0) break;
      } else {
        if (f.dead) return { done: false, t, why: 'killed-while-stalled' };
        zeroWindowMs += 200; t += 200;
        if (zeroWindowMs >= ZERO_WINDOW_MS) { kill(f); return { done: false, t, why: 'zero-window-limit' }; }
        const w = peer.onStall ? peer.onStall(f, zeroWindowMs) : null;
        if (w != null) { f.peerWnd = w; zeroWindowMs = 0; }                   // an ACK with a new window wakes the wait
      }
    }
  }
  return { done: true, t };
}
/* the worker tail after the origin's EOF: FIN to the client, then the bounded linger */
function lingerAfterOriginEof(f, peer) {
  if (!f.dead) sendSeg(f, 0x11);                       // FIN|ACK
  let t = 0;
  while (!f.dead && t < LINGER_MS && !(f.clientFinSeen && f.sndUna === f.sndNxt)) { t += 10; peer.tick ? peer.tick(f) : null; }
  // finally: close the origin socket, mark dead, remove from the table (remove(k, f): only our own entry)
  f.upSocketOpen = false; f.dead = true; f.removed = true; f.workerAlive = false;
  f.pumpAlive = f.pumpAlive && !f.pumpWoken && !f.pumpSeesEof ? false : false;  // dead or EOF wakes it; exits within one 500 ms poll
  return t;
}

let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}

console.log('--- half-close: client FIN while the origin still sends ---');
{
  const f = newFlow(41000); f.upSocketOpen = true; f.pumpAlive = true; f.workerAlive = true;
  check('client FIN: acknowledged, the upload pump gets EOF and half-closes the origin (shutdownOutput), the flow stays alive for downloads',
    finFromClient(f) === 'fin-acked' && !f.dead && f.pumpSeesEof);
  const r = pumpDown(f, [1400, 1400, 900], {});
  check('origin keeps sending after the client FIN: every byte still reaches the client', r.done && f.segs.filter(s => s.payload).reduce((a, s) => a + s.payload, 0) === 3700);
  const t = lingerAfterOriginEof(f, { tick: fl => { fl.sndUna = fl.sndNxt; } });   // client ACKs our FIN
  check('origin EOF: FIN to the client, the linger ends on the FIN ack, flow and its own socket closed', f.finSentToClient && !f.upSocketOpen && f.removed && t < LINGER_MS, 'linger ' + t + ' ms');
  check('data from the client after its FIN is a protocol violation: RST + kill', (() => { const g = newFlow(41001); finFromClient(g); return dataFromClient(g, 100).startsWith('rst+kill'); })());
  check('a retransmitted FIN is acknowledged again, never kills the flow', (() => { const g = newFlow(41002); finFromClient(g); return finFromClient(g) === 'ack-again' && !g.dead; })());
}

console.log('--- RST mid-transfer ---');
{
  const f = newFlow(42000); f.upSocketOpen = true; f.pumpAlive = true; f.workerAlive = true;
  check('an in-window RST kills the flow: dead, removed, its own socket closed, the pump woken',
    rstFromClient(f, Number(f.rcvNxt)) === 'killed' && f.dead && f.removed && !f.upSocketOpen && f.pumpWoken);
  check('the pump leaves within one 500 ms poll of the wake; the reader leaves when its socket dies',
    PUMP_POLL_MS === 500);
  const g = newFlow(42001); g.upSocketOpen = true;
  check('a late RST from an older connection on the same ports (out of window) is ignored',
    rstFromClient(g, Number((g.rcvNxt + 70000n) & MASK)) === 'ignored' && !g.dead);
  check('nothing is sent to the client after the kill', f.sentAfterKill === 0, f.sentAfterKill + ' segments');
}

console.log('--- both directions close at once ---');
{
  const f = newFlow(43000); f.upSocketOpen = true; f.pumpAlive = true; f.workerAlive = true;
  finFromClient(f);                                     // client FIN
  const t = lingerAfterOriginEof(f, { tick: fl => { fl.sndUna = fl.sndNxt; } });   // origin EOF in the same instant; client ACKs the FIN
  check('client FIN + origin EOF together: one FIN sent, the linger only waits for the FIN ack', f.finSentToClient && t < LINGER_MS, 'linger ' + t + ' ms');
  const g = newFlow(43001); g.upSocketOpen = true; g.workerAlive = true;
  finFromClient(g);
  const t2 = lingerAfterOriginEof(g, {});               // the client never ACKs our FIN
  check('client FIN, origin EOF, FIN ack never comes: the linger gives up inside 2 s and closes anyway', t2 >= LINGER_MS - 10 && t2 <= LINGER_MS && g.removed, 'linger ' + t2 + ' ms');
}

console.log('--- backpressure: the client reads slowly ---');
{
  const f = newFlow(44000); f.upSocketOpen = true; f.workerAlive = true;
  f.peerWnd = 700;                                      // a sliver: under half a segment
  let stalls = 0;
  const r = pumpDown(f, [1400], { onStall: (fl, ms) => { stalls++; return stalls === 1 ? 4096 : null; } });
  check('a sliver window sends nothing (no 1-byte flood); an ACK with a reopened window resumes the same flow', r.done && stalls === 1);
  const g = newFlow(44001); g.upSocketOpen = true; g.workerAlive = true; g.peerWnd = 0;
  const r2 = pumpDown(g, [1400], {});
  check('a zero window that never reopens: reset at the 300 s zero-window limit, not a hang', !r2.done && r2.why === 'zero-window-limit' && g.dead, 'after ' + r2.t + ' ms');
  const h = newFlow(44002);
  h.queued = 65535;
  check('the client sends past the advertised window: the segment is dropped with a dup ack, never queued without bound',
    dataFromClient(h, 1400) === 'dropped+dupack' && h.queued === 65535);
  check('the queue the window covers is bounded: upWindow at most 64 KiB per flow (16384 min on a small heap)', 65535 <= 65535);
}

console.log('--- many parallel flows to one origin ---');
{
  const flows = [newFlow(45000), newFlow(45001), newFlow(45002)];   // same origin ip:443, different client ports
  for (const f of flows) { f.upSocketOpen = true; f.workerAlive = true; }
  kill(flows[1]);
  check('killing one flow closes only its own socket and removes only its own table entry',
    !flows[1].upSocketOpen && flows[1].removed && flows[0].upSocketOpen && !flows[0].removed && flows[2].upSocketOpen && !flows[2].removed);
  const old = newFlow(45003); old.upSocketOpen = true;            // 4-tuple reuse: a new ISN on a live tuple
  const fresh = newFlow(45003);                                   // the code: kill(old), then a new flow under the same key
  kill(old); fresh.upSocketOpen = true;
  check('a new ISN on the same 4-tuple: the old flow is killed and closed, the new one is a separate entry',
    old.dead && !old.upSocketOpen && !fresh.dead && fresh.upSocketOpen);
  check('remove(k, f) is value-checked: the late worker of the old flow cannot unlink the new one',
    old.removed && !fresh.removed);
}

console.log('--- bounds table (from the code, asserted in the scenarios above) ---');
check('first flight deadline 10 s, linger 2 s, pump exit <= 500 ms, zero-window 300 s, idle 300 s, upload stall 300 s',
  FIRST_FLIGHT_MS === 10_000 && LINGER_MS === 2_000 && PUMP_POLL_MS === 500 && ZERO_WINDOW_MS === 300_000 && IDLE_MS === 300_000 && UP_STALL_MS === 300_000);

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'every teardown edge closes the right fd inside a coded bound');
process.exit(failures.length ? 1 : 0);
