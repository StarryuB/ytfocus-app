/* REAL hydrated watch DOM (rig 2026-12-07, signed out, player unavailable): tests/dom-regression/fixtures/watch-playlist-hydrated.html.gz.
   Real tags: ad-slot-renderer (no ytm- prefix, empty, under lazy-list) and comments-entry-point-teaser-view-model > avatar-view-model (comment teaser).
   CSS only (injection.css); getComputedStyle in jsdom. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/watch-playlist-hydrated.html.gz'))).toString('utf8');
function load(cls){const d=new JSDOM(html,{virtualConsole:new VirtualConsole()}).window;const doc=d.document;
 doc.documentElement.className='';cls.forEach(c=>doc.documentElement.classList.add(c));
 const s=doc.createElement('style');s.textContent=css;doc.head.appendChild(s);return {d,doc}}
const disp=(w,el)=>w.getComputedStyle(el).display;
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
{const {d,doc}=load(['ytf-hide-inapt']);const e=doc.querySelector('ad-slot-renderer');t('fixture has ad-slot-renderer',!!e);t('hideInapt hides the real ad-slot-renderer',e&&disp(d,e)==='none')}
{const {d,doc}=load([]);const e=doc.querySelector('ad-slot-renderer');t('hideInapt off: ad-slot-renderer not hidden',e&&disp(d,e)!=='none')}
{const {d,doc}=load(['ytf-hide-comment-avatars']);const a=doc.querySelector('comments-entry-point-teaser-view-model avatar-view-model');t('fixture has the teaser avatar',!!a);t('hideCommentAvatars hides the teaser avatar',a&&disp(d,a)==='none');
 const tt=doc.querySelector('comments-entry-point-teaser-view-model');t('the teaser itself stays (only the avatar goes)',tt&&disp(d,tt)!=='none')}
{const {d,doc}=load([]);const a=doc.querySelector('comments-entry-point-teaser-view-model avatar-view-model');t('hideCommentAvatars off: teaser avatar shown',a&&disp(d,a)!=='none')}
{const {d,doc}=load(['ytf-hide-comment-avatars']);const p=doc.querySelector('ytm-slim-video-action-bar-renderer ytm-profile-icon');t('channel/profile icon in the action bar is not a comment avatar: stays',!p||disp(d,p)!=='none')}
console.log(bad?`FAIL ad-avatar-hydrated ${bad}`:'PASS ad-avatar-hydrated');process.exit(bad?1:0);
