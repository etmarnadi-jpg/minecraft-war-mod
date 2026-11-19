package ethan.warmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;

/**
 * War phase 10: a turned building frame for {@link WarBuild}. Local x runs right, local z runs back (local -z is the
 * front), local y = 0 is the ground's top block (the floor of the site), 1 the first block above it. {@code rot} turns the
 * frame clockwise in quarter turns (0: local -z is north). Every block goes through {@link WarBuild#put} (one budgeted
 * queue, drained a few thousand blocks per tick); block states are turned with the frame.
 */
final class Plot {
    final int ox, oy, oz, rot;
    final Rotation r;

    Plot(int ox, int oy, int oz, int rot) {
        this.ox = ox; this.oy = oy; this.oz = oz; this.rot = ((rot % 4) + 4) % 4;
        this.r = switch (this.rot) { case 1 -> Rotation.CLOCKWISE_90; case 2 -> Rotation.CLOCKWISE_180; case 3 -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; };
    }

    int wx(int lx, int lz) { return switch (rot) { case 1 -> ox - lz; case 2 -> ox - lx; case 3 -> ox + lz; default -> ox + lx; }; }
    int wz(int lx, int lz) { return switch (rot) { case 1 -> oz + lx; case 2 -> oz - lz; case 3 -> oz - lx; default -> oz + lz; }; }
    BlockPos pos(int lx, int ly, int lz) { return new BlockPos(wx(lx, lz), oy + ly, wz(lx, lz)); }
    /** A point in the frame (block centres are at .5) to a world point. */
    Vec3 at(double lx, double ly, double lz) {
        double x = switch (rot) { case 1 -> ox + 1 - lz; case 2 -> ox + 1 - lx; case 3 -> ox + lz; default -> ox + lx; };
        double z = switch (rot) { case 1 -> oz + lx; case 2 -> oz + 1 - lz; case 3 -> oz + 1 - lx; default -> oz + lz; };
        return new Vec3(x, oy + ly, z);
    }
    /** Centre of a block's top face (where something standing on block ly-1 has its feet). */
    Vec3 c(int lx, int ly, int lz) { return at(lx + 0.5, ly, lz + 0.5); }
    /** Local yaw (0 faces local +z, 90 faces local -x, 180 faces the front) to world yaw. */
    float yaw(float local) { return local + 90f * rot; }
    Direction dir(Direction local) { return r.rotate(local); }

    /** A frame inside this one: origin at local (lx, lz), turned a further dr quarter turns. */
    Plot sub(int lx, int lz, int dr) { return new Plot(wx(lx, lz), oy, wz(lx, lz), rot + dr); }
    Plot up(int dy) { return new Plot(ox, oy + dy, oz, rot); }

    /**
     * A frame for a building whose footprint is [ax..bx] x [az..bz] here and whose front faces side f (0 front/-z, 1 right/+x,
     * 2 back/+z, 3 left/-x). In the new frame the footprint is x 0..w-1, z 0..d-1 with the front at z = 0. Returns {frame, w, d}.
     */
    Object[] lot(int ax, int az, int bx, int bz, int f) {
        return switch (f) {
            case 1 -> new Object[]{sub(bx, az, 1), bz - az + 1, bx - ax + 1};
            case 2 -> new Object[]{sub(bx, bz, 2), bx - ax + 1, bz - az + 1};
            case 3 -> new Object[]{sub(ax, bz, 3), bz - az + 1, bx - ax + 1};
            default -> new Object[]{sub(ax, az, 0), bx - ax + 1, bz - az + 1};
        };
    }

    // ------------------------------------------------------------------ placing
    void set(int lx, int ly, int lz, BlockState s) { WarBuild.put(pos(lx, ly, lz), rot == 0 ? s : s.rotate(r)); }
    void air(int lx, int ly, int lz) { set(lx, ly, lz, AIR); }
    void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        BlockState t = rot == 0 ? s : s.rotate(r);
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) WarBuild.put(pos(x, y, z), t);
    }
    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Mix m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, m.at(wx(x, z), oy + y, wz(x, z)));
    }
    /** The four walls of a box (no floor, no roof). */
    void walls(int x1, int y1, int z1, int x2, int y2, int z2, Mix m) {
        fill(x1, y1, z1, x2, y2, z1, m); fill(x1, y1, z2, x2, y2, z2, m);
        fill(x1, y1, z1, x1, y2, z2, m); fill(x2, y1, z1, x2, y2, z2, m);
    }
    void walls(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) { walls(x1, y1, z1, x2, y2, z2, Mix.of(s)); }
    /** Something run when the queue reaches this point (after the blocks before it are placed). */
    void then(Runnable r) { WarBuild.later(r); }

    // ------------------------------------------------------------------ materials
    /** A block chosen by position (fixed, so a rebuild gives the same look). */
    interface Mix {
        BlockState at(int x, int y, int z);
        static Mix of(BlockState s) { return (x, y, z) -> s; }
        /** a with chance 1-pb-pc, b with chance pb, c with chance pc. */
        static Mix of(BlockState a, BlockState b, double pb, BlockState c, double pc) {
            return (x, y, z) -> { double h = hash(x, y, z); return h < pb ? b : h < pb + pc ? c : a; };
        }
    }

    static double hash(int x, int y, int z) {
        long h = x * 73856093L ^ y * 19349663L ^ z * 83492791L;
        h ^= h >>> 13; h *= 0x5bd1e995L; h ^= h >>> 15;
        return (h & 0xffffff) / (double) 0x1000000;
    }

    static final BlockState AIR = Blocks.AIR.defaultBlockState();
    static final Mix STONE_WALL = Mix.of(Blocks.STONE_BRICKS.defaultBlockState(), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 0.15, Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), 0.13);
    static final Mix COBBLE = Mix.of(Blocks.COBBLESTONE.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 0.25, Blocks.ANDESITE.defaultBlockState(), 0.1);
    static final Mix PAVING = Mix.of(Blocks.STONE_BRICKS.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), 0.3, Blocks.POLISHED_ANDESITE.defaultBlockState(), 0.25);
    static final Mix LANE = Mix.of(Blocks.DIRT_PATH.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(), 0.25, Blocks.COARSE_DIRT.defaultBlockState(), 0.15);
    static final Mix GRAVEL_ROAD = Mix.of(Blocks.GRAVEL.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState(), 0.12, Blocks.DIRT_PATH.defaultBlockState(), 0.12);
    static final Mix GRASS = Mix.of(Blocks.GRASS_BLOCK.defaultBlockState());

    static BlockState conc(DyeColor c) { return Blocks.CONCRETE.pick(c).defaultBlockState(); }
    static BlockState wool(DyeColor c) { return Blocks.WOOL.pick(c).defaultBlockState(); }
    static BlockState glassPane(DyeColor c) { return Blocks.STAINED_GLASS_PANE.pick(c).defaultBlockState(); }
    static BlockState terracotta(DyeColor c) { return Blocks.DYED_TERRACOTTA.pick(c).defaultBlockState(); }
    static BlockState carpet(DyeColor c) { return Blocks.CARPET.pick(c).defaultBlockState(); }

    static BlockState stairs(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }
    static BlockState slab(Block b, boolean top) { return b.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM); }
    static BlockState log(Block b, Direction.Axis a) { return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, a); }
    static BlockState facing(Block b, Direction d) { return b.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, d); }
    static BlockState lantern(boolean hanging) { return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging); }
    static BlockState soulLantern(boolean hanging) { return Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging); }
    static BlockState light(int level) { return Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level); }

    // ------------------------------------------------------------------ small pieces
    /** A door (two halves) at x, y, z facing f (the side it is seen from outside). */
    void door(int x, int y, int z, Block b, Direction f, boolean right) {
        BlockState d = b.defaultBlockState().setValue(DoorBlock.FACING, f).setValue(DoorBlock.HINGE, right ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT);
        set(x, y, z, d.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(x, y + 1, z, d.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /** A bed with its head toward `head` from the foot block. */
    void bed(int x, int y, int z, Direction head, DyeColor c) {
        BlockState b = Blocks.BED.pick(c).defaultBlockState().setValue(BedBlock.FACING, head);
        set(x, y, z, b.setValue(BedBlock.PART, BedPart.FOOT));
        set(x + head.getStepX(), y, z + head.getStepZ(), b.setValue(BedBlock.PART, BedPart.HEAD));
    }

    /** A lamp post: a stone foot, three fence posts and a lantern. */
    void lampPost(int x, int z, int y0) {
        set(x, y0, z, Blocks.COBBLESTONE_WALL.defaultBlockState());
        for (int i = 1; i <= 3; i++) set(x, y0 + i, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
        set(x, y0 + 4, z, lantern(false));
    }

    /** A sign on a wall (facing f) with up to four lines, written once the block is there. */
    void wallSign(int x, int y, int z, Direction f, Block wallSign, DyeColor ink, boolean glow, String... lines) {
        set(x, y, z, wallSign.defaultBlockState().setValue(WallSignBlock.FACING, f));
        BlockPos p = pos(x, y, z);
        then(() -> WarBuild.writeSign(p, ink, glow, lines));
    }

    /** A standing sign turned to face f. */
    void standingSign(int x, int y, int z, Direction f, Block sign, DyeColor ink, boolean glow, String... lines) {
        int rotation = switch (f) { case SOUTH -> 0; case WEST -> 4; case NORTH -> 8; default -> 12; };
        set(x, y, z, sign.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation));
        BlockPos p = pos(x, y, z);
        then(() -> WarBuild.writeSign(p, ink, glow, lines));
    }

    /** A chest facing f filled by `fill` once placed. */
    void chest(int x, int y, int z, Direction f, java.util.function.Consumer<net.minecraft.world.level.block.entity.ChestBlockEntity> fill) {
        set(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, f));
        if (fill != null) {
            BlockPos p = pos(x, y, z);
            then(() -> { if (WarBuild.level().getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity be) { fill.accept(be); be.setChanged(); } });
        }
    }

    /** A standing banner with a base colour and pattern layers (pairs of pattern key and colour). */
    void banner(int x, int y, int z, int rotation16, DyeColor base, Object... layers) {
        set(x, y, z, Blocks.BANNER.pick(base).defaultBlockState().setValue(BannerBlock.ROTATION, rotation16));
        BlockPos p = pos(x, y, z);
        then(() -> WarBuild.patterns(p, base, layers));
    }
    void wallBanner(int x, int y, int z, Direction f, DyeColor base, Object... layers) {
        set(x, y, z, Blocks.WALL_BANNER.pick(base).defaultBlockState().setValue(WallBannerBlock.FACING, f));
        BlockPos p = pos(x, y, z);
        then(() -> WarBuild.patterns(p, base, layers));
    }

    /**
     * A pitched roof over the box x0..x1, z0..z1 (walls up to y = top - 1), ridge along x (ridgeX) or z, with 1 overhang.
     * Gable ends are filled with `gable`. Returns the ridge height.
     */
    int roof(int x0, int z0, int x1, int z1, int top, boolean ridgeX, Block stair, Block slabB, BlockState gable) {
        if (ridgeX) {
            int a = z0 - 1, b = z1 + 1, y = top, i = 0;
            while (a < b) {
                for (int x = x0 - 1; x <= x1 + 1; x++) {
                    set(x, y, a, stairs(stair, Direction.SOUTH, false));
                    set(x, y, b, stairs(stair, Direction.NORTH, false));
                }
                if (i > 0) for (int z = a + 1; z <= b - 1; z++) { set(x0, y, z, gable); set(x1, y, z, gable); }
                else for (int z = a + 1; z <= b - 1; z++) { set(x0, y, z, gable); set(x1, y, z, gable); }
                a++; b--; y++; i++;
            }
            if (a == b) for (int x = x0 - 1; x <= x1 + 1; x++) set(x, y - 1 + 1, a, slab(slabB, false));
            return y;
        } else {
            int a = x0 - 1, b = x1 + 1, y = top, i = 0;
            while (a < b) {
                for (int z = z0 - 1; z <= z1 + 1; z++) {
                    set(a, y, z, stairs(stair, Direction.EAST, false));
                    set(b, y, z, stairs(stair, Direction.WEST, false));
                }
                for (int x = a + 1; x <= b - 1; x++) { set(x, y, z0, gable); set(x, y, z1, gable); }
                a++; b--; y++; i++;
            }
            if (a == b) for (int z = z0 - 1; z <= z1 + 1; z++) set(a, y, z, slab(slabB, false));
            return y;
        }
    }

    /** Crenellations: a parapet one block high on y and merlons on y + 1 every other block, around x0..x1, z0..z1. */
    void crenels(int x0, int z0, int x1, int z1, int y, Mix m) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            if (x != x0 && x != x1 && z != z0 && z != z1) continue;
            set(x, y, z, m.at(wx(x, z), oy + y, wz(x, z)));
            if (((x + z) & 1) == 0) set(x, y + 1, z, m.at(wx(x, z), oy + y + 1, wz(x, z)));
        }
    }

    /** A disc of radius rad at y (inclusive of edge distance <= rad + 0.5). */
    void disc(int cx, int cz, double rad, int y, Mix m) {
        int R = (int) Math.ceil(rad);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++)
            if (dx * dx + dz * dz <= (rad + 0.5) * (rad + 0.5)) set(cx + dx, y, cz + dz, m.at(wx(cx + dx, cz + dz), oy + y, wz(cx + dx, cz + dz)));
    }

    /** A ring: blocks whose distance from the centre is in [r0, r1]. */
    void ring(int cx, int cz, double r0, double r1, int y1, int y2, Mix m) {
        int R = (int) Math.ceil(r1);
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d < r0 - 0.5 || d > r1 + 0.5) continue;
            for (int y = y1; y <= y2; y++) set(cx + dx, y, cz + dz, m.at(wx(cx + dx, cz + dz), oy + y, wz(cx + dx, cz + dz)));
        }
    }

    /** Big block letters and digits (3 x 5) laid flat on the ground at y, reading along +x, top row toward -z. */
    /**
     * Text painted on the ground, inside the box whose low corner is (x0, z0), the right way up for someone looking `reader`
     * (NORTH = towards -z, the plain flatText).
     */
    void flatText(String s, int x0, int y, int z0, BlockState ink, int scale, Direction reader) {
        int W = 4 * scale * s.length() - scale, H = 5 * scale, i0 = 0;
        for (char ch : s.toCharArray()) {
            String[] g = GLYPHS.getOrDefault(ch, GLYPHS.get(' '));
            for (int row = 0; row < 5; row++) for (int col = 0; col < 3; col++)
                if (g[row].charAt(col) == '#') for (int a = 0; a < scale; a++) for (int b = 0; b < scale; b++) {
                    int i = i0 + col * scale + a, j = row * scale + b;
                    switch (reader) {
                        case SOUTH -> set(x0 + W - 1 - i, y, z0 + H - 1 - j, ink);
                        case WEST -> set(x0 + j, y, z0 + W - 1 - i, ink);
                        case EAST -> set(x0 + H - 1 - j, y, z0 + i, ink);
                        default -> set(x0 + i, y, z0 + j, ink);
                    }
                }
            i0 += 4 * scale;
        }
    }

    void flatText(String s, int x0, int y, int z0, BlockState ink, int scale) {
        int cx = x0;
        for (char ch : s.toCharArray()) {
            String[] g = GLYPHS.getOrDefault(ch, GLYPHS.get(' '));
            for (int row = 0; row < 5; row++) for (int col = 0; col < 3; col++)
                if (g[row].charAt(col) == '#') for (int a = 0; a < scale; a++) for (int b = 0; b < scale; b++) set(cx + col * scale + a, y, z0 + row * scale + b, ink);
            cx += 4 * scale;
        }
    }

    static final java.util.Map<Character, String[]> GLYPHS = new java.util.HashMap<>();
    static {
        GLYPHS.put(' ', new String[]{"...", "...", "...", "...", "..."});
        GLYPHS.put('0', new String[]{"###", "#.#", "#.#", "#.#", "###"});
        GLYPHS.put('1', new String[]{".#.", "##.", ".#.", ".#.", "###"});
        GLYPHS.put('2', new String[]{"###", "..#", "###", "#..", "###"});
        GLYPHS.put('3', new String[]{"###", "..#", ".##", "..#", "###"});
        GLYPHS.put('4', new String[]{"#.#", "#.#", "###", "..#", "..#"});
        GLYPHS.put('5', new String[]{"###", "#..", "###", "..#", "###"});
        GLYPHS.put('6', new String[]{"###", "#..", "###", "#.#", "###"});
        GLYPHS.put('7', new String[]{"###", "..#", ".#.", ".#.", ".#."});
        GLYPHS.put('8', new String[]{"###", "#.#", "###", "#.#", "###"});
        GLYPHS.put('9', new String[]{"###", "#.#", "###", "..#", "###"});
        GLYPHS.put('H', new String[]{"#.#", "#.#", "###", "#.#", "#.#"});
    }
}
