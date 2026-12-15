#!/usr/bin/env python3
"""Static stand-in for m.youtube.com: serves a fixed Home feed and fixed Shorts pages over TLS.
Content is fixed on purpose (a demo mirror), the DOM uses YouTube's real element names so the
YTFocus injection finds the same cards it finds on the real site."""
import os, ssl, sys, html
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ROOT = os.path.dirname(os.path.abspath(__file__))

VIDEOS = [
    ("v1", "Relaxing Piano Music for Study and Sleep", "Calm Keys", "3.4M views", "1 month ago", "12:04"),
    ("v2", "I Survived 100 Days in Minecraft Hardcore", "PixelForge", "4.2M views", "2 weeks ago", "21:37"),
    ("v3", "How to Make Perfect Ramen at Home", "Kitchen Lab", "1.1M views", "5 days ago", "8:52"),
    ("v4", "Minecraft But Every Block Is Lava", "Blocky", "7.8M views", "3 weeks ago", "14:20"),
    ("v5", "Top 10 Hidden Features in Android 15", "Droid Tips", "890K views", "1 week ago", "6:41"),
    ("v6", "Building a Minecraft Castle in Survival Mode", "CraftHouse", "2.6M views", "1 month ago", "18:03"),
    ("v7", "Morning Yoga Routine - 15 Minutes", "Still Mind", "540K views", "2 months ago", "15:00"),
    ("v8", "The Physics of a Falling Slinky Explained", "Veritas Lab", "1.9M views", "3 days ago", "9:28"),
]

SHORTS = [
    ("A", "Cat refuses to move from the keyboard", "Daily Pets"),
    ("B", "Minecraft parkour but the floor is lava", "Blocky"),
    ("C", "I built a Minecraft house in 60 seconds", "CraftHouse"),
    ("D", "Golden retriever tries ice cream for the first time", "Daily Pets"),
]

HEAD = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<title>{title}</title><link rel="stylesheet" href="/site.css"></head><body>"""

ICON_SEARCH = '<svg viewBox="0 0 24 24"><path d="M20.87 20.17l-5.59-5.59A7.5 7.5 0 1014 15.87l5.59 5.59a.5.5 0 00.7 0l.58-.58a.5.5 0 000-.71zM9.5 15a5.5 5.5 0 110-11 5.5 5.5 0 010 11z"/></svg>'
ICON_HOME = '<svg viewBox="0 0 24 24"><path d="M12 3l9 8h-3v9h-5v-6h-2v6H6v-9H3z"/></svg>'
ICON_SHORTS = '<svg viewBox="0 0 24 24"><path d="M17.8 8.1l-8.4-4.8A3.2 3.2 0 004.8 6v12a3.2 3.2 0 004.6 2.7l8.4-4.8a3.2 3.2 0 000-5.8zM9.5 15V9l5 3z"/></svg>'
ICON_SUBS = '<svg viewBox="0 0 24 24"><path d="M4 6h16v2H4zm0 5h16v2H4zm0 5h10v2H4z"/></svg>'
ICON_YOU = '<svg viewBox="0 0 24 24"><path d="M12 12a4 4 0 100-8 4 4 0 000 8zm0 2c-4 0-7 2-7 4.5V20h14v-1.5C19 16 16 14 12 14z"/></svg>'

def topbar():
    return ('<div class="topbar"><div class="logo"><span class="play"></span>YouTube</div>'
            '<div class="spacer"></div><div class="icon">' + ICON_SEARCH + '</div>'
            '<div class="avatar"></div></div>')

def bottom_nav(active, shorts_href="/shorts/A"):
    def tab(cls, href, icon, label):
        return '<a class="tab %s" href="%s"><span>%s</span>%s</a>' % (cls, href, icon, label)
    return ('<div class="bottom">'
            + tab("on" if active == "home" else "", "/", ICON_HOME, "Home")
            + tab("on" if active == "shorts" else "", shorts_href, ICON_SHORTS, "Shorts")
            + tab("", "/", ICON_SUBS, "Subscriptions")
            + tab("", "/", ICON_YOU, "You")
            + '</div>')

def render_home():
    chips = "".join('<span class="chip%s">%s</span>' % (" on" if i == 0 else "", c)
                    for i, c in enumerate(["All", "Music", "Gaming", "News", "Live", "Podcasts"]))
    cards = []
    for vid, title, ch, views, when, dur in VIDEOS:
        cards.append(
            '<ytm-video-with-context-renderer class="card">'
            '<a class="thumb" href="/watch?v=%s"><img src="/thumbs/%s.jpg" alt=""><span class="dur">%s</span></a>'
            '<div class="meta"><div class="chavi"></div><div>'
            '<h3 class="media-item-headline">%s</h3>'
            '<div class="media-item-byline">%s &middot; %s &middot; %s</div>'
            '</div></div></ytm-video-with-context-renderer>'
            % (vid, vid, dur, html.escape(title), html.escape(ch), views, when))
    return (HEAD.format(title="YouTube") + topbar()
            + '<div class="chips">' + chips + '</div>'
            + '<ytm-browse><div class="feed">' + "".join(cards) + '</div></ytm-browse>'
            + bottom_nav("home") + '<script src="/site.js"></script></body></html>')

def render_shorts(sid):
    ids = [x[0] for x in SHORTS]
    i = ids.index(sid)
    _, title, ch = SHORTS[i]
    nxt = SHORTS[(i + 1) % len(SHORTS)][0]
    prev = SHORTS[(i - 1) % len(SHORTS)][0]
    t = html.escape(title)
    c = html.escape(ch)
    body = (
        '<shorts-page data-next="{nxt}" data-prev="{prev}">'
        '<div id="player-shorts-container" class="reel">'
        '<img class="reelimg" src="/thumbs/s{sid}.jpg" alt="">'
        '<div class="reelgrad"></div>'
        '<div class="reeloverlay">'
        '<a class="reelchan" href="/@{c}">@{c}</a>'
        '<yt-shorts-video-title-view-model><h1>{t}</h1></yt-shorts-video-title-view-model>'
        '</div>'
        '<button class="nextbtn" aria-label="Next video"><span>&#9650;</span></button>'
        '</div></shorts-page>'
        '<script src="/site.js"></script><script src="/shorts.js"></script></body></html>'
    ).format(nxt=nxt, prev=prev, sid=sid, c=c, t=t)
    return HEAD.format(title=t + " - YouTube") + body

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, fmt, *a):
        sys.stderr.write("MIRROR %s\n" % (fmt % a))
    def _send(self, code, body, ctype):
        b = body.encode("utf-8") if isinstance(body, str) else body
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(b)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(b)
    def do_GET(self):
        p = self.path.split("?")[0]
        if p in ("/generate_204", "/gen_204"):
            self.send_response(204); self.send_header("Content-Length", "0"); self.end_headers(); return
        if p in ("/", "/index", "/feed/trending"):
            return self._send(200, render_home(), "text/html; charset=utf-8")
        if p == "/shorts":
            return self._send(302, "", "text/html")
        if p.startswith("/shorts/"):
            sid = p[len("/shorts/"):].strip("/")
            if sid in [s[0] for s in SHORTS]:
                return self._send(200, render_shorts(sid), "text/html; charset=utf-8")
            return self._send(404, "not found", "text/plain")
        if p.startswith("/thumbs/") and p.endswith(".jpg"):
            f = os.path.join(ROOT, p.lstrip("/"))
            if os.path.isfile(f):
                with open(f, "rb") as fh:
                    return self._send(200, fh.read(), "image/jpeg")
            return self._send(404, "no thumb", "text/plain")
        if p in ("/site.css", "/site.js", "/shorts.js"):
            f = os.path.join(ROOT, p.lstrip("/"))
            if os.path.isfile(f):
                ct = "text/css" if p.endswith(".css") else "application/javascript"
                with open(f, "rb") as fh:
                    return self._send(200, fh.read(), ct)
        if p.startswith("/watch"):
            return self._send(200, render_home(), "text/html; charset=utf-8")
        return self._send(404, "not found", "text/plain")

if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 443
    ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.load_cert_chain(os.path.join(ROOT, "certs", "leaf.pem"), os.path.join(ROOT, "certs", "leaf.key"))
    srv = ThreadingHTTPServer(("0.0.0.0", port), H)
    srv.daemon_threads = True
    srv.socket = ctx.wrap_socket(srv.socket, server_side=True)
    print("mirror listening on %d" % port, flush=True)
    srv.serve_forever()
