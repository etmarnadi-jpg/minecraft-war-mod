"""War spec 09 (war feel): the Command Radio, smoke grenades and flare gun icons, the radar scope's face and sweep.
Called from gen_assets.py: generate(A); names in LANG."""
import json, math, os
from PIL import Image, ImageDraw, ImageFilter

ICONS = {
    # the Command Radio: an olive field radio with a whip antenna, a dial and a speaker grille
    "command_radio": [
        "..........k.....",
        "..........k.....",
        "..........k.....",
        ".........kk.....",
        "...ooooooookk...",
        "..oPPPPPPPPPPo..",
        "..oPkkkkkPggPo..",
        "..oPkllllkggPo..",
        "..oPkkkkkPPPPo..",
        "..oPPPPPPPrrPo..",
        "..oPsPsPsPrrPo..",
        "..oPsPsPsPPPPo..",
        "..oPsPsPsPPPPo..",
        "..oPPPPPPPPPPo..",
        "...oooooooooo...",
        "................"],
    # a smoke grenade: a grey-green can with a white band, the spoon and the ring on top
    "smoke_grenade": [
        "................",
        "........cc......",
        ".......c..c.....",
        "......kkkkc.....",
        ".....kKKKKk.....",
        ".....kmmmmkk....",
        "....kMMMMMMk....",
        "....kmmmmmmk....",
        "....kWWWWWWk....",
        "....kWWWWWWk....",
        "....kmmmmmmk....",
        "....kMMMMMMk....",
        "....kmmmmmmk....",
        "....kmmmmmmk....",
        ".....kkkkkk.....",
        "................"],
    "red_smoke_grenade": [
        "................",
        "........cc......",
        ".......c..c.....",
        "......kkkkc.....",
        ".....kKKKKk.....",
        ".....kmmmmkk....",
        "....kMMMMMMk....",
        "....kmmmmmmk....",
        "....kRRRRRRk....",
        "....kRRRRRRk....",
        "....kmmmmmmk....",
        "....kMMMMMMk....",
        "....kmmmmmmk....",
        "....kmmmmmmk....",
        ".....kkkkkk.....",
        "................"],
    # the flare gun: a fat orange signal pistol with a black grip
    "flare_gun": [
        "................",
        "................",
        "................",
        "...kkkkkkkkkk...",
        "..kOOOOOOOOOOk..",
        "..kOooooooooOk..",
        "..kOOOOOOOOOOk..",
        "...kkOOOOkkkk...",
        "....kOOOOk......",
        "....kbbbbkk.....",
        "....kbBBbk.k....",
        "....kbBBbkk.....",
        "....kbBBbk......",
        "....kbbbbk......",
        ".....kkkk.......",
        "................"],
}
PAL = {"k": (28, 30, 26), "o": (60, 66, 40), "P": (92, 100, 62), "g": (120, 200, 110), "l": (200, 230, 160),
       "r": (200, 40, 30), "s": (44, 48, 34), "c": (190, 190, 196), "K": (110, 116, 100), "m": (96, 108, 92),
       "M": (124, 136, 118), "W": (236, 236, 232), "R": (210, 38, 30), "O": (240, 120, 30), "b": (36, 36, 38),
       "B": (64, 62, 60)}


def icons(A):
    for name, rows in ICONS.items():
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        p = img.load()
        for y, row in enumerate(rows):
            for x, ch in enumerate(row[:16]):
                if ch in PAL:
                    p[x, y] = PAL[ch] + (255,)
        # the flare gun's barrel bore is lighter orange
        if name == "flare_gun":
            for x in range(4, 12):
                p[x, 5] = (255, 176, 80, 255)
        img.save(os.path.join(A, "textures/item", name + ".png"))
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "warmachines:item/" + name}},
                  open(os.path.join(A, "models/item", name + ".json"), "w"))
        json.dump({"model": {"type": "minecraft:model", "model": "warmachines:item/" + name}},
                  open(os.path.join(A, "items", name + ".json"), "w"))


def radar(A):
    """The scope's face (dark green glass, 4 range rings, a cross, a bezel) and the sweep (a bright line with a fading
    trail behind it, pointing up; the HUD turns it). 256 x 256, drawn 4x larger and shrunk for smooth edges."""
    os.makedirs(os.path.join(A, "textures/gui"), exist_ok=True)
    S = 1024
    c = S / 2
    R = S / 2 - 6 * 4
    face = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(face)
    # the bezel: dark metal ring with a lighter inner lip
    d.ellipse([c - R - 20, c - R - 20, c + R + 20, c + R + 20], fill=(22, 26, 22, 235))
    d.ellipse([c - R - 6, c - R - 6, c + R + 6, c + R + 6], fill=(60, 120, 64, 255))
    # the glass: dark green, a little lighter in the middle
    glass = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    gp = glass.load()
    for y in range(S):
        for x in range(S):
            r = math.hypot(x - c, y - c)
            if r <= R:
                t = r / R
                gp[x, y] = (int(8 + 10 * (1 - t)), int(40 + 34 * (1 - t)), int(16 + 12 * (1 - t)), 225)
    face.alpha_composite(glass)
    d = ImageDraw.Draw(face)
    # range rings every 50 blocks (4) and the cross
    for i in range(1, 5):
        rr = R * i / 4
        d.ellipse([c - rr, c - rr, c + rr, c + rr], outline=(70, 190, 90, 150 if i < 4 else 200), width=5 if i < 4 else 7)
    d.line([c - R, c, c + R, c], fill=(70, 190, 90, 110), width=4)
    d.line([c, c - R, c, c + R], fill=(70, 190, 90, 110), width=4)
    # small ticks round the rim every 30 degrees
    for a in range(0, 360, 30):
        ra = math.radians(a)
        x1, y1 = c + math.sin(ra) * (R - 30), c - math.cos(ra) * (R - 30)
        x2, y2 = c + math.sin(ra) * R, c - math.cos(ra) * R
        d.line([x1, y1, x2, y2], fill=(110, 230, 120, 200), width=6)
    face.resize((256, 256), Image.LANCZOS).save(os.path.join(A, "textures/gui/radar.png"))
    # the sweep: the trail fills 70 degrees behind (anticlockwise of) the leading edge, which points straight up
    sweep = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sp = sweep.load()
    trail = 70.0
    for y in range(S):
        for x in range(S):
            dx, dy = x - c, y - c
            r = math.hypot(dx, dy)
            if r > R - 4 or r < 1:
                continue
            ang = math.degrees(math.atan2(dx, -dy))   # 0 = up, clockwise positive
            behind = (-ang) % 360                       # degrees behind the leading edge
            if behind <= trail:
                k = (1 - behind / trail) ** 2.2
                sp[x, y] = (90, 255, 110, int(120 * k))
    sweep = sweep.filter(ImageFilter.GaussianBlur(2))
    d = ImageDraw.Draw(sweep)
    d.line([c, c, c, c - (R - 4)], fill=(170, 255, 170, 255), width=8)
    sweep.resize((256, 256), Image.LANCZOS).save(os.path.join(A, "textures/gui/radar_sweep.png"))


LANG = {
    "item.warmachines.command_radio": "Command Radio",
    "item.warmachines.smoke_grenade": "Smoke Grenade",
    "item.warmachines.red_smoke_grenade": "Red Smoke Grenade",
    "item.warmachines.flare_gun": "Flare Gun",
    "entity.warmachines.smoke_grenade": "Smoke Grenade",
    "key.warmachines.radar": "Radar",
}


def generate(A):
    icons(A)
    radar(A)


if __name__ == "__main__":
    import sys
    generate(sys.argv[1])
