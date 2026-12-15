#!/usr/bin/env python3
"""Splices YTFocus's own injection payload (app/src/main/assets/injection.js + filters/filters.json)
into the captured pages, exactly the way PageInjector does, once per filter state."""
import json, os, sys

ROOT = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(ROOT)
SITE = os.path.join(ROOT, "site")
OUT = os.path.join(ROOT, "injected")

TOGGLES = ["hideHome","hideSidebar","hideRecommended","hideChat","hidePlaylist","hideFundraiser",
           "hideEndscreen","hideEndcards","hideShorts","hideComments","hideMixes","hideMerch",
           "hideVideoInfo","hideHeader","hideNotifications","hideInapt","hideExplore",
           "hideMoreFromYouTube","hideSubscriptions","hideInaptShelves","hideActionBar",
           "hideChannelBar","hideDescription","hideCommentAvatars","redirectHomeToSubs",
           "disableAutoplay","disableAnnotations","filterComments","showOnChannels"]

def payload(keywords):
    js = open(os.path.join(REPO, "app/src/main/assets/injection.js"), encoding="utf-8").read()
    fl = json.load(open(os.path.join(REPO, "filters/filters.json"), encoding="utf-8"))
    cfg = {k: False for k in TOGGLES}
    cfg.update({"keywords": keywords, "hideChannels": [], "showKeywords": [], "showChannels": []})
    js = js.replace("__YTF_SELECTORS__", json.dumps(fl["selectors"]))
    js = js.replace("__YTF_CONFIG__", json.dumps(cfg))
    return '<style id="ytf-css">%s</style>\n<script id="ytf-js">%s</script>\n' % (fl["css"], js)

def build(mode, keywords):
    os.makedirs(os.path.join(OUT, mode), exist_ok=True)
    p = payload(keywords)
    for name in ["home.html", "shorts_A.html", "shorts_B.html", "shorts_C.html", "shorts_D.html"]:
        html = open(os.path.join(SITE, name), encoding="utf-8", errors="replace").read()
        i = html.find("</head>")
        out = (html[:i] + p + html[i:]) if i > 0 else p + html
        open(os.path.join(OUT, mode, name), "w", encoding="utf-8").write(out)
    print("built", mode, "with keywords", keywords)

if __name__ == "__main__":
    build("off", [])
    build("on", ["Minecraft"])
