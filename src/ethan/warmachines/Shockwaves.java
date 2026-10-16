package ethan.warmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** The green earthquake ring: spreads out from the centre, knocks things over and breaks whatever is not too tough. */
public final class Shockwaves {
    private Shockwaves() {}

    private static final class W {
        ServerLevel level; ServerPlayer owner; Vec3 c; double r; double max;
    }

    private static final List<W> LIST = new ArrayList<>();
    /** Phase 11E: the world closed; its rings go with it. */
    public static void clearAll() { synchronized (LIST) { LIST.clear(); } }
    /** Counters the self test reads. */
    public static int started, blocksBroken;
    public static Vec3 lastCenter;
    public static double lastRadius;
    private static final DustParticleOptions RING = new DustParticleOptions(0x33FF66, 2.4f);

    public static void start(ServerPlayer owner, ServerLevel level, Vec3 c, double max) {
        W w = new W();
        w.level = level; w.owner = owner; w.c = c; w.r = 2; w.max = max;
        lastCenter = c;
        synchronized (LIST) { LIST.add(w); }
        started++;
        level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6f, 0.4f);
    }

    public static void tick() {
        synchronized (LIST) {
            Iterator<W> it = LIST.iterator();
            while (it.hasNext()) {
                W w = it.next();
                if (!step(w)) it.remove();
            }
        }
    }

    private static boolean step(W w) {
        double inner = w.r - 1.8, outer = w.r + 1.8;
        ServerLevel l = w.level;
        int cx = (int) Math.floor(w.c.x), cz = (int) Math.floor(w.c.z), cy = (int) Math.floor(w.c.y);
        int R = (int) Math.ceil(outer);
        var rnd = w.owner.getRandom();
        int broken = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d < inner || d > outer) continue;
                int x = cx + dx, z = cz + dz;
                if (!l.hasChunkAt(pos.set(x, cy, z))) continue;
                // find the ground near the centre height, then break the ground's top layer and what stands on it
                int top = Integer.MIN_VALUE;
                for (int y = cy + 8; y >= cy - 10; y--) {
                    BlockState st = l.getBlockState(pos.set(x, y, z));
                    if (!st.isAir() && !st.getCollisionShape(l, pos).isEmpty()) { top = y; break; }
                }
                if (top == Integer.MIN_VALUE) continue;
                if (rnd.nextInt(8) == 0) {
                    l.sendParticles(RING, true, true, x + 0.5, top + 1.2, z + 0.5, 3, 0.4, 0.5, 0.4, 0.0);
                }
                // everything standing above the floor (trees, walls, hills up to the scan height) goes; the floor itself only cracks in places
                for (int y = top; y >= cy - 2; y--) {
                    pos.set(x, y, z);
                    BlockState st = l.getBlockState(pos);
                    if (st.isAir()) continue;
                    float hard = st.getDestroySpeed(l, pos);
                    if (hard < 0f || hard > 6f) continue;             // bedrock, obsidian and so on hold
                    if (y == cy - 2 && rnd.nextInt(3) != 0) continue;
                    if (y == cy - 1 && rnd.nextInt(4) == 0) continue;
                    if (l.destroyBlock(pos.immutable(), true, w.owner, 512)) { broken++; blocksBroken++; }
                }
            }
        }
        // knock everything standing in the ring over
        AABB box = new AABB(w.c.x - outer, w.c.y - 6, w.c.z - outer, w.c.x + outer, w.c.y + 10, w.c.z + outer);
        for (Entity e : l.getEntities(w.owner, box, en -> !(en instanceof ItemEntity) && !(en instanceof ExperienceOrb))) {
            if (e == w.owner || e == w.owner.getRootVehicle()) continue;
            // phase 14 (friendly fire off, Ethan 15 Oct 2026): his own side is not thrown about either (its hurt was kept off,
            // the knock was not: his soldiers and machines flew)
            if (Side.friendly(w.owner, e) || e.getRootVehicle() != e && Side.friendly(w.owner, e.getRootVehicle())) continue;
            double dd = Math.sqrt((e.getX() - w.c.x) * (e.getX() - w.c.x) + (e.getZ() - w.c.z) * (e.getZ() - w.c.z));
            if (dd < inner || dd > outer) continue;
            Vec3 away = new Vec3(e.getX() - w.c.x, 0, e.getZ() - w.c.z);
            away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
            e.setDeltaMovement(away.x * 1.6, 0.9, away.z * 1.6);
            e.syncVelocity = true; e.needsSync = true;
            if (e instanceof LivingEntity le) {
                le.damageCooldownTime = 0;
                Shooting.SHOOTING = true;
                try { le.hurtServer(l, l.damageSources().playerAttack(w.owner), 18f); } finally { Shooting.SHOOTING = false; }
            }
        }
        lastRadius = w.r;
        w.r += 2.0;
        return w.r < w.max;
    }
}
