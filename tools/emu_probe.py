#!/usr/bin/env python3
"""Read the live page in the emulator's real Chrome over its devtools socket.

Usage: emu_probe.py <tag> <outdir>
Writes <outdir>/probe-<tag>.json and prints a one-line summary.
Exit code 0 only when a page target was evaluated.
"""
import json
import sys
import time
import urllib.request

JS = r"""
(function () {
  var vis = function (e) {
    var r = e.getBoundingClientRect();
    var s = getComputedStyle(e);
    return r.height > 4 && r.width > 4 && s.display !== 'none' &&
           s.visibility !== 'hidden' && parseFloat(s.opacity || '1') > 0.05;
  };
  var sels = ['ytm-rich-item-renderer', 'ytm-video-card-renderer',
              'ytm-compact-video-renderer', 'ytm-video-with-context-renderer',
              'ytd-rich-item-renderer', 'ytd-video-renderer'];
  var counts = {};
  var titles = [];
  sels.forEach(function (s) {
    var all = Array.prototype.slice.call(document.querySelectorAll(s));
    var v = all.filter(vis);
    counts[s] = {dom: all.length, visible: v.length};
  });
  Array.prototype.slice.call(document.querySelectorAll('ytm-rich-item-renderer,ytm-video-card-renderer'))
    .filter(vis).forEach(function (e) {
      var t = e.querySelector('#video-title,.media-item-headline,h3,a[href*="/watch"]');
      if (t) {
        var s = (t.textContent || '').replace(/\s+/g, ' ').trim();
        if (s) titles.push(s.slice(0, 90));
      }
    });
  var st = document.querySelector('style#ytf-css');
  var top = document.querySelector('ytm-mobile-topbar-renderer');
  var slot = document.querySelector('.mobile-topbar-header-sign-in-button');
  var signin = [];
  var scan = top ? top.querySelectorAll('*') : [];
  for (var si = 0; si < scan.length; si++) {
    var el2 = scan[si];
    var tx = (el2.textContent || '').replace(/\s+/g, ' ').trim();
    if (tx && tx.length < 24 && /^(sign in|đăng nhập)$/i.test(tx)) {
      var rr = el2.getBoundingClientRect();
      var cs = getComputedStyle(el2);
      signin.push({text: tx, w: Math.round(rr.width), h: Math.round(rr.height),
                   display: cs.display, visibility: cs.visibility});
      if (signin.length > 4) break;
    }
  }
  var anchor = slot ? slot.querySelector('a') : null;
  var body = document.body ? document.body.innerText : '';
  return JSON.stringify({
    href: location.href,
    title: document.title,
    ready: document.readyState,
    textLen: body.length,
    head: body.replace(/\s+/g, ' ').slice(0, 300),
    counts: counts,
    titles: titles.slice(0, 40),
    stylePresent: !!st,
    styleLen: st ? (st.textContent || '').length : 0,
    kwAttr: document.querySelectorAll('[data-ytf-kw]').length,
    autoAttr: document.querySelectorAll('[data-ytf-auto]').length,
    shorts: (function () {
      var sels = ['ytm-reel-shelf-renderer', 'ytm-shorts-lockup-view-model',
                  'ytm-shorts-lockup-view-model-v2', 'ytm-reel-item-renderer',
                  'ytm-shorts-shelf-renderer', 'grid-shelf-view-model', 'a[href^="/shorts/"]'];
      var bySel = {}, dom = 0, visN = 0;
      sels.forEach(function (s) {
        var all = Array.prototype.slice.call(document.querySelectorAll(s));
        var v = all.filter(vis);
        bySel[s] = {dom: all.length, visible: v.length};
        dom += all.length; visN += v.length;
      });
      return {bySel: bySel, dom: dom, visible: visN};
    })(),
    headerRules: (function () {
      var st0 = document.querySelector('style#ytf-css');
      if (!st0) return [];
      var out = [];
      (st0.textContent || '').split('}').forEach(function (r) {
        if (/sign-in|masthead|topbar/i.test(r)) out.push(r.replace(/\s+/g, ' ').trim().slice(0, 320));
      });
      return out.slice(0, 6);
    })(),
    shortsTitle: (function () {
      var cands = ['ytm-reel-player-header h2', '.reel-player-header-title', 'ytm-shorts-video-title',
                   '#shorts-title', 'h1'];
      for (var i2 = 0; i2 < cands.length; i2++) {
        var e2 = document.querySelector(cands[i2]);
        if (e2) {
          var t2 = (e2.textContent || '').replace(/\s+/g, ' ').trim();
          if (t2) return t2.slice(0, 120);
        }
      }
      return '';
    })(),
    topbar: top ? {present: true, display: getComputedStyle(top).display} : {present: false},
    signinSlot: slot ? {count: document.querySelectorAll('.mobile-topbar-header-sign-in-button').length,
                       display: getComputedStyle(slot).display,
                       anchorHref: anchor ? anchor.getAttribute('href') : null,
                       text: (slot.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 40)} : {count: 0},
    signinVisible: signin
  });
})()
"""


def targets():
    last = None
    for _ in range(20):
        try:
            with urllib.request.urlopen('http://127.0.0.1:9222/json', timeout=5) as r:
                return json.load(r)
        except Exception as exc:  # noqa: BLE001
            last = exc
            time.sleep(1)
    raise SystemExit('no devtools endpoint: %s' % last)


def main():
    tag, out = sys.argv[1], sys.argv[2]
    pages = [t for t in targets() if t.get('type') == 'page']
    if not pages:
        raise SystemExit('no page target')
    page = next((t for t in pages if 'youtube' in (t.get('url') or '')), pages[0])
    try:
        import websocket  # websocket-client
    except ImportError:
        raise SystemExit('websocket-client not installed')
    ws = websocket.create_connection(page['webSocketDebuggerUrl'], timeout=30,
                                     suppress_origin=True)
    ws.send(json.dumps({'id': 1, 'method': 'Runtime.evaluate',
                        'params': {'expression': JS, 'returnByValue': True}}))
    msg = None
    for _ in range(50):
        msg = json.loads(ws.recv())
        if msg.get('id') == 1:
            break
    ws.close()
    res = (msg or {}).get('result', {}).get('result', {})
    val = res.get('value')
    if isinstance(val, str):
        try:
            val = json.loads(val)
        except ValueError:
            pass
    rec = {'tag': tag, 'target_url': page.get('url'),
           'target_title': page.get('title'), 'probe': val}
    with open('%s/probe-%s.json' % (out, tag), 'w') as fh:
        json.dump(rec, fh, indent=1)
    if isinstance(val, dict):
        vis = {k: v.get('visible') for k, v in val.get('counts', {}).items()}
        print('  probe %s: href=%s style#ytf-css=%s(len %s) visible=%s kwAttr=%s autoAttr=%s textLen=%s'
              % (tag, val.get('href'), val.get('stylePresent'), val.get('styleLen'),
                 vis, val.get('kwAttr'), val.get('autoAttr'), val.get('textLen')))
        print('  probe %s: head=%r' % (tag, (val.get('head') or '')[:200]))
        print('  probe %s: signinSlot=%s signinVisible=%s' % (tag, val.get('signinSlot'), val.get('signinVisible')))
        print('  probe %s: href=%s shortsTitle=%r' % (tag, val.get('href'), (val.get('shortsTitle') or '')[:80]))
        sh = val.get('shorts') or {}
        print('  probe %s: shorts dom=%s visible=%s bySel=%s' % (tag, sh.get('dom'), sh.get('visible'), sh.get('bySel')))
        for r in (val.get('headerRules') or []):
            print('  probe %s: css %s' % (tag, r))
    else:
        print('  probe %s: raw=%r' % (tag, val))


if __name__ == '__main__':
    main()
