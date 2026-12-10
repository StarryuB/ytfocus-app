#!/usr/bin/env node
/* Replay of YtVpnService's default-network callback + NetChange.plan on event sequences. MY READING, not the code.
   Only onAvailable and onLost reach applyNet. onLinkPropertiesChanged / onCapabilitiesChanged do not (no override of the second; the first only calls checkRebuild). */
const plan = (prev, now) => { const ch = prev != null && now !== prev; return { origins: 1, dns: 1, flows: ch ? 1 : 0 }; };
const stale = (lost, cur) => cur != null && lost !== cur;
function run(name, evs) {
  let cur = null, applies = 0, flowResets = 0, light = 0;
  for (const [k, h] of evs) {
    if (k === 'lost') { if (stale(h, cur)) continue; const p = cur; cur = null; const r = plan(p, null); applies++; flowResets += r.flows; }
    else if (k === 'avail') { const p = cur; cur = h; const r = plan(p, cur); applies++; flowResets += r.flows; if (!r.flows) light++; }
    /* lp / caps: no applyNet */
  }
  console.log(JSON.stringify({ name, events: evs.length, applyNet: applies, flowResets, lightOnly: light }));
  return { flowResets, applies };
}
const lpSpam = n => Array.from({ length: n }, () => ['lp', 1]);
run('wifi roam same network, 60 LP/caps events (IPv6 RA)', [['avail', 1], ...lpSpam(60)]);
run('wifi -> mobile, old lost after new available', [['avail', 1], ['avail', 2], ['lost', 1]]);
run('wifi -> mobile, lost first then available', [['avail', 1], ['lost', 1], ['avail', 2]]);
run('same network onAvailable repeated 5x (hypothetical doze)', [['avail', 1], ['avail', 1], ['avail', 1], ['avail', 1], ['avail', 1]]);
run('wifi flap lost/available same handle x10', [['avail', 1], ...Array.from({ length: 10 }, () => [['lost', 1], ['avail', 1]]).flat()]);
run('mobile data tick: 60 caps changes', [['avail', 2], ...lpSpam(60)]);
const r = run('stale lost of old network after switch', [['avail', 1], ['avail', 2], ['lost', 1], ['lost', 1]]);
if (r.flowResets !== 1) { console.error('flow reset count not 1'); process.exit(1); }
