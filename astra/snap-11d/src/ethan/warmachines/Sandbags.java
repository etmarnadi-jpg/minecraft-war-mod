package ethan.warmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * War spec 08: the engineers' sandbag walls. A wall is 5 wide and 2 high, across the way it faces: brown terracotta
 * below, smooth sandstone slabs on top (double in the middle three, a half slab at each end, so it reads as a stacked
 * bag wall). Built only into air or replaceable blocks (grass, flowers, snow). At most {@link #MAX} walls stand at
 * once; after {@link #lifeTicks} (5 minutes) a wall comes down one block a second, top first, and only blocks that are
 * still the ones it placed. Kept in memory only: a wall standing when the server stops stays.
 */
public final class Sandbags {
    private Sandbags() {}

    public static final int MAX = 6, WIDTH = 5;
    /** How long a wall stands (ticks); the self-test shortens it. */
    public static int lifeTicks = 6000;

    private static final class Wall {
        final ServerLevel level;
        final List<BlockPos> blocks = new ArrayList<>();
        final List<BlockState> states = new ArrayList<>();
        final long builtAt;
        Wall(ServerLevel level, long builtAt) { this.level = level; this.builtAt = builtAt; }
    }

    private static final List<Wall> WALLS = new ArrayList<>();
    /** Self-test: walls built, blocks taken down by decay, and the last wall's blocks. */
    public static int built, decayed;
    public static final List<BlockPos> LAST = new ArrayList<>();

    public static int alive() { return WALLS.size(); }

    /**
     * A wall centred dist blocks ahead of from along facing (Minecraft yaw), across that direction. False when MAX walls
     * stand or nothing could be placed.
     */
    public static boolean build(ServerLevel level, Vec3 from, float facingYaw, double dist) {
        if (WALLS.size() >= MAX) return false;
        double y = Math.toRadians(facingYaw);
        double fx = -Math.sin(y), fz = Math.cos(y);
        double rx = -fz, rz = fx;   // across
        Vec3 c = from.add(fx * dist, 0, fz * dist);
        Wall w = new Wall(level, level.getGameTime());
        BlockState low = Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.BROWN).defaultBlockState();
        BlockState dbl = Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        BlockState half = Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        int baseY = (int) Math.floor(from.y);
        for (int i = -WIDTH / 2; i <= WIDTH / 2; i++) {
            int x = (int) Math.floor(c.x + rx * i), z = (int) Math.floor(c.z + rz * i);
            BlockPos col = new BlockPos(x, baseY, z);
            if (!level.hasChunkAt(col)) continue;
            int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(gy - baseY) > 3) gy = baseY;
            BlockPos b0 = new BlockPos(x, gy, z), b1 = b0.above();
            boolean end = Math.abs(i) == WIDTH / 2;
            if (put(level, w, b0, low)) put(level, w, b1, end ? half : dbl);
        }
        if (w.blocks.isEmpty()) return false;
        WALLS.add(w);
        built++;
        LAST.clear();
        LAST.addAll(w.blocks);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 1.2f, 0.8f);
        level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
                c.x, c.y + 1, c.z, 30, 1.5, 0.4, 1.5, 0.1);
        return true;
    }

    private static boolean put(ServerLevel level, Wall w, BlockPos p, BlockState s) {
        BlockState there = level.getBlockState(p);
        if (!there.isAir() && !there.canBeReplaced()) return false;
        if (!level.setBlock(p, s, 3)) return false;
        w.blocks.add(p);
        w.states.add(s);
        return true;
    }

    /** Old walls come down a block a second, top row first. */
    public static void tick(MinecraftServer server) {
        if (WALLS.isEmpty()) return;
        long t0 = System.nanoTime();
        for (int k = WALLS.size() - 1; k >= 0; k--) {
            Wall w = WALLS.get(k);
            long now = w.level.getGameTime();
            if (now - w.builtAt < lifeTicks || (now - w.builtAt) % 20 != 0) continue;
            // the highest block first
            int idx = w.blocks.size() - 1;
            for (int i = w.blocks.size() - 1; i >= 0; i--) if (w.blocks.get(i).getY() > w.blocks.get(idx).getY()) idx = i;
            BlockPos p = w.blocks.remove(idx);
            BlockState s = w.states.remove(idx);
            if (w.level.hasChunkAt(p) && w.level.getBlockState(p).equals(s)) {
                w.level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                w.level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, s),
                        p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.05);
                decayed++;
            }
            if (w.blocks.isEmpty()) WALLS.remove(k);
        }
        PerfStats.SERVER.add("sandbags", t0);
    }

    /** Self-test: forget the walls (their blocks stay). */
    public static void reset() { WALLS.clear(); LAST.clear(); built = decayed = 0; }
}
