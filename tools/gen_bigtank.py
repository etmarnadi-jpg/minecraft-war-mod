#!/usr/bin/env python3
"""Paints the big tank's texture (1024 x 1024), war phase 8C (SPEC-04B, the walk-in tank). The layout must match
client/BigTankMesh.java:

  outside, planar views at 16 px a block:
    top    u 0..232   v 0..480  (u = (x + 7.25) * 16, v = (z + 14.5) * 16, front at the top)
    right  u 240..720 v 0..176  (u = 240 + (15.5 - z) * 16: front at the right; v = (11 - y) * 16)
    left   u 240..720 v 180..356 (u = 240 + (z + 14.5) * 16: front at the left)
    front  u 240..472 v 360..536 (u = 240 + (7.25 - x) * 16)
    back   u 480..712 v 360..536 (u = 480 + (x + 7.25) * 16)
  tiles: grating u 736..800 v 0..64, wall panel 800..864, hazard 864..928; road wheel 736..864 v 64..192, idler
  864..992 v 64..192, sprocket 736..864 v 192..320, track link 864..992 v 192..256, screens 864..992 v 256..320,
  736..864 v 320..384, 864..992 v 320..384, map 736..864 v 384..512, red cross 864..928 v 384..448;
  16 x 16 colour patches in the bottom 64 rows (row 0 at v 960). The glass patch is nearly clear (alpha 12).
"""
import math
import random

import numpy as np
from PIL import Image

W = H = 1024
GREEN, BROWN, BLACKC = np.array([78, 88, 52.]), np.array([96, 78, 52.]), np.array([40, 40, 34.])
MUD = np.array([92, 80, 60.])
WHITE = np.array([226, 226, 214.])


def smooth_noise(h, w, cell, rng):
    coarse = rng.random((h // cell + 3, w // cell + 3)).astype(np.float32)
    im = Image.fromarray((coarse * 255).astype(np.uint8)).resize(((w // cell + 3) * cell, (h // cell + 3) * cell), Image.BICUBIC)
    a = np.asarray(im, dtype=np.float32)[:h, :w] / 255.0
    return a


def camo(h, w, seed):
    """NATO three-tone camouflage with soft edges and fine weathering noise."""
    rng = np.random.default_rng(seed)
    n1 = 0.65 * smooth_noise(h, w, 22, rng) + 0.35 * smooth_noise(h, w, 9, rng)
    n2 = 0.7 * smooth_noise(h, w, 17, rng) + 0.3 * smooth_noise(h, w, 7, rng)
    t1 = np.clip((n1 - 0.55) * 14, 0, 1)[..., None]
    t2 = np.clip((n2 - 0.64) * 14, 0, 1)[..., None]
    c = GREEN * (1 - t1) + BROWN * t1
    c = c * (1 - t2) + BLACKC * t2
    fine = rng.normal(0, 4.5, (h, w))[..., None]
    streak = (smooth_noise(h, w, 3, rng) - 0.5)[..., None] * 10
    return c + fine + streak


img = np.zeros((H, W, 4), dtype=np.float32)
img[..., 3] = 255


def put(u0, v0, arr):
    h, w = arr.shape[:2]
    img[v0:v0 + h, u0:u0 + w, :3] = arr


def darken(u0, v0, u1, v1, amt):
    u0, v0, u1, v1 = int(round(u0)), int(round(v0)), int(round(u1)), int(round(v1))
    img[max(0, v0):max(0, v1), max(0, u0):max(0, u1), :3] -= amt


def rect(u0, v0, u1, v1, col, alpha=1.0):
    u0, v0, u1, v1 = int(round(u0)), int(round(v0)), int(round(u1)), int(round(v1))
    sl = img[v0:v1, u0:u1, :3]
    sl[...] = sl * (1 - alpha) + np.array(col, dtype=np.float32) * alpha


def dot(u, v, col, r=0.8):
    for dv in range(-1, 2):
        for du in range(-1, 2):
            if du * du + dv * dv <= r * r * 2:
                uu, vv = int(round(u)) + du, int(round(v)) + dv
                if 0 <= uu < W and 0 <= vv < H:
                    img[vv, uu, :3] = col


def rivet(u, v):
    uu, vv = int(round(u)), int(round(v))
    if 0 <= uu < W - 1 and 0 <= vv < H - 1:
        img[vv, uu, :3] += 28
        img[vv + 1, uu + 1, :3] -= 26


# ---------------------------------------------------------------- a 5 x 7 stencil font (digits and a few letters)
FONT = {
    '0': ["01110", "10001", "10011", "10101", "11001", "10001", "01110"],
    '1': ["00100", "01100", "00100", "00100", "00100", "00100", "01110"],
    '2': ["01110", "10001", "00001", "00110", "01000", "10000", "11111"],
    '3': ["11110", "00001", "00001", "01110", "00001", "00001", "11110"],
    '4': ["00010", "00110", "01010", "10010", "11111", "00010", "00010"],
    '5': ["11111", "10000", "11110", "00001", "00001", "10001", "01110"],
    '6': ["00110", "01000", "10000", "11110", "10001", "10001", "01110"],
    '7': ["11111", "00001", "00010", "00100", "01000", "01000", "01000"],
    '8': ["01110", "10001", "10001", "01110", "10001", "10001", "01110"],
    '9': ["01110", "10001", "10001", "01111", "00001", "00010", "01100"],
    '-': ["00000", "00000", "00000", "11111", "00000", "00000", "00000"],
    'A': ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    'B': ["11110", "10001", "10001", "11110", "10001", "10001", "11110"],
    'C': ["01111", "10000", "10000", "10000", "10000", "10000", "01111"],
    'D': ["11110", "10001", "10001", "10001", "10001", "10001", "11110"],
    'E': ["11111", "10000", "10000", "11110", "10000", "10000", "11111"],
    'F': ["11111", "10000", "10000", "11110", "10000", "10000", "10000"],
    'I': ["01110", "00100", "00100", "00100", "00100", "00100", "01110"],
    'K': ["10001", "10010", "10100", "11000", "10100", "10010", "10001"],
    'L': ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
    'N': ["10001", "11001", "10101", "10011", "10001", "10001", "10001"],
    'O': ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    'R': ["11110", "10001", "10001", "11110", "10100", "10010", "10001"],
    'S': ["01111", "10000", "10000", "01110", "00001", "00001", "11110"],
    'T': ["11111", "00100", "00100", "00100", "00100", "00100", "00100"],
    'U': ["10001", "10001", "10001", "10001", "10001", "10001", "01110"],
    'P': ["11110", "10001", "10001", "11110", "10000", "10000", "10000"],
    'W': ["10001", "10001", "10001", "10101", "10101", "11011", "10001"],
    'X': ["10001", "10001", "01010", "00100", "01010", "10001", "10001"],
    ' ': ["00000"] * 7,
}


def text(u, v, s, col, scale=2, stencil=True, flip=False):
    """Stencil letters (the stencil gap: a dark column through the middle of each glyph at scale >= 2)."""
    x = u
    for ch in (reversed(s) if flip else s):
        g = FONT[ch]
        for r, row in enumerate(g):
            for c, bit in enumerate(row):
                if bit == '1':
                    cc = 4 - c if flip else c
                    if stencil and scale >= 2 and cc == 2 and r in (3,) and ch not in '-1':
                        continue
                    rect(x + cc * scale, v + r * scale, x + cc * scale + scale, v + r * scale + scale, col, 0.92)
        x += 6 * scale


def flag(u0, v0, w, h, canton_left=True):
    """A small US flag: 7 stripes and a blue canton with white dots."""
    for i in range(7):
        y0 = v0 + i * h / 7
        rect(u0, y0, u0 + w, y0 + h / 7, (178, 34, 40) if i % 2 == 0 else (236, 236, 230))
    cw, ch = w * 0.45, h * 4 / 7
    cu = u0 if canton_left else u0 + w - cw
    rect(cu, v0, cu + cw, v0 + ch, (40, 52, 110))
    for yy in range(int(v0) + 1, int(v0 + ch) - 1, 2):
        for xx in range(int(cu) + 1, int(cu + cw) - 1, 2):
            img[yy, xx, :3] = (230, 230, 230)
    darken(u0 - 1, v0 - 1, u0 + w + 1, v0, 30)
    darken(u0 - 1, v0 + h, u0 + w + 1, v0 + h + 1, 30)


def chevron_box(u0, v0, sz, col):
    """Unit marking: a white square outline with an inverted V inside."""
    rect(u0, v0, u0 + sz, v0 + 1.5, col)
    rect(u0, v0 + sz - 1.5, u0 + sz, v0 + sz, col)
    rect(u0, v0, u0 + 1.5, v0 + sz, col)
    rect(u0 + sz - 1.5, v0, u0 + sz, v0 + sz, col)
    for k in range(int(sz * 0.5)):
        a = u0 + sz * 0.5 - k * 0.75
        b = u0 + sz * 0.5 + k * 0.75
        vv = v0 + sz * 0.25 + k
        rect(a - 1, vv, a + 1, vv + 1, col)
        rect(b - 1, vv, b + 1, vv + 1, col)


def paint_texture(path):
    PXB = 16.0

    def top_uv(x, z):
        return ((x + 7.25) * PXB, (z + 14.5) * PXB)

    def side_uv(z, y, right):
        return (240 + ((15.5 - z) if right else (z + 14.5)) * PXB, (11 - y) * PXB + (0 if right else 180))

    def front_uv(x, y):
        return (240 + (7.25 - x) * PXB, 360 + (11 - y) * PXB)

    def back_uv(x, y):
        return (480 + (x + 7.25) * PXB, 360 + (11 - y) * PXB)

    # ---------------------------------------------------------------- the outside views: camouflage
    put(0, 0, camo(480, 232, 11))
    put(240, 0, camo(176, 480, 12))
    put(240, 180, camo(176, 480, 13))
    put(240, 360, camo(176, 232, 14))
    put(480, 360, camo(176, 232, 15))

    # mud and dust low on the sides, the front and the back
    for v in range(176):
        y = 11 - (v + 0.5) / PXB
        t = min(1.0, max(0.0, (2.2 - y) / 1.6)) * 0.75
        if t <= 0:
            continue
        for base in (0, 180):
            row = img[base + v, 240:720, :3]
            row[...] = row * (1 - t) + MUD * t
        for u0 in (240, 480):
            row = img[360 + v, u0:u0 + 232, :3]
            row[...] = row * (1 - t) + MUD * t

    for right in (True, False):
        def hline(z0, z1, y, amt, h=1):
            ua, vv = side_uv(z0, y, right)
            ub, _ = side_uv(z1, y, right)
            darken(min(ua, ub), vv, max(ua, ub), vv + h, amt)
        # the sill (y 2.9..3.5): a seam on top, a bolt row; the sponson lip; the skirt rail
        hline(-13.6, 14.6, 3.5, 40)
        hline(-13.6, 14.6, 2.9, 30)
        hline(-13.6, 14.6, 2.75, 14, 3)
        for z10 in range(-134, 146, 8):
            uu, vv = side_uv(z10 / 10, 3.2, right)
            rivet(uu, vv)
        # skirt panel seams (between the 9 panels) and two bolt rows
        for z in (-9.575, -6.525, -3.475, -0.425, 2.625, 5.675, 8.725, 11.775):
            uu, va = side_uv(z, 2.9, right)
            _, vb = side_uv(z, 1.55, right)
            darken(uu - 1, va, uu + 1, vb, 40)
            img[int(va):int(vb), int(uu) + 1, :3] += 14
        for z10 in range(-124, 136, 6):
            for y in (2.78, 1.66):
                uu, vv = side_uv(z10 / 10, y, right)
                rivet(uu, vv)
        # the number on the middle skirt panel, a unit marking on the front one, the flag on the sill at the back
        uA, _ = side_uv(1.6 if right else -1.6, 0, right)
        _, vN = side_uv(0, 2.75, right)
        text(uA - 18, vN + 1, "217", WHITE, 2)
        uC, _ = side_uv(-10.0 if right else -11.4, 0, right)
        _, vC = side_uv(0, 2.75, right)
        chevron_box(uC, vC + 1, 15, WHITE)
        uF, _ = side_uv(11.4 if right else 9.4, 0, right)
        _, vF = side_uv(0, 2.75, right)
        flag(uF, vF + 1, 28, 15, canton_left=not right)
        # the turret flank: a number and a seam (turret sides span y 8.2..9.95)
        uT, _ = side_uv(-3.0 if right else -5.0, 0, right)
        _, vT = side_uv(0, 9.75, right)
        text(uT, vT, "217", WHITE, 2)
        hline(-7.6, -0.4, 9.3, 26)
        # the rocket pods: stencil and a hazard band
        uP, _ = side_uv(-4.5 if right else -3.1, 0, right)
        _, vP = side_uv(0, 9.55, right)
        text(uP, vP, "RKT", (230, 200, 60), 1, stencil=False)

    # ---------------------------------------------------------------- top view
    # sponson seams, deck plates, the turret chevron, a big number on the front deck, the roof frame shadows
    for x in (-4.65, 4.65):
        u, v0 = top_uv(x, -13.6)
        _, v1 = top_uv(x, 14.4)
        darken(u, v0, u + 1, v1, 30)
    for z in (-12.5, -9.0, -5.0, 0.0, 5.0, 10.0):
        _, v = top_uv(0, z)
        darken(0, v, 232, v + 1, 24)
    for x10 in range(-68, 69, 8):
        for z in (-13.3, 14.2):
            u, v = top_uv(x10 / 10, z)
            rivet(u, v)
    u, v = top_uv(0.0, -7.6)
    for k in range(40):
        for w in range(5):
            a = u - k * 1.0 - w * 0.5
            b = u + k * 1.0 + w * 0.5
            vv = v + k * 1.3 + w
            rect(a - 1.2, vv, a + 1.2, vv + 1.2, WHITE, 0.9)
            rect(b - 1.2, vv, b + 1.2, vv + 1.2, WHITE, 0.9)
    u, v = top_uv(-1.6, -13.4)
    text(u, v, "217", WHITE, 2)

    # ---------------------------------------------------------------- front and back
    u, v = front_uv(5.6, 3.4)
    text(u, v, "217", WHITE, 2)
    u, v = front_uv(-4.6, 3.45)
    chevron_box(u, v, 15, WHITE)
    for x in (-4.65, 4.65):
        u, v0 = front_uv(x, 3.0)
        _, v1 = front_uv(x, 0.75)
        darken(u, v0, u + 1, v1, 26)
    u0, v0 = front_uv(1.2, 1.5)
    rect(u0, v0, u0 + 40, v0 + 7, (36, 36, 30))
    text(u0 + 3, v0 + 1, "TOW", (230, 200, 60), 1, stencil=False)
    # back: hazard stripes along the ramp opening's sides, the number, a "KEEP CLEAR" plate on the ramp
    for x in (-3.0, 2.85):
        ua, va = back_uv(x, 4.6)
        _, vb = back_uv(x, 0.9)
        for vv in range(int(va), int(vb)):
            for uu in range(int(ua), int(ua) + 3):
                img[vv, uu, :3] = (230, 190, 30) if ((vv // 4) % 2 == 0) else (24, 24, 20)
    u, v = back_uv(-5.8, 3.4)
    text(u, v, "217", WHITE, 2)
    u0, v0 = back_uv(-1.5, 2.6)
    rect(u0, v0, u0 + 48, v0 + 9, (36, 36, 30))
    text(u0 + 2, v0 + 1, "KEEP CLEAR", (230, 200, 60), 1, stencil=False)

    rng = np.random.default_rng(5)

    # ---------------------------------------------------------------- tiles: grating, wall panel, hazard
    g = np.ones((64, 64, 3), np.float32) * np.array([86, 88, 82], np.float32) + rng.normal(0, 3, (64, 64, 1))
    for vv in range(64):
        for uu in range(64):
            if (uu % 8 in (2, 3, 4, 5)) and (vv % 8 in (2, 3, 4, 5)):
                g[vv, uu] = (34, 35, 32)
            elif uu % 8 == 0 or vv % 8 == 0:
                g[vv, uu] += 22
    g[0, :] -= 26; g[:, 0] -= 26; g[63, :] -= 16; g[:, 63] -= 16
    put(736, 0, g)
    wp = np.ones((64, 64, 3), np.float32) * np.array([150, 158, 140], np.float32) + rng.normal(0, 3, (64, 64, 1))
    wp[0:2, :] -= 34; wp[:, 0:2] -= 34; wp[62:, :] += 10
    for k in (6, 58):
        for j in range(6, 60, 13):
            wp[k, j] += 26; wp[k + 1, j + 1] -= 24
            wp[j, k] += 26; wp[j + 1, k + 1] -= 24
    wp[24:34, 10:30] = (200, 196, 160)
    wp[26:28, 12:28] = (60, 60, 50)
    wp[30:31, 12:22] = (60, 60, 50)
    put(800, 0, wp)
    hz = np.zeros((64, 64, 3), np.float32)
    for vv in range(64):
        for uu in range(64):
            hz[vv, uu] = (230, 190, 30) if ((uu + vv) // 8) % 2 == 0 else (24, 24, 20)
    put(864, 0, hz)

    # ---------------------------------------------------------------- discs, link, screens, map, red cross
    def disc_img(size, painter):
        a = np.zeros((size, size, 3), np.float32)
        for y in range(size):
            for x in range(size):
                dx, dy = (x + 0.5) / size * 2 - 1, (y + 0.5) / size * 2 - 1
                a[y, x] = painter(math.hypot(dx, dy), math.atan2(dy, dx))
        return a

    def road(r, th):
        if r > 0.86: return (30, 30, 30)
        if r > 0.82: return (52, 54, 50)
        a = (th / (2 * math.pi) * 8) % 1.0
        if 0.48 < r < 0.68 and abs(a - 0.5) < 0.16: return (26, 26, 24)
        if r < 0.2: return (110, 112, 104) if r > 0.15 else (66, 72, 48)
        if abs(r - 0.28) < 0.03 and (th / (2 * math.pi) * 8) % 1.0 < 0.3: return (140, 140, 130)
        shade = 1 - 0.25 * r
        return (int(74 * shade), int(84 * shade), int(50 * shade))
    put(736, 64, disc_img(128, road))

    def idl(r, th):
        if r > 0.88: return (96, 98, 92)
        a = (th / (2 * math.pi) * 10) % 1.0
        if 0.42 < r < 0.7 and abs(a - 0.5) < 0.18: return (26, 26, 24)
        if r < 0.24: return (60, 66, 44)
        return (70, 80, 48)
    put(864, 64, disc_img(128, idl))

    def spr(r, th):
        if r > 0.92: return (100, 100, 94)
        a = (th / (2 * math.pi) * 6) % 1.0
        if 0.4 < r < 0.65 and abs(a - 0.5) < 0.2: return (26, 26, 24)
        if abs(r - 0.3) < 0.03 and (th / (2 * math.pi) * 10) % 1.0 < 0.35: return (150, 148, 136)
        return (64, 72, 44)
    put(736, 192, disc_img(128, spr))

    link = np.ones((64, 128, 3), np.float32) * np.array([66, 64, 60], np.float32) + rng.normal(0, 4, (64, 128, 1))
    link[12:52, 16:112] = (28, 28, 27)
    link[0:3, :] += 30
    link[61:, :] -= 20
    link[:, 60:68] = (88, 86, 80)
    put(864, 192, link)

    def screen(u0, v0, w, h, kind):
        a = np.ones((h, w, 3), np.float32) * np.array([4, 18, 16], np.float32)
        cy = np.array([60, 230, 240], np.float32)
        gr = np.array([60, 240, 110], np.float32)
        am = np.array([255, 176, 40], np.float32)
        if kind == 0:   # radar
            for k in range(0, w, 12): a[:, k] = a[:, k] * 0.5 + cy * 0.25
            for k in range(0, h, 12): a[k, :] = a[k, :] * 0.5 + cy * 0.25
            for rr in (10, 20, 28):
                for t in range(0, 160):
                    ang = t / 160 * 2 * math.pi
                    yy, xx = int(h / 2 + rr * math.sin(ang)), int(w / 2 + rr * math.cos(ang))
                    if 0 <= yy < h and 0 <= xx < w: a[yy, xx] = cy * 0.8
            for t in range(28):
                a[int(h / 2 - t * 0.6), int(w / 2 + t)] = gr
            a[18:21, 80:83] = am
            a[40:43, 44:47] = am
            a[12:15, 30:33] = (240, 60, 50)
        elif kind == 1:   # driver camera: horizon, road lines, range marks, crosshair
            a[h // 2:, :] = (8, 30, 22)
            a[h // 2, :] = cy * 0.7
            for t in range(h // 2):
                xa = int(w / 2 - 6 - t * 1.4); xb = int(w / 2 + 6 + t * 1.4)
                if 0 <= xa < w: a[h // 2 + t, xa] = gr
                if 0 <= xb < w: a[h // 2 + t, xb] = gr
            a[h // 2 - 12:h // 2 - 4, w // 2] = cy
            a[h // 2 - 8, w // 2 - 8:w // 2 + 8] = cy
            for k in range(6): a[5, 6 + k * 5] = gr
        else:   # status bars and a speed dial
            for i, (ln, col) in enumerate([(70, gr), (52, gr), (30, am), (64, cy), (16, (240, 60, 50))]):
                a[6 + i * 11:12 + i * 11, 8:8 + ln] = col
            for t in range(90):
                ang = math.pi * (0.75 + t / 90 * 1.5)
                yy, xx = int(32 + 20 * math.sin(ang)), int(102 + 20 * math.cos(ang))
                if 0 <= yy < h and 0 <= xx < w: a[yy, xx] = am
        a[0, :] = a[-1, :] = (30, 34, 32)
        a[:, 0] = a[:, -1] = (30, 34, 32)
        put(u0, v0, a)
    screen(864, 256, 128, 64, 0)
    screen(736, 320, 128, 64, 1)
    screen(864, 320, 128, 64, 2)

    # the map on the map table: land, a river, roads, grid squares, red and blue marks
    mp = np.ones((128, 128, 3), np.float32) * np.array([196, 190, 150], np.float32) + rng.normal(0, 4, (128, 128, 1))
    hills = smooth_noise(128, 128, 16, rng)
    mp[hills > 0.62] = (150, 170, 110)
    mp[hills > 0.75] = (120, 140, 90)
    for t in range(128):
        yy = int(64 + 26 * math.sin(t / 18.0))
        mp[max(0, yy - 2):yy + 2, t] = (90, 130, 190)
    for k in range(0, 128, 16):
        mp[:, k] -= 30
        mp[k, :] -= 30
    for t in range(128):
        mp[t, int(30 + t * 0.5) % 128] = (40, 40, 40)
    mp[20:30, 90:100] = (200, 40, 30)
    mp[90:98, 30:40] = (40, 60, 180)
    mp[0:2, :] = mp[-2:, :] = mp[:, 0:2] = mp[:, -2:] = (70, 60, 40)
    put(736, 384, mp)
    cr = np.ones((64, 64, 3), np.float32) * np.array([236, 236, 230], np.float32)
    cr[8:56, 24:40] = (200, 30, 30)
    cr[24:40, 8:56] = (200, 30, 30)
    put(864, 384, cr)

    # ---------------------------------------------------------------- 16 x 16 colour patches (bottom 64 rows)
    def patch(col, row, base, noise=3, fn=None):
        a = np.ones((16, 16, 3), np.float32) * np.array(base, np.float32) + rng.normal(0, noise, (16, 16, 1))
        if fn: fn(a)
        put(col * 16, 960 + row * 16, a)

    patch(0, 0, (244, 248, 250), 0)        # glass: white, nearly clear (alpha set below)
    patch(1, 0, (40, 42, 38))              # frame
    patch(2, 0, (112, 114, 108), 6)        # steel
    patch(3, 0, (30, 30, 30), 2)           # rubber
    def seat_fn(a):
        a[::4, :] -= 14
        a[:, ::4] -= 10
    patch(4, 0, (64, 70, 46), 3, seat_fn)
    patch(5, 0, (255, 250, 226), 1)        # light
    def brass_fn(a):
        a[:, 5:8] += 40
        a[:, 12:] -= 30
    patch(6, 0, (186, 146, 58), 3, brass_fn)
    def tip_fn(a):
        a[12:14, :] = (210, 180, 40)
    patch(7, 0, (90, 96, 60), 3, tip_fn)
    patch(8, 0, (190, 32, 28), 3)
    patch(9, 0, (255, 172, 34), 2)
    def jerry_fn(a):
        for i in range(16):
            a[i, i] -= 22
            a[i, 15 - i] -= 22
        a[0, :] += 20
    patch(10, 0, (80, 90, 52), 3, jerry_fn)
    def tarp_fn(a):
        a[::3, :] -= 10
    patch(11, 0, (124, 112, 80), 4, tarp_fn)
    def cable_fn(a):
        for i in range(16):
            for j in range(16):
                if (i + j) % 4 < 2: a[i, j] += 22
    patch(12, 0, (62, 62, 58), 3, cable_fn)
    patch(13, 0, (68, 78, 48), 4)
    patch(14, 0, (10, 10, 10), 1)
    def grille_fn(a):
        a[:, ::3] = (68, 72, 62)
        a[::3, :] = (58, 62, 54)
    patch(15, 0, (24, 26, 22), 2, grille_fn)
    patch(16, 0, (200, 200, 196), 3)
    patch(17, 0, (74, 84, 50), 4)
    patch(18, 0, (128, 134, 122), 4)
    patch(19, 0, (52, 58, 36), 4)
    def hazard_fn(a):
        for i in range(16):
            for j in range(16):
                a[i, j] = (230, 190, 30) if ((i + j) // 4) % 2 == 0 else (24, 24, 20)
    patch(20, 0, (0, 0, 0), 0, hazard_fn)
    patch(21, 0, (60, 230, 240), 1)
    patch(22, 0, (60, 240, 100), 1)
    patch(23, 0, (232, 232, 226), 2)
    patch(24, 0, (22, 22, 22), 2)
    patch(25, 0, (50, 58, 34), 3)
    patch(26, 0, (42, 42, 32), 3)
    def lensw_fn(a):
        a[:2, :] = a[-2:, :] = a[:, :2] = a[:, -2:] = (60, 60, 56)
        a[4:8, 4:8] += 20
    patch(27, 0, (232, 236, 214), 2, lensw_fn)
    def muz_fn(a):
        a[10:, :] -= 18
    patch(28, 0, (58, 64, 42), 4, muz_fn)
    def lens_fn(a):
        a[2:6, 2:6] += 50
    patch(29, 0, (34, 82, 104), 2, lens_fn)
    patch(30, 0, (20, 20, 20), 2)
    def ext_fn(a):
        a[6:10, :] = (230, 230, 220)
    patch(31, 0, (196, 30, 28), 3, ext_fn)
    # row 1
    def panel_fn(a):
        a[...] = (88, 94, 86)
        for i in range(2, 14, 4):
            for j in range(2, 14, 4):
                a[i:i + 2, j:j + 2] = [(200, 40, 30), (40, 200, 80), (240, 170, 30), (180, 180, 170)][(i + j) % 4]
    patch(0, 1, (0, 0, 0), 0, panel_fn)
    def ctop_fn(a):
        a[...] = (52, 56, 52)
        a[3:5, 2:14] = (150, 150, 140)
        a[9:11, 2:14] = (150, 150, 140)
    patch(1, 1, (0, 0, 0), 0, ctop_fn)
    def sback_fn(a):
        a[...] = (56, 62, 40)
        a[::5, :] -= 14
        a[:, 7:9] -= 14
    patch(2, 1, (0, 0, 0), 0, sback_fn)
    def radio_fn(a):
        a[...] = (66, 76, 48)
        a[2:6, 2:14] = (20, 26, 22)
        a[3:5, 3:9] = (60, 220, 90)
        for j in (3, 8, 12):
            a[9:13, j:j + 2] = (30, 30, 30)
    patch(3, 1, (0, 0, 0), 0, radio_fn)
    def vent_fn(a):
        a[...] = (20, 20, 20)
        a[::3, :] = (60, 60, 56)
    patch(4, 1, (0, 0, 0), 0, vent_fn)
    def mattress_fn(a):
        a[::5, :] -= 16
    patch(5, 1, (178, 176, 160), 3, mattress_fn)
    def blanket_fn(a):
        a[:, ::6] -= 18
        a[::6, :] -= 12
    patch(6, 1, (82, 96, 60), 3, blanket_fn)
    def mat_fn(a):
        a[::2, :] -= 12
    patch(7, 1, (40, 40, 38), 2, mat_fn)
    def ammo_fn(a):
        a[2:5, 3:13] = (210, 190, 60)
        a[0, :] += 20
        a[:, 0] += 12
    patch(8, 1, (70, 80, 46), 3, ammo_fn)
    patch(9, 1, (60, 110, 200), 3)

    out = np.clip(img, 0, 255).astype(np.uint8)
    # the glass patch: almost clear (5%); the renderer draws it with no depth write
    out[960:976, 0:16, 3] = 12
    Image.fromarray(out, "RGBA").save(path)


if __name__ == "__main__":
    import sys
    paint_texture(sys.argv[1] if len(sys.argv) > 1 else "big_tank.png")
