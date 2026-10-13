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

# ---------- item icons (16x16 pixel art) ----------
PAL = {'.': None, 'D': (34, 34, 40), 'G': (108, 114, 126), 'L': (160, 166, 178), 'K': (112, 72, 40),
       'k': (80, 50, 28), 'Y': (214, 170, 60), 'y': (150, 110, 30), 'R': (190, 40, 40), 'g': (82, 96, 50),
       'h': (60, 72, 36), 'B': (30, 30, 34), 'W': (230, 230, 235), 'O': (255, 150, 40),
       'V': (14, 8, 24), 'P': (46, 24, 78), 'p': (78, 44, 120), 'N': (60, 255, 110), 'n': (20, 150, 60)}

ART = {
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

# ---------- names ----------
json.dump({
    "item.warmachines.pistol": "Pistol", "item.warmachines.ak": "AK", "item.warmachines.machine_gun": "Machine Gun", "item.warmachines.rocket_launcher": "Rocket Launcher (retired, tanks only)",
    "item.warmachines.bullet": "Bullet", "item.warmachines.tank_shell": "Tank Shell",
    "item.warmachines.mask_of_doom": "Mask of Doom", "item.warmachines.doom_helmet": "Doom Helmet", "item.warmachines.doom_chestplate": "Doom Chestplate",
    "item.warmachines.doom_leggings": "Doom Leggings", "item.warmachines.doom_boots": "Doom Boots",
    "item.warmachines.tank": "Tank", "item.warmachines.car": "Car",
    "entity.warmachines.tank": "Tank", "entity.warmachines.car": "Car",
    "key.warmachines.reload": "Reload gun", "key.category.warmachines.war_machines": "War Machines",
}, open(os.path.join(A, "lang/en_us.json"), "w"), indent=1)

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
recipe("car", [I] * 5 + ["minecraft:redstone_block", "minecraft:black_wool", "minecraft:black_wool", "minecraft:glass_pane"], "car")
recipe("mask_of_doom", ["minecraft:nether_star", "minecraft:obsidian", "minecraft:obsidian", "minecraft:emerald_block", "minecraft:wither_skeleton_skull"], "mask_of_doom")

# ---------- doom armour on the player: the vanilla iron armour layers recoloured black-purple with green glow ----------
os.makedirs(os.path.join(A, "equipment"), exist_ok=True)
for layer in ["humanoid", "humanoid_leggings"]:
    os.makedirs(os.path.join(A, "textures/entity/equipment", layer), exist_ok=True)
    src = Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "vanilla", "iron_" + layer + ".png")).convert("RGBA")
    out = Image.new("RGBA", src.size, (0, 0, 0, 0))
    sp, op = src.load(), out.load()
    lums = [sum(sp[x, y][:3]) / 3 / 255.0 for y in range(src.height) for x in range(src.width) if sp[x, y][3]]
    lo, hi = min(lums), max(lums)
    rr = random.Random(11)
    for y in range(src.height):
        for x in range(src.width):
            r, g, b, a = sp[x, y]
            if a == 0:
                continue
            l = ((r + g + b) / 3 / 255.0 - lo) / max(hi - lo, 1e-6)      # 0 darkest .. 1 lightest
            n = rr.randint(-5, 5)
            if l < 0.86:
                t = l / 0.86
                c = (int(16 + 36 * t), int(8 + 18 * t), int(26 + 62 * t))      # black-purple metal
            else:
                t = (l - 0.86) / 0.14
                c = (int(30 + 40 * t), int(170 + 85 * t), int(80 + 50 * t))    # glowing green edges
            op[x, y] = (max(0, min(255, c[0] + n)), max(0, min(255, c[1] + n)), max(0, min(255, c[2] + n)), 255)
    if layer == "humanoid":
        for (x, y) in [(9, 11), (10, 11), (9, 12), (10, 12), (13, 11), (14, 11), (13, 12), (14, 12)]:
            op[x, y] = (150, 255, 170, 255)      # glowing eyes on the helmet face
        for x in range(10, 14):
            op[x, 14] = (40, 220, 90, 255)
        # full-length arms: the vanilla chestplate only has short sleeves, the doom skin covers the whole arm
        for y in range(16, 32):
            for x in range(40, 56):
                if sp[x, y][3] == 0 or y >= 22:
                    t = rr.random()
                    op[x, y] = (int(16 + 30 * t), int(8 + 14 * t), int(26 + 52 * t), 255)
                    if y in (23, 27, 30) and x % 4 in (1, 2):
                        op[x, y] = (50, 230, 100, 255)      # glowing bands on the arms
        # green runes down the chest and across the arms
        for y in range(20, 30):
            for x in (20, 23, 24, 27):
                op[x, y] = (60, 255, 110, 255)
    out.save(os.path.join(A, "textures/entity/equipment", layer, "doom.png"))
json.dump({"layers": {"humanoid": [{"texture": "warmachines:doom"}], "humanoid_leggings": [{"texture": "warmachines:doom"}]}},
          open(os.path.join(A, "equipment", "doom.json"), "w"), indent=1)
print("assets generated")
