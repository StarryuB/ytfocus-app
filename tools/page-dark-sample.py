#!/usr/bin/env python3
"""page-dark-sample: measure the REAL text/background colours of a notice in a screenshot and give the WCAG contrast.
Why: the repo captures hold no dark-theme colour values, so the dark page cannot be computed from the code. Take a real screenshot
(YouTube in dark mode, on a rig) and measure the pixels. Nothing here guesses a colour.

  python3 tools/page-dark-sample.py shot.png --bbox X0,Y0,X1,Y1 [--min 4.5] [--label "Filtering line"]
  python3 tools/page-dark-sample.py --selftest

bbox = pixel box (left,top,right,bottom, right/bottom exclusive) around ONE notice line or banner, in screenshot pixels. Keep the box
tight: only the notice text and the background directly behind it (no icons, no other elements).
Method: background = the most common colour in the box. Text = the box colour farthest from the background (largest WCAG ratio
against it); anti-aliased edge pixels lie between the two and never beat the core colour. Reported: both colours, ratio, pixel counts.
Limits (printed): a box with no text gives ratio 1.00 (flagged); a gradient or image background is not a single colour (flagged when the
background share is under 50 %); screenshots from a display with colour management or HDR tone mapping are not the page's CSS colour.
Exit 0 ok, 1 below --min or flagged, 2 bad input. Stdlib only (PNG 8/16 bit, all colour types, not interlaced)."""
import sys, zlib, struct, json, collections, argparse, os, tempfile

def read_png(path):
    d = open(path, 'rb').read()
    if d[:8] != b'\x89PNG\r\n\x1a\n': raise ValueError('not a PNG')
    p = 8; idat = b''; plte = None; trns = None; hdr = None
    while p < len(d):
        n, t = struct.unpack('>I4s', d[p:p+8]); c = d[p+8:p+8+n]; p += 12 + n
        if t == b'IHDR': hdr = struct.unpack('>IIBBBBB', c)
        elif t == b'PLTE': plte = c
        elif t == b'tRNS': trns = c
        elif t == b'IDAT': idat += c
        elif t == b'IEND': break
    w, h, bd, ct, _, _, il = hdr
    if il: raise ValueError('interlaced PNG not supported')
    if bd not in (8, 16): raise ValueError('bit depth %d not supported' % bd)
    ch = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ct]; bpp = ch * bd // 8; stride = w * bpp
    raw = zlib.decompress(idat); rows = []; prev = bytearray(stride); q = 0
    for _ in range(h):
        f = raw[q]; line = bytearray(raw[q+1:q+1+stride]); q += 1 + stride
        for i in range(stride):
            a = line[i-bpp] if i >= bpp else 0; b = prev[i]; c = prev[i-bpp] if i >= bpp else 0
            if f == 1: line[i] = (line[i] + a) & 255
            elif f == 2: line[i] = (line[i] + b) & 255
            elif f == 3: line[i] = (line[i] + ((a + b) >> 1)) & 255
            elif f == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if pa <= pb and pa <= pc else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 255
        rows.append(line); prev = line
    def px(x, y):
        r = rows[y]; s = x * bpp
        if bd == 16: v = [r[s + 2 * k] for k in range(ch)]   # high byte
        else: v = list(r[s:s + ch])
        if ct == 0: return (v[0],) * 3
        if ct == 4: return (v[0],) * 3
        if ct == 3: i = v[0]; return tuple(plte[3*i:3*i+3])
        return tuple(v[:3])
    return w, h, px

def lum(c):
    f = lambda v: (v/255)/12.92 if v/255 <= 0.03928 else (((v/255)+0.055)/1.055) ** 2.4
    return 0.2126*f(c[0]) + 0.7152*f(c[1]) + 0.0722*f(c[2])
def ratio(a, b):
    x, y = lum(a), lum(b); return (max(x, y) + .05) / (min(x, y) + .05)
hexc = lambda c: '#%02x%02x%02x' % c

def measure(w, h, px, bbox):
    x0, y0, x1, y1 = bbox
    if not (0 <= x0 < x1 <= w and 0 <= y0 < y1 <= h): raise ValueError('bbox outside the %dx%d image' % (w, h))
    cnt = collections.Counter(px(x, y) for y in range(y0, y1) for x in range(x0, x1))
    total = sum(cnt.values()); bg, bgn = cnt.most_common(1)[0]
    fg = max(cnt, key=lambda c: ratio(c, bg)); r = ratio(fg, bg); flags = []
    if bgn / total < .5: flags.append('background share %.0f%% (<50%%): not a flat background' % (100*bgn/total))
    if fg == bg or r < 1.05: flags.append('no text colour found in the box')
    return dict(background=hexc(bg), text=hexc(fg), ratio=round(r, 2), background_share=round(bgn/total, 3), text_pixels=cnt[fg], pixels=total, flags=flags)

def png_bytes(w, h, f, ct=2):
    ch = 3 if ct == 2 else 4; raw = b''
    for y in range(h): raw += b'\0' + b''.join(bytes(f(x, y)) + (b'\xff' if ch == 4 else b'') for x in range(w))
    def chunk(t, c): return struct.pack('>I', len(c)) + t + c + struct.pack('>I', zlib.crc32(t + c) & 0xffffffff)
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, ct, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b'')

def selftest():
    ok = 0; bad = 0
    def ck(n, c):
        nonlocal ok, bad
        if c: ok += 1; print('ok', n)
        else: bad += 1; print('FAIL', n)
    BG, FG = (15, 15, 15), (144, 144, 144)
    def shot(x, y):   # dark page, text block at 20..60 x 10..20, one anti-aliased column at x=19
        if 20 <= x < 60 and 10 <= y < 20: return FG
        if x == 19 and 10 <= y < 20: return (80, 80, 80)
        return BG
    for ct in (2, 6):
        fn = os.path.join(tempfile.mkdtemp(), 's.png'); open(fn, 'wb').write(png_bytes(80, 30, shot, ct))
        w, h, px = read_png(fn); m = measure(w, h, px, (5, 3, 75, 27))
        ck('type %d: background #0f0f0f, text #909090' % ct, m['background'] == '#0f0f0f' and m['text'] == '#909090')
        ck('type %d: ratio 6.00 as computed by hand for #909090 on #0f0f0f' % ct, m['ratio'] == 6.0)
        ck('type %d: anti-aliased pixel did not become the text colour' % ct, m['text'] != '#505050')
    w, h, px = read_png(fn)
    m = measure(w, h, px, (62, 0, 78, 8)); ck('box without text is flagged', any('no text' in f for f in m['flags']) and m['ratio'] == 1.0)
    try: measure(w, h, px, (0, 0, 99, 5)); ck('bbox outside the image is refused', False)
    except ValueError: ck('bbox outside the image is refused', True)
    ck('WCAG reference: black on white = 21.00', round(ratio((0, 0, 0), (255, 255, 255)), 2) == 21.0)
    ck('WCAG reference: #767676 on white = 4.54', round(ratio((0x76,) * 3, (255,) * 3), 2) == 4.54)
    print('selftest: %d ok, %d fail' % (ok, bad)); return 1 if bad else 0

def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n')[0]); ap.add_argument('png', nargs='?'); ap.add_argument('--bbox'); ap.add_argument('--min', type=float, default=4.5)
    ap.add_argument('--label', default=''); ap.add_argument('--json', action='store_true'); ap.add_argument('--selftest', action='store_true'); a = ap.parse_args()
    if a.selftest: return selftest()
    if not a.png or not a.bbox: print('need PNG and --bbox X0,Y0,X1,Y1 (see --help)', file=sys.stderr); return 2
    try:
        bb = tuple(int(v) for v in a.bbox.split(',')); assert len(bb) == 4
        w, h, px = read_png(a.png); m = measure(w, h, px, bb)
    except Exception as e: print('error:', e, file=sys.stderr); return 2
    m.update(label=a.label, min=a.min, image=os.path.basename(a.png), bbox=list(bb))
    low = m['ratio'] < a.min; m['verdict'] = 'FLAGGED' if m['flags'] else ('LOW' if low else 'ok')
    print(json.dumps(m) if a.json else '%s %s on %s = %.2f:1 (min %.1f) %s %s' % (a.label or a.png, m['text'], m['background'], m['ratio'], a.min, m['verdict'], '; '.join(m['flags'])))
    return 1 if (low or m['flags']) else 0
if __name__ == '__main__': sys.exit(main())
