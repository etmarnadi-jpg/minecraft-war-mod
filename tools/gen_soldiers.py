#!/usr/bin/env python3
"""The soldiers' pictures (war spec 05), called from gen_assets.py:
- textures/entity/soldier/{camo,black}_{0..5}.png: 64x64 player-layout skins, six faces each
- textures/entity/soldier_kit.png and soldier_kit_black.png: 256x256, 16x16 patches for the 3D gear and guns
  (the layout must agree with client/Kit.java)
- the combat armour layers (equipment combat / combat_black): vest body, camo trousers, boots; the helmet and the arms
  are left see-through (the helmet is drawn in 3D, the arms show the uniform sleeves of the skin)
- the gear items' icons and the guns' held-item models
"""
import json, os, random
from PIL import Image

# ------------------------------------------------------------------ colours
WOOD_CAMO = [(86, 94, 58), (104, 84, 54), (52, 64, 38), (30, 30, 26)]          # base olive, brown, dark green, black
WOOD_WEIGHTS = [0.42, 0.22, 0.24, 0.12]
BLACK_SET = [(30, 31, 34), (38, 39, 43), (24, 25, 27), (46, 47, 51)]
COYOTE, RANGER = (126, 106, 74), (74, 80, 58)
TONES = [(196, 150, 112), (232, 190, 152), (120, 82, 56), (170, 120, 84), (214, 168, 128), (150, 104, 72)]
HAIR = [(46, 34, 26), (90, 66, 40), (22, 18, 16), (36, 28, 22), (120, 90, 56), (26, 22, 20)]


def clamp(c):
    return tuple(max(0, min(255, int(v))) for v in c[:3]) + (255,)


def jit(rr, c, n=6):
    d = rr.randint(-n, n)
    return clamp((c[0] + d, c[1] + d, c[2] + d))


def shade(c, k):
    return clamp((c[0] * k, c[1] * k, c[2] * k))


def camo_field(w, h, seed, black=False, blob=3):
    """A woodland camouflage field: soft blobs of the four colours (or the black tactical greys)."""
    rr = random.Random(seed)
    cols = BLACK_SET if black else WOOD_CAMO
    field = [[0] * w for _ in range(h)]
    for k, frac in [(1, 0.22), (2, 0.24), (3, 0.12)] if not black else [(1, 0.3), (2, 0.25), (3, 0.12)]:
        target = int(w * h * frac)
        done = 0
        while done < target:
            cx, cy = rr.randrange(w), rr.randrange(h)
            rx, ry = rr.randint(1, blob + 1), rr.randint(1, blob)
            for y in range(cy - ry, cy + ry + 1):
                for x in range(cx - rx, cx + rx + 1):
                    if ((x - cx) / (rx + 0.5)) ** 2 + ((y - cy) / (ry + 0.5)) ** 2 <= 1 + rr.random() * 0.4:
                        xx, yy = x % w, y % h
                        if field[yy][xx] != k:
                            field[yy][xx] = k
                            done += 1
    return [[jit(rr, cols[field[y][x]], 4) for x in range(w)] for y in range(h)]


def fill(px, x0, y0, x1, y1, fn):
    for y in range(y0, y1):
        for x in range(x0, x1):
            c = fn(x, y)
            if c is not None:
                px[x, y] = c


# ------------------------------------------------------------------ kit picture (Kit.java layout)
def kit(path, black):
    rr = random.Random(41 if black else 40)
    img = Image.new("RGBA", (256, 256), (255, 0, 255, 255))
    px = img.load()

    def patch(col, row, fn):
        for y in range(16):
            for x in range(16):
                c = fn(x, y)
                px[col * 16 + x, row * 16 + y] = c if c is not None else (0, 0, 0, 0)

    camo = camo_field(16, 16, 5, black, 2)
    camo_d = camo_field(16, 16, 6, black, 2)
    patch(0, 0, lambda x, y: camo[y][x])                                                       # CAMO
    patch(1, 0, lambda x, y: shade(camo_d[y][x], 0.78))                                        # CAMO_D
    net_c = (40, 44, 30) if not black else (20, 20, 22)
    patch(2, 0, lambda x, y: jit(rr, net_c, 5) if (x % 4 == 0 or y % 4 == 0 or (x + y) % 7 == 0) else None)   # NET (holes)
    web = (58, 58, 60) if black else COYOTE
    patch(3, 0, lambda x, y: jit(rr, shade(web, 0.82) if y % 5 == 0 else web, 4))              # WEB (stitched rows)
    pouch = (44, 45, 48) if black else RANGER
    patch(4, 0, lambda x, y: jit(rr, shade(pouch, 0.7) if x in (0, 15) or y in (0, 15) else
                                 (shade(pouch, 0.85) if y % 4 == 2 else pouch), 4))           # POUCH (seams, MOLLE rows)
    vest = (36, 37, 40) if black else (98, 98, 70)
    patch(5, 0, lambda x, y: jit(rr, shade(vest, 0.8) if y % 3 == 0 and x % 8 < 6 else vest, 4))   # VEST (MOLLE loops)
    patch(6, 0, lambda x, y: jit(rr, (58, 62, 54) if not (2 <= x <= 13 and 3 <= y <= 9) else
                                 ((30, 34, 30) if (x + y) % 3 else (90, 96, 86)), 3))           # RADIO (keypad)
    patch(7, 0, lambda x, y: jit(rr, (24, 24, 26), 3))                                         # ANT
    patch(8, 0, lambda x, y: jit(rr, (34, 34, 36) if (x - 8) ** 2 + (y - 8) ** 2 < 30 else (52, 52, 54), 3))   # KNEE
    patch(9, 0, lambda x, y: jit(rr, (36, 32, 28) if y % 6 else (60, 56, 50), 3))              # BOOT (laces)
    patch(10, 0, lambda x, y: jit(rr, (20, 20, 20) if y % 4 else (34, 34, 34), 2))             # SOLE (tread)
    beret = (26, 26, 28) if black else (46, 70, 44)
    patch(11, 0, lambda x, y: jit(rr, beret, 5))                                               # BERET
    patch(12, 0, lambda x, y: jit(rr, (214, 176, 70) if (x + y) % 5 else (250, 220, 120), 6)) # GOLD
    band = (30, 30, 32) if black else (80, 88, 56)
    patch(13, 0, lambda x, y: jit(rr, shade(band, 0.6) if (x * 3 + y * 5) % 11 == 0 else band, 4))   # BANDANA
    patch(14, 0, lambda x, y: jit(rr, shade(band, 0.85) if x % 2 else band, 4))               # BEANIE (ribs)
    packc = camo_field(16, 16, 9, black, 2)
    patch(15, 0, lambda x, y: shade(packc[y][x], 0.9) if y % 7 else shade(packc[y][x], 0.7))  # PACK
    # row 1: the same in both
    patch(0, 1, lambda x, y: jit(rr, (44, 46, 48), 4))                                         # NVG mount
    patch(1, 1, lambda x, y: jit(rr, (40, 90, 70), 6))                                         # LENS
    patch(2, 1, lambda x, y: jit(rr, (196, 154, 62) if y % 4 else (150, 112, 40), 6))          # BRASS
    patch(3, 1, lambda x, y: jit(rr, (40, 41, 44) if (x + y * 3) % 9 else (58, 60, 64), 3))     # GUNMETAL
    def wood(x, y):
        g = (x * 2 + (y // 3) * 5 + rr.randint(0, 1)) % 7
        base = (122, 62, 30) if g else (92, 44, 20)
        return jit(rr, base, 5)
    patch(4, 1, wood)                                                                         # WOOD (AK furniture)
    patch(5, 1, lambda x, y: jit(rr, (54, 56, 52), 4))                                         # PARK (parkerised)
    patch(6, 1, lambda x, y: jit(rr, (112, 116, 122) if y % 5 else (84, 88, 94), 5))            # STEEL
    patch(7, 1, lambda x, y: jit(rr, (128, 58, 22) if x % 5 else (100, 44, 16), 5))             # MAG (bakelite)
    def ammobox(x, y):
        if 3 <= y <= 5 and 2 <= x <= 13 and (x * 7 + y) % 3 == 0:
            return jit(rr, (214, 196, 90), 4)                                                  # yellow stencil
        return jit(rr, (78, 84, 52) if x not in (0, 15) else (58, 62, 40), 4)
    patch(8, 1, ammobox)
    patch(9, 1, lambda x, y: jit(rr, (40, 40, 40) if x % 4 == 0 else ((210, 166, 70) if y % 8 < 6 else (160, 120, 50)), 5))   # BELT
    patch(10, 1, lambda x, y: jit(rr, (26, 26, 28) if (x + y) % 3 else (40, 40, 42), 3))       # GRIP (stippled)
    patch(11, 1, lambda x, y: jit(rr, (86, 58, 34), 5))                                        # LEATHER
    def flag(x, y):
        if not black:
            if x < 7 and y < 7:
                return jit(rr, (70, 74, 52), 3) if (x + y) % 2 else jit(rr, (150, 140, 110), 3)
            return jit(rr, (80, 82, 60) if (y // 2) % 2 else (150, 140, 110), 3)                # subdued flag
        if x < 7 and y < 7:
            return jit(rr, (40, 40, 42), 2) if (x + y) % 2 else jit(rr, (110, 110, 112), 2)
        return jit(rr, (44, 44, 46) if (y // 2) % 2 else (110, 110, 112), 2)
    patch(12, 1, flag)
    tape = (52, 54, 40) if black is False else (34, 34, 36)
    patch(13, 1, lambda x, y: jit(rr, (24, 24, 24) if 5 <= y <= 10 and x % 3 != 2 and 1 <= x <= 14 else tape, 3))  # TAPE (letters)
    patch(14, 1, lambda x, y: (255, 230, 150, 255))                                             # FLASH
    patch(15, 1, lambda x, y: jit(rr, TONES[0], 4))                                             # SKIN
    # row 2 (war phase 7): aircrew headset, the parachute's canopy cloth (white and olive), its cords, the jump harness,
    # the parachute pack, the boom mic's foam, the jump suit
    patch(0, 2, lambda x, y: jit(rr, (50, 54, 46) if y % 6 else (66, 70, 60), 3))                 # HEADSET
    patch(1, 2, lambda x, y: jit(rr, (226, 228, 220) if (x % 5 and y % 5) else (204, 206, 198), 3))   # CANOPY_W (ripstop)
    patch(2, 2, lambda x, y: jit(rr, (96, 104, 62) if (x % 5 and y % 5) else (82, 90, 52), 3))    # CANOPY_O (ripstop)
    patch(3, 2, lambda x, y: jit(rr, (192, 188, 172), 4))                                         # CORD
    patch(4, 2, lambda x, y: jit(rr, shade((74, 80, 50), 0.8) if y % 4 == 0 or x in (0, 15) else (74, 80, 50), 3))   # HARNESS (stitched webbing)
    patch(5, 2, lambda x, y: jit(rr, (64, 70, 44) if x in (0, 15) or y in (0, 7, 15) else (86, 92, 58), 4))   # CHUTE_PACK (flaps)
    patch(6, 2, lambda x, y: jit(rr, (22, 22, 24), 3))                                            # MIC (foam)
    patch(7, 2, lambda x, y: jit(rr, (84, 90, 60) if (x * 3 + y) % 9 else (72, 78, 50), 4))       # JUMP suit
    img.save(path)


# ------------------------------------------------------------------ skins
# 64x64 player layout. Faces of a cuboid at (u, v), size w x h x d: top (u+d, v), bottom (u+d+w, v), right (u, v+d),
# front (u+d, v+d), left (u+d+w, v+d), back (u+2d+w, v+d).
def faces(u, v, w, h, d):
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


def box_all(px, u, v, w, h, d, fn):
    """fn(face, x, y, (fw, fh)) for every pixel of every face."""
    for name, (fu, fv, fw, fh) in faces(u, v, w, h, d).items():
        for y in range(fh):
            for x in range(fw):
                c = fn(name, x, y, fw, fh)
                if c is not None:
                    px[fu + x, fv + y] = c


def skin(path, black, face, para=False):
    rr = random.Random((1000 if black else 0) + face * 17 + (500 if para else 0))
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()
    cam = camo_field(64, 64, 300 + face + (50 if black else 0), black, 3)
    if para:   # the paratrooper's one-piece olive jump suit: plain cloth with a faint weave, no camouflage
        cam = [[jit(rr, (84, 90, 60) if (x * 3 + y) % 9 else (74, 80, 52), 3) for x in range(64)] for y in range(64)]
    # which face: open faces with features, a balaclava, face paint, glasses
    if black:
        style = ["balaclava", "glasses", "balaclava", "goggles", "balaclava", "stubble"][face]
    else:
        style = ["stubble", "scar", "beard", "balaclava", "paint", "glasses"][face]
    tone = TONES[(face * 2 + (1 if black else 0)) % len(TONES)]
    hair = HAIR[face % len(HAIR)]
    bala = (26, 27, 29) if black else (44, 50, 36)

    def sk(n=5):
        return jit(rr, tone, n)

    # ---- head (0,0) 8x8x8
    def head(name, x, y, fw, fh):
        if style == "balaclava":
            if name == "front" and y == 4 and 1 <= x <= 6:
                if x in (2, 5):
                    return (240, 240, 236, 255) if rr.random() < 0.5 else (226, 226, 222, 255)
                if x in (1, 6):
                    return sk(3)
                return shade(tone, 0.85)
            if name == "front" and y == 3 and 1 <= x <= 6:
                return sk(3) if x not in (3, 4) else jit(rr, bala, 3)
            return jit(rr, shade(bala, 0.9) if (x + y) % 4 == 0 else bala, 3)
        if name == "top":
            return jit(rr, hair, 6)
        if name == "back":
            return jit(rr, hair, 6) if y < 6 else (sk() if y == 7 else jit(rr, shade(hair, 0.85), 6))
        if name in ("right", "left"):
            if y < 3 or (y < 6 and ((name == "right" and x < 4) or (name == "left" and x > 3))):
                return jit(rr, hair, 6)
            if y in (3, 4) and x in (3, 4):
                return shade(tone, 0.82)                                     # ear
            if style in ("beard", "stubble") and y >= 5 and ((name == "right" and x >= 5) or (name == "left" and x <= 2)):
                return jit(rr, shade(hair, 1.2) if style == "beard" else shade(tone, 0.72), 5)
            return sk()
        if name == "bottom":
            return sk() if style != "beard" else jit(rr, hair, 5)
        # front
        if y < 2:
            return jit(rr, hair, 6) if y == 0 or x in (0, 7) else sk()
        if y == 2:
            return sk()
        if y == 3:
            return jit(rr, shade(hair, 0.9), 4) if x in (1, 2, 5, 6) else sk()   # brows
        if y == 4:
            if style in ("glasses", "goggles"):
                if style == "goggles":
                    return jit(rr, (30, 34, 30), 3) if x in (0, 7) else jit(rr, (40, 60, 52) if x in (1, 2, 5, 6) else (36, 38, 34), 4)
                return jit(rr, (18, 18, 20), 2) if x in (1, 2, 5, 6) else (jit(rr, (40, 40, 40), 2) if x in (3, 4) else sk())
            if x in (1, 6):
                return (236, 236, 232, 255)
            if x in (2, 5):
                return (60, 46, 34, 255) if face % 2 else (52, 74, 96, 255)
            return sk()
        if y == 5:
            if x in (3, 4):
                return shade(tone, 0.86)                                       # nose shadow
            if style == "scar" and x == 6:
                return clamp((tone[0] * 0.8 + 40, tone[1] * 0.7, tone[2] * 0.7))
            return sk()
        if y == 6:
            if 2 <= x <= 5:
                return clamp((tone[0] * 0.66 + 20, tone[1] * 0.5, tone[2] * 0.5))   # mouth
            if style == "beard":
                return jit(rr, shade(hair, 1.2), 5)
            if style == "scar" and x == 6:
                return clamp((tone[0] * 0.8 + 40, tone[1] * 0.7, tone[2] * 0.7))
            return sk()
        # chin row
        if style == "beard":
            return jit(rr, shade(hair, 1.2), 5)
        if style == "stubble":
            return jit(rr, shade(tone, 0.72), 6)
        return sk()

    box_all(px, 0, 0, 8, 8, 8, head)
    # face paint: dark green and black stripes over the open face
    if style == "paint":
        for (x, y, c) in [(8, 13, 0), (9, 13, 0), (10, 13, 1), (13, 13, 1), (14, 13, 0), (15, 13, 0), (8, 14, 1), (9, 14, 1),
                          (14, 14, 1), (15, 14, 1), (10, 10, 0), (11, 10, 0), (12, 10, 0), (13, 10, 0), (10, 15, 0), (13, 15, 0)]:
            px[x, y] = jit(rr, [(48, 60, 34), (22, 24, 20)][c], 3)

    # ---- body (16,16) 8x12x4: the uniform shirt (camo or black), collar, tucked in at the belt
    def shirt(name, x, y, fw, fh, u0=16, v0=16):
        base = cam[(v0 + y + (3 if name == "back" else 0)) % 64][(u0 + x * 2 + (7 if name in ("left", "right") else 0)) % 64]
        if name == "front" and y == 0 and x in (3, 4):
            return sk(3)                                                         # the open collar
        if name == "front" and y <= 1 and x in (2, 5):
            return shade(base, 0.75)                                             # collar edges
        if name == "front" and x in (3, 4) and 1 <= y <= 9:
            return shade(base, 0.85) if y % 3 else jit(rr, (30, 30, 28), 2)     # button placket
        if y >= 10 and name != "top":
            return jit(rr, (36, 34, 30) if not black else (20, 20, 22), 3)    # belt line
        return base
    box_all(px, 16, 16, 8, 12, 4, shirt)

    # ---- arms (40,16) right and (32,48) left: sleeves, rank stripes and a flag patch on the outer side, gloves
    glove = (40, 40, 42) if black else (92, 80, 60)
    def arm_fn(right):
        def fn(name, x, y, fw, fh):
            if name == "bottom" or (name != "top" and y >= 9):
                return jit(rr, glove, 4) if not (name == "front" and y == 9) else jit(rr, shade(glove, 0.8), 3)
            base = cam[(y * 2 + (5 if right else 21)) % 64][(x * 3 + (11 if right else 33)) % 64]
            if name != "top" and y == 7:
                return shade(base, 0.7)                                          # rolled cuff
            outer = "right" if right else "left"
            if name == outer and 2 <= y <= 4 and 0 <= x <= 3:
                if right:                                                        # rank chevrons
                    return jit(rr, (24, 24, 22) if (y == 2 and x in (0, 3)) or (y == 3 and x in (1, 2)) or (y == 4 and x in (0, 3)) else
                               ((150, 140, 100) if not black else (90, 90, 92)), 3)
                return jit(rr, [(80, 82, 60), (150, 140, 110)][(y + x) % 2] if not black else [(44, 44, 46), (110, 110, 112)][(y + x) % 2], 3)   # flag
            return base
        return fn
    box_all(px, 40, 16, 4, 12, 4, arm_fn(True))
    box_all(px, 32, 48, 4, 12, 4, arm_fn(False))

    # ---- legs (0,16) right and (16,48) left: camo trousers with cargo pockets, boots
    boot = (30, 28, 26) if not black else (20, 20, 22)
    def leg_fn(right):
        def fn(name, x, y, fw, fh):
            if name == "bottom":
                return jit(rr, (18, 18, 18), 2)
            if name != "top" and y >= 9:
                return jit(rr, boot if y != 9 else shade(boot, 1.4), 3)
            base = cam[(y * 2 + (40 if right else 9)) % 64][(x * 3 + (2 if right else 50)) % 64]
            outer = "right" if right else "left"
            if name == outer and 2 <= y <= 5:
                return shade(base, 0.82) if y > 2 else shade(base, 0.6)          # cargo pocket and flap
            if name == "front" and y in (5, 6):
                return shade(base, 0.9)                                          # knee
            return base
        return fn
    box_all(px, 0, 16, 4, 12, 4, leg_fn(True))
    box_all(px, 16, 48, 4, 12, 4, leg_fn(False))

    # ---- outer layer: the jacket's pockets and collar, the sleeves' rolled cuffs, the trousers' pocket flaps (volume)
    def jacket(name, x, y, fw, fh):
        if name == "front" and y in (2, 3) and x in (0, 1, 6, 7):
            return shade(cam[(y + 20) % 64][(x + 30) % 64], 0.9)                # chest pocket flaps
        if name in ("front", "left", "right", "back") and y == 0 and name != "front":
            return shade(cam[2][(x + 4) % 64], 0.85)                             # collar
        return None
    box_all(px, 16, 32, 8, 12, 4, jacket)
    def sleeve_fn(right):
        def fn(name, x, y, fw, fh):
            if name not in ("top", "bottom") and y in (6, 7):
                return shade(cam[(y * 5 + 3) % 64][(x * 3 + (17 if right else 29)) % 64], 0.82)   # the rolled cuff
            return None
        return fn
    box_all(px, 40, 32, 4, 12, 4, sleeve_fn(True))
    box_all(px, 48, 48, 4, 12, 4, sleeve_fn(False))
    def pants_fn(right):
        def fn(name, x, y, fw, fh):
            outer = "right" if right else "left"
            if name == outer and y in (2, 3):
                return shade(cam[(y + 44) % 64][(x + 12) % 64], 0.6)
            return None
        return fn
    box_all(px, 0, 32, 4, 12, 4, pants_fn(True))
    box_all(px, 0, 48, 4, 12, 4, pants_fn(False))
    # hat layer: nothing (the helmet, beret or bandana is 3D)
    img.save(path)


# ------------------------------------------------------------------ armour layers (64x32 armour layout)
def armour(A, black):
    name = "combat_black" if black else "combat"
    rr = random.Random(77 if black else 76)
    vest = (36, 37, 40) if black else (98, 98, 70)
    web = (58, 58, 60) if black else COYOTE
    # humanoid: body = the plate carrier, legs = boots, head and arms see-through
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    px = img.load()
    def carrier(face, x, y, fw, fh):
        if face in ("top", "bottom"):
            return jit(rr, shade(vest, 0.85), 3) if face == "top" else None
        if y < 1 or y >= 11:
            return None                                                          # shoulders open, ends at the belt
        if face in ("right", "left"):
            return jit(rr, web, 3) if 4 <= y <= 9 else None                      # cummerbund on the sides
        if face == "front" and y in (1, 2) and x in (2, 3, 4, 5):
            return None                                                          # the neck cut-out
        c = shade(vest, 0.8) if y % 3 == 0 and x % 4 < 3 else vest              # MOLLE rows
        if y == 1 or y == 10 or x in (0, fw - 1):
            c = shade(vest, 0.7)                                                 # binding
        return jit(rr, c, 4)
    box_all(px, 16, 16, 8, 12, 4, carrier)
    boot = (30, 28, 26) if not black else (20, 20, 22)
    def boots(face, x, y, fw, fh):
        if face == "top":
            return None
        if face == "bottom":
            return jit(rr, (16, 16, 16), 2)
        if y < 8:
            return None
        if y == 8:
            return jit(rr, shade(boot, 1.5), 3)                                  # the boot's top edge
        if face == "front" and y in (9, 10) and x in (1, 2):
            return jit(rr, (110, 106, 96) if not black else (70, 70, 72), 3)    # laces
        return jit(rr, boot if y < 11 else (14, 14, 14), 3)
    box_all(px, 0, 16, 4, 12, 4, boots)
    os.makedirs(os.path.join(A, "textures/entity/equipment/humanoid"), exist_ok=True)
    img.save(os.path.join(A, "textures/entity/equipment/humanoid", name + ".png"))
    # humanoid_leggings: camo (or black) cargo trousers with knee pads and the belt
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    px = img.load()
    cam = camo_field(64, 32, 88 + (5 if black else 0), black, 3)
    def trousers(face, x, y, fw, fh):
        if face == "top":
            return None
        if face == "bottom":
            return None
        if y >= 9:
            return None                                                          # tucked into the boots
        c = cam[(y + 16) % 32][(x * 2 + {"right": 0, "front": 9, "left": 21, "back": 33}[face]) % 64]
        if face == "front" and 5 <= y <= 6:
            return jit(rr, (32, 32, 34), 2)                                       # knee pad
        if face in ("right", "left") and 2 <= y <= 4:
            return shade(c, 0.78 if y > 2 else 0.6)                              # cargo pocket
        return c
    box_all(px, 0, 16, 4, 12, 4, trousers)
    def waist(face, x, y, fw, fh):
        if face in ("top", "bottom"):
            return None
        if y < 9:
            return None
        if y == 9:
            return jit(rr, (30, 30, 30) if not black else (14, 14, 14), 2)        # belt
        return cam[(y + 3) % 32][(x * 3) % 64]
    box_all(px, 16, 16, 8, 12, 4, waist)
    os.makedirs(os.path.join(A, "textures/entity/equipment/humanoid_leggings"), exist_ok=True)
    img.save(os.path.join(A, "textures/entity/equipment/humanoid_leggings", name + ".png"))
    os.makedirs(os.path.join(A, "equipment"), exist_ok=True)
    json.dump({"layers": {"humanoid": [{"texture": "warmachines:" + name}], "humanoid_leggings": [{"texture": "warmachines:" + name}]}},
              open(os.path.join(A, "equipment", name + ".json"), "w"), indent=1)


# ------------------------------------------------------------------ icons for the gear (16x16)
ICONS = {
    "combat_helmet": [
        "................",
        "................",
        "................",
        ".....aabba......",
        "...aabbaaaba....",
        "..abaaaccaaab...",
        "..aaabaaaaaba...",
        ".baaaaabaaaaab..",
        ".aaabaaaaabaaa..",
        ".ddddddddddddd..",
        ".d...........d..",
        ".d...........d..",
        "..d.........d...",
        "...dd.....dd....",
        "................",
        "................"],
    "tactical_vest": [
        "................",
        "...ww......ww...",
        "...wv......vw...",
        "..wvv......vvw..",
        "..vvvvvvvvvvvv..",
        "..vvrrvvvvvvvv..",
        "..vvrrvvvvvvvv..",
        "..vvvvvvvvvvvv..",
        "..pp.pp.pp.ppv..",
        "..pp.pp.pp.ppv..",
        "..pppppppppppv..",
        "..vvvvvvvvvvvv..",
        "..wwwwwwwwwwww..",
        "................",
        "................",
        "................"],
    "combat_pants": [
        "................",
        "...dddddddddd...",
        "...aabaaabaab...",
        "...abaa..aaba...",
        "...baa....aab...",
        "..cabb....bbac..",
        "..caab....baac..",
        "...kkk....kkk...",
        "...kkk....kkk...",
        "...aba....aba...",
        "...aab....baa...",
        "...baa....aab...",
        "...aab....baa...",
        "................",
        "................",
        "................"],
    "combat_boots": [
        "................",
        "................",
        "................",
        "................",
        "...BBB....BBB...",
        "...BlB....BlB...",
        "...BBB....BBB...",
        "...BlB....BlB...",
        "...BBB....BBB...",
        "...BBBB...BBBB..",
        "..BBBBBB.BBBBBB.",
        "..SSSSSS.SSSSSS.",
        "................",
        "................",
        "................",
        "................"],
}


def icons(A, black):
    pal_camo = {"a": (86, 94, 58), "b": (52, 64, 38), "c": (104, 84, 54), "d": (40, 40, 34), "w": COYOTE, "v": (98, 98, 70),
                "r": (58, 62, 54), "p": RANGER, "k": (32, 32, 34), "B": (30, 28, 26), "l": (110, 106, 96), "S": (14, 14, 14)}
    pal_black = {"a": (38, 39, 43), "b": (26, 27, 29), "c": (50, 51, 55), "d": (18, 18, 20), "w": (58, 58, 60), "v": (36, 37, 40),
                 "r": (58, 62, 54), "p": (44, 45, 48), "k": (20, 20, 22), "B": (20, 20, 22), "l": (70, 70, 72), "S": (10, 10, 10)}
    pal = pal_black if black else pal_camo
    for base, rows in ICONS.items():
        name = ("black_" if black else "") + base
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        px = img.load()
        for y, row in enumerate(rows):
            for x, ch in enumerate(row[:16]):
                if ch in pal:
                    c = pal[ch]
                    if ch in "ab" and not black:
                        c = shade(c, 1.0 + ((x * 7 + y * 3) % 5 - 2) * 0.04)
                    px[x, y] = clamp(c)
        img.save(os.path.join(A, "textures/item", name + ".png"))
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "warmachines:item/" + name}},
                  open(os.path.join(A, "models/item", name + ".json"), "w"))
        json.dump({"model": {"type": "minecraft:model", "model": "warmachines:item/" + name}},
                  open(os.path.join(A, "items", name + ".json"), "w"))


# ------------------------------------------------------------------ the guns as 3D items
# held model: display transforms only (the special renderer draws the mesh). The renderer's space is the item cube
# (0..1); it undoes the centring, so an identity display puts the gun's grip at the hand's anchor.
def gun_items(A):
    for name, kind in [("ak", "ak"), ("machine_gun", "mg"), ("pistol", "pistol")]:
        t3 = {"ak": [0, -1.0, -3.0], "mg": [0, -0.5, -4.0], "pistol": [0, -1.0, -2.0]}[kind]
        held = {
            "textures": {"particle": "warmachines:item/" + name},
            "display": {
                "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": t3, "scale": [1, 1, 1]},
                "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": t3, "scale": [1, 1, 1]},
                "firstperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "firstperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "ground": {"rotation": [0, 90, 0], "translation": [0, 1, 0], "scale": [0.5, 0.5, 0.5]},
                "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.6, 0.6, 0.6]},
                "head": {"rotation": [0, 0, 0], "translation": [0, 6, 0], "scale": [0.6, 0.6, 0.6]},
            },
        }
        json.dump(held, open(os.path.join(A, "models/item", name + "_held.json"), "w"), indent=1)
        def special(view):
            return {"type": "minecraft:special", "base": "warmachines:item/" + name + "_held",
                    "model": {"type": "warmachines:gun", "kind": kind, "view": view}}
        item = {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
                          "cases": [{"when": ["gui"], "model": {"type": "minecraft:model", "model": "warmachines:item/" + name}},
                                    {"when": ["firstperson_righthand", "firstperson_lefthand"], "model": special("first")}],
                          "fallback": special("third")}}
        json.dump(item, open(os.path.join(A, "items", name + ".json"), "w"), indent=1)


LANG = {
    "item.warmachines.combat_helmet": "Combat Helmet", "item.warmachines.tactical_vest": "Tactical Vest",
    "item.warmachines.combat_pants": "Combat Pants", "item.warmachines.combat_boots": "Combat Boots",
    "item.warmachines.black_combat_helmet": "Black Combat Helmet", "item.warmachines.black_tactical_vest": "Black Tactical Vest",
    "item.warmachines.black_combat_pants": "Black Combat Pants", "item.warmachines.black_combat_boots": "Black Combat Boots",
    "entity.warmachines.soldier": "Soldier",
}


def generate(A):
    os.makedirs(os.path.join(A, "textures/entity/soldier"), exist_ok=True)
    kit(os.path.join(A, "textures/entity", "soldier_kit.png"), False)
    kit(os.path.join(A, "textures/entity", "soldier_kit_black.png"), True)
    for black in (False, True):
        for face in range(6):
            skin(os.path.join(A, "textures/entity/soldier", ("black" if black else "camo") + "_" + str(face) + ".png"), black, face)
        armour(A, black)
        icons(A, black)
    for face in range(6):   # war phase 7: the paratroopers in their jump suits
        skin(os.path.join(A, "textures/entity/soldier", "para_" + str(face) + ".png"), False, face, True)
    gun_items(A)
