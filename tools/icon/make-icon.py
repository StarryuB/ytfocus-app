#!/usr/bin/env python3
"""YTFocus launcher icon: one geometry definition -> Android vector drawables + PNG densities.

Geometry lives in the Android adaptive-icon 108x108 space. The mark is a broken ring
(a focus reticle) around a play triangle. A ring follows the launcher mask, so the mark
can fill the icon without the corners a square frame would lose under a circular mask:
the outer edge stays inside the 66 dp safe circle.
"""
import math, os, sys
from PIL import Image, ImageDraw, ImageFilter

INK = (25, 28, 32, 255)       # #191C20  (values/colors.xml: ic_launcher_background)
MARK = (250, 251, 252, 255)   # #FAFBFC  (values/colors.xml: page)
SS = 8                        # supersampling

CENTER = 54.0
R_MID = 27.75                 # ring centre line radius
STROKE = 7.5                  # ring thickness (outer edge 31.5 < 33 = safe-zone radius)
GAP_DEG = 6.0                 # half-gap at each of the four 45-degree positions
TRI = [(42.0, 40.0), (42.0, 68.0), (66.0, 54.0)]
TRI_ROUND = 3.0               # corner radius of the triangle, in 108-space units

ZOOM = 1.0


def pt(angle_deg, r=R_MID):
    a = math.radians(angle_deg)
    return (CENTER + r * math.cos(a), CENTER + r * math.sin(a))


def arcs():
    """Four arcs: (start_point, end_point, start_angle, end_angle)."""
    out = []
    for i in range(4):
        a0 = 45.0 + i * 90.0 + GAP_DEG
        a1 = 45.0 + (i + 1) * 90.0 - GAP_DEG
        out.append((pt(a0), pt(a1), a0, a1))
    return out


def tri_outline():
    """Triangle with rounded corners: one (start, control, end) triple per corner."""
    pts = []
    n = len(TRI)
    for i in range(n):
        prev, v, nxt = TRI[i - 1], TRI[i], TRI[(i + 1) % n]
        def unit(a, b):
            dx, dy = b[0] - a[0], b[1] - a[1]
            L = math.hypot(dx, dy)
            return (dx / L, dy / L)
        t = min(TRI_ROUND, 0.4 * min(math.dist(prev, v), math.dist(nxt, v)))
        u1, u2 = unit(v, prev), unit(v, nxt)
        pts.append(((v[0] + u1[0] * t, v[1] + u1[1] * t), v, (v[0] + u2[0] * t, v[1] + u2[1] * t)))
    return pts


def tri_polygon(samples=16):
    """Flattened rounded triangle, for the raster path."""
    out = []
    for (p0, c, p1) in tri_outline():
        for i in range(samples + 1):
            u = i / samples
            out.append(((1 - u) ** 2 * p0[0] + 2 * (1 - u) * u * c[0] + u * u * p1[0],
                        (1 - u) ** 2 * p0[1] + 2 * (1 - u) * u * c[1] + u * u * p1[1]))
    return out


def _s(v, k, size):
    v = CENTER + (v - CENTER) * ZOOM
    return v * size / 108.0 * k


def _sw(v, k, size):
    return v * ZOOM * size / 108.0 * k


def draw_mark(img, k, size, color):
    d = ImageDraw.Draw(img)
    w = int(round(_sw(STROKE, k, size)))
    for (_, _, a0, a1) in arcs():
        box = [_s(CENTER - R_MID, k, size) - w / 2, _s(CENTER - R_MID, k, size) - w / 2,
               _s(CENTER + R_MID, k, size) + w / 2, _s(CENTER + R_MID, k, size) + w / 2]
        d.arc(box, start=a0, end=a1, fill=color, width=w)
    mask = Image.new("L", img.size, 0)
    md = ImageDraw.Draw(mask)
    md.polygon([(_s(x, k, size), _s(y, k, size)) for x, y in tri_polygon()], fill=255)
    img.paste(Image.new("RGBA", img.size, color), (0, 0), mask)


def render(size, bg_shape="rounded", bg_radius=24.0, zoom=1.0):
    global ZOOM
    ZOOM = zoom
    k = SS
    S = size * k
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    if bg_shape == "circle":
        ImageDraw.Draw(img).ellipse([0, 0, S - 1, S - 1], fill=INK)
    elif bg_shape == "square":
        ImageDraw.Draw(img).rectangle([0, 0, S, S], fill=INK)
    else:
        ImageDraw.Draw(img).rounded_rectangle([0, 0, S - 1, S - 1], radius=_sw(bg_radius, k, size), fill=INK)
    draw_mark(img, k, size, MARK)
    return img.resize((size, size), Image.LANCZOS)


def render_layer(size, layer):
    """One adaptive-icon layer at 108-space, transparent where empty."""
    global ZOOM
    ZOOM = 1.0
    k = SS
    S = size * k
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    if layer == "background":
        ImageDraw.Draw(img).rectangle([0, 0, S, S], fill=INK)
    else:
        draw_mark(img, k, size, MARK)
    return img.resize((size, size), Image.LANCZOS)


def vector_xml():
    """ic_launcher_foreground.xml: the same arcs and triangle as vector paths."""
    f = lambda v: round(v, 3)
    paths = []
    for (p0, p1, a0, a1) in arcs():
        paths.append(f'        <path android:pathData="M{f(p0[0])},{f(p0[1])} A{R_MID},{R_MID} 0 0 1 {f(p1[0])},{f(p1[1])}"\n'
                     f'            android:strokeColor="#FAFBFC" android:strokeWidth="{STROKE}"\n'
                     f'            android:strokeLineCap="butt"/>')
    segs = tri_outline()
    tri = f"M{f(segs[0][0][0])},{f(segs[0][0][1])}"
    for i, (p0, c, p1) in enumerate(segs):
        tri += f" Q{f(c[0])},{f(c[1])} {f(p1[0])},{f(p1[1])}"
        if i + 1 < len(segs):
            nxt = segs[i + 1][0]
            tri += f" L{f(nxt[0])},{f(nxt[1])}"
    tri += " Z"
    paths.append(f'        <path android:pathData="{tri}" android:fillColor="#FAFBFC"/>')
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- YTFocus launcher mark: a focus reticle (four arcs) around a play triangle.\n'
            '     Generated by tools/icon/make-icon.py; edit that, not this file. -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp" android:height="108dp"\n'
            '    android:viewportWidth="108" android:viewportHeight="108">\n'
            + "\n".join(paths) + "\n</vector>\n")


def main():
    """Write the icon into the app's resource tree (run from the repo root)."""
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    res = os.path.join(root, "app/src/main/res")
    for dpi, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
        d = os.path.join(res, f"mipmap-{dpi}")
        os.makedirs(d, exist_ok=True)
        render(px, "rounded", zoom=1.15).save(os.path.join(d, "ic_launcher.png"))
        render(px, "circle", zoom=1.0).save(os.path.join(d, "ic_launcher_round.png"))
    store = os.path.join(root, "docs/store")
    os.makedirs(store, exist_ok=True)
    render(512, "square", zoom=1.25).save(os.path.join(store, "icon-512.png"))
    open(os.path.join(res, "drawable/ic_launcher_foreground.xml"), "w").write(vector_xml())
    print("wrote the icon under", res)


if __name__ == "__main__":
    main()
