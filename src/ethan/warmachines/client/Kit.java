package ethan.warmachines.client;

import net.minecraft.resources.Identifier;

/**
 * The soldiers' kit picture (256 x 256, painted by tools/gen_soldiers.py): 16 x 16 patches for the gear and the guns.
 * Two pictures with the same layout: camouflage and all black (the gun patches are the same in both).
 */
public final class Kit {
    private Kit() {}

    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/soldier_kit.png");
    public static final Identifier TEXTURE_BLACK = Identifier.fromNamespaceAndPath("warmachines", "textures/entity/soldier_kit_black.png");

    private static float[] p(int col, int row) { return new float[]{col * 16, row * 16, col * 16 + 16, row * 16 + 16}; }

    // row 0: cloth and gear (black in the black picture)
    static final float[] CAMO = p(0, 0), CAMO_D = p(1, 0), NET = p(2, 0), WEB = p(3, 0), POUCH = p(4, 0), VEST = p(5, 0),
            RADIO = p(6, 0), ANT = p(7, 0), KNEE = p(8, 0), BOOT = p(9, 0), SOLE = p(10, 0), BERET = p(11, 0), GOLD = p(12, 0),
            BANDANA = p(13, 0), BEANIE = p(14, 0), PACK = p(15, 0);
    // row 1: metal, wood and the rest (the same in both pictures)
    static final float[] NVG = p(0, 1), LENS = p(1, 1), BRASS = p(2, 1), GUNMETAL = p(3, 1), WOOD = p(4, 1), PARK = p(5, 1),
            STEEL = p(6, 1), MAG = p(7, 1), AMMOBOX = p(8, 1), BELT = p(9, 1), GRIP = p(10, 1), LEATHER = p(11, 1), FLAG = p(12, 1),
            TAPE = p(13, 1), FLASH = p(14, 1), SKIN = p(15, 1);
    // row 2 (war phase 7): aircrew and parachutes (the same in both pictures)
    static final float[] HEADSET = p(0, 2), CANOPY_W = p(1, 2), CANOPY_O = p(2, 2), CORD = p(3, 2), HARNESS = p(4, 2),
            CHUTE_PACK = p(5, 2), MIC = p(6, 2), JUMP = p(7, 2);
    // row 3 (war phase 8): the medic, the sniper, the engineer (cloth patches black in the black picture)
    static final float[] RED_CROSS = p(0, 3), MEDBAG = p(1, 3), GHILLIE = p(2, 3), GHILLIE_D = p(3, 3), BOONIE = p(4, 3), HARDHAT = p(5, 3),
            GOGGLE = p(6, 3), TOOLVEST = p(7, 3), GLOVE = p(8, 3), CHROME = p(9, 3), ARMBAND = p(10, 3), SNIPER = p(11, 3),
            SCOPE = p(12, 3), SCOPE_LENS = p(13, 3), TOOLRED = p(14, 3), STAFF = p(15, 3);
}
