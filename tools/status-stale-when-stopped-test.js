'use strict';
// Two holes in the Status/Home numbers, found by reading the code (docs/STATUS_SCREEN_AUDIT.md), now fixed in HomeScreen.kt. Source-text test (gradle paused); the Kotlin twin is StatusStaleRowsTest.
// 1. (was) InjectEvidence.notes says "nothing at all while the filter is off", but the ECH and Wi-Fi proxy rows are built from EchWatch.count and
//    ProxyWatch.count, which are zeroed only when the service STARTS (resetRun). After Stop they still read the last run, so the proxy row stays on
//    the Home Attention card (tier 2) and the ECH row stays on the Status page while the filter is off.
// 2. (was) "Last one N minutes ago" is (now - lastPageAt) / 60000 with the wall clock and no floor: a clock set back while the filter runs gives "-3 minutes ago".
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const hs=fs.readFileSync(path.join(R,'app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'),'utf8');
const bad=[];const ck=(n,c)=>{if(!c)bad.push(n);};
const calls=hs.split('\n').filter(l=>/attentionSet\(/.test(l)&&!/fun attentionSet/.test(l));
ck('found the two attentionSet calls (Home and Status)',calls.length===2);
for(const l of calls){
  for(const m of l.matchAll(/(\w*[pP]roxyHits|\bech|echHits) > 0/g)){
    const before=l.slice(0,m.index);
    ck('attentionSet gets "'+m[0]+'" only while running (now it is the bare counter)',/(isRunning|running) && $/.test(before));
  }
}
const agoLines=hs.split('\n').filter(l=>/ev\.lastPageAt\) \/ 60_000L/.test(l));
ck('found the "minutes ago" computation',agoLines.length>=1);
ck('"minutes ago" is never negative (coerceAtLeast(0) or maxOf(0, ...) on every line that computes it)',agoLines.length>0&&agoLines.every(l=>/coerceAtLeast\(0\)|maxOf\(0,/.test(l)));
if(bad.length){console.log('FAIL: '+bad.join(' | '));process.exit(1);}console.log('ALL GREEN: no stale rows while stopped, no negative minutes');
