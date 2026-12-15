(function(){
  var page = document.querySelector('shorts-page');
  if (!page) return;
  var nxt = page.getAttribute('data-next'), prv = page.getAttribute('data-prev');
  function go(id){ if (id) location.href = '/shorts/' + id; }
  var btn = document.querySelector('.nextbtn');
  if (btn) btn.addEventListener('click', function(e){ e.preventDefault(); go(nxt); });
  var y0 = null;
  var el = document.getElementById('player-shorts-container') || document.body;
  el.addEventListener('touchstart', function(e){ y0 = e.touches[0].clientY; }, {passive:true});
  el.addEventListener('touchend', function(e){
    if (y0 === null) return;
    var dy = e.changedTouches[0].clientY - y0; y0 = null;
    if (Math.abs(dy) < 60) return;
    go(dy < 0 ? nxt : prv);
  }, {passive:true});
  document.addEventListener('wheel', function(e){ if (Math.abs(e.deltaY) > 20) go(e.deltaY > 0 ? nxt : prv); }, {passive:true});
})();
