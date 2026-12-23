#!/usr/bin/env python3
"""Builds the CodinGame cover images of Painted with Pillow.

Source: tools/assets/cover_source.jpg, the board of the viewer (league 3 replay of seed 23, turn 22, rendered with
Playwright at deviceScaleFactor 4, HUD cropped out). The title is drawn with the game bitmap font
(src/main/resources/view/assets/font/americanCaptain.*).

    python3 tools/assets/make_cover.py [output_dir]      # default: covers
"""
import os
import re
import sys
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
FONT_DIR = os.path.join(ROOT, 'src/main/resources/view/assets/font')
SOURCE = os.path.join(HERE, 'cover_source.jpg')
ASSETS = os.path.join(ROOT, 'src/main/resources/view/assets')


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


def brushed_paint(player, size):
    """A strip of the metal paint of the player, cut out of one square of its sheet (without the edges)."""
    sheet = Image.open(os.path.join(ASSETS, 'paint-%d.png' % player)).convert('RGBA').convert('RGB')
    cell = sheet.width // 4
    square = sheet.crop((cell // 6, cell // 6, cell * 5 // 6, cell * 5 // 6))
    strip = square.crop((0, 0, square.width, max(4, square.width // 5)))
    return strip.resize(size, Image.BICUBIC)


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
    bar_mask = Image.new('L', (t.width, bar))
    ImageDraw.Draw(bar_mask).rounded_rectangle((0, 0, t.width - 1, bar - 1), bar // 2, fill=255)
    paint = brushed_paint(0, (t.width, bar))
    split = Image.new('L', (t.width, bar))
    ImageDraw.Draw(split).polygon([(t.width // 2 + bar, 0), (t.width, 0), (t.width, bar), (t.width // 2 - bar, bar)], fill=255)
    paint.paste(brushed_paint(1, (t.width, bar)), (0, 0), split)
    blk.paste(paint, (o, by), bar_mask)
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
    # soft dark area behind the title, so that nothing of the board shows between its letters
    veil = Image.new('L', size, 0)
    ImageDraw.Draw(veil).rectangle((0, pos[1] + 30, pos[0] + blk.width - 40, h), fill=235)
    img.paste((4, 6, 16, 255), (0, 0), veil.filter(ImageFilter.GaussianBlur(45)))
    img.alpha_composite(blk, pos)
    img = img.convert('RGB')
    path = os.path.join(out, name)
    img.save(path, optimize=True)
    # no palette: 256 colours turn the portals grey
    print(path, os.path.getsize(path) // 1024, 'KB')
    return img


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, 'covers')
    os.makedirs(out, exist_ok=True)
    # the crop starts on the third row: the explosion, the portals and the robots are above the title.
    make('cover_1920x1080.png', (1920, 1080), (8, 278, 2592, 1732), 230, 58, ('left', 96, 80),
         dict(left=(0.93, 0.7), bottom=(0.9, 0.55)), out)


if __name__ == '__main__':
    main()
