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
    static final float[] SHIELD_FACE = {192, 32, 256, 128}, SHIELD_BACK = {192, 128, 224, 176};
}
