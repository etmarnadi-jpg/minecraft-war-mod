package ethan.warmachines.client;

import net.minecraft.resources.Identifier;

/**
 * The motor pool's texture atlas (war spec 08): motor_kit_tan.png and motor_kit_olive.png, 256 x 256, 16 x 16 patches.
 * Row 0 is the paint and canvas (desert tan or olive drab); rows 1 and 2 are the same in both. Made by tools/gen_more.py.
 */
public final class MotorKit {
    private MotorKit() {}

    public static final Identifier TAN = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/motor_kit_tan.png");
    public static final Identifier OLIVE = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/motor_kit_olive.png");

    private static float[] p(int col, int row) { return new float[]{col * 16, row * 16, col * 16 + 16, row * 16 + 16}; }

    static final float[] PAINT = p(0, 0), PAINT_D = p(1, 0), PAINT_L = p(2, 0), CANVAS = p(3, 0), CANVAS_D = p(4, 0), GRILLE = p(5, 0),
            RIM = p(6, 0), STAR = p(7, 0), PANEL = p(8, 0), MUD = p(9, 0), LOUVRE = p(10, 0), STRAP_C = p(11, 0);
    static final float[] TYRE = p(0, 1), TREAD = p(1, 1), GLASS = p(2, 1), LAMP = p(3, 1), AMBER = p(4, 1), RED = p(5, 1),
            STEEL = p(6, 1), BLACK = p(7, 1), CHROME = p(8, 1), BORE = p(9, 1), SEAT = p(10, 1), WOOD = p(11, 1), WOOD_D = p(12, 1),
            WOOD_END = p(13, 1), ROPE = p(14, 1), IRON = p(15, 1);
    static final float[] BRASS = p(0, 2), STONE = p(1, 2), FLETCH = p(2, 2), LEATHER = p(3, 2), PLATE = p(4, 2), WEBBING = p(5, 2),
            REFLECTOR = p(6, 2), VENT = p(7, 2);
}
