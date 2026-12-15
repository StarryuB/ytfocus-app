#!/usr/bin/env python3
"""Serves the captured shell + the injected copies. The pages link to absolute /shorts/<X>, so the
filter state is taken from the Referer (/on/ or /off/) and the page is served from that copy."""
import os, re, sys, urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ROOT = os.path.dirname(os.path.abspath(__file__))
SITE = os.path.join(ROOT, "site")
INJ = os.path.join(ROOT, "injected")
CT = {".html": "text/html; charset=utf-8", ".jpg": "image/jpeg", ".png": "image/png",
      ".css": "text/css", ".js": "application/javascript"}

def send_file(h, path, mode=None):
    if not os.path.isfile(path):
        h.send_error(404, "no such file"); return
    with open(path, "rb") as f:
        b = f.read()
    h.send_response(200)
    h.send_header("Content-Type", CT.get(os.path.splitext(path)[1].lower(), "application/octet-stream"))
    h.send_header("Content-Length", str(len(b)))
    h.send_header("Cache-Control", "no-store")
    if mode:
        h.send_header("Set-Cookie", "ytf_mode=%s; Path=/" % mode)
    h.end_headers()
    h.wfile.write(b)

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, fmt, *a):
        sys.stderr.write("SERVE %s\n" % (fmt % a))
    def do_GET(self):
        p = urllib.parse.urlparse(self.path).path
        ref = self.headers.get("Referer") or ""
        # the pages link to absolute /shorts/<X>, so the mode has to survive that hop: the Referer
        # only carries "/on/" on the first hop, then the cookie keeps the state for the rest.
        if "/on/" in ref:
            mode = "on"
        elif "/off/" in ref:
            mode = "off"
        else:
            c = re.search(r"ytf_mode=(on|off)", self.headers.get("Cookie") or "")
            mode = c.group(1) if c else "off"
        m2 = re.match(r"^/(on|off)/shorts/([A-Za-z])", p)
        if m2:
            return send_file(self, os.path.join(INJ, m2.group(1), "shorts_%s.html" % m2.group(2).upper()), m2.group(1))
        if p.startswith("/shorts/"):
            x = p[len("/shorts/"):].strip("/")[:1].upper()
            return send_file(self, os.path.join(INJ, mode, "shorts_%s.html" % x), mode)
        if p.startswith("/thumbs/"):
            return send_file(self, os.path.join(SITE, p.lstrip("/")))
        if p in ("/site.css", "/site.js", "/shorts.js"):
            return send_file(self, os.path.join(SITE, p.lstrip("/")))
        if p.startswith("/on/") or p.startswith("/off/"):
            return send_file(self, os.path.join(INJ, p.lstrip("/")), mode)
        if p in ("/", "/index.html"):
            return send_file(self, os.path.join(INJ, mode, "home.html"), mode)
        return send_file(self, os.path.join(SITE, p.lstrip("/")))

if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8080
    srv = ThreadingHTTPServer(("127.0.0.1", port), H)
    srv.daemon_threads = True
    print("serving on %d" % port, flush=True)
    srv.serve_forever()
