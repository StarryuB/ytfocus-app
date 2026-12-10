#!/usr/bin/env python3
"""Measured size of tappable-looking rectangles and page padding from a screenshot, in dp. Companion of pixel-contrast.py.
Method: background = the most common colour (or --bg #rrggbb); pixels farther than --tol from it are joined (4-neighbour) into blobs; a blob whose pixels fill
at least --min-fill of its bounding box (default 0.55) and is at least 8 px each way counts as a filled rectangle (a button, card or row fill). Text inside a
fill is part of the blob; text alone fills little of its box and is dropped. Outline-only boxes (a frame at least 1 px thick whose four sides are almost closed) are found too.
Scale: --density D (px per dp, dpi/160, e.g. 2.625) or --ruler X0 Y0 X1 Y1 DP (a rectangle of known dp size in the shot; its width gives px per dp).
Output per blob: x0 y0 x1 y1, width and height in dp, left and right margin to the screen edge in dp, and OK/SHORT against --min-dp (default 48 for height).
Run: python3 tools/pixel-measure.py shot.png --density 2.625 [--min-dp 48] [--min-fill .55] [--bg #rrggbb] [--tol 24]   |   --selftest
Edges are refined to sub-pixel: per row and column the partial pixels at the border are counted by their share of the fill colour, and the median over the central 80% of the sides is taken, so blurred edges and rounded corners do not add a pixel. Limits: a stroke thinner than 1 px never reaches full colour and is measured too small. A rectangle whose colour is within --tol of the page is not seen."""
import sys, argparse
from PIL import Image
from collections import Counter

def blobs(img, bg=None, tol=24, min_fill=0.55, min_px=8):
    im = img.convert("RGB"); W, H = im.size; px = im.load()
    if bg is None:
        bg = Counter(im.getdata()).most_common(1)[0][0]
    from PIL import ImageChops
    d = ImageChops.difference(im, Image.new("RGB", im.size, bg)); r, g, bl_ = d.split()
    m = ImageChops.lighter(ImageChops.lighter(r, g), bl_).point(lambda v: 255 if v > tol else 0)
    far = bytearray(m.tobytes()); far = bytearray(1 if v else 0 for v in far)
    out = []
    for s in range(W * H):
        if far[s] != 1: continue
        stack = [s]; far[s] = 2; x0 = x1 = s % W; y0 = y1 = s // W; n = 0
        while stack:
            i = stack.pop(); x = i % W; y = i // W; n += 1
            if x < x0: x0 = x
            if x > x1: x1 = x
            if y < y0: y0 = y
            if y > y1: y1 = y
            if x > 0 and far[i-1] == 1: far[i-1] = 2; stack.append(i-1)
            if x < W-1 and far[i+1] == 1: far[i+1] = 2; stack.append(i+1)
            if y > 0 and far[i-W] == 1: far[i-W] = 2; stack.append(i-W)
            if y < H-1 and far[i+W] == 1: far[i+W] = 2; stack.append(i+W)
        w = x1 - x0 + 1; h = y1 - y0 + 1
        if w >= min_px and h >= min_px and n / (w * h) >= min_fill:
            out.append((x0, y0, x1 + 1, y1 + 1))
    return sorted(out, key=lambda b: (b[1], b[0])), (W, H)

def _dist(p, bg): return max(abs(p[0]-bg[0]), abs(p[1]-bg[1]), abs(p[2]-bg[2]))

def _is_frame(px, W, H, b, tol, bg, t=4, side_min=0.95, inner_max=0.3, inset=6):
    x0, y0, x1, y1 = b; w = x1 - x0; h = y1 - y0
    if w < 3 * inset or h < 3 * inset: return False
    far = lambda x, y: _dist(px[x, y], bg) > tol
    xs = range(x0 + w // 10, x1 - w // 10); ys = range(y0 + h // 10, y1 - h // 10)   # central 80%: rounded corners leave the ends of a side empty
    top = sum(any(far(x, y) for y in range(y0, y0 + t)) for x in xs) / len(xs)
    bot = sum(any(far(x, y) for y in range(y1 - t, y1)) for x in xs) / len(xs)
    lef = sum(any(far(x, y) for x in range(x0, x0 + t)) for y in ys) / len(ys)
    rig = sum(any(far(x, y) for x in range(x1 - t, x1)) for y in ys) / len(ys)
    if min(top, bot, lef, rig) < side_min: return False
    n = f = 0
    for y in range(y0 + inset, y1 - inset, 2):
        for x in range(x0 + inset, x1 - inset, 2):
            n += 1; f += far(x, y)
    return n > 0 and f / n <= inner_max

def _lead(a):
    """Position of the first full pixel minus the coverage of the partial ones before it: the sub-pixel edge, counted from index 0."""
    e = 0.0
    for v in a:
        if v >= 0.99: return e
        e += 1 - v
    return None

def _median(v):
    v = sorted(v); n = len(v); return v[n // 2] if n % 2 else (v[n // 2 - 1] + v[n // 2]) / 2

def refine(im, b, bg, pad=3):
    """Sub-pixel (x0, y0, x1, y1) of the blob box b."""
    px = im.load(); W, H = im.size; x0, y0, x1, y1 = b
    cnt = Counter(px[x, y] for y in range(y0, y1) for x in range(x0, x1) if _dist(px[x, y], bg) > 24)
    ref = cnt.most_common(1)[0][0]; rd = _dist(ref, bg)
    cov = lambda x, y: min(1.0, _dist(px[x, y], bg) / rd)
    ax0, ay0, ax1, ay1 = max(0, x0 - pad), max(0, y0 - pad), min(W, x1 + pad), min(H, y1 + pad)
    cols = range(x0 + (x1 - x0) // 10, x1 - (x1 - x0) // 10); rows = range(y0 + (y1 - y0) // 10, y1 - (y1 - y0) // 10)
    top = []; bot = []; lef = []; rig = []
    for x in cols:
        col = [cov(x, y) for y in range(ay0, ay1)]
        t = _lead(col); u = _lead(col[::-1])
        if t is not None and u is not None: top.append(ay0 + t); bot.append(ay1 - u)
    for y in rows:
        row = [cov(x, y) for x in range(ax0, ax1)]
        t = _lead(row); u = _lead(row[::-1])
        if t is not None and u is not None: lef.append(ax0 + t); rig.append(ax1 - u)
    if not (top and lef): return tuple(map(float, b))
    return (_median(lef), _median(top), _median(rig), _median(bot))

def report(img, density, bg=None, tol=24, min_fill=0.55, outline=True):
    im = img.convert("RGB"); W, H = im.size
    if bg is None: bg = Counter(im.getdata()).most_common(1)[0][0]
    bl = blobs(im, bg=bg, tol=tol, min_fill=min_fill)[0]
    if outline:
        have = set(bl); px = im.load()
        for b in blobs(im, bg=bg, tol=tol, min_fill=0.0)[0]:
            if b not in have and _is_frame(px, W, H, b, tol, bg): bl.append(b)
        bl.sort(key=lambda b: (b[1], b[0]))
    out = []
    for b in bl:
        x0, y0, x1, y1 = refine(im, b, bg)
        out.append(dict(box=b, w_dp=(x1-x0)/density, h_dp=(y1-y0)/density, left_dp=x0/density, right_dp=(W-x1)/density))
    return out, (W, H)

def synth(density, bg=(250, 250, 250), fill=(30, 100, 220), w_dp=360, h_dp=200, btn=(48, 48), pad=16, text=True):
    d = lambda v: round(v * density)
    W, H = d(w_dp), d(h_dp); im = Image.new("RGB", (W, H), bg)
    bw = W - 2 * d(pad); bh = d(btn[1]); x0 = d(pad); y0 = d(100)
    for y in range(y0, y0 + bh):
        for x in range(x0, x0 + bw): im.putpixel((x, y), fill)
    if text:
        for y in range(y0 + bh//2 - 3, y0 + bh//2 + 3):
            for x in range(x0 + bw//2 - 30, x0 + bw//2 + 30): im.putpixel((x, y), (255, 255, 255))
        for x in range(x0, x0 + bw//2): im.putpixel((x, y0 + bh + 40), (20, 20, 20))   # a 1 px line of "text" outside: must be dropped
    return im

def selftest():
    bad = 0
    for dens in (1.0, 2.0, 2.625, 3.0, 3.5):
        for h in (48, 40, 56):
            im = synth(dens, btn=(300, h))
            r, _ = report(im, dens)
            ok = len(r) == 1 and abs(r[0]["h_dp"] - h) <= 0.5 and abs(r[0]["left_dp"] - 16) <= 0.5 and abs(r[0]["right_dp"] - 16) <= 0.5 and abs(r[0]["w_dp"] - (360 - 32)) <= 0.5
            print("ok  " if ok else "FAIL", "density", dens, "height", h, "->", [(round(x["h_dp"], 2), round(x["left_dp"], 2), round(x["right_dp"], 2)) for x in r])
            bad += not ok
    # dark theme (light fill on dark page) and ruler mode
    im = synth(2.625, bg=(18, 18, 18), fill=(70, 70, 90), btn=(300, 48)); r, _ = report(im, 2.625)
    ok = len(r) == 1 and abs(r[0]["h_dp"] - 48) <= 0.5; print("ok  " if ok else "FAIL", "dark page", [round(x["h_dp"], 2) for x in r]); bad += not ok
    ruler = r[0]["box"]; px_per_dp = (ruler[2]-ruler[0]) / 328.0
    im2 = synth(3.0, btn=(300, 48)); r2, _ = report(im2, px_per_dp)
    print("ruler mode (density from a 328 dp wide fill at 2.625, applied to a shot at 3.0 shows the error when the ruler is wrong):", round(r2[0]["h_dp"], 1), "(expected not 48: proves the scale matters)")
    # a fill below the page-colour tolerance is not seen
    im3 = synth(2.625, bg=(250, 250, 250), fill=(240, 240, 240)); r3, _ = report(im3, 2.625)
    ok = len(r3) == 0; print("ok  " if ok else "FAIL", "fill within tol is not seen (documented limit)"); bad += not ok
    bad += selftest_aa()
    print("selftest", "FAILED" if bad else "ok"); return 1 if bad else 0


def synth_aa(density, y0_dp, x0_dp=16.0, w_dp=328.0, h_dp=48.0, radius_dp=8.0, outline_dp=0.0, bg=(250, 250, 250), fill=(30, 100, 220), W_dp=360, H_dp=200, ss=8):
    """Anti-aliased rounded button: drawn at ss x resolution on an exact fractional pixel grid, then area-averaged down (true coverage)."""
    from PIL import ImageDraw
    W, H = round(W_dp * density), round(H_dp * density)
    big = Image.new("RGB", (W * ss, H * ss), bg); d = ImageDraw.Draw(big)
    q = lambda v: round(v * density * ss)
    box = [q(x0_dp), q(y0_dp), q(x0_dp + w_dp) - 1, q(y0_dp + h_dp) - 1]
    d.rounded_rectangle(box, radius=q(radius_dp), fill=fill)
    if outline_dp:
        o = q(outline_dp); d.rounded_rectangle([box[0] + o, box[1] + o, box[2] - o, box[3] - o], radius=max(0, q(radius_dp) - o), fill=bg)
    small = big.resize((W, H), Image.BOX)
    sd = ImageDraw.Draw(small); cy = (box[1] + box[3]) / 2 / ss
    sd.rectangle([W // 2 - 30, cy - 3, W // 2 + 30, cy + 3], fill=(255, 255, 255) if not outline_dp else (20, 20, 20))
    return small

def selftest_aa():
    bad = 0; worst = 0.0
    for dens in (2.625, 3.0):
        for kind, ol in (("filled", 0.0), ("outline 1dp", 1.0), ("outline 2dp", 2.0)):
            for y0 in (100.0, 100.3, 100.71):
                for h in (48.0,):
                    im = synth_aa(dens, y0, h_dp=h, outline_dp=ol)
                    r, _ = report(im, dens)
                    if len(r) != 1:
                        print("FAIL", kind, dens, y0, h, "found", len(r)); bad += 1; continue
                    e = max(abs(r[0]["h_dp"] - h), abs(r[0]["w_dp"] - 328), abs(r[0]["left_dp"] - 16), abs(r[0]["right_dp"] - 16)); worst = max(worst, e)
                    if e > 0.5: print("FAIL", kind, "density", dens, "y0", y0, "h", h, "->", {k: round(v, 2) for k, v in r[0].items() if k != "box"}); bad += 1
    print("anti-aliased cases: worst error %.3f dp (limit 0.5), failures %d" % (worst, bad))
    # show what the old method (plain blob box) would have said at 2.625 for the blurred filled button
    im = synth_aa(2.625, 100.3); b = blobs(im)[0][0]
    print("plain blob box of the same blurred button at 2.625: height %.2f dp (true 48.00); refined: %.2f dp" % ((b[3] - b[1]) / 2.625, report(im, 2.625)[0][0]["h_dp"]))
    return bad

if __name__ == "__main__":
    if "--selftest" in sys.argv: sys.exit(selftest())
    ap = argparse.ArgumentParser(); ap.add_argument("png"); ap.add_argument("--density", type=float); ap.add_argument("--ruler", nargs=5, type=float)
    ap.add_argument("--min-dp", type=float, default=48); ap.add_argument("--min-fill", type=float, default=.55); ap.add_argument("--tol", type=int, default=24); ap.add_argument("--bg")
    a = ap.parse_args(); img = Image.open(a.png)
    if a.ruler: x0, y0, x1, y1, dp = a.ruler; dens = (x1 - x0) / dp
    elif a.density: dens = a.density
    else: sys.exit("give --density or --ruler")
    bg = tuple(int(a.bg[i:i+2], 16) for i in (1, 3, 5)) if a.bg else None
    r, (W, H) = report(img, dens, bg=bg, tol=a.tol, min_fill=a.min_fill)
    print("image %dx%d px, %.4f px per dp" % (W, H, dens))
    for x in r: print("box", x["box"], "w %.1f dp h %.1f dp left %.1f dp right %.1f dp" % (x["w_dp"], x["h_dp"], x["left_dp"], x["right_dp"]), "OK" if x["h_dp"] >= a.min_dp - 0.5 else "SHORT")
