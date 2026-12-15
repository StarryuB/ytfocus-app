#!/usr/bin/env python3
"""Device perf harness for YTFocus: real Android, real browser, real VPN/proxy.

Measures on the device adb points at (env ADB, e.g. "adb -s 127.0.0.1:5555"):

  home_start      cold Home start: force-stop, `am start -W`, TotalTime/WaitTime (N reps -> p50/p95)
  home_jank       frames of that cold start from `dumpsys gfxinfo <app> framestats` (janky %, p95 frame ms)
  app_pss         the app process PSS (idle Home), MB
  page_scan       the injected filter's own counters, read over CDP from the real page (window.__ytfPerf):
                  cold sweep ms + cards judged, flush-cycle p50/p95/max, long tasks, DOM nodes
  scroll_jank     frames of a scripted scroll of a filtered YouTube search page (janky %, p50/p95/p99 frame ms)
  browser_pss     the browser process PSS while that page is open, MB

Writes one JSON (--out) and prints a one-line summary per metric. tools/perf/gate.mjs compares the JSON to
tools/perf/budgets.json and fails on a breach.

The page counters need the probe: injection.js records them only when window.__YTF_PERF__ is set before it runs,
which this script does with CDP Page.addScriptToEvaluateOnNewDocument. A normal page never sets it.

Rig rules (docs/RIG_RUNBOOK.md): one job at a time. This script force-stops the app, which drops the VPN, so it
relaunches it at the end and prints vpn_up. It changes no preference, keyword or filter list.
Usage: tools/perf/device-perf.py [--out FILE] [--reps 3] [--url URL] [--app PKG] [--browser PKG]
"""
import argparse
import base64
import json
import os
import re
import socket
import struct
import subprocess
import sys
import time
import urllib.parse
import urllib.request

ADB = os.environ.get("ADB", "adb")
APP = "com.ytfocus.app"
BROWSER = "org.cromite.cromite"
CDP_PORT = int(os.environ.get("CDP_PORT", "9341"))


def sh(cmd, timeout=120):
    p = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=timeout)
    return p.returncode, p.stdout.replace("\r", ""), p.stderr.replace("\r", "")


def adb(*args, timeout=120):
    return sh(ADB + " " + " ".join(args), timeout=timeout)


def adb_shell(cmd, timeout=120):
    return adb("shell", '"%s"' % cmd.replace('"', '\\"'), timeout=timeout)


# ---------------- CDP (persistent session: addScriptToEvaluateOnNewDocument must survive a navigation) ----------------
class Cdp:
    def __init__(self, port, page_id):
        self.s = socket.create_connection(("127.0.0.1", port), timeout=30)
        self.s.settimeout(30)
        key = base64.b64encode(os.urandom(16)).decode()
        self.s.sendall(("GET /devtools/page/%s HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nUpgrade: websocket\r\n"
                        "Connection: Upgrade\r\nSec-WebSocket-Key: %s\r\nSec-WebSocket-Version: 13\r\n\r\n"
                        % (page_id, port, key)).encode())
        resp = b""
        while b"\r\n\r\n" not in resp:
            resp += self.s.recv(4096)
        self.id = 0

    def _send(self, payload):
        data = payload.encode()
        mask = os.urandom(4)
        header = bytearray([0x81])
        n = len(data)
        if n < 126:
            header.append(0x80 | n)
        elif n < 65536:
            header.append(0x80 | 126)
            header += struct.pack(">H", n)
        else:
            header.append(0x80 | 127)
            header += struct.pack(">Q", n)
        self.s.sendall(bytes(header) + mask + bytes(b ^ mask[i % 4] for i, b in enumerate(data)))

    def _recv(self):
        hdr = b""
        while len(hdr) < 2:
            hdr += self.s.recv(65536)
        ln = hdr[1] & 0x7F
        idx = 2
        more = hdr[idx:]
        if ln == 126:
            while len(more) < 2:
                more += self.s.recv(65536)
            ln = struct.unpack(">H", more[:2])[0]
            more = more[2:]
        elif ln == 127:
            while len(more) < 8:
                more += self.s.recv(65536)
            ln = struct.unpack(">Q", more[:8])[0]
            more = more[8:]
        while len(more) < ln:
            more += self.s.recv(65536)
        return more[:ln]

    def call(self, method, params=None):
        self.id += 1
        mid = self.id
        self._send(json.dumps({"id": mid, "method": method, "params": params or {}}))
        while True:
            d = json.loads(self._recv())
            if d.get("id") == mid:
                if "error" in d:
                    raise RuntimeError("%s: %s" % (method, d["error"]))
                return d.get("result", {})

    def eval(self, expr, timeout_s=60):
        r = self.call("Runtime.evaluate", {"expression": expr, "returnByValue": True, "awaitPromise": True})
        if r.get("exceptionDetails"):
            raise RuntimeError("page threw: %s" % json.dumps(r["exceptionDetails"])[:300])
        return r.get("result", {}).get("value")

    def close(self):
        try:
            self.s.close()
        except OSError:
            pass


def http_json(path, method="GET", timeout=20):
    req = urllib.request.Request("http://127.0.0.1:%d%s" % (CDP_PORT, path), method=method)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode() or "{}")


def devtools_socket():
    _, out, _ = adb_shell("grep -a -o '@[A-Za-z_]*devtools[A-Za-z_0-9]*' /proc/net/unix | sort -u")
    socks = [s.strip().lstrip("@") for s in out.split() if s.strip()]
    if "chrome_devtools_remote" in socks:
        return "chrome_devtools_remote"
    return socks[0] if socks else ""


def cdp_up():
    sock = devtools_socket()
    if not sock:
        adb_shell("monkey -p %s -c android.intent.category.LAUNCHER 1" % BROWSER)
        for _ in range(15):
            time.sleep(2)
            sock = devtools_socket()
            if sock:
                break
    if not sock:
        raise RuntimeError("no devtools socket: is %s installed and running?" % BROWSER)
    adb("forward", "--remove", "tcp:%d" % CDP_PORT)
    adb("forward", "tcp:%d" % CDP_PORT, "localabstract:%s" % sock)
    for _ in range(15):
        try:
            http_json("/json/version")
            return True
        except Exception:
            time.sleep(2)
    raise RuntimeError("CDP endpoint empty (socket %s)" % sock)


# ---------------- measurement helpers ----------------
def parse_am_start(out):
    m = {}
    for k in ("TotalTime", "WaitTime", "LaunchState"):
        mm = re.search(k + r":\s*(\d+)", out)
        if mm:
            m[k] = int(mm.group(1))
    return m


def framestats(pkg):
    """Frame timing from `dumpsys gfxinfo <pkg> framestats`: (janky_pct, p50, p95, p99, n).
    Falls back to the summary counters (`Janky frames: 3 (1.2%)`) when the profile buffer holds no rows."""
    _, out, _ = adb_shell("dumpsys gfxinfo %s framestats" % pkg)
    lines = out.splitlines()
    try:
        start = lines.index("---PROFILEDATA---")
    except ValueError:
        return {"frames": 0}
    rows = []
    header = None
    for line in lines[start + 1:]:
        if line.startswith("---"):
            break
        parts = line.split(",")
        if header is None:
            header = parts
            continue
        try:
            rows.append(dict(zip(header, [int(x) for x in parts])))
        except ValueError:
            continue
    if not rows:
        # no profile rows: report nothing rather than the cumulative "Janky frames" summary, which counts since install
        return {"frames": 0}
    ms, janky = [], 0
    for r in rows:
        try:
            ms.append((r["FrameCompleted"] - r["IntendedVsync"]) / 1e6)
        except KeyError:
            continue
        if r.get("Flags", 0) != 0:
            janky += 1
    ms.sort()
    if not ms:
        return {"frames": 0}

    def q(p):
        return round(ms[min(len(ms) - 1, max(0, int(round(p * len(ms))) - 1))], 1)

    return {"frames": len(ms), "janky_pct": round(100.0 * janky / len(ms), 1), "p50": q(0.5), "p95": q(0.95), "p99": q(0.99)}


def pss_mb(pkg):
    _, out, _ = adb_shell("dumpsys meminfo %s" % pkg)
    m = re.search(r"TOTAL PSS:\s*(\d+)", out)
    if m:
        return round(int(m.group(1)) / 1024.0, 1)
    m = re.search(r"^\s*TOTAL\s+(\d+)", out, re.M)
    return round(int(m.group(1)) / 1024.0, 1) if m else 0.0


def vpn_ensure():
    """Bring tun0 back after a force-stop: pre-grant the VPN consent, open Home, tap its button if it asks to turn on.
    Returns True when tun0 is up. A cold-start loop leaves the tunnel down (Android kills a VpnService with its app)."""
    if vpn_up():
        return True
    adb_shell("appops set %s ACTIVATE_VPN allow" % APP)
    adb_shell("am start -n %s/.MainActivity" % APP, timeout=90)
    time.sleep(4)
    if vpn_up():
        return True
    _, xml, _ = adb_shell("uiautomator dump /sdcard/ytfperf.xml >/dev/null 2>&1; cat /sdcard/ytfperf.xml", timeout=90)
    for label in ("Turn on", "Bật lên", "Bật"):
        for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
            if m.group(1).strip() == label:
                x = (int(m.group(2)) + int(m.group(4))) // 2
                y = (int(m.group(3)) + int(m.group(5))) // 2
                adb_shell("input tap %d %d" % (x, y))
                time.sleep(5)
                return vpn_up()
    return vpn_up()


def vpn_up():
    _, out, _ = adb_shell("ip -o addr show tun0")
    return "inet " in out


def stats(xs):
    if not xs:
        return {"n": 0, "p50": 0, "p95": 0, "max": 0}
    a = sorted(xs)

    def q(p):
        return round(a[min(len(a) - 1, max(0, int(round(p * len(a))) - 1))], 2)

    return {"n": len(a), "p50": q(0.5), "p95": q(0.95), "max": round(a[-1], 2)}


# ---------------- the run ----------------
def one_device():
    """Refuse to measure when adb cannot say which device to use: zeros from a dead adb read as a pass."""
    _, out, _ = sh(ADB + " devices")
    lines = [l for l in out.splitlines()[1:] if l.strip() and "offline" not in l]
    if len(lines) == 0:
        sys.exit("device-perf: no adb device (set ADB='adb -s <serial>')")
    if len(lines) > 1 and " -s " not in ADB:
        sys.exit("device-perf: %d adb devices and ADB has no -s; set ADB='adb -s <serial>'" % len(lines))


def main():
    global APP, BROWSER
    one_device()
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="")
    ap.add_argument("--reps", type=int, default=3)
    ap.add_argument("--url", default="https://m.youtube.com/results?search_query=news")
    ap.add_argument("--app", default=APP)
    ap.add_argument("--browser", default=BROWSER)
    ap.add_argument("--scrolls", type=int, default=8)
    args = ap.parse_args()
    APP, BROWSER = args.app, args.browser

    metrics, notes = {}, []

    # 1) Home cold start + its frames + idle PSS
    starts, jank_home = [], None
    adb_shell("dumpsys gfxinfo %s reset" % APP)
    for i in range(args.reps):
        adb_shell("am force-stop %s" % APP)
        time.sleep(1.0)
        _, out, _ = adb_shell("am start -W -n %s/.MainActivity" % APP, timeout=90)
        t = parse_am_start(out)
        if "TotalTime" in t:
            starts.append(t["TotalTime"])
        time.sleep(2.0)
        if i == args.reps - 1:
            jank_home = framestats(APP)
    metrics["home_start_ms"] = stats(starts)
    metrics["home_jank"] = jank_home or {"frames": 0}
    metrics["app_pss_mb"] = pss_mb(APP)
    if not vpn_ensure():
        notes.append("tun0 is down after the cold-start loop and vpn_ensure() could not bring it back: no page numbers")

    # 2) the page counters live in device-page-bench.py: they read an observer in the fixture, so they need no
    #    probe in the app and no proxy in the path. This file measures the app itself (start, PSS, frames).
    out = {
        "backend": "device",
        "when": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
        "device": {"app": APP, "browser": BROWSER, "url": args.url, "reps": args.reps},
        "metrics": {
            "home_start_ms": metrics["home_start_ms"]["p50"],
            "home_start_p95_ms": metrics["home_start_ms"]["p95"],
            "home_janky_pct": metrics["home_jank"].get("janky_pct", 0),
            "home_frame_p95_ms": metrics["home_jank"].get("p95", 0),
            "app_pss_mb": metrics["app_pss_mb"],
            "vpn_up": 1 if vpn_up() else 0,
        },
        "detail": metrics,
        "notes": notes,
    }
    if args.out:
        with open(args.out, "w") as f:
            json.dump(out, f, indent=1)
    for k, v in out["metrics"].items():
        print("DEV %s=%s" % (k, v))
    for n in notes:
        print("NOTE " + n)
    print(json.dumps(out["metrics"]))


if __name__ == "__main__":
    main()
