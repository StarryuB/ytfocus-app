(function(){
  function nav(u){ location.href = u; }
  document.addEventListener('click', function(e){
    var t = e.target.closest('[data-nav]');
    if (t) { e.preventDefault(); nav(t.getAttribute('data-nav')); }
  }, true);
})();
