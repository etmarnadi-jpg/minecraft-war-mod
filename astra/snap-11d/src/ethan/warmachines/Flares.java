package ethan.warmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * War spec 09: flares from the flare gun. A flare goes straight up at 1.2 blocks a tick, slowing to a stop 50 blocks up,
 * then hangs on its little parachute for 25 s, falling slowly. A light block of level 15 rides with it and another sits
 * on the ground under it, so the ground below is lit at night; sparks fall from it. While a flare burns, the city's
 * cannons near it (40 blocks of the jet they shoot at) hit with half the chance ({@link #near}).
 */
public final class Flares {
    private Flares() {}

    public static final double SPEED = 1.2, HEIGHT = 50, SLOW = SPEED * SPEED / (2 * HEIGHT), HANG_FALL = 0.035, FLAK_RANGE = 40;
    public static final int HANG = 500;

    public static final class Flare {
        public final ServerLevel level;
        public Vec3 pos;
        double vy = SPEED;
        public long hangFrom = -1, until = -1;
        public BlockPos light, ground;
        Flare(ServerLevel level, Vec3 pos) { this.level = level; this.pos = pos; }
        public boolean hanging() { return hangFrom >= 0; }
    }

    public static final List<Flare> FLARES = new CopyOnWriteArrayList<>();
    /** Light blocks whose chunk was not loaded when their flare went out: taken away when it is loaded again. */
    private static final List<Object[]> LEFT = new CopyOnWriteArrayList<>();
    /** Self-test: flares fired, flak shots drawn off by a flare. */
    public static int fired, flakDrawn;
    public static Flare last;

    private static final DustParticleOptions GLOW = new DustParticleOptions(0xFFF2C8, 2.2f);
    private static final net.minecraft.core.particles.ColorParticleOption FLASH = net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFF2D0);
    private static final DustParticleOptions RED_GLOW = new DustParticleOptions(0xFF5030, 1.4f);

    /** The flare gun's shot (Weapons): straight up from just above his head. */
    public static void fire(ServerPlayer p) {
        ServerLevel l = (ServerLevel) p.level();
        Vec3 at = p.getEyePosition().add(p.getLookAngle().multiply(1, 0, 1).scale(0.6)).add(0, 0.4, 0);
        launch(l, at);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 2.0f, 0.8f);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.8f, 1.4f);
    }

    public static Flare launch(ServerLevel l, Vec3 at) {
        Flare f = new Flare(l, at);
        FLARES.add(f);
        fired++;
        last = f;
        return f;
    }

    /** True if a burning flare is within r blocks of this point. */
    public static boolean near(Vec3 at, double r) {
        for (Flare f : FLARES) if (f.pos.distanceToSqr(at) <= r * r) return true;
        return false;
    }

    public static void tick(MinecraftServer server) {
        if (FLARES.isEmpty() && LEFT.isEmpty()) return;
        long t0 = System.nanoTime();
        for (Flare f : FLARES) {
            ServerLevel l = f.level;
            long now = l.getGameTime();
            if (!l.hasChunkAt(BlockPos.containing(f.pos))) { out(f); continue; }
            if (!f.hanging()) {
                f.pos = f.pos.add(0, f.vy, 0);
                f.vy -= SLOW;
                if (f.vy <= 0) { f.hangFrom = now; f.until = now + HANG; }
                if (l.getBlockState(BlockPos.containing(f.pos)).isSolid()) { f.hangFrom = now; f.until = now + HANG; }
            } else {
                if (now >= f.until) { out(f); continue; }
                BlockPos below = BlockPos.containing(f.pos.add(0, -HANG_FALL - 0.3, 0));
                if (!l.getBlockState(below).isSolid()) f.pos = f.pos.add(Math.sin(now * 0.05) * 0.01, -HANG_FALL, Math.cos(now * 0.05) * 0.01);
            }
            moveLights(f);
            // the flare itself: a white-hot glow, sparks falling, a little smoke
            l.sendParticles(GLOW, true, true, f.pos.x, f.pos.y, f.pos.z, 2, 0.08, 0.08, 0.08, 0.0);
            // the white-hot ball itself: a firework flash every tick (each lasts 4 and fades, so 4 overlap and the ball
            // stays bright; every other tick read faint in the busy full runs' pictures), seen from far off at night
            l.sendParticles(FLASH, true, true, f.pos.x, f.pos.y, f.pos.z, 1, 0.0, 0.0, 0.0, 0.0);
            l.sendParticles(ParticleTypes.END_ROD, true, true, f.pos.x, f.pos.y, f.pos.z, 1, 0.05, 0.05, 0.05, 0.01);
            if (now % 2 == 0) l.sendParticles(ParticleTypes.FIREWORK, true, true, f.pos.x, f.pos.y - 0.2, f.pos.z, 1, 0.1, 0.05, 0.1, 0.02);
            if (now % 3 == 0) l.sendParticles(RED_GLOW, true, true, f.pos.x, f.pos.y - 0.3, f.pos.z, 1, 0.05, 0.05, 0.05, 0.0);
            if (!f.hanging()) l.sendParticles(ParticleTypes.SMOKE, true, true, f.pos.x, f.pos.y - 0.6, f.pos.z, 1, 0.03, 0.1, 0.03, 0.0);
        }
        if (!LEFT.isEmpty() && server.overworld().getGameTime() % 20 == 0)
            for (Object[] o : LEFT) {
                ServerLevel l = (ServerLevel) o[0];
                BlockPos p = (BlockPos) o[1];
                if (l.hasChunkAt(p)) { clear(l, p); LEFT.remove(o); }
            }
        PerfStats.SERVER.add("flares", t0);
    }

    /** The light in the air rides with the flare; the ground light sits under it. Each moves only when its block changes. */
    private static void moveLights(Flare f) {
        ServerLevel l = f.level;
        BlockPos at = BlockPos.containing(f.pos);
        if (!at.equals(f.light)) {
            if (f.light != null) clear(l, f.light);
            f.light = place(l, at) ? at : null;
        }
        int gy = l.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
        BlockPos g = new BlockPos(at.getX(), gy, at.getZ());
        if (g.getY() < at.getY() - 1 && !g.equals(f.ground)) {
            if (f.ground != null) clear(l, f.ground);
            f.ground = place(l, g) ? g : null;
        }
    }

    private static boolean place(ServerLevel l, BlockPos p) {
        var st = l.getBlockState(p);
        if (!st.isAir() && !st.is(Blocks.LIGHT)) return false;
        l.setBlock(p, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), 2);
        return true;
    }

    private static void clear(ServerLevel l, BlockPos p) {
        if (l.getBlockState(p).is(Blocks.LIGHT)) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
    }

    private static void out(Flare f) {
        FLARES.remove(f);
        for (BlockPos p : new BlockPos[]{f.light, f.ground}) {
            if (p == null) continue;
            if (f.level.hasChunkAt(p)) clear(f.level, p);
            else LEFT.add(new Object[]{f.level, p});
        }
        f.light = null;
        f.ground = null;
    }

    /** Server stopping: every flare goes out and takes its lights with it (no stray light blocks saved in the world). */
    public static void stopAll() {
        for (Flare f : FLARES) out(f);
        for (Object[] o : LEFT) clear((ServerLevel) o[0], (BlockPos) o[1]);
        LEFT.clear();
    }
}
