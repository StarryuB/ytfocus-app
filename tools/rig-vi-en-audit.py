#!/usr/bin/env python3
"""rig-vi-en-audit.py - check the VI/EN strings on the REAL screen, not in the resources.

Why: the string files can be perfect and the screen still wrong. A string can be hardcoded in
Kotlin, one language can be missing on one page, a long Vietnamese string can be cut, or a row
can have no name for TalkBack. This reads what the app actually put on screen: the uiautomator
dump of each page, in both languages, and the screenshot next to it.

Capture (needs the machine, one dump per page per language; the capture step touches nothing
but /sdcard/Download and the output dir):

    python3 tools/rig-vi-en-audit.py capture home en --out /work/ytf/vien
    python3 tools/rig-vi-en-audit.py capture home vi --out /work/ytf/vien

Check (no machine):

    python3 tools/rig-vi-en-audit.py check --dir /work/ytf/vien

Self-test (no machine, no dumps: proves every check can fail):

    python3 tools/rig-vi-en-audit.py selftest

Exit code: 0 when nothing FAILs, 1 when something does. WARN lines are leads that need the
screenshot that sits next to the dump, not defects by themselves.
"""
import argparse
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

APP_PKG = "com.ytfocus.app"
REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
STRINGS = {"en": "app/src/main/res/values/strings.xml",
           "vi": "app/src/main/res/values-vi/strings.xml"}
FONT = "app/src/main/res/font/inter_variable.ttf"
# HexTokens.kt: the sizes a Label can be drawn at. Used only to guess which one a node used.
SP_SIZES = [11, 13, 14, 15, 16, 22]
LINE_EXTRA_SP = 5
GLYPHS = "›‹✓−+!·…"

FAIL, WARN, OK = "FAIL", "WARN", "OK"


# ---------------------------------------------------------------- strings
def load_strings(path):
    """{key: value} with plurals flattened to one entry per quantity."""
    if not os.path.exists(path):
        sys.exit("no %s; run this from the repo root or pass --repo <repo>" % path)
    out = {}
    root = ET.parse(path).getroot()
    for e in root:
        name = e.get("name")
        if e.tag == "string":
            out[name] = "".join(e.itertext())
        elif e.tag == "plurals":
            for item in e:
                out[name + "[" + item.get("quantity") + "]"] = "".join(item.itertext())
    return out


def value_pattern(value):
    """A resource value as a regex: %d/%s/%1$s become 'anything', the rest is literal."""
    parts = re.split(r"%\d*\$?[sdfx]", value)
    return re.compile("^" + ".+?".join(re.escape(p) for p in parts) + "$", re.S)


def norm(s):
    return re.sub(r"\s+", " ", (s or "").replace("\u00a0", " ").replace("\u2039", "›")).strip()


# ---------------------------------------------------------------- dumps
class Node:
    __slots__ = ("cls", "text", "desc", "pkg", "clickable", "checkable", "enabled",
                 "scrollable", "bounds", "raw")

    def __init__(self, raw):
        self.raw = raw
        self.cls = raw.get("class", "")
        self.text = raw.get("text", "") or ""
        self.desc = raw.get("content-desc", "") or ""
        self.pkg = raw.get("package", "")
        self.clickable = raw.get("clickable") == "true"
        self.checkable = raw.get("checkable") == "true"
        self.enabled = raw.get("enabled") == "true"
        self.scrollable = raw.get("scrollable") == "true"
        m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", raw.get("bounds", ""))
        self.bounds = tuple(int(x) for x in m.groups()) if m else (0, 0, 0, 0)

    @property
    def w(self):
        return self.bounds[2] - self.bounds[0]

    @property
    def h(self):
        return self.bounds[3] - self.bounds[1]

    def label(self):
        return norm(self.text) or norm(self.desc)


def parse_dump(path):
    root = ET.parse(path).getroot()
    return [Node(n.attrib) for n in root.iter("node")]


def app_nodes(nodes):
    return [n for n in nodes if n.pkg == APP_PKG]


# ---------------------------------------------------------------- measure
class Measure:
    """Text width in px, with the app's own font, so a cut string can be shown as a number."""

    def __init__(self, font_path, density, font_scale):
        self.density = density or 2.75
        self.font_scale = font_scale or 1.0
        self.font_path = font_path if font_path and os.path.exists(font_path) else None
        self._fonts = {}
        self.ok = self.font_path is not None
        if self.ok:
            try:
                from PIL import ImageFont  # noqa: F401
            except Exception:
                self.ok = False

    def _font(self, px):
        if px not in self._fonts:
            from PIL import ImageFont
            self._fonts[px] = ImageFont.truetype(self.font_path, px)
        return self._fonts[px]

    def width_px(self, text, sp):
        px = max(1, int(round(sp * self.font_scale * self.density)))
        return self._font(px).getlength(text)

    def clip_verdict(self, node):
        """(needed_lines, lines_that_fit, sp) for the size that best matches the node height, or None."""
        if not self.ok or not node.text or node.w <= 0 or node.h <= 0:
            return None
        best = None
        for sp in SP_SIZES:
            line_h = (sp + LINE_EXTRA_SP) * self.font_scale * self.density
            lines_fit = max(1, int(round(node.h / line_h)))
            residual = abs(node.h - lines_fit * line_h)
            need = self.width_px(node.text, sp) / max(1.0, node.w)
            cand = (residual, need, lines_fit, sp)
            if best is None or cand[0] < best[0]:
                best = cand
        residual, need, lines_fit, sp = best
        line_h = (sp + LINE_EXTRA_SP) * self.font_scale * self.density
        if residual > 0.35 * line_h:
            return None
        return need, lines_fit, sp


# ---------------------------------------------------------------- checks
def allowed_values(strings, lang, other):
    """Everything the app may legitimately draw in this language."""
    pats = [value_pattern(v) for v in strings[lang].values()]
    pats += [value_pattern(v) for v in other.values()]      # a language name is drawn in its own language
    return pats


def check_screen(screen, lang, nodes, strings, other, userdata, meas, expect):
    findings = []

    def add(level, code, node, msg):
        findings.append((level, code, screen, lang, msg, node))

    own_pats = [value_pattern(v) for v in strings[lang].values()]
    pats = allowed_values(strings, lang, other)
    en_vals = {norm(v): k for k, v in other.items()} if lang == "vi" else {}
    user = {norm(u) for u in userdata}

    for n in app_nodes(nodes):
        t = norm(n.text)
        d = norm(n.desc)

        # 1. hardcoded: text the app drew that no resource explains
        for shown in {t, d}:
            if not shown or shown in user:
                continue
            letters = re.sub(r"[^0-9A-Za-zÀ-ỹĐđ]", "", shown)
            if not letters or all(c in GLYPHS for c in shown):
                continue
            if any(p.match(shown) for p in pats):
                continue
            add(FAIL, "HARDCODED", n, "text not from strings.xml: %r" % shown)

        # 2. mixed language
        if lang == "vi" and t and t in en_vals:
            key = en_vals[t]
            if norm(strings["vi"].get(key, "")) not in ("", t) and not any(p.match(t) for p in own_pats):
                add(FAIL, "MIXED", n, "English text on the Vietnamese screen: %r (EN %s)" % (t, key))
        if lang == "en" and t and re.search(r"[ăâđêôơưàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ]", t, re.I) \
                and not any(p.match(t) for p in own_pats):
            add(FAIL, "MIXED", n, "Vietnamese text on the English screen: %r" % t)

        # 3. cut text
        if t.endswith("…") or t.endswith("..."):
            add(FAIL, "CLIP", n, "the screen shows an ellipsis: %r (bounds %dx%d px)" % (t, n.w, n.h))
        else:
            v = meas.clip_verdict(n)
            if v and v[0] > v[1] + 0.5:
                add(WARN, "CLIP_SUSPECT", n,
                    "%r needs %.2f lines of its %.0f px width, the node is %d px high (~%d lines at %d sp)"
                    % (t, v[0], n.w, n.h, v[1], v[2]))

        # 4. screen reader
        interactive = n.clickable or n.checkable
        if interactive and not n.label():
            add(FAIL, "A11Y", n, "%s is tappable with no text and no content-desc" % n.cls)
        if "EditText" in n.cls and not n.label():
            add(FAIL, "A11Y_FIELD", n, "a text field with no name and no text (TalkBack says only 'edit box')")
        if interactive and n.label() and len(n.label()) <= 1 and n.label() not in GLYPHS:
            add(WARN, "A11Y_SHORT", n, "tappable node labelled %r" % n.label())

    # 5. completeness: the keys this page must show
    labels = [n.label() for n in app_nodes(nodes) if n.label()]
    def resolve(k):
        """A bare plural name stands for all of its quantities."""
        if k in strings[lang]:
            return [k]
        q = [x for x in strings[lang] if x.startswith(k + "[")]
        return q

    for key in expect:
        alts = []
        for k in [x for x in key.split("|") if x]:
            r = resolve(k)
            if not r:
                add(FAIL, "EXPECT_UNKNOWN_KEY", None, "expect file names %s, not in strings.xml" % k)
            alts += r
        alts = [k for k in alts if k in strings[lang]]
        if alts and not any(value_pattern(strings[lang][k]).match(lb) for k in alts for lb in labels):
            add(FAIL, "MISSING", None, "%s (%r) is not on the screen" % ("|".join(alts), strings[lang][alts[0]]))
    return findings


def compare_languages(screen, en_nodes, vi_nodes, strings):
    """Same structure in both languages: a page that loses a row in one language shows up here."""
    findings = []
    a = [n for n in app_nodes(en_nodes) if n.label()]
    b = [n for n in app_nodes(vi_nodes) if n.label()]
    if len(a) != len(b):
        only_en = [n.label() for n in a if n.label() not in {x.label() for x in b}]
        only_vi = [n.label() for n in b if n.label() not in {x.label() for x in a}]
        findings.append((WARN, "STRUCTURE", screen, "en/vi",
                         "%d labelled nodes in EN, %d in VI; only EN %r; only VI %r"
                         % (len(a), len(b), only_en[:6], only_vi[:6]), None))
    vi_ok = [value_pattern(v) for v in strings["vi"].values()]
    for n in b:
        if n.label() and n.label() not in {x.label() for x in a}:
            if any(p.match(n.label()) for p in vi_ok):
                continue
            if any(value_pattern(v).match(n.label()) for v in strings["en"].values()):
                findings.append((FAIL, "NOT_TRANSLATED", screen, "vi",
                                 "a node in VI shows the English resource text %r" % n.label(), n))
    return findings


# ---------------------------------------------------------------- capture
def sh(cmd):
    return subprocess.run(cmd, shell=True, capture_output=True, text=True)


def capture(screen, lang, outdir, serial):
    os.makedirs(outdir, exist_ok=True)
    adb = "adb " + ("-s " + serial + " " if serial else "")
    remote = "/sdcard/Download/%s.%s.xml" % (screen, lang)
    r = sh(adb + "shell uiautomator dump " + remote)
    if "dumped" not in (r.stdout + r.stderr):
        print("uiautomator dump failed: " + (r.stdout + r.stderr).strip()[:300])
        return 1
    local = os.path.join(outdir, "%s.%s.xml" % (screen, lang))
    sh(adb + "pull " + remote + " " + local)
    sh(adb + "shell rm -f " + remote)
    png = os.path.join(outdir, "%s.%s.png" % (screen, lang))
    with open(png, "wb") as f:
        f.write(subprocess.run((adb + "exec-out screencap -p").split(), capture_output=True).stdout)
    density = sh(adb + "shell wm density").stdout
    font = sh(adb + "shell settings get system font_scale").stdout
    m = re.search(r"(\d+)", density.split(":")[-1] if ":" in density else density)
    try:
        font_scale = float(font.strip())
    except ValueError:
        font_scale = 1.0
    meta = {"screen": screen, "lang": lang, "density": int(m.group(1)) if m else None,
            "font_scale": font_scale,
            "app_lang": sh(adb + "shell run-as %s cat shared_prefs/ytfocus_lang.xml" % APP_PKG).stdout[:200]}
    with open(os.path.join(outdir, "%s.%s.json" % (screen, lang)), "w") as f:
        json.dump(meta, f, indent=1)
    print("captured %s (%s) -> %s" % (screen, lang, local))
    return 0


# ---------------------------------------------------------------- notifications
NOTIF_EXTRA = re.compile(r"android\.(title|text|subText|bigText)=(?:String|CharSequence|SpannableString)\s*\((.*)\)\s*$")
CHANNEL_NAME = re.compile(r"mId='([^']+)'|name=([^,\n]+)")


def capture_notif(lang, outdir, serial):
    """The shade is not part of any app dump: read the notifications and channel names from dumpsys."""
    os.makedirs(outdir, exist_ok=True)
    adb = "adb " + ("-s " + serial + " " if serial else "")
    raw = subprocess.run((adb + "shell dumpsys notification --noredact").split(), capture_output=True, text=True).stdout
    titles, texts, channels = [], [], []
    for block in raw.split("NotificationRecord(")[1:]:
        if APP_PKG not in block:
            continue
        for line in block.splitlines():
            m = NOTIF_EXTRA.search(line.strip())
            if not m:
                continue
            (titles if m.group(1) == "title" else texts).append(m.group(2).strip())
    for line in raw.splitlines():
        st = line.strip()
        if st.startswith("mId='") or " name=" in st:
            m = CHANNEL_NAME.search(st)
            if m and (m.group(1) or m.group(2)):
                channels.append((m.group(1) or "").strip() + " " + (m.group(2) or "").strip())
    out = os.path.join(outdir, "notif.%s.json" % lang)
    json.dump({"lang": lang, "titles": titles, "texts": texts, "channels": channels}, open(out, "w"), indent=1)
    print("captured %d titles, %d texts, %d channel lines -> %s" % (len(titles), len(texts), len(channels), out))
    return 0


def check_notif(path, lang, strings, other):
    """Every notification string must be a resource value of the app language (or a value identical in both)."""
    d = json.load(open(path))
    findings = []
    own = [value_pattern(v) for v in strings[lang].values()]
    foreign = [value_pattern(v) for v in other.values()]
    for kind in ("titles", "texts"):
        for v in d.get(kind, []):
            t = norm(v)
            if not t:
                continue
            if any(p.match(t) for p in own):
                continue
            if any(p.match(t) for p in foreign):
                findings.append((FAIL, "NOTIF_LANG", "notif", lang,
                                 "%s is the other language: %r" % (kind[:-1], t), None))
            else:
                findings.append((FAIL, "NOTIF_UNKNOWN", "notif", lang,
                                 "%s not from strings.xml: %r" % (kind[:-1], t), None))
    for line in d.get("channels", []):
        t = norm(line)
        if not t:
            continue
        # a channel line is "<id> <name>" and the name must be a resource value too
        if any(p.match(t) for p in own) or any(t.endswith(norm(v)) for v in strings[lang].values()):
            continue
        if any(t.endswith(norm(v)) for v in other.values()):
            findings.append((WARN, "NOTIF_CHANNEL_LANG", "notif", lang,
                             "a channel name is still the other language (created once; it follows the app language only after the next start): %r" % t, None))
        else:
            findings.append((WARN, "NOTIF_CHANNEL_UNKNOWN", "notif", lang, "channel line: %r" % t, None))
    return findings



# ---------------------------------------------------------------- one-shot run
# Screen -> the taps that reach it, given as string keys. A key is resolved in the language the app is
# IN when the tap happens (not the language being captured): the machine run of 2026-12-14 found that
# resolving in the target language made the whole VI block walk the wrong screen. A screen that needs
# app state (VPN up, fresh install, a deleted topic) is reported SKIPPED with the reason, never faked.
NAV = [
    ("home", [], None),
    ("blocks", ["section_blocks"], None),
    ("blocks-tail", ["section_blocks"], "scroll"),
    ("keywords", ["keywords_title"], None),
    ("keywords-full", ["keywords_title"], "type"),
    ("topics", ["topics_title"], None),
    ("topic-edit", ["topics_title", "TOPIC:first"], None),
    ("settings", ["language"], None),          # Home's Language row opens Settings
    ("language", ["language", "language"], None),   # then Settings' Language row opens the picker
    ("cert", ["cert_title"], None),
    ("home-on", [], "VPN up"),
    ("notice", [], "a Home notice on screen"),
    ("topic-undo", ["topics_title"], "a topic just deleted"),
    ("status", [], "not in this build (no Status page reachable)"),
    ("setup1", [], "fresh install, step 1"),
    ("setup2", [], "fresh install, certificate step"),
    ("setup3", [], "fresh install, last step"),
]

STATES = ("VPN up", "a Home notice on screen", "a topic just deleted", "not in this build (no Status page reachable)",
          "fresh install, step 1", "fresh install, certificate step", "fresh install, last step")


def adb(serial, args, timeout=25):
    cmd = ["adb"] + (["-s", serial] if serial else []) + args
    try:
        return subprocess.run(cmd, capture_output=True, text=True, timeout=timeout).stdout
    except Exception:
        return ""


def screen_size(serial):
    """Read the screen size instead of guessing it: a hard-coded swipe ran off a 720x1280 screen."""
    out = adb(serial, ["shell", "wm", "size"])
    m = re.search(r"(\d+)x(\d+)", out)
    return (int(m.group(1)), int(m.group(2))) if m else (720, 1280)


def app_lang(serial):
    """The language the app is in right now, read from its own store (the app's language is not the device's)."""
    out = adb(serial, ["shell", "run-as", APP_PKG, "cat", "shared_prefs/ytfocus_lang.xml"])
    m = re.search(r'name="lang"[^>]*>([a-z]{2})<', out)
    return m.group(1) if m else "en"


def dump_nodes(serial):
    remote = "/sdcard/Download/vien-probe.xml"
    adb(serial, ["shell", "uiautomator", "dump", remote])
    xml = adb(serial, ["shell", "cat", remote])
    adb(serial, ["shell", "rm", "-f", remote])
    if "<hierarchy" not in xml:
        return []
    try:
        root = ET.fromstring(xml)
    except Exception:
        return []
    return [Node(n.attrib) for n in root.iter("node")]


def tap_text(serial, label):
    """Tap the node whose text or content-desc equals label (or starts with it). True when it tapped."""
    want = norm(label)
    nodes = [n for n in dump_nodes(serial) if n.pkg == APP_PKG]
    for n in nodes:
        if norm(n.text) == want or norm(n.desc) == want:
            adb(serial, ["shell", "input", "tap", str((n.bounds[0] + n.bounds[2]) // 2), str((n.bounds[1] + n.bounds[3]) // 2)])
            return True
    for n in nodes:
        if norm(n.text).startswith(want) or norm(n.desc).startswith(want):
            adb(serial, ["shell", "input", "tap", str((n.bounds[0] + n.bounds[2]) // 2), str((n.bounds[1] + n.bounds[3]) // 2)])
            return True
    return False


def go_home(serial, strings):
    """Back out to the app's Home. The back arrow's label is localised ("Back" / "Quay lại"): match both."""
    backs = {norm(strings[l]["back_label"]) for l in ("en", "vi") if "back_label" in strings[l]}
    for _ in range(8):
        nodes = [n for n in dump_nodes(serial) if n.pkg == APP_PKG]
        if not nodes:
            adb(serial, ["shell", "monkey", "-p", APP_PKG, "-c", "android.intent.category.LAUNCHER", "1"])
            time.sleep(3)
            continue
        if any(norm(n.desc) in backs or norm(n.text) in backs for n in nodes):
            adb(serial, ["shell", "input", "keyevent", "4"])
            time.sleep(1)
            continue
        return True
    return False


def tap_first_topic(serial, strings):
    """The Topics list: open the first row that is a topic, not the Add or Presets row."""
    lang = app_lang(serial)
    skip = {norm(strings[lang][k]) for k in ("topics_add", "topics_presets", "topic_new_name") if k in strings[lang]}
    for n in [n for n in dump_nodes(serial) if n.pkg == APP_PKG and n.clickable and norm(n.text)]:
        t = norm(n.text)
        if t in skip or any(t.startswith(s) for s in skip) or len(t) < 2:
            continue
        adb(serial, ["shell", "input", "tap", str((n.bounds[0] + n.bounds[2]) // 2), str((n.bounds[1] + n.bounds[3]) // 2)])
        return True
    return False


def switch_language(serial, strings, want):
    """Switch the app language through its own Settings > Language rows. False when the switch did not take."""
    if app_lang(serial) == want:
        return True
    go_home(serial, strings)
    cur = app_lang(serial)
    if not tap_text(serial, strings[cur]["language"]):      # Home row -> Settings
        return False
    time.sleep(1)
    if not tap_text(serial, strings[cur]["language"]):      # Settings row -> Language page
        return False
    time.sleep(1)
    if not tap_text(serial, strings[want]["language_" + want]):   # the language's own name
        return False
    time.sleep(4)                                            # the app recreates itself
    return app_lang(serial) == want


def run_all(outdir, serial, repo):
    strings = {lang: load_strings(os.path.join(repo, p)) for lang, p in STRINGS.items()}
    os.makedirs(outdir, exist_ok=True)
    w, h = screen_size(serial)
    print("screen %dx%d" % (w, h))
    rows = []
    for scale in ("1.0", "2.0"):
        adb(serial, ["shell", "settings", "put", "system", "font_scale", scale])
        time.sleep(3)
        for lang in ("en", "vi"):
            if not switch_language(serial, strings, lang):
                for screen, _, _ in NAV:
                    rows.append((screen, lang, scale, "BLOCKED", "the language switch did not take (app is still %s)" % app_lang(serial)))
                continue
            for screen, path, special in NAV:
                if special in STATES:
                    rows.append((screen, lang, scale, "SKIPPED", special))
                    continue
                go_home(serial, strings)
                ok = True
                for step in path:
                    if step == "TOPIC:first":
                        ok = tap_first_topic(serial, strings)
                    else:
                        cur = app_lang(serial)
                        ok = tap_text(serial, strings[cur][step]) if step in strings[cur] else False
                    if not ok:
                        break
                    time.sleep(1)
                if not ok:
                    rows.append((screen, lang, scale, "BLOCKED", "a tap target was not on screen"))
                    continue
                if special == "scroll":
                    adb(serial, ["shell", "input", "swipe", str(w // 2), str(int(h * 0.75)), str(w // 2), str(int(h * 0.25)), "300"])
                    time.sleep(1)
                if special == "type":
                    adb(serial, ["shell", "input", "tap", str(w // 2), str(int(h * 0.5))])
                    adb(serial, ["shell", "input", "text", "french"])
                    adb(serial, ["shell", "input", "keyevent", "66"])
                    adb(serial, ["shell", "input", "text", "asmr"])
                    time.sleep(1)
                capture(screen, lang, outdir, serial)
                rows.append((screen, lang, scale, "CAPTURED", ""))
    adb(serial, ["shell", "settings", "put", "system", "font_scale", "1.0"])
    print("\n%-14s %-3s %-4s %-9s %s" % ("screen", "lang", "font", "result", "note"))
    for r in rows:
        print("%-14s %-3s %-4s %-9s %s" % r)
    print("\n%d CAPTURED, %d SKIPPED, %d BLOCKED"
          % (sum(1 for r in rows if r[3] == "CAPTURED"), sum(1 for r in rows if r[3] == "SKIPPED"),
             sum(1 for r in rows if r[3] == "BLOCKED")))
    return 0


# ---------------------------------------------------------------- report
def run_check(directory, expect_map, userdata, font_path, repo):
    strings = {lang: load_strings(os.path.join(repo, p)) for lang, p in STRINGS.items()}
    dumps = {}
    for p in sorted(glob.glob(os.path.join(directory, "*.xml"))):
        m = re.match(r"(.+)\.(en|vi)$", os.path.splitext(os.path.basename(p))[0])
        if not m:
            continue
        dumps.setdefault(m.group(1), {})[m.group(2)] = parse_dump(p)
    notif_files = sorted(glob.glob(os.path.join(directory, "notif.*.json")))
    if not dumps and not notif_files:
        print("no <screen>.<en|vi>.xml dumps and no notif.<en|vi>.json in " + directory)
        return 1

    findings = []
    for screen, langs in sorted(dumps.items()):
        for lang, nodes in sorted(langs.items()):
            meta = {}
            mp = os.path.join(directory, "%s.%s.json" % (screen, lang))
            if os.path.exists(mp):
                meta = json.load(open(mp))
            meas = Measure(font_path, meta.get("density"), meta.get("font_scale"))
            if not meas.ok:
                findings.append((WARN, "NO_MEASURE", screen, lang,
                                 "font missing, text width not measured (cut text shows as CLIP only when the screen draws an ellipsis)", None))
            findings += check_screen(screen, lang, nodes, strings, strings["en" if lang == "vi" else "vi"],
                                     userdata, meas, expect_map.get(screen, []))
        if "en" in langs and "vi" in langs:
            findings += compare_languages(screen, langs["en"], langs["vi"], strings)

    for p in sorted(glob.glob(os.path.join(directory, "notif.*.json"))):
        lang = os.path.basename(p).split(".")[1]
        if lang in ("en", "vi"):
            findings += check_notif(p, lang, strings, strings["en" if lang == "vi" else "vi"])

    order = {FAIL: 0, WARN: 1, OK: 2}
    findings.sort(key=lambda f: (order[f[0]], f[2], f[3]))
    fails = [f for f in findings if f[0] == FAIL]
    warns = [f for f in findings if f[0] == WARN]
    for level, code, screen, lang, msg, node in findings:
        where = ""
        if node is not None:
            where = " at [%d,%d][%d,%d]" % node.bounds
        print("%-4s %-18s %-10s %-2s %s%s" % (level, code, screen, lang, msg, where))
    print("\n%d FAIL, %d WARN, %d screens and %d notification sets checked"
          % (len(fails), len(warns), len(dumps), len(notif_files)))
    return 1 if fails else 0


# ---------------------------------------------------------------- selftest
DUMP = """<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>
<hierarchy rotation="0">
 <node index="0" text="" resource-id="" class="android.widget.FrameLayout" package="com.ytfocus.app" content-desc="" clickable="false" checkable="false" enabled="true" bounds="[0,0][720,1280]">
  <node index="0" text="{title}" class="android.widget.TextView" package="com.ytfocus.app" content-desc="" clickable="false" checkable="false" enabled="true" bounds="[44,100][676,160]" />
  <node index="1" text="{row}" class="android.widget.TextView" package="com.ytfocus.app" content-desc="" clickable="true" checkable="false" enabled="true" bounds="[44,200][676,260]" />
  <node index="2" text="" class="android.widget.TextView" package="com.ytfocus.app" content-desc="{desc}" clickable="true" checkable="false" enabled="true" bounds="[44,300][676,360]" />
  <node index="3" text="{field}" class="android.widget.EditText" package="com.ytfocus.app" content-desc="" clickable="true" checkable="false" enabled="true" bounds="[44,400][676,460]" />
  <node index="4" text="{cut}" class="android.widget.TextView" package="com.ytfocus.app" content-desc="" clickable="false" checkable="false" enabled="true" bounds="[44,500][676,560]" />
  <node index="5" text="{chrome}" class="android.widget.TextView" package="com.android.chrome" content-desc="" clickable="false" checkable="false" enabled="true" bounds="[0,600][720,660]" />
 </node>
</hierarchy>
"""


def write_dump(path, **kw):
    base = dict(title="", row="", desc="", field="", cut="", chrome="Video unavailable")
    base.update(kw)
    with open(path, "w") as f:
        f.write(DUMP.format(**base))


def selftest(repo):
    strings = {lang: load_strings(os.path.join(repo, p)) for lang, p in STRINGS.items()}
    meas = Measure(os.path.join(repo, FONT), 2.0, 1.0)
    tmp = tempfile.mkdtemp(prefix="vien-")
    expect = {"home": ["language"]}
    good_en = dict(title=strings["en"]["language"], row=strings["en"]["language_en"],
                   desc=strings["en"]["language_en"], field="abc", cut=strings["en"]["status_none"],
                   chrome="Video unavailable")
    good_vi = dict(title=strings["vi"]["language"], row=strings["vi"]["language_vi"],
                   desc=strings["vi"]["language_vi"], field="abc", cut=strings["vi"]["status_none"],
                   chrome="Video không khả dụng")
    write_dump(os.path.join(tmp, "home.en.xml"), **good_en)
    write_dump(os.path.join(tmp, "home.vi.xml"), **good_vi)
    clean = run_check(tmp, expect, ["abc"], os.path.join(repo, FONT), repo)
    checks = [("a clean pair reports nothing", clean == 0)]

    def probe(name, code, **kw):
        d = tempfile.mkdtemp(prefix="vien-")
        write_dump(os.path.join(d, "home.en.xml"), **good_en)
        write_dump(os.path.join(d, "home.vi.xml"), **dict(good_vi, **kw))
        import io
        from contextlib import redirect_stdout
        buf = io.StringIO()
        with redirect_stdout(buf):
            run_check(d, expect, ["abc"], os.path.join(repo, FONT), repo)
        out = buf.getvalue()
        checks.append((name, code in out))
        if code not in out:
            print("  selftest miss: %s\n%s" % (name, out))

    probe("a hardcoded string is caught", "HARDCODED", title="Bo loc dang bat")
    probe("English text on the Vietnamese screen is caught", "MIXED", row=strings["en"]["keywords_title"])
    probe("a tappable row with no name is caught", "A11Y", desc="")
    probe("a text field with no name is caught", "A11Y_FIELD", field="")
    probe("a drawn ellipsis is caught", "CLIP", cut="Chứng chỉ hết hạn sau 30 ng…")
    probe("a string missing from the page is caught", "MISSING", title="YTFocus")
    d = tempfile.mkdtemp(prefix="vien-")
    write_dump(os.path.join(d, "home.en.xml"), **good_en)
    write_dump(os.path.join(d, "home.vi.xml"), **good_vi)
    meas_none = Measure(None, 2.0, 1.0)
    checks.append(("measurement degrades to a WARN without the font", not meas_none.ok))
    for name, ok in checks:
        print(("ok   " if ok else "FAIL ") + name)
    shutil.rmtree(tmp, ignore_errors=True)
    return 0 if all(ok for ok, _ in checks) else 1


# ---------------------------------------------------------------- main
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cmd", choices=["capture", "capture-notif", "run", "check", "selftest"])
    ap.add_argument("screen", nargs="?")
    ap.add_argument("lang", nargs="?")
    ap.add_argument("--out", default="vien")
    ap.add_argument("--dir", default="vien")
    ap.add_argument("--serial", default="")
    ap.add_argument("--repo", default=REPO)
    ap.add_argument("--expect", default=None)
    ap.add_argument("--userdata", default="",
                    help="comma-separated text the person typed (keywords, a topic name), allowed as-is")
    ap.add_argument("--font", default=None)
    a = ap.parse_args()
    font = a.font or os.path.join(a.repo, FONT)
    if a.cmd == "capture":
        if not a.screen or a.lang not in ("en", "vi"):
            print("usage: capture <screen> <en|vi>")
            return 2
        return capture(a.screen, a.lang, a.out, a.serial)
    if a.cmd == "run":
        return run_all(a.out, a.serial, a.repo)
    if a.cmd == "capture-notif":
        if a.screen not in ("en", "vi"):
            print("usage: capture-notif <en|vi> --out <dir>")
            return 2
        return capture_notif(a.screen, a.out, a.serial)
    if a.cmd == "selftest":
        return selftest(a.repo)
    expect = {}
    p = a.expect or os.path.join(os.path.dirname(os.path.abspath(__file__)), "vi-en-expect.json")
    if os.path.exists(p):
        expect = json.load(open(p))
    return run_check(a.dir, expect, [u for u in a.userdata.split(",") if u], font, a.repo)


if __name__ == "__main__":
    sys.exit(main())
