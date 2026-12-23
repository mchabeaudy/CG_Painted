"""Generates the metal textures of the viewer: the paint sheets and the walls.

- paint-<player>.png: 4 x 4 squares cut out of one brushed metal sheet painted in the colour of the player.
  Its soft reflections run across the squares, and the sheet repeats every four squares.
- wall-<sides>.png: raised steel wall. <sides> is the sum of the sides joined to another wall
  (up 1, right 2, down 4, left 8); the front face shows when the square below is not a wall.
- wear-<n>.png: light wear (dull stains, thin scratches) laid over a wall, so that walls are not all alike.
- background.png: only its two side columns (dark steel plates and the painted plate of each score, see
  Layout.java); the chrome frame of the board in the middle is kept from the existing file.
"""
import sys

import numpy as np
from PIL import Image, ImageDraw

OUT = sys.argv[1]
N = 96          # size of a square
SHEET = 4       # squares per side of a paint sheet
SS = 4          # supersampling of the walls
W = N * SS
PLAYER = [(0x2C, 0x6B, 0xFF), (0xFF, 0x6A, 0x1A), (0x42, 0xB8, 0xFF), (0xFF, 0xAE, 0x24)]  # Palette.PLAYER
WEAR_COUNT = 8


def noise(size, sx, sy, seed):
    """Gaussian noise blurred by (sx, sy) pixels, mean 0 and deviation 1; it wraps around."""
    values = np.random.default_rng(seed).normal(size=(size, size))
    u, v = np.fft.fftfreq(size)[None, :], np.fft.fftfreq(size)[:, None]
    blurred = np.real(np.fft.ifft2(np.fft.fft2(values) * np.exp(-2 * np.pi ** 2 * ((u * sx) ** 2 + (v * sy) ** 2))))
    return (blurred - blurred.mean()) / blurred.std()


# ------------------------------------------------------------ paint
def square_mask():
    m = Image.new('L', (W, W), 0)
    ImageDraw.Draw(m).rounded_rectangle([2 * SS, 2 * SS, W - 2 * SS - 1, W - 2 * SS - 1], 9 * SS, fill=255)
    return m.resize((N, N), Image.LANCZOS)


def paint_light():
    """Light of the sheet, in [-1, 1]: 0 is the plain colour."""
    size = N * SHEET
    y, x = np.mgrid[0:size, 0:size] / N
    wide = noise(size, 70, 70, 11)
    phase = (x + y) * 2 * np.pi / SHEET
    waves = np.sin(2 * phase + .55 * wide) + .45 * np.sin(3 * phase + .7 * wide + 1)
    soft = np.clip((waves + .5) / 1.9, 0, 1)
    soft = soft * soft * (3 - 2 * soft)
    light = -.40 + .30 * soft + .05 * wide + .09 * noise(size, 24, .5, 1)
    # bevel of each square: light on the top left, dark on the bottom right
    b, a = np.mgrid[0:N, 0:N] / (N - 1)
    edge = np.clip(1 - np.minimum.reduce([a, b, 1 - a, 1 - b]) / .06, 0, 1) * .33
    return np.clip(light + np.tile(np.where(a + b < 1, edge, -edge), (SHEET, SHEET)), -1, 1)[..., None]


def paint_sheets():
    light = paint_light()
    mask = Image.fromarray(np.tile(np.array(square_mask()), (SHEET, SHEET)))
    for player, color in enumerate(PLAYER):
        c = np.array(color) / 255
        rgb = np.where(light < 0, c + c * .70 * light, c + (1 - c) * .65 * light)
        img = Image.fromarray((np.clip(rgb, 0, 1) * 255).astype('uint8')).convert('RGBA')
        img.putalpha(mask)
        img.quantize(256, method=Image.FASTOCTREE, dither=Image.FLOYDSTEINBERG).save(
            '%s/paint-%d.png' % (OUT, player), optimize=True)


# ------------------------------------------------------------ walls
GRAIN = noise(W, 60, 2, 1)
FRONT = int(.17 * W)    # height of the front face
MARGIN = int(.02 * W)
RADIUS = int(.09 * W)
RIM = int(.03 * W)


def brushed(color, amount=5):
    pixels = np.clip(np.array(color, float) + GRAIN[..., None] * amount, 0, 255)
    return Image.fromarray(pixels.astype('uint8')).convert('RGBA')


def bolt(d, x, y, r):
    d.ellipse([x - r, y - r, x + r, y + r], fill=(22, 26, 36))
    d.ellipse([x - r * .75, y - r * .8, x + r * .75, y + r * .7], fill=(126, 137, 156))
    d.line([x - r * .4, y + r * .3, x + r * .4, y - r * .3], fill=(50, 57, 72), width=max(2, int(r * .25)))


def wall(sides):
    up, right, down, left = (bool(sides & bit) for bit in (1, 2, 4, 8))
    # joined sides extend out of the image: no edge and no rounded corner there
    x0, x1 = -W if left else MARGIN, 2 * W if right else W - MARGIN
    y0, y1 = -W if up else 0, 2 * W if down else W - MARGIN
    top = y1 if down else y1 - FRONT
    img = Image.new('RGBA', (W, W), (0, 0, 0, 0))

    def fill(color, box, radius=RADIUS, amount=5):
        m = Image.new('L', (W, W), 0)
        ImageDraw.Draw(m).rounded_rectangle(box, radius, fill=255)
        img.paste(brushed(color, amount), (0, 0), m)

    fill((33, 38, 51), [x0, y0, x1, y1], amount=3.5)                                  # front face
    fill((140, 151, 172), [x0, y0, x1, top])                                          # light edge
    fill((52, 60, 78), [x0 + RIM, y0 + RIM, x1, top])                                 # dark edge
    fill((82, 92, 113), [x0 + RIM, y0 + RIM, x1 - RIM, top - RIM], RADIUS - RIM)      # top face
    d = ImageDraw.Draw(img)
    near, far = int(.17 * W), W - int(.17 * W)
    low = far if down else far - FRONT
    for x, y, joined in ((near, near, left or up), (far, near, right or up),
                         (near, low, left or down), (far, low, right or down)):
        if not joined:
            bolt(d, x, y, int(.045 * W))
    # weld line with the next wall
    if right:
        d.rectangle([W - 3, int(.10 * W), W, W if down else top - int(.08 * W)], fill=(40, 47, 62))
    if down:
        d.rectangle([int(.10 * W), W - 3, W - int(.10 * W), W], fill=(40, 47, 62))
    img.resize((N, N), Image.LANCZOS).quantize(128, method=Image.FASTOCTREE).save(
        '%s/wall-%d.png' % (OUT, sides), optimize=True)


def wear(n):
    """Dull stains and one to three scratches, on the part of the square that is the top face of any wall."""
    y, x = np.mgrid[0:W, 0:W] / W
    window = np.clip(np.minimum.reduce([x - .06, .94 - x, y - .07, .76 - y]) / .10, 0, 1)
    stains = np.clip(noise(W, 26, 18, 40 + n) - .9, 0, 1.1) * window
    img = Image.new('RGBA', (W, W), (30, 35, 48, 0))
    img.putalpha(Image.fromarray((stains * 62).astype('uint8')))
    rnd = np.random.default_rng(100 + n)
    scratches = Image.new('RGBA', (W, W), (160, 170, 190, 0))
    d = ImageDraw.Draw(scratches)
    for _ in range(rnd.integers(1, 4)):
        a, b, length, slope = rnd.uniform(.12, .7), rnd.uniform(.18, .65), rnd.uniform(.06, .16), rnd.uniform(-.6, -.2)
        d.line([int(a * W), int(b * W), int((a + length) * W), int((b + length * slope) * W)],
               fill=(160, 170, 190, 75), width=4)
    Image.alpha_composite(img, scratches).resize((N, N), Image.LANCZOS).save('%s/wear-%d.png' % (OUT, n), optimize=True)


# ------------------------------------------------------------ background
COLUMNS = ((0, 271), (1646, 1920))      # side columns, around the frame of the board
SCORE_PLATES = ((14, 24, 244, 140), (1662, 24, 244, 140))   # Layout.scorePlate: x, y, width, height


def painted_plate(player, width, height):
    """One piece of the painted sheet (without the edges of the squares), with a bevel."""
    big = noise(512, 70, 70, 11)[:height, :width]
    y, x = np.mgrid[0:height, 0:width] / N
    waves = np.clip((np.sin((x + y) * np.pi + .55 * big) + .5) / 1.5, 0, 1)
    light = -.42 + .34 * waves + .09 * noise(512, 24, .5, 1)[:height, :width]
    c = np.array(PLAYER[player]) / 255
    light = light[..., None]
    rgb = np.where(light < 0, c + c * .70 * light, c + (1 - c) * .65 * light)
    plate = Image.fromarray((np.clip(rgb, 0, 1) * 255).astype('uint8')).convert('RGBA')
    ImageDraw.Draw(plate).rounded_rectangle([1, 1, width - 2, height - 2], 12, outline=(255, 255, 255, 90), width=3)
    mask = Image.new('L', (width * SS, height * SS), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, width * SS - 1, height * SS - 1], 13 * SS, fill=255)
    plate.putalpha(mask.resize((width, height), Image.LANCZOS))
    return plate


def background():
    img = Image.open('%s/background.png' % OUT).convert('RGB')
    grain = noise(1080, 60, 1, 5)
    for x0, x1 in COLUMNS:
        width = x1 - x0
        steel = np.array([25, 29, 38]) + grain[:, :width, None] * 1.6
        column = Image.fromarray(np.clip(steel, 0, 255).astype('uint8'))
        d = ImageDraw.Draw(column)
        for y in range(0, 1080, 270):      # four plates, bolted at the corners
            d.line([0, y, width, y], fill=(9, 11, 16), width=3)
            d.line([0, y + 2, width, y + 2], fill=(52, 60, 78))
            for cx in (7, width - 8):
                for cy in (y + 13, y + 258):
                    d.ellipse([cx - 4, cy - 4, cx + 4, cy + 4], fill=(82, 92, 113), outline=(9, 11, 16))
        img.paste(column, (x0, 0))
    for player, (x, y, width, height) in enumerate(SCORE_PLATES):
        ImageDraw.Draw(img).rounded_rectangle([x, y + 5, x + width - 1, y + height + 4], 13, fill=(9, 11, 16))
        plate = painted_plate(player, width, height)
        img.paste(plate, (x, y), plate)
    img.quantize(256, method=Image.MEDIANCUT, dither=Image.FLOYDSTEINBERG).save('%s/background.png' % OUT, optimize=True)


background()
paint_sheets()
for s in range(16):
    wall(s)
for k in range(WEAR_COUNT):
    wear(k)
