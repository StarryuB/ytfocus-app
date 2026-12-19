// Model: do real YouTube features survive / get covered by the filter?
// Grounds: FilterConfig.isTarget (host set), PageInjector + injection.js/injection.css (DOM layer),
// JsonFilter (JSON layer), UdpPolicy (multicast), TcpBridge.worker (SNI-less direct connect),
// and the 17 real/synthetic captures in ../fixtures/json-corpus.
// Run: node compat-model.mjs  (exit 1 while any RED check fails)
import { readFileSync, readdirSync } from 'node:fs';
import { gunzipSync } from 'node:zlib';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const here = dirname(fileURLToPath(import.meta.url));
const corpusDir = join(here, '..', 'fixtures', 'json-corpus');

let pass = 0, fail = 0;
const red = [];
function ok(name, cond) {
  if (cond) { pass++; console.log('PASS ' + name); }
  else { fail++; red.push(name); console.log('RED  ' + name); }
}

/* ---------- exact port of FilterConfig.isTarget (Kotlin) ---------- */
const HOST_OK = /^[a-z0-9_-]+(\.[a-z0-9_-]+)*$/;
function isTarget(host) {
  if ([...host].some(c => c.codePointAt(0) > 127)) return false;
  const h = host.toLowerCase().replace(/\.$/, '');
  if (h.length > 253 || !HOST_OK.test(h)) return false;
  return h === 'youtube.com' || h.endsWith('.youtube.com');
}

/* ---------- host routing: which feature hosts are decrypted ---------- */
ok('embed host www.youtube.com is target', isTarget('www.youtube.com'));
ok('mobile host m.youtube.com is target', isTarget('m.youtube.com'));
ok('studio.youtube.com matches isTarget (MITM + injection on Studio)', isTarget('studio.youtube.com'));
ok('music/tv/payments.youtube.com are target', isTarget('music.youtube.com') && isTarget('tv.youtube.com') && isTarget('payments.youtube.com'));
ok('suggestqueries-clients6.youtube.com is target (suggest filtered)', isTarget('suggestqueries-clients6.youtube.com'));
ok('accounts.youtube.com is target (account pages get payload)', isTarget('accounts.youtube.com'));
ok('accounts.google.com is NOT target (sign-in is a blind tunnel)', !isTarget('accounts.google.com'));
ok('googlevideo/ytimg/ggpht are NOT target (media/images tunnelled)', !isTarget('rr1.googlevideo.com') && !isTarget('i.ytimg.com') && !isTarget('yt3.ggpht.com'));
ok('youtu.be is NOT target (short link: tunnelled redirect only)', !isTarget('youtu.be'));

/* THE certain hole: a privacy-enhanced embed is served from another registrable domain,
   so it is tunnelled untouched while youtube.com/embed IS filtered. The CA pins
   permitted dNSName youtube.com only, so a fix is not a one-line isTarget change. */
ok('RED: embed via www.youtube-nocookie.com is filtered like youtube.com/embed', isTarget('www.youtube-nocookie.com'));

/* ---------- corpus scan: what the 17 captures actually contain ---------- */
const files = readdirSync(corpusDir).filter(f => f.endsWith('.json.gz'));
ok('corpus has 17 captures', files.length === 17);
const texts = {};
for (const f of files) texts[f] = gunzipSync(readFileSync(join(corpusDir, f))).toString('utf8');
const count = (f, k) => texts[f].split(k).length - 1;
const total = k => files.reduce((n, f) => n + count(f, k), 0);

/* Shorts are real in search/channel/watch feeds: the JSON layer removes their renderers. */
ok('api-mob-search carries Shorts cards (reelWatchEndpoint >= 10)', count('api-mob-search.json.gz', '"reelWatchEndpoint"') >= 10);
ok('api-desk-search carries Shorts cards', count('api-desk-search.json.gz', '"reelWatchEndpoint"') > 0);
ok('real-ch-MKBHD carries Shorts cards on a channel page', count('real-ch-MKBHD.json.gz', '"shortsLockupViewModel"') > 0);

/* Channel context detection has real UC browseIds to key on. */
ok('real-ch-3Blue1Brown names a UC browseId', /"browseId":"UC[\w-]+"/.test(texts['real-ch-3Blue1Brown.json.gz']));
ok('real-ch-MKBHD names a UC browseId', /"browseId":"UC[\w-]+"/.test(texts['real-ch-MKBHD.json.gz']));

/* Playlists of a channel page carry PL ids (own-list detection keys on PL/LL/WL). */
ok('real-ch-3Blue1Brown-c1 carries PL playlistIds', /"playlistId":"PL[\w-]+"/.test(texts['real-ch-3Blue1Brown-c1.json.gz']));

/* A Mix id (RD...) exists only in the desktop search capture among real files. */
ok('api-desk-search carries a Mix playlistId (RD...)', /"playlistId":"RD[\w-]+"/.test(texts['api-desk-search.json.gz']));
ok('radioRenderer appears only in synthetic captures', total('"radioRenderer"') === count('synthetic-unkeyed.json.gz', '"radioRenderer"'));

/* No capture contains live chat or community posts: both layers are unverified there. */
ok('no capture contains liveChatRenderer (chat JSON never seen)', total('"liveChatRenderer"') === 0);
ok('no capture contains a community/backstage post renderer', total('"backstagePost"') === 0 && total('"communityPost"') === 0);

/* ---------- DOM-layer facts pinned from injection assets ---------- */
const js = readFileSync(join(here, '..', '..', 'app', 'src', 'main', 'assets', 'injection.js'), 'utf8');
const css = readFileSync(join(here, '..', '..', 'app', 'src', 'main', 'assets', 'injection.css'), 'utf8');
ok('hideShorts redirects /shorts/ID to /watch?v=ID', /location\.replace\('\/watch\?v=' \+ m\[1\]\)/.test(js));
ok('channel Shorts tab redirects to /videos', /location\.replace\(c\[1\] \+ '\/videos'\)/.test(js));
ok('hideChat CSS targets the watch-page frame, not a popout document root', css.includes('ytd-live-chat-frame') && !css.includes('yt-live-chat-app'));
ok('mobile (ytm-) chat hiding exists alongside desktop', css.includes('ytm-live-chat-renderer'));
ok('Show-only topics are skipped on channel pages only while showOnChannels is off', js.includes('onChannelPage() && !CFG.showOnChannels'));
ok('own-list watch (PL/LL/WL) is exempt from Show-only', js.includes('list=(PL|LL|WL)'));

/* ---------- network-layer facts for cast ---------- */
const ytIpSet = readFileSync(join(here, '..', '..', 'app', 'src', 'main', 'java', 'com', 'ytfocus', 'app', 'vpn', 'YtIpSet.kt'), 'utf8');
ok('multicast UDP (224/4, SSDP 239.255.255.250, mDNS 224.0.0.251) gets ICMP_UNREACHABLE in the tun', /first >= 224\) return UdpAction\.ICMP_UNREACHABLE/.test(ytIpSet.replace(/\s+/g, ' ')));
ok('youtube-nocookie.com is a YouTube name only for QUIC blocking, not MITM', ytIpSet.includes('youtube-nocookie.com'));
const bridge = readFileSync(join(here, '..', '..', 'app', 'src', 'main', 'java', 'com', 'ytfocus', 'app', 'vpn', 'TcpBridge.kt'), 'utf8');
ok('SNI-less TCP flow (e.g. cast DIAL/CASTv2 to a TV IP) connects direct to the original IP:port via protect()', /protect\(s\)[\s\S]{0,120}s\.connect\(InetSocketAddress\(ipStr, f\.sPort\)/.test(bridge));

/* ---------- JSON-layer facts ---------- */
const jf = readFileSync(join(here, '..', '..', 'app', 'src', 'main', 'java', 'com', 'ytfocus', 'app', 'inject', 'JsonFilter.kt'), 'utf8');
ok('processPlayer strips endscreen/cards/autoplay only from EMBEDDED ytInitialPlayerResponse', jf.includes('fun processPlayer') && jf.includes('root.remove("endscreen")'));
ok('every /youtubei/ answer on ANY target host is filtered (Studio included)', jf.includes('path.contains("/youtubei/")'));
ok('community post renderers are not judged anywhere (posts never keyword-filtered)', !jf.includes('backstagePost') && !js.includes('backstagePost'));

console.log('---');
console.log(pass + ' PASS, ' + fail + ' RED');
if (fail) { console.log('RED rows:'); red.forEach(r => console.log(' - ' + r)); process.exit(1); }
