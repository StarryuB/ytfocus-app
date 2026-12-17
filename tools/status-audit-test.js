'use strict';
// status-audit: pins the facts in docs/STATUS_SCREEN_AUDIT.md (where each Status number comes from, how often it is read, what it counts, the row order).
// Source-text test (gradle is paused, nothing Kotlin is compiled or run). The two holes found by the audit (rows after Stop, negative minutes) are pinned by tools/status-stale-when-stopped-test.js.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
const J='app/src/main/java/com/ytfocus/app/';
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const hs=rd(J+'ui/HomeScreen.kt'),ha=rd(J+'ui/HomeAttention.kt'),hn=rd(J+'ui/HomeNotice.kt'),ie=rd(J+'inject/InjectEvidence.kt'),h1=rd(J+'proxy/Http1.kt');
const doh=rd(J+'vpn/DohBlock.kt'),svc=rd(J+'vpn/YtVpnService.kt'),dns=rd(J+'vpn/DnsUtil.kt'),ew=rd(J+'vpn/EchWatch.kt');
// row order on the Status page = tier, then declaration order
const en=ha.match(/enum class Attn\(val tier: Int\) \{([\s\S]*?)\n\}/)[1].replace(/\s+/g,' ');
const names=[...en.matchAll(/(\w+)\((\d)\)/g)].map(m=>m[1]+':'+m[2]).join(' ');
ck('Attn order and tiers',names==='CERT_MISSING:1 CERT_UNTRUSTED:1 LOCKDOWN_OFF:1 NO_PAGES:2 CANARY:2 CERT_EXPIRING:2 BATTERY_LIMIT:2 DATA_SAVER:2 PRIVATE_DNS:2 NOTIF_OFF:2 PROXY:2 FILTERS_FAILED:2 ECH:3 PAGES_FILTERED:3 PAGE_SKIPPED:3 DOH_BLOCKED:3 JSON_SKIPPED:3');
ck('Status page sorts by tier then declaration order (an expired certificate moves to tier 1)',/fun statusAttention[\s\S]{0,300}compareBy\(\{ attnTier\(it, certExpired\) \}, \{ it\.ordinal \}\)/.test(ha));
// update cadence: evidence, ECH and proxy are re-read every 5 s while the filter runs, on both screens, and not while it is stopped
ck('Home and Status poll every 5 s only while running',(hs.match(/while \((isRunning|running)\) \{[^\n]*delay\(5_000\)/g)||[]).length===2);
ck('the tracker is reset when the service starts (not at stop)',/InjectEvidence\.tracker\.reset\(\)\s*\n\s*resetRun\(\)/.test(svc)&&/internal fun resetRun\(\) \{ EchWatch\.reset\(\); ProxyWatch\.reset\(\) \}/.test(ew));
ck('DohBlock counter is zeroed by the tracker reset',/DohBlock\.reset\(\)/.test(ie));
// what each number counts
ck('pages = pageInjected: a top-level document (absent Sec-Fetch-Dest counts)',/fun countsAsPage\(secFetchDest: String\?\): Boolean = secFetchDest == null \|\|/.test(ie));
ck('pages skipped needs an explicit Sec-Fetch-Dest: document',/fun skipCountsAsPage\(secFetchDest: String\?\): Boolean = secFetchDest != null &&/.test(ie)&&/fun pageSkipped\(\) \{ if \(topLevel && skipEligible\)/.test(h1));
ck('HTML limit is 6 MiB',/const val MAX_REWRITE = 6 \* 1024 \* 1024/.test(h1));
ck('over the cap: a document counts as a skipped page, JSON as a skipped response (same line)',/head\.size > rewriteCap\)[\s\S]{0,900}if \(wantsJson\) com\.ytfocus\.app\.inject\.InjectEvidence\.tracker\.jsonSkipped\(\) else if \(documentLike && tm\.topLevel\) tm\.pageSkipped\(\)/.test(h1));
ck('a skipped document is html, a sniffed page or a textish page, and every give-up site counts it as a page',/val documentLike = isHtml \|\| sniffPage \|\| textishPage/.test(h1)&&(h1.match(/else if \(documentLike && tm\.topLevel\) tm\.pageSkipped\(\)/g)||[]).length===3);
ck('streamed tail over the cap, no tail budget and a full rewrite gate each count a skipped page',(h1.match(/if \(tm\.topLevel\) tm\.pageSkipped\(\)/g)||[]).length>=2&&/rewrite gate full[\s\S]{0,200}pageSkipped\(\)/.test(h1));
ck('JSON that did not run through the filter counts as skipped, one that did as filtered',/if \(o\.filtered\) onFiltered\(\) else onSkipped\(\)/.test(rd(J+'inject/JsonFilter.kt')));
ck('an embedded ytInitialData that was not filtered also counts as a skipped "response"',/filterEmbeddedCounted\(html, exemptShow\) \{ InjectEvidence\.tracker\.jsonSkipped\(\) \}/.test(rd(J+'inject/PageInjector.kt')));
ck('Secure DNS blocked counts refused TCP 443 SYNs to listed addresses only (the NXDOMAIN answer for a DoH name is not counted)',/fun observeSyn[\s\S]{0,200}refused\.incrementAndGet\(\)/.test(doh)&&/isDohName\(n\)\) return null/.test(dns)&&!/refused|DohBlock\.observeSyn/.test(dns));
ck('ECH counts hellos to a known YouTube address only; the unknown-address count has no Status row',/hits\.incrementAndGet\(\); lastOuterSni/.test(ew)&&!/unknownCount/.test(hs));
ck('the QUIC count is in the Snapshot and in InjectEvidence.notes but has no HomeNotice or Attn row',/Note\.QUIC/.test(ie)&&!/QUIC/.test(hn)&&!/QUIC/.test(ha)&&!/quicDropped/.test(hs));
ck('jsons (filtered JSON answers) is never shown: it only turns the no-pages warning off',/warn = pages == 0 && jsons == 0/.test(ie)&&!/\.jsons/.test(hs));
// overflow: the tracker counters stop at Int.MAX_VALUE; the three Watch counters and the blind count are plain Int and wrap (2^31 events: not reachable in practice)
ck('tracker counters saturate',/private fun inc\(v: Int\): Int = if \(v == Int\.MAX_VALUE\) v else v \+ 1/.test(ie)&&['pages','jsons','skips','pageSkips','connects'].every(k=>new RegExp(k+' = inc\\('+k+'\\)').test(ie)));
ck('known: blind++ and the AtomicInteger counters of DohBlock, EchWatch and ProxyWatch do not saturate',/blind\+\+/.test(ie)&&/incrementAndGet/.test(doh)&&/hits\.incrementAndGet/.test(ew));
ck('a counter row shows only when the count is above 0 (a wrap to negative would hide it)',/if \(s\.skipped > 0\)/.test(ie)&&/if \(s\.pageSkipped > 0\)/.test(ie)&&/if \(s\.dohBlocked > 0\)/.test(ie));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
