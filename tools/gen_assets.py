#!/usr/bin/env python3
"""Generates textures, item/model JSON, recipes and names for the war machines. Output: res/."""
import json, os, random
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "res")
A = os.path.join(ROOT, "assets", "warmachines")
Dd = os.path.join(ROOT, "data", "warmachines")
for d in ["textures/entity", "textures/item", "models/item", "items", "lang"]:
    os.makedirs(os.path.join(A, d), exist_ok=True)
os.makedirs(os.path.join(Dd, "recipe"), exist_ok=True)
random.seed(7)

# ---------- entity textures (256x256, one stripe of rows per part, see MachineModel) ----------
def paint(img, v0, v1, color, edge=None, noise=10):
    px = img.load()
    for y in range(v0, v1):
        for x in range(0, 256):
            n = random.randint(-noise, noise)
            c = tuple(max(0, min(255, k + n)) for k in color)
            if edge and (y % 8 == 0 or x % 16 == 0):
                c = tuple(max(0, k - 18) for k in c)
            px[x, y] = c + (255,)

def entity(name, stripes):
    img = Image.new("RGBA", (256, 256), (255, 0, 255, 255))
    for v0, v1, col, edge in stripes:
        paint(img, v0, v1, col, edge)
    img.save(os.path.join(A, "textures/entity", name + ".png"))

entity("tank", [
    (0, 62, (82, 96, 50), True),       # hull
    (64, 134, (44, 44, 48), True),     # tracks
    (136, 174, (95, 108, 58), True),   # turret
    (176, 212, (62, 64, 62), False),   # barrel
    (214, 232, (52, 60, 36), True),    # hatch
])
entity("car", [
    (0, 66, (196, 28, 32), False),     # body
    (68, 106, (28, 36, 56), False),    # cabin (dark glass)
    (108, 130, (24, 24, 26), False),   # wheels
    (132, 142, (32, 32, 36), False),   # spoiler
    (144, 150, (255, 224, 90), False), # headlights
    (152, 158, (230, 30, 30), False),  # tail lights
])


# ---------- fighter jet (war phase 3): 256x256, planar mapping, must agree with client/JetMesh.java ----------
# top view u 0..96 / v 0..128 (x -5.2..5.2, z -7.6..7.6), bottom view u 96..192, right side v 128..192 (nose at u 256),
# left side v 192..256 (nose at u 0), side height y 4.8 (v top) .. 0; colour patches at u 192..256, v 0..64.
JX, JZ, JY = 5.2, 7.6, 4.8
FONT3 = {  # 3x5 stencil letters
 'A': ["010", "101", "111", "101", "101"], 'B': ["110", "101", "110", "101", "110"], 'C': ["011", "100", "100", "100", "011"],
 'D': ["110", "101", "101", "101", "110"], 'E': ["111", "100", "110", "100", "111"], 'G': ["011", "100", "101", "101", "011"],
 'I': ["111", "010", "010", "010", "111"], 'K': ["101", "101", "110", "101", "101"], 'L': ["100", "100", "100", "100", "111"],
 'M': ["101", "111", "111", "101", "101"], 'N': ["101", "111", "111", "111", "101"], 'O': ["010", "101", "101", "101", "010"],
 'P': ["110", "101", "110", "100", "100"], 'R': ["110", "101", "110", "101", "101"], 'S': ["011", "100", "010", "001", "110"],
 'T': ["111", "010", "010", "010", "010"], 'U': ["101", "101", "101", "101", "111"], 'W': ["101", "101", "111", "111", "101"],
 'F': ["111", "100", "110", "100", "100"], 'H': ["101", "101", "111", "101", "101"], 'Y': ["101", "101", "010", "010", "010"],
 '0': ["111", "101", "101", "101", "111"], '1': ["010", "110", "010", "010", "111"], '2': ["110", "001", "010", "100", "111"],
 '3': ["110", "001", "010", "001", "110"], '4': ["101", "101", "111", "001", "001"], '5': ["111", "100", "110", "001", "110"],
 '6': ["011", "100", "111", "101", "111"], '7': ["111", "001", "010", "010", "010"], '8': ["111", "101", "111", "101", "111"],
 '9': ["111", "101", "111", "001", "110"], '-': ["000", "000", "111", "000", "000"], ' ': ["000"] * 5, '>': ["100", "010", "001", "010", "100"]}

def jet_texture():
    rr = random.Random(23)
    img = Image.new("RGBA", (256, 256), (120, 130, 142, 255))
    px = img.load()
    LIGHT, DARK, BELLY = (128, 139, 152), (96, 107, 122), (158, 165, 172)
    # camo blotches: soft-edged dark grey-blue shapes over the light grey-blue
    def camo(u0, v0, u1, v1, seed):
        r2 = random.Random(seed)
        blobs = [(r2.uniform(u0, u1), r2.uniform(v0, v1), r2.uniform(7, 16), r2.uniform(5, 12)) for _ in range(int((u1 - u0) * (v1 - v0) / 520))]
        for v in range(v0, v1):
            for u in range(u0, u1):
                d = min(((u - bu) / bw) ** 2 + ((v - bv) / bh) ** 2 for bu, bv, bw, bh in blobs)
                t = 1.0 if d < 0.85 else (0.0 if d > 1.15 else (1.15 - d) / 0.3)
                c = tuple(int(LIGHT[k] * (1 - t) + DARK[k] * t) for k in range(3))
                n = rr.randint(-4, 4)
                px[u, v] = (c[0] + n, c[1] + n, c[2] + n, 255)
    camo(0, 0, 96, 128, 1)
    camo(0, 128, 256, 256, 2)
    for v in range(0, 128):           # belly: plain light grey
        for u in range(96, 192):
            n = rr.randint(-3, 3)
            px[u, v] = (BELLY[0] + n, BELLY[1] + n, BELLY[2] + n, 255)
    # sides: the belly colour below the chine line (y < 1.55), blended
    for v in range(128, 256):
        y = JY - ((v - 128) % 64 + 0.5) / 64 * JY
        t = max(0.0, min(1.0, (1.62 - y) / 0.18))
        if t > 0:
            for u in range(256):
                c = px[u, v]
                px[u, v] = tuple(int(c[k] * (1 - t) + BELLY[k] * t) for k in range(3)) + (255,)
    d = ImageDraw.Draw(img)
    def top(x, z, bottom=False):   # mesh x, z -> top/bottom view pixel
        return ((x + JX) / (2 * JX) * 96 + (96 if bottom else 0), (z + JZ) / (2 * JZ) * 128)
    def side(z, y, right):         # mesh z, y -> side view pixel
        u = (JZ - z) / (2 * JZ) * 256 if right else (z + JZ) / (2 * JZ) * 256
        return (u, (JY - y) / JY * 64 + (128 if right else 192))
    def darken(u, v, amt):
        u, v = int(u), int(v)
        if 0 <= u < 256 and 0 <= v < 256:
            c = px[u, v]
            px[u, v] = (max(0, c[0] - amt), max(0, c[1] - amt), max(0, c[2] - amt), 255)
    # panel lines: run along the body (constant x on top, constant y on the sides) and across at frame stations
    stations = [-6.6, -5.3, -4.8, -1.4, 0.2, 1.8, 3.4, 4.9, 6.1]
    for bottom in (False, True):
        for z in stations:
            for x10 in range(-52, 53):
                u, v = top(x10 / 10, z, bottom)
                darken(u, v, 24)
        for x in (-0.55, 0.55, -1.6, 1.6, -2.9, 2.9, -4.1, 4.1):
            for z10 in range(-76, 76):
                u, v = top(x, z10 / 10, bottom)
                darken(u, v, 20)
        for x in (-2.2, 2.2, -3.6, 3.6):   # flap and aileron hinge lines across the wings
            pass
        for side_ in (-1, 1):              # flaps / ailerons: lines parallel to the trailing edge
            for t in range(0, 101):
                x = side_ * (1.0 + 3.9 * t / 100)
                z = 4.0 + 0.2 * t / 100
                u, v = top(x, z - 0.5, bottom)
                darken(u, v, 26)
    for right in (True, False):
        for z in stations:
            for y10 in range(0, 48):
                u, v = side(z, y10 / 10, right)
                darken(u, v, 22)
        for y in (2.25, 1.6, 1.25):
            for z10 in range(-70, 70):
                u, v = side(z10 / 10, y, right)
                darken(u, v, 18)
    # rivet dots along a few panel lines
    for z in stations:
        for x10 in range(-50, 51, 4):
            u, v = top(x10 / 10, z + 0.12)
            darken(u, v, 12)
    # radome: a darker grey nose cone (filled as pixel rectangles, no gaps)
    def fill_rect(p0, p1, col):
        (u0, v0), (u1, v1) = p0, p1
        for v in range(int(min(v0, v1)), int(max(v0, v1)) + 1):
            for u in range(int(min(u0, u1)), int(max(u0, u1)) + 1):
                if 0 <= u < 256 and 0 <= v < 256: px[u, v] = col
    for right in (True, False):
        fill_rect(side(-7.6, 2.6, right), side(-6.55, 1.0, right), (84, 90, 98, 255))
    for bottom in (False, True):
        fill_rect(top(-0.6, -7.6, bottom), top(0.6, -6.55, bottom), (84, 90, 98, 255))
    # anti-glare panel in front of the windscreen
    fill_rect(top(-0.42, -6.5), top(0.42, -4.85), (58, 62, 70, 255))
    # roundels (subdued military): dark blue ring, light grey, red centre
    def roundel(cu, cv, ru, rv):
        for v in range(int(cv - rv - 1), int(cv + rv + 2)):
            for u in range(int(cu - ru - 1), int(cu + ru + 2)):
                r = (((u + 0.5 - cu) / ru) ** 2 + ((v + 0.5 - cv) / rv) ** 2) ** 0.5
                if 0 <= u < 256 and 0 <= v < 256 and r <= 1:
                    px[u, v] = (36, 50, 92, 255) if r > 0.7 else (196, 200, 204, 255) if r > 0.38 else (158, 34, 38, 255)
    for x in (-3.3, 3.3):
        cu, cv = top(x, 2.3)
        roundel(cu, cv, 0.6 / (2 * JX) * 96, 0.6 / (2 * JZ) * 128)
    for right in (True, False):
        cu, cv = side(-0.9, 1.47, right)
        roundel(cu, cv, 0.3 / (2 * JZ) * 256, 0.3 / JY * 64)
    # stencils
    def text3(u, v, s, col=(30, 32, 36), scale=1):
        for i, ch in enumerate(s):
            g = FONT3.get(ch, FONT3[' '])
            for gy, row in enumerate(g):
                for gx, bit in enumerate(row):
                    if bit == '1':
                        for sy in range(scale):
                            for sx in range(scale):
                                uu, vv = int(u + (i * 4 + gx) * scale + sx), int(v + gy * scale + sy)
                                if 0 <= uu < 256 and 0 <= vv < 256: px[uu, vv] = col + (255,)
    for right in (True, False):
        # tail number on the fins (two digits big, unit letters small)
        u, v = side(5.65 if right else 4.35, 3.55, right)
        text3(u, v, "07", (24, 28, 36), 2)
        u, v = side(5.9 if right else 4.1, 2.9, right)
        text3(u, v, "WM", (30, 34, 40), 1)
        # rescue arrow and danger stencils by the cockpit and the intake
        u, v = side(-4.2 if right else -5.2, 2.2, right)
        text3(u, v, "RESCUE", (150, 82, 52))
        u, v = side(-2.45 if right else -3.0, 1.85, right)
        text3(u, v, "DANGER", (150, 82, 52))
        u, v = side(1.6 if right else 0.6, 2.1, right)
        text3(u, v, "NO STEP", (34, 36, 40))
    # walkway outlines by the wing roots (top), the "no step" areas beyond them
    for x0 in (-2.0, 1.1):
        (u0, v0), (u1, v1) = top(x0, -0.6), top(x0 + 0.9, 1.6)
        for u in range(int(u0), int(u1) + 1):
            for v in (int(v0), int(v1)):
                px[u, v] = (44, 48, 54, 255)
        for v in range(int(v0), int(v1) + 1):
            for u in (int(u0), int(u1)):
                px[u, v] = (44, 48, 54, 255)
    # faint dirty exhaust stain toward the tail (sides, top and belly), streaking back
    for v in range(256):
        for u in range(256):
            if u >= 192 and v < 128: continue
            if v < 128:
                z = (v + 0.5) / 128 * 2 * JZ - JZ
            else:
                uu = u + 0.5
                z = JZ - uu / 256 * 2 * JZ if v < 192 else uu / 256 * 2 * JZ - JZ
            if v >= 128 and JY - ((v - 128) % 64 + 0.5) / 64 * JY > 2.6: continue   # not up the fins
            if z > 5.4:
                t = min(1.0, (z - 5.4) / 1.6) * (0.55 + 0.25 * random.Random(u * 7 + 3).random())
                c = px[u, v]
                px[u, v] = (int(c[0] * (1 - 0.45 * t)), int(c[1] * (1 - 0.45 * t)), int(c[2] * (1 - 0.42 * t)), 255)
    # colour patches
    def patch(u0, v0, u1, v1, fn):
        for v in range(v0, v1):
            for u in range(u0, u1):
                px[u, v] = fn((u - u0) / max(1, u1 - u0 - 1), (v - v0) / max(1, v1 - v0 - 1))
    patch(192, 0, 208, 16, lambda s, t: (int(96 + 70 * (1 - t) * s), int(112 + 70 * (1 - t) * s), int(118 + 60 * (1 - t) * s), int(62 + 70 * (1 - t) * s)))  # clear glass, a streak of reflection
    patch(208, 0, 224, 16, lambda s, t: (14, 15, 17, 255))                                                         # intake duct
    patch(224, 0, 256, 32, lambda s, t: (int((112 + 36 * abs(((s * 8) % 2) - 1)) * (1 - 0.30 * t)), int((116 + 36 * abs(((s * 8) % 2) - 1)) * (1 - 0.30 * t)), int((122 + 36 * abs(((s * 8) % 2) - 1)) * (1 - 0.28 * t)), 255))  # titanium nozzle petals, heat-darkened toward the exit
    patch(192, 16, 208, 32, lambda s, t: (int(34 + 20 * t), int(30 + 16 * t), int(28 + 12 * t), 255))               # soot
    patch(208, 16, 224, 32, lambda s, t: (186, 188, 190, 255))                                                      # gear / lips
    patch(192, 32, 208, 48, lambda s, t: (24, 24, 26, 255))                                                         # tyre
    patch(208, 32, 224, 48, lambda s, t: (int(232 - 26 * t), int(232 - 26 * t), int(226 - 26 * t), 255))            # white helmet
    patch(224, 32, 240, 48, lambda s, t: (int(70 + 90 * (1 - t) * s), int(52 + 64 * (1 - t) * s), int(18 + 14 * (1 - t)), 255))  # gold visor
    patch(240, 32, 256, 48, lambda s, t: (64, 70, 58, 255))                                                         # oxygen mask
    patch(192, 48, 208, 64, lambda s, t: (int(92 - 14 * t), int(100 - 14 * t), int(66 - 10 * t), 255))             # flight suit
    patch(208, 48, 224, 64, lambda s, t: (52, 56, 62, 255))                                                         # canopy frame
    patch(224, 48, 240, 64, lambda s, t: (112, 118, 124, 255))                                                      # rails, pylons
    patch(240, 48, 256, 64, lambda s, t: (40, 40, 44, 255))                                                         # seat
    # missiles and the bomb (u 192..256, v 64..96)
    patch(192, 64, 208, 80, lambda s, t: (int(226 - 14 * abs(s - 0.5)), int(228 - 14 * abs(s - 0.5)), int(222 - 14 * abs(s - 0.5)), 255))  # missile body, off-white
    patch(208, 64, 224, 80, lambda s, t: (206, 166, 38, 255))                                                       # warhead band, yellow
    patch(224, 64, 240, 80, lambda s, t: (int(46 + 30 * (1 - t)), int(50 + 30 * (1 - t)), int(54 + 30 * (1 - t)), 255))  # seeker dome, dark glass
    patch(240, 64, 256, 80, lambda s, t: (int(84 - 10 * abs(s - 0.5)), int(90 - 10 * abs(s - 0.5)), int(60 - 8 * abs(s - 0.5)), 255))  # bomb, olive drab
    patch(192, 80, 208, 96, lambda s, t: (150, 152, 150, 255))                                                      # missile fins, light grey
    patch(208, 80, 224, 96, lambda s, t: (int(150 + 60 * (1 - t)), int(150 + 60 * (1 - t)), int(150 + 60 * (1 - t)), 255))  # muzzle steel
    img.save(os.path.join(A, "textures/entity", "jet.png"))
jet_texture()

# the big tank (war phase 4): 512 x 512, painted by tools/gen_bigtank.py
import sys as _sys
_sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_bigtank
gen_bigtank.paint_texture(os.path.join(A, "textures/entity", "big_tank.png"))

# ---------- item icons (16x16 pixel art) ----------
PAL = {'.': None, 'D': (34, 34, 40), 'G': (108, 114, 126), 'L': (160, 166, 178), 'K': (112, 72, 40),
       'k': (80, 50, 28), 'Y': (214, 170, 60), 'y': (150, 110, 30), 'R': (190, 40, 40), 'g': (82, 96, 50),
       'h': (60, 72, 36), 'B': (30, 30, 34), 'W': (230, 230, 235), 'O': (255, 150, 40),
       'V': (14, 8, 24), 'P': (46, 24, 78), 'p': (78, 44, 120), 'N': (60, 255, 110), 'n': (20, 150, 60),
       'J': (128, 140, 154), 'j': (88, 99, 114), 'c': (54, 80, 96), 'C': (150, 190, 205), 'F': (255, 160, 50), 'f': (255, 90, 30)}

ART = {
 "big_tank": [
  "................",
  "................",
  "................",
  "........hhh.....",
  "DDDDDDDhhhhhJ...",
  "......ggggggg...",
  ".....gCCgCCgg...",
  "....ggggggggggg.",
  "..ggggggggggggg.",
  "..BBBBBBBBBBBBB.",
  ".BGBGBGBGBGBGBGB",
  "..BBBBBBBBBBBBB.",
  "................",
  "................",
  "................",
  "................"],
 "pistol": [
  "................",
  "................",
  "................",
  "..DDDDDDDDDDDD..",
  "..DLLLLLLLLLGD..",
  "..DGGGGGGGGGGD..",
  "..DDDDDGDDDDDD..",
  ".....DKKD.......",
  ".....DKKD.......",
  ".....DKkD.......",
  ".....DKkD.......",
  ".....DDDD.......",
  "................",
  "................",
  "................",
  "................"],
 "ak": [
  "................",
  "................",
  "................",
  "................",
  "..........DDDDD.",
  "DDDDDDDDDDGGLGD.",
  "DKKKKKDDGGGGGGDD",
  "DKKkKKDDDDDGDDD.",
  "DKKKKKDKKD.DGD..",
  ".DDDDD.DKKD..D..",
  "........DkKD....",
  ".........DDD....",
  "................",
  "................",
  "................",
  "................"],
 "machine_gun": [
  "................",
  "................",
  "..........DD....",
  "DDDDDDDDDDLLDDD.",
  "DGGGGGGGGGGGGGGD",
  "DLLLLLLLLLLLGGGD",
  "DDDDDDDDDDDGGDDD",
  "...DD...DDDDKKD.",
  "..D..D..DYYDDKD.",
  "..D..D..DYYD.DD.",
  ".D....D.DDDD....",
  "D......D........",
  "................",
  "................",
  "................",
  "................"],
 "rocket_launcher": [
  "................",
  "................",
  "..........DDDD..",
  ".DDDDDDDDDGGGGD.",
  "DGGGGGGGGGGLLLGD",
  "DGLLLLLLLGGGGGGD",
  ".DDDDDDDDDRRRRD.",
  "...DD..D..DRRD..",
  "...KKDDDK.DDD...",
  "...KK..DK.......",
  "....K....K......",
  "................",
  "................",
  "................",
  "................",
  "................"],

 "mask_of_doom": [
  "................",
  "...VVVVVVVVVV...",
  "..VPPPPPPPPPPV..",
  ".VPppppppppppPV.",
  ".VPpNNppppNNpPV.",
  ".VPpNNNppNNNpPV.",
  ".VPpnNnppnNnpPV.",
  ".VPppppVVppppPV.",
  ".VPppppVVppppPV.",
  "..VPpVVVVVVpPV..",
  "..VPPpVnnVpPPV..",
  "...VPPpVVpPPV...",
  "....VVPPPPVV....",
  ".....VVVVVV.....",
  "................",
  "................"],
 "doom_helmet": [
  "................",
  "................",
  "...VVVVVVVVVV...",
  "..VPPPPPPPPPPV..",
  ".VPppppppppppPV.",
  ".VPpNNppppNNpPV.",
  ".VPppppppppppPV.",
  ".VPpVVVppVVVpPV.",
  ".VPpV.VVVV.VpPV.",
  ".VVVV......VVVV.",
  "................",
  "................",
  "................",
  "................",
  "................",
  "................"],
 "doom_chestplate": [
  "................",
  "..VVV......VVV..",
  ".VPPPV....VPPPV.",
  ".VPppVVVVVVppPV.",
  ".VPppPPNNPPppPV.",
  ".VPppPPNNPPppPV.",
  "..VVPpPNNPpPVV..",
  "...VPpPPPPpPV...",
  "...VPpPnnPpPV...",
  "...VPpPPPPpPV...",
  "...VPPPPPPPPV...",
  "....VVVVVVVV....",
  "................",
  "................",
  "................",
  "................"],
 "doom_leggings": [
  "................",
  "...VVVVVVVVVV...",
  "...VPPPPPPPPV...",
  "...VPpNnnNpPV...",
  "...VPpPPPPpPV...",
  "...VPpPVVPpPV...",
  "...VPpV..VpPV...",
  "...VPpV..VpPV...",
  "...VPpV..VpPV...",
  "...VPPV..VPPV...",
  "...VVVV..VVVV...",
  "................",
  "................",
  "................",
  "................",
  "................"],
 "doom_boots": [
  "................",
  "................",
  "................",
  "................",
  "................",
  "..VVVV....VVVV..",
  "..VPpV....VPpV..",
  "..VPpV....VPpV..",
  "..VPpV....VPpV..",
  ".VPppVV..VVpppV.",
  ".VPNNppV.VppNNV.",
  ".VVVVVVV.VVVVVV.",
  "................",
  "................",
  "................",
  "................"],
 "bullet": [
  "................",
  "................",
  "................",
  "...Y..Y..Y......",
  "..YYY.YY.YY.....",
  "..YYY.YY.YY.....",
  "..yyy.yy.yy.....",
  "..yyy.yy.yy.....",
  "..yyy.yy.yy.....",
  "................",
  "................",
  "................",
  "................",
  "................",
  "................",
  "................"],
 "tank_shell": [
  "................",
  "................",
  "......GL........",
  ".....GGLL.......",
  ".....GGLL.......",
  ".....GGLL.......",
  ".....RRRR.......",
  ".....YYYY.......",
  ".....YYYY.......",
  ".....yyyy.......",
  ".....yyyy.......",
  "................",
  "................",
  "................",
  "................",
  "................"],
 "tank": [
  "................",
  "................",
  "................",
  "......hhhh......",
  "..DDDDggggGGGGGG",
  "...DDggggggggggD",
  "..gggggggggggg..",
  ".BBBBBBBBBBBBBB.",
  "BGBGBGBGBGBGBGBB",
  ".BBBBBBBBBBBBBB.",
  "................",
  "................",
  "................",
  "................",
  "................",
  "................"],
 "car": [
  "................",
  "................",
  "................",
  "................",
  "......DDDDDD....",
  ".....DLLLDLLD...",
  "...DDRRRRRRRRDD.",
  "..RRRRRRRRRRRRRR",
  "..RRRRRRRRRRRRYR",
  "...BBBB..BBBB...",
  "...BWWB..BWWB...",
  "...BBBB..BBBB...",
  "................",
  "................",
  "................",
  "................"],
 "pilot_helmet": [
  "................",
  "................",
  ".....WWWWWW.....",
  "....WWWWWWWW....",
  "...WWWWWWWWWW...",
  "...WWWWWWWWWW...",
  "...WYYYYYYYYW...",
  "...WYYyyyyYYW...",
  "...LWYYYYYYWL...",
  "...LWWhhhhWWL...",
  "....WhhhhhhW....",
  ".....hhGGhh.....",
  "......hhhhD.....",
  ".........DD.....",
  "..........D.....",
  "................"],
 "flight_suit": [
  "................",
  "................",
  "...hhhh..hhhh...",
  "..hgggghhggggh..",
  ".hggDgggggDgggh.",
  ".hgggDgggDggggh.",
  ".hgRggDgDggggGh.",
  ".hgggggDgggggGh.",
  ".hhgggDgDgggghh.",
  "..hggDgggDgggh..",
  "..hgDDDDDDDDgh..",
  "..hggggYggggggh.",
  "..hgggggggggggh.",
  "..hhhhhhhhhhhh..",
  "................",
  "................"],
 "flight_suit_legs": [
  "................",
  "................",
  "....hhhhhhhh....",
  "....hDDDDDDh....",
  "....hgggggggh...",
  "....hghhhghh....",
  "....hgg.hhgg....",
  "....hgh..hgh....",
  "....hgh..hgh....",
  "....hgD..hgD....",
  "....hgh..hgh....",
  "....hgh..hgh....",
  "....hgh..hgh....",
  "....hhh..hhh....",
  "................",
  "................"],
 "flight_boots": [
  "................",
  "................",
  "................",
  "................",
  "................",
  "...BBB....BBB...",
  "...BGB....BGB...",
  "...BBB....BBB...",
  "...BBB....BBB...",
  "...BBB....BBB...",
  "...BBBB...BBBB..",
  "..BBBBBB.BBBBBB.",
  "..DDDDDD.DDDDDD.",
  "................",
  "................",
  "................"],
 "fighter_jet": [
  "................",
  "................",
  "..j.............",
  "..jj............",
  "..jJj...........",
  "..jJJj....cc....",
  "..jJJJj..cCCc...",
  "fFjJJJJJJJJJJJj.",
  "fFjJJJjjjJJJJJJj",
  "..jjJJJJJJJJjj..",
  "....jjjjjjjj....",
  ".....jJJJj......",
  "......jj........",
  "................",
  "................",
  "................"],
 # Ethan, 16 Oct 2026: "give me a jetpack": twin tanks, the harness, the nozzles with their flames
 "jetpack": [
  "................",
  "....hhh..hhh....",
  "...hgggh hgggh..".replace(" ", "h"),
  "...hgLgh.hgLgh..",
  "...hgggDDhgggh..",
  "...hgggDDhgggh..",
  "...hgYghhhgYgh..",
  "...hgggh.hgggh..",
  "...hgggh.hgggh..",
  "...hgggh.hgggh..",
  "...hhhhh.hhhhh..",
  "....GLG...GLG...",
  "....DDD...DDD...",
  ".....F.....F....",
  "....fFf...fFf...",
  ".....f.....f...."],
}
for name, rows in ART.items():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row[:16]):
            c = PAL.get(ch)
            if c:
                px[x, y] = c + (255,)
    img.save(os.path.join(A, "textures/item", name + ".png"))
    json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "warmachines:item/" + name}},
              open(os.path.join(A, "models/item", name + ".json"), "w"))
    json.dump({"model": {"type": "minecraft:model", "model": "warmachines:item/" + name}},
              open(os.path.join(A, "items", name + ".json"), "w"))

# ---------- the soldiers (war phase 5): skins, kit, combat armour, gear icons, the guns as 3D items (overwrites the
# three guns' item files written just above) ----------
import gen_soldiers
gen_soldiers.generate(A)
# ---------- the city's defenders, cannon and catapult (war phase 6) ----------
import gen_city
gen_city.generate(A)
# ---------- the helicopters (war phase 7): their paint and the item icon ----------
import gen_heli
gen_heli.generate(A)
# ---------- war phase 8: the Humvees, truck, howitzer, the medic/sniper/engineer gear, archers and clerics ----------
import gen_more
gen_more.generate(A)
# ---------- war phase 9 (war feel): the Command Radio, smoke grenades, flare gun, the radar scope ----------
import gen_warfeel
gen_warfeel.generate(A)

# ---------- names ----------
_lang = {
    "item.warmachines.pistol": "Pistol", "item.warmachines.ak": "AK", "item.warmachines.machine_gun": "Machine Gun", "item.warmachines.rocket_launcher": "Rocket Launcher (retired, tanks only)",
    "item.warmachines.bullet": "Bullet", "item.warmachines.tank_shell": "Tank Shell",
    "item.warmachines.mask_of_doom": "Mask of Doom", "item.warmachines.doom_helmet": "Doom Helmet", "item.warmachines.doom_chestplate": "Doom Chestplate",
    "item.warmachines.doom_leggings": "Doom Leggings", "item.warmachines.doom_boots": "Doom Boots",
    "item.warmachines.tank": "Tank", "item.warmachines.big_tank": "Big Tank", "item.warmachines.car": "Car", "item.warmachines.fighter_jet": "Fighter Jet",
    "item.warmachines.pilot_helmet": "Pilot Helmet", "item.warmachines.flight_suit": "Flight Suit",
    "item.warmachines.flight_suit_legs": "Flight Suit Trousers", "item.warmachines.flight_boots": "Flight Boots",
    "item.warmachines.jetpack": "Jetpack (wear it: hold Space to fly, Shift to go down)",
    "entity.warmachines.tank": "Tank", "entity.warmachines.big_tank": "Big Tank", "entity.warmachines.car": "Car", "entity.warmachines.fighter_jet": "Fighter Jet", "entity.warmachines.ordnance": "Jet Missile",
    "key.warmachines.reload": "Reload gun", "key.category.warmachines.war_machines": "War Machines",
    "key.warmachines.jet_camera": "Jet camera (first person, chase, wide)", "key.warmachines.swap_seat": "Next free seat",
    "msg.warmachines.seat": "Seat %s",
}
_lang.update(gen_soldiers.LANG)
_lang.update(gen_city.LANG)
_lang.update(gen_heli.LANG)
_lang.update(gen_more.LANG)
_lang.update(gen_warfeel.LANG)
json.dump(_lang, open(os.path.join(A, "lang/en_us.json"), "w"), indent=1)

# ---------- recipes (shapeless) ----------
def recipe(name, ings, result, count=1, cat="equipment"):
    json.dump({"type": "minecraft:crafting_shapeless", "category": cat, "ingredients": ings,
               "result": {"id": "warmachines:" + result, "count": count}},
              open(os.path.join(Dd, "recipe", name + ".json"), "w"), indent=1)
I, G, S, RS = "minecraft:iron_ingot", "minecraft:gunpowder", "minecraft:stick", "minecraft:redstone"
recipe("bullet", [G, I], "bullet", 24)
# no rocket launcher recipe any more (12 Oct 2026, war spec R3: rockets are only on tanks)
if os.path.exists(os.path.join(Dd, "recipe", "rocket_launcher.json")): os.remove(os.path.join(Dd, "recipe", "rocket_launcher.json"))
recipe("tank_shell", ["minecraft:tnt", I, I], "tank_shell", 4)
recipe("pistol", [I, I, I, G, S], "pistol")
recipe("ak", [I, I, I, I, I, S, "#minecraft:planks", G, G], "ak")
recipe("machine_gun", ["minecraft:iron_block", "minecraft:iron_block", I, I, I, RS, G, G, S], "machine_gun")
recipe("tank", ["minecraft:iron_block"] * 5 + ["minecraft:tnt", "minecraft:tnt", "minecraft:furnace", "minecraft:minecart"], "tank")
# SPEC-04 asks for 4 tanks + 9 iron blocks + 4 glass (17 items), but a crafting grid holds 9: the closest that fits
recipe("big_tank", ["warmachines:tank"] * 4 + ["minecraft:iron_block"] * 3 + ["minecraft:glass"] * 2, "big_tank")
recipe("car", [I] * 5 + ["minecraft:redstone_block", "minecraft:black_wool", "minecraft:black_wool", "minecraft:glass_pane"], "car")
recipe("fighter_jet", ["minecraft:iron_block"] * 4 + ["minecraft:glass_pane", "minecraft:redstone_block", "minecraft:blaze_rod", "minecraft:blaze_rod", "minecraft:firework_rocket"], "fighter_jet")
recipe("helicopter", ["minecraft:iron_block"] * 4 + ["minecraft:glass_pane", "minecraft:redstone_block", "minecraft:blaze_rod", "minecraft:phantom_membrane", "minecraft:phantom_membrane"], "helicopter")
# war phase 8 (SPEC-08)
recipe("sniper_rifle", [I, I, I, I, "minecraft:spyglass", "minecraft:stick", G, G], "sniper_rifle")
recipe("humvee_gun", ["warmachines:car", "minecraft:iron_block", "minecraft:iron_block", "warmachines:machine_gun", "minecraft:black_wool", "minecraft:black_wool", "minecraft:glass_pane"], "humvee_gun")
recipe("humvee_troop", ["warmachines:car", "minecraft:iron_block", "minecraft:iron_block", "minecraft:white_wool", "minecraft:white_wool", "minecraft:black_wool", "minecraft:black_wool", "minecraft:glass_pane"], "humvee_troop")
recipe("troop_truck", ["minecraft:iron_block"] * 3 + ["minecraft:redstone_block", "minecraft:green_wool", "minecraft:green_wool", "minecraft:black_wool", "minecraft:black_wool", "minecraft:glass_pane"], "troop_truck")
recipe("howitzer", ["minecraft:iron_block"] * 4 + ["minecraft:tnt", "minecraft:tnt", "minecraft:black_wool", "minecraft:black_wool", "minecraft:redstone"], "howitzer")
# war phase 9 (SPEC-09)
recipe("command_radio", [I, I, I, RS, RS, "minecraft:copper_ingot", "minecraft:lightning_rod", "minecraft:note_block"], "command_radio")
recipe("smoke_grenade", [I, G, "minecraft:white_dye", "minecraft:white_dye"], "smoke_grenade", 4)
recipe("red_smoke_grenade", ["warmachines:smoke_grenade", "minecraft:red_dye"], "red_smoke_grenade")
recipe("flare_gun", [I, I, "minecraft:orange_dye", "minecraft:glowstone_dust", G, S], "flare_gun")
recipe("mask_of_doom", ["minecraft:nether_star", "minecraft:obsidian", "minecraft:obsidian", "minecraft:emerald_block", "minecraft:wither_skeleton_skull"], "mask_of_doom")

# ---------- doom armour on the player (Ethan, 16 Oct 2026: "like Avengers: Doomsday"): painted from scratch, not recoloured.
# The titanium mask (eye slits, nose ridge, the grim mouth grille, rivets), a forest-green tunic over dark mail with a
# gorget and a leather belt with a round steel buckle, plate arms with mail at the elbow and flared gauntlets, green tunic
# skirts over the thighs, steel greaves and sabatons. The 3D hood, cloak, pauldrons and cuffs are client/DoomMesh. ----------
os.makedirs(os.path.join(A, "equipment"), exist_ok=True)
def doom_layer(layer):
    rr = random.Random(16 + (layer == "humanoid_leggings"))
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    op = img.load()
    def j(c, n=5):
        k = rr.randint(-n, n)
        return (max(0, min(255, c[0] + k)), max(0, min(255, c[1] + k)), max(0, min(255, c[2] + k)), 255)
    STEEL, STEEL_HI, STEEL_D = (186, 190, 198), (224, 228, 234), (104, 108, 116)
    GREEN, GREEN_D, GREEN_HI = (36, 74, 44), (22, 46, 28), (52, 98, 60)
    MAILC, LEATHER, GLOW, DARK = (92, 96, 102), (66, 44, 28), (110, 255, 140), (10, 14, 12)
    def mailpx(x, y):
        return j((122, 126, 132) if (x + y) % 2 == 0 else (70, 74, 80), 4)
    def fill(x0, y0, x1, y1, fn):
        for y in range(y0, y1):
            for x in range(x0, x1):
                c = fn(x - x0, y - y0, x, y)
                if c is not None:
                    op[x, y] = c if len(c) == 4 else j(c)
    def cube(u, v, w, h, d, fn):
        """A box's faces in the classic layout (u, v; width w, height h, depth d): fn(face, x, y, fw, fh)."""
        faces = {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
                 "left": (u + d + w, v + d, d, h), "back": (u + d + w + d, v + d, w, h)}
        for f, (fx, fy, fw, fh) in faces.items():
            fill(fx, fy, fx + fw, fy + fh, lambda x, y, X, Y, f=f, fw=fw, fh=fh: fn(f, x, y, fw, fh))
    if layer == "humanoid":
        # the head: the titanium mask in front, steel round it (the hood covers the rest)
        def head(f, x, y, fw, fh):
            if f != "front":
                return j(STEEL_D if (x + y) % 5 else STEEL, 4)
            if y == 0: return j(STEEL_D)
            if y == 1: return j(STEEL_HI if 1 <= x <= 6 else STEEL)                      # the brow ridge
            if y == 2:
                if x in (1, 2, 5, 6): return j(GLOW if x in (2, 5) else (30, 90, 44), 8)   # the eye slits, a green glow deep inside
                return j(STEEL_HI if x in (3, 4) else STEEL)
            if y in (3, 4): return j(STEEL_HI if x in (3, 4) else (STEEL if x not in (0, 7) else STEEL_D))   # nose ridge, cheeks
            if y == 5:
                if 1 <= x <= 6: return j(DARK if x % 2 == 1 else STEEL_D, 3)                # the mouth grille
                return j(STEEL_D)
            if y == 6: return j((210, 214, 220) if x in (0, 7) else STEEL)                  # rivets at the jaw
            return j(STEEL_D)
        cube(0, 0, 8, 8, 8, head)
        # the body: gorget, green tunic, the belt and its round buckle
        def body(f, x, y, fw, fh):
            if f in ("top", "bottom"): return j(GREEN_D)
            if y < 2: return j(STEEL if y == 0 else STEEL_HI) if f in ("front", "back") else j(STEEL)
            if y == 8:
                if f == "front" and x in (3, 4): return j((228, 232, 236))
                return j(LEATHER)
            if f == "front" and y == 7 and x in (3, 4): return j(STEEL)
            if f == "front" and x in (0, 7): return mailpx(x, y)                               # mail at the sides under the tunic
            if f in ("right", "left"): return mailpx(x, y)
            g = GREEN_HI if (f == "front" and x in (2, 5) and y < 7) else (GREEN if (x + y // 3) % 4 else GREEN_D)
            if f == "front" and 2 <= y <= 5 and x in (3, 4): return j(GLOW if y in (3, 4) else (40, 160, 70), 10)   # his rune at the chest
            return j(g)
        cube(16, 16, 8, 12, 4, body)
        # the arms: plate, mail at the elbow, flared gauntlets
        def arm(f, x, y, fw, fh):
            if f == "top": return j(STEEL)
            if f == "bottom": return j(STEEL_D)
            if y < 4: return j(STEEL_HI if x == 1 else STEEL)
            if y < 6: return mailpx(x, y)
            if y == 6: return j(STEEL_HI)                                                  # the gauntlet's flared rim
            if y >= 10: return j(STEEL_D if (x + y) % 2 else STEEL)                       # the fingers' plates
            return j(STEEL if x != 1 else STEEL_HI)
        cube(40, 16, 4, 12, 4, arm)
        # the boots: steel sabatons over the lower legs (the leggings layer has the rest)
        def boots(f, x, y, fw, fh):
            if f == "top": return None
            if f == "bottom": return j(STEEL_D)
            if y < 6: return None
            if y == 6: return j(STEEL_HI)
            return j(STEEL_D if y == 11 else (STEEL if x != 1 else STEEL_HI))
        cube(0, 16, 4, 12, 4, boots)
    else:
        # the waist: the tunic under the belt
        def waist(f, x, y, fw, fh):
            if f in ("top", "bottom"): return j(GREEN_D)
            if y < 8: return None
            if y == 8: return j(LEATHER)
            return j(GREEN if (x + y) % 4 else GREEN_D)
        cube(16, 16, 8, 12, 4, waist)
        # the legs: green tunic skirts over mail at the thighs, steel greaves below the knee
        def leg(f, x, y, fw, fh):
            if f == "top": return j(GREEN_D)
            if f == "bottom": return j(STEEL_D)
            if y < 5:
                if f in ("front", "back"): return j(GREEN_HI if y == 0 else (GREEN if (x + y) % 3 else GREEN_D))
                return mailpx(x, y)
            if y == 5: return j(GREEN_D) if f in ("front", "back") else mailpx(x, y)
            if y == 6: return j(STEEL_HI) if f == "front" else j(STEEL)                  # the knee cop
            return j(STEEL if x != 1 else STEEL_HI)
        cube(0, 16, 4, 12, 4, leg)
    return img
for layer in ["humanoid", "humanoid_leggings"]:
    os.makedirs(os.path.join(A, "textures/entity/equipment", layer), exist_ok=True)
    doom_layer(layer).save(os.path.join(A, "textures/entity/equipment", layer, "doom.png"))
json.dump({"layers": {"humanoid": [{"texture": "warmachines:doom"}], "humanoid_leggings": [{"texture": "warmachines:doom"}]}},
          open(os.path.join(A, "equipment", "doom.json"), "w"), indent=1)
# ---------- the fighter pilot's gear on a person (war spec 03, 12 Oct): flight helmet with tinted visor and oxygen mask,
# olive flight suit with harness, patches and the mask hose, G-suit trousers with hoses, black flight boots ----------
def pilot_layers():
    rr = random.Random(23)
    def jit(c, n=6):
        d = rr.randint(-n, n)
        return tuple(max(0, min(255, v + d)) for v in c[:3]) + (255,)
    OLIVE, OLIVE_D, STRAP, HOSE, STEEL = (96, 104, 66), (70, 78, 46), (40, 42, 38), (52, 56, 50), (150, 156, 164)
    for layer in ["humanoid", "humanoid_leggings"]:
        src = Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "vanilla", "iron_" + layer + ".png")).convert("RGBA")
        out = Image.new("RGBA", src.size, (0, 0, 0, 0))
        sp, op = src.load(), out.load()
        if layer == "humanoid":
            # the head is left empty: the helmet is drawn in 3D (JetMesh.gearHead, a rounded shell; phase 7), not as the armour cube
            # flight suit top: body u16..40 v16..32, right arm u40..56 v16..32 (mirrored for the left)
            for y in range(16, 32):
                for x in range(16, 56):
                    op[x, y] = jit(OLIVE)
            for y in range(20, 32):                                    # harness straps down the chest and the back
                for x in (21, 26, 34, 37):
                    op[x, y] = jit(STRAP, 3)
            for x in range(20, 28):
                op[x, 28] = jit(STRAP, 3)                              # lap belt
            op[23, 28] = op[24, 28] = jit((186, 188, 190), 3)          # buckle
            for (x, y) in [(20, 20), (21, 21), (21, 22), (22, 23), (22, 24)]:
                op[x, y] = jit(HOSE, 3)                               # the mask hose down to the connector
            op[22, 25] = op[23, 25] = jit(STEEL, 3)
            for x in range(25, 28):
                op[x, 21] = jit((214, 210, 196), 3)                    # name tag
            for (x, y, c) in [(45, 21, (180, 40, 40)), (46, 21, (230, 230, 230)), (47, 21, (40, 60, 150)),
                              (45, 22, (180, 40, 40)), (46, 22, (230, 230, 230)), (47, 22, (40, 60, 150))]:
                op[x, y] = jit(c, 3)                                   # shoulder flag patch
            for y in range(29, 32):
                for x in range(40, 56):
                    op[x, y] = jit((58, 52, 44))                        # flight gloves
            # flight boots: lower legs u0..16 v26..32, black leather, laces, thick soles
            for y in range(26, 32):
                for x in range(0, 16):
                    op[x, y] = jit((30, 30, 32) if y < 31 else (18, 18, 18), 3)
            for x in range(4, 16):
                op[x, 20 + 6] = jit((44, 44, 46), 3)
            for (x, y) in [(5, 27), (6, 28), (5, 29)]:
                op[x, y] = jit((120, 120, 120), 3)                     # laces
            for x in range(8, 12):
                for y in range(16, 20):
                    op[x, y] = jit((18, 18, 18), 2)                    # soles (bottom face of the leg)
        else:
            for y in range(16, 32):
                for x in range(0, 40):
                    if sp[x, y][3] or x < 16:
                        op[x, y] = jit(OLIVE)
            for y in range(19, 31):                                     # G-suit: darker bladder panels and a hose down each leg
                op[1, y] = op[2, y] = jit(OLIVE_D, 4)
                op[5, y] = jit(OLIVE_D, 4)
                op[0, y] = jit(HOSE, 3)
            for y in range(22, 25):                                     # thigh pockets
                for x in range(4, 8):
                    op[x, y] = jit((82, 90, 56))
            for x in range(16, 40):
                if sp[x, 20][3] or sp[x, 26][3]:
                    op[x, 26 if sp[x, 26][3] else 20] = jit(STRAP, 3)  # belt
        out.save(os.path.join(A, "textures/entity/equipment", layer, "pilot.png"))
    json.dump({"layers": {"humanoid": [{"texture": "warmachines:pilot"}], "humanoid_leggings": [{"texture": "warmachines:pilot"}]}},
              open(os.path.join(A, "equipment", "pilot.json"), "w"), indent=1)
pilot_layers()
print("assets generated")
