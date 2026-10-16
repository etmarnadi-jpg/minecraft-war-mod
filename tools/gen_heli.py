"""The helicopter's paint (war phase 7, SPEC-07): heli.png (olive camouflage) and heli_captain.png (black and gold with
the white captain's stripe), 256 x 256 each, and the helicopter item icon.

The layout must agree with src/ethan/warmachines/client/HeliMesh.java (AUTO and the patches):
  top view     u 0..96   (mesh x -3..3)            v 0..128 (mesh z -5.9..8.3)
  bottom view  u 96..192 (the same, from below)     v 0..128
  right side   u 0..256  (u = (8.3 - z) / 14.2 * 256, nose on the right)   v 128..192 (v = (5 - y) / 5 * 64)
  left side    u 0..256  (u = (z + 5.9) / 14.2 * 256, nose on the left)    v 192..256
  patches      16 x 16 at u 192..256, v 0..80 (columns 12..15, rows 0..4)
"""
import json, os, random
from PIL import Image

XH, Z0, Z1, YT = 3.0, -5.9, 8.3, 5.0
ZL = Z1 - Z0

# the hull's centre line (z, centre height, half height top, bottom): HeliMesh.KEY, for stripes that follow the body
KEY = [(-5.80, 1.52, 0.00, 0.00), (-5.66, 1.53, 0.30, 0.34), (-5.30, 1.60, 0.66, 0.70), (-4.80, 1.72, 0.98, 0.94),
       (-4.15, 1.83, 1.16, 1.08), (-3.40, 1.89, 1.16, 1.15), (-2.60, 1.90, 1.15, 1.18), (1.00, 1.90, 1.15, 1.18),
       (1.85, 1.93, 1.13, 1.16), (2.50, 2.06, 1.00, 0.96), (3.30, 2.36, 0.70, 0.55), (4.10, 2.55, 0.42, 0.36),
       (5.60, 2.62, 0.33, 0.30), (7.40, 2.70, 0.28, 0.26), (8.00, 2.72, 0.20, 0.18)]

FONT = {  # 3x5 stencil figures and letters
    'A': ["010", "101", "111", "101", "101"], 'C': ["011", "100", "100", "100", "011"], 'I': ["111", "010", "010", "010", "111"],
    'M': ["101", "111", "111", "101", "101"], 'N': ["101", "111", "111", "111", "101"], 'P': ["110", "101", "110", "100", "100"],
    'T': ["111", "010", "010", "010", "010"], 'W': ["101", "101", "111", "111", "101"], 'R': ["110", "101", "110", "101", "101"],
    'Y': ["101", "101", "010", "010", "010"], 'D': ["110", "101", "101", "101", "110"], 'G': ["011", "100", "101", "101", "011"],
    'E': ["111", "100", "110", "100", "111"], 'S': ["011", "100", "010", "001", "110"], 'O': ["010", "101", "101", "101", "010"],
    'U': ["101", "101", "101", "101", "111"], 'H': ["101", "101", "111", "101", "101"], 'L': ["100", "100", "100", "100", "111"],
    '0': ["111", "101", "101", "101", "111"], '1': ["010", "110", "010", "010", "111"], '2': ["110", "001", "010", "100", "111"],
    '7': ["111", "001", "010", "010", "010"], '-': ["000", "000", "111", "000", "000"], ' ': ["000"] * 5}


def centre(z):
    if z <= KEY[0][0]: return KEY[0][1:]
    for a, b in zip(KEY, KEY[1:]):
        if z <= b[0]:
            t = (z - a[0]) / (b[0] - a[0])
            return tuple(a[k] + (b[k] - a[k]) * t for k in (1, 2, 3))
    return KEY[-1][1:]


def clamp(c):
    return tuple(max(0, min(255, int(round(v)))) for v in c[:3]) + ((c[3],) if len(c) > 3 else (255,))


def paint(path, captain):
    rr = random.Random(77 if captain else 7)
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 255))
    px = img.load()

    # ---- the base: olive camouflage (three tones, big soft-edged blotches) or the Captain's gloss black
    OLIVE, DGREEN, BLACKISH = (86, 94, 58), (56, 66, 40), (36, 38, 32)
    BLACK = (24, 25, 28)
    GOLD, GOLD_D, WHITE = (214, 172, 64), (150, 112, 34), (232, 232, 226)

    def side(z, y, right):
        u = (Z1 - z) / ZL * 256 if right else (z - Z0) / ZL * 256
        return u, (YT - y) / YT * 64 + (128 if right else 192)

    def top(x, z, bottom=False):
        return (x + XH) / (2 * XH) * 96 + (96 if bottom else 0), (z - Z0) / ZL * 128

    def world(u, v):
        """The mesh point (x or None, y or None, z) a pixel of the body map stands for."""
        if v < 128:
            if u >= 192: return None
            b = u >= 96
            x = (u - (96 if b else 0) + 0.5) / 96 * 2 * XH - XH
            return (x, None, (v + 0.5) / 128 * ZL + Z0, b)
        right = v < 192
        y = YT - ((v - (128 if right else 192)) + 0.5) / 64 * YT
        z = Z1 - (u + 0.5) / 256 * ZL if right else (u + 0.5) / 256 * ZL + Z0
        return (None, y, z, right)

    # blotches in world units, so the pattern is the same size on the top and the sides
    blobs = []
    br = random.Random(5)
    for _ in range(70):
        blobs.append((br.uniform(-6, 8.4), br.uniform(-3, 5.2), br.uniform(0.5, 1.2), br.uniform(0.35, 0.8), br.random() < 0.3))
    for v in range(256):
        for u in range(256):
            w = world(u, v)
            if w is None: continue
            x, y, z, flag = w
            n = rr.randint(-4, 4)
            if captain:
                g = 1.0 if (y is None or y > 1.4) else 0.86   # the lower sides a touch darker
                # phase 11F (Ethan: "clearly the captain helicopter", seen from 60+ blocks): the whole tail boom and fin gold
                base = GOLD if z > 2.9 else BLACK
                c = (base[0] * g + n, base[1] * g + n, base[2] * g + n)
            else:
                a = x if y is None else y * 1.0
                col = OLIVE
                for bz, ba, rz, ra, dark in blobs:
                    d = ((z - bz) / rz) ** 2 + ((a - ba) / ra) ** 2
                    if d < 1.0:
                        col = BLACKISH if dark else DGREEN
                c = (col[0] + n, col[1] + n, col[2] + n)
                if y is None and flag:   # the belly: a little darker (out of the sun)
                    c = (c[0] * 0.86, c[1] * 0.86, c[2] * 0.86)
            px[u, v] = clamp(c)

    def darken(u, v, k):
        u, v = int(u), int(v)
        if 0 <= u < 256 and 0 <= v < 256:
            c = px[u, v]
            px[u, v] = clamp((c[0] * k, c[1] * k, c[2] * k))

    def fill(u0, v0, u1, v1, fn):
        for v in range(int(min(v0, v1)), int(max(v0, v1)) + 1):
            for u in range(int(min(u0, u1)), int(max(u0, u1)) + 1):
                if 0 <= u < 256 and 0 <= v < 256:
                    c = fn(u, v)
                    if c is not None: px[u, v] = clamp(c)

    # ---- panel lines: frames across the body, stringers along it; rivets along the frames
    frames = [-4.8, -4.15, -3.4, -2.62, 1.02, 1.85, 2.5, 3.3, 4.1, 5.0, 5.9, 6.7, 7.4]
    for right in (True, False):
        for z in frames:
            c, ht, hb = centre(z)
            for y10 in range(int((c - hb) * 40), int((c + ht) * 40) + 1):
                u, v = side(z, y10 / 40, right)
                darken(u, v, 0.72)
            for y10 in range(int((c - hb) * 10), int((c + ht) * 10) + 1, 1):
                u, v = side(z + 0.09, y10 / 10, right)
                darken(u, v, 0.85)
        for y in (1.15, 2.95, 2.20):
            for z10 in range(-58, 42):
                c, ht, hb = centre(z10 / 10)
                if c - hb < y < c + ht:
                    u, v = side(z10 / 10, y, right)
                    darken(u, v, 0.78)
        # the cockpit door below the glass, with its handle
        for z10 in range(-46, -29):
            u, v = side(z10 / 10, 1.12, right); darken(u, v, 0.7)
        for y10 in range(11, 20):
            for z in (-4.6, -3.0):
                u, v = side(z, y10 / 10, right); darken(u, v, 0.7)
        u, v = side(-3.25, 1.62, right)
        fill(u - 2, v, u + 2, v + 1, lambda a, b: (150, 150, 150))
        # the boom's access panels and the stencilled step on the cabin side
        for z in (4.6, 5.3):
            for y10 in range(24, 29):
                u, v = side(z, y10 / 10, right); darken(u, v, 0.7)
    for bottom in (False, True):
        for z in frames:
            for x10 in range(-14, 15):
                u, v = top(x10 / 10, z, bottom)
                darken(u, v, 0.74)
        for x in (-0.55, 0.55, -1.05, 1.05):
            for z10 in range(-48, 80):
                u, v = top(x, z10 / 10, bottom)
                darken(u, v, 0.82)
    for z in frames:
        for x10 in range(-13, 14, 2):
            u, v = top(x10 / 10, z + 0.1)
            darken(u, v, 0.88)

    # ---- exhaust soot: streaks back from the two exhausts over the hump and down the boom sides
    for v in range(256):
        for u in range(256):
            w = world(u, v)
            if w is None: continue
            x, y, z, flag = w
            if z < 2.0 or z > 6.2: continue
            if y is None:
                if flag: continue
                d = min(abs(x - 1.0), abs(x + 1.0))
                if d > 0.55: continue
                t = (1 - d / 0.55) * max(0.0, 1 - (z - 2.0) / 4.2)
            else:
                if y < 2.55 or y > 3.6: continue
                t = max(0.0, 1 - abs(y - 3.1) / 0.55) * max(0.0, 1 - (z - 2.0) / 4.2)
            t *= 0.55 + 0.25 * random.Random(u * 31 + v).random()
            c = px[u, v]
            px[u, v] = clamp((c[0] * (1 - 0.6 * t), c[1] * (1 - 0.62 * t), c[2] * (1 - 0.6 * t)))

    # ---- the Captain: gold pinstripes and the white captain's stripe along the body, following its centre line
    if captain:
        for v in range(128, 256):
            for u in range(256):
                w = world(u, v)
                _, y, z, right = w
                if z < -5.6 or z > 8.0: continue
                c, ht, hb = centre(z)
                if ht <= 0 or not (c - hb < y < c + ht): continue
                yc = c - 0.18 * min(1.0, hb / 0.7)
                half = 0.30 * min(1.0, max(0.36, ht / 0.95))
                d = abs(y - yc)
                if d <= half: col = WHITE
                elif d <= half + 0.07: col = BLACK
                elif d <= half + 0.16: col = GOLD
                else: continue
                px[u, v] = clamp((col[0] + rr.randint(-4, 4), col[1] + rr.randint(-4, 4), col[2] + rr.randint(-4, 4)))
        for right in (True, False):
            # a gold line along the roof edge
            for z10 in range(-48, 41):
                u, v = side(z10 / 10, 2.98, right)
                fill(u, v, u + 1, v, lambda a, b: GOLD)
        for x in (-0.62, 0.62):     # gold pinstripes along the roof
            for z10 in range(-30, 80):
                u, v = top(x, z10 / 10)
                fill(u, v, u, v + 1, lambda a, b: GOLD)
        # phase 11F: a big gold star on the roof and on the belly (seen from above and from below)
        import math
        def star(cx, cz, R, bottom):
            pts = []
            for k in range(10):
                a = -math.pi / 2 + k * math.pi / 5
                r = R if k % 2 == 0 else R * 0.42
                pts.append((cx + r * math.cos(a), cz + r * math.sin(a)))
            def inside(x, z):
                c = False
                for i in range(10):
                    (x1, z1), (x2, z2) = pts[i], pts[(i + 1) % 10]
                    if (z1 > z) != (z2 > z) and x < (x2 - x1) * (z - z1) / (z2 - z1) + x1: c = not c
                return c
            for v in range(0, 128):
                for u in range(96 if bottom else 0, 192 if bottom else 96):
                    w = world(u, v)
                    if w is None: continue
                    x, _, z, _ = w
                    if inside(x, z): px[u, v] = clamp((GOLD[0] + rr.randint(-4, 4), GOLD[1] + rr.randint(-4, 4), GOLD[2] + rr.randint(-4, 4)))
        star(0.0, -1.2, 1.05, False)
        star(0.0, -0.6, 1.25, True)

    # ---- markings: the roundel (on the slid-back doors and the stub wings), white tail numbers, stencils
    def roundel(cu, cv, ru, rv):
        for v in range(int(cv - rv - 1), int(cv + rv + 2)):
            for u in range(int(cu - ru - 1), int(cu + ru + 2)):
                r = (((u + 0.5 - cu) / ru) ** 2 + ((v + 0.5 - cv) / rv) ** 2) ** 0.5
                if 0 <= u < 256 and 0 <= v < 256 and r <= 1:
                    if captain:
                        px[u, v] = clamp(GOLD if r > 0.72 else WHITE if r > 0.40 else (150, 30, 34))
                    else:
                        px[u, v] = clamp((32, 46, 86) if r > 0.72 else WHITE if r > 0.40 else (158, 34, 38))

    for right in (True, False):
        u, v = side(1.72, 1.62, right)
        roundel(u, v, 0.40 / ZL * 256, 0.40 / YT * 64)
    for x in (-2.05, 2.05):
        u, v = top(x, 1.66)
        roundel(u, v, 0.38 / (2 * XH) * 96, 0.38 / ZL * 128)
        u, v = top(x, 1.66, True)
        roundel(u, v, 0.38 / (2 * XH) * 96, 0.38 / ZL * 128)

    def text(u, v, s, col, scale=1, slant=0.0):
        # slant: u pixels per v pixel down (numbers that lean with the swept fin)
        for i, ch in enumerate(s):
            g = FONT.get(ch, FONT[' '])
            for gy, row in enumerate(g):
                for gx, bit in enumerate(row):
                    if bit != '1': continue
                    for sy in range(scale):
                        for sx in range(scale):
                            dv = gy * scale + sy
                            uu, vv = int(u + (i * 4 + gx) * scale + sx + slant * dv), int(v + dv)
                            if 0 <= uu < 256 and 0 <= vv < 256: px[uu, vv] = clamp(col)

    num = "01" if captain else "07"
    tail_col = BLACK if captain else WHITE
    for right in (True, False):
        # the big number on the fin (reads left to right on both sides)
        # the fin is swept (its leading edge 0.62 back for each block up, the trailing edge 0.21): the numbers lean with it
        u, v = side(8.20 if right else 7.44, 3.95, right)
        lean = 0.40 * (256 / ZL) / (64 / YT)
        text(u, v, num, tail_col, 2, lean if right else -lean)
        # the serial along the boom, and the unit letters
        if not captain:
            u, v = side(5.85 if right else 4.25, 2.80, right)
            text(u, v, "WM-712", WHITE)
        else:   # black on the white stripe, ahead of the door where the stripe is widest
            c, ht, hb = centre(-3.4)
            u, v = side(-2.68 if right else -4.22, c - 0.18 + 2.5 / 12.8, right)
            text(u, v, "CAPTAIN", (22, 22, 24))
    # warning band round the boom at the tail rotor (red and white)
    for right in (True, False):
        for z10 in range(64, 70):
            z = z10 / 10
            c, ht, hb = centre(z)
            for y100 in range(int((c - hb) * 100), int((c + ht) * 100)):
                u, v = side(z, y100 / 100, right)
                if 0 <= int(u) < 256:
                    px[int(u), int(v)] = clamp((196, 36, 36) if (z10 // 2) % 2 == 0 else WHITE)

    # ---- patches (Helicopter mesh colours), 16 x 16 at u 192.., v 0..80
    def patch(col, row, fn):
        for y in range(16):
            for x in range(16):
                px[col * 16 + x, row * 16 + y] = clamp(fn(x / 15, y / 15))

    def j(c, n=4):
        k = rr.randint(-n, n)
        return (c[0] + k, c[1] + k, c[2] + k) + ((c[3],) if len(c) > 3 else ())

    patch(12, 0, lambda s, t: (int(132 + 90 * (1 - t) * s), int(158 + 80 * (1 - t) * s), int(170 + 70 * (1 - t) * s), int(150 + 80 * (1 - t) * s)))   # GLASS
    patch(13, 0, lambda s, t: j((26, 28, 27), 3))                                                     # DARK
    patch(14, 0, lambda s, t: j((104 - 20 * t, 108 - 20 * t, 106 - 20 * t), 5))                      # METAL
    patch(15, 0, lambda s, t: j((30 + 14 * t, 26 + 10 * t, 24 + 8 * t), 3))                          # SOOT
    patch(12, 1, lambda s, t: j((44 + 10 * s, 46 + 10 * s, 46 + 10 * s), 2))                          # BLADE
    patch(13, 1, lambda s, t: j((30, 30, 32) if captain else (66, 72, 46), 4))                         # SKID
    patch(14, 1, lambda s, t: j((60, 62, 60) if (int(s * 15) + int(t * 15)) % 4 == 0 else (46, 48, 46), 3))   # FLOOR (tread)
    patch(15, 1, lambda s, t: j((70, 74, 52) if int(t * 15) % 5 else (56, 60, 42), 4))                 # SEAT (canvas)
    def panel(s, t):
        x, y = int(s * 15), int(t * 15)
        if (x % 5 in (1, 2, 3)) and (y % 6 in (1, 2, 3)):
            return (30, 120, 70) if (x + y) % 3 == 0 else (200, 200, 190) if (x + y) % 3 == 1 else (20, 22, 22)
        return j((34, 36, 36), 2)
    patch(12, 2, panel)                                                                                 # PANEL (gauges)
    patch(13, 2, lambda s, t: j((20, 20, 20), 2))                                                      # RUBBER
    patch(14, 2, lambda s, t: (210, 210, 210))                                                          # DISC (tinted)
    patch(15, 2, lambda s, t: j((226, 190, 40), 5))                                                    # TIP (yellow)
    patch(12, 3, lambda s, t: (12, 12, 12) if (int(s * 15) + int(t * 15)) % 2 else (44, 44, 44))      # INTAKE (screen)
    patch(13, 3, lambda s, t: j((30, 31, 34) if captain else (70, 78, 48), 4))                         # POD
    patch(14, 3, lambda s, t: j((34, 34, 36), 2))                                                      # ANTENNA
    patch(15, 3, lambda s, t: j(BLACK if captain else OLIVE, 4))                                       # PAINT
    patch(12, 4, lambda s, t: j((34, 34, 36) if captain else (52, 58, 38), 3))                         # FRAME
    patch(13, 4, lambda s, t: j(GOLD if (int(s * 15) + int(t * 15)) % 5 else (250, 220, 120), 6))     # TRIM (gold)
    patch(14, 4, lambda s, t: j(WHITE, 3))                                                             # STRIPE
    patch(15, 4, lambda s, t: (255, int(70 + 120 * (1 - t) * (1 - abs(s - 0.5) * 2)), 60))             # LAMP (red)
    def window(s, t):   # tinted side window: dark blue-grey, a soft diagonal sheen
        d = abs((s - t) - 0.15)
        k = max(0.0, 1 - d / 0.18)
        return (int(40 + 70 * k), int(54 + 72 * k), int(64 + 76 * k))
    patch(12, 5, window)                                                                                # WINDOW
    img.save(path)


def icon(A):
    """The item: a side view of the olive gunship with its rotor (16 x 16)."""
    rows = [
        "................",
        ".rrrrrrrrrrrrr..",
        ".......m........",
        ".....hhhhh......",
        "...ggooooooo...t",
        "..gggoooooooootT",
        ".ggoodddooooo..t",
        ".gooodddoooo....",
        "..ooooooooo.....",
        "...k.....k......",
        "..kkkkkkkkkk....",
        "................",
        "................",
        "................",
        "................",
        "................"]
    pal = {'r': (40, 42, 42), 'm': (90, 92, 90), 'h': (70, 78, 50), 'g': (120, 170, 190), 'o': (86, 94, 58),
           'd': (30, 32, 28), 't': (70, 78, 50), 'T': (196, 36, 36), 'k': (48, 52, 40)}
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row[:16]):
            if ch in pal: p[x, y] = pal[ch] + (255,)
    img.save(os.path.join(A, "textures/item", "helicopter.png"))
    json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "warmachines:item/helicopter"}},
              open(os.path.join(A, "models/item", "helicopter.json"), "w"))
    json.dump({"model": {"type": "minecraft:model", "model": "warmachines:item/helicopter"}},
              open(os.path.join(A, "items", "helicopter.json"), "w"))


LANG = {
    "item.warmachines.helicopter": "Helicopter",
    "entity.warmachines.helicopter": "Helicopter",
    "entity.warmachines.parachute": "Parachute",
}


def generate(A):
    paint(os.path.join(A, "textures/entity", "heli.png"), False)
    paint(os.path.join(A, "textures/entity", "heli_captain.png"), True)
    icon(A)


if __name__ == "__main__":
    import sys
    generate(sys.argv[1])
