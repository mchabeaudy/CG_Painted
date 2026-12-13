"""Generates the Painted viewer assets (white tintable paint art, dark sci-fi ground)."""
import math, random, sys
from PIL import Image, ImageDraw, ImageFilter, ImageChops

OUT = sys.argv[1]
SS = 4  # supersampling
random.seed(7)

def save(img, name, size, colors=None):
    img = img.resize(size, Image.LANCZOS)
    if colors:
        img = img.quantize(colors=colors, method=Image.FASTOCTREE, dither=Image.NONE)
    img.save(OUT + '/' + name, optimize=True)

def noise(size, amp, blur=0.0, seed=1):
    rnd = random.Random(seed)
    w, h = size
    im = Image.new('L', (w, h))
    im.putdata([128 + int(rnd.uniform(-amp, amp)) for _ in range(w * h)])
    if blur:
        im = im.filter(ImageFilter.GaussianBlur(blur))
    return im

def rounded_mask(size, inset, radius):
    m = Image.new('L', size, 0)
    ImageDraw.Draw(m).rounded_rectangle([inset, inset, size[0] - 1 - inset, size[1] - 1 - inset], radius, fill=255)
    return m

def vgrad(size, top, bottom):
    w, h = size
    g = Image.new('L', (1, h))
    g.putdata([int(top + (bottom - top) * y / (h - 1)) for y in range(h)])
    return g.resize((w, h))

def dgrad(size, a, b):
    """diagonal gradient, value a at top-left, b at bottom-right"""
    w, h = size
    g = Image.new('L', (w, h))
    g.putdata([int(a + (b - a) * ((x + y) / (w + h - 2))) for y in range(h) for x in range(w)])
    return g

# ------------------------------------------------------------ paint tile (white, tintable)
def paint_tile():
    S = 96 * SS
    size = (S, S)
    inset, r = 3 * SS, 20 * SS
    shape = rounded_mask(size, inset, r)
    # vertical shading: bright top, darker bottom (reads as a glossy blob of paint)
    lum = vgrad(size, 255, 175)
    # darker rim all around
    rim = shape.filter(ImageFilter.GaussianBlur(6 * SS))
    lum = ImageChops.multiply(lum, Image.eval(rim, lambda v: 150 + v * 105 // 255))
    # inner bevel: light top-left inner edge
    shifted = ImageChops.offset(shape, 3 * SS, 3 * SS)
    edge = ImageChops.subtract(shape, shifted).filter(ImageFilter.GaussianBlur(1.5 * SS))
    lum = ImageChops.add(lum, Image.eval(edge, lambda v: v // 2))
    # dark bottom-right inner edge
    shifted2 = ImageChops.offset(shape, -3 * SS, -3 * SS)
    edge2 = ImageChops.subtract(shape, shifted2).filter(ImageFilter.GaussianBlur(1.5 * SS))
    lum = ImageChops.subtract(lum, Image.eval(edge2, lambda v: v // 3))
    # brush texture
    tex = noise((S // (12 * SS), S // (4 * SS)), 14, 0, 3).resize(size, Image.BICUBIC).filter(ImageFilter.GaussianBlur(2 * SS))
    lum = ImageChops.add(lum, tex, 1, -128)
    img = Image.merge('RGBA', (lum, lum, lum, shape))
    white = [Image.new('L', size, 255)] * 3
    gloss = Image.new('L', size, 0)
    ImageDraw.Draw(gloss).rounded_rectangle([12 * SS, 9 * SS, 84 * SS, 36 * SS], 14 * SS, fill=120)
    gloss = ImageChops.multiply(gloss.filter(ImageFilter.GaussianBlur(4 * SS)), shape)
    img = Image.alpha_composite(img, Image.merge('RGBA', (*white, gloss)))
    dot = Image.new('L', size, 0)
    ImageDraw.Draw(dot).ellipse([15 * SS, 12 * SS, 29 * SS, 21 * SS], fill=230)
    dot = dot.filter(ImageFilter.GaussianBlur(1.5 * SS))
    img = Image.alpha_composite(img, Image.merge('RGBA', (*white, dot)))
    save(img, 'paint.png', (96, 96))

# ------------------------------------------------------------ ground tile (dark metal plate)
def ground_tile():
    S = 96 * SS
    size = (S, S)
    img = Image.new('RGBA', size, (14, 18, 27, 255))
    d = ImageDraw.Draw(img)
    # plate
    d.rounded_rectangle([2 * SS, 2 * SS, S - 1 - 2 * SS, S - 1 - 2 * SS], 6 * SS, fill=(30, 37, 52, 255))
    # bevel: light top-left edge, dark bottom-right edge
    d.rounded_rectangle([2 * SS, 2 * SS, S - 1 - 2 * SS, S - 1 - 2 * SS], 6 * SS, outline=(46, 56, 76, 255), width=2 * SS)
    d.line([8 * SS, S - 3 * SS, S - 8 * SS, S - 3 * SS], fill=(16, 20, 30, 255), width=2 * SS)
    d.line([S - 3 * SS, 8 * SS, S - 3 * SS, S - 8 * SS], fill=(16, 20, 30, 255), width=2 * SS)
    # faint inner panel lines
    d.rounded_rectangle([14 * SS, 14 * SS, S - 1 - 14 * SS, S - 1 - 14 * SS], 4 * SS, outline=(36, 44, 62, 255), width=SS)
    # rivets
    for cx, cy in [(9, 9), (87, 9), (9, 87), (87, 87)]:
        d.ellipse([(cx - 2) * SS, (cy - 2) * SS, (cx + 2) * SS, (cy + 2) * SS], fill=(54, 64, 86, 255))
    # noise texture
    n = noise((S // SS, S // SS), 7, 0, 5).resize(size)
    r, g, b, a = img.split()
    r = ImageChops.add(r, n, 1, -128); g = ImageChops.add(g, n, 1, -128); b = ImageChops.add(b, n, 1, -128)
    img = Image.merge('RGBA', (r, g, b, a))
    save(img.convert('RGB'), 'ground.png', (96, 96), colors=64)

# ------------------------------------------------------------ wall (raised steel block)
def wall_tile():
    S = 96 * SS
    size = (S, S)
    img = Image.new('RGBA', size, (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # dark outline / side
    d.rounded_rectangle([1 * SS, 1 * SS, S - 1 - 1 * SS, S - 1 - 1 * SS], 10 * SS, fill=(22, 26, 34, 255))
    # side (bottom thickness)
    d.rounded_rectangle([3 * SS, 3 * SS, S - 1 - 3 * SS, S - 1 - 3 * SS], 9 * SS, fill=(70, 80, 98, 255))
    # top face with gradient
    top = Image.new('RGBA', size, (0, 0, 0, 0))
    face_mask = rounded_mask(size, 0, 0)
    face_mask = Image.new('L', size, 0)
    ImageDraw.Draw(face_mask).rounded_rectangle([5 * SS, 4 * SS, S - 1 - 5 * SS, S - 1 - 12 * SS], 8 * SS, fill=255)
    gl = vgrad(size, 175, 120)
    face = Image.merge('RGBA', (Image.eval(gl, lambda v: v * 0.86), Image.eval(gl, lambda v: v * 0.92), gl, face_mask))
    img = Image.alpha_composite(img, face)
    d = ImageDraw.Draw(img)
    # top highlight edge
    d.rounded_rectangle([5 * SS, 4 * SS, S - 1 - 5 * SS, S - 1 - 12 * SS], 8 * SS, outline=(205, 215, 232, 255), width=2 * SS)
    # inner recessed panel with chevrons
    d.rounded_rectangle([20 * SS, 17 * SS, S - 1 - 20 * SS, S - 1 - 26 * SS], 5 * SS, fill=(88, 99, 120, 255), outline=(60, 68, 84, 255), width=2 * SS)
    for i in range(3):
        y = (30 + i * 10) * SS
        d.line([30 * SS, y, 48 * SS, y - 6 * SS, 66 * SS, y], fill=(130, 142, 165, 255), width=3 * SS)
    # rivets on face
    for cx, cy in [(12, 11), (84, 11), (12, 74), (84, 74)]:
        d.ellipse([(cx - 3) * SS, (cy - 3) * SS, (cx + 3) * SS, (cy + 3) * SS], fill=(95, 105, 125, 255), outline=(215, 222, 235, 255), width=SS)
    save(img, 'wall.png', (96, 96))

def wall_shadow():
    S = 96 * SS
    size = (S, S)
    m = Image.new('L', size, 0)
    ImageDraw.Draw(m).rounded_rectangle([10 * SS, 10 * SS, S - 10 * SS, S - 10 * SS], 14 * SS, fill=170)
    m = m.filter(ImageFilter.GaussianBlur(7 * SS))
    img = Image.merge('RGBA', (Image.new('L', size, 0),) * 3 + (m,))
    save(img, 'shadow.png', (48, 48))

# ------------------------------------------------------------ splash (white paint splat)
def blob_points(cx, cy, r, n, jitter, rnd):
    pts = []
    for i in range(n):
        a = 2 * math.pi * i / n
        rr = r * (1 + rnd.uniform(-jitter, jitter))
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    return pts

def splash():
    S = 128 * SS
    size = (S, S)
    rnd = random.Random(11)
    m = Image.new('L', size, 0)
    d = ImageDraw.Draw(m)
    c = S / 2
    d.polygon(blob_points(c, c, 30 * SS, 18, 0.25, rnd), fill=255)
    # arms with droplets
    for i in range(9):
        a = 2 * math.pi * i / 9 + rnd.uniform(-0.2, 0.2)
        L = rnd.uniform(36, 54) * SS
        w = rnd.uniform(5, 9) * SS
        x1, y1 = c + L * math.cos(a), c + L * math.sin(a)
        d.line([c, c, x1, y1], fill=255, width=int(w))
        d.ellipse([x1 - w * 0.9, y1 - w * 0.9, x1 + w * 0.9, y1 + w * 0.9], fill=255)
        dl = L + rnd.uniform(8, 12) * SS
        x2, y2 = c + dl * math.cos(a + 0.12), c + dl * math.sin(a + 0.12)
        r2 = rnd.uniform(2.5, 5) * SS
        d.ellipse([x2 - r2, y2 - r2, x2 + r2, y2 + r2], fill=255)
    m = m.filter(ImageFilter.GaussianBlur(2 * SS)).point(lambda v: 255 if v > 120 else int(v * 2.1))
    lum = Image.new('L', size, 235)
    hl = Image.new('L', size, 0)
    ImageDraw.Draw(hl).ellipse([c - 22 * SS, c - 24 * SS, c + 4 * SS, c - 6 * SS], fill=255)
    hl = hl.filter(ImageFilter.GaussianBlur(5 * SS))
    lum = ImageChops.add(lum, hl)
    img = Image.merge('RGBA', (lum, lum, lum, m))
    save(img, 'splash.png', (96, 96))

def ring():
    S = 128 * SS
    size = (S, S)
    m = Image.new('L', size, 0)
    d = ImageDraw.Draw(m)
    d.ellipse([8 * SS, 8 * SS, S - 8 * SS, S - 8 * SS], outline=255, width=10 * SS)
    m = m.filter(ImageFilter.GaussianBlur(3 * SS))
    inner = Image.new('L', size, 0)
    ImageDraw.Draw(inner).ellipse([14 * SS, 14 * SS, S - 14 * SS, S - 14 * SS], fill=60)
    inner = inner.filter(ImageFilter.GaussianBlur(10 * SS))
    m = ImageChops.lighter(m, inner)
    img = Image.merge('RGBA', (Image.new('L', size, 255),) * 3 + (m,))
    save(img, 'ring.png', (128, 128))

def glow():
    S = 64 * SS
    size = (S, S)
    m = Image.new('L', size, 0)
    ImageDraw.Draw(m).ellipse([12 * SS, 12 * SS, S - 12 * SS, S - 12 * SS], fill=255)
    m = m.filter(ImageFilter.GaussianBlur(9 * SS))
    img = Image.merge('RGBA', (Image.new('L', size, 255),) * 3 + (m,))
    save(img, 'glow.png', (64, 64))

def pixel():
    """small square with a bevel: the debris of a crashed robot"""
    S = 32 * SS
    size = (S, S)
    lum = Image.new('L', size, 255)
    ImageDraw.Draw(lum).rectangle([S // 2, S // 2, S - 1, S - 1], fill=215)
    m = Image.new('L', size, 0)
    ImageDraw.Draw(m).rectangle([2 * SS, 2 * SS, S - 2 * SS, S - 2 * SS], fill=255)
    img = Image.merge('RGBA', (lum, lum, lum, m))
    save(img, 'pixel.png', (32, 32))

def burst():
    """eight pointed flash, for explosions and bomb clashes"""
    S = 128 * SS
    size = (S, S)
    m = Image.new('L', size, 0)
    d = ImageDraw.Draw(m)
    c = S / 2
    pts = []
    for i in range(32):
        a = i * math.pi / 16
        r = (60 if i % 4 == 0 else 22 if i % 2 == 0 else 34) * SS
        pts.append((c + r * math.cos(a), c + r * math.sin(a)))
    d.polygon(pts, fill=255)
    m = m.filter(ImageFilter.GaussianBlur(1.5 * SS))
    core = Image.new('L', size, 0)
    ImageDraw.Draw(core).ellipse([c - 26 * SS, c - 26 * SS, c + 26 * SS, c + 26 * SS], fill=255)
    core = core.filter(ImageFilter.GaussianBlur(10 * SS))
    m = ImageChops.lighter(m, core)
    img = Image.merge('RGBA', (Image.new('L', size, 255),) * 3 + (m,))
    save(img, 'burst.png', (128, 128))

def _white(m, size):
    return Image.merge('RGBA', (Image.new('L', size, 255),) * 3 + (m,))

def brush():
    """role badge of painters: a paint brush (diagonal, bristles at the bottom left) and a drop"""
    S = 96 * SS
    size = (S, S)
    m = Image.new('L', size, 0)
    d = ImageDraw.Draw(m)
    # handle (top right), ferrule, bristle tuft (bottom left)
    d.line([(60 * SS, 36 * SS), (86 * SS, 10 * SS)], fill=255, width=11 * SS)
    d.ellipse([79 * SS, 3 * SS, 93 * SS, 17 * SS], fill=255)
    d.polygon([(50 * SS, 28 * SS), (68 * SS, 46 * SS), (60 * SS, 56 * SS), (40 * SS, 36 * SS)], fill=255)
    d.polygon([(40 * SS, 38 * SS), (58 * SS, 56 * SS), (30 * SS, 80 * SS), (10 * SS, 88 * SS), (8 * SS, 72 * SS)], fill=255)
    m = m.filter(ImageFilter.GaussianBlur(0.7 * SS))
    # a gap between the ferrule and the bristles
    gap = Image.new('L', size, 0)
    ImageDraw.Draw(gap).line([(36 * SS, 36 * SS), (58 * SS, 58 * SS)], fill=255, width=3 * SS)
    m = ImageChops.subtract(m, gap.filter(ImageFilter.GaussianBlur(0.5 * SS)))
    save(_white(m, size), 'brush.png', (96, 96))

def fist():
    """role badge of attackers: a clenched fist"""
    S = 96 * SS
    size = (S, S)
    m = Image.new('L', size, 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle([20 * SS, 38 * SS, 78 * SS, 84 * SS], 12 * SS, fill=255)       # palm
    for i in range(4):                                                                 # knuckles
        x0 = 20 + i * 14.5
        d.rounded_rectangle([x0 * SS, 14 * SS, (x0 + 13.5) * SS, 52 * SS], 6.5 * SS, fill=255)
    d.rounded_rectangle([4 * SS, 42 * SS, 30 * SS, 62 * SS], 9 * SS, fill=255)         # thumb
    m = m.filter(ImageFilter.GaussianBlur(0.7 * SS))
    # finger separations
    cut = Image.new('L', size, 0)
    cd = ImageDraw.Draw(cut)
    for i in range(1, 4):
        x = (20 + i * 14.5) * SS
        cd.line([(x, 28 * SS), (x, 50 * SS)], fill=255, width=2 * SS)
    cd.line([(30 * SS, 52 * SS), (78 * SS, 52 * SS)], fill=255, width=2 * SS)
    m = ImageChops.subtract(m, cut.filter(ImageFilter.GaussianBlur(0.4 * SS)))
    save(_white(m, size), 'fist.png', (96, 96))

def spikes():
    """base of attackers: a ring with eight spikes (painters stand on a round disc)"""
    S = 192 * SS
    size = (S, S)
    c = S / 2
    m = Image.new('L', size, 0)
    d = ImageDraw.Draw(m)
    pts = []
    for i in range(16):
        a = -math.pi / 2 + i * math.pi / 8
        r = (96 if i % 2 == 0 else 80) * SS
        pts.append((c + r * math.cos(a), c + r * math.sin(a)))
    d.polygon(pts, fill=255)
    inner = 68 * SS
    d.ellipse([c - inner, c - inner, c + inner, c + inner], fill=0)
    m = m.filter(ImageFilter.GaussianBlur(0.8 * SS))
    save(_white(m, size), 'spikes.png', (192, 192))

def streak():
    """dash motion trail: tapered bar, bright head on the right"""
    W, H = 256 * SS, 64 * SS
    m = Image.new('L', (W, H), 0)
    px = m.load()
    for x in range(0, W, 2):
        t = x / W
        half = (H / 2) * (0.12 + 0.88 * t)
        a = int(255 * (t ** 1.6))
        for y in range(int(H / 2 - half), int(H / 2 + half)):
            fade = 1 - abs(y - H / 2) / half
            v = int(a * min(1, fade * 1.6))
            px[x, y] = v
            if x + 1 < W:
                px[x + 1, y] = v
    m = m.filter(ImageFilter.GaussianBlur(2 * SS))
    save(_white(m, (W, H)), 'streak.png', (256, 64))

def stroke():
    """paint brush stroke smeared across a square (wipes in from the left)"""
    W, H = 128 * SS, 96 * SS
    rnd = random.Random(11)
    m = Image.new('L', (W, H), 0)
    d = ImageDraw.Draw(m)
    n = 9
    for k in range(n):
        y = (10 + k * (76 / (n - 1))) * SS
        x0 = rnd.uniform(0, 14) * SS
        x1 = W - rnd.uniform(0, 22) * SS
        d.line([(x0, y), (x1, y + rnd.uniform(-3, 3) * SS)], fill=255, width=int(11 * SS))
    d.rounded_rectangle([6 * SS, 14 * SS, W - 18 * SS, H - 14 * SS], 10 * SS, fill=255)
    m = m.filter(ImageFilter.GaussianBlur(1.2 * SS))
    # bristle streaks inside
    tex = Image.new('L', (W, H), 0)
    td = ImageDraw.Draw(tex)
    for k in range(14):
        y = rnd.uniform(14, 82) * SS
        td.line([(rnd.uniform(10, 40) * SS, y), (rnd.uniform(70, 118) * SS, y)], fill=70, width=SS)
    m = ImageChops.subtract(m, tex)
    save(_white(m, (W, H)), 'stroke.png', (128, 96))

def star(d, cx, cy, r, fill, outline):
    pts = []
    for i in range(10):
        a = -math.pi / 2 + i * math.pi / 5
        rr = r if i % 2 == 0 else r * 0.45
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    d.polygon(pts, fill=fill, outline=outline)

def stun():
    S = 128 * SS
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = S / 2
    # orbit
    d.ellipse([14 * SS, 34 * SS, S - 14 * SS, S - 34 * SS], outline=(255, 240, 160, 120), width=3 * SS)
    for i in range(4):
        a = i * math.pi / 2 + 0.4
        x, y = c + 50 * SS * math.cos(a), c + 30 * SS * math.sin(a)
        star(d, x, y, 15 * SS, (255, 226, 70, 255), (120, 70, 0, 255))
    save(img, 'stun.png', (96, 96))

def swirl():
    S = 128 * SS
    size = (S, S)
    m = Image.new('L', size, 0)
    d = ImageDraw.Draw(m)
    c = S / 2
    for arm in range(3):
        base = arm * 2 * math.pi / 3
        pts = []
        for i in range(60):
            t = i / 59
            a = base + t * 3.2
            r = (6 + 52 * t) * SS
            pts.append((c + r * math.cos(a), c + r * math.sin(a)))
        for i in range(len(pts) - 1):
            w = int((2 + 9 * (1 - abs(i / 59 - 0.45) * 1.8)) * SS)
            d.line([pts[i], pts[i + 1]], fill=int(255 * (1 - i / 70)), width=max(SS, w))
    m = m.filter(ImageFilter.GaussianBlur(2 * SS))
    img = Image.merge('RGBA', (Image.new('L', size, 255),) * 3 + (m,))
    save(img, 'swirl.png', (128, 128))

def bomb():
    S = 128 * SS
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cx, cy, r = 58 * SS, 76 * SS, 38 * SS
    # shadow
    sh = Image.new('L', (S, S), 0)
    ImageDraw.Draw(sh).ellipse([cx - r + 4 * SS, cy + r - 10 * SS, cx + r - 4 * SS, cy + r + 8 * SS], fill=110)
    sh = sh.filter(ImageFilter.GaussianBlur(4 * SS))
    img = Image.alpha_composite(img, Image.merge('RGBA', (Image.new('L', (S, S), 0),) * 3 + (sh,)))
    d = ImageDraw.Draw(img)
    # body
    d.ellipse([cx - r - 2 * SS, cy - r - 2 * SS, cx + r + 2 * SS, cy + r + 2 * SS], fill=(10, 10, 16, 255))
    body = Image.new('L', (S, S), 0)
    ImageDraw.Draw(body).ellipse([cx - r, cy - r, cx + r, cy + r], fill=255)
    shade = Image.new('L', (S, S), 0)
    ImageDraw.Draw(shade).ellipse([cx - r * 0.9, cy - r * 0.95, cx + r * 0.5, cy + r * 0.45], fill=255)
    shade = shade.filter(ImageFilter.GaussianBlur(14 * SS))
    lum = Image.eval(shade, lambda v: 40 + v * 50 // 255)
    img = Image.alpha_composite(img, Image.merge('RGBA', (Image.eval(lum, lambda v: v), Image.eval(lum, lambda v: v), Image.eval(lum, lambda v: v + 14), body)))
    d = ImageDraw.Draw(img)
    # white paint dripping from the top of the bomb (rainbow-free, neutral)
    paint = Image.new('L', (S, S), 0)
    pd = ImageDraw.Draw(paint)
    pd.chord([cx - r, cy - r, cx + r, cy + r], 200, 340, fill=255)
    for (dx, L, w) in [(-26, 22, 9), (-8, 30, 10), (12, 18, 8), (28, 12, 7)]:
        x = cx + dx * SS
        y0 = cy - r * 0.55
        pd.rectangle([x - w * SS / 2, y0, x + w * SS / 2, y0 + L * SS], fill=255)
        pd.ellipse([x - w * SS / 2, y0 + L * SS - w * SS / 2, x + w * SS / 2, y0 + L * SS + w * SS / 2], fill=255)
    paint = ImageChops.multiply(paint, body)
    plum = Image.eval(vgrad((S, S), 255, 200), lambda v: v)
    img = Image.alpha_composite(img, Image.merge('RGBA', (plum, plum, plum, paint)))
    d = ImageDraw.Draw(img)
    # specular highlight
    hl = Image.new('L', (S, S), 0)
    ImageDraw.Draw(hl).ellipse([cx - 24 * SS, cy - 4 * SS, cx - 12 * SS, cy + 18 * SS], fill=150)
    hl = hl.filter(ImageFilter.GaussianBlur(3 * SS))
    img = Image.alpha_composite(img, Image.merge('RGBA', (Image.new('L', (S, S), 255),) * 3 + (hl,)))
    d = ImageDraw.Draw(img)
    # cap
    d.rounded_rectangle([cx + 10 * SS, cy - r - 8 * SS, cx + 30 * SS, cy - r + 8 * SS], 3 * SS, fill=(150, 158, 172, 255), outline=(40, 44, 52, 255), width=2 * SS)
    # fuse
    d.line([(cx + 22 * SS, cy - r - 8 * SS), (cx + 30 * SS, cy - r - 20 * SS), (cx + 42 * SS, cy - r - 24 * SS)], fill=(196, 160, 110, 255), width=4 * SS, joint='curve')
    # spark
    sx, sy = cx + 44 * SS, cy - r - 25 * SS
    sp = Image.new('L', (S, S), 0)
    ImageDraw.Draw(sp).ellipse([sx - 12 * SS, sy - 12 * SS, sx + 12 * SS, sy + 12 * SS], fill=255)
    sp = sp.filter(ImageFilter.GaussianBlur(5 * SS))
    img = Image.alpha_composite(img, Image.merge('RGBA', (Image.new('L', (S, S), 255), Image.new('L', (S, S), 200), Image.new('L', (S, S), 60), sp)))
    d = ImageDraw.Draw(img)
    star(d, sx, sy, 9 * SS, (255, 250, 210, 255), None)
    save(img, 'bomb.png', (96, 96))

def bar_gloss():
    W, H = 64, 64
    m = vgrad((W, H), 0, 0)
    m.putdata([int(110 * (1 - y / (H * 0.5))) if y < H * 0.5 else int(40 * (y - H * 0.5) / (H * 0.5)) for y in range(H) for x in range(W)])
    lum = Image.new('L', (W, H), 255)
    lum.putdata([255 if y < H * 0.5 else 0 for y in range(H) for x in range(W)])
    img = Image.merge('RGBA', (lum, lum, lum, m))
    img.save(OUT + '/gloss.png', optimize=True)


# ------------------------------------------------------------ robots (white / grey, tinted with the player colour)
DARK = (22, 26, 36, 255)

def _grey(v):
    return (v, v, v, 255)

def _robot_canvas():
    S = 160 * SS
    return Image.new('RGBA', (S, S), (0, 0, 0, 0)), S

def _shape(d, kind, box, fill, w=3, outline=DARK, r=0):
    box = [int(v * SS) for v in box]
    if kind == 'rect':
        d.rounded_rectangle(box, int(r * SS), fill=fill, outline=outline, width=int(w * SS))
    elif kind == 'ell':
        d.ellipse(box, fill=fill, outline=outline, width=int(w * SS))

def _poly(d, pts, fill, w=3, outline=DARK):
    pts = [(int(x * SS), int(y * SS)) for x, y in pts]
    d.polygon(pts, fill=fill)
    d.line(pts + [pts[0]], fill=outline, width=int(w * SS), joint='curve')

def painter_art():
    """Painter facing up: friendly round body, paint roller in front, paint can on the back."""
    img, S = _robot_canvas()
    d = ImageDraw.Draw(img)
    # paint can on the back (top view of a cylinder: rim, lid, handle)
    _shape(d, 'ell', [52, 112, 108, 156], _grey(190))
    _shape(d, 'ell', [60, 118, 100, 150], _grey(255), w=2)
    _shape(d, 'ell', [73, 128, 87, 142], _grey(150), w=2)
    # wheels
    for x in (14, 126):
        _shape(d, 'rect', [x, 70, x + 20, 128], _grey(80), w=3, r=8)
    # body
    _shape(d, 'ell', [22, 46, 138, 136], _grey(255), w=4)
    _shape(d, 'ell', [38, 60, 122, 124], _grey(235), w=3)
    # dome with a visor
    _shape(d, 'ell', [52, 68, 108, 116], _grey(255), w=3)
    _shape(d, 'rect', [57, 78, 103, 98], DARK, w=2, r=9)
    for x in (66, 84):
        _shape(d, 'ell', [x, 84, x + 10, 93], _grey(255), w=0, outline=None)
    # roller arms
    for x in (32, 120):
        _shape(d, 'rect', [x, 34, x + 8, 72], _grey(70), w=2, r=3)
    # the roller: a cylinder in front, wet edge on its leading side
    _shape(d, 'rect', [14, 4, 146, 46], _grey(255), w=4, r=16)
    _shape(d, 'rect', [22, 9, 138, 21], _grey(185), w=0, outline=None, r=6)
    for x in range(38, 134, 16):
        d.line([(x * SS, 25 * SS), (x * SS, 42 * SS)], fill=_grey(200), width=3 * SS)
    _shape(d, 'rect', [4, 12, 22, 38], _grey(60), w=3, r=6)
    _shape(d, 'rect', [138, 12, 156, 38], _grey(60), w=3, r=6)
    return img

def attacker_art():
    """Attacker facing up: armoured octagonal body, shoulder pads, helmet with a visor, bomb launcher in front."""
    img, S = _robot_canvas()
    d = ImageDraw.Draw(img)
    # tracks
    for x in (22, 122):
        _shape(d, 'rect', [x, 52, x + 16, 140], _grey(105), w=3, r=4)
        for y in range(60, 136, 12):
            d.line([((x + 3) * SS, y * SS), ((x + 13) * SS, y * SS)], fill=_grey(150), width=2 * SS)
    # backpack with the spare bombs
    _shape(d, 'rect', [54, 116, 106, 150], _grey(185), w=3, r=6)
    for x in (66, 94):
        _shape(d, 'ell', [x - 8, 124, x + 8, 140], _grey(80), w=2)
    # armoured body
    _poly(d, [(54, 50), (106, 50), (128, 72), (128, 116), (106, 136), (54, 136), (32, 116), (32, 72)], _grey(250), w=4)
    _poly(d, [(58, 62), (102, 62), (116, 76), (116, 112), (102, 124), (58, 124), (44, 112), (44, 76)], _grey(236), w=2)
    # shoulder pads with a dark stripe
    for x in (14, 110):
        _shape(d, 'rect', [x, 44, x + 36, 86], _grey(255), w=4, r=9)
        _shape(d, 'rect', [x + 12, 50, x + 24, 80], _grey(110), w=0, outline=None, r=3)
    # launcher in front: bracket, long tube, dark muzzle
    _shape(d, 'rect', [62, 40, 98, 62], _grey(170), w=3, r=4)
    _shape(d, 'rect', [66, 6, 94, 48], _grey(150), w=4, r=5)
    _shape(d, 'rect', [62, 4, 98, 18], _grey(85), w=3, r=4)
    _shape(d, 'ell', [70, 7, 90, 17], DARK, w=0, outline=None)
    # helmet with a ridge and a visor
    _shape(d, 'ell', [56, 72, 104, 118], _grey(240), w=4)
    _shape(d, 'rect', [58, 80, 102, 94], DARK, w=2, r=6)
    _shape(d, 'rect', [64, 84, 96, 90], _grey(170), w=0, outline=None, r=3)
    _poly(d, [(70, 100), (90, 100), (84, 112), (76, 112)], _grey(200), w=2)
    return img

def robots():
    for name, art in (('painter', painter_art()), ('attacker', attacker_art())):
        # pale light from the top left, applied after the rotation so every facing is lit the same way
        for suffix, angle in (('t', 0), ('r', -90), ('b', 180), ('l', 90)):
            img = art.rotate(angle) if angle else art.copy()
            w, h = img.size
            light = dgrad((w, h), 255, 228).filter(ImageFilter.GaussianBlur(SS))
            r, g, b, a = img.split()
            r, g, b = [ImageChops.multiply(c, light) for c in (r, g, b)]
            img = Image.merge('RGBA', (r, g, b, a))
            img = img.resize((144, 144), Image.LANCZOS)
            img = img.quantize(colors=48, method=Image.FASTOCTREE, dither=Image.NONE)
            img.save(OUT + '/robot-%s-%s.png' % (name, suffix), optimize=True)

paint_tile(); ground_tile(); wall_tile(); wall_shadow(); splash(); ring(); glow(); pixel(); burst(); brush(); fist(); spikes(); streak(); stroke(); stun(); swirl(); bomb(); bar_gloss(); robots()
