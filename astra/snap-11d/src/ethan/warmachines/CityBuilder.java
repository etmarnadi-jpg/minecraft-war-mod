package ethan.warmachines;

import ethan.warmachines.entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static ethan.warmachines.Plot.*;

/**
 * War phase 10: Stonehaven, the villagers' walled city (SPEC-10). Built in the city's frame: centre (0, 0), local -z the
 * keep's end (north), local +z the main gate and the road to the base (south), +x the east postern. The wall is a rounded
 * square (inner face 100 from the centre, corners of radius 16), 4 thick and 10 high with a 3-wide wall-walk and
 * crenellations; a dry ditch 4 deep and 6 wide outside it; 4 round corner towers, square towers mid north, mid west and
 * over the east postern, a gatehouse of two towers at the main gate; streets, 40 houses, market, church, keep, barracks
 * and training yard, forge, farms, windmill, stable, tavern, library; then the people and the defenders.
 */
final class CityBuilder {
    private CityBuilder() {}

    static final int H = 100, R = 16, WALL_T = 4, WALL_H = 10, DITCH_IN = 6, DITCH_OUT = 12, DITCH_D = 4, TOWER_H = 18;
    static final int[][] CORNERS = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
    static final int CT = 97;   // corner tower centres at (+-97, +-97)
    static final double CR = 7; // their radius

    /** Signed distance to the wall's inner face (negative inside the city). */
    static double sd(double x, double z) {
        double qx = Math.abs(x) - (H - R), qz = Math.abs(z) - (H - R);
        double ox = Math.max(qx, 0), oz = Math.max(qz, 0);
        return Math.sqrt(ox * ox + oz * oz) + Math.min(Math.max(qx, qz), 0) - R;
    }

    /** A point (local x, z) on the line where sd = d, in direction a (radians, 0 = +x). */
    static int[] onWall(double a, double d) {
        double cx = Math.cos(a), cz = Math.sin(a);
        for (double t = 0; t < 160; t += 0.25) if (sd(t * cx, t * cz) >= d) return new int[]{(int) Math.floor(t * cx), (int) Math.floor(t * cz)};
        return new int[]{0, 0};
    }

    static float yawTo(double dx, double dz) { return (float) Math.toDegrees(Math.atan2(-dx, dz)); }

    /** Reserved rectangles: {x1, z1, x2, z2}. Houses keep clear of them. */
    static final List<int[]> RESERVED = new ArrayList<>();
    static boolean free(int x1, int z1, int x2, int z2, int gap) {
        for (int[] r : RESERVED) if (x1 - gap <= r[2] && x2 + gap >= r[0] && z1 - gap <= r[3] && z2 + gap >= r[1]) return false;
        return sd(x1, z1) < -10 && sd(x2, z1) < -10 && sd(x1, z2) < -10 && sd(x2, z2) < -10;
    }

    // places, kept for the units
    static final List<Object[]> HOUSES = new ArrayList<>();   // {Plot frame, w, d, beds, profession, kind}
    static final List<int[]> LOTS = new ArrayList<>();
    static final java.util.Set<String> CAMS = new java.util.HashSet<>();
    static final int[][] SOUTH_CATS = {{-30, 84}, {30, 84}}, EAST_CATS = {{84, -30}, {84, 30}};
    static final int[][] TREBS = {{-37, -75}, {37, -75}};

    static void build(Plot p) {
        RESERVED.clear(); HOUSES.clear(); CAMS.clear();
        // keep, its ward, farms, special buildings: reserved first
        RESERVED.add(new int[]{-22, -92, 21, -49});                 // keep
        for (int[] t : TREBS) RESERVED.add(new int[]{t[0] - 6, t[1] - 6, t[0] + 6, t[1] + 6});
        RESERVED.add(new int[]{-48, -92, 48, -56});                 // the keep's ward
        RESERVED.add(new int[]{-85, -85, -60, -60});                // farms
        RESERVED.add(new int[]{59, -85, 84, -60});
        for (int[] c : SOUTH_CATS) RESERVED.add(new int[]{c[0] - 5, c[1] - 5, c[0] + 5, c[1] + 5});
        for (int[] c : EAST_CATS) RESERVED.add(new int[]{c[0] - 5, c[1] - 5, c[0] + 5, c[1] + 5});
        RESERVED.add(new int[]{-36, -40, -19, -10});                // church (with its tower)
        RESERVED.add(new int[]{5, -48, 48, -5});                    // barracks and training yard
        RESERVED.add(new int[]{10, 10, 43, 43});                    // market
        RESERVED.add(new int[]{-80, -34, -68, -20});                // windmill
        RESERVED.add(new int[]{-72, 5, -57, 17});                   // tavern
        RESERVED.add(new int[]{-42, 5, -25, 17});                   // library
        RESERVED.add(new int[]{5, 56, 17, 71});                     // forge
        RESERVED.add(new int[]{57, -48, 76, -20});                  // stable and paddock
        RESERVED.add(new int[]{-14, 86, 14, 99});                   // inside the main gate
        RESERVED.add(new int[]{86, -10, 99, 10});                   // inside the east postern
        // the houses, shops and inns in rows along every street and the side lanes (CityPlan)
        LOTS.clear();
        LOTS.addAll(CityPlan.plan(RESERVED));

        p.then(() -> WarBuild.log("city: walls and ditch"));
        walls(p);
        p.then(() -> WarBuild.log("city: streets"));
        streets(p);
        WarBuild.job(() -> { towers(p); gates(p); stairsUp(p); });
        WarBuild.job(() -> keep(p));
        WarBuild.job(() -> { church(p.lot(-34, -37, -21, -10, 2)); market(p); });
        WarBuild.job(() -> { barracks(p); farms(p); windmill(p); });
        WarBuild.job(() -> { tavern(p); library(p); forge(p); stable(p); platforms(p); });
        WarBuild.job(() -> houses(p));
        WarBuild.job(() -> { for (int[] w : CityPlan.WELLS) well(p, w[0], w[1]); for (int[] q : CityPlan.SQUARES) { p.lampPost(q[0], q[1], 1); p.lampPost(q[2], q[3], 1); } });
        WarBuild.job(() -> gardens(p));
        // the places the war uses
        WarBuild.site("citygate", p.pos(0, 1, 104));
        WarBuild.site("citypostern", p.pos(104, 1, 0));
        WarBuild.site("barracks", p.pos(4, 1, -36));
        int[][] mil = {{28, -40}, {40, -40}, {28, -14}, {40, -14}};
        for (int[] m : mil) WarBuild.site("militia", p.pos(m[0], 1, m[1]));
    }

    // ------------------------------------------------------------------ the wall and the ditch
    private static void walls(Plot p) {
        int E = DITCH_OUT + H + 2;
        for (int x0 = -E; x0 <= E; x0 += 8) {
            final int xa = x0;
            WarBuild.job(() -> {
                for (int x = xa; x < xa + 8 && x <= E; x++) for (int z = -E; z <= E; z++) {
                    double d = sd(x, z);
                    if (d < -0.01 || d >= DITCH_OUT) continue;
                    boolean southGate = z > 0 && Math.abs(x) <= 6, eastGate = x > 0 && Math.abs(z) <= 4;
                    if (d < 3) {            // the wall-walk part, solid up to the walk
                        p.fill(x, -1, z, x, WALL_H - 1, z, STONE_WALL);
                        p.set(x, WALL_H, z, Blocks.STONE_BRICKS.defaultBlockState());
                    } else if (d < 4.6) {   // the outer parapet with merlons
                        p.fill(x, -1, z, x, WALL_H + 1, z, STONE_WALL);
                        int t = Math.abs(z) > Math.abs(x) ? x : z;
                        if (Math.floorMod(t, 2) == 0) p.set(x, WALL_H + 2, z, STONE_WALL.at(p.wx(x, z), p.oy + WALL_H + 2, p.wz(x, z)));
                        else if (Math.floorMod(t, 12) == 5) p.set(x, WALL_H + 2, z, lantern(false));
                    } else if (d >= DITCH_IN) {
                        if (southGate || eastGate) { p.set(x, 0, z, GRAVEL_ROAD.at(p.wx(x, z), 0, p.wz(x, z))); continue; }
                        for (int y = 0; y >= 1 - DITCH_D; y--) p.air(x, y, z);
                        p.set(x, -DITCH_D, z, hash(x, 3, z) < 0.3 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                    }
                }
            });
        }
    }

    private static boolean street(int x, int z) {
        double d = sd(x, z);
        if (d >= -3) return false;
        if (d >= -8) return true;                                   // the ring
        if (CityPlan.inLane(x, z)) return true;                      // the side lanes and their squares
        if (Math.abs(x) <= 3 && z >= -50) return true;              // main street (to the keep's gate)
        if (Math.abs(z) <= 3) return true;                          // cross street
        if (Math.abs(Math.abs(x) - 52) <= 2 && z > -56) return true;
        return Math.abs(Math.abs(z) - 52) <= 2 && (z > 0 || z > -56 && !inReserved(x, z));
    }
    private static boolean mainStreet(int x, int z) {
        for (int[] q : CityPlan.SQUARES) if (x >= q[0] && x <= q[2] && z >= q[1] && z <= q[3]) return true;
        return sd(x, z) < -8 && ((Math.abs(x) <= 3 && z >= -50) || Math.abs(z) <= 3);
    }

    private static void streets(Plot p) {
        for (int x0 = -H; x0 <= H; x0 += 16) {
            final int xa = x0;
            WarBuild.job(() -> {
                for (int x = xa; x < xa + 16 && x <= H; x++) for (int z = -H; z <= H; z++) {
                    if (!street(x, z)) continue;
                    p.set(x, 0, z, mainStreet(x, z) ? PAVING.at(p.wx(x, z), 0, p.wz(x, z)) : LANE.at(p.wx(x, z), 0, p.wz(x, z)));
                }
                // lamp posts: every 12 along the main streets' edges, every 16 round the ring
                for (int x = xa; x < xa + 16 && x <= H; x++) for (int z = -H; z <= H; z++) {
                    boolean lamp = false;
                    if (Math.abs(x) == 4 && z > -48 && z < 96 && Math.floorMod(z, 12) == 6 && Math.abs(z) > 5) lamp = true;
                    if (Math.abs(z) == 4 && x > -94 && x < 96 && Math.floorMod(x, 12) == 6 && Math.abs(x) > 5) lamp = true;
                    double d = sd(x, z);
                    if (d >= -9.5 && d < -8.5 && Math.floorMod(x + z, 16) == 0) lamp = true;
                    if (lamp && !street(x, z) && !inReserved(x, z)) p.lampPost(x, z, 1);
                }
            });
        }
    }
    private static boolean inReserved(int x, int z) { for (int[] r : RESERVED) if (x >= r[0] && x <= r[2] && z >= r[1] && z <= r[3]) return true; return false; }

    // ------------------------------------------------------------------ towers, gates, stairs
    private static void roundTower(Plot p, int cx, int cz, double r) {
        int R0 = (int) Math.ceil(r);
        for (int dx = -R0; dx <= R0; dx++) for (int dz = -R0; dz <= R0; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > r + 0.5) continue;
            int x = cx + dx, z = cz + dz;
            boolean shell = d > r - 1.2;
            for (int y = -DITCH_D; y <= 0; y++) p.set(x, y, z, STONE_WALL.at(p.wx(x, z), p.oy + y, p.wz(x, z)));
            for (int y = 1; y <= TOWER_H; y++) {
                if (shell || y == WALL_H || y == TOWER_H) p.set(x, y, z, STONE_WALL.at(p.wx(x, z), p.oy + y, p.wz(x, z)));
                else p.air(x, y, z);
            }
            if (d > r - 0.6) {
                p.set(x, TOWER_H + 1, z, STONE_WALL.at(p.wx(x, z), p.oy + TOWER_H + 1, p.wz(x, z)));
                double ang = Math.atan2(dz, dx);
                if (Math.floorMod((int) Math.floor(ang * r / 1.5), 2) == 0) p.set(x, TOWER_H + 2, z, STONE_WALL.at(p.wx(x, z), p.oy + TOWER_H + 2, p.wz(x, z)));
            }
            // doors where the wall-walk meets the shell, and arrow slits
            double ws = sd(x, z);
            if (shell && ws >= 0 && ws < 3) { p.air(x, WALL_H + 1, z); p.air(x, WALL_H + 2, z); }
            if (shell && (dx == 0 || dz == 0) && sd(x, z) > 2) { p.air(x, 5, z); p.air(x, 6, z); p.air(x, 14, z); p.air(x, 15, z); }
        }
        // ladder inside, toward the city
        int lx = cx - (int) Math.signum(cx) * (int) (r - 2), lz = cz;
        Direction toWall = cx > 0 ? Direction.WEST : Direction.EAST;   // the ladder hangs on the shell toward the city? it faces into the tower
        int wallX = lx - (cx > 0 ? 1 : -1);
        p.set(wallX, 1, lz, STONE_WALL.at(0, 0, 0));
        for (int y = 1; y <= TOWER_H; y++) { if (y > 1) p.set(wallX, y, lz, Blocks.STONE_BRICKS.defaultBlockState()); p.set(lx, y, lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, toWall.getOpposite())); }
        p.set(lx, TOWER_H + 1, lz, AIR);
        p.set(cx, TOWER_H - 1, cz, lantern(true));
        p.set(cx, WALL_H - 1, cz, lantern(true));
        // a door at the foot, toward the city
        int[] in = towardCentre(cx, cz, r);
        p.air(in[0], 1, in[1]); p.air(in[0], 2, in[1]);
    }

    private static int[] towardCentre(int cx, int cz, double r) {
        double l = Math.hypot(cx, cz);
        return new int[]{(int) Math.round(cx - cx / l * (r - 0.5)), (int) Math.round(cz - cz / l * (r - 0.5))};
    }

    /** A square tower x1..x2, z1..z2, solid shell, floors at the wall-walk and the top, crenellations, a ladder at (lx, lz). */
    private static void squareTower(Plot p, int x1, int z1, int x2, int z2, int lx, int lz, Direction ladderFacing) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean shell = x == x1 || x == x2 || z == z1 || z == z2;
            for (int y = -DITCH_D; y <= 0; y++) p.set(x, y, z, STONE_WALL.at(p.wx(x, z), p.oy + y, p.wz(x, z)));
            for (int y = 1; y <= TOWER_H; y++) {
                if (shell || y == WALL_H || y == TOWER_H) p.set(x, y, z, STONE_WALL.at(p.wx(x, z), p.oy + y, p.wz(x, z)));
                else p.air(x, y, z);
            }
            double ws = sd(x, z);
            if (shell && ws >= 0 && ws < 3) { p.air(x, WALL_H + 1, z); p.air(x, WALL_H + 2, z); }
        }
        p.crenels(x1, z1, x2, z2, TOWER_H + 1, STONE_WALL);
        // corbels: a ring of upside-down stairs under the parapet
        for (int x = x1; x <= x2; x++) { p.set(x, TOWER_H - 1, z1 - 1, stairs(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, true)); p.set(x, TOWER_H - 1, z2 + 1, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, true)); }
        for (int z = z1; z <= z2; z++) { p.set(x1 - 1, TOWER_H - 1, z, stairs(Blocks.STONE_BRICK_STAIRS, Direction.EAST, true)); p.set(x2 + 1, TOWER_H - 1, z, stairs(Blocks.STONE_BRICK_STAIRS, Direction.WEST, true)); }
        for (int y = 1; y <= TOWER_H; y++) p.set(lx, y, lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, ladderFacing));
        int cx = (x1 + x2) / 2, cz = (z1 + z2) / 2;
        p.set(cx, TOWER_H - 1, cz, lantern(true));
        p.set(cx, WALL_H - 1, cz, lantern(true));
        // arrow slits on the outer faces
        for (int y : new int[]{5, 6, 14, 15}) { p.air(cx, y, z1); p.air(cx, y, z2); p.air(x1, y, cz); p.air(x2, y, cz); }
    }

    private static void towers(Plot p) {
        for (int[] c : CORNERS) roundTower(p, c[0] * CT, c[1] * CT, CR);
        for (int[] c : CORNERS) for (int y : new int[]{1, WALL_H + 1}) {
            int cx = c[0] * CT, cz = c[1] * CT;
            Interiors.guardRoom(p, cx - 3, cz - 3, cx + 3, cz + 3, y, false);
            WarBuild.room(false, "tower-" + (cx > 0 ? "E" : "W") + (cz > 0 ? "S" : "N") + "-" + y, p, cx - 4, y, cz - 4, cx + 4, y + WALL_H - 3, cz + 4);
        }

        // mid north and mid west (11 x 11 on the wall line), the east postern tower (13 x 13)
        squareTower(p, -5, -107, 5, -97, 0, -96 + 0, Direction.SOUTH);
        p.air(0, 1, -97); p.air(0, 2, -97); p.air(1, 1, -97); p.air(1, 2, -97);
        squareTower(p, -107, -5, -97, 5, -96, 0, Direction.EAST);
        p.air(-97, 1, 1); p.air(-97, 2, 1);
        squareTower(p, 96, -6, 108, 6, 97, 5, Direction.EAST);
        towerRooms(p, -5, -107, 5, -97, "tower-N", 0, true);
        towerRooms(p, -107, -5, -97, 5, "tower-W", 0, true);
        towerRooms(p, 96, -6, 108, 6, "tower-postern", 1, false);
    }

    /** Guard rooms in a square tower's floors (ground floor too when `ground`), clear of its ladder (`ladder` 2 west, 3 east inside). */
    private static void towerRooms(Plot p, int x1, int z1, int x2, int z2, String name, int ladder, boolean ground) {
        int a1 = x1 + 1, a2 = x2 - 1, b1 = z1 + 1, b2 = z2 - 1;
        if (ladder == 1) { a1 = x1 + 2; b2 = z2 - 2; }
        if (ladder == 2) a2 = x2 - 2;
        if (ladder == 3) a1 = x1 + 2;
        for (int y : ground ? new int[]{1, WALL_H + 1} : new int[]{WALL_H + 1}) {
            Interiors.guardRoom(p, a1, b1, a2, b2, y, false);
            WarBuild.room(false, name + "-" + y, p, x1 + 1, y, z1 + 1, x2 - 1, y + WALL_H - 3, z2 - 1);
        }
    }

    private static void gates(Plot p) {
        // the gatehouse: two towers beside a 9-wide, 9-tall gate; closed: iron portcullis outside, oak doors behind
        squareTower(p, -14, 96, -6, 106, -7, 97, Direction.WEST);
        squareTower(p, 6, 96, 14, 106, 7, 97, Direction.EAST);
        for (int x = -5; x <= 5; x++) for (int z = 96; z <= 106; z++) {
            for (int y = -DITCH_D; y <= 0; y++) p.set(x, y, z, Blocks.STONE_BRICKS.defaultBlockState());
            p.fill(x, 1, z, x, WALL_H, z, STONE_WALL);
            p.set(x, 0, z, PAVING.at(p.wx(x, z), 0, p.wz(x, z)));
        }
        p.crenels(-5, 96, 5, 106, WALL_H + 1, STONE_WALL);
        for (int x = -4; x <= 4; x++) for (int z = 96; z <= 106; z++) for (int y = 1; y <= 9; y++) {
            int ax = Math.abs(x);
            boolean open = ax <= 2 ? y <= 9 : ax == 3 ? y <= 8 : y <= 7;
            if (open) p.air(x, y, z);
        }
        for (int x = -4; x <= 4; x++) for (int y = 1; y <= 9; y++) {
            int ax = Math.abs(x);
            boolean open = ax <= 2 ? y <= 9 : ax == 3 ? y <= 8 : y <= 7;
            if (!open) continue;
            p.set(x, y, 105, Blocks.IRON_BARS.defaultBlockState());   // the portcullis (closed)
            p.set(x, y, 99, (x == -1 || x == 1) ? log(Blocks.DARK_OAK_LOG, Direction.Axis.Y) : y == 3 || y == 7 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        p.set(0, 5, 98, lantern(false));
        p.set(-3, 6, 98, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH));
        p.set(3, 6, 98, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH));
        // the city's banners over the gate, outside
        for (int x : new int[]{-3, 3}) p.wallBanner(x, 9, 107, Direction.SOUTH, DyeColor.BLUE, BannerPatterns.CROSS, DyeColor.WHITE, BannerPatterns.BORDER, DyeColor.WHITE);
        // the east postern: 5 wide, 5 tall through its tower; an oak gate with a door in the middle (closed)
        for (int x = 96; x <= 108; x++) for (int z = -2; z <= 2; z++) for (int y = 1; y <= 5; y++) {
            boolean open = Math.abs(z) <= 1 || y <= 4;
            if (open) p.air(x, y, z);
        }
        for (int x = 96; x <= 108; x++) for (int z = -2; z <= 2; z++) p.set(x, 0, z, PAVING.at(p.wx(x, z), 0, p.wz(x, z)));
        for (int z = -2; z <= 2; z++) for (int y = 1; y <= 5; y++) {
            boolean open = Math.abs(z) <= 1 || y <= 4;
            if (!open) continue;
            p.set(104, y, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        p.door(104, 1, 0, Blocks.SPRUCE_DOOR, Direction.EAST, false);
        p.wallBanner(109, 7, -3, Direction.EAST, DyeColor.BLUE, BannerPatterns.CROSS, DyeColor.WHITE);
        p.wallBanner(109, 7, 3, Direction.EAST, DyeColor.BLUE, BannerPatterns.CROSS, DyeColor.WHITE);
        towerRooms(p, -14, 96, -6, 106, "gatehouse-W", 2, true);
        towerRooms(p, 6, 96, 14, 106, "gatehouse-E", 3, true);
    }

    /** Stairs from the street up to the wall-walk: two on each side. */
    private static void stairsUp(Plot p) {
        int[][] at = {{-44, 0}, {30, 0}, {-40, 1}, {40, 1}, {-60, 2}, {50, 2}, {-40, 3}, {40, 3}};
        for (int[] a : at) {
            int k = a[0];
            Plot s = switch (a[1]) {
                case 0 -> p.sub(k, -99, 0);
                case 1 -> p.sub(99, k, 1);
                case 2 -> p.sub(k, 99, 2);
                default -> p.sub(-99, k, 3);
            };
            for (int i = 0; i < WALL_H; i++) for (int w = 0; w <= 1; w++) {
                for (int y = 1; y <= i; y++) s.set(i, y, w, STONE_WALL.at(s.wx(i, w), s.oy + y, s.wz(i, w)));
                s.set(i, i + 1, w, stairs(Blocks.STONE_BRICK_STAIRS, Direction.EAST, false));
                for (int y = i + 2; y <= i + 4 && y <= WALL_H + 2; y++) s.air(i, y, w);
            }
        }
    }

    // ------------------------------------------------------------------ the keep
    private static void keep(Plot p) {
        int x1 = -20, x2 = 19, z1 = -90, z2 = -51, top = 24;
        int[][] ct;
        Mix W = STONE_WALL;
        p.fill(x1, 0, z1, x2, 0, z2, Blocks.POLISHED_ANDESITE.defaultBlockState());
        p.fill(x1 + 2, 1, z1 + 2, x2 - 2, top - 1, z2 - 2, AIR);
        for (int t = 0; t < 2; t++) p.walls(x1 + t, 1, z1 + t, x2 - t, top, z2 - t, W);
        p.fill(x1 + 2, top, z1 + 2, x2 - 2, top, z2 - 2, Blocks.STONE_BRICKS.defaultBlockState());
        p.crenels(x1, z1, x2, z2, top + 1, W);
        // inner walls between the hall (x -7..6) and the wings, with arches; wing floors at 8 and 16
        for (int x : new int[]{-8, 7}) {
            p.fill(x, 1, z1 + 2, x, top - 1, z2 - 2, W);
            for (int z = z1 + 5; z <= z2 - 4; z += 6) { p.fill(x, 1, z, x, 4, z + 1, AIR); p.set(x, 5, z, stairs(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, true)); p.set(x, 5, z + 1, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, true)); }
        }
        for (int y : new int[]{8, 16}) { p.fill(x1 + 2, y, z1 + 2, -9, y, z2 - 2, Blocks.SPRUCE_PLANKS.defaultBlockState()); p.fill(8, y, z1 + 2, x2 - 2, y, z2 - 2, Blocks.SPRUCE_PLANKS.defaultBlockState()); }
        // windows on the outer walls (each floor) and tall ones in the hall's ends
        for (int z = z1 + 5; z <= z2 - 5; z += 5) for (int y0 : new int[]{3, 11, 19}) for (int x : new int[]{x1, x1 + 1, x2 - 1, x2}) {
            p.set(x, y0, z, Blocks.GLASS_PANE.defaultBlockState()); p.set(x, y0 + 1, z, Blocks.GLASS_PANE.defaultBlockState());
        }
        for (int x = -4; x <= 3; x += 7) for (int y = 9; y <= 20; y++) for (int dx = 0; dx <= 1; dx++) for (int z : new int[]{z2 - 1, z2, z1, z1 + 1}) {
            DyeColor c = (y + dx) % 3 == 0 ? DyeColor.WHITE : (y % 2 == 0 ? DyeColor.BLUE : DyeColor.LIGHT_BLUE);
            p.set(x + dx, y, z, glassPane(c));
        }
        // the gate (open arch) on the south face
        for (int x = -2; x <= 1; x++) for (int z = z2 - 1; z <= z2; z++) for (int y = 1; y <= 5; y++) p.air(x, y, z);
        for (int x = -2; x <= 1; x++) p.set(x, 6, z2 - 1, Blocks.IRON_BARS.defaultBlockState());   // the portcullis, raised
        p.set(-3, 4, z2 + 1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
        p.set(2, 4, z2 + 1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
        p.wallBanner(-4, 8, z2 + 1, Direction.SOUTH, DyeColor.WHITE, BannerPatterns.STRIPE_CENTER, DyeColor.BLUE, BannerPatterns.BORDER, DyeColor.BLUE);
        p.wallBanner(3, 8, z2 + 1, Direction.SOUTH, DyeColor.WHITE, BannerPatterns.STRIPE_CENTER, DyeColor.BLUE, BannerPatterns.BORDER, DyeColor.BLUE);
        // the hall: pillars, red carpet, chandeliers, banners, the throne on its dais
        for (int z = z1 + 6; z <= z2 - 4; z += 6) for (int x : new int[]{-6, 5}) {
            p.fill(x, 1, z, x, top - 2, z, Blocks.STONE_BRICKS.defaultBlockState());
            p.set(x, top - 1, z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            p.wallBanner(x + (x < 0 ? 1 : -1), 9, z, x < 0 ? Direction.EAST : Direction.WEST, DyeColor.BLUE, BannerPatterns.STRIPE_CENTER, DyeColor.WHITE, BannerPatterns.FLOWER, DyeColor.WHITE);
        }
        p.fill(-1, 1, z1 + 7, 0, 1, z2 - 2, carpet(DyeColor.RED));
        for (int z = z1 + 9; z <= z2 - 6; z += 10) { for (int y = top - 5; y <= top - 1; y++) p.set(-1, y, z, Blocks.IRON_CHAIN.defaultBlockState()); p.set(-1, top - 6, z, lantern(true)); }
        p.fill(-4, 1, z1 + 2, 3, 1, z1 + 6, Blocks.POLISHED_ANDESITE.defaultBlockState());
        for (int x = -4; x <= 3; x++) p.set(x, 1, z1 + 6, stairs(Blocks.POLISHED_ANDESITE_STAIRS, Direction.NORTH, false));
        p.fill(-2, 2, z1 + 2, 1, 2, z1 + 4, Blocks.POLISHED_ANDESITE.defaultBlockState());
        for (int x = -2; x <= 1; x++) p.set(x, 2, z1 + 4, stairs(Blocks.POLISHED_ANDESITE_STAIRS, Direction.NORTH, false));
        p.set(-1, 3, z1 + 2, stairs(Blocks.QUARTZ_STAIRS, Direction.NORTH, false));
        p.set(0, 3, z1 + 2, stairs(Blocks.QUARTZ_STAIRS, Direction.NORTH, false));
        p.set(-2, 3, z1 + 2, Blocks.GOLD_BLOCK.defaultBlockState()); p.set(1, 3, z1 + 2, Blocks.GOLD_BLOCK.defaultBlockState());
        p.set(-2, 4, z1 + 2, lantern(false)); p.set(1, 4, z1 + 2, lantern(false));
        for (int x = -3; x <= 2; x += 5) p.wallBanner(x, 7, z1 + 2, Direction.SOUTH, DyeColor.BLUE, BannerPatterns.CROSS, DyeColor.WHITE, BannerPatterns.BORDER, DyeColor.WHITE);
        // west wing ground floor: the armory
        for (int z = z1 + 3; z <= z2 - 3; z += 3) {
            p.chest(x1 + 2, 1, z, Direction.EAST, be -> {
                be.setItem(0, new ItemStack(Items.IRON_SWORD)); be.setItem(1, new ItemStack(Items.SHIELD)); be.setItem(2, new ItemStack(Items.BOW));
                be.setItem(3, new ItemStack(Items.ARROW, 32)); be.setItem(4, new ItemStack(Items.IRON_HELMET)); be.setItem(5, new ItemStack(Items.IRON_CHESTPLATE));
            });
            p.set(x1 + 2, 2, z + 1, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        }
        p.set(-12, 1, z1 + 6, facing(Blocks.ANVIL, Direction.NORTH));
        p.set(-12, 1, z1 + 10, Blocks.SMITHING_TABLE.defaultBlockState());
        p.set(-12, 1, z1 + 14, Blocks.GRINDSTONE.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
        for (int z = z1 + 4; z <= z2 - 4; z += 2) p.set(-10, 1, z, z % 4 == 0 ? Blocks.SPRUCE_FENCE.defaultBlockState() : Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.WEST).setValue(TrapDoorBlock.OPEN, true));
        p.wallSign(-9 + 0, 3, z2 - 3, Direction.EAST, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "ARMORY", "of the keep");
        // east wing ground floor and the upper floors: the knights' quarters
        int bedN = 0;
        for (int z = z1 + 3; z <= z2 - 4; z += 3) {
            p.bed(x2 - 3, 1, z, Direction.EAST, DyeColor.BLUE); p.bed(x2 - 3, 9, z, Direction.EAST, DyeColor.CYAN);
            p.bed(x1 + 2, 9, z, Direction.WEST, DyeColor.BLUE);
            bedN += 3;
        }
        p.set(10, 1, z1 + 4, Blocks.CRAFTING_TABLE.defaultBlockState());
        p.set(10, 1, z2 - 4, Blocks.SPRUCE_FENCE.defaultBlockState()); p.set(10, 2, z2 - 4, Blocks.OAK_PRESSURE_PLATE.defaultBlockState());
        p.set(11, 1, z2 - 4, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST, false));
        for (int z = z1 + 8; z <= z2 - 6; z += 12) { p.set(-13, 7, z, lantern(true)); p.set(12, 7, z, lantern(true)); p.set(-13, 15, z, lantern(true)); p.set(12, 15, z, lantern(true)); p.set(-13, 23, z, lantern(true)); p.set(12, 23, z, lantern(true)); }
        // stairs in the west wing up to the floors, ladders on to the roof
        for (int i = 0; i < 8; i++) { p.set(-17, 1 + i, z2 - 4 - i, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH, false)); p.air(-17, 8, z2 - 4 - i); p.air(-16, 8, z2 - 4 - i); p.set(-16, 1 + i, z2 - 4 - i, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH, false)); }
        for (int y = 9; y <= top; y++) p.set(-10, y, z1 + 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        p.air(-10, 16, z1 + 3); p.set(-10, 16, z1 + 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        p.set(-11, 16, z1 + 3, Blocks.SPRUCE_PLANKS.defaultBlockState());
        p.set(-10, top, z1 + 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        p.set(-11, top, z1 + 3, Blocks.STONE_BRICKS.defaultBlockState());
        p.set(-10, top + 1, z1 + 3, AIR);
        // four corner towers, 9 x 9, 32 high, with pointed roofs
        ct = new int[][]{{x1 - 2, z1 - 2}, {x2 - 6, z1 - 2}, {x1 - 2, z2 - 6}, {x2 - 6, z2 - 6}};
        for (int[] c : ct) {
            int a = c[0], b = c[1];
            p.fill(a, 0, b, a + 8, 0, b + 8, Blocks.STONE_BRICKS.defaultBlockState());
            p.walls(a, 1, b, a + 8, 32, b + 8, W);
            p.fill(a + 1, 1, b + 1, a + 7, 31, b + 7, AIR);
            for (int y : new int[]{8, 16, 24, 32}) p.fill(a + 1, y, b + 1, a + 7, y, b + 7, Blocks.SPRUCE_PLANKS.defaultBlockState());
            for (int y = 1; y <= 32; y++) p.set(a + 1, y, b + 4, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
            p.set(a + 4, 7, b + 4, lantern(true)); p.set(a + 4, 15, b + 4, lantern(true)); p.set(a + 4, 23, b + 4, lantern(true)); p.set(a + 4, 31, b + 4, lantern(true));
            for (int y : new int[]{11, 12, 19, 20, 27, 28}) { p.set(a + 4, y, b, Blocks.GLASS_PANE.defaultBlockState()); p.set(a + 4, y, b + 8, Blocks.GLASS_PANE.defaultBlockState()); p.set(a, y, b + 4, Blocks.GLASS_PANE.defaultBlockState()); p.set(a + 8, y, b + 4, Blocks.GLASS_PANE.defaultBlockState()); }
            for (int k = 0; k <= 4; k++) {
                int y = 33 + k, lo = a - 1 + k, hi = a + 9 - k, lz = b - 1 + k, hz = b + 9 - k;
                if (lo > hi) break;
                if (lo == hi) { p.set(lo, y, lz, Blocks.DEEPSLATE_TILES.defaultBlockState()); p.set(lo, y + 1, lz, Blocks.END_ROD.defaultBlockState()); break; }
                for (int x = lo; x <= hi; x++) { p.set(x, y, lz, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.SOUTH, false)); p.set(x, y, hz, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.NORTH, false)); }
                for (int z = lz + 1; z < hz; z++) { p.set(lo, y, z, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.EAST, false)); p.set(hi, y, z, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.WEST, false)); }
                p.fill(lo + 1, y, lz + 1, hi - 1, y, hz - 1, Blocks.DEEPSLATE_TILES.defaultBlockState());
            }
            // doors from the keep at the foot and onto the roof
            int dx = a < 0 ? a + 8 : a, dz = b + 4;
            if (a < 0) { p.air(a + 8, 1, b + 4); p.air(a + 8, 2, b + 4); p.air(a + 9, 1, b + 4); p.air(a + 9, 2, b + 4); p.air(a + 8, top + 1, b + 4); p.air(a + 8, top + 2, b + 4); }
            else { p.air(a, 1, b + 4); p.air(a, 2, b + 4); p.air(a - 1, 1, b + 4); p.air(a - 1, 2, b + 4); p.air(a, top + 1, b + 4); p.air(a, top + 2, b + 4); }
        }
        // the central tower on the roof and the flag on top of it
        int cx1 = -4, cx2 = 3, cz1 = -75, cz2 = -68;
        p.walls(cx1, top + 1, cz1, cx2, 32, cz2, W);
        p.fill(cx1 + 1, top + 1, cz1 + 1, cx2 - 1, 31, cz2 - 1, AIR);
        p.fill(cx1, 32, cz1, cx2, 32, cz2, Blocks.STONE_BRICKS.defaultBlockState());
        p.crenels(cx1, cz1, cx2, cz2, 33, W);
        p.air(-1, top + 1, cz2); p.air(-1, top + 2, cz2); p.air(0, top + 1, cz2); p.air(0, top + 2, cz2);
        for (int y = top + 1; y <= 32; y++) p.set(-1, y, cz1 + 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        p.set(-1, 30, -71, lantern(true));
        p.banner(-1, 33, -71, 8, DyeColor.WHITE, BannerPatterns.STRIPE_CENTER, DyeColor.BLUE, BannerPatterns.STRIPE_MIDDLE, DyeColor.BLUE, BannerPatterns.BORDER, DyeColor.BLUE);
        WarBuild.site("flag", p.pos(-1, 33, -71));
        // the trebuchets' platforms in the keep's ward
        for (int[] t : TREBS) {
            p.fill(t[0] - 5, 0, t[1] - 5, t[0] + 5, 1, t[1] + 5, STONE_WALL);
            for (int k = -5; k <= 5; k++) { p.set(t[0] + k, 2, t[1] - 5, slab(Blocks.STONE_BRICK_SLAB, false)); p.set(t[0] + k, 2, t[1] + 5, slab(Blocks.STONE_BRICK_SLAB, false)); p.set(t[0] - 5, 2, t[1] + k, slab(Blocks.STONE_BRICK_SLAB, false)); p.set(t[0] + 5, 2, t[1] + k, slab(Blocks.STONE_BRICK_SLAB, false)); }
            for (int k = -2; k <= 2; k++) p.set(t[0] + k, 1, t[1] + 6, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH, false));
            for (int[] c : new int[][]{{-5, -5}, {5, -5}, {-5, 5}, {5, 5}}) { p.set(t[0] + c[0], 2, t[1] + c[1], Blocks.STONE_BRICK_WALL.defaultBlockState()); p.set(t[0] + c[0], 3, t[1] + c[1], lantern(false)); }
            for (int k = 0; k < 4; k++) p.set(t[0] - 4 + k * 2, 2, t[1] + 4, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        }
        // the ward: paved, with a well of the keep and lamp posts
        keepInside(p, x1, x2, z1, z2, top, ct);
        p.then(() -> WarBuild.log("city: the keep built"));
    }

    /** The keep's rooms: the hall's banquet tables and fireplaces, the wings' floors, the corner towers' guard rooms. */
    private static void keepInside(Plot p, int x1, int x2, int z1, int z2, int top, int[][] ct) {
        // the hall: two long banquet tables with benches, a fireplace in each side wall
        for (int z = z1 + 12; z <= z2 - 11; z++) for (int tx : new int[]{-3, 2}) {
            Interiors.table(p, tx, 1, z);
            if (z % 2 == 0) { Interiors.chair(p, tx - 1, 1, z, Direction.WEST); Interiors.chair(p, tx + 1, 1, z, Direction.EAST); }
        }
        for (int fx : new int[]{-7, 6}) {
            p.set(fx, 1, -59, Blocks.BRICKS.defaultBlockState()); p.set(fx, 1, -57, Blocks.BRICKS.defaultBlockState());
            p.fill(fx, 2, -59, fx, top - 1, -57, Blocks.BRICKS.defaultBlockState());   // the chimney breast up to the roof
            p.set(fx, 1, -58, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, false));
            p.set(fx, 1, -56, Interiors.barrel());
        }
        for (int z = z1 + 14; z <= z2 - 12; z += 8) { Interiors.hang(p, -3, 6, z); Interiors.hang(p, 2, 6, z); for (int y = 7; y <= top - 1; y++) { p.set(-3, y, z, Blocks.IRON_CHAIN.defaultBlockState()); p.set(2, y, z, Blocks.IRON_CHAIN.defaultBlockState()); } }
        WarBuild.room(false, "keep-hall", p, -7, 1, z1 + 2, 6, 12, z2 - 2);
        WarBuild.camera(false, "keep", p, -1, 1, z2 - 3, -1, 3, z1 + 2);
        // the armory (west wing, ground floor) has its racks; the knights' quarters (east wing): chests, a rug, banners
        WarBuild.room(false, "keep-armory", p, x1 + 2, 1, z1 + 2, -9, 7, z2 - 2);
        for (int z = z1 + 3; z <= z2 - 4; z += 6) p.chest(x2 - 4, 1, z, Direction.WEST, null);
        p.fill(10, 1, z1 + 8, 13, 1, z1 + 14, carpet(DyeColor.BLUE));
        p.wallBanner(x2 - 2, 4, z1 + 6, Direction.WEST, DyeColor.BLUE, BannerPatterns.CROSS, DyeColor.WHITE);
        p.wallBanner(x2 - 2, 4, z2 - 8, Direction.WEST, DyeColor.BLUE, BannerPatterns.CROSS, DyeColor.WHITE);
        // a ladder up the east wing (the west wing has the stairs)
        for (int y = 1; y <= top - 1; y++) p.set(8, y, z1 + 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        WarBuild.room(false, "keep-quarters", p, 8, 1, z1 + 2, x2 - 2, 7, z2 - 2);
        // the first floors: dormitories with chests, rugs and tables
        for (int z = z1 + 3; z <= z2 - 12; z += 6) { p.chest(x1 + 3, 9, z, Direction.EAST, null); p.chest(x2 - 4, 9, z, Direction.WEST, null); }
        p.fill(-15, 9, z1 + 6, -12, 9, z1 + 12, carpet(DyeColor.RED)); p.fill(11, 9, z1 + 6, 14, 9, z1 + 12, carpet(DyeColor.CYAN));
        Interiors.table(p, -13, 9, z1 + 20); Interiors.chair(p, -14, 9, z1 + 20, Direction.WEST); Interiors.chair(p, -12, 9, z1 + 20, Direction.EAST);
        Interiors.table(p, 12, 9, z1 + 20); Interiors.chair(p, 11, 9, z1 + 20, Direction.WEST); Interiors.chair(p, 13, 9, z1 + 20, Direction.EAST);
        p.set(-12, 9, z1 + 26, Blocks.CRAFTING_TABLE.defaultBlockState()); p.set(12, 9, z1 + 26, Interiors.barrel());
        WarBuild.room(false, "keep-west-floor", p, x1 + 2, 9, z1 + 2, -9, 15, z2 - 2);
        WarBuild.room(false, "keep-east-floor", p, 8, 9, z1 + 2, x2 - 2, 15, z2 - 2);
        // the second floors: the lord's study (west) and the stores (east)
        for (int z = z1 + 2; z <= z2 - 2; z++) if (z % 5 != 0) { p.set(x1 + 2, 17, z, Blocks.BOOKSHELF.defaultBlockState()); p.set(x1 + 2, 18, z, Blocks.BOOKSHELF.defaultBlockState()); }
        p.set(-14, 17, z1 + 10, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH));
        Interiors.table(p, -13, 17, z1 + 16); Interiors.table(p, -13, 17, z1 + 17); Interiors.chair(p, -14, 17, z1 + 16, Direction.WEST); Interiors.chair(p, -12, 17, z1 + 17, Direction.EAST);
        p.fill(-15, 17, z1 + 20, -12, 17, z1 + 26, carpet(DyeColor.PURPLE));
        p.set(-12, 17, z1 + 4, Blocks.ENCHANTING_TABLE.defaultBlockState());
        p.wallBanner(-9, 20, z1 + 14, Direction.WEST, DyeColor.PURPLE, BannerPatterns.FLOWER, DyeColor.YELLOW);
        Interiors.pot(p, -13, 17, z1 + 30, 3);
        for (int z = z1 + 3; z <= z2 - 3; z += 2) { p.set(x2 - 2, 17, z, Interiors.barrel()); if (Math.floorMod(z, 4) == 1) p.set(x2 - 2, 18, z, Interiors.barrel()); }
        for (int z = z1 + 6; z <= z2 - 6; z += 7) { p.chest(10, 17, z, Direction.EAST, null); p.set(10, 17, z + 2, Blocks.HAY_BLOCK.defaultBlockState()); p.set(13, 17, z + 1, Blocks.COMPOSTER.defaultBlockState()); }
        p.set(12, 17, z2 - 4, Blocks.CRAFTING_TABLE.defaultBlockState()); p.set(11, 17, z2 - 4, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        WarBuild.room(false, "keep-study", p, x1 + 2, 17, z1 + 2, -9, 23, z2 - 2);
        WarBuild.room(false, "keep-stores", p, 8, 17, z1 + 2, x2 - 2, 23, z2 - 2);
        // the corner towers: a guard room on each floor
        int t = 0;
        for (int[] c : ct) {
            t++;
            for (int y : new int[]{1, 9, 17, 25}) {
                Interiors.guardRoom(p, c[0] + 2, c[1] + 1, c[0] + 7, c[1] + 7, y, false);
                WarBuild.room(false, "keep-tower-" + t + "-" + y, p, c[0] + 1, y, c[1] + 1, c[0] + 7, y + 6, c[1] + 7);
            }
        }
    }

    // ------------------------------------------------------------------ the church
    private static void church(Object[] lot) {
        Plot s = (Plot) lot[0];
        int w = 14, d = 28, h = 10;
        s.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.POLISHED_ANDESITE.defaultBlockState());
        s.fill(1, 1, 1, w - 2, h + 8, d - 2, AIR);
        s.walls(0, 1, 0, w - 1, h, d - 1, STONE_WALL);
        // buttresses
        for (int z = 2; z < d; z += 5) for (int x : new int[]{-1, w}) {
            s.fill(x, 0, z, x, 6, z, Blocks.STONE_BRICKS.defaultBlockState());
            s.set(x, 7, z, stairs(Blocks.STONE_BRICK_STAIRS, x < 0 ? Direction.EAST : Direction.WEST, false));
        }
        // tall stained-glass windows
        DyeColor[] cols = {DyeColor.BLUE, DyeColor.LIGHT_BLUE, DyeColor.YELLOW, DyeColor.RED, DyeColor.CYAN};
        for (int z = 4; z <= d - 4; z += 5) for (int y = 3; y <= 8; y++) for (int x : new int[]{0, w - 1}) s.set(x, y, z, glassPane(cols[(y + z) % cols.length]));
        s.roof(0, 0, w - 1, d - 1, h + 1, false, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.STONE_BRICKS.defaultBlockState());
        // rose window over the door, the bell tower at the front
        for (int y = 5; y <= 9; y++) for (int x = 4; x <= 9; x++) {
            double dd = Math.hypot(x - 6.5, y - 7);
            if (dd <= 2.6) s.set(x, y, 0, glassPane(dd < 1 ? DyeColor.YELLOW : dd < 2 ? DyeColor.RED : DyeColor.BLUE));
        }
        int tx1 = 4, tx2 = 9, tz1 = -4, tz2 = 1;
        s.fill(tx1, 0, tz1, tx2, 0, tz2, Blocks.POLISHED_ANDESITE.defaultBlockState());
        s.walls(tx1, 1, tz1, tx2, 26, tz2, STONE_WALL);
        s.fill(tx1 + 1, 1, tz1 + 1, tx2 - 1, 25, tz2 - 1, AIR);
        for (int y = 19; y <= 22; y++) for (int k = 6; k <= 7; k++) { s.air(k, y, tz1); s.air(k, y, tz2); s.air(tx1, y, k - 6 + tz1 + 2); s.air(tx2, y, k - 6 + tz1 + 2); }
        s.fill(tx1 + 1, 23, tz1 + 1, tx2 - 1, 23, tz2 - 1, Blocks.STONE_BRICKS.defaultBlockState());
        s.set(6, 22, -2, Blocks.BELL.defaultBlockState().setValue(BellBlock.FACING, Direction.NORTH).setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING));
        s.fill(tx1 + 1, 18, tz1 + 1, tx2 - 1, 18, tz2 - 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int y = 1; y <= 18; y++) s.set(tx1 + 1, y, tz1 + 2, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        // the spire
        for (int k = 0; k <= 3; k++) {
            int y = 27 + k * 2, lo = tx1 - 1 + k, hi = tx2 + 1 - k, lz = tz1 - 1 + k, hz = tz2 + 1 - k;
            for (int yy = y; yy <= y + 1; yy++) {
                for (int x = lo; x <= hi; x++) { s.set(x, yy, lz, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.SOUTH, false)); s.set(x, yy, hz, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.NORTH, false)); }
                for (int z = lz + 1; z < hz; z++) { s.set(lo, yy, z, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.EAST, false)); s.set(hi, yy, z, stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.WEST, false)); }
                if (hi - lo > 1) s.fill(lo + 1, yy, lz + 1, hi - 1, yy, hz - 1, Blocks.DEEPSLATE_TILES.defaultBlockState());
                lo++; hi--; lz++; hz--;
                if (lo >= hi) break;
            }
        }
        s.fill(6, 33, -2, 7, 34, -1, Blocks.DEEPSLATE_TILES.defaultBlockState());
        s.set(6, 35, -2, Blocks.END_ROD.defaultBlockState());
        s.set(tx1 + 2, 25, tz1 + 2, lantern(true));
        // doors: through the tower into the nave
        s.door(6, 1, tz1, Blocks.DARK_OAK_DOOR, Direction.NORTH, false); s.door(7, 1, tz1, Blocks.DARK_OAK_DOOR, Direction.NORTH, true);
        s.air(6, 1, 0); s.air(6, 2, 0); s.air(7, 1, 0); s.air(7, 2, 0); s.air(6, 3, 0); s.air(7, 3, 0);
        s.set(5, 4, tz1 - 1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH));
        s.set(8, 4, tz1 - 1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH));
        for (int x = 3; x <= 10; x++) s.set(x, 0, tz1 - 1, Blocks.STONE_BRICKS.defaultBlockState());
        for (int x = 3; x <= 10; x++) for (int z = tz1 - 4; z <= tz1 - 2; z++) s.set(x, 0, z, PAVING.at(s.wx(x, z), 0, s.wz(x, z)));
        // pews, the aisle, the altar, chandeliers
        s.fill(6, 0, 1, 7, 0, d - 2, Blocks.STONE_BRICKS.defaultBlockState());
        for (int z = 4; z <= 19; z += 2) for (int x = 1; x <= 12; x++) if (x < 5 || x > 8) s.set(x, 1, z, stairs(Blocks.DARK_OAK_STAIRS, Direction.NORTH, false));
        s.fill(1, 1, d - 6, w - 2, 1, d - 2, Blocks.POLISHED_ANDESITE.defaultBlockState());
        s.fill(5, 2, d - 3, 8, 2, d - 3, Blocks.QUARTZ_BLOCK.defaultBlockState());
        s.set(5, 3, d - 3, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true).setValue(CandleBlock.CANDLES, 3));
        s.set(8, 3, d - 3, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true).setValue(CandleBlock.CANDLES, 3));
        s.set(3, 2, d - 4, Blocks.BREWING_STAND.defaultBlockState());
        s.set(10, 2, d - 4, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH));
        s.wallBanner(4, 7, d - 2, Direction.NORTH, DyeColor.WHITE, BannerPatterns.STRAIGHT_CROSS, DyeColor.YELLOW);
        s.wallBanner(9, 7, d - 2, Direction.NORTH, DyeColor.WHITE, BannerPatterns.STRAIGHT_CROSS, DyeColor.YELLOW);
        for (int z = 6; z <= 22; z += 8) { for (int y = 9; y <= 17; y++) s.set(6, y, z, Blocks.IRON_CHAIN.defaultBlockState()); s.set(6, 8, z, lantern(true)); }
        // the aisle's runner, the altar cloth, flowers, the font, the choir's bookshelves, candles on the window sills
        s.fill(6, 1, 1, 7, 1, d - 7, carpet(DyeColor.RED));
        s.set(4, 2, d - 3, Blocks.POTTED_WHITE_TULIP.defaultBlockState()); s.set(9, 2, d - 3, Blocks.POTTED_WHITE_TULIP.defaultBlockState());
        s.set(1, 2, d - 2, Blocks.BOOKSHELF.defaultBlockState()); s.set(1, 3, d - 2, Blocks.BOOKSHELF.defaultBlockState()); s.set(w - 2, 2, d - 2, Blocks.BOOKSHELF.defaultBlockState()); s.set(w - 2, 3, d - 2, Blocks.BOOKSHELF.defaultBlockState());
        s.set(2, 1, 2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3)); s.set(11, 1, 2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        s.chest(1, 2, d - 5, Direction.EAST, null);
        for (int z = 6; z <= 22; z += 8) { s.set(1, 3, z, lantern(false)); s.set(w - 2, 3, z, lantern(false)); s.set(1, 2, z, Blocks.STONE_BRICK_WALL.defaultBlockState()); s.set(w - 2, 2, z, Blocks.STONE_BRICK_WALL.defaultBlockState()); }
        WarBuild.room(false, "church", s, 1, 1, 1, w - 2, 9, d - 2);
        WarBuild.camera(false, "church", s, 6, 1, 1, 6, 3, d - 3);
        s.then(() -> WarBuild.log("city: the church built"));
    }

    // ------------------------------------------------------------------ the market
    private static void market(Plot p) {
        int x1 = 12, z1 = 12, x2 = 41, z2 = 41;
        for (int x = x1 - 1; x <= x2 + 1; x++) for (int z = z1 - 1; z <= z2 + 1; z++) {
            boolean edge = x == x1 - 1 || x == x2 + 1 || z == z1 - 1 || z == z2 + 1;
            p.set(x, 0, z, edge ? Blocks.STONE_BRICKS.defaultBlockState() : ((x + z) % 2 == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState()));
        }
        // the well
        int cx = 26, cz = 26;
        for (int x = cx - 2; x <= cx + 2; x++) for (int z = cz - 2; z <= cz + 2; z++) {
            boolean in = Math.abs(x - cx) <= 1 && Math.abs(z - cz) <= 1;
            if (in) { p.set(x, -3, z, Blocks.COBBLESTONE.defaultBlockState()); for (int y = -2; y <= 0; y++) p.set(x, y, z, Blocks.WATER.defaultBlockState()); }
            else { p.fill(x, -3, z, x, 0, z, COBBLE); p.set(x, 1, z, Blocks.COBBLESTONE_WALL.defaultBlockState()); }
        }
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) for (int y = 2; y <= 3; y++) p.set(cx + c[0], y, cz + c[1], Blocks.OAK_FENCE.defaultBlockState());
        for (int x = cx - 3; x <= cx + 3; x++) { p.set(x, 4, cz - 3, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH, false)); p.set(x, 4, cz + 3, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH, false)); }
        for (int z = cz - 2; z <= cz + 2; z++) { p.set(cx - 3, 4, z, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST, false)); p.set(cx + 3, 4, z, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST, false)); }
        p.fill(cx - 2, 4, cz - 2, cx + 2, 4, cz + 2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        p.fill(cx - 1, 5, cz - 1, cx + 1, 5, cz + 1, slab(Blocks.SPRUCE_SLAB, false));
        p.set(cx, 3, cz, lantern(true));
        // the bell on its frame
        int bz = cz - 7;
        for (int y = 1; y <= 3; y++) { p.set(cx - 1, y, bz, log(Blocks.SPRUCE_LOG, Direction.Axis.Y)); p.set(cx + 1, y, bz, log(Blocks.SPRUCE_LOG, Direction.Axis.Y)); }
        for (int x = cx - 1; x <= cx + 1; x++) p.set(x, 4, bz, log(Blocks.SPRUCE_LOG, Direction.Axis.X));
        p.set(cx, 3, bz, Blocks.BELL.defaultBlockState().setValue(BellBlock.FACING, Direction.EAST).setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING));
        // stalls round the square: posts, a striped awning, a counter with the trade's work block and goods
        Block[] jobs = {Blocks.SMOKER, Blocks.FLETCHING_TABLE, Blocks.LOOM, Blocks.CARTOGRAPHY_TABLE, Blocks.STONECUTTER, Blocks.BARREL, Blocks.COMPOSTER, Blocks.CAULDRON, Blocks.SMOKER, Blocks.LOOM};
        DyeColor[][] stripes = {{DyeColor.RED, DyeColor.WHITE}, {DyeColor.YELLOW, DyeColor.WHITE}, {DyeColor.BLUE, DyeColor.WHITE}, {DyeColor.GREEN, DyeColor.WHITE}, {DyeColor.ORANGE, DyeColor.WHITE}};
        int[][] stalls = {{14, 13, 0}, {21, 13, 0}, {32, 13, 0}, {14, 37, 2}, {21, 37, 2}, {32, 37, 2}, {13, 20, 3}, {13, 30, 3}, {37, 20, 1}, {37, 30, 1}};
        for (int i = 0; i < stalls.length; i++) {
            int[] st = stalls[i];
            Object[] lot = switch (st[2]) {
                case 0 -> p.lot(st[0], st[1], st[0] + 4, st[1] + 2, 2);
                case 2 -> p.lot(st[0], st[1] - 2, st[0] + 4, st[1], 0);
                case 3 -> p.lot(st[0], st[1], st[0] + 2, st[1] + 4, 1);
                default -> p.lot(st[0] - 2, st[1], st[0], st[1] + 4, 3);
            };
            Plot s = (Plot) lot[0];
            DyeColor[] c = stripes[i % stripes.length];
            for (int[] q : new int[][]{{0, 0}, {4, 0}, {0, 2}, {4, 2}}) for (int y = 1; y <= 3; y++) s.set(q[0], y, q[1], Blocks.SPRUCE_FENCE.defaultBlockState());
            for (int x = 0; x <= 4; x++) for (int z = -1; z <= 2; z++) s.set(x, 4, z, wool(x % 2 == 0 ? c[0] : c[1]));
            s.set(1, 1, 0, jobs[i] == Blocks.BARREL ? Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP) : jobs[i] == Blocks.SMOKER || jobs[i] == Blocks.LOOM ? facing(jobs[i], Direction.NORTH) : jobs[i] == Blocks.STONECUTTER ? Blocks.STONECUTTER.defaultBlockState() : jobs[i].defaultBlockState());
            s.set(2, 1, 0, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
            s.set(3, 1, 0, i % 3 == 0 ? Blocks.HAY_BLOCK.defaultBlockState() : i % 3 == 1 ? Blocks.PUMPKIN.defaultBlockState() : Blocks.MELON.defaultBlockState());
            s.set(2, 2, 0, Blocks.FLOWER_POT.defaultBlockState());
            s.set(2, 3, 1, lantern(true));
            s.set(2, 1, 2, stairs(Blocks.OAK_STAIRS, Direction.SOUTH, false));
            s.chest(1, 1, 2, Direction.NORTH, null); s.set(3, 1, 1, carpet(c[0]));
            WarBuild.room(false, "stall-" + i, s, 0, 1, 0, 4, 3, 2);
        }
        // benches round the well, flower pots, lamp posts at the corners
        for (int k = -1; k <= 1; k++) { p.set(cx + k, 1, cz - 4, stairs(Blocks.OAK_STAIRS, Direction.SOUTH, false)); p.set(cx + k, 1, cz + 4, stairs(Blocks.OAK_STAIRS, Direction.NORTH, false)); }
        for (int[] c : new int[][]{{x1, z1}, {x2, z1}, {x1, z2}, {x2, z2}}) p.lampPost(c[0], c[1], 1);
        for (int[] c : new int[][]{{cx - 6, cz}, {cx + 6, cz}, {cx, cz + 7}}) { p.set(c[0], 1, c[1], Blocks.POTTED_POPPY.defaultBlockState()); }
        p.then(() -> WarBuild.log("city: the market built"));
    }

    // ------------------------------------------------------------------ a building in a lot (houses and halls)
    static final Block[][] STYLES = {
            {Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_DOOR},
            {Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_DOOR},
            {Blocks.BIRCH_PLANKS, Blocks.DARK_OAK_LOG, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_DOOR},
            {Blocks.STONE_BRICKS, Blocks.STRIPPED_OAK_LOG, Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.OAK_LOG, Blocks.OAK_DOOR},
    };

    /**
     * A house (or hall) in its own frame: footprint x 0..w-1, z 0..d-1, the front (door) at z = 0, walls h high. A cobble
     * course, log corners and beams, plank walls, glass panes, a ceiling with a hanging lantern, a pitched roof, flower beds
     * in front and a path to the street. Returns the door's column.
     */
    static int shell(Plot s, int w, int d, int h, int style, boolean ridgeX, boolean chimney) {
        Block[] st = STYLES[style];
        s.fill(0, 0, 0, w - 1, 0, d - 1, COBBLE);
        s.fill(1, 0, 1, w - 2, 0, d - 2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        s.fill(1, 1, 1, w - 2, h + 8, d - 2, AIR);
        s.walls(0, 1, 0, w - 1, 1, d - 1, COBBLE);
        s.walls(0, 2, 0, w - 1, h - 1, d - 1, st[0].defaultBlockState());
        for (int x = 0; x < w; x++) { s.set(x, h, 0, log(st[4], Direction.Axis.X)); s.set(x, h, d - 1, log(st[4], Direction.Axis.X)); }
        for (int z = 0; z < d; z++) { s.set(0, h, z, log(st[4], Direction.Axis.Z)); s.set(w - 1, h, z, log(st[4], Direction.Axis.Z)); }
        for (int[] c : new int[][]{{0, 0}, {w - 1, 0}, {0, d - 1}, {w - 1, d - 1}}) s.fill(c[0], 1, c[1], c[0], h, c[1], log(st[1], Direction.Axis.Y));
        s.fill(1, h, 1, w - 2, h, d - 2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        // windows
        for (int x = 2; x <= w - 3; x += 3) { s.set(x, 2, 0, Blocks.GLASS_PANE.defaultBlockState()); s.set(x, 3, 0, Blocks.GLASS_PANE.defaultBlockState()); s.set(x, 2, d - 1, Blocks.GLASS_PANE.defaultBlockState()); s.set(x, 3, d - 1, Blocks.GLASS_PANE.defaultBlockState()); }
        for (int z = 2; z <= d - 3; z += 3) { s.set(0, 2, z, Blocks.GLASS_PANE.defaultBlockState()); s.set(0, 3, z, Blocks.GLASS_PANE.defaultBlockState()); s.set(w - 1, 2, z, Blocks.GLASS_PANE.defaultBlockState()); s.set(w - 1, 3, z, Blocks.GLASS_PANE.defaultBlockState()); }
        int door = w / 2;
        s.door(door, 1, 0, st[5], Direction.NORTH, false);
        s.set(door, 3, -1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH));
        if (h > 4) s.set(door, 3, 0, Blocks.GLASS_PANE.defaultBlockState());
        int top = s.roof(0, 0, w - 1, d - 1, h + 1, ridgeX, st[2], st[3], st[0] == Blocks.STONE_BRICKS ? Blocks.OAK_PLANKS.defaultBlockState() : st[0].defaultBlockState());
        if (chimney) { for (int y = 1; y <= top + 1; y++) s.set(w - 2, y, d - 1, Blocks.COBBLESTONE.defaultBlockState()); s.set(w - 2, top + 2, d - 1, Blocks.CAMPFIRE.defaultBlockState()); }
        s.set(w / 2, h - 1, d / 2, lantern(true));
        // flower beds in front, a path to the street
        Block[] fl = {Blocks.POPPY, Blocks.DANDELION, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.RED_TULIP, Blocks.ORANGE_TULIP};
        for (int x = 0; x < w; x++) {
            if (Math.abs(x - door) <= 0) { s.set(x, 0, -1, Blocks.DIRT_PATH.defaultBlockState()); s.set(x, 0, -2, Blocks.DIRT_PATH.defaultBlockState()); continue; }
            s.set(x, 0, -1, Blocks.GRASS_BLOCK.defaultBlockState());
            if ((x + style) % 2 == 0) s.set(x, 1, -1, fl[(x * 7 + style * 3 + w) % fl.length].defaultBlockState());
        }
        return door;
    }

    static final Block[] JOB_BLOCKS = {Blocks.LECTERN, Blocks.COMPOSTER, Blocks.BARREL, Blocks.SMOKER, Blocks.CARTOGRAPHY_TABLE, Blocks.BREWING_STAND, Blocks.BLAST_FURNACE,
            Blocks.GRINDSTONE, Blocks.SMITHING_TABLE, Blocks.FLETCHING_TABLE, Blocks.LOOM, Blocks.STONECUTTER, Blocks.CAULDRON};
    @SuppressWarnings("unchecked")
    static final ResourceKey<VillagerProfession>[] JOB_PROFS = new ResourceKey[]{VillagerProfession.LIBRARIAN, VillagerProfession.FARMER, VillagerProfession.FISHERMAN, VillagerProfession.BUTCHER,
            VillagerProfession.CARTOGRAPHER, VillagerProfession.CLERIC, VillagerProfession.ARMORER, VillagerProfession.WEAPONSMITH, VillagerProfession.TOOLSMITH,
            VillagerProfession.FLETCHER, VillagerProfession.SHEPHERD, VillagerProfession.MASON, VillagerProfession.LEATHERWORKER};

    static BlockState jobState(Block b) {
        if (b == Blocks.LECTERN) return b.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH);
        if (b == Blocks.BARREL) return b.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
        if (b == Blocks.GRINDSTONE) return b.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR);
        if (b == Blocks.SMOKER || b == Blocks.BLAST_FURNACE || b == Blocks.LOOM || b == Blocks.CARTOGRAPHY_TABLE && false) return facing(b, Direction.SOUTH);
        return b.defaultBlockState();
    }

    static final String[] TRADES = {"BOOKS", "GREENGROCER", "FISH", "BUTCHER", "MAPS", "APOTHECARY", "ARMOURER", "GRINDER", "TOOLS", "BOWS", "CLOTH", "MASON", "LEATHER"};

    /** One of the city's buildings on its lot: CityPlan kind, a shell of its height, then its rooms (Interiors). */
    static void house(Plot s, int w, int d, int kind, int idx) {
        int style = (int) (hash(s.ox, 1, s.oz) * STYLES.length);
        int h = switch (kind) { case CityPlan.LARGE -> 5; case CityPlan.TOWN -> 8; case CityPlan.SHOP -> w >= 10 ? 4 : 8; case CityPlan.INN -> 9; default -> 4; };
        shell(s, w, d, h, style, kind != CityPlan.SMALL, kind == CityPlan.LARGE || kind == CityPlan.INN);
        int job = idx % JOB_BLOCKS.length;
        int beds = Interiors.furnish(s, w, d, h, kind, idx, style, jobState(JOB_BLOCKS[job]), TRADES[job]);
        if (kind == CityPlan.LARGE && !CAMS.contains("house")) { CAMS.add("house"); WarBuild.camera(false, "house", s, 2, 1, 4, w - 2, 2, 2); }   // the living room from its west corner: fireplace, table, bookshelves
        if (kind == CityPlan.TOWN && !CAMS.contains("townhouse")) { CAMS.add("townhouse"); WarBuild.camera(false, "townhouse", s, w / 2, 1, 1, 1, 2, 4); }
        if (kind == CityPlan.INN && !CAMS.contains("inn")) { CAMS.add("inn"); WarBuild.camera(false, "inn", s, w / 2, 1, 1, 3, 2, 7); }
        if (kind == CityPlan.SHOP) s.wallSign(w / 2 + 1, 3, -1, Direction.NORTH, Blocks.OAK_WALL_SIGN, DyeColor.BLACK, false, "", TRADES[job], "shop");
        HOUSES.add(new Object[]{s, w, d, beds, JOB_PROFS[job], kind});
    }

    /** Every lot of the plan: about 120 buildings (over 100 of them houses) in rows along the streets and the side lanes. */
    private static void houses(Plot p) {
        int idx = 0;
        for (int[] c : LOTS) {
            final int i = idx++;
            Object[] lot = p.lot(c[0], c[1], c[2], c[3], c[4]);
            WarBuild.job(() -> house((Plot) lot[0], (int) lot[1], (int) lot[2], c[5], i));
        }
        int n = CityPlan.count(LOTS, CityPlan.SMALL, CityPlan.MEDIUM, CityPlan.LARGE, CityPlan.TOWN);
        String line = "city: " + LOTS.size() + " buildings on the lots: " + n + " houses (" + CityPlan.count(LOTS, CityPlan.SMALL) + " small, "
                + CityPlan.count(LOTS, CityPlan.MEDIUM) + " medium, " + CityPlan.count(LOTS, CityPlan.LARGE) + " large, " + CityPlan.count(LOTS, CityPlan.TOWN)
                + " townhouses), " + CityPlan.count(LOTS, CityPlan.SHOP) + " shops, " + CityPlan.count(LOTS, CityPlan.INN) + " inns; " + CityPlan.LANES.size() + " side lanes, " + CityPlan.WELLS.size() + " wells";
        p.then(() -> WarBuild.log(line));
    }

    /** A small well (3 x 3) with a roof on four posts and a lantern. */
    private static void well(Plot p, int cx, int cz) {
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
            if (x == cx && z == cz) { p.set(x, -3, z, Blocks.COBBLESTONE.defaultBlockState()); for (int y = -2; y <= 0; y++) p.set(x, y, z, Blocks.WATER.defaultBlockState()); }
            else { p.fill(x, -3, z, x, 0, z, COBBLE); p.set(x, 1, z, Blocks.COBBLESTONE_WALL.defaultBlockState()); }
        }
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) { p.set(cx + c[0], 2, cz + c[1], Blocks.OAK_FENCE.defaultBlockState()); p.set(cx + c[0], 3, cz + c[1], Blocks.OAK_FENCE.defaultBlockState()); }
        p.fill(cx - 1, 4, cz - 1, cx + 1, 4, cz + 1, slab(Blocks.SPRUCE_SLAB, false));
        p.set(cx, 3, cz, lantern(true));
        p.set(cx, 2, cz, Blocks.IRON_CHAIN.defaultBlockState());
    }

    /** Flowers, grass and a few trees in the free ground of the blocks. */
    private static void gardens(Plot p) {
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        Block[] fl = {Blocks.POPPY, Blocks.DANDELION, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.SHORT_GRASS};
        for (int xs = -92; xs <= 92; xs += 8) { final int xa = xs; WarBuild.job(() -> {
        for (int x = xa; x < xa + 8 && x <= 92; x++) for (int z = -92; z <= 92; z++) {
            if (street(x, z) || inReserved(x, z) || sd(x, z) > -10) continue;
            double h = hash(x, 7, z);
            if (h < 0.06) p.set(x, 1, z, fl[(int) (h * 1000) % fl.length].defaultBlockState());
            else if (h > 0.9965 && freeAround(x, z, 3)) {
                for (int y = 1; y <= 4; y++) p.set(x, y, z, log(Blocks.OAK_LOG, Direction.Axis.Y));
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 4; y <= 6; y++) {
                    if (Math.abs(dx) + Math.abs(dz) + (y - 4) > 3 || (dx == 0 && dz == 0 && y < 5)) continue;
                    p.set(x + dx, y, z + dz, leaves);
                }
            }
        }
        }); }
    }
    private static boolean freeAround(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) if (street(x + dx, z + dz) || inReserved(x + dx, z + dz)) return false;
        return true;
    }

    // ------------------------------------------------------------------ the barracks and the training yard
    private static void barracks(Plot p) {
        for (int k = 0; k < 2; k++) {
            Object[] lot = p.lot(6, -46 + k * 21, 19, -27 + k * 21, 3);
            Plot s = (Plot) lot[0];
            int w = (int) lot[1], d = (int) lot[2];
            shell(s, w, d, 5, 3, true, false);
            for (int x = 1; x <= w - 2; x += 2) if (Math.abs(x - w / 2) > 1) { s.bed(x, 1, d - 3, Direction.SOUTH, DyeColor.BLUE); s.chest(x, 1, d - 4, Direction.NORTH, null); }
            s.set(1, 1, 2, Blocks.CRAFTING_TABLE.defaultBlockState());
            s.set(w - 2, 1, 2, facing(Blocks.ANVIL, Direction.NORTH));
            s.wallSign(w / 2 + 1, 3, -1, Direction.NORTH, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "BARRACKS", k == 0 ? "I" : "II");
            // weapon racks, a table with stools, barrels, banners and lanterns over the aisle
            for (int x = 2; x <= 5; x++) { s.set(x, 1, 1, Blocks.SPRUCE_FENCE.defaultBlockState()); s.set(x, 2, 1, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.SOUTH).setValue(TrapDoorBlock.OPEN, true)); }
            for (int x = w - 6; x <= w - 3; x++) s.set(x, 1, 1, x % 2 == 0 ? Interiors.barrel() : Blocks.FLETCHING_TABLE.defaultBlockState());
            Interiors.table(s, w / 2 - 3, 1, d / 2); Interiors.table(s, w / 2 + 3, 1, d / 2);
            Interiors.chair(s, w / 2 - 4, 1, d / 2, Direction.WEST); Interiors.chair(s, w / 2 - 2, 1, d / 2, Direction.EAST);
            Interiors.chair(s, w / 2 + 2, 1, d / 2, Direction.WEST); Interiors.chair(s, w / 2 + 4, 1, d / 2, Direction.EAST);
            s.wallBanner(1, 3, d / 2, Direction.EAST, DyeColor.BLUE, BannerPatterns.CROSS, DyeColor.WHITE); s.wallBanner(w - 2, 3, d / 2, Direction.WEST, DyeColor.BLUE, BannerPatterns.CROSS, DyeColor.WHITE);
            for (int x = 3; x <= w - 4; x += 5) Interiors.hang(s, x, 4, d / 2 - 2);
            WarBuild.room(false, "city-barracks-" + (k + 1), s, 1, 1, 1, w - 2, 4, d - 2);
        }
        // the yard: fenced, sand and coarse dirt, dummies and targets
        int x1 = 23, z1 = -46, x2 = 47, z2 = -7;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            p.set(x, 0, z, hash(x, 1, z) < 0.5 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.SAND.defaultBlockState());
            if (edge) p.set(x, 1, z, (x == x1 && Math.abs(z + 26) <= 1) ? Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST).setValue(FenceGateBlock.OPEN, true) : Blocks.OAK_FENCE.defaultBlockState());
        }
        p.set(x1, 0, -26, Blocks.COARSE_DIRT.defaultBlockState());
        for (int i = 0; i < 6; i++) {
            int x = 28 + (i % 3) * 7, z = -36 + (i / 3) * 10;
            p.set(x, 1, z, Blocks.OAK_FENCE.defaultBlockState());
            p.set(x, 2, z, Blocks.HAY_BLOCK.defaultBlockState());
            p.set(x, 3, z, facing(Blocks.CARVED_PUMPKIN, Direction.WEST));
            p.set(x - 1, 2, z, Blocks.OAK_FENCE.defaultBlockState()); p.set(x + 1, 2, z, Blocks.OAK_FENCE.defaultBlockState());
        }
        for (int z = -40; z <= -12; z += 7) { p.set(x2 - 2, 1, z, Blocks.HAY_BLOCK.defaultBlockState()); p.set(x2 - 2, 2, z, Blocks.TARGET.defaultBlockState()); }
        for (int z = -44; z <= -9; z += 5) p.set(x1 + 1, 1, z, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        p.lampPost(x1 + 2, z1 + 2, 1); p.lampPost(x2 - 2, z1 + 2, 1); p.lampPost(x1 + 2, z2 - 2, 1); p.lampPost(x2 - 2, z2 - 2, 1);
        p.then(() -> WarBuild.log("city: barracks and training yard built"));
    }

    // ------------------------------------------------------------------ farms, windmill, stable, tavern, library, forge
    private static void farm(Plot p, int x1, int z1) {
        int x2 = x1 + 23, z2 = z1 + 23;
        BlockState wheat = Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7), carrot = Blocks.CARROTS.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7),
                potato = Blocks.POTATOES.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7), soil = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (edge) { p.set(x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState()); p.set(x, 1, z, (z == z2 && Math.abs(x - (x1 + 12)) <= 0) ? Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH) : Blocks.OAK_FENCE.defaultBlockState()); continue; }
            int lx = x - x1;
            if (lx == 5 || lx == 12 || lx == 19) { p.set(x, 0, z, Blocks.WATER.defaultBlockState()); p.set(x, -1, z, Blocks.DIRT.defaultBlockState()); continue; }
            p.set(x, 0, z, soil);
            p.set(x, 1, z, lx < 5 ? wheat : lx < 12 ? carrot : lx < 19 ? potato : wheat);
        }
        for (int[] c : new int[][]{{x1 + 8, z1 + 8}, {x1 + 16, z1 + 15}}) {
            p.set(c[0], 0, c[1], Blocks.GRASS_BLOCK.defaultBlockState());
            p.set(c[0], 1, c[1], Blocks.OAK_FENCE.defaultBlockState()); p.set(c[0], 2, c[1], Blocks.HAY_BLOCK.defaultBlockState());
            p.set(c[0], 3, c[1], facing(Blocks.CARVED_PUMPKIN, Direction.SOUTH));
            p.set(c[0] - 1, 2, c[1], Blocks.OAK_FENCE.defaultBlockState()); p.set(c[0] + 1, 2, c[1], Blocks.OAK_FENCE.defaultBlockState());
        }
        p.set(x1 + 10, 1, z2 + 1, Blocks.COMPOSTER.defaultBlockState()); p.set(x1 + 14, 1, z2 + 1, Blocks.COMPOSTER.defaultBlockState());
        p.set(x1 + 9, 1, z2 + 1, Blocks.HAY_BLOCK.defaultBlockState()); p.set(x1 + 15, 1, z2 + 1, Blocks.HAY_BLOCK.defaultBlockState());
        p.lampPost(x1 - 1, z2 + 1, 1); p.lampPost(x2 + 1, z2 + 1, 1);
    }
    private static void farms(Plot p) { farm(p, -84, -84); farm(p, 60, -84); p.then(() -> WarBuild.log("city: two farms built")); }

    private static void windmill(Plot p) {
        int x1 = -78, z1 = -31, x2 = -72, z2 = -25;
        p.fill(x1, 0, z1, x2, 0, z2, Blocks.COBBLESTONE.defaultBlockState());
        p.fill(x1 + 1, 1, z1 + 1, x2 - 1, 13, z2 - 1, AIR);
        p.walls(x1, 1, z1, x2, 4, z2, COBBLE);
        p.walls(x1, 5, z1, x2, 12, z2, Blocks.OAK_PLANKS.defaultBlockState());
        for (int[] c : new int[][]{{x1, z1}, {x2, z1}, {x1, z2}, {x2, z2}}) p.fill(c[0], 5, c[1], c[0], 12, c[1], log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
        p.fill(x1 + 1, 8, z1 + 1, x2 - 1, 8, z2 - 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int k = 0; k <= 3; k++) {
            int y = 13 + k, lo = x1 - 1 + k, hi = x2 + 1 - k, lz = z1 - 1 + k, hz = z2 + 1 - k;
            if (lo > hi) break;
            if (lo == hi) { p.set(lo, y, lz, Blocks.SPRUCE_PLANKS.defaultBlockState()); break; }
            for (int x = lo; x <= hi; x++) { p.set(x, y, lz, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH, false)); p.set(x, y, hz, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH, false)); }
            for (int z = lz + 1; z < hz; z++) { p.set(lo, y, z, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST, false)); p.set(hi, y, z, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST, false)); }
            if (hi - lo > 1) p.fill(lo + 1, y, lz + 1, hi - 1, y, hz - 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
        p.door(x2, 1, -28, Blocks.SPRUCE_DOOR, Direction.EAST, false);
        p.set(x2 + 1, 3, -27, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST));
        p.set(-75, 7, -28, lantern(true));
        // the sails on the east face: a hub and four arms with white cloth
        int hx = x2 + 1, hy = 10, hz = -28;
        p.set(hx, hy, hz, log(Blocks.SPRUCE_LOG, Direction.Axis.X));
        for (int k = 1; k <= 6; k++) {
            p.set(hx + 1, hy + k, hz, Blocks.SPRUCE_FENCE.defaultBlockState()); p.set(hx + 1, hy - k, hz, Blocks.SPRUCE_FENCE.defaultBlockState());
            p.set(hx + 1, hy, hz + k, Blocks.SPRUCE_FENCE.defaultBlockState()); p.set(hx + 1, hy, hz - k, Blocks.SPRUCE_FENCE.defaultBlockState());
            if (k >= 2) {
                p.set(hx + 1, hy + k, hz + 1, wool(DyeColor.WHITE)); p.set(hx + 1, hy - k, hz - 1, wool(DyeColor.WHITE));
                p.set(hx + 1, hy - 1, hz + k, wool(DyeColor.WHITE)); p.set(hx + 1, hy + 1, hz - k, wool(DyeColor.WHITE));
            }
        }
        p.set(hx + 1, hy, hz, log(Blocks.SPRUCE_LOG, Direction.Axis.X));
        for (int z = z1; z <= z2; z += 2) p.set(x1 - 1, 1, z, Blocks.HAY_BLOCK.defaultBlockState());
        // the mill room (millstone, sacks, a chest) and the loft (grain, hay) up a ladder
        for (int y = 1; y <= 8; y++) p.set(x1 + 1, y, -28, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        p.set(-75, 1, -28, Blocks.GRINDSTONE.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
        p.set(-77, 1, -30, Interiors.barrel()); p.set(-76, 1, -30, Interiors.barrel()); p.set(-77, 2, -30, Interiors.barrel());
        p.chest(-73, 1, -30, Direction.SOUTH, null); p.set(-74, 1, -30, Blocks.CRAFTING_TABLE.defaultBlockState());
        p.set(-77, 1, -26, Blocks.COMPOSTER.defaultBlockState()); p.set(-76, 1, -26, Blocks.HAY_BLOCK.defaultBlockState());
        p.set(-73, 1, -26, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        p.set(-75, 4, -28, lantern(true)); for (int y = 5; y <= 7; y++) p.set(-75, y, -28, Blocks.IRON_CHAIN.defaultBlockState());
        p.set(-77, 9, -30, Blocks.HAY_BLOCK.defaultBlockState()); p.set(-76, 9, -30, Blocks.HAY_BLOCK.defaultBlockState()); p.set(-77, 10, -30, Blocks.HAY_BLOCK.defaultBlockState());
        p.set(-73, 9, -30, Interiors.barrel()); p.set(-73, 9, -29, Interiors.barrel()); p.chest(-73, 9, -26, Direction.WEST, null);
        p.set(-75, 9, -26, Blocks.COMPOSTER.defaultBlockState()); p.fill(-75, 9, -29, -74, 9, -28, carpet(DyeColor.BROWN));
        p.set(-75, 12, -28, lantern(true));
        WarBuild.room(false, "windmill", p, x1 + 1, 1, z1 + 1, x2 - 1, 7, z2 - 1);
        WarBuild.room(false, "windmill-loft", p, x1 + 1, 9, z1 + 1, x2 - 1, 12, z2 - 1);
    }

    private static void stable(Plot p) {
        Object[] lot = p.lot(58, -46, 69, -39, 0);
        Plot s = (Plot) lot[0];
        int w = (int) lot[1], d = (int) lot[2];
        shell(s, w, d, 4, 2, true, false);
        for (int x = 1; x <= w - 2; x++) if (x % 3 == 0) for (int z = 1; z <= d - 3; z++) s.set(x, 1, z, Blocks.SPRUCE_FENCE.defaultBlockState());
        for (int x = 1; x <= w - 2; x += 3) s.set(x, 1, d - 2, Blocks.HAY_BLOCK.defaultBlockState());
        s.air(w / 2, 1, d - 1); s.air(w / 2, 2, d - 1);
        s.set(1, 1, 1, Interiors.barrel()); s.chest(2, 1, 1, Direction.SOUTH, null);
        s.set(4, 1, 1, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3)); s.set(5, 1, 1, Blocks.COMPOSTER.defaultBlockState());
        s.set(7, 1, 1, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3)); s.set(8, 1, 1, Interiors.barrel());
        s.set(10, 1, 1, Blocks.GRINDSTONE.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
        for (int x = 2; x <= w - 3; x += 3) s.set(x, 1, d - 3, carpet(DyeColor.YELLOW));
        Interiors.hang(s, 2, 3, 3); Interiors.hang(s, w - 3, 3, 3);
        WarBuild.room(false, "stable", s, 1, 1, 1, w - 2, 3, d - 2);
        // the paddock behind it
        int x1 = 58, z1 = -36, x2 = 73, z2 = -22;
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
            if (edge) p.set(x, 1, z, (z == z1 && x == 63) ? Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH).setValue(FenceGateBlock.OPEN, true) : Blocks.OAK_FENCE.defaultBlockState());
        }
        p.set(66, 1, -30, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        p.set(67, 1, -30, Blocks.HAY_BLOCK.defaultBlockState()); p.set(65, 1, -30, Blocks.HAY_BLOCK.defaultBlockState());
        p.lampPost(x1 + 1, z2 - 1, 1); p.lampPost(x2 - 1, z2 - 1, 1);
    }

    private static void tavern(Plot p) {
        Object[] lot = p.lot(-70, 6, -59, 15, 0);
        Plot s = (Plot) lot[0];
        int w = (int) lot[1], d = (int) lot[2];
        shell(s, w, d, 8, 0, true, true);
        s.fill(1, 4, 1, w - 2, 4, d - 2, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int i = 0; i < 3; i++) s.set(w - 2, 1 + i, 1 + i, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH, false));
        s.air(w - 2, 4, 2); s.air(w - 2, 4, 3); s.air(w - 2, 4, 1);
        for (int x = 1; x <= 6; x++) s.set(x, 1, d - 3, x == 1 ? Blocks.BREWING_STAND.defaultBlockState() : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.SOUTH));
        for (int x = 1; x <= 6; x++) s.set(x, 1, d - 2, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        for (int[] t : new int[][]{{3, 3}, {7, 4}}) { s.set(t[0], 1, t[1], Blocks.SPRUCE_FENCE.defaultBlockState()); s.set(t[0], 2, t[1], Blocks.OAK_PRESSURE_PLATE.defaultBlockState()); s.set(t[0] - 1, 1, t[1], stairs(Blocks.SPRUCE_STAIRS, Direction.WEST, false)); s.set(t[0] + 1, 1, t[1], stairs(Blocks.SPRUCE_STAIRS, Direction.EAST, false)); }
        s.set(w / 2, 3, d / 2, lantern(true));
        for (int x = 2; x <= w - 3; x += 3) s.bed(x, 5, d - 3, Direction.SOUTH, DyeColor.BROWN);
        s.wallSign(w / 2 + 2, 3, -1, Direction.NORTH, Blocks.OAK_WALL_SIGN, DyeColor.BLACK, false, "THE", "IRON KETTLE", "tavern");
        // the fireplace by the stairs, lanterns, a rug; upstairs: chests, a table, rugs, a lantern by the beds
        s.set(w - 2, 1, 5, Blocks.BRICKS.defaultBlockState()); s.set(w - 2, 1, 7, Blocks.BRICKS.defaultBlockState());
        s.fill(w - 2, 2, 5, w - 2, 3, 7, Blocks.BRICKS.defaultBlockState());
        s.set(w - 2, 1, 6, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, false));
        s.fill(4, 1, 1, 6, 1, 2, carpet(DyeColor.RED));
        s.wallBanner(1, 3, 2, Direction.EAST, DyeColor.RED, BannerPatterns.RHOMBUS_MIDDLE, DyeColor.YELLOW);
        Interiors.hang(s, 2, 3, 2); Interiors.hang(s, 8, 3, 2);
        for (int x = 3; x <= w - 3; x += 3) s.chest(x, 5, d - 2, Direction.NORTH, null);
        Interiors.table(s, 2, 5, 3); Interiors.chair(s, 1, 5, 3, Direction.WEST);
        s.fill(4, 5, 3, 7, 5, 5, carpet(DyeColor.GREEN));
        Interiors.hang(s, 5, 7, 6); Interiors.pot(s, 1, 5, 1, 2);
        WarBuild.room(false, "tavern", s, 1, 1, 1, w - 2, 3, d - 2);
        WarBuild.room(false, "tavern-rooms", s, 1, 5, 1, w - 2, 7, d - 2);
    }

    private static void library(Plot p) {
        Object[] lot = p.lot(-40, 6, -27, 15, 0);
        Plot s = (Plot) lot[0];
        int w = (int) lot[1], d = (int) lot[2];
        shell(s, w, d, 6, 3, true, false);
        for (int x = 1; x <= w - 2; x++) for (int y = 1; y <= 3; y++) if (x != w / 2) s.set(x, y, d - 2, Blocks.BOOKSHELF.defaultBlockState());
        for (int z = 2; z <= d - 3; z++) for (int y = 1; y <= 3; y++) { s.set(1, y, z, Blocks.BOOKSHELF.defaultBlockState()); s.set(w - 2, y, z, Blocks.BOOKSHELF.defaultBlockState()); }
        for (int x = 3; x <= w - 4; x += 3) s.set(x, 1, 4, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH));
        s.fill(4, 0, 2, w - 5, 0, d - 4, Blocks.SPRUCE_PLANKS.defaultBlockState());
        s.fill(5, 1, 6, w - 6, 1, 6, carpet(DyeColor.RED));
        s.wallSign(w / 2 + 1, 3, -1, Direction.NORTH, Blocks.OAK_WALL_SIGN, DyeColor.BLACK, false, "LIBRARY");
        // reading tables with chairs, lanterns, flowers, the librarian's chest
        for (int x : new int[]{3, w - 4}) { Interiors.table(s, x, 1, 6); Interiors.chair(s, x, 1, 7, Direction.SOUTH); }
        Interiors.hang(s, 4, 5, 3); Interiors.hang(s, w - 5, 5, 3); Interiors.hang(s, w / 2, 5, 6);
        Interiors.pot(s, 2, 1, 1, 1); Interiors.pot(s, w - 3, 1, 1, 4);
        s.chest(2, 1, 2, Direction.EAST, null);
        s.wallBanner(w / 2 - 2, 4, d - 3, Direction.NORTH, DyeColor.RED, BannerPatterns.FLOWER, DyeColor.YELLOW);
        WarBuild.room(false, "library", s, 1, 1, 1, w - 2, 5, d - 2);
    }

    private static void forge(Plot p) {
        Object[] lot = p.lot(6, 58, 14, 69, 3);
        Plot s = (Plot) lot[0];
        int w = (int) lot[1], d = (int) lot[2];
        // all stone (lava inside): walls on three sides, open front with pillars, a brick chimney
        s.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.STONE_BRICKS.defaultBlockState());
        s.fill(0, 1, 0, w - 1, 6, d - 1, AIR);
        s.walls(0, 1, 0, w - 1, 5, d - 1, STONE_WALL);
        for (int x = 1; x <= w - 2; x++) for (int y = 1; y <= 4; y++) s.air(x, y, 0);
        s.fill(0, 6, 0, w - 1, 6, d - 1, slab(Blocks.STONE_BRICK_SLAB, false));
        for (int y = 1; y <= 9; y++) for (int x = w - 3; x <= w - 2; x++) s.set(x, y, d - 2, Blocks.BRICKS.defaultBlockState());
        s.set(w - 3, 10, d - 2, Blocks.CAMPFIRE.defaultBlockState());
        // the lava pit, fenced with iron bars
        s.set(2, 0, d - 3, Blocks.LAVA.defaultBlockState()); s.set(3, 0, d - 3, Blocks.LAVA.defaultBlockState());
        s.set(2, -1, d - 3, Blocks.STONE.defaultBlockState()); s.set(3, -1, d - 3, Blocks.STONE.defaultBlockState());
        for (int[] q : new int[][]{{1, d - 3}, {4, d - 3}, {2, d - 4}, {3, d - 4}, {1, d - 4}, {4, d - 4}}) s.set(q[0], 1, q[1], Blocks.IRON_BARS.defaultBlockState());
        s.set(w / 2, 1, 3, facing(Blocks.ANVIL, Direction.EAST));
        s.set(w - 2, 1, 2, facing(Blocks.BLAST_FURNACE, Direction.NORTH));
        s.set(w - 2, 1, 4, Blocks.SMITHING_TABLE.defaultBlockState());
        s.set(1, 1, 2, Blocks.GRINDSTONE.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR));
        s.set(w / 2, 4, d / 2, lantern(true));
        s.wallSign(w / 2, 5, -1, Direction.NORTH, Blocks.SPRUCE_WALL_SIGN, DyeColor.BLACK, false, "FORGE");
        // the smith's chest, quench tub, coal barrel, stonecutter and the furnaces by the chimney
        s.chest(1, 1, d - 2, Direction.EAST, be -> be.setItem(0, new ItemStack(Items.IRON_INGOT, 16)));
        s.set(w - 4, 1, d - 2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        s.set(w - 2, 1, 6, Interiors.barrel()); s.set(1, 1, 5, Blocks.STONECUTTER.defaultBlockState());
        s.set(w - 2, 1, 3, facing(Blocks.FURNACE, Direction.WEST));
        s.wallBanner(w / 2, 3, d - 2, Direction.NORTH, DyeColor.GRAY, BannerPatterns.CROSS, DyeColor.BLACK);
        Interiors.hang(s, 2, 4, 2);
        WarBuild.room(false, "forge", s, 1, 1, 1, w - 2, 5, d - 2);
    }

    private static void platforms(Plot p) {
        for (int[] c : SOUTH_CATS) catPlatform(p, c[0], c[1]);
        for (int[] c : EAST_CATS) catPlatform(p, c[0], c[1]);
    }
    private static void catPlatform(Plot p, int cx, int cz) {
        p.fill(cx - 4, 0, cz - 4, cx + 4, 2, cz + 4, STONE_WALL);
        for (int k = -4; k <= 4; k++) { p.set(cx + k, 3, cz - 4, slab(Blocks.STONE_BRICK_SLAB, false)); p.set(cx + k, 3, cz + 4, slab(Blocks.STONE_BRICK_SLAB, false)); p.set(cx - 4, 3, cz + k, slab(Blocks.STONE_BRICK_SLAB, false)); p.set(cx + 4, 3, cz + k, slab(Blocks.STONE_BRICK_SLAB, false)); }
        int toC = cx == 84 ? -1 : 0, toZ = cz == 84 ? -1 : 0;
        for (int i = 0; i < 3; i++) {   // steps toward the city
            if (toC != 0) p.set(cx - 5 - i, 3 - i, cz, stairs(Blocks.STONE_BRICK_STAIRS, Direction.EAST, false));
            else p.set(cx, 3 - i, cz - 5 - i, stairs(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, false));
        }
        p.set(cx - 4, 4, cz - 4, Blocks.STONE_BRICK_WALL.defaultBlockState()); p.set(cx - 4, 5, cz - 4, lantern(false));
        p.set(cx + 4, 4, cz + 4, Blocks.STONE_BRICK_WALL.defaultBlockState()); p.set(cx + 4, 5, cz + 4, lantern(false));
        p.set(cx + 3, 3, cz - 3, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
    }

    // ------------------------------------------------------------------ the people and the defenders
    static void spawn(Plot p) {
        WarBuild.job(() -> {
            ServerLevel l = WarBuild.level();
            // siege engines on the towers and platforms
            for (int[] c : CORNERS) {
                double ux = c[0] / Math.sqrt(2), uz = c[1] / Math.sqrt(2), vx = -uz, vz = ux;
                double cx = c[0] * CT + 0.5, cz = c[1] * CT + 0.5;
                float out = p.yaw(yawTo(ux, uz));
                for (int s = -1; s <= 1; s += 2) {
                    cannon(p, l, cx + ux * 2.5 + vx * 2.8 * s, cz + uz * 2.5 + vz * 2.8 * s, TOWER_H + 1, out);
                    ballista(p, l, cx - ux * 1.5 + vx * 3.2 * s, cz - uz * 1.5 + vz * 3.2 * s, TOWER_H + 1, out);
                }
                for (int a = 0; a < 3; a++) {
                    double ox = a == 0 ? ux * 4.6 : vx * 4.6 * (a == 1 ? 1 : -1), oz = a == 0 ? uz * 4.6 : vz * 4.6 * (a == 1 ? 1 : -1);
                    defender(p, l, cx + ox, cz + oz, TOWER_H + 1, VillageDefender.Rank.ARCHER, out);
                }
            }
            // mid north, mid west, east postern
            double[][] mids = {{0.5, -101.5, 0, -1}, {-101.5, 0.5, -1, 0}, {102.5, 0.5, 1, 0}};
            for (int i = 0; i < mids.length; i++) {
                double[] m = mids[i];
                float out = p.yaw(yawTo(m[2], m[3]));
                double vx = -m[3], vz = m[2];
                if (i < 2) cannon(p, l, m[0] + m[2] * 2, m[1] + m[3] * 2, TOWER_H + 1, out);
                for (int s = -1; s <= 1; s += 2) {
                    ballista(p, l, m[0] - m[2] * 1.5 + vx * 3 * s, m[1] - m[3] * 1.5 + vz * 3 * s, TOWER_H + 1, out);
                    defender(p, l, m[0] + m[2] * 3.5 + vx * 3.5 * s, m[1] + m[3] * 3.5 + vz * 3.5 * s, TOWER_H + 1, VillageDefender.Rank.ARCHER, out);
                }
            }
            // the gatehouse towers: a ballista and an archer each; two cannons on the wall-walk by the gate
            float south = p.yaw(0);
            for (int s = -1; s <= 1; s += 2) {
                ballista(p, l, s * 10 + 0.5, 103.5, TOWER_H + 1, south);
                defender(p, l, s * 10 + 0.5, 98.5, TOWER_H + 1, VillageDefender.Rank.ARCHER, south);
                cannon(p, l, s * 20 + 0.5, 101.5, WALL_H + 1, south);
            }
            for (int[] c : SOUTH_CATS) { VillageCatapult cat = VillageCatapult.spawn(l, p.c(c[0], 4, c[1]), south, Side.Team.CITY); WarBuild.count("catapult", WarBuild.keep(cat)); }
            float east = p.yaw(-90);
            for (int[] c : EAST_CATS) { VillageCatapult cat = VillageCatapult.spawn(l, p.c(c[0], 4, c[1]), east, Side.Team.CITY); WarBuild.count("catapult", WarBuild.keep(cat)); }
            for (int[] t : TREBS) { VillageTrebuchet tr = VillageTrebuchet.spawn(l, p.c(t[0], 3, t[1]), south, Side.Team.CITY); WarBuild.count("trebuchet", WarBuild.keep(tr)); }
        });
        WarBuild.job(() -> {
            ServerLevel l = WarBuild.level();
            float south = p.yaw(0), east = p.yaw(-90), north = p.yaw(180);
            // archers (10) and swordsmen (26) along the wall-walk, away from the towers
            List<double[]> walk = new ArrayList<>();
            int need = 36;
            for (int i = 0; walk.size() < need && i < 400; i++) {
                double a = (i * 0.61803398875 % 1.0) * Math.PI * 2;
                int[] q = onWall(a, 1.5);
                boolean ok = true;
                for (int[] c : CORNERS) if (Math.hypot(q[0] - c[0] * CT, q[1] - c[1] * CT) < 11) ok = false;
                if (Math.hypot(q[0], q[1] + 102) < 9 || Math.hypot(q[0] + 102, q[1]) < 9 || Math.hypot(q[0] - 102, q[1]) < 10 || (Math.abs(q[0]) < 24 && q[1] > 90)) ok = false;
                for (double[] w : walk) if (Math.hypot(q[0] - w[0], q[1] - w[1]) < 6) ok = false;
                if (ok) walk.add(new double[]{q[0], q[1], Math.atan2(q[1], q[0])});
            }
            int archers = countRank(VillageDefender.Rank.ARCHER);   // the spawns run as later steps: count here
            for (int i = 0; i < walk.size(); i++) {
                double[] w = walk.get(i);
                float out = p.yaw(yawTo(Math.cos(w[2]), Math.sin(w[2])));
                boolean archer = i % 18 == 0 || i % 4 == 1 && i < 38 && archers < 30;
                if (archer) archers++;
                defender(p, l, w[0] + 0.5, w[1] + 0.5, WALL_H + 1, archer ? VillageDefender.Rank.ARCHER : VillageDefender.Rank.SWORDSMAN, out);
            }
            // inside the main gate: 8 swordsmen, 3 knights, 2 clerics, 8 golems; inside the postern: 6 swordsmen, 3 knights, 1 cleric, 4 golems
            for (int i = 0; i < 8; i++) defender(p, l, -7 + i * 2 + 0.5, 92.5, 1, VillageDefender.Rank.SWORDSMAN, south);
            for (int i = 0; i < 3; i++) defender(p, l, -2 + i * 2 + 0.5, 89.5, 1, VillageDefender.Rank.KNIGHT, south);
            for (int i = 0; i < 2; i++) cleric(p, l, -1 + i * 3 + 0.5, 85.5, south);
            for (int i = 0; i < 8; i++) golem(p, l, (i % 2 == 0 ? -9 : 9) + 0.5, 80.5 + i * 1.6, south);
            for (int i = 0; i < 6; i++) defender(p, l, 92.5, -5 + i * 2 + 0.5, 1, VillageDefender.Rank.SWORDSMAN, east);
            for (int i = 0; i < 3; i++) defender(p, l, 89.5, -2 + i * 2 + 0.5, 1, VillageDefender.Rank.KNIGHT, east);
            cleric(p, l, 85.5, 0.5, east);
            for (int i = 0; i < 4; i++) golem(p, l, 82.5 - i * 2.5, (i % 2 == 0 ? -7 : 7) + 0.5, east);
            // the keep: 6 knights and 3 clerics in the hall; the market's 8 golems
            for (int i = 0; i < 6; i++) defender(p, l, (i % 2 == 0 ? -4 : 3) + 0.5, -80 + (i / 2) * 9 + 0.5, 1, VillageDefender.Rank.KNIGHT, south);
            for (int i = 0; i < 3; i++) cleric(p, l, -2 + i * 2 + 0.5, -78.5, south);
            for (int i = 0; i < 8; i++) golem(p, l, 18 + (i % 4) * 5 + 0.5, (i < 4 ? 17 : 34) + 0.5, north);
        });
        WarBuild.job(() -> {
            ServerLevel l = WarBuild.level();
            // one villager in each house (not the shops and inns), just inside the door; each works at the house's work block
            int made = 0, houseNo = 0;
            for (Object[] h : HOUSES) {
                Plot s = (Plot) h[0];
                int w = (int) h[1], kind = (int) h[5];
                @SuppressWarnings("unchecked") ResourceKey<VillagerProfession> job = (ResourceKey<VillagerProfession>) h[4];
                houseNo++;
                if (kind == CityPlan.SHOP || kind == CityPlan.INN) continue;
                made++;
                WarBuild.later(() -> {   // one villager a step
                    Villager v = EntityTypes.VILLAGER.create(l, EntitySpawnReason.COMMAND);
                    if (v == null) { WarBuild.count("villager (failed)"); return; }
                    Vec3 at = s.c(w / 2, 1, 2);
                    v.snapTo(at.x, at.y, at.z, s.yaw(0), 0f);
                    v.setPersistenceRequired();
                    l.addFreshEntity(v);
                    v.setVillagerData(v.getVillagerData().withProfession(l.registryAccess(), job));
                    v.setVillagerXp(1);
                    WarBuild.count("villager");
                });
            }
            WarBuild.log("city: " + made + " villagers in " + houseNo + " buildings");
            // four horses in the paddock
            for (int i = 0; i < 4; i++) {
                var h = EntityTypes.HORSE.create(l, EntitySpawnReason.COMMAND);
                if (h == null) continue;
                Vec3 at = p.c(61 + i * 3, 1, -28 + (i % 2) * 3);
                h.snapTo(at.x, at.y, at.z, p.yaw(i * 90), 0f);
                h.setPersistenceRequired();
                l.addFreshEntity(h);
                WarBuild.count("horse");
            }
            WarBuild.log("city: units spawned " + WarBuild.BUILT);
        });
    }

    private static int countRank(VillageDefender.Rank r) { return WarBuild.BUILT.getOrDefault(r.name().toLowerCase(java.util.Locale.ROOT), 0); }

    // each spawn is its own step of the queue (spawning 60 at once took 44 ms in one tick)
    private static void cannon(Plot p, ServerLevel l, double x, double z, int y, float yaw) {
        WarBuild.later(() -> WarBuild.count("cannon", WarBuild.keep(VillageCannon.spawn(l, p.at(x, y, z), yaw, Side.Team.CITY))));
    }
    private static void ballista(Plot p, ServerLevel l, double x, double z, int y, float yaw) {
        WarBuild.later(() -> WarBuild.count("ballista", WarBuild.keep(VillageBallista.spawn(l, p.at(x, y, z), yaw, Side.Team.CITY))));
    }
    private static void defender(Plot p, ServerLevel l, double x, double z, int y, VillageDefender.Rank r, float yaw) {
        Vec3 at = p.at(x, y, z);
        WarBuild.later(() -> WarBuild.count(r.name().toLowerCase(java.util.Locale.ROOT), WarBuild.keep(VillageDefender.spawn(l, at, r, BlockPos.containing(at), yaw))));
    }
    private static void cleric(Plot p, ServerLevel l, double x, double z, float yaw) {
        Vec3 at = p.at(x, 1, z);
        WarBuild.later(() -> WarBuild.count("cleric", WarBuild.keep(VillageCleric.spawn(l, at, BlockPos.containing(at), yaw))));
    }
    private static void golem(Plot p, ServerLevel l, double x, double z, float yaw) { WarBuild.later(() -> golemNow(p, l, x, z, yaw)); }
    private static void golemNow(Plot p, ServerLevel l, double x, double z, float yaw) {
        IronGolem g = EntityTypes.IRON_GOLEM.create(l, EntitySpawnReason.COMMAND);
        if (g == null) { WarBuild.count("golem (failed)"); return; }
        Vec3 at = p.at(x, 1, z);
        g.snapTo(at.x, at.y, at.z, yaw, 0f);
        g.setPlayerCreated(false);
        g.setPersistenceRequired();
        l.addFreshEntity(g);   // the buff comes as it loads (Golems)
        WarBuild.count("golem");
    }
}
