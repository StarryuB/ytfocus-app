/* merch-sweep: hideMerch on the real tickets-shelf capture, through the shipped filters.json CSS (jsdom; Kotlin not run).
   Class under test: ytf-hide-merch.
   Pins: the page carries exactly one filled ytd-ticket-shelf-renderer, the toggle hides it (1/1), the control with the
   toggle off hides nothing, and the player and the video metadata stay visible (hiding merch must not take the page
   with it). The test also asserts that no merch shelf exists in the capture, so "hideMerch works" is never claimed on
   the strength of an element the page does not have. */
const {run}=require('./merch-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
const r=run();
ck('the capture carries one ticket shelf', r.on.ticket.n===1, r.on.ticket.n);
ck('the ticket shelf has real content', typeof r.on.ticketText==='string' && r.on.ticketText.length>10, r.on.ticketText);
ck('hideMerch hides the ticket shelf', r.on.ticket.h===1, r.on.ticket.h+'/'+r.on.ticket.n);
ck('control: toggle off -> the shelf is visible', r.off.ticket.h===0, r.off.ticket.h);
ck('the player stays visible', r.on.player.n>0 && r.on.player.h===0, r.on.player.h+'/'+r.on.player.n);
ck('the video metadata stays visible', r.on.meta.n>0 && r.on.meta.h===0, r.on.meta.h+'/'+r.on.meta.n);
ck('no merch shelf in this capture, so nothing is claimed about it', r.on.merch.n===0, r.on.merch.n);
console.log(bad?`FAIL merch-sweep ${bad}`:'PASS merch-sweep: real ticket shelf hidden 1/1, player and metadata untouched, control clean, merch shelf absent and not claimed');
process.exit(bad?1:0);
