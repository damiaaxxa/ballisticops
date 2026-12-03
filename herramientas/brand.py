"""0.6: mod identity: the badge icon and the logo banner."""
import math
from PIL import Image, ImageDraw, ImageFilter, ImageFont

AMBER = (227, 163, 43)
OLIVE_D = (28, 34, 26)
OLIVE = (52, 64, 44)
WHITE = (236, 236, 228)
RED = (190, 46, 36)


def badge(S=1024):
    im = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c = S / 2
    R = S * 0.48
    # body with a soft radial gradient
    for k in range(60):
        r = R * (1 - k / 60)
        t = k / 59
        col = tuple(int(OLIVE_D[i] + (OLIVE[i] - OLIVE_D[i]) * t) for i in range(3)) + (255,)
        d.ellipse([c - r, c - r, c + r, c + r], fill=col)
    # bezel ring with ticks
    d.ellipse([c - R, c - R, c + R, c + R], outline=AMBER, width=int(S * 0.028))
    d.ellipse([c - R * 0.86, c - R * 0.86, c + R * 0.86, c + R * 0.86], outline=AMBER + (160,), width=int(S * 0.008))
    for k in range(72):
        a = k * math.pi * 2 / 72
        r1 = R * 0.9
        r2 = R * (0.955 if k % 6 else 0.99)
        d.line([(c + math.cos(a) * r1, c + math.sin(a) * r1), (c + math.cos(a) * r2, c + math.sin(a) * r2)], fill=AMBER, width=int(S * (0.006 if k % 6 else 0.012)))
    # crosshair
    for a in (0, math.pi / 2, math.pi, 3 * math.pi / 2):
        d.line([(c + math.cos(a) * R * 0.18, c + math.sin(a) * R * 0.18), (c + math.cos(a) * R * 0.8, c + math.sin(a) * R * 0.8)],
               fill=(220, 220, 210, 90), width=int(S * 0.008))
    d.ellipse([c - R * 0.42, c - R * 0.42, c + R * 0.42, c + R * 0.42], outline=(220, 220, 210, 80), width=int(S * 0.008))
    # smoke trail: overlapping puffs curving up from the lower left
    smoke = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    sd = ImageDraw.Draw(smoke)
    for k in range(90):
        t = k / 89
        x = c - R * 0.78 + t * R * 0.95 + math.sin(t * 7.0) * R * 0.035
        y = c + R * 0.70 - t * R * 0.86 - math.sin(t * 3.1) * R * 0.08
        r = R * (0.14 - 0.1 * t)
        a = int(150 * (0.35 + 0.65 * t))
        sd.ellipse([x - r, y - r, x + r, y + r], fill=(225, 225, 218, a))
    smoke = smoke.filter(ImageFilter.GaussianBlur(S * 0.012))
    im.alpha_composite(smoke)
    # the missile, nose up and to the right
    ang = -math.radians(52)
    ux, uy = math.cos(ang), math.sin(ang)
    vx, vy = -uy, ux
    bx, by = c + R * 0.12, c - R * 0.06
    L = R * 0.62
    w = R * 0.075

    def P(s, t):
        return (bx + ux * s + vx * t, by + uy * s + vy * t)

    flame = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    fd = ImageDraw.Draw(flame)
    for k, (col, ln, wd) in enumerate((((255, 140, 30, 200), 0.42, 1.6), ((255, 200, 60, 230), 0.3, 1.1), ((255, 250, 210, 255), 0.17, 0.6))):
        fd.polygon([P(-L * 0.5, -w * wd), P(-L * 0.5 - R * ln, 0), P(-L * 0.5, w * wd)], fill=col)
    flame = flame.filter(ImageFilter.GaussianBlur(S * 0.006))
    im.alpha_composite(flame)
    d = ImageDraw.Draw(im)
    body = [P(-L * 0.5, -w), P(L * 0.32, -w), P(L * 0.5, 0), P(L * 0.32, w), P(-L * 0.5, w)]
    d.polygon(body, fill=WHITE)
    d.polygon([P(L * 0.32, -w), P(L * 0.5, 0), P(L * 0.32, w)], fill=RED)
    d.polygon([P(L * 0.05, -w), P(L * 0.1, -w), P(L * 0.1, w), P(L * 0.05, w)], fill=(40, 40, 40))
    for sgn in (-1, 1):
        d.polygon([P(-L * 0.5, sgn * w), P(-L * 0.28, sgn * w), P(-L * 0.5, sgn * w * 2.6)], fill=(150, 154, 150))
    # shading line along the body
    d.line([P(-L * 0.48, w * 0.45), P(L * 0.3, w * 0.45)], fill=(180, 180, 172), width=int(S * 0.008))
    return im


def icon(path, size):
    b = badge(1024).resize((size, size), Image.LANCZOS)
    b.save(path)


def banner(path, W=1600, H=480):
    im = Image.new('RGBA', (W, H), (20, 24, 20, 255))
    d = ImageDraw.Draw(im)
    for y in range(H):
        t = y / H
        d.line([(0, y), (W, y)], fill=(int(20 + 18 * t), int(26 + 20 * t), int(20 + 12 * t), 255))
    # hazard strip at the bottom
    for x in range(-H, W, 40):
        d.polygon([(x, H - 22), (x + 20, H - 22), (x + 40, H), (x + 20, H)], fill=AMBER)
    b = badge(1024).resize((400, 400), Image.LANCZOS)
    im.alpha_composite(b, (40, 30))
    try:
        big = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', 128)
        small = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', 34)
    except Exception:
        big = small = ImageFont.load_default()
    x = 480
    d.text((x + 4, 104), 'BALLISTIC', font=big, fill=(0, 0, 0, 160))
    d.text((x, 100), 'BALLISTIC', font=big, fill=WHITE)
    d.text((x + 4, 238), 'OPS', font=big, fill=(0, 0, 0, 160))
    d.text((x, 234), 'OPS', font=big, fill=AMBER)
    d.text((x + 6, 390), 'MISSILES  -  AIRCRAFT  -  AIR DEFENSE', font=small, fill=(200, 204, 190))
    im.save(path)


if __name__ == '__main__':
    icon('/home/claude/work/proyecto/src/main/resources/assets/ballisticops/icon.png', 256)
    banner('/home/claude/work/brand/logo.png')
    badge(1024).save('/home/claude/work/brand/badge_1024.png')
