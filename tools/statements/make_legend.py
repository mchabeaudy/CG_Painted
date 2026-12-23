#!/usr/bin/env python3
"""Draws the small images of the statement legend and diagrams with the viewer art.

They are the viewer sprites (src/main/resources/view/assets) composed like the viewer does: ground, paint in the
colour of the player, walls, robots on their base (Palette.ROBOT tint, Palette.PLAYER_DARK base), bombs, portals.
Not run by hand: gen.py imports make() and composes the PNGs of statement-assets/. Needs Pillow.
"""
import os
import sys

from PIL import Image, ImageDraw

ROOT = sys.argv[1] if len(sys.argv) > 1 else '.'
ART = os.path.join(ROOT, 'src/main/resources/view/assets')
S = 64  # image size, displayed at 24 to 40 px

PLAYER = [0x2C6BFF, 0xFF6A1A, 0x42B8FF, 0xFFAE24]
ROBOT = [0xD6E2FF, 0xFFDCC8, 0xDDF3FF, 0xFFEFC8]
PORTAL, PORTAL_LIGHT = 0xB05CFF, 0xDDB8FF
DARK = [0x0B2556, 0x5C2305, 0x0B3A5C, 0x5C3A05]


def rgb(v):
    return (v >> 16 & 255, v >> 8 & 255, v & 255)


def art(name, size):
    return Image.open(os.path.join(ART, name + '.png')).convert('RGBA').resize((size, size), Image.LANCZOS)


def tint(im, color):
    r, g, b, a = im.split()
    cr, cg, cb = rgb(color)
    mul = lambda ch, k: ch.point(lambda v: v * k // 255)
    return Image.merge('RGBA', (mul(r, cr), mul(g, cg), mul(b, cb), a))


def over(base, im, x=0, y=0, alpha=1.0):
    if alpha < 1:
        im = im.copy()
        im.putalpha(im.getchannel('A').point(lambda v: int(v * alpha)))
    layer = Image.new('RGBA', base.size, (0, 0, 0, 0))
    layer.paste(im, (x, y))
    base.alpha_composite(layer)


def centered(base, im, size):
    over(base, im, (S - size) // 2, (S - size) // 2)


def ground():
    return art('ground', S)


def floor(owner=None):
    im = ground()
    if owner is not None:
        sheet = Image.open(os.path.join(ART, 'paint-%d.png' % owner)).convert('RGBA')
        over(im, sheet.crop((96, 0, 192, 96)).resize((S, S), Image.LANCZOS))  # one square of the 4 x 4 sheet
    return im


def robot(im, player, painter, facing):
    """The robot on its base, reduced so that the ring in the colour of the player fits in the square."""
    size = S * 3 // 2
    layer = Image.new('RGBA', (size, size), (0, 0, 0, 0))

    def put(sprite):
        over(layer, sprite, (size - sprite.width) // 2, (size - sprite.height) // 2)

    put(tint(art('glow', S * 3 // 2), 0x000000))
    if not painter:
        put(art('spikes', int(S * 1.42)))
    ring = max(4, S // 12)
    disc = Image.new('RGBA', (size * 4, size * 4), (0, 0, 0, 0))
    d = ImageDraw.Draw(disc)
    c, r = size * 2, S * 47 // 100 * 4
    box = [c - r, c - r, c + r, c + r]
    outer = [v + (-ring if k < 2 else ring) * 2 for k, v in enumerate(box)]
    d.ellipse([v + (-8 if k < 2 else 8) for k, v in enumerate(outer)], fill=(255, 255, 255, 255))
    d.ellipse(outer, fill=rgb(PLAYER[player]) + (255,))
    d.ellipse([v + (ring if k < 2 else -ring) * 2 for k, v in enumerate(box)], fill=rgb(DARK[player]) + (255,))
    put(disc.resize((size, size), Image.LANCZOS))
    if not painter:
        put(tint(art('spikes', int(S * 1.26)), PLAYER[player]))
    put(tint(art('robot-%s-%s' % ('painter' if painter else 'attacker', facing), S * 112 // 100), ROBOT[player]))
    over(im, layer.resize((S, S), Image.LANCZOS))


def bomb(im, owner, arrow='r'):
    d = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(d).ellipse([S // 2 - S * 38 // 100, S // 2 - S * 38 // 100, S // 2 + S * 38 // 100,
                               S // 2 + S * 38 // 100], fill=(5, 7, 11, 153))
    over(im, d)
    glow = tint(art('glow', S * 5 // 4), PLAYER[owner])
    g = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    g.paste(glow, ((S - glow.width) // 2, (S - glow.height) // 2))
    r, gg, b, a = g.split()
    lay = Image.merge('RGBA', (r, gg, b, a.point(lambda v: v // 2)))
    over(im, lay)
    over(im, tint(art('ring', S * 9 // 10), PLAYER[owner]), S * 1 // 20, S * 1 // 20)
    sz = S * 72 // 100
    for name, color in (('bomb', 0xFFFFFF), ('bomb-paint', PLAYER[owner]), ('bomb-light', 0xFFFFFF)):
        centered(im, tint(art(name, sz), color), sz)
    spark = art('spark', sz * 55 // 100)
    over(im, spark, S // 2 + sz * 40 // 100 - spark.width // 2, S // 2 - sz * 39 // 100 - spark.height // 2)
    # arrow on the edge, pointing right (as the viewer polygon), rotated for the direction
    big = Image.new('RGBA', (S * 4, S * 4), (0, 0, 0, 0))
    c = S * 2
    t = S * 4
    pts = [(c + t // 2, c), (c + t * 3 // 10, c - t * 13 // 100), (c + t * 3 // 10, c + t * 13 // 100)]
    ImageDraw.Draw(big).polygon(pts, fill=(255, 255, 255, 255))
    big = big.rotate({'r': 0, 'd': -90, 'l': 180, 'u': 90}[arrow], resample=Image.BICUBIC)
    over(im, big.resize((S, S), Image.LANCZOS))


def star(im):
    """Explosion burst marking the impact square (yellow star with a dark outline)."""
    import math
    big = Image.new('RGBA', (S * 4, S * 4), (0, 0, 0, 0))
    c = S * 2
    pts = []
    for k in range(16):
        r = S * 4 * (0.44 if k % 2 == 0 else 0.23)
        a = k * math.pi / 8 - math.pi / 2
        pts.append((c + r * math.cos(a), c + r * math.sin(a)))
    d = ImageDraw.Draw(big)
    d.polygon(pts, fill=(255, 226, 90, 255), outline=(40, 20, 0, 255))
    d.line(pts + [pts[0]], fill=(40, 20, 0, 255), width=10)
    inner = [(c + (x - c) * 0.45, c + (y - c) * 0.45) for x, y in pts]
    d.polygon(inner, fill=(255, 255, 235, 255))
    over(im, big.resize((S, S), Image.LANCZOS))


def trail(im):
    """Faint chevron showing the path of a rolling bomb."""
    big = Image.new('RGBA', (S * 4, S * 4), (0, 0, 0, 0))
    c = S * 2
    t = S * 4
    ImageDraw.Draw(big).polygon([(c + t // 8, c), (c - t // 12, c - t // 6), (c - t // 12, c + t // 6)],
                                fill=(255, 255, 255, 120))
    over(im, big.resize((S, S), Image.LANCZOS))


def make():
    out = {}
    out['neutral'] = floor()
    out['paint-0'] = floor(0)
    out['paint-1'] = floor(1)
    w = ground()
    over(w, art('wall-0', S))
    out['wall'] = w
    for key, owner, painter, player, facing in (
            ('painter-0', 0, True, 0, 'r'), ('attacker-0', 0, False, 2, 'r'),
            ('painter-1', 1, True, 1, 'l'), ('attacker-1', 1, False, 3, 'l')):
        im = floor(owner)
        robot(im, player, painter, facing)
        out[key] = im
    n = floor()
    robot(n, 0, True, 'r')
    out['painter-n'] = n
    n = floor()
    robot(n, 2, False, 'r')
    out['attacker-n'] = n
    n = floor()
    robot(n, 1, True, 'l')
    out['painter-en'] = n
    n = floor()
    robot(n, 3, False, 'l')
    out['attacker-en'] = n
    im = floor()
    bomb(im, 0)
    out['bomb'] = im
    im = floor()
    over(im, art('portal-0', S))
    for size, color, alpha in ((S * 78 // 100, PORTAL, 0.45), (S * 62 // 100, PORTAL_LIGHT, 1)):
        over(im, tint(art('vortex', size), color), (S - size) // 2, (S - size) // 2, alpha)
    out['portal'] = im
    im = floor(0)
    star(im)
    out['impact'] = im
    im = floor()
    trail(im)
    out['trail'] = im
    return out
