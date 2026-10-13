#!/usr/bin/env python3
"""Paints the big tank's texture (512 x 512), war phase 4. The layout must match client/BigTankMesh.java:

  outside, planar views at 20 px a block:
    top    u 0..128   v 0..272  (x -3.2..3.2 -> u, z -6.8..6.8 -> v, front at the top)
    right  u 128..400 v 0..108  (u = (6.8 - z) * 20: front at the right; v = (5.4 - y) * 20)
    left   u 128..400 v 108..216 (u = (z + 6.8) * 20: front at the left)
    front  u 128..256 v 216..324 (u = (3.2 - x) * 20)
    back   u 256..384 v 216..324 (u = (x + 3.2) * 20)
  inside, planar at 22 px a block:
    side walls u 0..126 v 280..320 (u = (z + 3.25) * 22, v = (4.45 - y) * 22)
    front/back u 0..96 v 324..364 (u = (x + 2.15) * 22)
    floor   u 400..496 v 0..126, ceiling u 400..496 v 130..256 (u = (x + 2.15) * 22, v = (z + 3.25) * 22)
  wheel faces, track link, screens at u 384..512 v 280..440; 16 x 16 colour patches in rows v 448.. (row 0) and 464.. (row 1).
"""
import math
import random

import numpy as np
from PIL import Image

W = H = 512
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
    # ---------------------------------------------------------------- the outside views
    put(0, 0, camo(272, 128, 11))           # top
    put(128, 0, camo(108, 272, 12))         # right
    put(128, 108, camo(108, 272, 13))       # left
    put(128, 216, camo(108, 128, 14))       # front
    put(256, 216, camo(108, 128, 15))       # back

    def side_uv(z, y, right):
        return (128 + ((6.8 - z) if right else (z + 6.8)) * 20, (5.4 - y) * 20 + (0 if right else 108))

    def top_uv(x, z):
        return ((x + 3.2) * 20, (z + 6.8) * 20)

    def front_uv(x, y):
        return (128 + (3.2 - x) * 20, 216 + (5.4 - y) * 20)

    def back_uv(x, y):
        return (256 + (x + 3.2) * 20, 216 + (5.4 - y) * 20)

    # mud and dust low on the sides, front and back
    for v in range(108):
        y = 5.4 - (v + 0.5) / 20
        t = min(1.0, max(0.0, (1.7 - y) / 1.2)) * 0.75
        for base in (0, 108):
            row = img[base + v, 128:400, :3]
            row[...] = row * (1 - t) + MUD * t
        for u0 in (128, 256):
            row = img[216 + v, u0:u0 + 128, :3]
            row[...] = row * (1 - t) + MUD * t

    for right in (True, False):
        # deck line and the skirt top rail, shading under the sponson lip
        u0, v0 = side_uv(6.8, 2.6, right)
        u1, _ = side_uv(-6.8, 2.6, right)
        lo, hi = min(u0, u1), max(u0, u1)
        darken(lo, v0, hi, v0 + 1, 34)
        darken(lo, v0 + 1, hi, v0 + 4, 14)
        _, vs = side_uv(0, 2.12, right)
        darken(lo, vs, hi, vs + 1, 30)
        # skirt panel seams and bolt rows
        for z in (-3.3, -1.2, 0.9, 3.0):
            uu, va = side_uv(z, 2.12, right)
            _, vb = side_uv(z, 1.0, right)
            darken(uu - 1, va, uu + 1, vb, 40)
            img[int(va):int(vb), int(uu) + 1, :3] += 14
        for z10 in range(-52, 54, 7):
            z = z10 / 10
            for y in (2.02, 1.1):
                uu, vv = side_uv(z, y, right)
                rivet(uu, vv)
        # cabin: bottom rivet row, a vertical seam behind the windows, AO at the deck
        for z10 in range(-32, 25, 4):
            uu, vv = side_uv(z10 / 10, 2.7, right)
            rivet(uu, vv)
        for z in (-2.1, 2.0):
            uu, va = side_uv(z, 4.4, right)
            _, vb = side_uv(z, 2.6, right)
            darken(uu, va, uu + 1, vb, 26)
        # turret band: a seam and its bolts
        _, vt = side_uv(0, 4.86, right)
        u2, _ = side_uv(-2.2, 0, right)
        u3, _ = side_uv(2.2, 0, right)
        darken(min(u2, u3), vt, max(u2, u3), vt + 1, 24)
        # number on the middle skirt panel, unit marking on the front panel, flag on the cabin, number on the turret
        uA, _ = side_uv(0.88 if right else -1.18, 0, right)
        _, vN = side_uv(0, 1.98, right)
        text(uA + 3, vN + 1, "217", WHITE, 2)
        uC, _ = side_uv(-3.9 if right else -4.6, 0, right)
        _, vC = side_uv(0, 2.0, right)
        chevron_box(uC + 1, vC + 1, 15, WHITE)
        uF, _ = side_uv(1.75 if right else 0.3, 0, right)
        _, vF = side_uv(0, 3.45, right)
        flag(uF, vF, 28, 14, canton_left=not right)
        uT, _ = side_uv(1.9 if right else 0.6, 0, right)
        _, vT = side_uv(0, 5.22, right)
        text(uT + 1, vT, "217", WHITE, 1, stencil=False)

    # ---------------------------------------------------------------- top view
    # deck seams, engine deck lines, the turret air-recognition chevron, a big number on the front deck
    for z in (-4.6, -3.4, 2.6, 6.0):
        u0, v = top_uv(-3.2, z)
        darken(0, v, 128, v + 1, 34)
    for x in (-1.55, 1.55):
        u, v0 = top_uv(x, -4.6)
        _, v1 = top_uv(x, 6.0)
        darken(u, v0, u + 1, v1, 22)
    for x10 in range(-28, 29, 4):
        for z in (-4.5, 5.9):
            u, v = top_uv(x10 / 10, z)
            rivet(u, v)
    u, v = top_uv(-0.0, -1.55)
    for k in range(26):
        for w in range(4):
            a = u - k * 1.0 - w * 0.5
            b = u + k * 1.0 + w * 0.5
            vv = v + k * 1.4 + w
            rect(a - 1.2, vv, a + 1.2, vv + 1.2, WHITE, 0.9)
            rect(b - 1.2, vv, b + 1.2, vv + 1.2, WHITE, 0.9)
    u, v = top_uv(-1.0, -4.45)
    text(u + 2, v + 1, "217", WHITE, 2)

    # ---------------------------------------------------------------- front and back
    for x in (-1.55, 1.55):
        u, v0 = front_uv(x, 2.6)
        _, v1 = front_uv(x, 0.5)
        darken(u, v0, u + 1, v1, 26)
    u, v = front_uv(1.25, 2.3)
    text(u, v, "217", WHITE, 2)
    u, v = front_uv(-0.95, 2.4)
    chevron_box(u, v, 15, WHITE)
    u0, v0 = front_uv(1.0, 1.25)
    rect(u0, v0, u0 + 40, v0 + 6, (36, 36, 30))
    text(u0 + 2, v0 + 1, "TOW", (230, 200, 60), 1, stencil=False)
    # cabin front below the windscreen: louvres
    for i in range(6):
        u, v = front_uv(-1.6 + i * 0.6, 3.45)
        rect(u - 10, v, u - 2, v + 1, (30, 30, 26))
        rect(u - 10, v + 3, u - 2, v + 4, (30, 30, 26))
    # back: door outline with hinges and handle round the rear window, number on the back plate
    ua, va = back_uv(-0.95, 4.35)
    ub, vb = back_uv(0.95, 2.65)
    darken(ua, va, ub, va + 1, 40)
    darken(ua, vb - 1, ub, vb, 40)
    darken(ua, va, ua + 1, vb, 40)
    darken(ub - 1, va, ub, vb, 40)
    for y in (4.0, 3.0):
        u, v = back_uv(-0.98, y)
        rect(u - 1, v - 3, u + 2, v + 3, (34, 34, 30))
    u, v = back_uv(0.75, 3.3)
    rect(u - 3, v - 1, u + 1, v + 1, (150, 150, 140))
    u, v = back_uv(-1.0, 2.2)
    text(u, v, "217", WHITE, 2)

    # ---------------------------------------------------------------- inside
    rng = np.random.default_rng(5)
    def interior(u0, v0, w, h, base, seam_every, kick_y=None):
        a = np.ones((h, w, 3), np.float32) * np.array(base, np.float32) + rng.normal(0, 3, (h, w, 1))
        put(u0, v0, a)
        for k in range(0, w, seam_every):
            darken(u0 + k, v0, u0 + k + 1, v0 + h, 30)
            img[v0:v0 + h, u0 + k + 1, :3] += 12
            for vv in range(v0 + 3, v0 + h - 2, 6):
                rivet(u0 + k + 3, vv)
        if kick_y is not None:
            kv = int(v0 + (4.45 - kick_y) * 22)
            rect(u0, kv, u0 + w, v0 + h, (96, 102, 90))
            darken(u0, kv, u0 + w, kv + 1, 30)
        # labels
        for _ in range(w // 30):
            lu, lv = u0 + int(rng.integers(4, max(5, w - 14))), v0 + int(rng.integers(4, max(5, h - 10)))
            rect(lu, lv, lu + 10, lv + 4, (200, 196, 160))
            rect(lu + 1, lv + 1, lu + 9, lv + 2, (60, 60, 50))
    interior(0, 280, 126, 40, (152, 160, 142), 22, kick_y=3.05)
    interior(0, 324, 96, 40, (152, 160, 142), 22, kick_y=3.05)
    # floor: anti-slip grating
    fl = np.ones((126, 96, 3), np.float32) * np.array([82, 84, 78], np.float32)
    put(400, 0, fl)
    for v in range(0, 126):
        for u in range(0, 96):
            if (u % 5 in (1, 2, 3)) and (v % 5 in (1, 2, 3)):
                img[v, 400 + u, :3] = (34, 35, 32)
            elif u % 5 == 0 or v % 5 == 0:
                img[v, 400 + u, :3] += 18
    darken(400, 60, 496, 62, 20)
    # ceiling: light panels with seams and rivets
    ce = np.ones((126, 96, 3), np.float32) * np.array([176, 182, 168], np.float32) + rng.normal(0, 2.5, (126, 96, 1))
    put(400, 130, ce)
    for k in range(0, 126, 22):
        darken(400, 130 + k, 496, 131 + k, 26)
    for k in range(0, 96, 24):
        darken(400 + k, 130, 401 + k, 256, 22)
    for v in range(132, 256, 6):
        for u in range(404, 496, 24):
            rivet(u, v)

    # ---------------------------------------------------------------- discs, link, screens
    def disc_img(size, painter):
        a = np.zeros((size, size, 3), np.float32)
        for y in range(size):
            for x in range(size):
                dx, dy = (x + 0.5) / size * 2 - 1, (y + 0.5) / size * 2 - 1
                a[y, x] = painter(math.hypot(dx, dy), math.atan2(dy, dx))
        return a

    def road(r, th):
        if r > 0.84: return (30, 30, 30)
        if r > 0.8: return (52, 54, 50)
        holes = 8
        a = (th / (2 * math.pi) * holes) % 1.0
        if 0.48 < r < 0.68 and abs(a - 0.5) < 0.16: return (26, 26, 24)
        if r < 0.2: return (110, 112, 104) if r > 0.15 else (66, 72, 48)
        if abs(r - 0.28) < 0.04 and (th / (2 * math.pi) * 8) % 1.0 < 0.3: return (140, 140, 130)
        shade = 1 - 0.25 * r
        return (int(74 * shade), int(84 * shade), int(50 * shade))
    put(384, 280, disc_img(64, road))

    def idl(r, th):
        if r > 0.86: return (96, 98, 92)
        a = (th / (2 * math.pi) * 10) % 1.0
        if 0.42 < r < 0.7 and abs(a - 0.5) < 0.18: return (26, 26, 24)
        if r < 0.24: return (60, 66, 44)
        return (70, 80, 48)
    put(448, 280, disc_img(64, idl))

    def spr(r, th):
        if r > 0.9: return (100, 100, 94)
        a = (th / (2 * math.pi) * 6) % 1.0
        if 0.4 < r < 0.65 and abs(a - 0.5) < 0.2: return (26, 26, 24)
        if abs(r - 0.3) < 0.04 and (th / (2 * math.pi) * 10) % 1.0 < 0.35: return (150, 148, 136)
        return (64, 72, 44)
    put(384, 344, disc_img(64, spr))

    link = np.ones((32, 64, 3), np.float32) * np.array([66, 64, 60], np.float32) + rng.normal(0, 4, (32, 64, 1))
    link[6:26, 8:56] = (28, 28, 27)
    link[0:2, :] += 30
    link[30:32, :] -= 20
    link[:, 30:34] = (88, 86, 80)
    put(448, 344, link)

    def screen(u0, v0, kind):
        a = np.ones((32, 64, 3), np.float32) * np.array([4, 18, 16], np.float32)
        cy = np.array([60, 230, 240], np.float32)
        gr = np.array([60, 240, 110], np.float32)
        am = np.array([255, 176, 40], np.float32)
        if kind == 0:   # map / radar
            for k in range(0, 64, 8): a[:, k] = a[:, k] * 0.5 + cy * 0.25
            for k in range(0, 32, 8): a[k, :] = a[k, :] * 0.5 + cy * 0.25
            for t in range(0, 60):
                ang = t / 60 * 2 * math.pi
                a[int(16 + 12 * math.sin(ang)) % 32, int(32 + 12 * math.cos(ang)) % 64] = cy
            for t in range(13):
                a[16 - int(t * 0.6), 32 + t] = gr
            a[9:11, 40:42] = am
            a[20:22, 22:24] = am
        elif kind == 1:   # gun camera: horizon, range marks, crosshair
            a[18:, :] = (8, 30, 22)
            a[18, :] = cy * 0.7
            a[15:17, 31:33] = cy
            a[16, 22:30] = cy
            a[16, 34:42] = cy
            a[6:14, 32] = cy
            a[18:26, 32] = cy
            for k in range(4): a[3, 4 + k * 3] = gr
            a[27:29, 4:20] = gr
        else:   # status bars
            for i, (ln, col) in enumerate([(50, gr), (34, gr), (20, am), (44, cy), (12, (240, 60, 50))]):
                a[3 + i * 6:6 + i * 6, 4:4 + ln] = col
        a[0, :] = a[-1, :] = (30, 34, 32)
        a[:, 0] = a[:, -1] = (30, 34, 32)
        put(u0, v0, a)
    screen(448, 376, 0)
    screen(384, 408, 1)
    screen(448, 408, 2)

    # ---------------------------------------------------------------- 16 x 16 colour patches
    def patch(col, row, base, noise=3, fn=None):
        a = np.ones((16, 16, 3), np.float32) * np.array(base, np.float32) + rng.normal(0, noise, (16, 16, 1))
        if fn: fn(a)
        put(col * 16, 448 + row * 16, a)

    def glass_fn(a): pass
    patch(0, 0, (176, 214, 226), 2)
    patch(1, 0, (40, 42, 38))
    patch(2, 0, (112, 114, 108), 6)
    patch(3, 0, (30, 30, 30), 2)
    def seat_fn(a):
        a[::4, :] -= 14
        a[:, ::4] -= 10
    patch(4, 0, (64, 70, 46), 3, seat_fn)
    patch(5, 0, (255, 250, 226), 1)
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
    # row 1: panel with switches, console top, padded seat back, radio, black vent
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

    out = np.clip(img, 0, 255).astype(np.uint8)
    # the glass patch is see-through (about 35% opaque)
    out[448:464, 0:16, 3] = 90
    Image.fromarray(out, "RGBA").save(path)


if __name__ == "__main__":
    import sys
    paint_texture(sys.argv[1] if len(sys.argv) > 1 else "big_tank.png")
