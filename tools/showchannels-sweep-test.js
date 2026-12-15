/* showchannels-sweep: showOnChannels with the real injection.js (jsdom; Kotlin not run).
   Config flags under test: showKeywords (Show-only topics) + showOnChannels (no class: read from CFG in JS).
   Pins: on a real channel page (30 cards) with a Show-only keyword that matches nothing, the flag OFF hides 0 cards and
   the flag ON hides all 30, which is exactly the toggle's meaning (Show-only is skipped on channel pages when it is off).
   Control on a real search page (18 cards): the flag changes nothing, because the exception is channel-only. Without
   that control a pass could just mean "the Show-only filter is broken everywhere". */
const {run}=require('./showchannels-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('channel page carries 30 cards', r.channelOff.cards===30, r.channelOff.cards);
  ck('showOnChannels off -> Show-only is skipped on the channel page (0 hidden)', r.channelOff.hidden===0, r.channelOff.hidden);
  ck('showOnChannels on -> Show-only applies on the channel page (30 hidden)', r.channelOn.hidden===30, r.channelOn.hidden);
  ck('control: search page carries 18 cards', r.searchOff.cards===18, r.searchOff.cards);
  ck('control: the flag changes nothing on a search page (18 hidden either way)', r.searchOff.hidden===18&&r.searchOn.hidden===18, r.searchOff.hidden+'/'+r.searchOn.hidden);
  console.log(bad?`FAIL showchannels-sweep ${bad}`:'PASS showchannels-sweep: channel page 0 hidden with the flag off and 30/30 with it on, search page unaffected (18/18 both ways)');
  process.exit(bad?1:0);
})();
