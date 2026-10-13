#!/usr/bin/env python3
"""The city's pictures (war spec 06), called from gen_assets.py:
- textures/entity/defender/sword_{0..3}.png, knight_{0..3}.png: 64x64 player-layout skins, four faces each
  (swordsman: chainmail under a quartered blue and white tabard, leather boots; knight: polished plate with gold trim)
- textures/entity/city_kit.png: 256x256, 16x16 patches for the 3D helmets, plume, swords, shield, cannon and catapult
  (the layout must agree with client/CityKit.java), and the kite shield's face (64 x 96 at 192, 32)
- the cannon and catapult item icons
"""
import json, os, random
from PIL import Image
from gen_soldiers import jit, shade, clamp, box_all, TONES, HAIR

STEEL, STEEL_D = (176, 182, 190), (112, 118, 126)
MAIL = (128, 132, 138)
BLUE, BLUE_D, WHITE = (36, 70, 150), (24, 46, 104), (232, 232, 222)
GOLD = (214, 172, 58)
LEATHER, LEATHER_D = (110, 72, 40), (70, 44, 24)


def mail(rr, x, y, k=1.0):
    """Riveted rings: a bright ring edge, a dark hole, staggered rows."""
    xx = (x + (y // 2) % 2) % 2
    base = shade(MAIL, k)
    if y % 2 == 0:
        return jit(rr, shade(base, 1.18) if xx == 0 else shade(base, 0.92), 6)
    return jit(rr, shade(base, 0.62) if xx == 1 else base, 6)


def plate(rr, x, y, w, h, k=1.0):
    """Polished steel: a highlight band, darker toward the edges."""
    t = abs((x + 0.5) / w - 0.38)
    f = 1.15 - t * 0.6
    return jit(rr, shade(STEEL, f * k), 4)


# ------------------------------------------------------------------ kit picture (CityKit.java layout)
def kit(path):
    rr = random.Random(66)
    img = Image.new("RGBA", (256, 256), (255, 0, 255, 255))
    px = img.load()

    def patch(col, row, fn):
        for y in range(16):
            for x in range(16):
                c = fn(x, y)
                px[col * 16 + x, row * 16 + y] = c if c is not None else (0, 0, 0, 0)

    patch(0, 0, lambda x, y: jit(rr, shade(STEEL, 1.12 - abs(x - 6) * 0.03 - (0.12 if y % 8 == 7 else 0)), 3))   # STEEL (polished, lames)
    patch(1, 0, lambda x, y: jit(rr, STEEL_D if (x + y) % 9 else shade(STEEL_D, 0.8), 4))                    # STEEL_D
    patch(2, 0, lambda x, y: mail(rr, x, y))                                                                # MAIL
    patch(3, 0, lambda x, y: jit(rr, BLUE if y % 6 else BLUE_D, 4))                                          # BLUE cloth (weave)
    patch(4, 0, lambda x, y: jit(rr, WHITE if y % 6 else shade(WHITE, 0.88), 4))                            # WHITE cloth
    patch(5, 0, lambda x, y: jit(rr, GOLD if (x * 3 + y) % 7 else (250, 220, 120), 6))                     # GOLD
    patch(6, 0, lambda x, y: jit(rr, LEATHER if (x + y * 2) % 11 else shade(LEATHER, 0.8), 5))             # LEATHER
    patch(7, 0, lambda x, y: jit(rr, LEATHER_D, 4))                                                         # LEATHER_D
    patch(8, 0, lambda x, y: jit(rr, (178, 28, 30) if x % 3 else (140, 18, 22), 6))                        # PLUME_R (barbs)
    patch(9, 0, lambda x, y: jit(rr, (236, 234, 226) if x % 3 else (200, 198, 190), 5))                     # PLUME_W
    patch(10, 0, lambda x, y: jit(rr, (12, 12, 14), 2))                                                     # SLIT (the dark inside)
    patch(11, 0, lambda x, y: jit(rr, (92, 226, 214) if (x + y) % 5 else (180, 250, 244), 8))               # DIAMOND
    patch(12, 0, lambda x, y: jit(rr, (56, 34, 20) if (x + y * 2) % 4 < 2 else (88, 58, 32), 4))           # GRIP (wrapped)
    patch(13, 0, lambda x, y: jit(rr, (206, 210, 216) if 6 <= x <= 9 else ((150, 154, 160) if x in (5, 10) else (226, 228, 232)), 3))   # BLADE (fuller)
    patch(14, 0, lambda x, y: jit(rr, (190, 140, 60), 6))                                                   # BRASS
    patch(15, 0, lambda x, y: jit(rr, (150, 26, 30), 5))                                                    # RED cloth
    # row 1: wood, rope, iron, stone
    def wood(k):
        def fn(x, y):
            g = (x * 2 + (y // 4) * 5 + rr.randint(0, 1)) % 9
            base = shade((128, 92, 54), k) if g else shade((96, 66, 36), k)
            return jit(rr, base, 5)
        return fn
    patch(0, 1, wood(1.0))                                                                                  # WOOD
    patch(1, 1, wood(0.7))                                                                                  # WOOD_D
    patch(2, 1, lambda x, y: jit(rr, (150, 112, 70) if int(((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5) % 3 else (116, 82, 48), 5))   # WOOD_END (rings)
    patch(3, 1, lambda x, y: jit(rr, (178, 150, 100) if (x + y) % 4 < 2 else (140, 112, 70), 6))          # ROPE (twist)
    patch(4, 1, lambda x, y: jit(rr, (44, 44, 48) if (x * 5 + y * 3) % 13 else (60, 60, 64), 4))           # IRON (cast)
    patch(5, 1, lambda x, y: jit(rr, (66, 66, 70) if y % 4 else (34, 34, 36), 4))                          # IRON_RIM (bands)
    patch(6, 1, lambda x, y: jit(rr, (8, 8, 8), 1))                                                         # BORE
    patch(7, 1, lambda x, y: jit(rr, (126, 124, 118) if (x * 7 + y * 3) % 11 else (92, 90, 86), 10))       # STONE
    def hot(x, y):
        if (x * 5 + y * 11) % 17 < 3 or (x + y) % 13 == 0:
            return jit(rr, (255, 150, 40), 20)
        return jit(rr, (70, 60, 56), 8)
    patch(8, 1, hot)                                                                                        # STONE_HOT (embers)
    patch(9, 1, lambda x, y: jit(rr, (24, 22, 22), 4))                                                      # SOOT
    patch(10, 1, lambda x, y: jit(rr, (220, 200, 140) if y % 3 else (160, 140, 100), 6))                   # FUSE (cord)
    patch(11, 1, lambda x, y: jit(rr, (54, 54, 58) if x % 5 else (38, 38, 40), 3))                         # TYRE (iron)
    patch(12, 1, wood(0.85))                                                                                # PLANK

    # the kite shield's face: blue field, a white cross, gold rim and a gold boss (64 x 96 at 192, 32)
    for y in range(96):
        for x in range(64):
            u, v = (x + 0.5) / 64, (y + 0.5) / 96
            rim = u < 0.06 or u > 0.94 or v < 0.04
            cross = abs(u - 0.5) < 0.085 or abs(v - 0.38) < 0.06
            if rim:
                c = jit(rr, GOLD, 6)
            elif cross:
                c = jit(rr, WHITE, 5)
            else:
                c = jit(rr, BLUE if (y // 3 + x // 9) % 7 else BLUE_D, 4)
            if (u - 0.5) ** 2 + ((v - 0.38) * 1.5) ** 2 < 0.007:
                c = jit(rr, GOLD if (u - 0.5) ** 2 + ((v - 0.38) * 1.5) ** 2 > 0.003 else (250, 220, 120), 6)   # the boss
            px[192 + x, 32 + y] = c
    # its back: planks with leather straps (32 x 48 at 192, 128)
    for y in range(48):
        for x in range(32):
            px[192 + x, 128 + y] = jit(rr, LEATHER_D if 18 <= y <= 22 or 30 <= y <= 33 else ((112, 80, 46) if x % 8 else (82, 58, 30)), 5)
    img.save(path)


# ------------------------------------------------------------------ skins
def skin(path, knight, face):
    rr = random.Random((500 if knight else 400) + face * 13)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()
    tone = TONES[(face * 3 + (1 if knight else 0)) % len(TONES)]
    hair = HAIR[(face + 2) % len(HAIR)]
    beard = face in (1, 3)

    def sk(n=5):
        return jit(rr, tone, n)

    # ---- head 8x8x8: a face (under the helmet: the swordsman's is open, the knight's shows through the visor)
    def head(name, x, y, fw, fh):
        if name == "top":
            return jit(rr, hair, 6)
        if name == "back":
            return jit(rr, hair, 6) if y < 6 else sk()
        if name in ("right", "left"):
            if y < 3 or (y < 5 and ((name == "right" and x < 3) or (name == "left" and x > 4))):
                return jit(rr, hair, 6)
            if y in (3, 4) and x in (3, 4):
                return shade(tone, 0.82)
            if beard and y >= 5:
                return jit(rr, shade(hair, 1.1), 5)
            return sk()
        if name == "bottom":
            return jit(rr, hair, 5) if beard else sk()
        if y < 2:
            return jit(rr, hair, 6) if y == 0 else sk()
        if y == 3:
            return jit(rr, shade(hair, 0.9), 4) if x in (1, 2, 5, 6) else sk()
        if y == 4:
            if x in (1, 6):
                return (236, 236, 232, 255)
            if x in (2, 5):
                return [(60, 46, 34, 255), (52, 74, 96, 255), (70, 90, 50, 255), (40, 30, 22, 255)][face]
            return sk()
        if y == 5:
            return shade(tone, 0.86) if x in (3, 4) else sk()
        if y == 6:
            if 2 <= x <= 5:
                return clamp((tone[0] * 0.66 + 20, tone[1] * 0.5, tone[2] * 0.5))
            return jit(rr, shade(hair, 1.1), 5) if beard else sk()
        return jit(rr, shade(hair, 1.1), 5) if beard else sk()
    box_all(px, 0, 0, 8, 8, 8, head)

    if not knight:
        # ---- body: the tabard (quartered blue and white, a gold cross on the chest) over mail; a leather belt
        def body(name, x, y, fw, fh):
            if name in ("top", "bottom"):
                return mail(rr, x, y)
            if name in ("left", "right"):
                return mail(rr, x, y) if y < 10 else jit(rr, LEATHER_D, 3)
            if y == 0:
                return mail(rr, x, y)                                   # the mail shows at the neck
            if y in (8, 9):
                if name == "front" and x in (3, 4):
                    return jit(rr, GOLD, 4)                             # the buckle
                return jit(rr, LEATHER, 4)
            left = x < 4
            top = y < 5
            c = BLUE if left == top else WHITE
            if name == "front" and ((x in (3, 4) and 1 <= y <= 6) or (y == 3 and 1 <= x <= 6)):
                c = GOLD                                                # the cross
            if x in (0, fw - 1):
                c = shade(c, 0.85)                                      # the tabard's edge
            return jit(rr, c, 4)
        box_all(px, 16, 16, 8, 12, 4, body)
        # ---- arms: mail sleeves, leather gloves
        def arm(name, x, y, fw, fh):
            if name == "bottom" or (name != "top" and y >= 9):
                return jit(rr, LEATHER if y != 9 else LEATHER_D, 4)
            return mail(rr, x, y, 0.96)
        box_all(px, 40, 16, 4, 12, 4, arm)
        box_all(px, 32, 48, 4, 12, 4, arm)
        # ---- legs: the tabard's skirt over the thighs, mail below, leather boots
        def leg(right):
            def fn(name, x, y, fw, fh):
                if name == "bottom":
                    return jit(rr, (40, 26, 16), 3)
                if name != "top" and y >= 8:
                    return jit(rr, LEATHER if y != 8 else LEATHER_D, 4) if y < 11 else jit(rr, LEATHER_D, 3)
                if name in ("front", "back") and y < 4:
                    c = WHITE if (right == (name == "front")) else BLUE
                    return jit(rr, c if y < 3 else shade(c, 0.8), 4)
                return mail(rr, x, y, 0.94)
            return fn
        box_all(px, 0, 16, 4, 12, 4, leg(True))
        box_all(px, 16, 48, 4, 12, 4, leg(False))
    else:
        # ---- body: the breastplate (a ridge down the middle, gold trim at the neck and waist), plate faulds
        def body(name, x, y, fw, fh):
            if name in ("top", "bottom"):
                return plate(rr, x, y, fw, fh, 0.85)
            if y == 0 or y == 9:
                return jit(rr, GOLD, 5)                                  # gold trim
            if y >= 10:
                return plate(rr, x, y, fw, fh, 0.82 if y == 10 else 0.92)   # the faulds
            if name == "front" and x in (3, 4):
                return jit(rr, shade(STEEL, 1.22 if x == 3 else 0.95), 3)   # the ridge
            if name == "front" and y in (3, 6) and x in (1, 6):
                return jit(rr, GOLD, 4)                                  # rivets
            return plate(rr, x, y, fw, fh, 1.0 if name == "front" else 0.9)
        box_all(px, 16, 16, 8, 12, 4, body)
        # ---- arms: rerebrace, a couter at the elbow, vambrace, gauntlet
        def arm(name, x, y, fw, fh):
            if name == "bottom" or (name != "top" and y >= 10):
                return jit(rr, STEEL_D if (x + y) % 2 else shade(STEEL_D, 1.1), 3)   # gauntlet fingers
            if y in (4, 5) and name != "top":
                return jit(rr, shade(STEEL, 1.2 if y == 4 else 0.75), 3)         # couter
            if y == 9:
                return jit(rr, GOLD, 4)
            return plate(rr, x, y, fw, fh, 0.95)
        box_all(px, 40, 16, 4, 12, 4, arm)
        box_all(px, 32, 48, 4, 12, 4, arm)
        def leg(name, x, y, fw, fh):
            if name == "bottom":
                return jit(rr, (40, 40, 44), 3)
            if y in (4, 5) and name == "front":
                return jit(rr, shade(STEEL, 1.25 if y == 4 else 0.7), 3)        # poleyn (knee)
            if y >= 9:
                return jit(rr, shade(STEEL_D, 1.05 if y % 2 else 0.9), 3)        # sabatons (lames)
            return plate(rr, x, y, fw, fh, 0.95)
        box_all(px, 0, 16, 4, 12, 4, leg)
        box_all(px, 16, 48, 4, 12, 4, leg)
    img.save(path)


# ------------------------------------------------------------------ item icons
ICONS = {
    "cannon": [
        "................",
        "................",
        "................",
        "...........kk...",
        "........kkkKKk..",
        ".....kkkKKKKkk..",
        "..kkkKKKKkkk....",
        ".kKKKkkkk.......",
        "..kkwwww........",
        "...wWWWWw.......",
        "..wW.ww.Ww......",
        ".wWwwrwwwWw.....",
        ".wW.wwww.Ww.....",
        "..wW.ww.Ww......",
        "...wwWWww.......",
        "................"],
    "catapult": [
        "...........SS...",
        "..........SssS..",
        "..........SssS..",
        "...........wSw..",
        "..........ww....",
        ".........ww.....",
        "....W...ww......",
        "...WWW.ww.......",
        "...W.Www........",
        "..W..rwW........",
        ".WWWWWWWWWWWW...",
        ".wwwwwwwwwwww...",
        ".tt.......tt....",
        "tTTt.....tTTt...",
        ".tt.......tt....",
        "................"],
}


def icons(A):
    pal = {"k": (40, 40, 44), "K": (70, 70, 76), "w": (128, 92, 54), "W": (96, 66, 36), "r": (178, 150, 100),
           "S": (92, 90, 86), "s": (126, 124, 118), "t": (54, 54, 58), "T": (96, 66, 36)}
    for name, rows in ICONS.items():
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        px = img.load()
        for y, row in enumerate(rows):
            for x, ch in enumerate(row[:16]):
                if ch in pal:
                    px[x, y] = clamp(pal[ch])
        img.save(os.path.join(A, "textures/item", name + ".png"))
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "warmachines:item/" + name}},
                  open(os.path.join(A, "models/item", name + ".json"), "w"))
        json.dump({"model": {"type": "minecraft:model", "model": "warmachines:item/" + name}},
                  open(os.path.join(A, "items", name + ".json"), "w"))


LANG = {
    "item.warmachines.cannon": "Cannon", "item.warmachines.catapult": "Catapult",
    "entity.warmachines.defender": "City Defender", "entity.warmachines.village_cannon": "Cannon",
    "entity.warmachines.village_catapult": "Catapult",
}


def generate(A):
    os.makedirs(os.path.join(A, "textures/entity/defender"), exist_ok=True)
    kit(os.path.join(A, "textures/entity", "city_kit.png"))
    for f in range(4):
        skin(os.path.join(A, "textures/entity/defender", "sword_" + str(f) + ".png"), False, f)
        skin(os.path.join(A, "textures/entity/defender", "knight_" + str(f) + ".png"), True, f)
    icons(A)
