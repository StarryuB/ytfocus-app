#!/usr/bin/env python3
"""Device page bench: the filter's cost on a real Android browser, measured from outside the filter.

Nothing in the app changes for this: the fixture carries an observer script that watches the page (a
MutationObserver on the class the filter sets on a hidden card, and a PerformanceObserver for long tasks)
and the bench reads the observer's timestamps over CDP. The filter is the unmodified product file.

What it measures: how long a card takes to disappear after the page mutates, how long the first sweep of a
500-card feed takes from the moment the filter script starts, long tasks, and the DOM it leaves behind.
What it does NOT measure: the app's proxy and TLS - the fixture is served over local HTTP, so this is the
script on device hardware, not the whole filter path.

  tools/perf/device-page-bench.py --serial 127.0.0.1:5555 [--port 8099] [--runs 3] [--churn-secs 3] [--batches 5]

Needs: adb, a Chromium build on the device with devtools reachable (a devtools socket, or
/data/local/tmp/chrome-command-line with --remote-debugging-port), and the device able to reach the host
over the docker bridge (172.17.0.1 by default).
"""
import argparse
import http.server
import importlib.util
import json
import os
import subprocess
import sys
import threading
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))

OBSERVER = """<script>
window.__ytfObs = { hidden: [], mut: [], lt: [], tFilter: 0 };
(function () {
  var o = new MutationObserver(function (muts) {
    for (var i = 0; i < muts.length; i++) {
      var m = muts[i];
      if (m.type === 'attributes' && m.attributeName === 'class' && m.target && m.target.classList && m.target.classList.contains('ytf-keyword-hidden')) {
        window.__ytfObs.hidden.push(performance.now());
      }
    }
  });
  o.observe(document.documentElement, { subtree: true, attributes: true, attributeFilter: ['class'], attributeOldValue: true });
  try {
    new PerformanceObserver(function (l) { var e = l.getEntries(); for (var i = 0; i < e.length; i++) window.__ytfObs.lt.push([Math.round(e[i].startTime), +e[i].duration.toFixed(1)]); }).observe({ entryTypes: ['longtask'] });
  } catch (_) {}
})();
</script>"""


def build_fixture(cards=500, keywords=("skibidi", "minecraft", "fortnite", "roblox"), hide_shorts=True, injection=None):
    js = open(injection or os.path.join(ROOT, "app/src/main/assets/injection.js"), encoding="utf-8").read()
    sels = json.load(open(os.path.join(ROOT, "filters/filters.json"), encoding="utf-8"))["selectors"]
    cfg = {"hideShorts": hide_shorts, "hidePlaylist": False, "hideMixes": False, "showOnChannels": True,
           "keywords": list(keywords), "hideChannels": [], "showKeywords": [], "showChannels": []}
    out = js.replace("__YTF_SELECTORS__", json.dumps(sels)).replace("__YTF_CONFIG__", json.dumps(cfg))
    if out == js:
        raise SystemExit("fixture: injection.js placeholders not found")
    rows = []
    for i in range(cards):
        kw = keywords[0] if i % 10 == 3 else ""
        rows.append('<ytm-video-with-context-renderer><a href="/watch?v=v%d"><h3>calm piano lofi video number %d '
                    'relaxing study music %s</h3></a><ytm-badge-and-byline-renderer><span>Channel %d</span>'
                    '<span>%d views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>'
                    % (i, i, kw, i % 40, i * 37))
    return ('<!doctype html><html lang="en"><head><meta charset="utf-8"><title>ytf perf fixture</title>' + OBSERVER +
            '</head><body><div id="feed">' + "".join(rows) + '</div>'
            '<script>window.__ytfObs.tFilter = performance.now();</script>'
            '<script id="ytf-js">' + out + '</script></body></html>')


CHURN = """(async () => {
  __ytfObs.hidden.length = 0; __ytfObs.mut.length = 0; __ytfObs.lt.length = 0;
  const cards = [...document.querySelectorAll('ytm-video-with-context-renderer h3')];
  for (let sec = 0; sec < SECS; sec++) {
    for (let i = 0; i < 50; i++) { const k = sec * 50 + i; cards[k % cards.length].textContent = 'calm piano lofi video number ' + (k % 500) + ' relaxing study minecraft'; }
    __ytfObs.mut.push(performance.now());
    await new Promise((r) => setTimeout(r, 1000));
  }
  return JSON.stringify({hidden: __ytfObs.hidden, mut: __ytfObs.mut, lt: __ytfObs.lt});
})()"""

SCROLL = """(async () => {
  __ytfObs.hidden.length = 0; __ytfObs.mut.length = 0; __ytfObs.lt.length = 0;
  const box = document.getElementById('feed');
  for (let b = 0; b < BATCHES; b++) {
    const frag = document.createDocumentFragment();
    for (let i = 0; i < 200; i++) {
      const el = document.createElement('ytm-video-with-context-renderer');
      const a = document.createElement('a'); a.href = '/watch?v=x' + (b * 200 + i);
      const h = document.createElement('h3'); h.textContent = 'extra feed video ' + (b * 200 + i) + (i % 10 === 3 ? ' minecraft' : '');
      a.appendChild(h); el.appendChild(a); frag.appendChild(el);
    }
    __ytfObs.mut.push(performance.now());
    box.appendChild(frag);
    await new Promise((r) => setTimeout(r, 250));
  }
  return JSON.stringify({hidden: __ytfObs.hidden, mut: __ytfObs.mut, lt: __ytfObs.lt, dom: document.getElementsByTagName('*').length});
})()"""


def quantile(xs, p):
    if not xs:
        return 0
    a = sorted(xs)
    return round(a[min(len(a) - 1, max(0, int(round(p * len(a))) - 1))], 2)


def latencies(obs):
    """A hide's latency is the time since the most recent mutation that could have caused it."""
    out = []
    for h in obs["hidden"]:
        before = [t for t in obs["mut"] if t <= h]
        if before:
            out.append(h - max(before))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", default=os.environ.get("CDP_SERIAL", "127.0.0.1:5555"))
    ap.add_argument("--browser", default="org.cromite.cromite")
    ap.add_argument("--port", type=int, default=8099)
    ap.add_argument("--host-ip", default="172.17.0.1", help="host address the device reaches the fixture server on")
    ap.add_argument("--runs", type=int, default=3)
    ap.add_argument("--churn-secs", type=int, default=3)
    ap.add_argument("--batches", type=int, default=5)
    ap.add_argument("--injection", default="", help="injection.js to build the fixture from (default: the repo copy)")
    ap.add_argument("--out", default="")
    args = ap.parse_args()

    spec = importlib.util.spec_from_file_location("dp", os.path.join(HERE, "device-perf.py"))
    dp = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(dp)
    dp.BROWSER = args.browser
    dp.CDP_PORT = 9341

    work = "/tmp/ytf-page-bench"
    os.makedirs(work, exist_ok=True)
    html = os.path.join(work, "fixture.html")
    open(html, "w", encoding="utf-8").write(build_fixture(injection=args.injection or None))

    handler = lambda *a, **k: http.server.SimpleHTTPRequestHandler(*a, directory=work, **k)
    srv = http.server.ThreadingHTTPServer(("0.0.0.0", args.port), handler)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    url = "http://%s:%d/fixture.html" % (args.host_ip, args.port)

    results = []
    for run in range(args.runs):
        dp.cdp_up()
        pages = [t for t in dp.http_json("/json/list") if t.get("type") == "page"]
        if not pages:
            raise SystemExit("device-page-bench: the browser has no page target")
        c = dp.Cdp(dp.CDP_PORT, pages[0]["id"])
        c.s.settimeout(180)
        try:
            c.call("Page.enable")
            # readyState is already "complete" for the document being replaced, so wait for the observer itself;
            # a browser that has just been restarted can commit the navigation to a blank document, so retry.
            for attempt in range(3):
                c.call("Page.navigate", {"url": url})
                for _ in range(25):
                    time.sleep(1)
                    try:
                        if c.eval("location.href") == url and c.eval("document.readyState") == "complete" and c.eval("!!window.__ytfObs"):
                            break
                    except RuntimeError:
                        pass
                else:
                    continue
                break
            time.sleep(1)
            cold = json.loads(c.eval("JSON.stringify({hidden: __ytfObs.hidden, tFilter: __ytfObs.tFilter, "
                                     "lt: __ytfObs.lt, cards: document.querySelectorAll('ytm-video-with-context-renderer').length, "
                                     "blocked: document.querySelectorAll('.ytf-keyword-hidden').length})"))
            if not cold["hidden"]:
                where = c.eval("location.href") + " | " + c.eval("document.title") + " | body=" + c.eval("(document.body||{}).innerHTML ? document.body.innerHTML.slice(0,120) : 'none'")
                raise SystemExit("device-page-bench: nothing was hidden at " + where)
            churn = json.loads(c.eval(CHURN.replace("SECS", str(args.churn_secs))))
            scroll = json.loads(c.eval(SCROLL.replace("BATCHES", str(args.batches))))
        finally:
            c.close()
        lat = latencies(churn) + latencies(scroll)
        lt = churn["lt"] + scroll["lt"]
        results.append({
            "cold_sweep_ms": round(cold["hidden"][-1] - cold["tFilter"], 2),
            "cold_hidden": cold["blocked"], "cold_cards": cold["cards"],
            "churn_hides": len(churn["hidden"]), "scroll_hides": len(scroll["hidden"]),
            "hide_p50_ms": quantile(lat, 0.5), "hide_p95_ms": quantile(lat, 0.95),
            "hide_max_ms": round(max(lat), 2) if lat else 0,
            "dom_nodes": scroll["dom"],
            "longtask_count": len(lt), "longtask_max_ms": max([x[1] for x in lt], default=0),
        })
        print(json.dumps(results[-1]))
    srv.shutdown()

    keys = [k for k in results[0] if isinstance(results[0][k], (int, float))]
    med = {k: sorted(r[k] for r in results)[len(results) // 2] for k in keys}
    out = {"backend": "device-page", "when": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
           "device": {"serial": args.serial, "browser": args.browser, "url": url, "runs": args.runs,
                      "note": "local fixture over HTTP; the app proxy and TLS are NOT in this path; the filter file is unmodified"},
           "metrics": med, "runs": results}
    if args.out:
        json.dump(out, open(args.out, "w"), indent=1)
    print(json.dumps(out["metrics"]))


if __name__ == "__main__":
    main()
