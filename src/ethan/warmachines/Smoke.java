package ethan.warmachines;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * War spec 09: smoke clouds from smoke grenades. A cloud is 8 blocks wide and 5 high and lasts 14 s; while it stands, any
 * unit's line of sight through it fails ({@link #blocks}: the soldiers, the city's archers, cannons, catapults, ballistae,
 * trebuchets), on both sides. White (grey-white campfire smoke) or red (red dust in the smoke).
 */
public final class Smoke {
    private Smoke() {}

    public static final double RADIUS = 4.0, HEIGHT = 5.0;
    public static final int LIFE = 280;

    public static final class Cloud {
        public final ServerLevel level;
        public final Vec3 base;      // the ground at its middle
        public final boolean red;
        public final long until;
        Cloud(ServerLevel level, Vec3 base, boolean red, long until) { this.level = level; this.base = base; this.red = red; this.until = until; }
    }

    public static final List<Cloud> CLOUDS = new CopyOnWriteArrayList<>();
    /** Self-test: clouds made, lines of sight cut. */
    public static int made, cut;

    private static final DustParticleOptions RED = new DustParticleOptions(0xC81E1E, 4.0f);
    private static final DustParticleOptions RED_DARK = new DustParticleOptions(0x8A1414, 3.2f);
    private static final DustParticleOptions WHITE = new DustParticleOptions(0xE8E8E4, 4.0f);

    /** A cloud on the ground at this point. */
    public static Cloud burst(ServerLevel level, Vec3 at, boolean red) { return burst(level, at, red, LIFE); }

    /** A cloud that stands for this many ticks (the army's smoke screen before an assault stands longer than a grenade's). */
    public static Cloud burst(ServerLevel level, Vec3 at, boolean red, int life) {
        Cloud c = new Cloud(level, at, red, level.getGameTime() + life);
        CLOUDS.add(c);
        made++;
        level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, net.minecraft.sounds.SoundSource.PLAYERS, 1.6f, 0.6f);
        level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_LAUNCH, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 0.5f);
        // the first puff fills the cloud at once
        for (int i = 0; i < 6; i++) puff(c, 10);
        return c;
    }

    /** True if the line a..b in this world passes through a standing cloud (a cylinder 8 wide, 5 high). */
    public static boolean blocks(net.minecraft.world.level.Level level, Vec3 a, Vec3 b) {
        if (CLOUDS.isEmpty()) return false;
        // phase 11E: only this world's clouds (a cloud of another world or dimension blocked sight at the same coordinates)
        for (Cloud c : CLOUDS) if (c.level == level && crosses(c, a, b)) { cut++; return true; }
        return false;
    }

    /** Phase 11E: the server stopped or started: no cloud outlives its world. */
    public static void clearAll() { CLOUDS.clear(); }

    static boolean crosses(Cloud c, Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dz = b.z - a.z, fx = a.x - c.base.x, fz = a.z - c.base.z;
        double A = dx * dx + dz * dz, B = 2 * (fx * dx + fz * dz), C = fx * fx + fz * fz - RADIUS * RADIUS;
        double t1, t2;
        if (A < 1e-9) { if (C > 0) return false; t1 = 0; t2 = 1; }
        else {
            double disc = B * B - 4 * A * C;
            if (disc < 0) return false;
            double s = Math.sqrt(disc);
            t1 = Math.max(0, (-B - s) / (2 * A));
            t2 = Math.min(1, (-B + s) / (2 * A));
            if (t1 > t2) return false;
        }
        // inside the circle between t1 and t2: is the height there inside the cloud?
        double y1 = a.y + (b.y - a.y) * t1, y2 = a.y + (b.y - a.y) * t2;
        double lo = c.base.y - 0.5, hi = c.base.y + HEIGHT;
        return Math.max(y1, y2) >= lo && Math.min(y1, y2) <= hi;
    }

    private static void puff(Cloud c, int n) {
        var r = c.level.getRandom();
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * (RADIUS - 0.5);
            double x = c.base.x + Math.cos(a) * d, z = c.base.z + Math.sin(a) * d, y = c.base.y + r.nextDouble() * (HEIGHT - 1.5);
            if (c.red) {
                c.level.sendParticles(i % 3 == 0 ? RED_DARK : RED, true, true, x, y, z, 1, 0.4, 0.4, 0.4, 0.0);
                if (i % 4 == 0) c.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, x, y, z, 1, 0.3, 0.2, 0.3, 0.004);
            } else {
                c.level.sendParticles(i % 2 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : WHITE, true, true, x, y, z, 1, 0.3, 0.2, 0.3, 0.004);
                if (i % 3 == 0) c.level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, x, y, z, 1, 0.4, 0.3, 0.4, 0.01);
            }
        }
    }

    public static void tick(MinecraftServer server) {
        if (CLOUDS.isEmpty()) return;
        long t0 = System.nanoTime();
        for (Cloud c : CLOUDS) {
            // phase 11E: a cloud of a world this server does not run (left over from a closed one) goes
            if (server.getLevel(c.level.dimension()) != c.level) { CLOUDS.remove(c); continue; }
            long now = c.level.getGameTime();
            if (now >= c.until) { CLOUDS.remove(c); continue; }
            if (now % 3 == 0) puff(c, now + 40 >= c.until ? 4 : 9);   // thins out in its last 2 s
        }
        PerfStats.SERVER.add("smoke", t0);
    }
}
