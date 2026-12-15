#!/usr/bin/env python3
"""Build docs/screenshots/overview.png: the two English screens, framed, on a neutral background.

Run from the repo root. Replace the two source files with fresh captures and rerun;
nothing else has to change.
"""
from PIL import Image, ImageDraw, ImageFilter, ImageFont

SS = 3                                    # supersample factor
SRC = 'docs/screenshots'
FONT = 'app/src/main/res/font/inter_variable.ttf'
OUT = 'docs/screenshots/overview.png'

BG = (240, 242, 245)                      # values/colors.xml: sheet
LABEL = (87, 94, 104)                     # values/colors.xml: quiet
EDGE = (217, 221, 226)                    # values/colors.xml: rule
SHADOW = (25, 28, 32)                     # values/colors.xml: ink

PANELS = [('dark-home-en.jpg', 'Home'), ('dark-topics-en.jpg', 'Topics')]
PAD, GAP, LABEL_H, RADIUS = 44, 52, 30, 16


def rounded_mask(size, radius):
    m = Image.new('L', (size[0] * SS, size[1] * SS), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size[0] * SS - 1, size[1] * SS - 1], radius=radius * SS, fill=255)
    return m.resize(size, Image.LANCZOS)


def main():
    shots = [Image.open(f'{SRC}/{f}').convert('RGB') for f, _ in PANELS]
    sw, sh = shots[0].size
    W = PAD * 2 + sw * 2 + GAP
    H = PAD + LABEL_H + sh + PAD
    canvas = Image.new('RGB', (W * SS, H * SS), BG)
    d = ImageDraw.Draw(canvas)
    font = ImageFont.truetype(FONT, 15 * SS)
    for i, (img, label) in enumerate(zip(shots, [l for _, l in PANELS])):
        x = (PAD + i * (sw + GAP)) * SS
        y = (PAD + LABEL_H) * SS
        d.text((x, PAD * SS - 4 * SS), label, fill=LABEL, font=font)
        shadow = Image.new('RGBA', canvas.size, (0, 0, 0, 0))
        ImageDraw.Draw(shadow).rounded_rectangle([x, y + 3 * SS, x + sw * SS, y + sh * SS + 3 * SS],
                                                 radius=RADIUS * SS, fill=SHADOW + (26,))
        canvas = Image.alpha_composite(canvas.convert('RGBA'), shadow.filter(ImageFilter.GaussianBlur(9 * SS))).convert('RGB')
        tile = img.resize((sw * SS, sh * SS), Image.LANCZOS).convert('RGBA')
        canvas.paste(tile, (x, y), rounded_mask((sw * SS, sh * SS), RADIUS * SS))
        d = ImageDraw.Draw(canvas)
        d.rounded_rectangle([x, y, x + sw * SS - 1, y + sh * SS - 1], radius=RADIUS * SS, outline=EDGE, width=max(1, SS // 2))
    canvas.resize((W, H), Image.LANCZOS).save(OUT)
    print('wrote', OUT)


if __name__ == '__main__':
    main()
