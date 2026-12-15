/* Channel whitelist: name matching and the decision, on the real cardBlocked from injection.js.
   The rules under test (README "Channel whitelist"):
     - the list is compared case-insensitively, with runs of spaces collapsed, and the suffixes a channel name carries on
       YouTube dropped (" - Topic", "VEVO");
     - a card whose channel cannot be named is NOT hidden (better a leak than hiding a channel the user wanted);
     - an empty list with the mode on hides nothing;
     - the mode runs beside the hide rules, never instead of them: a keyword hit still hides a whitelisted channel.
   Usage: node tools/whitelist-match-test.js */
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyKw');
const body = 'function arr(x){return Array.isArray(x)?x:[];}var location={pathname:"/",search:""};var LIB_RE=/^$/;' +
  'function ownWatch(){return false;}function onChannelPage(){return false;}function onLibraryPage(){return false;}' +
  src.slice(a, b) + '; return {cardBlocked:cardBlocked,norm:norm,whiteName:whiteName,reason:function(){return blockReason;}};';
let fail = 0;
const chk = (m, ok) => { if (!ok) { fail++; console.log('FAIL ' + m) } else console.log('ok ' + m) };
const mk = (cfg) => new Function('CFG', body)(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], whitelistOn: false, whitelist: [] }, cfg));

/* ---- the name rule ---- */
const W = mk({});
chk('case and spacing are ignored', W.whiteName('  Some   Channel ') === W.whiteName('some channel'));
chk('" - Topic" is dropped', W.whiteName('Blender - Topic') === W.whiteName('Blender'));
chk('"VEVO" is dropped', W.whiteName('DrakeVEVO') === W.whiteName('Drake') || W.whiteName('Drake VEVO') === W.whiteName('Drake'));
chk('an en dash before Topic is dropped too', W.whiteName('Blender \u2013 Topic') === W.whiteName('Blender'));
chk('an empty name stays empty', W.whiteName('   ') === '');
chk('a name that is only a suffix is empty', W.whiteName(' - Topic') === '');
chk('a topic channel and its plain name compare equal', W.whiteName('Khan Academy - Topic') === W.whiteName('khan academy'));

/* ---- the decision ---- */
const W2 = mk({ whitelistOn: true, whitelist: ['Blender', 'Khan Academy - Topic'] });
const n = (s) => W2.norm(s);
chk('a channel on the list stays', W2.cardBlocked(n('Blender tutorial'), n('Blender'), false) === false);
chk('a channel not on the list is hidden', W2.cardBlocked(n('Some video'), n('Cooking with Ann'), false) === true);
chk('the hidden reason is the whitelist, not a keyword', (W2.cardBlocked(n('Some video'), n('Cooking with Ann'), false), W2.reason() === 'whitelist'));
chk('a Topic channel on the list stays', W2.cardBlocked(n('Algebra'), n('Khan Academy - Topic'), false) === false);
chk('the name is matched case-insensitively', W2.cardBlocked(n('x'), n('BLENDER'), false) === false);
chk('a card with no channel is not hidden', W2.cardBlocked(n('Some video'), '', false) === false);
chk('a card with no title and no channel is not hidden', W2.cardBlocked('', '', false) === false);

const W3 = mk({ whitelistOn: true, whitelist: [] });
chk('an empty list hides nothing', W3.cardBlocked(n('Some video'), n('Any Channel'), false) === false);

const W4 = mk({ whitelistOn: true, whitelist: ['   ', ' - Topic'] });
chk('a list of blank names hides nothing', W4.cardBlocked(n('Some video'), n('Any Channel'), false) === false);

const W5 = mk({ whitelistOn: false, whitelist: ['Blender'] });
chk('off: a channel outside the list is not hidden', W5.cardBlocked(n('Some video'), n('Cooking with Ann'), false) === false);

/* the mode runs beside the hide rules: a keyword still hides a channel that is on the list */
const W6 = mk({ whitelistOn: true, whitelist: ['Blender'], keywords: ['tutorial'] });
chk('a keyword still hides a whitelisted channel', W6.cardBlocked(n('Blender tutorial'), n('Blender'), false) === true);
chk('the reason there is the keyword', (W6.cardBlocked(n('Blender tutorial'), n('Blender'), false), W6.reason() === 'kw'));
chk('a whitelisted channel with no keyword stays', W6.cardBlocked(n('Blender timelapse'), n('Blender'), false) === false);

/* Show-only topics are unchanged by the whitelist: a card outside the topic is still hidden, and the whitelist does not
   rescue it (the two rules are independent) */
const W7 = mk({ whitelistOn: true, whitelist: ['Blender'], showKeywords: ['blender'] });
chk('show-only still lets a whitelisted channel through', W7.cardBlocked(n('Blender tips'), n('Blender'), false) === false);
chk('show-only still hides a card outside the topic', W7.cardBlocked(n('Cooking'), n('Cooking with Ann'), false) === true);

console.log(fail ? 'whitelist-match-test ' + fail + ' FAILED' : 'ok whitelist-match-test');
process.exit(fail ? 1 : 0);
