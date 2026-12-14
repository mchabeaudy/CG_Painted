#!/usr/bin/env python3
"""Builds the CodinGame cover images of Painted with Pillow.

Source: tools/assets/cover_source.jpg, the board of the viewer (league 3 replay, demo.js, turn 44, rendered with
Playwright at deviceScaleFactor 4, HUD cropped out). The title is drawn with the game bitmap font
(src/main/resources/view/assets/font/americanCaptain.*).

    python3 tools/assets/make_cover.py [output_dir]      # default: covers
"""
import os
import re
import sys
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
FONT_DIR = os.path.join(ROOT, 'src/main/resources/view/assets/font')
SOURCE = os.path.join(HERE, 'cover_source.jpg')
BLUE, ORANGE = (47, 111, 255), (255, 106, 26)


class BitmapFont:
    def __init__(self):
        self.atlas = Image.open(os.path.join(FONT_DIR, 'americanCaptain.png')).convert('LA').split()[1]
        self.chars = {}
        for line in open(os.path.join(FONT_DIR, 'americanCaptain.fnt')):
            if line.startswith('  <char '):
                d = {k: int(v) for k, v in re.findall(r'(\w+)="(-?\d+)"', line)}
                self.chars[d['id']] = d

    def mask(self, text, height, spacing=0.0):
        """Alpha mask of the text whose capital letters are `height` px tall (smooth upscale of the glyphs)."""
        cap = self.chars[ord('P')]['height']
        k = height / cap
        pad = 8
        w = int(sum(self.chars[ord(c)]['xadvance'] + spacing for c in text)) + 4 * pad
        base = Image.new('L', (w, cap + 2 * pad))
        x = pad
        for c in text:
            d = self.chars[ord(c)]
            if d['width']:
                g = self.atlas.crop((d['x'], d['y'], d['x'] + d['width'], d['y'] + d['height']))
                base.paste(g, (x + d['xoffset'], pad + d['yoffset']), g)
            x += d['xadvance'] + spacing
        base = base.crop(base.getbbox())
        big = base.resize((round(base.width * k), round(base.height * k)), Image.BICUBIC)
        # smooth the upscaled bitmap, then re-sharpen its edges (anti-aliased vector-like look)
        big = big.filter(ImageFilter.GaussianBlur(k * 0.7))
        return big.point(lambda v: 0 if v < 100 else 255 if v > 140 else int((v - 100) * 255 / 40))


FONT = BitmapFont()


def gradient(size, left=None, bottom=None, top=None):
    """Black overlay (alpha mask) darker on the requested sides."""
    w, h = size
    a = Image.new('L', size, 0)
    px = a.load()
    for y in range(h):
        for x in range(w):
            v = 0.0
            if left:
                v = max(v, left[0] * max(0, 1 - x / (w * left[1])) ** 1.6)
            if bottom:
                v = max(v, bottom[0] * max(0, 1 - (h - y) / (h * bottom[1])) ** 1.6)
            if top:
                v = max(v, top[0] * max(0, 1 - y / (h * top[1])) ** 1.6)
            px[x, y] = int(255 * v)
    return a


def title_block(title_h, tag_h):
    """RGBA block: PAINTED (white, blue/orange paint underline) and the tagline. Returns image."""
    t = FONT.mask('PAINTED', title_h, 2)
    tag = FONT.mask('2 VS 2  -  PAINT THE MAP', tag_h, 3)
    gap, bar = int(title_h * 0.16), max(6, int(title_h * 0.06))
    w = max(t.width, tag.width)
    h = t.height + gap + bar + gap + tag.height
    blk = Image.new('RGBA', (w + 60, h + 60), (0, 0, 0, 0))
    o = 30
    shadow = Image.new('RGBA', blk.size, (0, 0, 0, 0))
    for m, pos in ((t, (o, o)), (tag, (o, o + t.height + 2 * gap + bar))):
        s = Image.new('RGBA', blk.size, (0, 0, 0, 0))
        s.paste((0, 0, 0, 230), (pos[0] + 3, pos[1] + 5), m)
        shadow = Image.alpha_composite(shadow, s.filter(ImageFilter.GaussianBlur(max(3, title_h // 25))))
    blk = Image.alpha_composite(blk, shadow)
    # title: white to light grey, thin dark outline
    outline = t.filter(ImageFilter.MaxFilter(5))
    blk.paste((10, 14, 30, 255), (o, o), outline)
    grad = Image.new('RGBA', t.size)
    gd = ImageDraw.Draw(grad)
    for y in range(t.height):
        c = int(255 - 55 * y / t.height)
        gd.line([(0, y), (t.width, y)], fill=(c, c, 255 if c > 230 else c + 8, 255))
    blk.paste(grad, (o, o), t)
    # paint bar, half blue half orange
    by = o + t.height + gap
    d = ImageDraw.Draw(blk)
    d.rounded_rectangle((o, by, o + t.width, by + bar), bar // 2, fill=BLUE)
    d.rounded_rectangle((o + t.width // 2, by, o + t.width, by + bar), bar // 2, fill=ORANGE)
    d.rectangle((o + t.width // 2 - bar, by, o + t.width // 2 + bar, by + bar), fill=ORANGE)
    d.polygon([(o + t.width // 2 - bar, by), (o + t.width // 2 + bar, by), (o + t.width // 2 - bar, by + bar)], fill=BLUE)
    blk.paste((255, 255, 255, 255), (o, by + bar + gap), tag)
    return blk, t.width


def make(name, size, crop, title_h, tag_h, anchor, shade, out):
    src = Image.open(SOURCE).convert('RGB')
    img = src.crop(crop).resize(size, Image.LANCZOS)
    img = Image.composite(Image.new('RGB', size, (4, 6, 16)), img, gradient(size, **shade))
    blk, _ = title_block(title_h, tag_h)
    w, h = size
    if anchor[0] == 'left':
        pos = (anchor[1] - 30, h - blk.height + 30 - anchor[2])
    else:  # centred
        pos = ((w - blk.width) // 2, h - blk.height + 30 - anchor[2])
    img = img.convert('RGBA')
    img.alpha_composite(blk, pos)
    img = img.convert('RGB')
    path = os.path.join(out, name)
    img.save(path, optimize=True)
    if os.path.getsize(path) > 1_400_000:  # keep files light: palette quantisation
        img.quantize(256, method=Image.MEDIANCUT, dither=Image.NONE).save(path, optimize=True)
    print(path, os.path.getsize(path) // 1024, 'KB')
    return img


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, 'covers')
    os.makedirs(out, exist_ok=True)
    # 2590x1457 source: the action (stunned robots, bomb) is in the upper middle, the blue lower left is quiet.
    make('cover_1920x1080.png', (1920, 1080), (0, 0, 2590, 1457), 230, 58, ('left', 96, 80),
         dict(left=(0.93, 0.7), bottom=(0.9, 0.55)), out)
    make('banner_1920x480.png', (1920, 480), (0, 0, 2590, 648), 170, 36, ('left', 80, 46),
         dict(left=(0.92, 0.62), bottom=(0.5, 0.45)), out)
    make('thumb_1024x1024.png', (1024, 1024), (640, 0, 2097, 1457), 150, 38, ('center', 0, 44),
         dict(bottom=(0.93, 0.5)), out)


if __name__ == '__main__':
    main()
