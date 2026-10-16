package ethan.warmachines;

import ethan.warmachines.entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;

import static ethan.warmachines.Plot.*;

/**
 * War phase 10: Fort Iron, the army's base (SPEC-10), in its own frame: centre (0, 0), local -z the front (toward the city),
 * x -75..75, z -100..100. A concrete wall 8 high and 3 thick with 6 watchtowers; the main gate (open, 17 wide, in front of
 * the big tank's hangar) and a rear service gate; the runway (black, dashed white centre line, numbers, blue edge lights)
 * along the east side with a taxiway and 5 hangars of 2 jets each; the control tower; the command centre (radar wall of
 * maps, the LAUNCH WAR console with the red and blue buttons and the status sign); the captain's gold helipad; 10 helipads
 * with gunships; parade ground with flag poles; howitzer pits; tank yard; barracks, mess hall, armory, motor pool, medical
 * tent, workshop; and the army.
 */
final class BaseBuilder {
    private BaseBuilder() {}

    static final int HX = 75, HZ = 100, WALL_H = 8;
    static final int GATE_X1 = -48, GATE_X2 = -32, RUN_GAP_X1 = 53, RUN_GAP_X2 = 67, REAR_X1 = -52, REAR_X2 = -46;
    static final int RUN_X1 = 55, RUN_X2 = 67, RUN_Z1 = -92, RUN_Z2 = 86;
    static final int[] HANGAR_Z = {-90, -58, -26, 6, 38};
    static final int[][] TOWERS = {{-72, -97}, {72, -97}, {-72, 97}, {72, 97}, {-72, -24}, {72, -24}};
    static final int[][] PADS = new int[10][];
    static {
        for (int i = 0; i < 10; i++) PADS[i] = new int[]{i < 5 ? -18 : 6, -20 + (i % 5) * 21};   // corner x, z of each 15 x 15 pad
    }
    static final int[][] PITS = {{5, -95}, {13, -95}, {5, -86}, {13, -86}};   // 7 x 7 howitzer pits (corner)

    static BlockState GRAY = conc(DyeColor.GRAY), LGRAY = conc(DyeColor.LIGHT_GRAY), WHITE = conc(DyeColor.WHITE), BLACK = conc(DyeColor.BLACK),
            YELLOW = conc(DyeColor.YELLOW), SMOOTH = Blocks.SMOOTH_STONE.defaultBlockState();
    static final Mix SANDBAG = Mix.of(terracotta(DyeColor.BROWN), terracotta(DyeColor.BROWN), 0, Blocks.PACKED_MUD.defaultBlockState(), 0.2);

    static void build(Plot p) {
        p.then(() -> WarBuild.log("base: paving and the wall"));
        WarBuild.job(() -> ground(p));
        WarBuild.job(() -> wall(p));
        WarBuild.job(() -> { for (int[] t : TOWERS) watchtower(p, t[0], t[1]); gates(p); });
        WarBuild.job(() -> { runway(p); p.then(() -> WarBuild.log("base: runway and taxiway")); });
        WarBuild.job(() -> { for (int i = 0; i < HANGAR_Z.length; i++) hangar(p, HANGAR_Z[i], i + 1); controlTower(p); });
        WarBuild.job(() -> { megaHangar(p); fuelDepot(p); });
        WarBuild.job(() -> { commandCentre(p); armory(p); captainPad(p); });
        WarBuild.job(() -> { for (int i = 0; i < PADS.length; i++) helipad(p, PADS[i][0], PADS[i][1], i + 1); parade(p); for (int[] q : PITS) pit(p, q[0], q[1]); });
        WarBuild.job(() -> { tankYard(p); barracks(p); messHall(p); });
        WarBuild.job(() -> { motorPool(p); medicalTent(p); workshop(p); lamps(p); });
        WarBuild.job(() -> insides(p));
        // the places the war uses
        WarBuild.site("basegate", p.pos(-40, 1, -103));
        WarBuild.site("basegate", p.pos(-49, 1, 103));
    }

    // ------------------------------------------------------------------ ground: roads and aprons
    private static boolean road(int x, int z) {
        if (z >= -97 && z <= -91 && x >= -72 && x <= 53) return true;                // the front apron
        if (x >= -25 && x <= -20 && z >= -97 && z <= 97) return true;                // the main street
        if (x >= 21 && x <= 24 && z >= -97 && z <= 97) return true;                  // east street (behind the hangars)
        if (z >= -60 && z <= -57 && x >= -25 && x <= 25) return true;                // past the command centre's door
        if (z >= -24 && z <= -21 && x >= -25 && x <= 25) return true;
        if (z >= 29 && z <= 31 && x >= -72 && x <= -20) return true;                 // into the motor pool
        if (z >= 81 && z <= 83 && x >= -72 && x <= 25) return true;                  // along the back
        return x >= REAR_X1 && x <= REAR_X2 && z >= 80 && z <= 97;                   // to the rear gate
    }
    private static void ground(Plot p) {
        for (int x = -72; x <= 72; x++) for (int z = -97; z <= 97; z++) {
            if (road(x, z)) p.set(x, 0, z, GRAY);
        }
        // white edge lines on the main street, yellow down the middle of the front apron
        for (int z = -90; z <= 97; z++) if (Math.floorMod(z, 6) < 3) p.set(-22, 0, z, WHITE);
        for (int x = -72; x <= 53; x++) if (Math.floorMod(x, 6) < 3 && (x < -55 || x > -26)) p.set(x, 0, -94, YELLOW);
    }

    // ------------------------------------------------------------------ the wall, the towers, the gates
    private static boolean gap(int x, int z) {
        if (z < 0 && x >= GATE_X1 && x <= GATE_X2) return true;
        if (z < 0 && x >= RUN_GAP_X1 && x <= RUN_GAP_X2) return true;
        return z > 0 && x >= REAR_X1 && x <= REAR_X2;
    }
    private static void wall(Plot p) {
        for (int x = -HX; x <= HX; x++) for (int z = -HZ; z <= HZ; z++) {
            if (Math.abs(x) <= HX - 3 && Math.abs(z) <= HZ - 3) continue;
            if (gap(x, z)) { p.set(x, 0, z, GRAY); continue; }
            boolean outer = Math.abs(x) == HX || Math.abs(z) == HZ;
            for (int y = -2; y <= WALL_H - 1; y++) p.set(x, y, z, y <= 0 ? GRAY : y == WALL_H - 1 ? SMOOTH : (y == 4 ? GRAY : LGRAY));
            if (outer) {
                p.set(x, WALL_H, z, LGRAY);
                int t = Math.abs(z) == HZ ? x : z;
                p.set(x, WALL_H + 1, z, Math.floorMod(t, 12) == 6 ? lantern(false) : Math.floorMod(t, 2) == 0 ? LGRAY : Blocks.IRON_BARS.defaultBlockState());
            }
        }
        // the gaps' ends: a gray pillar each side
        for (int[] g : new int[][]{{RUN_GAP_X1 - 1, -1}, {RUN_GAP_X2 + 1, -1}}) for (int z = -HZ; z <= -HZ + 2; z++) p.fill(g[0], 1, z, g[0], WALL_H + 1, z, GRAY);
        p.then(() -> WarBuild.log("base: the wall"));
    }

    private static void watchtower(Plot p, int cx, int cz) {
        int sx = cx > 0 ? 1 : cx < 0 ? -1 : 0, sz = cz > 0 ? 1 : cz < 0 ? -1 : 0;
        for (int x = cx - 3; x <= cx + 3; x++) for (int z = cz - 3; z <= cz + 3; z++) {
            for (int y = -2; y <= WALL_H; y++) p.set(x, y, z, y == WALL_H ? SMOOTH : y <= 0 || y == 4 ? GRAY : LGRAY);
            for (int y = WALL_H + 1; y <= 12; y++) p.air(x, y, z);
            boolean edge = x == cx - 3 || x == cx + 3 || z == cz - 3 || z == cz + 3;
            if (edge) { p.set(x, WALL_H + 1, z, SANDBAG.at(p.wx(x, z), 0, p.wz(x, z))); p.set(x, WALL_H + 2, z, slab(Blocks.SMOOTH_SANDSTONE_SLAB, false)); }
        }
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) for (int y = WALL_H + 1; y <= 12; y++) p.set(cx + c[0], y, cz + c[1], log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
        for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) {
            boolean rim = x == cx - 4 || x == cx + 4 || z == cz - 4 || z == cz + 4;
            p.set(x, 13, z, rim ? slab(Blocks.DARK_OAK_SLAB, false) : Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        p.set(cx, 12, cz, lantern(true));
        // a searchlight (a block of sea lantern on a post) and a ladder up the inner face
        p.set(cx + sx * 2, WALL_H + 1, cz + sz * 2 + (sz == 0 ? 2 : 0), Blocks.SEA_LANTERN.defaultBlockState());
        if (sz != 0) {
            int lz = cz - sz * 4;
            Direction f = sz > 0 ? Direction.NORTH : Direction.SOUTH;
            for (int y = 1; y <= WALL_H + 1; y++) p.set(cx, y, lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, f));
            p.air(cx, WALL_H + 1, cz - sz * 3); p.air(cx, WALL_H + 2, cz - sz * 3);
        } else {
            int lx = cx - sx * 4;
            Direction f = sx > 0 ? Direction.WEST : Direction.EAST;
            for (int y = 1; y <= WALL_H + 1; y++) p.set(lx, y, cz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, f));
            p.air(cx - sx * 3, WALL_H + 1, cz); p.air(cx - sx * 3, WALL_H + 2, cz);
        }
    }

    private static void gates(Plot p) {
        // main gate: two posts 12 high with hazard stripes and a beam carrying the name; open, 17 wide
        for (int[] g : new int[][]{{GATE_X1 - 4, GATE_X1 - 1}, {GATE_X2 + 1, GATE_X2 + 4}}) {
            for (int x = g[0]; x <= g[1]; x++) for (int z = -101; z <= -96; z++) for (int y = -2; y <= 12; y++)
                p.set(x, y, z, y <= 0 ? GRAY : y <= 2 ? (Math.floorMod(x + y + z, 2) == 0 ? YELLOW : BLACK) : y == 12 ? SMOOTH : LGRAY);
            p.set((g[0] + g[1]) / 2, 13, -101, lantern(false)); p.set((g[0] + g[1]) / 2, 13, -96, lantern(false));
        }
        for (int x = GATE_X1; x <= GATE_X2; x++) { p.set(x, 11, -99, GRAY); p.set(x, 12, -99, LGRAY); p.set(x, 10, -99, slab(Blocks.SMOOTH_STONE_SLAB, true)); }
        p.wallSign(-41, 11, -100, Direction.NORTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "FORT", "IRON", "");
        p.wallSign(-40, 11, -100, Direction.NORTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "ARMY", "BASE", "");
        p.wallSign(-39, 11, -100, Direction.NORTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "FORT", "IRON", "");
        p.wallSign(-40, 11, -98, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "FORT IRON", "", "");
        for (int x : new int[]{GATE_X1 - 3, GATE_X2 + 3}) p.wallBanner(x, 9, -102, Direction.NORTH, DyeColor.GREEN, BannerPatterns.STRIPE_CENTER, DyeColor.YELLOW, BannerPatterns.BORDER, DyeColor.BLACK);
        // the guard house inside, west of the gate: 9 x 6, a door on its south side, windows on the gate and the apron
        int gx1 = GATE_X1 - 13, gx2 = GATE_X1 - 5, gz1 = -96, gz2 = -91;
        p.fill(gx1, 0, gz1, gx2, 0, gz2, SMOOTH);
        p.fill(gx1 + 1, 1, gz1 + 1, gx2 - 1, 3, gz2 - 1, AIR);
        for (int y = 1; y <= 3; y++) p.walls(gx1, y, gz1, gx2, y, gz2, y == 1 ? GRAY : LGRAY);
        p.fill(gx1 - 1, 4, gz1 - 1, gx2 + 1, 4, gz2 + 1, slab(Blocks.SMOOTH_STONE_SLAB, false));
        p.fill(gx1, 4, gz1, gx2, 4, gz2, GRAY);
        for (int x = gx1 + 1; x <= gx2 - 1; x++) if (x != gx1 + 4) { p.set(x, 2, gz2, Blocks.GLASS_PANE.defaultBlockState()); }
        p.set(gx2, 2, gz1 + 2, Blocks.GLASS_PANE.defaultBlockState()); p.set(gx2, 2, gz1 + 3, Blocks.GLASS_PANE.defaultBlockState());
        p.set(gx1, 2, gz1 + 2, Blocks.GLASS_PANE.defaultBlockState()); p.set(gx1, 2, gz1 + 3, Blocks.GLASS_PANE.defaultBlockState());
        p.door(gx1 + 4, 1, gz2, Blocks.SPRUCE_DOOR, Direction.SOUTH, false);
        p.set(gx1 + 4, 3, gz2 + 1, lantern(false).setValue(LanternBlock.HANGING, true));
        p.wallSign(gx1 + 5, 3, gz2 + 1, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "GUARD", "HOUSE", "");
        // inside: the duty desk with the log book, the gate buttons, a chair, a locker, a coffee corner, a bunk
        p.set(gx2 - 1, 1, gz1 + 1, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.WEST));
        p.set(gx2 - 1, 1, gz1 + 2, slab(Blocks.DARK_OAK_SLAB, true)); p.set(gx2 - 1, 1, gz1 + 3, slab(Blocks.DARK_OAK_SLAB, true));
        p.set(gx2 - 2, 1, gz1 + 2, stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST, false));
        p.set(gx2 - 1, 2, gz1 + 3, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR));
        p.set(gx2 - 1, 2, gz1 + 2, Blocks.POLISHED_BLACKSTONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR));
        p.wallSign(gx2 - 1, 3, gz1 + 1, Direction.SOUTH, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "GATE", "open", "", "post 1");
        p.chest(gx1 + 1, 1, gz1 + 1, Direction.SOUTH, be -> { be.setItem(0, new ItemStack(ModItems.PISTOL)); be.setItem(1, new ItemStack(ModItems.BULLET, 32)); });
        p.set(gx1 + 1, 2, gz1 + 1, Interiors.barrel());
        p.set(gx1 + 2, 1, gz1 + 1, Blocks.SMOKER.defaultBlockState()); Interiors.pot(p, gx1 + 3, 1, gz1 + 1, 2);
        p.bed(gx1 + 1, 1, gz1 + 3, Direction.SOUTH, DyeColor.GREEN);
        p.fill(gx1 + 3, 1, gz1 + 2, gx1 + 5, 1, gz1 + 3, carpet(DyeColor.GREEN));
        p.set(gx1 + 4, 3, gz1 + 2, lantern(true));
        WarBuild.room(true, "guard-house", p, gx1 + 1, 1, gz1 + 1, gx2 - 1, 3, gz2 - 1);
        // rear service gate: posts with stripes, open
        for (int x : new int[]{REAR_X1 - 2, REAR_X1 - 1, REAR_X2 + 1, REAR_X2 + 2}) for (int z = 97; z <= 100; z++) for (int y = 1; y <= 10; y++)
            p.set(x, y, z, y <= 2 ? (Math.floorMod(x + y + z, 2) == 0 ? YELLOW : BLACK) : y == 10 ? SMOOTH : LGRAY);
        p.wallSign(-49, 7, 97, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "SERVICE", "GATE", "");
        for (int x = REAR_X1; x <= REAR_X2; x++) for (int z = 98; z <= 100; z++) { p.set(x, 0, z, GRAY); p.set(x, 9, z, GRAY); p.set(x, 10, z, LGRAY); }
        p.wallSign(-49, 9, 97, Direction.NORTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "FORT IRON", "", "");
    }

    // ------------------------------------------------------------------ the runway, taxiway, hangars, control tower
    private static void runway(Plot p) {
        for (int z = RUN_Z1 - 6; z <= RUN_Z2 + 4; z++) for (int x = 45; x <= 69; x++) {
            if (z < -97 && (x < RUN_GAP_X1 || x > RUN_GAP_X2)) continue;
            if (z > 97) continue;
            boolean run = x >= RUN_X1 && x <= RUN_X2 && z >= RUN_Z1 && z <= RUN_Z2;
            BlockState s;
            if (run) {
                boolean edge = x == RUN_X1 || x == RUN_X2, centre = x == 61 && Math.floorMod(z, 10) < 5 && z > RUN_Z1 + 12 && z < RUN_Z2 - 12;
                boolean keys = (z >= RUN_Z1 + 1 && z <= RUN_Z1 + 6 || z <= RUN_Z2 - 1 && z >= RUN_Z2 - 6) && (x - RUN_X1) % 3 != 0 && x != 61;
                s = edge || centre || keys ? WHITE : BLACK;
            } else if (x >= 45 && x <= 52) {
                s = x == 49 && z >= RUN_Z1 && z <= 70 ? YELLOW : GRAY;
            } else if (z >= RUN_Z1 && z <= RUN_Z2 || z < RUN_Z1 && x >= RUN_GAP_X1) s = GRAY;
            else continue;
            p.set(x, 0, z, s);
        }
        // links from the taxiway onto the runway at both ends
        for (int z = RUN_Z1; z <= RUN_Z1 + 5; z++) for (int x = 45; x <= 54; x++) p.set(x, 0, z, GRAY);
        for (int z = 64; z <= 70; z++) for (int x = 45; x <= 54; x++) p.set(x, 0, z, GRAY);
        for (int x = 49; x <= 54; x++) { p.set(x, 0, RUN_Z1 + 2, YELLOW); p.set(x, 0, 67, YELLOW); }
        // the numbers: 36 at the north end (planes leave toward the city), 18 at the south end
        p.flatText("36", 58, 0, RUN_Z1 + 9, WHITE, 1, Direction.SOUTH);   // read by a pilot landing from this end
        p.flatText("18", 58, 0, RUN_Z2 - 13, WHITE, 1);
        // blue edge lights (soul lanterns) every 6 blocks, both sides
        for (int z = RUN_Z1; z <= RUN_Z2; z += 6) { p.set(RUN_X1 - 1, 1, z, soulLantern(false)); p.set(RUN_X2 + 1, 1, z, soulLantern(false)); }
        for (int x = RUN_X1; x <= RUN_X2; x += 2) { p.set(x, 1, RUN_Z2 + 2, soulLantern(false)); }
        // a wind sock
        p.fill(70, 1, 40, 70, 4, 40, Blocks.IRON_BARS.defaultBlockState());
        p.set(70, 5, 40, wool(DyeColor.ORANGE)); p.set(70, 5, 41, wool(DyeColor.WHITE)); p.set(70, 5, 42, wool(DyeColor.ORANGE));
    }

    /** A rounded (Quonset) hangar x 26..45, z z0..z0+27, open toward +x, 12 high; two jets go in later. */
    private static void hangar(Plot p, int z0, int number) {
        int x1 = 25, x2 = 44, W = 28;
        double c = (W - 1) / 2.0, rx = W / 2.0, ry = 12.5;
        for (int dz = 0; dz < W; dz++) for (int y = 1; y <= 13; y++) {
            boolean in = inArch(dz - c, y, rx, ry);
            if (!in) continue;
            boolean shell = !inArch(dz - c - 1, y, rx, ry) || !inArch(dz - c + 1, y, rx, ry) || !inArch(dz - c, y + 1, rx, ry);
            for (int x = x1; x <= x2; x++) {
                if (x == x1) { p.set(x, y, z0 + dz, shell ? GRAY : (y >= 4 && y <= 5 && dz % 5 == 2 ? Blocks.GLASS_PANE.defaultBlockState() : LGRAY)); continue; }
                if (shell) p.set(x, y, z0 + dz, (x - x1) % 5 == 0 || x == x2 ? GRAY : LGRAY);
                else p.air(x, y, z0 + dz);
            }
        }
        p.fill(x1, 0, z0, x2, 0, z0 + W - 1, SMOOTH);
        for (int x = x1 + 1; x <= x2; x++) { p.set(x, 0, z0 + 6, YELLOW); p.set(x, 0, z0 + W - 7, YELLOW); }
        for (int dz = 2; dz < W - 2; dz++) p.set(x2 - 1, 0, z0 + dz, Math.floorMod(dz, 2) == 0 ? YELLOW : BLACK);
        for (int x = x1 + 3; x <= x2 - 2; x += 5) { int top = archTop(13.5 - c, rx, ry); for (int y = top - 2; y < top; y++) p.set(x, y, z0 + 13, Blocks.IRON_CHAIN.defaultBlockState()); p.set(x, top - 3, z0 + 13, lantern(true)); p.set(x, top - 3, z0 + 14, lantern(true)); }
        // the back: workbench, tool chest, barrels, an anvil
        p.set(x1 + 1, 1, z0 + 3, Blocks.CRAFTING_TABLE.defaultBlockState());
        p.chest(x1 + 1, 1, z0 + 4, Direction.EAST, be -> { be.setItem(0, new ItemStack(ModItems.BULLET, 64)); be.setItem(1, new ItemStack(Items.IRON_INGOT, 16)); });
        p.set(x1 + 1, 1, z0 + 5, facing(Blocks.ANVIL, Direction.NORTH));
        for (int dz = W - 6; dz <= W - 4; dz++) { p.set(x1 + 1, 1, z0 + dz, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)); }
        p.set(x1 + 1, 2, z0 + W - 5, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        p.wallSign(x1 + 1, 4, z0 + 13, Direction.EAST, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "HANGAR " + number, "2 fighter jets");
        // the number on the apron
        p.flatText(String.valueOf(number), 46, 0, z0 + 12, YELLOW, 1, Direction.WEST);   // read from the taxiway, facing the hangar
    }
    static boolean inArch(double d, int y, double rx, double ry) { return y >= 1 && (d / rx) * (d / rx) + ((y - 0.5) / ry) * ((y - 0.5) / ry) <= 1.0; }
    static int archTop(double d, double rx, double ry) { int y = 1; while (inArch(d, y + 1, rx, ry)) y++; return y; }

    private static void controlTower(Plot p) {
        int x1 = 30, z1 = 72, x2 = 34, z2 = 76, cab = 24;
        p.fill(x1 - 1, 0, z1 - 1, x2 + 1, 0, z2 + 1, SMOOTH);
        p.walls(x1, 1, z1, x2, cab - 1, z2, LGRAY);
        p.fill(x1 + 1, 1, z1 + 1, x2 - 1, cab - 1, z2 - 1, AIR);
        for (int y = 1; y < cab; y++) { if (y % 6 == 0) { p.set(x1, y, z1, GRAY); p.set(x2, y, z1, GRAY); p.set(x1, y, z2, GRAY); p.set(x2, y, z2, GRAY); } }
        for (int y = 4; y < cab - 1; y += 5) { p.set(32, y, z1, Blocks.GLASS_PANE.defaultBlockState()); p.set(32, y, z2, Blocks.GLASS_PANE.defaultBlockState()); p.set(x2, y, 74, Blocks.GLASS_PANE.defaultBlockState()); }
        p.door(x1, 1, 74, Blocks.OAK_DOOR, Direction.WEST, false);
        for (int y = 1; y <= cab; y++) p.set(x1 + 1, y, z1 + 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        p.set(32, cab - 2, 74, lantern(true)); p.set(32, 12, 74, lantern(true));
        // the cab: 9 x 9, glass all round, consoles, a roof with the radar dish
        int a1 = 28, b1 = 70, a2 = 36, b2 = 78;
        p.fill(a1, cab, b1, a2, cab, b2, SMOOTH);
        p.air(x1 + 1, cab, z1 + 1);
        for (int x = a1; x <= a2; x++) for (int z = b1; z <= b2; z++) {
            boolean edge = x == a1 || x == a2 || z == b1 || z == b2, corner = (x == a1 || x == a2) && (z == b1 || z == b2);
            for (int y = cab + 1; y <= cab + 4; y++) {
                if (corner) p.set(x, y, z, GRAY);
                else if (edge) p.set(x, y, z, y == cab + 1 ? LGRAY : Blocks.GLASS_PANE.defaultBlockState());
                else p.air(x, y, z);
            }
        }
        for (int x = a1 - 1; x <= a2 + 1; x++) for (int z = b1 - 1; z <= b2 + 1; z++) {
            boolean rim = x == a1 - 1 || x == a2 + 1 || z == b1 - 1 || z == b2 + 1;
            p.set(x, cab + 5, z, rim ? slab(Blocks.SMOOTH_STONE_SLAB, false) : GRAY);
        }
        p.fill(a1 - 1, cab - 1, b1 - 1, a2 + 1, cab - 1, b2 + 1, slab(Blocks.SMOOTH_STONE_SLAB, true));
        for (int x = a1 + 1; x <= a2 - 1; x++) p.set(x, cab + 1, b1 + 1, x % 2 == 0 ? slab(Blocks.POLISHED_BLACKSTONE_SLAB, true) : Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH));
        for (int z = b1 + 2; z <= b2 - 1; z++) p.set(a2 - 1, cab + 1, z, z % 2 == 0 ? slab(Blocks.POLISHED_BLACKSTONE_SLAB, true) : Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        p.set(32, cab + 4, 74, lantern(true));
        p.wallSign(31, cab + 2, b2 - 1, Direction.NORTH, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "CONTROL", "TOWER", "runway 36", "wind light");
        // radar dish on a mast
        for (int y = cab + 6; y <= cab + 8; y++) p.set(32, y, 74, Blocks.IRON_BARS.defaultBlockState());
        p.set(32, cab + 9, 74, Blocks.IRON_BLOCK.defaultBlockState());
        for (int k = -2; k <= 2; k++) { p.set(32 + k, cab + 9 + (Math.abs(k) == 2 ? 1 : 0), 73, WHITE); p.set(32 + k, cab + 10 + (Math.abs(k) == 2 ? 1 : 0), 73, Math.abs(k) == 2 ? AIR : WHITE); }
        p.set(32, cab + 11, 73, WHITE);
        p.set(32, cab + 10, 74, Blocks.END_ROD.defaultBlockState());
        p.set(a1, cab + 6, b1, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true));
        p.then(() -> WarBuild.log("base: hangars and the control tower"));
    }

    // ------------------------------------------------------------------ the big tank's hangar and the fuel depot
    static final int MH_X1 = -55, MH_X2 = -26, MH_Z1 = -90, MH_Z2 = -47;
    private static void megaHangar(Plot p) {
        double c = (MH_X1 + MH_X2) / 2.0, rx = 15.5, ry = 18.5;
        for (int x = MH_X1; x <= MH_X2; x++) for (int y = 1; y <= 19; y++) {
            double d = x - c;
            if (!inArch(d, y, rx, ry)) continue;
            boolean shell = !inArch(d - 1, y, rx, ry) || !inArch(d + 1, y, rx, ry) || !inArch(d, y + 1, rx, ry);
            for (int z = MH_Z1; z <= MH_Z2; z++) {
                if (z == MH_Z2) { p.set(x, y, z, shell ? GRAY : (y >= 6 && y <= 7 && Math.floorMod(x, 4) == 1 ? Blocks.GLASS_PANE.defaultBlockState() : LGRAY)); continue; }
                if (z == MH_Z1 && !shell) {   // the door: open in the middle, the slid-back panels each side
                    p.set(x, y, z, Math.abs(d) > 9.5 ? (Math.floorMod(y, 4) == 0 ? GRAY : Blocks.IRON_BLOCK.defaultBlockState()) : AIR);
                    continue;
                }
                if (shell) p.set(x, y, z, (z - MH_Z1) % 6 == 0 || z == MH_Z1 ? GRAY : LGRAY);
                else p.air(x, y, z);
            }
        }
        p.fill(MH_X1, 0, MH_Z1, MH_X2, 0, MH_Z2, SMOOTH);
        for (int z = MH_Z1; z <= MH_Z2; z++) { p.set(-48, 0, z, YELLOW); p.set(-33, 0, z, YELLOW); }
        for (int x = -47; x <= -34; x++) if (Math.floorMod(x, 2) == 0) p.set(x, 0, MH_Z1 + 1, YELLOW);
        // lights down the middle
        for (int z = MH_Z1 + 4; z <= MH_Z2 - 3; z += 6) { int top = archTop(0.5, rx, ry); for (int y = top - 3; y < top; y++) p.set(-41, y, z, Blocks.IRON_CHAIN.defaultBlockState()); p.set(-41, top - 4, z, lantern(true)); }
        // shells, tools and a sign
        for (int z = MH_Z1 + 6; z <= MH_Z2 - 6; z += 4) {
            p.chest(MH_X1 + 4, 1, z, Direction.EAST, be -> { be.setItem(0, new ItemStack(ModItems.TANK_SHELL, 16)); be.setItem(1, new ItemStack(ModItems.TANK_SHELL, 16)); });
            p.set(MH_X1 + 4, 1, z + 1, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        }
        p.set(MH_X2 - 4, 1, MH_Z2 - 6, facing(Blocks.ANVIL, Direction.NORTH));
        p.set(MH_X2 - 4, 1, MH_Z2 - 8, Blocks.SMITHING_TABLE.defaultBlockState());
        p.set(MH_X2 - 4, 1, MH_Z2 - 10, Blocks.CRAFTING_TABLE.defaultBlockState());
        p.wallSign(-41, 5, MH_Z2 - 1, Direction.SOUTH, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "HEAVY TANK", "HANGAR", "2 small tanks", "docked inside");
        // the ramp to the gate: chevrons on the apron
        for (int z = -97; z <= MH_Z1 - 1; z++) for (int x = -47; x <= -34; x++) {
            int k = Math.abs(x - -40) + (z - -97);
            p.set(x, 0, z, Math.floorMod(k, 6) < 2 ? YELLOW : GRAY);
        }
    }

    private static void fuelDepot(Plot p) {
        int[][] tanks = {{-67, -84}, {-67, -72}, {-67, -60}};
        for (int[] t : tanks) {
            p.disc(t[0], t[1], 3.5, 0, Mix.of(SMOOTH));
            for (int y = 1; y <= 6; y++) p.ring(t[0], t[1], 2.6, 3.4, y, y, Mix.of(y == 3 ? conc(DyeColor.RED) : WHITE));
            p.disc(t[0], t[1], 2.4, 6, Mix.of(WHITE));
            p.disc(t[0], t[1], 2.4, 1, Mix.of(WHITE));
            p.fill(t[0] - 2, 2, t[1] - 2, t[0] + 2, 5, t[1] + 2, WHITE);
            p.disc(t[0], t[1], 3.4, 7, Mix.of(slab(Blocks.SMOOTH_STONE_SLAB, false)));
            for (int y = 1; y <= 7; y++) p.set(t[0] + 4, y, t[1], Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
            p.wallSign(t[0], 4, t[1] + 4, Direction.SOUTH, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "FUEL");
        }
        p.wallSign(-67, 4, -88, Direction.NORTH, Blocks.SPRUCE_WALL_SIGN, DyeColor.RED, false, "NO", "SMOKING");
        for (int z = -90; z <= -54; z++) { p.set(-71, 1, z, Blocks.IRON_BARS.defaultBlockState()); p.set(-62, 1, z, z == -72 ? AIR : Blocks.IRON_BARS.defaultBlockState()); }
        for (int x = -71; x <= -62; x++) { p.set(x, 1, -90, Blocks.IRON_BARS.defaultBlockState()); p.set(x, 1, -54, Blocks.IRON_BARS.defaultBlockState()); }
        p.fill(-71, 0, -90, -62, 0, -54, GRAY);
        p.then(() -> WarBuild.log("base: the heavy tank's hangar and the fuel depot"));
    }

    // ------------------------------------------------------------------ the command centre (with the war console)
    static final int CC_X1 = -19, CC_X2 = 8, CC_Z1 = -78, CC_Z2 = -61, DOOR_X = -6;
    private static void commandCentre(Plot p) {
        int top = 12;
        p.fill(CC_X1, 0, CC_Z1, CC_X2, 0, CC_Z2, Blocks.POLISHED_ANDESITE.defaultBlockState());
        p.fill(CC_X1 + 1, 1, CC_Z1 + 1, CC_X2 - 1, top - 1, CC_Z2 - 1, AIR);
        for (int y = 1; y <= top; y++) p.walls(CC_X1, y, CC_Z1, CC_X2, y, CC_Z2, y <= 1 || y == 6 || y == top ? GRAY : LGRAY);
        p.fill(CC_X1, top, CC_Z1, CC_X2, top, CC_Z2, GRAY);
        for (int x = CC_X1; x <= CC_X2; x++) for (int z = CC_Z1; z <= CC_Z2; z++) if (x == CC_X1 || x == CC_X2 || z == CC_Z1 || z == CC_Z2) p.set(x, top + 1, z, slab(Blocks.SMOOTH_STONE_SLAB, false));
        // dark windows in bands on both floors
        for (int x = CC_X1 + 2; x <= CC_X2 - 2; x++) if (Math.abs(x - DOOR_X) > 2) for (int y : new int[]{3, 4, 8, 9}) p.set(x, y, CC_Z2, Blocks.STAINED_GLASS_PANE.pick(DyeColor.GRAY).defaultBlockState());
        for (int z = CC_Z1 + 2; z <= CC_Z2 - 2; z++) for (int y : new int[]{3, 4, 8, 9}) { p.set(CC_X1, y, z, Blocks.STAINED_GLASS_PANE.pick(DyeColor.GRAY).defaultBlockState()); p.set(CC_X2, y, z, Blocks.STAINED_GLASS_PANE.pick(DyeColor.GRAY).defaultBlockState()); }
        // the entrance: double door, a canopy, the name
        p.door(DOOR_X, 1, CC_Z2, Blocks.SPRUCE_DOOR, Direction.SOUTH, false);
        p.door(DOOR_X + 1, 1, CC_Z2, Blocks.SPRUCE_DOOR, Direction.SOUTH, true);
        for (int x = DOOR_X - 2; x <= DOOR_X + 3; x++) for (int z = CC_Z2 + 1; z <= CC_Z2 + 2; z++) p.set(x, 4, z, slab(Blocks.SMOOTH_STONE_SLAB, false));
        p.set(DOOR_X - 2, 3, CC_Z2 + 2, Blocks.IRON_BARS.defaultBlockState()); p.set(DOOR_X + 3, 3, CC_Z2 + 2, Blocks.IRON_BARS.defaultBlockState());
        for (int y = 1; y <= 2; y++) { p.set(DOOR_X - 2, y, CC_Z2 + 2, Blocks.IRON_BARS.defaultBlockState()); p.set(DOOR_X + 3, y, CC_Z2 + 2, Blocks.IRON_BARS.defaultBlockState()); }
        p.set(DOOR_X, 3, CC_Z2 + 1, lantern(true)); p.set(DOOR_X + 1, 3, CC_Z2 + 1, lantern(true));
        p.wallSign(DOOR_X, 5, CC_Z2 + 1, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "COMMAND", "CENTRE", "");
        p.wallSign(DOOR_X + 1, 5, CC_Z2 + 1, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "FORT IRON", "", "");
        // the operations room (two floors high at the north end): radar wall, the dais with the console
        p.fill(CC_X1 + 1, 0, CC_Z1 + 1, CC_X2 - 1, 0, CC_Z2 - 1, Blocks.POLISHED_ANDESITE.defaultBlockState());
        p.fill(CC_X1 + 1, 0, CC_Z1 + 1, CC_X2 - 1, 0, CC_Z1 + 1, GRAY);
        // the mezzanine (second floor) over the south part
        p.fill(CC_X1 + 1, 6, CC_Z2 - 7, CC_X2 - 1, 6, CC_Z2 - 1, Blocks.SMOOTH_STONE.defaultBlockState());
        for (int x = CC_X1 + 1; x <= CC_X2 - 3; x++) p.set(x, 7, CC_Z2 - 7, Blocks.IRON_BARS.defaultBlockState());
        for (int i = 0; i < 5; i++) { p.set(CC_X2 - 1, 1 + i, CC_Z2 - 2 - i, stairs(Blocks.POLISHED_ANDESITE_STAIRS, Direction.NORTH, false)); p.set(CC_X2 - 2, 1 + i, CC_Z2 - 2 - i, stairs(Blocks.POLISHED_ANDESITE_STAIRS, Direction.NORTH, false)); }
        for (int i = 0; i < 5; i++) { p.air(CC_X2 - 1, 6, CC_Z2 - 2 - i); p.air(CC_X2 - 2, 6, CC_Z2 - 2 - i); }
        p.set(CC_X2 - 1, 6, CC_Z2 - 7, Blocks.SMOOTH_STONE.defaultBlockState()); p.set(CC_X2 - 2, 6, CC_Z2 - 7, Blocks.SMOOTH_STONE.defaultBlockState());
        // upstairs: the radio room and the general's office
        p.set(CC_X1 + 2, 7, CC_Z2 - 2, Blocks.JUKEBOX.defaultBlockState());
        for (int x = CC_X1 + 2; x <= CC_X1 + 7; x++) p.set(x, 7, CC_Z2 - 6, x % 2 == 0 ? Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH) : slab(Blocks.POLISHED_BLACKSTONE_SLAB, true));
        p.set(CC_X1 + 10, 7, CC_Z2 - 4, Blocks.DARK_OAK_PLANKS.defaultBlockState()); p.set(CC_X1 + 11, 7, CC_Z2 - 4, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        p.set(CC_X1 + 10, 7, CC_Z2 - 3, stairs(Blocks.DARK_OAK_STAIRS, Direction.NORTH, false));
        p.set(CC_X1 + 12, 7, CC_Z2 - 2, Blocks.BOOKSHELF.defaultBlockState()); p.set(CC_X1 + 13, 7, CC_Z2 - 2, Blocks.BOOKSHELF.defaultBlockState());
        p.bed(CC_X1 + 15, 7, CC_Z2 - 3, Direction.SOUTH, DyeColor.GREEN);
        p.set(-6, 11, CC_Z2 - 4, lantern(true)); p.set(-14, 11, CC_Z2 - 4, lantern(true)); p.set(2, 11, CC_Z2 - 4, lantern(true));
        // the map table under the mezzanine
        for (int x = -9; x <= -3; x++) for (int z = CC_Z2 - 5; z <= CC_Z2 - 4; z++) p.set(x, 1, z, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        for (int x = -9; x <= -3; x += 2) { p.set(x, 1, CC_Z2 - 6, stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH, false)); p.set(x, 1, CC_Z2 - 3, stairs(Blocks.DARK_OAK_STAIRS, Direction.NORTH, false)); }
        p.set(CC_X1 + 2, 1, CC_Z2 - 2, Blocks.CRAFTING_TABLE.defaultBlockState());
        for (int z = CC_Z1 + 3; z <= CC_Z2 - 3; z += 3) p.chest(CC_X1 + 1, 1, z, Direction.EAST, null);
        p.set(-12, 5, CC_Z2 - 6, lantern(true)); p.set(0, 5, CC_Z2 - 6, lantern(true));
        // the radar wall: 3 x 3 frames of maps on the north wall, top row at y 7
        int frX = -7, frY = 9;
        p.fill(frX - 2, frY - 3, CC_Z1, frX + 4, frY + 1, CC_Z1, BLACK);
        for (int x = frX - 1; x <= frX + 3; x++) p.set(x, frY + 2, CC_Z1, Blocks.SEA_LANTERN.defaultBlockState());
        BlockPos tl = p.pos(frX, frY, CC_Z1 + 1);
        Direction faceW = p.dir(Direction.SOUTH);
        WarBuild.site("radarwall", tl, faceW.getName());
        p.then(() -> radarFrames(tl, faceW));
        // the dais and the console
        int dz1 = CC_Z1 + 3, dz2 = CC_Z1 + 8;
        p.fill(-14, 1, dz1, 1, 1, dz2, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
        for (int x = -14; x <= 1; x++) p.set(x, 1, dz2 + 1, stairs(Blocks.POLISHED_BLACKSTONE_STAIRS, Direction.NORTH, false));
        // the panel: x -12..-1 at z dz1 - 1, 2 high, red part (west) and blue part (east) with the status sign between
        int pz = dz1 - 1;
        for (int x = -13; x <= 0; x++) for (int y = 1; y <= 4; y++) {
            BlockState s = y <= 1 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : x <= -9 ? conc(DyeColor.RED) : x >= -4 ? conc(DyeColor.BLUE) : BLACK;
            p.set(x, y, pz, s);
        }
        for (int x = -13; x <= 0; x++) p.set(x, 5, pz, slab(Blocks.POLISHED_BLACKSTONE_SLAB, false));
        for (int x = -13; x <= 0; x++) if (x != -11 && x != -2) p.set(x, 2, dz1, slab(Blocks.POLISHED_BLACKSTONE_SLAB, false));
        BlockState btn = Blocks.CRIMSON_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.SOUTH);
        p.set(-11, 3, dz1, btn);
        p.set(-2, 3, dz1, Blocks.WARPED_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.SOUTH));
        p.wallSign(-11, 4, dz1, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.RED, true, "", "LAUNCH WAR", "press the", "red button");
        p.wallSign(-2, 4, dz1, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.LIGHT_BLUE, true, "", "CALL OFF", "the war", "");
        p.wallSign(-6, 4, dz1, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.LIME, true, "STATUS", "PEACE", "", "");
        WarBuild.site("redbutton", p.pos(-11, 3, dz1));
        WarBuild.site("bluebutton", p.pos(-2, 3, dz1));
        WarBuild.site("statussign", p.pos(-6, 4, dz1));
        // chairs at the dais
        for (int x = -12; x <= 0; x += 3) p.set(x, 2, dz1 + 2, stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH, false));
        // two hanging lanterns either side of the dais (not in front of the radar wall)
        for (int lx : new int[]{-14, 1}) {
            p.set(lx, 8, dz1 + 3, lantern(true));
            for (int y = 9; y <= top - 1; y++) p.set(lx, y, dz1 + 3, Blocks.IRON_CHAIN.defaultBlockState());
        }
        // flags on the wall and the roof: an antenna, a small dish
        p.wallBanner(CC_X1 + 1, 8, CC_Z1 + 6, Direction.EAST, DyeColor.GREEN, BannerPatterns.STRIPE_CENTER, DyeColor.YELLOW, BannerPatterns.BORDER, DyeColor.BLACK);
        p.wallBanner(CC_X2 - 1, 8, CC_Z1 + 6, Direction.WEST, DyeColor.GREEN, BannerPatterns.STRIPE_CENTER, DyeColor.YELLOW, BannerPatterns.BORDER, DyeColor.BLACK);
        for (int y = top + 1; y <= top + 7; y++) p.set(CC_X2 - 3, y, CC_Z1 + 3, Blocks.IRON_BARS.defaultBlockState());
        p.set(CC_X2 - 3, top + 8, CC_Z1 + 3, Blocks.END_ROD.defaultBlockState());
        p.set(CC_X1 + 4, top + 1, CC_Z1 + 4, Blocks.IRON_BLOCK.defaultBlockState());
        p.set(CC_X1 + 4, top + 2, CC_Z1 + 4, WHITE); p.set(CC_X1 + 3, top + 3, CC_Z1 + 4, WHITE); p.set(CC_X1 + 5, top + 3, CC_Z1 + 4, WHITE); p.set(CC_X1 + 4, top + 3, CC_Z1 + 3, WHITE);
        // where Ethan arrives
        WarBuild.site("spawn", p.pos(DOOR_X, 1, CC_Z2 + 3));
        p.then(() -> WarBuild.log("base: the command centre"));
    }

    private static void radarFrames(BlockPos tl, Direction facing) {
        ServerLevel l = WarBuild.level();
        Direction right = facing.getCounterClockWise();
        var old = l.getEntitiesOfClass(ItemFrame.class, new net.minecraft.world.phys.AABB(tl).inflate(4));
        for (ItemFrame f : old) f.discard();
        int made = 0;
        for (int row = 0; row < 3; row++) for (int c = 0; c < 3; c++) {
            BlockPos at = tl.relative(right, c).below(row);
            ItemFrame f = new ItemFrame(l, at, facing);
            ItemStack map = MapItem.create(l, at.getX(), at.getZ(), (byte) 0, false, false);
            f.setItem(map, false);
            if (l.addFreshEntity(f)) made++;
        }
        WarBuild.log("radar wall: " + made + " map frames");
        WarBuild.count("map frame", made == 9 ? Boolean.TRUE : null);
    }

    private static void armory(Plot p) {
        int x1 = 10, x2 = 20, z1 = -78, z2 = -61;
        p.fill(x1, 0, z1, x2, 0, z2, SMOOTH);
        p.fill(x1 + 1, 1, z1 + 1, x2 - 1, 5, z2 - 1, AIR);
        for (int y = 1; y <= 5; y++) p.walls(x1, y, z1, x2, y, z2, y == 1 || y == 5 ? Mix.of(GRAY) : Mix.of(GRAY, LGRAY, 0.5, LGRAY, 0));
        p.fill(x1, 6, z1, x2, 6, z2, GRAY);
        p.fill(x1 - 1, 6, z1 - 1, x2 + 1, 6, z1 - 1, slab(Blocks.SMOOTH_STONE_SLAB, false));
        p.door(15, 1, z2, Blocks.SPRUCE_DOOR, Direction.SOUTH, false);
        p.set(14, 3, z2 + 1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
        p.wallSign(16, 3, z2 + 1, Direction.SOUTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "ARMORY", "", "");
        for (int x = x1 + 2; x <= x2 - 2; x += 3) { p.set(x, 3, z1, Blocks.IRON_BARS.defaultBlockState()); }
        // the chests: rifles, pistols, machine guns, sniper rifles, ammunition, smoke and flares
        Object[][] racks = {
                {x1 + 1, z1 + 2, "RIFLES", new ItemStack[]{new ItemStack(ModItems.AK), new ItemStack(ModItems.AK), new ItemStack(ModItems.AK), new ItemStack(ModItems.AK)}},
                {x1 + 1, z1 + 5, "PISTOLS", new ItemStack[]{new ItemStack(ModItems.PISTOL), new ItemStack(ModItems.PISTOL), new ItemStack(ModItems.PISTOL), new ItemStack(ModItems.PISTOL)}},
                {x1 + 1, z1 + 8, "MACHINE GUNS", new ItemStack[]{new ItemStack(ModItems.MACHINE_GUN), new ItemStack(ModItems.MACHINE_GUN)}},
                {x1 + 1, z1 + 11, "SNIPER", new ItemStack[]{new ItemStack(ModItems.SNIPER_RIFLE), new ItemStack(ModItems.SNIPER_RIFLE)}},
                {x2 - 1, z1 + 2, "AMMO", new ItemStack[]{new ItemStack(ModItems.BULLET, 64), new ItemStack(ModItems.BULLET, 64), new ItemStack(ModItems.TANK_SHELL, 16)}},
                {x2 - 1, z1 + 5, "GEAR", new ItemStack[]{new ItemStack(ModItems.COMBAT_HELMET), new ItemStack(ModItems.TACTICAL_VEST), new ItemStack(ModItems.COMBAT_PANTS), new ItemStack(ModItems.COMBAT_BOOTS)}},
        };
        for (Object[] r : racks) {
            int x = (int) r[0], z = (int) r[1];
            ItemStack[] items = (ItemStack[]) r[3];
            Direction f = x < 15 ? Direction.EAST : Direction.WEST;
            p.chest(x, 1, z, f, be -> { for (int i = 0; i < items.length; i++) be.setItem(i, items[i].copy()); });
            p.wallSign(x, 2, z, f, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, (String) r[2]);
        }
        // the smoke and flare chest: 16 smoke grenades and 8 flare guns
        p.chest(x2 - 1, 1, z1 + 9, Direction.WEST, be -> {
            be.setItem(0, new ItemStack(ModItems.SMOKE_GRENADE, 16));
            for (int i = 0; i < 8; i++) be.setItem(1 + i, new ItemStack(ModItems.FLARE_GUN));
        });
        p.wallSign(x2 - 1, 2, z1 + 9, Direction.WEST, Blocks.SPRUCE_WALL_SIGN, DyeColor.RED, false, "SMOKE", "AND FLARES", "16 smoke", "8 flare guns");
        p.set(15, 5, -70, lantern(true));
        p.set(15, 1, z1 + 2, facing(Blocks.ANVIL, Direction.EAST));
        p.set(16, 1, z1 + 2, Blocks.SMITHING_TABLE.defaultBlockState());
    }

    private static void captainPad(Plot p) {
        int x0 = -13, z0 = -96, s = 15;
        for (int x = x0; x < x0 + s; x++) for (int z = z0; z < z0 + s; z++) {
            boolean edge = x == x0 || x == x0 + s - 1 || z == z0 || z == z0 + s - 1;
            p.set(x, 0, z, edge ? Blocks.GOLD_BLOCK.defaultBlockState() : BLACK);
        }
        p.flatText("H", x0 + 4, 0, z0 + 2, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
        for (int[] c : new int[][]{{0, 0}, {7, 0}, {14, 0}, {0, 7}, {14, 7}, {0, 14}, {7, 14}, {14, 14}}) p.set(x0 + c[0], 0, z0 + c[1], Blocks.SEA_LANTERN.defaultBlockState());
        p.standingSign(x0 + 15, 1, z0 + 14, Direction.SOUTH, Blocks.DARK_OAK_SIGN, DyeColor.YELLOW, true, "CAPTAIN'S", "HELIPAD", "call him", "on the radio");
        WarBuild.site("helipad", p.pos(x0 + 7, 1, z0 + 7));
    }

    // ------------------------------------------------------------------ helipads, parade ground, howitzer pits
    private static void helipad(Plot p, int x0, int z0, int number) {
        int s = 15;
        for (int x = x0; x < x0 + s; x++) for (int z = z0; z < z0 + s; z++) {
            double d = Math.hypot(x - (x0 + 7), z - (z0 + 7));
            boolean edge = x == x0 || x == x0 + s - 1 || z == z0 || z == z0 + s - 1;
            p.set(x, 0, z, edge ? YELLOW : d >= 5.5 && d < 6.5 ? WHITE : GRAY);
        }
        p.flatText("H", x0 + 4, 0, z0 + 2, WHITE, 2);
        for (int[] c : new int[][]{{0, 0}, {7, 0}, {14, 0}, {0, 7}, {14, 7}, {0, 14}, {7, 14}, {14, 14}}) p.set(x0 + c[0], 0, z0 + c[1], Blocks.SEA_LANTERN.defaultBlockState());
        p.flatText(String.valueOf(number % 10), x0 + 1, 0, z0 + 9, WHITE, 1);
    }

    private static void parade(Plot p) {
        int x1 = -19, x2 = 21, z1 = -54, z2 = -26;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            boolean row = (z == -46 || z == -42 || z == -38 || z == -34) && x >= -10 && x <= 12;
            p.set(x, 0, z, edge || row ? WHITE : SMOOTH);
        }
        // three flag poles on the north side with the flags of the base, the army and the nation
        int[] xs = {-6, 1, 8};
        Object[][] flags = {
                {DyeColor.GREEN, new Object[]{BannerPatterns.STRIPE_CENTER, DyeColor.YELLOW, BannerPatterns.BORDER, DyeColor.BLACK}},
                {DyeColor.BLUE, new Object[]{BannerPatterns.SQUARE_TOP_LEFT, DyeColor.WHITE, BannerPatterns.STRIPE_BOTTOM, DyeColor.RED, BannerPatterns.STRIPE_MIDDLE, DyeColor.RED}},
                {DyeColor.GRAY, new Object[]{BannerPatterns.CROSS, DyeColor.BLACK, BannerPatterns.BORDER, DyeColor.YELLOW}}};
        for (int i = 0; i < 3; i++) {
            int x = xs[i], z = z1 - 1;
            p.set(x, 0, z, Blocks.POLISHED_ANDESITE.defaultBlockState());
            p.set(x, 1, z, Blocks.ANDESITE_WALL.defaultBlockState());
            for (int y = 2; y <= 10; y++) p.set(x, y, z, Blocks.IRON_BARS.defaultBlockState());
            p.banner(x, 11, z, 8, (DyeColor) flags[i][0], (Object[]) flags[i][1]);
        }
        // a reviewing stand on the south side
        for (int x = -4; x <= 6; x++) { p.set(x, 1, z2 + 1, SMOOTH); p.set(x, 1, z2 + 2, SMOOTH); p.set(x, 2, z2 + 2, slab(Blocks.SMOOTH_STONE_SLAB, false)); }
        p.set(1, 3, z2 + 2, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH));
    }

    private static void pit(Plot p, int x0, int z0) {
        for (int x = x0; x < x0 + 7; x++) for (int z = z0; z < z0 + 7; z++) {
            boolean edge = x == x0 || x == x0 + 6 || z == z0 || z == z0 + 6;
            p.set(x, 0, z, hash(x, 5, z) < 0.5 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState());
            boolean opening = z == z0 + 6 && Math.abs(x - (x0 + 3)) <= 1;
            if (edge && !opening) { p.set(x, 1, z, SANDBAG.at(p.wx(x, z), 1, p.wz(x, z))); p.set(x, 2, z, slab(Blocks.SMOOTH_SANDSTONE_SLAB, false)); }
        }
        p.set(x0 + 1, 1, z0 + 5, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        p.chest(x0 + 5, 1, z0 + 5, Direction.WEST, be -> be.setItem(0, new ItemStack(ModItems.TANK_SHELL, 16)));
    }

    // ------------------------------------------------------------------ tank yard, barracks, mess hall
    private static void tankYard(Plot p) {
        int x1 = -68, x2 = -26, z1 = -42, z2 = -6;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            double h = hash(x, 9, z);
            p.set(x, 0, z, h < 0.55 ? Blocks.GRAVEL.defaultBlockState() : h < 0.85 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState());
        }
        // tank stands: concrete pads with yellow lines
        for (int i = 0; i < 4; i++) {
            int cx = -64 + i * 9;
            for (int x = cx - 3; x <= cx + 3; x++) for (int z = -38; z <= -26; z++) p.set(x, 0, z, (x == cx - 3 || x == cx + 3) ? YELLOW : GRAY);
        }
        // sandbags along the front (north) and the sides, gaps for the tanks to drive out
        for (int x = x1; x <= x2; x++) if (!(Math.abs(x + 64) <= 3 || Math.abs(x + 55) <= 3 || Math.abs(x + 46) <= 3 || Math.abs(x + 37) <= 3)) {
            p.set(x, 1, z1, SANDBAG.at(p.wx(x, z1), 1, p.wz(x, z1))); p.set(x, 2, z1, slab(Blocks.SMOOTH_SANDSTONE_SLAB, false));
        }
        // the gantry crane over a work bay with an anvil and tools
        int gx = -30, gz = -30;
        for (int y = 1; y <= 8; y++) { p.set(gx - 3, y, gz - 4, YELLOW); p.set(gx + 3, y, gz - 4, YELLOW); p.set(gx - 3, y, gz + 4, YELLOW); p.set(gx + 3, y, gz + 4, YELLOW); }
        for (int z = gz - 4; z <= gz + 4; z++) { p.set(gx - 3, 9, z, YELLOW); p.set(gx + 3, 9, z, YELLOW); }
        for (int x = gx - 3; x <= gx + 3; x++) { p.set(x, 9, gz - 4, BLACK); p.set(x, 9, gz + 4, BLACK); p.set(x, 9, gz, YELLOW); }
        for (int y = 5; y <= 8; y++) p.set(gx, y, gz, Blocks.IRON_CHAIN.defaultBlockState());
        p.set(gx, 4, gz, Blocks.IRON_BLOCK.defaultBlockState());
        p.set(gx + 1, 1, gz + 3, facing(Blocks.ANVIL, Direction.NORTH));
        p.set(gx - 1, 1, gz + 3, Blocks.SMITHING_TABLE.defaultBlockState());
        p.chest(gx - 2, 1, gz + 3, Direction.NORTH, be -> be.setItem(0, new ItemStack(ModItems.TANK_SHELL, 16)));
        // two fuel tanks on cradles
        for (int[] t : new int[][]{{-68, -12}, {-58, -12}}) {
            for (int x = t[0] - 3; x <= t[0] + 3; x++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) if (Math.abs(dy) + Math.abs(dz) < 2) p.set(x, 2 + dy, t[1] + dz, x == t[0] - 3 || x == t[0] + 3 ? LGRAY : conc(DyeColor.GREEN));
            p.set(t[0] - 2, 1, t[1] - 1, Blocks.ANDESITE_WALL.defaultBlockState()); p.set(t[0] + 2, 1, t[1] + 1, Blocks.ANDESITE_WALL.defaultBlockState());
            p.set(t[0] - 2, 1, t[1] + 1, Blocks.ANDESITE_WALL.defaultBlockState()); p.set(t[0] + 2, 1, t[1] - 1, Blocks.ANDESITE_WALL.defaultBlockState());
        }
        p.standingSign(-50, 1, -8, Direction.SOUTH, Blocks.SPRUCE_SIGN, DyeColor.BLACK, false, "TANK YARD", "", "4 tanks");
    }

    /** A flat-roofed concrete building in a lot frame (front at z 0, door in the middle of the front). */
    static void bunker(Plot s, int w, int d, int h, BlockState doorBlockUnused) {
        s.fill(0, 0, 0, w - 1, 0, d - 1, SMOOTH);
        s.fill(1, 1, 1, w - 2, h, d - 2, AIR);
        for (int y = 1; y <= h; y++) s.walls(0, y, 0, w - 1, y, d - 1, y == 1 || y == h ? GRAY : LGRAY);
        s.fill(0, h + 1, 0, w - 1, h + 1, d - 1, GRAY);
        for (int x = -1; x <= w; x++) { s.set(x, h + 1, -1, slab(Blocks.SMOOTH_STONE_SLAB, false)); s.set(x, h + 1, d, slab(Blocks.SMOOTH_STONE_SLAB, false)); }
        for (int z = 0; z < d; z++) { s.set(-1, h + 1, z, slab(Blocks.SMOOTH_STONE_SLAB, false)); s.set(w, h + 1, z, slab(Blocks.SMOOTH_STONE_SLAB, false)); }
        for (int x = 2; x <= w - 3; x += 3) if (Math.abs(x - w / 2) > 1) { s.set(x, 2, 0, Blocks.GLASS_PANE.defaultBlockState()); s.set(x, 3, 0, Blocks.GLASS_PANE.defaultBlockState()); s.set(x, 2, d - 1, Blocks.GLASS_PANE.defaultBlockState()); s.set(x, 3, d - 1, Blocks.GLASS_PANE.defaultBlockState()); }
        for (int z = 2; z <= d - 3; z += 3) { s.set(0, 2, z, Blocks.GLASS_PANE.defaultBlockState()); s.set(0, 3, z, Blocks.GLASS_PANE.defaultBlockState()); s.set(w - 1, 2, z, Blocks.GLASS_PANE.defaultBlockState()); s.set(w - 1, 3, z, Blocks.GLASS_PANE.defaultBlockState()); }
        s.door(w / 2, 1, 0, Blocks.SPRUCE_DOOR, Direction.NORTH, false);
        s.set(w / 2, 3, -1, lantern(false).setValue(LanternBlock.HANGING, true));
        s.set(w / 2, 4, -1, Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        s.set(w / 2 - 1, 4, -1, Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        s.set(w / 2 + 1, 4, -1, Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        for (int x = 3; x < w - 2; x += 6) s.set(x, h, d / 2, lantern(true));
    }

    private static void barracks(Plot p) {
        for (int k = 0; k < 2; k++) {
            Object[] lot = p.lot(-70, k * 16, -41, k * 16 + 11, 1);
            Plot s = (Plot) lot[0];
            int w = (int) lot[1], d = (int) lot[2];   // w = 12 (front, facing +x), d = 30
            bunker(s, w, d, 5, null);
            for (int z = 2; z <= d - 3; z += 3) {
                s.bed(2, 1, z, Direction.WEST, DyeColor.GREEN); s.bed(w - 3, 1, z, Direction.EAST, DyeColor.GREEN);
                s.chest(3, 1, z, Direction.EAST, null); s.chest(w - 4, 1, z, Direction.WEST, null);
            }
            s.wallSign(w / 2 + 1, 3, -1, Direction.NORTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "BARRACKS", k == 0 ? "A" : "B", "");
        }
    }

    private static void messHall(Plot p) {
        Object[] lot = p.lot(-38, 0, -27, 27, 1);
        Plot s = (Plot) lot[0];
        int w = (int) lot[1], d = (int) lot[2];   // 28 x 12
        bunker(s, w, d, 5, null);
        for (int x = 3; x <= w - 4; x += 5) for (int z = 3; z <= d - 4; z++) {
            if (z == d / 2) continue;
            s.set(x, 1, z, Blocks.SPRUCE_FENCE.defaultBlockState()); s.set(x + 1, 1, z, Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        for (int x = 3; x <= w - 4; x += 5) for (int z = 3; z <= d - 4; z++) { if (z == d / 2) continue; s.set(x, 2, z, carpet(DyeColor.WHITE)); s.set(x + 1, 2, z, carpet(DyeColor.WHITE)); s.set(x - 1, 1, z, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST, false)); s.set(x + 2, 1, z, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST, false)); }
        for (int x = 1; x <= w - 2; x += 2) { s.set(x, 1, d - 2, x % 4 == 1 ? facing(Blocks.SMOKER, Direction.NORTH) : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP)); }
        s.set(2, 2, d - 2, Blocks.CAKE.defaultBlockState());
        s.set(w - 3, 1, d - 3, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        s.wallSign(w / 2 + 1, 3, -1, Direction.NORTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "MESS HALL", "", "");
    }

    // ------------------------------------------------------------------ motor pool, medical tent, workshop, lamps
    static final int[] POOL_X = {-66, -56, -46, -36}, POOL_Z = {37, 47, 57, 67};
    private static void motorPool(Plot p) {
        int x1 = -72, x2 = -26, z1 = 33, z2 = 77;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean line = false;
            for (int cz : POOL_Z) for (int cx : POOL_X) if (Math.abs(z - cz) == 4 && Math.abs(x - cx) <= 4) line = true;
            p.set(x, 0, z, line ? WHITE : LGRAY);
        }
        // a long shelter along the west side
        for (int z = z1; z <= z2; z += 6) for (int y = 1; y <= 5; y++) p.set(x1 + 1, y, z, Blocks.IRON_BARS.defaultBlockState());
        for (int z = z1; z <= z2; z++) for (int x = x1; x <= x1 + 4; x++) p.set(x, 6, z, slab(Blocks.SMOOTH_STONE_SLAB, false));
        for (int z = z1 + 3; z <= z2; z += 8) p.set(x1 + 2, 5, z, lantern(true));
        p.standingSign(-27, 1, 32, Direction.EAST, Blocks.SPRUCE_SIGN, DyeColor.BLACK, false, "MOTOR POOL", "humvees", "trucks, cars");
        p.chest(x1 + 1, 1, z2 - 1, Direction.EAST, be -> be.setItem(0, new ItemStack(Items.IRON_INGOT, 32)));
        p.set(x1 + 1, 1, z2 - 2, facing(Blocks.ANVIL, Direction.EAST));
    }

    private static void medicalTent(Plot p) {
        int x1 = -67, x2 = -56, z1 = 85, z2 = 94;
        p.fill(x1, 0, z1, x2, 0, z2, SMOOTH);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean side = z == z1 || z == z2, end = x == x1 || x == x2;
            if (side || end) for (int y = 1; y <= 3; y++) p.set(x, y, z, wool(DyeColor.WHITE));
            else for (int y = 1; y <= 7; y++) p.air(x, y, z);
        }
        // the pitched cloth roof (ridge along x)
        for (int k = 0; k <= 5; k++) for (int x = x1 - 1; x <= x2 + 1; x++) {
            int y = 4 + k;
            if (z1 + k > z2 - k) break;
            p.set(x, y, z1 + k, wool(DyeColor.WHITE)); p.set(x, y, z2 - k, wool(DyeColor.WHITE));
        }
        for (int k = 0; k <= 5; k++) for (int z = z1 + k; z <= z2 - k; z++) { p.set(x1, 4 + k, z, wool(DyeColor.WHITE)); p.set(x2, 4 + k, z, wool(DyeColor.WHITE)); }
        p.air(x1 + 6, 1, z1); p.air(x1 + 6, 2, z1); p.air(x1 + 5, 1, z1); p.air(x1 + 5, 2, z1);
        p.wallBanner(x1 + 3, 3, z1 - 1, Direction.NORTH, DyeColor.WHITE, BannerPatterns.STRAIGHT_CROSS, DyeColor.RED);
        p.wallBanner(x1 + 8, 3, z1 - 1, Direction.NORTH, DyeColor.WHITE, BannerPatterns.STRAIGHT_CROSS, DyeColor.RED);
        p.wallBanner(x1 - 1, 3, (z1 + z2) / 2, Direction.WEST, DyeColor.WHITE, BannerPatterns.STRAIGHT_CROSS, DyeColor.RED);
        for (int x = x1 + 1; x <= x2 - 1; x += 2) p.bed(x, 1, z2 - 2, Direction.SOUTH, DyeColor.WHITE);
        p.set(x2 - 1, 1, z1 + 1, Blocks.BREWING_STAND.defaultBlockState());
        p.set(x2 - 2, 1, z1 + 1, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        p.chest(x1 + 1, 1, z1 + 1, Direction.SOUTH, be -> { be.setItem(0, new ItemStack(Items.GOLDEN_APPLE, 4)); be.setItem(1, new ItemStack(Items.BREAD, 16)); });
        p.set((x1 + x2) / 2, 7, (z1 + z2) / 2, lantern(true));
        p.standingSign(x1 + 6, 1, z1 - 2, Direction.NORTH, Blocks.SPRUCE_SIGN, DyeColor.RED, false, "", "MEDICAL", "TENT", "");
    }

    private static void workshop(Plot p) {
        int x1 = -40, x2 = -28, z1 = 85, z2 = 96;
        p.fill(x1, 0, z1, x2, 0, z2, SMOOTH);
        p.fill(x1 + 1, 1, z1, x2 - 1, 6, z2 - 1, AIR);
        for (int y = 1; y <= 6; y++) { p.fill(x1, y, z1, x1, y, z2, LGRAY); p.fill(x2, y, z1, x2, y, z2, LGRAY); p.fill(x1, y, z2, x2, y, z2, LGRAY); }
        for (int x = x1; x <= x2; x++) p.set(x, 6, z1, GRAY);
        p.fill(x1, 7, z1, x2, 7, z2, GRAY);
        for (int x = x1; x <= x2; x += 4) for (int y = 1; y <= 5; y++) p.set(x, y, z1, GRAY);
        p.set(x1 + 2, 1, z2 - 1, facing(Blocks.ANVIL, Direction.EAST));
        p.set(x1 + 4, 1, z2 - 1, Blocks.SMITHING_TABLE.defaultBlockState());
        p.set(x1 + 5, 1, z2 - 1, Blocks.GRINDSTONE.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
        p.set(x1 + 6, 1, z2 - 1, Blocks.STONECUTTER.defaultBlockState());
        p.set(x1 + 7, 1, z2 - 1, Blocks.CRAFTING_TABLE.defaultBlockState());
        p.chest(x1 + 8, 1, z2 - 1, Direction.NORTH, be -> { be.setItem(0, new ItemStack(Items.IRON_INGOT, 32)); be.setItem(1, new ItemStack(Items.REDSTONE, 32)); });
        p.set(x1 + 9, 1, z2 - 1, facing(Blocks.BLAST_FURNACE, Direction.NORTH));
        // a vehicle lift in the middle
        p.fill(-36, 1, 89, -32, 1, 92, Blocks.IRON_BLOCK.defaultBlockState());
        p.fill(-35, 2, 89, -33, 2, 92, YELLOW);
        p.set(-34, 5, 90, lantern(true)); p.set(x1 + 3, 5, z2 - 2, lantern(true));
        p.wallSign(-34, 5, z1 - 1, Direction.NORTH, Blocks.DARK_OAK_WALL_SIGN, DyeColor.WHITE, true, "", "WORKSHOP", "engineers", "");
    }

    private static void lamps(Plot p) {
        for (int z = -88; z <= 94; z += 14) if (!(z >= -79 && z <= -56) && !(z >= -55 && z <= -25) && !(z >= -20 && z <= 78)) lamp(p, -19, z);
        for (int z = -86; z <= 80; z += 14) lamp(p, 20, z);
        for (int x : new int[]{-16, -10, 14}) lamp(p, x, -56);
        p.then(() -> WarBuild.log("base: buildings done"));
    }
    private static void lamp(Plot p, int x, int z) {
        p.set(x, 1, z, Blocks.ANDESITE_WALL.defaultBlockState());
        p.set(x, 2, z, Blocks.IRON_BARS.defaultBlockState()); p.set(x, 3, z, Blocks.IRON_BARS.defaultBlockState());
        p.set(x, 4, z, Blocks.SEA_LANTERN.defaultBlockState());
        p.set(x, 5, z, slab(Blocks.SMOOTH_STONE_SLAB, false));
    }

    // ------------------------------------------------------------------ the insides (SPEC-10, real interiors)
    private static void insides(Plot p) {
        // the watchtowers' platforms: an ammo crate, a chest of rounds, a table and a stool, the searchlight
        int n = 0;
        for (int[] t : TOWERS) {
            int cx = t[0], cz = t[1], sx = cx > 0 ? 1 : -1, sz = cz > 0 ? 1 : -1, y = WALL_H + 1;
            p.set(cx - 2 * sx, y, cz + 2 * sz, Interiors.barrel());
            p.chest(cx - sx, y, cz + 2 * sz, sz > 0 ? Direction.NORTH : Direction.SOUTH, be -> be.setItem(0, new ItemStack(ModItems.BULLET, 64)));
            Interiors.table(p, cx - 2 * sx, y, cz);
            p.set(cx - 2 * sx, y, cz - sz, stairs(Blocks.SPRUCE_STAIRS, sz > 0 ? Direction.NORTH : Direction.SOUTH, false));
            p.set(cx + 2 * sx, y, cz - sz, Interiors.barrel());
            p.set(cx + 2 * sx, y, cz, carpet(DyeColor.GREEN));
            WarBuild.room(true, "watchtower-" + (++n), p, cx - 2, y, cz - 2, cx + 2, 12, cz + 2);
        }
        // the jet hangars: a tool wall, tire stacks, fuel drums, tool carts, a maintenance ladder
        int h = 0;
        for (int z0 : HANGAR_Z) {
            h++;
            Interiors.toolWall(p, 26, z0 + 8, 0, 1, Direction.EAST);
            Interiors.tires(p, 26, z0 + 17, 3); Interiors.tires(p, 26, z0 + 18, 2); Interiors.tires(p, 27, z0 + 17, 2);
            Interiors.drum(p, 26, 1, z0 + 20); Interiors.drum(p, 27, 1, z0 + 20);
            for (int y = 1; y <= 5; y++) p.set(26, y, z0 + 14, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
            p.set(28, 1, z0 + 3, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.EAST)); p.set(28, 1, z0 + 24, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.EAST));
            p.set(28, 2, z0 + 3, Blocks.IRON_TRAPDOOR.defaultBlockState()); p.set(28, 2, z0 + 24, Blocks.IRON_TRAPDOOR.defaultBlockState());
            WarBuild.room(true, "hangar-" + h, p, 26, 1, z0 + 1, 43, 6, z0 + 26);
            if (h == 1) WarBuild.camera(true, "hangar", p, 41, 1, z0 + 2, 26, 3, z0 + 14);
        }
        // the control tower's foot and its cab
        p.chest(33, 1, 73, Direction.WEST, null); p.set(33, 1, 75, Interiors.barrel()); Interiors.pot(p, 33, 2, 73, 3); p.set(33, 2, 75, lantern(false));
        p.set(32, 1, 75, carpet(DyeColor.GRAY));
        p.wallSign(32, 3, 75, Direction.NORTH, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "CONTROL", "TOWER", "up the", "ladder");
        WarBuild.room(true, "tower-foot", p, 31, 1, 73, 33, 4, 75);
        for (int x : new int[]{30, 32, 34}) p.set(x, 25, 72, stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH, false));
        p.set(34, 25, 75, stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST, false));
        p.chest(29, 25, 77, Direction.EAST, null); p.set(29, 25, 76, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true));
        p.set(30, 25, 77, Blocks.JUKEBOX.defaultBlockState());
        WarBuild.room(true, "tower-cab", p, 29, 25, 71, 35, 28, 77);
        // the heavy tank's hangar: a tool wall, tires, drums, a lift, a ladder to the gantry wall
        Interiors.toolWall(p, -28, MH_Z1 + 10, 0, 1, Direction.WEST);
        Interiors.tires(p, -28, MH_Z1 + 18, 3); Interiors.tires(p, -28, MH_Z1 + 19, 2); Interiors.tires(p, -29, MH_Z1 + 18, 2);
        Interiors.drum(p, -28, 1, MH_Z1 + 23); Interiors.drum(p, -28, 1, MH_Z1 + 24); Interiors.drum(p, -29, 1, MH_Z1 + 23);
        p.fill(-31, 1, MH_Z1 + 3, -29, 1, MH_Z1 + 6, Blocks.IRON_BLOCK.defaultBlockState());
        p.fill(-31, 2, MH_Z1 + 3, -29, 2, MH_Z1 + 6, slab(Blocks.SMOOTH_STONE_SLAB, false));
        p.set(-31, 3, MH_Z1 + 3, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        for (int y = 1; y <= 7; y++) p.set(-30, y, MH_Z2 - 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        WarBuild.room(true, "tank-hangar", p, -54, 1, MH_Z1 + 1, -27, 8, MH_Z2 - 1);
        // the command centre: radio desks along the east wall, screens on both side walls
        for (int z = CC_Z1 + 2; z <= CC_Z1 + 7; z++) {
            p.set(CC_X2 - 1, 1, z, slab(Blocks.POLISHED_BLACKSTONE_SLAB, true));
            p.set(CC_X2 - 1, 2, z, z % 2 == 0 ? Blocks.DAYLIGHT_DETECTOR.defaultBlockState() : Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
            if (z % 2 == 0) p.set(CC_X2 - 2, 1, z, stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST, false));
        }
        String[][] screens = {{"RADAR", "north sector", "clear"}, {"STONEHAVEN", "walls up", "gates shut"}, {"FUEL", "depot 100%", "jets ready"}, {"RADIO", "channel 7", "open"}};
        for (int i = 0; i < screens.length; i++) p.wallSign(CC_X2 - 1, 5, CC_Z1 + 2 + i * 2, Direction.WEST, Blocks.DARK_OAK_WALL_SIGN, DyeColor.LIME, true, screens[i][0], screens[i][1], screens[i][2], "");
        for (int z = CC_Z1 + 3; z <= CC_Z1 + 9; z += 3) p.wallBanner(CC_X1 + 1, 5, z, Direction.EAST, DyeColor.BLACK, BannerPatterns.STRIPE_MIDDLE, DyeColor.LIME, BannerPatterns.STRIPE_CENTER, DyeColor.LIME, BannerPatterns.BORDER, DyeColor.GREEN);
        WarBuild.room(true, "command-centre", p, CC_X1 + 1, 1, CC_Z1 + 1, CC_X2 - 1, 5, CC_Z2 - 1);
        WarBuild.camera(true, "command-centre", p, DOOR_X, 1, CC_Z2 - 1, DOOR_X, 3, CC_Z1 + 2);
        // the radio room upstairs: a chest, a banner and a flower pot besides its desks
        p.chest(CC_X1 + 1, 7, CC_Z2 - 3, Direction.EAST, null);
        p.wallBanner(CC_X1 + 6, 9, CC_Z2 - 1, Direction.NORTH, DyeColor.GREEN, BannerPatterns.STRIPE_CENTER, DyeColor.YELLOW, BannerPatterns.BORDER, DyeColor.BLACK);
        Interiors.pot(p, CC_X1 + 12, 8, CC_Z2 - 2, 5);
        p.fill(CC_X1 + 5, 7, CC_Z2 - 3, CC_X1 + 8, 7, CC_Z2 - 2, carpet(DyeColor.GREEN));
        WarBuild.room(true, "radio-room", p, CC_X1 + 1, 7, CC_Z2 - 6, CC_X2 - 3, 11, CC_Z2 - 1);
        // the armory: rifle racks down the middle, ammo crates
        for (int z = -75; z <= -66; z++) {
            p.set(15, 1, z, Math.floorMod(z, 3) == 0 ? Blocks.SPRUCE_FENCE.defaultBlockState() : Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.EAST).setValue(TrapDoorBlock.OPEN, true));
            if (Math.floorMod(z, 3) == 0) p.set(15, 2, z, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP));
        }
        for (int z = -66; z <= -63; z++) { p.set(19, 1, z, Interiors.barrel()); p.set(11, 1, z, Interiors.barrel()); }
        p.set(19, 2, -65, Interiors.barrel()); p.set(11, 2, -64, Blocks.TARGET.defaultBlockState());
        WarBuild.room(true, "armory", p, 11, 1, -77, 19, 5, -62);
        // the barracks: bunk beds in rows, lockers, desks at the back, lanterns down the aisle
        for (int k = 0; k < 2; k++) {
            Object[] lot = p.lot(-70, k * 16, -41, k * 16 + 11, 1);
            Plot s = (Plot) lot[0];
            int w = (int) lot[1], d = (int) lot[2];
            for (int z = 2; z <= d - 3; z += 3) {
                Interiors.bunk(s, 2, z, Direction.WEST, DyeColor.GREEN); Interiors.bunk(s, w - 3, z, Direction.EAST, DyeColor.GREEN);
                s.set(3, 2, z, Interiors.barrel()); s.set(w - 4, 2, z, Interiors.barrel());
            }
            Interiors.table(s, 3, 1, d - 2); Interiors.chair(s, 4, 1, d - 2, Direction.EAST); Interiors.table(s, w - 4, 1, d - 2); Interiors.chair(s, w - 5, 1, d - 2, Direction.WEST);
            s.set(1, 1, d - 2, Blocks.SPRUCE_FENCE.defaultBlockState()); s.set(1, 2, d - 2, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.EAST).setValue(TrapDoorBlock.OPEN, true));
            s.wallBanner(w / 2, 3, d - 2, Direction.NORTH, DyeColor.GREEN, BannerPatterns.STRIPE_CENTER, DyeColor.YELLOW, BannerPatterns.BORDER, DyeColor.BLACK);
            for (int z = 4; z <= d - 4; z += 6) Interiors.hang(s, w / 2, 5, z);
            WarBuild.room(true, "barracks-" + (k == 0 ? "A" : "B"), s, 1, 1, 1, w - 2, 5, d - 2);
            if (k == 0) WarBuild.camera(true, "barracks", s, w / 2, 1, 1, w / 2, 2, d - 3);
        }
        // the mess hall: the kitchen line, a chest of rations, lanterns over the tables
        Object[] ml = p.lot(-38, 0, -27, 27, 1);
        Plot m = (Plot) ml[0];
        int mw = (int) ml[1], md = (int) ml[2];
        m.set(4, 1, md - 2, facing(Blocks.FURNACE, Direction.NORTH)); m.set(6, 1, md - 2, Blocks.CRAFTING_TABLE.defaultBlockState());
        m.chest(8, 1, md - 2, Direction.NORTH, be -> be.setItem(0, new ItemStack(Items.BREAD, 32)));
        for (int x = 3; x <= mw - 4; x += 5) Interiors.hang(m, x, 5, 3);
        WarBuild.room(true, "mess-hall", m, 1, 1, 1, mw - 2, 5, md - 2);
        // the motor pool's shelter: a tool wall, tires, drums, a lift, a workbench
        Interiors.toolWall(p, -72, 40, 0, 1, Direction.EAST);
        Interiors.tires(p, -72, 45, 3); Interiors.tires(p, -72, 46, 2); Interiors.tires(p, -72, 47, 2);
        Interiors.drum(p, -72, 1, 50); Interiors.drum(p, -72, 1, 51); Interiors.drum(p, -71, 1, 50);
        p.fill(-70, 1, 55, -69, 1, 58, Blocks.IRON_BLOCK.defaultBlockState()); p.fill(-70, 2, 55, -69, 2, 58, slab(Blocks.SMOOTH_STONE_SLAB, false));
        p.set(-72, 1, 62, Blocks.CRAFTING_TABLE.defaultBlockState()); p.set(-72, 1, 63, Interiors.barrel());
        WarBuild.room(true, "motor-pool", p, -72, 1, 33, -68, 5, 77);
        // the medical tent: medicine shelves (bookshelf, barrels, pots), lanterns low under the cloth
        p.set(-66, 1, 88, Blocks.BOOKSHELF.defaultBlockState()); p.set(-66, 2, 88, Blocks.BOOKSHELF.defaultBlockState());
        p.set(-66, 1, 89, Interiors.barrel()); p.set(-66, 2, 89, Interiors.barrel()); Interiors.pot(p, -66, 1, 90, 1);
        p.set(-57, 1, 88, Blocks.CAULDRON.defaultBlockState()); p.fill(-64, 1, 87, -59, 1, 89, carpet(DyeColor.WHITE));
        Interiors.hang(p, -63, 6, 88); Interiors.hang(p, -59, 6, 91);
        WarBuild.room(true, "medical-tent", p, -66, 1, 86, -57, 6, 93);
        // the workshop: tires and drums besides its benches
        Interiors.tires(p, -39, 87, 2); Interiors.tires(p, -39, 88, 3); Interiors.drum(p, -29, 1, 94); Interiors.drum(p, -29, 1, 93);
        WarBuild.room(true, "workshop", p, -39, 1, 85, -29, 5, 95);
        p.then(() -> WarBuild.log("base: the insides"));
    }

    // ------------------------------------------------------------------ the army
    private static Soldier soldier(Plot p, ServerLevel l, double x, double z, int y, Soldier.Kind k, float localYaw) {
        Vec3 at = p.at(x, y, z);
        Soldier s = Soldier.spawn(l, at, k, BlockPos.containing(at));
        if (s == null) { WarBuild.count(k.name().toLowerCase(java.util.Locale.ROOT) + " (failed)"); return null; }
        float yaw = p.yaw(localYaw);
        s.setYRot(yaw); s.setYHeadRot(yaw); s.setYBodyRot(yaw);
        s.setHoldYaw(yaw);
        s.setMode(Soldier.Mode.HOLD);
        WarBuild.keep(s);
        WarBuild.count("soldier " + k.name().toLowerCase(java.util.Locale.ROOT));
        return s;
    }

    private static <T extends net.minecraft.world.entity.Entity> T place(ServerLevel l, net.minecraft.world.entity.EntityType<T> type, Vec3 at, float yaw, String what) {
        T e = type.create(l, EntitySpawnReason.COMMAND);
        if (e == null) { WarBuild.count(what + " (failed)"); return null; }
        e.snapTo(at.x, at.y, at.z, yaw, 0f);
        WarBuild.keep(e);
        l.addFreshEntity(e);
        WarBuild.count(what);
        return e;
    }

    static void spawn(Plot p) {
        float north = 180, east = -90, south = 0, west = 90;
        // jets: two in each hangar, noses out toward the taxiway (one job each: a spawn can take a few ms)
        for (int z0 : HANGAR_Z) for (int k = 0; k < 2; k++) {
            Vec3 at = p.at(35, 1, z0 + (k == 0 ? 7.5 : 20.5));
            WarBuild.job(() -> place(WarBuild.level(), ModEntities.FIGHTER_JET, at, p.yaw(east), "jet"));
        }
        // gunships on the 10 pads
        for (int[] pad : PADS) {
            Vec3 at = p.at(pad[0] + 7.5, 1, pad[1] + 7.5);
            WarBuild.job(() -> {
                Helicopter h = Helicopter.spawnGunship(WarBuild.level(), at, p.yaw(north), false, null);
                if (h != null) { h.setHome(at); WarBuild.keep(h); }
                WarBuild.count("gunship", h);
            });
        }
        // phase 11F (Ethan, 15 Oct): the Captain's helicopter waits on its gold helipad from the build on (its crew aboard:
        // the gold-helmet pilot and 4 door gunners; the ramp gun is his)
        Vec3 cap = p.at(-13 + 7.5, 1, -96 + 7.5);
        WarBuild.job(() -> {
            if (Helicopter.helipad == null) Helicopter.helipad = cap;
            Helicopter h = Helicopter.ensureCaptain(WarBuild.level(), true);
            if (h != null) { WarBuild.keep(h); WarBuild.log("base: the Captain's helicopter on its helipad at " + h.blockPosition().toShortString()); }
        });
        // the heavy tank in its hangar (crewed, 2 small tanks docked), 4 tanks in the yard, 4 howitzers
        WarBuild.job(() -> {
            BigTank bt = place(WarBuild.level(), ModEntities.BIG_TANK, p.at(-40, 1, -68), p.yaw(north), "big tank");
            if (bt != null) WarBuild.job(bt::crewUp);
        });
        for (int i = 0; i < 4; i++) { Vec3 at = p.c(-64 + i * 9, 1, -32); WarBuild.job(() -> place(WarBuild.level(), ModEntities.TANK, at, p.yaw(north), "tank")); }
        for (int[] q : PITS) {
            Vec3 at = p.c(q[0] + 3, 1, q[1] + 3);
            WarBuild.job(() -> WarBuild.count("howitzer", WarBuild.keep(Howitzer.spawn(WarBuild.level(), at, p.yaw(north)))));
        }
        // the motor pool: 6 gun humvees, 4 troop humvees, 2 more troop humvees (the jeeps), 2 troop trucks, 2 cars
        WarBuild.job(() -> {
            ServerLevel l = WarBuild.level();
            int i = 0;
            for (int cz : POOL_Z) for (int cx : POOL_X) {
                Vec3 at = p.at(cx + 0.5, 1, cz + 0.5);
                float yaw = p.yaw(east);
                int paint = (i % 2 == 0) ? Humvee.TAN : Humvee.OLIVE;
                if (i < 6) WarBuild.count("gun humvee", WarBuild.keep(Humvee.spawn(l, at, yaw, true, paint, false, 0)));
                else if (i < 12) WarBuild.count("troop humvee", WarBuild.keep(Humvee.spawn(l, at, yaw, false, paint, false, 0)));
                else if (i < 14) WarBuild.count("troop truck", WarBuild.keep(TroopTruck.spawn(l, at, yaw, 0)));
                else place(l, ModEntities.CAR, at, yaw, "car");
                i++;
            }
        });
        // the soldiers: 24 on the parade ground (10 rifle, 8 gunner, 6 pistol), 4 at the gate, 12 machine gunners and
        // 4 snipers on the towers, 4 medics at the tent, 3 engineers at the workshop
        WarBuild.job(() -> {
            ServerLevel l = WarBuild.level();
            int n = 0;
            int[] rows = {-46, -42, -38, -34};
            for (int r = 0; r < 4; r++) for (int c = 0; c < 6; c++) {
                Soldier.Kind k = n < 10 ? Soldier.Kind.RIFLEMAN : n < 18 ? Soldier.Kind.GUNNER : Soldier.Kind.PISTOLEER;
                soldier(p, l, -6.5 + c * 3 + 0.5 + 1, rows[r] + 0.5 - 1, 1, k, north);
                n++;
            }
            for (int s = 0; s < 2; s++) {
                soldier(p, l, GATE_X1 - 1.5, -94.5 + s * 2, 1, Soldier.Kind.RIFLEMAN, north);
                soldier(p, l, GATE_X2 + 2.5, -94.5 + s * 2, 1, Soldier.Kind.RIFLEMAN, north);
            }
            for (int t = 0; t < TOWERS.length; t++) {
                int cx = TOWERS[t][0], cz = TOWERS[t][1];
                int ux = t >= 4 ? Integer.signum(cx) : 0, uz = t >= 4 ? 0 : Integer.signum(cz), vx = -uz, vz = ux;
                float out = CityBuilder.yawTo(ux, uz);
                for (int s = -1; s <= 1; s += 2) soldier(p, l, cx + 0.5 + ux * 1.5 + vx * 1.5 * s, cz + 0.5 + uz * 1.5 + vz * 1.5 * s, WALL_H + 1, Soldier.Kind.GUNNER, out);
                if (t < 4) soldier(p, l, cx + 0.5 - ux, cz + 0.5 - uz, WALL_H + 1, Soldier.Kind.SNIPER, out);
            }
            for (int i = 0; i < 4; i++) soldier(p, l, -65.5 + i * 3, 82.5, 1, Soldier.Kind.MEDIC, north);
            for (int i = 0; i < 3; i++) soldier(p, l, -37.5 + i * 3, 88.5, 1, Soldier.Kind.ENGINEER, north);
            WarBuild.log("base: units spawned " + WarBuild.BUILT);
        });
    }
}
