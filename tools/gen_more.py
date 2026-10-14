#!/usr/bin/env python3
"""War phase 8 (SPEC-08) pictures, called from gen_assets.py after gen_soldiers and gen_city:
- textures/entity/motor_kit_tan.png, motor_kit_olive.png: 256x256, 16x16 patches for the Humvees, the troop truck, the
  howitzer, the ballista and the trebuchet (row 0 is the paint and canvas, in desert tan or olive drab; rows 1-2 are the
  same in both). The layout must agree with client/MotorKit.java.
- row 3 of soldier_kit.png / soldier_kit_black.png: the medic's, sniper's and engineer's gear (client/Kit.java)
- textures/entity/soldier/ghillie_{0..5}.png: the sniper's ghillie suit over the camouflage skin
- textures/entity/defender/archer_{0..3}.png (green hood and tunic, leather jerkin) and cleric_{0..3}.png (purple and
  white robe)
- the item icons of the Humvees, the truck, the howitzer and the sniper rifle (a 3D held item like the other guns)
"""
import json, os, random
from PIL import Image
from gen_soldiers import jit, shade, clamp, box_all, camo_field
import gen_city

TAN = {"paint": (186, 160, 112), "canvas": (172, 150, 104)}
OLIVE = {"paint": (82, 88, 56), "canvas": (92, 96, 64)}


def _patcher(px):
    def patch(col, row, fn):
        for y in range(16):
            for x in range(16):
                c = fn(x, y)
                if c is not None:
                    px[col * 16 + x, row * 16 + y] = c
    return patch


# ------------------------------------------------------------------ motor kit (MotorKit.java)
def motor_kit(path, olive):
    rr = random.Random(808 + (1 if olive else 0))
    pal = OLIVE if olive else TAN
    P, C = pal["paint"], pal["canvas"]
    img = Image.new("RGBA", (256, 256), (255, 0, 255, 255))
    px = img.load()
    patch = _patcher(px)

    def paint(k):
        def fn(x, y):
            # flat military paint: a fine orange-peel grain and a little dust lower down
            g = 1.0 + ((x * 7 + y * 13) % 5 - 2) * 0.012 - y * 0.004
            return jit(rr, shade(P, k * g), 3)
        return fn
    patch(0, 0, paint(1.0))                                                         # PAINT
    patch(1, 0, paint(0.72))                                                        # PAINT_D
    patch(2, 0, paint(1.16))                                                        # PAINT_L
    patch(3, 0, lambda x, y: jit(rr, shade(C, 1.0 if (x + y) % 3 else 0.9), 4))    # CANVAS (weave)
    patch(4, 0, lambda x, y: jit(rr, shade(C, 0.78 if y % 4 else 0.62), 4))        # CANVAS_D (rolled flap: folds)
    patch(5, 0, lambda x, y: jit(rr, shade(P, 1.08) if y % 4 in (0, 1) else (22, 22, 20), 3))   # GRILLE (slats)
    def rim(x, y):
        d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
        if d < 2.2:
            return jit(rr, shade(P, 0.55), 3)                                       # hub
        if 3.6 < d < 4.6 and (int((x + y) * 1.3)) % 3 == 0:
            return jit(rr, (40, 40, 38), 2)                                         # wheel nuts
        return jit(rr, shade(P, 0.9 if d < 6.5 else 0.7), 3)
    patch(6, 0, rim)                                                                # RIM
    def star(x, y):
        # a faded black star in a ring (the vehicle's recognition marking)
        cx, cy = x - 7.5, y - 7.5
        d = (cx * cx + cy * cy) ** 0.5
        import math
        a = math.atan2(cy, cx) + math.pi / 2
        k = (math.cos(a * 5) * 0.5 + 0.5)
        r = 3.0 + 2.6 * k ** 2.2
        if 6.4 < d < 7.4 or d < r:
            return jit(rr, (30, 30, 26) if not olive else (26, 26, 22), 4)
        return paint(1.0)(x, y)
    patch(7, 0, star)                                                               # STAR
    patch(8, 0, lambda x, y: jit(rr, shade(P, 0.6) if x in (0, 15) or y in (0, 15) else (shade(P, 0.85) if (x in (2, 13) and y in (2, 13)) else shade(P, 1.0)), 3))   # PANEL (seams, rivets)
    def mud(x, y):
        m = rr.random()
        if m < 0.18 + y * 0.025:
            return jit(rr, (96, 76, 52), 8)
        return paint(0.95)(x, y)
    patch(9, 0, mud)                                                                # MUD
    patch(10, 0, lambda x, y: jit(rr, shade(P, 1.0) if y % 3 else (26, 26, 24), 3))    # LOUVRE
    patch(11, 0, lambda x, y: jit(rr, shade(C, 0.85) if x % 4 else shade(C, 0.6), 4))  # STRAP_C (canvas tie-downs)

    # row 1: rubber, glass, lamps, metal, wood, rope
    patch(0, 1, lambda x, y: jit(rr, (30, 30, 30) if (x + y) % 7 else (40, 40, 40), 2))                     # TYRE
    patch(1, 1, lambda x, y: jit(rr, (44, 44, 44) if ((x + (y // 4) * 3) % 8) < 4 else (16, 16, 16), 3))   # TREAD (chevron blocks)
    def glass(x, y):
        streak = abs((x + y * 0.6) - 9) < 1.2
        return jit(rr, (150, 176, 186) if streak else (52, 70, 82), 3)
    patch(2, 1, glass)                                                                                      # GLASS
    patch(3, 1, lambda x, y: jit(rr, (255, 250, 220) if ((x - 7.5) ** 2 + (y - 7.5) ** 2) < 30 else (196, 198, 200), 4))   # LAMP
    patch(4, 1, lambda x, y: jit(rr, (255, 168, 30) if (x + y) % 5 else (255, 210, 120), 6))               # AMBER
    patch(5, 1, lambda x, y: jit(rr, (200, 24, 20) if (x + y) % 5 else (255, 80, 60), 6))                  # RED
    patch(6, 1, lambda x, y: jit(rr, (64, 68, 72) if (x * 3 + y) % 9 else (84, 88, 92), 3))                # STEEL (gun metal)
    patch(7, 1, lambda x, y: jit(rr, (24, 24, 24), 2))                                                      # BLACK
    patch(8, 1, lambda x, y: jit(rr, (206, 210, 214) if y > 4 else (240, 242, 244), 4))                    # CHROME
    patch(9, 1, lambda x, y: jit(rr, (8, 8, 8), 1))                                                         # BORE
    patch(10, 1, lambda x, y: jit(rr, (36, 36, 34) if (x // 2 + y // 2) % 2 else (46, 46, 42), 2))         # SEAT (fabric)
    def wood(k):
        def fn(x, y):
            g = (x * 2 + (y // 4) * 5 + rr.randint(0, 1)) % 9
            return jit(rr, shade((132, 96, 58) if g else (98, 68, 38), k), 5)
        return fn
    patch(11, 1, wood(1.0))                                                                                 # WOOD
    patch(12, 1, wood(0.7))                                                                                 # WOOD_D
    patch(13, 1, lambda x, y: jit(rr, (152, 114, 72) if int(((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5) % 3 else (116, 82, 48), 5))   # WOOD_END
    patch(14, 1, lambda x, y: jit(rr, (180, 152, 100) if (x + y) % 4 < 2 else (140, 112, 70), 6))          # ROPE
    patch(15, 1, lambda x, y: jit(rr, (46, 46, 50) if (x * 5 + y * 3) % 13 else (64, 64, 68), 4))          # IRON
    # row 2
    patch(0, 2, lambda x, y: jit(rr, (196, 150, 64), 6))                                                    # BRASS
    patch(1, 2, lambda x, y: jit(rr, (128, 126, 120) if (x * 7 + y * 3) % 11 else (94, 92, 88), 10))       # STONE
    patch(2, 2, lambda x, y: jit(rr, (232, 228, 216) if x < 11 else (170, 30, 30), 5))                     # FLETCH
    patch(3, 2, lambda x, y: jit(rr, (110, 72, 40) if (x + y * 2) % 11 else (80, 52, 28), 5))             # LEATHER
    patch(4, 2, lambda x, y: jit(rr, (92, 94, 96) if (x % 4 == 1 and y % 4 == 1) or (x % 4 == 3 and y % 4 == 3) else (70, 72, 74), 3))   # PLATE (tread plate)
    patch(5, 2, lambda x, y: jit(rr, (34, 36, 32) if x % 5 else (24, 26, 22), 2))                          # WEBBING
    patch(6, 2, lambda x, y: jit(rr, (220, 30, 24) if ((x - 7.5) ** 2 + (y - 7.5) ** 2) < 40 else (40, 40, 40), 5))   # REFLECTOR
    patch(7, 2, lambda x, y: jit(rr, (16, 16, 16) if x % 4 else (60, 60, 60), 2))                          # VENT (black mesh)
    img.save(path)


# ------------------------------------------------------------------ soldier kit row 3 (Kit.java)
def kit_row3(path, black):
    img = Image.open(path).convert("RGBA")
    px = img.load()
    rr = random.Random(77 + (1 if black else 0))
    patch = _patcher(px)
    # 0 RED_CROSS: a red cross on white (helmet and bag panels)
    patch(0, 3, lambda x, y: jit(rr, (200, 20, 24), 4) if (5 <= x <= 10 and 2 <= y <= 13) or (2 <= x <= 13 and 5 <= y <= 10) else jit(rr, (236, 236, 232), 3))
    # 1 MEDBAG: olive (or black) cloth with stitching
    bag = (34, 35, 38) if black else (92, 98, 66)
    patch(1, 3, lambda x, y: jit(rr, shade(bag, 0.8) if x in (1, 14) or y in (1, 14) else bag, 4))
    # 2 GHILLIE, 3 GHILLIE_D: shaggy strips of greens and browns
    gh = [(74, 88, 44), (96, 104, 56), (110, 92, 58), (58, 70, 36), (124, 118, 70)]
    patch(2, 3, lambda x, y: jit(rr, gh[(x * 3 + y * 7 + rr.randint(0, 2)) % 5], 8))
    patch(3, 3, lambda x, y: jit(rr, shade(gh[(x * 5 + y * 3 + rr.randint(0, 2)) % 5], 0.7), 8))
    # 4 BOONIE: the sniper's floppy hat (camouflage cloth)
    cam = camo_field(16, 16, 909, black, 2)
    patch(4, 3, lambda x, y: cam[y][x])
    # 5 HARDHAT: yellow plastic with a highlight
    patch(5, 3, lambda x, y: jit(rr, (238, 196, 40) if y > 3 else (252, 226, 110), 4))
    # 6 GOGGLE: dark tinted lens with a glint
    patch(6, 3, lambda x, y: jit(rr, (120, 150, 160) if abs(x - y - 2) < 2 else (34, 46, 52), 3))
    # 7 TOOLVEST: hi-vis-free tan canvas with stitching
    tv = (52, 52, 56) if black else (138, 118, 82)
    patch(7, 3, lambda x, y: jit(rr, shade(tv, 0.8) if y % 5 == 0 else tv, 4))
    # 8 GLOVE: tan leather work gloves (black for the black squad)
    gl = (36, 36, 38) if black else (150, 120, 80)
    patch(8, 3, lambda x, y: jit(rr, gl if (x + y) % 6 else shade(gl, 0.8), 4))
    # 9 CHROME: a polished wrench
    patch(9, 3, lambda x, y: jit(rr, (196, 200, 206) if y > 5 else (232, 234, 238), 5))
    # 10 ARMBAND: white with a red cross band
    patch(10, 3, lambda x, y: jit(rr, (200, 20, 24), 4) if 6 <= x <= 9 or 6 <= y <= 9 else jit(rr, (236, 236, 232), 3))
    # 11 SNIPER: the rifle's dark green polymer stock
    patch(11, 3, lambda x, y: jit(rr, (54, 62, 44) if (x + y) % 5 else (64, 72, 52), 3))
    # 12 SCOPE: black anodised metal with a faint sheen
    patch(12, 3, lambda x, y: jit(rr, (30, 30, 32) if y % 6 else (56, 56, 60), 2))
    # 13 LENS: the scope's blue-green front glass
    patch(13, 3, lambda x, y: jit(rr, (70, 140, 150) if (x - 6) ** 2 + (y - 6) ** 2 > 6 else (180, 230, 230), 6))
    # 14 TOOLRED: red tool handles
    patch(14, 3, lambda x, y: jit(rr, (176, 30, 26), 5))
    # 15 STAFF wood (not used by soldiers; spare dark wood)
    patch(15, 3, lambda x, y: jit(rr, (70, 48, 30) if (x * 2 + y) % 7 else (90, 62, 38), 4))
    img.save(path)


# ------------------------------------------------------------------ the sniper's ghillie suit
def ghillie(src, dst, face):
    rr = random.Random(1200 + face)
    img = Image.open(src).convert("RGBA")
    px = img.load()
    gh = [(74, 88, 44), (96, 104, 56), (110, 92, 58), (58, 70, 36), (124, 118, 70), (46, 54, 30)]
    for y in range(16, 64):
        for x in range(64):
            if px[x, y][3] == 0:
                continue
            # keep the gloves and the boots' soles; everything else is the shaggy suit (strips run down, so streaks)
            col = gh[(x * 5 + (y // 2) * 3 + rr.randint(0, 3)) % len(gh)]
            px[x, y] = jit(rr, col, 10)
    # the boots stay dark at the bottom of the legs (rows 28..31 and 60..63 of the leg pieces)
    for (u, v) in [(0, 16), (16, 48)]:
        for y in range(v + 4 + 9, v + 16):
            for x in range(u, u + 16):
                px[x, y] = jit(rr, (30, 28, 26), 3)
    # outer layers: loose strips hanging off the shoulders, sleeves and legs (a second, shaggier layer)
    for (u, v, w, h) in [(16, 32, 24, 16), (40, 32, 16, 16), (48, 48, 16, 16), (0, 32, 16, 16), (0, 48, 16, 16)]:
        for y in range(v, v + h):
            for x in range(u, u + w):
                if rr.random() < 0.55:
                    px[x, y] = jit(rr, gh[rr.randrange(len(gh))], 12)
    img.save(dst)


# ------------------------------------------------------------------ the city's archers and clerics
GREEN, GREEN_D = (52, 92, 46), (34, 64, 30)
LEATHER, LEATHER_D = (112, 74, 42), (72, 46, 24)
PURPLE, PURPLE_D, WHITE, GOLD = (104, 46, 140), (70, 28, 98), (234, 232, 224), (214, 172, 58)


def archer(dst, face):
    gen_city.skin(dst, False, face)
    img = Image.open(dst).convert("RGBA")
    px = img.load()
    rr = random.Random(700 + face)
    def body(name, x, y, fw, fh):
        if name in ("top", "bottom"):
            return jit(rr, GREEN_D, 4)
        if y in (8, 9):
            return jit(rr, GOLD, 4) if name == "front" and x in (3, 4) and y == 8 else jit(rr, LEATHER_D, 3)   # belt
        if name == "front" and 1 <= y <= 7 and 1 <= x <= 6:
            return jit(rr, LEATHER if (x + y) % 5 else shade(LEATHER, 0.85), 4)     # the leather jerkin
        if name == "back" and (x + y) % 7 == 0:
            return jit(rr, LEATHER_D, 3)                                             # the quiver strap's stitching
        return jit(rr, GREEN if y % 5 else GREEN_D, 4)
    box_all(px, 16, 16, 8, 12, 4, body)
    def arm(name, x, y, fw, fh):
        if name == "bottom" or (name != "top" and y >= 9):
            return jit(rr, LEATHER if y != 9 else LEATHER_D, 4)                       # gloves
        if name != "top" and 6 <= y <= 8:
            return jit(rr, LEATHER_D, 3)                                             # bracer
        return jit(rr, GREEN if (x + y) % 6 else GREEN_D, 4)
    box_all(px, 40, 16, 4, 12, 4, arm)
    box_all(px, 32, 48, 4, 12, 4, arm)
    def leg(name, x, y, fw, fh):
        if name == "bottom":
            return jit(rr, (40, 26, 16), 3)
        if name != "top" and y >= 7:
            return jit(rr, LEATHER if y > 7 else LEATHER_D, 4)                        # boots
        return jit(rr, (94, 78, 52) if (x + y) % 5 else (80, 64, 42), 4)             # brown hose
    box_all(px, 0, 16, 4, 12, 4, leg)
    box_all(px, 16, 48, 4, 12, 4, leg)
    img.save(dst)


def cleric(dst, face):
    gen_city.skin(dst, False, face)
    img = Image.open(dst).convert("RGBA")
    px = img.load()
    rr = random.Random(900 + face)
    def body(name, x, y, fw, fh):
        if name in ("top", "bottom"):
            return jit(rr, WHITE, 3)
        if name == "front" and x in (3, 4):
            return jit(rr, GOLD if y in (2, 3) else PURPLE, 4)                       # the stole, a gold cross on it
        if name == "front" and y == 0:
            return jit(rr, PURPLE_D, 3)                                              # collar
        if y == 9:
            return jit(rr, (200, 170, 70), 4)                                        # the gold cord at the waist
        if name == "back" and x in (3, 4):
            return jit(rr, PURPLE, 4)
        return jit(rr, WHITE if (x + y) % 6 else shade(WHITE, 0.9), 3)
    box_all(px, 16, 16, 8, 12, 4, body)
    def arm(name, x, y, fw, fh):
        if name == "bottom" or (name != "top" and y >= 10):
            return jit(rr, gen_city.TONES[face % len(gen_city.TONES)], 4)            # bare hands
        if name != "top" and y in (8, 9):
            return jit(rr, PURPLE, 4)                                                # the wide purple cuffs
        return jit(rr, WHITE if (x + y) % 6 else shade(WHITE, 0.9), 3)
    box_all(px, 40, 16, 4, 12, 4, arm)
    box_all(px, 32, 48, 4, 12, 4, arm)
    def leg(name, x, y, fw, fh):
        if name == "bottom":
            return jit(rr, (60, 40, 24), 3)
        if name != "top" and y >= 10:
            return jit(rr, PURPLE_D if y == 10 else (70, 48, 30), 3)                 # hem and sandals
        return jit(rr, WHITE if (x + y) % 6 else shade(WHITE, 0.9), 3)
    box_all(px, 0, 16, 4, 12, 4, leg)
    box_all(px, 16, 48, 4, 12, 4, leg)
    img.save(dst)


# ------------------------------------------------------------------ item icons
ICONS = {
    "humvee_gun": [
        "................",
        "........kk......",
        ".......kKKkkkk..",
        "........ss......",
        "....pppppppp....",
        "...pggpgggpp....",
        "..pppppppppppp..",
        ".lpppppppppppprt",
        ".pppppppppppppp.",
        ".pdppppppppppdp.",
        "..ttt......ttt..",
        ".tTTTt....tTTTt.",
        "..ttt......ttt..",
        "................",
        "................",
        "................"],
    "humvee_troop": [
        "................",
        "................",
        "................",
        "....pp.ccccccc..",
        "...pgpgcCCCCCCc.",
        "..ppppcCCCCCCCc.",
        "..pppppppppppppc",
        ".lpppppppppppppr",
        ".pppppppppppppp.",
        ".pdppppppppppdp.",
        "..ttt......ttt..",
        ".tTTTt....tTTTt.",
        "..ttt......ttt..",
        "................",
        "................",
        "................"],
    "troop_truck": [
        "................",
        "................",
        "......cccccccccc",
        ".....cCCCCCCCCCc",
        "..pp.cCCCCCCCCCc",
        ".pgp.cCCCCCCCCCc",
        ".ppp.cCCCCCCCCCc",
        ".pppppppppppppppp",
        "lppppppppppppppr",
        ".kkkkkkkkkkkkkk.",
        ".ttt.....tttttt.",
        "tTTTt...tTTttTTt",
        ".ttt.....tttttt.",
        "................",
        "................",
        "................"],
    "howitzer": [
        "................",
        "..............kk",
        "............kkK.",
        "..........kkK...",
        "........kkK.....",
        "......kkKk......",
        ".....kpppk......",
        "....pppppp......",
        "...pppppppp.....",
        "..ttpppppppp....",
        ".tTTt..p...p....",
        ".tTTt...p...p...",
        "..tt.....p...pp.",
        "................",
        "................",
        "................"],
    "sniper_rifle": [
        "................",
        "................",
        "................",
        "......ssss......",
        ".....sLLLLs.....",
        "......s..s......",
        "nnnnnnnnnnkkkkkkk",
        ".nnnnnnnnnnk....",
        "........nn......",
        "........nn......",
        ".........n......",
        "................",
        "................",
        "................",
        "................",
        "................"],
}


def icons(A):
    pal = {"p": (82, 88, 56), "g": (70, 100, 120), "k": (40, 40, 44), "K": (70, 70, 76), "s": (30, 30, 32),
           "l": (255, 240, 200), "r": (200, 30, 26), "d": (60, 64, 40), "t": (30, 30, 30), "T": (82, 88, 56),
           "c": (72, 76, 50), "C": (96, 100, 66), "n": (54, 62, 44), "L": (90, 160, 170)}
    for name, rows in ICONS.items():
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        p = img.load()
        tan = name == "humvee_gun"
        for y, row in enumerate(rows):
            for x, ch in enumerate(row[:16]):
                if ch in pal:
                    c = pal[ch]
                    if tan and ch in "pT":
                        c = (186, 160, 112)
                    if tan and ch == "d":
                        c = (150, 128, 88)
                    p[x, y] = clamp(c)
        img.save(os.path.join(A, "textures/item", name + ".png"))
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "warmachines:item/" + name}},
                  open(os.path.join(A, "models/item", name + ".json"), "w"))
        if name != "sniper_rifle":
            json.dump({"model": {"type": "minecraft:model", "model": "warmachines:item/" + name}},
                      open(os.path.join(A, "items", name + ".json"), "w"))
    # the sniper rifle: a 3D gun in the hand, the icon in menus (as gen_soldiers.gun_items)
    name, kind = "sniper_rifle", "sniper"
    t3 = [0, -1.0, -3.0]
    held = {"textures": {"particle": "warmachines:item/" + name},
            "display": {
                "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": t3, "scale": [1, 1, 1]},
                "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": t3, "scale": [1, 1, 1]},
                "firstperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "firstperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "ground": {"rotation": [0, 90, 0], "translation": [0, 1, 0], "scale": [0.5, 0.5, 0.5]},
                "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.6, 0.6, 0.6]},
                "head": {"rotation": [0, 0, 0], "translation": [0, 6, 0], "scale": [0.6, 0.6, 0.6]}}}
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
    "item.warmachines.sniper_rifle": "Sniper Rifle",
    "item.warmachines.humvee_gun": "Gun Humvee", "item.warmachines.humvee_troop": "Troop Humvee",
    "item.warmachines.troop_truck": "Troop Truck", "item.warmachines.howitzer": "Howitzer",
    "entity.warmachines.humvee_gun": "Gun Humvee", "entity.warmachines.humvee_troop": "Troop Humvee",
    "entity.warmachines.troop_truck": "Troop Truck", "entity.warmachines.howitzer": "Howitzer",
    "entity.warmachines.village_ballista": "Ballista", "entity.warmachines.village_trebuchet": "Trebuchet",
    "entity.warmachines.village_cleric": "Cleric",
}


def generate(A):
    motor_kit(os.path.join(A, "textures/entity", "motor_kit_tan.png"), False)
    motor_kit(os.path.join(A, "textures/entity", "motor_kit_olive.png"), True)
    kit_row3(os.path.join(A, "textures/entity", "soldier_kit.png"), False)
    kit_row3(os.path.join(A, "textures/entity", "soldier_kit_black.png"), True)
    for f in range(6):
        ghillie(os.path.join(A, "textures/entity/soldier", "camo_" + str(f) + ".png"),
                os.path.join(A, "textures/entity/soldier", "ghillie_" + str(f) + ".png"), f)
    for f in range(4):
        archer(os.path.join(A, "textures/entity/defender", "archer_" + str(f) + ".png"), f)
        cleric(os.path.join(A, "textures/entity/defender", "cleric_" + str(f) + ".png"), f)
    icons(A)


if __name__ == "__main__":
    import sys
    generate(sys.argv[1])
