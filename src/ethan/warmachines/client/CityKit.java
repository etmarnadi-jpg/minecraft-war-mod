package ethan.warmachines.client;

import net.minecraft.resources.Identifier;

/** The city's kit picture (256 x 256, painted by tools/gen_city.py): 16 x 16 patches, the kite shield's face (64 x 96 at
 *  192, 32) and its back (32 x 48 at 192, 128). */
public final class CityKit {
    private CityKit() {}

    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/city_kit.png");

    private static float[] p(int col, int row) { return new float[]{col * 16, row * 16, col * 16 + 16, row * 16 + 16}; }

    static final float[] STEEL = p(0, 0), STEEL_D = p(1, 0), MAIL = p(2, 0), BLUE = p(3, 0), WHITE = p(4, 0), GOLD = p(5, 0),
            LEATHER = p(6, 0), LEATHER_D = p(7, 0), PLUME_R = p(8, 0), PLUME_W = p(9, 0), SLIT = p(10, 0), DIAMOND = p(11, 0),
            GRIP = p(12, 0), BLADE = p(13, 0), BRASS = p(14, 0), RED = p(15, 0);
    static final float[] WOOD = p(0, 1), WOOD_D = p(1, 1), WOOD_END = p(2, 1), ROPE = p(3, 1), IRON = p(4, 1), IRON_RIM = p(5, 1),
            BORE = p(6, 1), STONE = p(7, 1), STONE_HOT = p(8, 1), SOOT = p(9, 1), FUSE = p(10, 1), TYRE = p(11, 1), PLANK = p(12, 1);
    /** Row 2: the King's (Ethan, 16 Oct 2026). */
    static final float[] ERMINE = p(0, 2), ROYAL = p(1, 2), ROYAL_D = p(2, 2), GEM_R = p(3, 2), GEM_B = p(4, 2), GILT = p(5, 2),
            DARK = p(6, 2), RUNE = p(7, 2), DARK_D = p(8, 2);
    /** Row 3: Doctor Doom's (Ethan, 16 Oct 2026). */
    static final float[] D_STEEL = p(0, 3), D_STEEL_D = p(1, 3), D_GREEN = p(2, 3), D_GREEN_D = p(3, 3), D_MAIL = p(4, 3),
            D_RUNE = p(5, 3), D_EYE = p(6, 3), D_LEATHER = p(7, 3), D_GLOW = p(8, 3), D_RIVET = p(9, 3);
    static final float[] SHIELD_FACE = {192, 32, 256, 128}, SHIELD_BACK = {192, 128, 224, 176};
}
