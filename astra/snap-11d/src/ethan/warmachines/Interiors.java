package ethan.warmachines;

import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import static ethan.warmachines.Plot.*;

/**
 * Real rooms (SPEC-10, "real interiors for every building"): the furniture of Stonehaven's houses, townhouses, shops and
 * inns, small pieces (tables, chairs, curtains, tool walls, tire stacks, fuel drums, bunks) the other buildings use, and
 * the guard rooms of the towers. Every enterable building is put on record as a room box (WarBuild.room) so /warcheck
 * can count its furniture and look for dark corners. Frames as in CityBuilder: front at z = 0, door at x = w / 2.
 */
final class Interiors {
    private Interiors() {}

    static final DyeColor[] BED = {DyeColor.RED, DyeColor.BLUE, DyeColor.YELLOW, DyeColor.GREEN, DyeColor.WHITE, DyeColor.ORANGE, DyeColor.LIGHT_BLUE, DyeColor.PURPLE, DyeColor.CYAN, DyeColor.LIME};
    static final Block[] POTS = {Blocks.POTTED_RED_TULIP, Blocks.POTTED_POPPY, Blocks.POTTED_DANDELION, Blocks.POTTED_FERN, Blocks.POTTED_AZURE_BLUET, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_OXEYE_DAISY};

    // ------------------------------------------------------------------ small pieces
    static BlockState barrel() { return Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP); }
    /** A table: a fence post with a pressure plate top. */
    static void table(Plot s, int x, int y, int z) { s.set(x, y, z, Blocks.SPRUCE_FENCE.defaultBlockState()); s.set(x, y + 1, z, Blocks.OAK_PRESSURE_PLATE.defaultBlockState()); }
    /** A chair: a stair with its back toward `back`. */
    static void chair(Plot s, int x, int y, int z, Direction back) { s.set(x, y, z, stairs(Blocks.OAK_STAIRS, back, false)); }
    static void hang(Plot s, int x, int y, int z) { s.set(x, y, z, lantern(true)); }
    static void pot(Plot s, int x, int y, int z, int i) { s.set(x, y, z, POTS[Math.floorMod(i, POTS.length)].defaultBlockState()); }
    /** A curtain: a plain wall banner of the house's colour hanging on the wall behind (facing away from it). */
    static void curtain(Plot s, int x, int y, int z, Direction f, DyeColor c) { s.wallBanner(x, y, z, f, c); }
    /** Two-high stack of tires (dried kelp blocks look like stacked black rubber). */
    static void tires(Plot s, int x, int z, int n) { for (int y = 1; y <= n; y++) s.set(x, y, z, Blocks.DRIED_KELP_BLOCK.defaultBlockState()); }
    /** A fuel drum: a barrel lying on its side with a red top. */
    static void drum(Plot s, int x, int y, int z) { s.set(x, y, z, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)); s.set(x, y + 1, z, carpet(DyeColor.RED)); }
    /** A tool wall facing f: a grindstone, a smithing table, a stonecutter, iron trapdoors hung as tool boards over them. */
    static void toolWall(Plot s, int x, int z, int dx, int dz, Direction f) {
        s.set(x, 1, z, Blocks.GRINDSTONE.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
        s.set(x + dx, 1, z + dz, Blocks.SMITHING_TABLE.defaultBlockState());
        s.set(x + 2 * dx, 1, z + 2 * dz, Blocks.STONECUTTER.defaultBlockState());
        for (int i = 0; i < 3; i++) s.set(x + i * dx, 2, z + i * dz, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, f).setValue(TrapDoorBlock.OPEN, true));
    }
    /** A bunk: a bed on the floor, a top slab frame, a second bed on it, a ladder at the foot side when there is room. */
    static void bunk(Plot s, int x, int z, Direction head, DyeColor c) {
        s.bed(x, 1, z, head, c);
        s.set(x, 2, z, slab(Blocks.SPRUCE_SLAB, true)); s.set(x + head.getStepX(), 2, z + head.getStepZ(), slab(Blocks.SPRUCE_SLAB, true));
        s.bed(x, 3, z, head, c);
    }
    /** A locker: a chest with a barrel on top. */
    static void locker(Plot s, int x, int z, Direction f) { s.chest(x, 1, z, f, null); s.set(x, 2, z, barrel()); }

    // ------------------------------------------------------------------ the houses
    /**
     * The furniture of one of Stonehaven's buildings by kind (CityPlan.SMALL, MEDIUM, LARGE, TOWN, SHOP, INN), after its
     * shell is built. `job` is the house's work block. Returns the number of beds.
     */
    static int furnish(Plot s, int w, int d, int h, int kind, int idx, int style, BlockState job, String trade) {
        Block[] st = CityBuilder.STYLES[style];
        BlockState wallB = st[0] == Blocks.STONE_BRICKS ? Blocks.OAK_PLANKS.defaultBlockState() : st[0].defaultBlockState();
        DyeColor c1 = BED[idx % BED.length], c2 = BED[(idx + 3) % BED.length];
        int beds = 0;
        switch (kind) {
            case CityPlan.SMALL -> {   // one room: kitchen corner, bed, table, chest
                s.set(1, 1, 1, Blocks.CRAFTING_TABLE.defaultBlockState()); pot(s, 1, 2, 1, idx);
                s.set(4, 1, 1, facing(Blocks.FURNACE, Direction.WEST));
                s.set(4, 1, 2, job);
                s.set(4, 1, 3, barrel());
                s.chest(4, 1, 4, Direction.WEST, null);
                s.bed(1, 1, 3, Direction.SOUTH, c1); beds = 1;
                table(s, 2, 1, 4); chair(s, 3, 1, 4, Direction.EAST);
                s.set(2, 1, 2, carpet(c2)); s.set(3, 1, 2, carpet(c2)); s.set(2, 1, 3, carpet(c2));
                curtain(s, 2, 3, 1, Direction.SOUTH, c1);
                WarBuild.room(false, "small-house-" + idx, s, 1, 1, 1, w - 2, h - 1, d - 2);
            }
            case CityPlan.MEDIUM -> {   // a living room with the kitchen in front, a bedroom behind
                s.fill(1, 1, 4, w - 2, h - 1, 4, wallB);
                s.door(5, 1, 4, st[5], Direction.NORTH, false);
                s.set(1, 1, 1, facing(Blocks.FURNACE, Direction.EAST)); s.set(1, 1, 2, barrel()); s.set(1, 1, 3, Blocks.CRAFTING_TABLE.defaultBlockState());
                s.set(2, 1, 1, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
                table(s, 3, 1, 2); chair(s, 3, 1, 3, Direction.SOUTH);
                s.fill(6, 1, 2, 7, 1, 3, carpet(c2));
                s.set(8, 1, 1, Blocks.BOOKSHELF.defaultBlockState()); s.set(8, 2, 1, Blocks.BOOKSHELF.defaultBlockState());
                s.set(8, 1, 3, job); chair(s, 8, 1, 2, Direction.EAST);
                hang(s, 3, h - 1, 2); hang(s, 7, h - 1, 2);
                curtain(s, 1, 3, 1, Direction.SOUTH, c1); curtain(s, 3, 3, 1, Direction.SOUTH, c1);
                s.bed(1, 1, 5, Direction.SOUTH, c1); s.bed(3, 1, 5, Direction.SOUTH, c2); beds = 2;
                s.chest(2, 1, 6, Direction.NORTH, null);
                s.set(7, 1, 6, barrel()); s.set(8, 1, 6, Blocks.BOOKSHELF.defaultBlockState()); pot(s, 8, 1, 5, idx);
                s.fill(5, 1, 5, 6, 1, 6, carpet(c1));
                hang(s, 5, h - 1, 5);
                curtain(s, 6, 3, 6, Direction.NORTH, c2);
                WarBuild.room(false, "house-" + idx, s, 1, 1, 1, w - 2, h - 1, d - 2);
            }
            case CityPlan.LARGE -> {   // living room with a fireplace, a kitchen and a bedroom behind
                s.fill(1, 1, 5, w - 2, h - 1, 5, wallB);
                s.fill(6, 1, 6, 6, h - 1, d - 2, wallB);
                s.door(3, 1, 5, st[5], Direction.NORTH, false); s.door(8, 1, 5, st[5], Direction.NORTH, true);
                // the fireplace on the west wall
                s.set(1, 1, 1, Blocks.BRICKS.defaultBlockState()); s.set(1, 1, 3, Blocks.BRICKS.defaultBlockState());
                s.fill(1, 2, 1, 1, h - 1, 3, Blocks.BRICKS.defaultBlockState());
                s.set(1, 1, 2, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, false));
                chair(s, 3, 1, 1, Direction.EAST); chair(s, 3, 1, 3, Direction.EAST);
                s.set(2, 1, 2, carpet(DyeColor.RED)); s.set(3, 1, 2, carpet(DyeColor.RED)); s.set(4, 1, 2, carpet(DyeColor.RED));
                table(s, 9, 1, 2); chair(s, 8, 1, 2, Direction.WEST); chair(s, 10, 1, 2, Direction.EAST);
                s.set(9, 1, 4, Blocks.BOOKSHELF.defaultBlockState()); s.set(10, 1, 4, Blocks.BOOKSHELF.defaultBlockState());
                s.set(9, 2, 4, Blocks.BOOKSHELF.defaultBlockState()); s.set(10, 2, 4, Blocks.BOOKSHELF.defaultBlockState());
                pot(s, 9, 3, 4, idx); pot(s, 10, 3, 4, idx + 2);
                hang(s, 3, h - 1, 2); hang(s, 9, h - 1, 2);
                curtain(s, 4, 3, 1, Direction.SOUTH, c1); curtain(s, 10, 3, 1, Direction.SOUTH, c1);
                // the kitchen (west, behind)
                s.set(1, 1, 6, facing(Blocks.FURNACE, Direction.EAST)); s.set(1, 1, 7, facing(Blocks.SMOKER, Direction.EAST)); s.set(1, 1, 8, barrel());
                s.set(2, 1, 8, Blocks.CRAFTING_TABLE.defaultBlockState()); s.set(4, 1, 8, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
                table(s, 5, 1, 7); chair(s, 4, 1, 7, Direction.WEST);
                hang(s, 3, h - 1, 7);
                // the bedroom (east, behind)
                s.bed(7, 1, 7, Direction.SOUTH, c1); s.bed(10, 1, 7, Direction.SOUTH, c2); beds = 2;
                s.chest(8, 1, 8, Direction.NORTH, null); s.set(9, 1, 8, job);
                s.set(8, 1, 7, carpet(c2)); s.set(9, 1, 7, carpet(c2));
                curtain(s, 9, 3, 8, Direction.NORTH, c1);
                hang(s, 9, h - 1, 6);
                WarBuild.room(false, "large-house-" + idx, s, 1, 1, 1, w - 2, h - 1, d - 2);
            }
            case CityPlan.TOWN, CityPlan.SHOP -> {
                boolean tall = h >= 8;
                if (kind == CityPlan.SHOP) shopFloor(s, w, d, tall ? 4 : h, idx, job, c1, c2);
                else {
                    s.set(1, 1, 1, Blocks.CRAFTING_TABLE.defaultBlockState()); s.set(1, 1, 2, facing(Blocks.FURNACE, Direction.EAST)); s.set(1, 1, 3, barrel());
                    s.set(1, 1, 4, job); s.chest(1, 1, 5, Direction.EAST, null);
                    table(s, 3, 1, 4); chair(s, 3, 1, 5, Direction.SOUTH); chair(s, 2, 1, 4, Direction.WEST);
                    s.set(2, 1, 2, carpet(c2)); s.set(3, 1, 2, carpet(c2));
                    hang(s, 2, 3, 3);
                    curtain(s, 1, 3, 1, Direction.SOUTH, c1);
                }
                if (tall) {
                    upstairs(s, w, d, idx, c1, c2, wallB);
                    beds = 2;
                } else beds = kind == CityPlan.SHOP ? 1 : 0;
                WarBuild.room(false, (kind == CityPlan.SHOP ? "shop-" : "townhouse-") + idx, s, 1, 1, 1, w - 2, h - 1, d - 2);
            }
            case CityPlan.INN -> { inn(s, w, d, idx, trade); beds = 4; WarBuild.room(false, "inn-" + idx, s, 1, 1, 1, w - 2, 8, d - 2); }
            default -> {}
        }
        return beds;
    }

    /** The ground floor of a shop: a counter of barrels and slabs, goods, the trade's work block, a stool. */
    private static void shopFloor(Plot s, int w, int d, int h, int idx, BlockState job, DyeColor c1, DyeColor c2) {
        int last = w >= 10 ? w - 4 : w - 4;
        for (int x = 1; x <= last; x++) s.set(x, 1, 3, x % 2 == 1 ? barrel() : slab(Blocks.SPRUCE_SLAB, true));
        s.set(1, 2, 3, lantern(false));
        pot(s, 2, 2, 3, idx);
        s.set(1, 1, d - 2, job);
        s.chest(2, 1, d - 2, Direction.NORTH, null);
        if (w >= 10) {
            s.set(3, 1, d - 2, barrel()); s.set(3, 2, d - 2, barrel());
            s.set(4, 1, d - 2, Blocks.BOOKSHELF.defaultBlockState());
            s.bed(w - 2, 1, d - 3, Direction.SOUTH, c1);
            s.set(w - 3, 1, d - 2, Blocks.CRAFTING_TABLE.defaultBlockState());
            s.fill(w - 4, 1, 1, w - 3, 1, 2, carpet(c2));
            hang(s, 2, h - 1, 2); hang(s, w - 3, h - 1, 4); hang(s, 3, h - 1, d - 3);
        } else {
            s.set(3, 1, d - 2, barrel());
            chair(s, 1, 1, 4, Direction.WEST);
            s.set(3, 1, 1, carpet(c2)); s.set(2, 1, 1, carpet(c2));
            hang(s, 2, h - 1, 2);
        }
        curtain(s, 1, 3, 1, Direction.SOUTH, c1);
    }

    /** A townhouse's stairs (along the east wall) and its upstairs bedroom; the upper floor is at y 4. */
    private static void upstairs(Plot s, int w, int d, int idx, DyeColor c1, DyeColor c2, BlockState wallB) {
        int sx = w - 2;
        s.fill(1, 4, 1, w - 2, 4, d - 2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int i = 0; i < 4; i++) {
            s.set(sx, 1 + i, 2 + i, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH, false));
            for (int y = 1; y < 1 + i; y++) s.set(sx, y, 2 + i, Blocks.SPRUCE_PLANKS.defaultBlockState());
            if (i < 3) { s.air(sx, 4, 2 + i); s.air(sx, 5, 2 + i); }
        }
        s.set(sx - 1, 5, 2, Blocks.SPRUCE_FENCE.defaultBlockState()); s.set(sx - 1, 5, 3, Blocks.SPRUCE_FENCE.defaultBlockState()); s.set(sx, 5, 1, Blocks.SPRUCE_FENCE.defaultBlockState());
        // windows upstairs
        for (int x = 2; x <= w - 3; x += 2) { s.set(x, 6, 0, Blocks.GLASS_PANE.defaultBlockState()); s.set(x, 6, d - 1, Blocks.GLASS_PANE.defaultBlockState()); }
        s.set(0, 6, d / 2, Blocks.GLASS_PANE.defaultBlockState()); s.set(w - 1, 6, d / 2, Blocks.GLASS_PANE.defaultBlockState());
        // the bedroom
        s.bed(1, 5, d - 3, Direction.SOUTH, c1); s.bed(1, 5, 1, Direction.SOUTH, c2);
        s.chest(2, 5, d - 2, Direction.NORTH, null);
        s.set(3, 5, 1, Blocks.BOOKSHELF.defaultBlockState()); pot(s, 3, 6, 1, idx);
        s.fill(2, 5, 2, 3, 5, 3, carpet(c2));
        hang(s, 2, 7, 3);
        curtain(s, 3, 6, d - 2, Direction.NORTH, c1);
        // a band of beams at the upper floor outside
        Block log = CityBuilder.STYLES[0][4];
        for (int x = 0; x < w; x++) { s.set(x, 4, 0, log(log, Direction.Axis.X)); s.set(x, 4, d - 1, log(log, Direction.Axis.X)); }
    }

    static final String[][] INNS = {{"THE GOLDEN", "GOOSE", "inn"}, {"THE SLEEPING", "DRAGON", "inn"}, {"THE RED", "LION", "inn"}};

    /** An inn: the tavern room below (bar, tables, fireplace), guest rooms above (four beds, chests). 12 x 10, 9 high. */
    private static void inn(Plot s, int w, int d, int idx, String trade) {
        int sx = w - 2;
        s.fill(1, 5, 1, w - 2, 5, d - 2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int i = 0; i < 5; i++) {
            s.set(sx, 1 + i, 2 + i, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH, false));
            for (int y = 1; y < 1 + i; y++) s.set(sx, y, 2 + i, Blocks.SPRUCE_PLANKS.defaultBlockState());
            if (i < 4) { s.air(sx, 5, 2 + i); s.air(sx, 6, 2 + i); }
        }
        for (int z = 2; z <= 5; z++) s.set(sx - 1, 6, z, Blocks.SPRUCE_FENCE.defaultBlockState());
        s.set(sx, 6, 1, Blocks.SPRUCE_FENCE.defaultBlockState());
        // the bar along z 6, the barrels behind it, a brewing stand
        for (int x = 1; x <= 6; x++) s.set(x, 1, 6, x % 3 == 0 ? barrel() : slab(Blocks.SPRUCE_SLAB, true));
        for (int x = 1; x <= 6; x++) s.set(x, 1, 8, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.NORTH));
        s.set(2, 2, 8, Blocks.BREWING_STAND.defaultBlockState()); s.set(5, 2, 8, Blocks.BREWING_STAND.defaultBlockState());
        s.set(1, 2, 6, lantern(false));
        // tables
        for (int[] t : new int[][]{{2, 2}, {6, 2}}) { table(s, t[0], 1, t[1]); chair(s, t[0] - 1, 1, t[1], Direction.WEST); chair(s, t[0] + 1, 1, t[1], Direction.EAST); }
        // the fireplace at the back, east of the bar
        s.set(7, 1, 8, Blocks.BRICKS.defaultBlockState()); s.set(9, 1, 8, Blocks.BRICKS.defaultBlockState());
        s.fill(7, 2, 8, 9, 4, 8, Blocks.BRICKS.defaultBlockState());
        s.set(8, 1, 8, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, false));
        chair(s, 8, 1, 6, Direction.NORTH);
        hang(s, 4, 4, 3); hang(s, 8, 4, 3); hang(s, 4, 4, 7);
        s.wallBanner(4, 3, 1, Direction.SOUTH, DyeColor.RED, BannerPatterns.RHOMBUS_MIDDLE, DyeColor.YELLOW);
        // guest rooms upstairs
        for (int k = 0; k < 4; k++) { s.bed(1 + k * 2, 6, d - 3, Direction.SOUTH, BED[(idx + k) % BED.length]); }
        s.chest(2, 6, d - 2, Direction.NORTH, null); s.chest(4, 6, d - 2, Direction.NORTH, null); s.chest(6, 6, d - 2, Direction.NORTH, null);
        s.fill(1, 6, 4, 8, 6, 5, carpet(DyeColor.RED));
        s.set(1, 6, 1, Blocks.BOOKSHELF.defaultBlockState()); s.set(2, 6, 1, Blocks.BOOKSHELF.defaultBlockState());
        table(s, 5, 6, 2); chair(s, 4, 6, 2, Direction.WEST);
        hang(s, 3, 8, 3); hang(s, 7, 8, 3); hang(s, 4, 8, 6);
        for (int x = 2; x <= w - 3; x += 3) { s.set(x, 7, 0, Blocks.GLASS_PANE.defaultBlockState()); s.set(x, 7, d - 1, Blocks.GLASS_PANE.defaultBlockState()); }
        Block log = CityBuilder.STYLES[0][4];
        for (int x = 0; x < w; x++) { s.set(x, 5, 0, log(log, Direction.Axis.X)); s.set(x, 5, d - 1, log(log, Direction.Axis.X)); }
        String[] n = INNS[idx % INNS.length];
        s.wallSign(w / 2 + 1, 3, -1, Direction.NORTH, Blocks.OAK_WALL_SIGN, DyeColor.BLACK, false, n[0], n[1], n[2]);
    }

    // ------------------------------------------------------------------ towers
    /**
     * A guard room in a tower's floor (inside x1..x2, z1..z2 at floor y), furniture in the corners only (the ladder, the
     * doors and the passages are in the middles of the sides): barrels of arrows, a chest, a table with a stool, a rack.
     */
    static void guardRoom(Plot p, int x1, int z1, int x2, int z2, int y, boolean base) {
        p.set(x1, y, z1, barrel()); p.set(x1 + 1, y, z1, barrel());
        p.chest(x2, y, z1, Direction.SOUTH, be -> be.setItem(0, new ItemStack(Items.ARROW, 32)));
        p.set(x2 - 1, y, z1, base ? Blocks.CRAFTING_TABLE.defaultBlockState() : Blocks.FLETCHING_TABLE.defaultBlockState());
        table(p, x1, y, z2); p.set(x1 + 1, y, z2, stairs(Blocks.OAK_STAIRS, Direction.EAST, false));
        p.set(x2, y, z2, Blocks.SPRUCE_FENCE.defaultBlockState()); p.set(x2, y + 1, z2, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH).setValue(TrapDoorBlock.OPEN, true));
        p.set(x2 - 1, y, z2, Blocks.HAY_BLOCK.defaultBlockState());
    }
}
