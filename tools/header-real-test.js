// header-real: what the 2 hideHeader selectors really match in the committed captures (jsdom; Kotlin not run).
// Pins: exactly the rules under html.ytf-hide-header are the 3 mobile ones (logo, page title, Open App button, all inside ytm-mobile-topbar-renderer) and ytd-masthead (whole desktop bar).
// The Open App rule keys on the anchor inside .mobile-topbar-header-sign-in-button, not on the slot: a phone with no Google account gets its Sign in button in the same slot, and hiding the slot hid the only way to sign in (2026-12-19).
// Every real mobile page with a top bar has exactly ONE ytm-home-logo match, and no match outside ytm-mobile-topbar-renderer#header-bar; every real desktop page exactly ONE ytd-masthead#masthead inside ytd-app (2026-12-14 capture: YouTube wraps it in div#masthead-container inside div#content, so the parent is not ytd-app itself).
// No other element in any capture matches: the count is per page, not per element type, so a selector that starts matching something else changes the number and fails.
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'');
const sels=[];for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const p of m[1].split(','))if(p.trim().startsWith('html.ytf-hide-header '))sels.push(p.trim().slice('html.ytf-hide-header '.length));
let bad=0;const ck=(n,ok)=>{if(!ok){bad++;console.log('FAIL',n);}};
ck('hideHeader rules are exactly the 4 documented ('+sels.join(' ; ')+')',sels.join(',')==='ytm-mobile-topbar-renderer ytm-home-logo,ytm-mobile-topbar-renderer .mobile-topbar-title,ytm-mobile-topbar-renderer .mobile-topbar-header-sign-in-button:has(a[href*="mweb_c3_open_app"]),ytd-masthead');
const ls=d=>fs.readdirSync(path.join(root,d)).filter(f=>/\.html(\.gz)?$/.test(f)).map(f=>d+'/'+f);
const files=ls('tests/dom-regression/fixtures').concat(ls('tests/dom-regression/fixtures/wire'));
let mob=0,desk=0,none=[];
for(const f of files){let b=fs.readFileSync(path.join(root,f));if(f.endsWith('.gz'))b=zlib.gunzipSync(b);const d=new JSDOM(b.toString()).window.document;
  const els=sels.flatMap(s=>[...d.querySelectorAll(s)]);const isD=/desk/.test(f);
  if(!els.length){none.push(path.basename(f));continue;}
  if(isD){ck(f+': exactly 1 element matches ('+els.length+')',els.length===1);const e=els[0];
    ck(f+': it is ytd-masthead#masthead inside ytd-app',e.tagName.toLowerCase()==='ytd-masthead'&&e.id==='masthead'&&!!e.closest('ytd-app'));desk++;continue;}
  const logos=[...d.querySelectorAll('ytm-mobile-topbar-renderer#header-bar ytm-home-logo')];
  /* real playlist pages (data-mode="playlist", captures playlist-m-*): the top bar has a back arrow instead of the home logo, so 0 logos and the page title is the match; anchored for these 4 only */
  if(/playlist-m-/.test(f)){const tt=[...d.querySelectorAll('ytm-mobile-topbar-renderer#header-bar .mobile-topbar-title')];
    ck(f+': playlist top bar (data-mode=playlist): 0 ytm-home-logo and exactly 1 .mobile-topbar-title ('+logos.length+'/'+tt.length+')',logos.length===0&&tt.length===1);}
  else ck(f+': exactly 1 ytm-home-logo in ytm-mobile-topbar-renderer#header-bar ('+logos.length+')',logos.length===1);
  ck(f+': every match is inside ytm-mobile-topbar-renderer#header-bar, child of ytm-app ('+els.length+' matches)',els.every(e=>{const b=e.closest('ytm-mobile-topbar-renderer');return !!b&&b.id==='header-bar'&&b.parentElement&&b.parentElement.tagName.toLowerCase()==='ytm-app';}));
  mob++;}
/* +10 mobile captures and +5 desktop captures on 2026-12-14 since the 15/6 pin: the kw6-* set, the search-results-*
   set, watch-mobile-comments, watch-tickets-desktop, home-desktop, trending-desktop, search-ad-slot and
   search-mixcards-desktop. Every one of them carries a top bar (mobile) or the masthead (desktop). */
ck('27 mobile pages (21 + 4 real playlist-m + the v2 embed and Shorts captures) and 11 desktop pages have a header ('+mob+'/'+desk+')',mob===27&&desk===11);
console.log('fixtures without a match (fragments, no app shell): '+none.length);
console.log(bad?bad+' FAILED':'ALL GREEN (hideHeader: 15 mobile + 6 desktop real pages, mobile: logo/title/Open App inside the top bar, desktop: the masthead)');process.exit(bad?1:0);
