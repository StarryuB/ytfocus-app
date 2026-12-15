#!/usr/bin/env python3
"""Build a synthetic 'raw screenrecord' + marker screenshots to self-test the editor.

It imitates the shape of the real capture (720x1280, dark YouTube-like pages, one
continuous file) and plants three defects at known times so the QA pass has
something true to find: a white reload flash, a frozen stall, a blurred stretch.

  make_sample.py --out /tmp/sample/raw.mp4 --shots /tmp/sample/shots
"""
import argparse, json, os, subprocess
from PIL import Image, ImageDraw, ImageFont, ImageFilter

W, H, FPS = 720, 1280, 12
CAPTURE = (720, 1280)   # what the device writes; --size 540x960 imitates a smaller capture
BG = (15, 15, 15)
CARD = (32, 32, 32)
TEXT = (240, 240, 240)
SUB = (150, 150, 150)

FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FBOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def f(sz, bold=False):
    try:
        return ImageFont.truetype(FBOLD if bold else FONT, sz)
    except OSError:
        return ImageFont.load_default()


HOME8 = ["I Survived 100 Days in Minecraft Hardcore",
         "Building a Minecraft Castle in Survival Mode",
         "The Ultimate Guide to Espresso at Home",
         "Minecraft But Every Block Is Lava",
         "Why Trains Still Matter in 2026",
         "Ranking Every Street Food in Hanoi",
         "How CPUs Actually Work",
         "A Week Alone in the Dolomites"]
HOME5 = [HOME8[2], HOME8[4], HOME8[5], HOME8[6], HOME8[7]]
SHORTS = [("A", "Cat refuses to move from the keyboard"),
          ("B", "Minecraft parkour but the floor is lava"),
          ("C", "I built a Minecraft house in 60 seconds"),
          ("D", "Golden retriever tries ice cream for the first time")]


def status_bar(d):
    d.rectangle([0, 0, W, 52], fill=(8, 8, 8))
    d.text((24, 14), "9:41", font=f(22), fill=TEXT)
    d.text((W - 90, 14), "100%", font=f(20), fill=TEXT)


def tab_bar(d):
    d.rectangle([0, H - 90, W, H], fill=(8, 8, 8))
    for i, name in enumerate(["Home", "Shorts", "Subscriptions", "You"]):
        x = 60 + i * 170
        d.text((x, H - 62), name, font=f(20), fill=TEXT if i < 2 else SUB)


def home_page(titles, scroll=0, tag=""):
    """A tall page of video cards; `scroll` is how far it is pushed up."""
    card_h = 300
    canvas = Image.new("RGB", (W, 1280 + card_h * len(titles)), BG)
    d = ImageDraw.Draw(canvas)
    d.text((24, 70), "Home", font=f(30, True), fill=TEXT)
    y = 130
    for i, t in enumerate(titles):
        d.rounded_rectangle([20, y, W - 20, y + card_h - 20], 14, fill=CARD)
        d.rectangle([20, y, W - 20, y + 170], fill=(52, 52, 58))
        d.text((40, y + 60), f"thumbnail {i+1}", font=f(22), fill=SUB)
        d.text((40, y + 186), t, font=f(22, True), fill=TEXT)
        d.text((40, y + 232), f"Channel {i+1}  -  {100+i*37}K views  -  {5+i} days ago",
               font=f(18), fill=SUB)
        y += card_h
    page = canvas.crop((0, scroll, W, scroll + 1280))
    dd = ImageDraw.Draw(page)
    status_bar(dd); tab_bar(dd)
    if tag:
        dd.text((W - 200, 60), tag, font=f(18), fill=SUB)
    return page


def short_page(letter, title, tag=""):
    im = Image.new("RGB", (W, H), (10, 10, 10))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, W, H], fill=(24, 24, 30))
    d.rectangle([60, 260, W - 60, 900], fill=(46, 46, 54))
    d.text((90, 560), f"SHORT {letter}", font=f(60, True), fill=SUB)
    d.text((40, 940), title, font=f(26, True), fill=TEXT)
    d.text((40, 1000), "@creator  -  1.2M views", font=f(20), fill=SUB)
    d.text((40, 1050), f"{'A' if letter=='A' else 'next'}  |  like  |  share", font=f(18), fill=SUB)
    status_bar(d); tab_bar(d)
    if tag:
        d.text((W - 200, 60), tag, font=f(18), fill=SUB)
    return im


def app_page(filter_on, keywords=1, tag=""):
    im = Image.new("RGB", (W, H), (12, 16, 24))
    d = ImageDraw.Draw(im)
    d.text((40, 90), "YTFocus", font=f(34, True), fill=TEXT)
    d.text((40, 150), "Filter is on" if filter_on else "Filter is off",
           font=f(28, True), fill=(90, 220, 140) if filter_on else (200, 200, 200))
    rows = [("Block by keyword", str(keywords)), ("Hide page elements", "0"),
            ("Block by topic", "0"), ("Filter YouTube Shorts", "on")]
    y = 250
    for k, v in rows:
        d.rounded_rectangle([30, y, W - 30, y + 110], 12, fill=(24, 30, 42))
        d.text((50, y + 22), k, font=f(24), fill=TEXT)
        d.text((50, y + 64), v, font=f(20), fill=SUB)
        y += 130
    d.rounded_rectangle([30, y + 40, W - 30, y + 170], 60,
                        fill=(90, 220, 140) if filter_on else (60, 70, 90))
    d.text((W // 2 - 90, y + 90), "Turn filter off" if filter_on else "Turn filter on",
           font=f(24, True), fill=(10, 20, 14) if filter_on else TEXT)
    status_bar(d)
    if tag:
        d.text((W - 200, 60), tag, font=f(18), fill=SUB)
    return im


def timeline():
    """(start, end, frame builder) for the synthetic raw, defects included."""
    segs = []
    segs.append((0.0, 2.0, lambda t: Image.new("RGB", (W, H), (8, 8, 8))))
    segs.append((2.0, 12.0, lambda t: home_page(HOME8, scroll=int(70 * (t - 2.0) / 10 * 8))))
    for i, (letter, title) in enumerate(SHORTS):
        s0 = 12.0 + i * 1.8
        segs.append((s0, s0 + 1.8, lambda t, l=letter, ti=title: short_page(l, ti)))
    segs.append((19.2, 22.0, lambda t: app_page(False)))
    segs.append((22.0, 24.0, lambda t: app_page(False)))          # frozen stall
    segs.append((24.0, 27.0, lambda t: app_page(True)))
    segs.append((27.0, 37.0, lambda t: home_page(HOME5, scroll=int(60 * (t - 27.0) / 10 * 5))))
    segs.append((37.0, 42.0, lambda t: short_page("A" if t < 39.5 else "D",
                                                  SHORTS[0][1] if t < 39.5 else SHORTS[3][1])))
    segs.append((42.0, 46.0, lambda t: app_page(True)))
    return segs


DEFECTS = [("white", 15.0, 16.2), ("frozen", 22.0, 24.0), ("blur", 30.0, 31.0)]
MARKERS = {"shot-home-off": 2.6, "shot-shorts-off-a": 12.4, "shot-shorts-off-end": 18.9,
           "shot-app-off": 19.5, "shot-home-on": 27.6, "shot-shorts-on-a": 37.4,
           "shot-shorts-on-end": 41.7, "shot-app-final": 42.4, "shot-app-final-end": 45.6}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="/tmp/sample/raw.mp4")
    ap.add_argument("--shots", default="/tmp/sample/shots")
    ap.add_argument("--size", default="720x1280", help="capture size, e.g. 540x960")
    args = ap.parse_args()
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    os.makedirs(args.shots, exist_ok=True)

    cw, ch = (int(x) for x in args.size.lower().split("x"))
    segs = timeline()
    total = 46.0
    n = int(total * FPS)
    proc = subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24",
                             "-s", f"{cw}x{ch}", "-r", str(FPS), "-i", "-",
                             "-c:v", "libx264", "-crf", "20", "-preset", "veryfast",
                             "-pix_fmt", "yuv420p", args.out],
                            stdin=subprocess.PIPE)
    frozen_frame = None
    for i in range(n):
        t = i / FPS
        seg = next((s for s in segs if s[0] <= t < s[1]), None)
        if seg is None:
            raise SystemExit(f"sample timeline has no segment covering t={t}")
        im = seg[2](t)
        for kind, a, b in DEFECTS:
            if a <= t < b:
                if kind == "white":
                    im = Image.new("RGB", (W, H), (255, 255, 255))
                elif kind == "frozen":
                    if frozen_frame is None:
                        frozen_frame = im
                    im = frozen_frame
                elif kind == "blur":
                    im = im.filter(ImageFilter.GaussianBlur(6))
        if (cw, ch) != (W, H):
            im = im.resize((cw, ch), Image.LANCZOS)
        proc.stdin.write(im.tobytes())
    proc.stdin.close()
    proc.wait()

    # marker screenshots, exactly as the recording run's `screencap` would leave them
    for name, t in MARKERS.items():
        seg = next((s for s in segs if s[0] <= t < s[1]), None)
        if seg is None:
            raise SystemExit(f"marker {name} at {t}s has no segment")
        mk = seg[2](t)
        if (cw, ch) != (W, H):
            mk = mk.resize((cw, ch), Image.LANCZOS)
        mk.save(os.path.join(args.shots, name + ".png"))

    json.dump({"defects": DEFECTS, "markers": MARKERS, "duration": total},
              open(os.path.join(os.path.dirname(args.out), "sample-truth.json"), "w"), indent=2)
    print(f"wrote {args.out} ({os.path.getsize(args.out)} bytes) and {len(MARKERS)} markers")


if __name__ == "__main__":
    main()
