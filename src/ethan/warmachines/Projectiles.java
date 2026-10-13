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
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Flying missiles and green doom balls. They really travel (so you see them go far) and blow up where they land. */
public final class Projectiles {
    private Projectiles() {}

    public enum Kind { ROCKET, DOOM_BALL, DOOM_GIANT }

    private static final class P {
        ServerLevel level; LivingEntity owner; Vec3 pos, vel; Kind kind; int life;
        float direct, power;   // direct hit damage and blast power (rockets take theirs from the shot)
    }

    private static final List<P> LIST = new ArrayList<>();
    /** Counters the self test reads. */
    public static int launched, exploded;
    /** Self-test: projectiles that ran out of life, flew into unloaded land, or lost their shooter; the last blast point. */
    public static int expired, unloaded, ownerGone;
    public static Vec3 lastBlastAt;
    public static double farthestTravel;

    private static final DustParticleOptions GREEN = new DustParticleOptions(0x22FF55, 1.7f);
    private static final DustParticleOptions GREEN_BIG = new DustParticleOptions(0x33FF66, 4.0f);
    private static final DustParticleOptions DARK = new DustParticleOptions(0x0B5A22, 3.0f);

    /** The point the crosshair is on (blocks only), or a far point straight ahead. */
    public static Vec3 aimPoint(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 far = eye.add(p.getLookAngle().scale(range));
        BlockHitResult h = p.level().clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return h.getType() == HitResult.Type.MISS ? far : h.getLocation();
    }

    /** Where a hand is: side = -1 left, +1 right, 0 centre. */
    public static Vec3 hand(ServerPlayer p, double side) {
        Vec3 look = p.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        return p.getEyePosition().add(look.scale(1.3)).add(right.scale(0.55 * side)).add(0, -0.3, 0);
    }

    /** Rocket defaults (SPEC-00 tank row): direct 25, one soft blast of 5, flies 300 blocks. */
    public static final float ROCKET_DIRECT = 25f, ROCKET_POWER = 5f;
    public static final double ROCKET_RANGE = 300.0, ROCKET_SPEED = 4.0;

    public static void launch(ServerPlayer owner, Kind kind, Vec3 from, Vec3 to) {
        if (kind == Kind.ROCKET) { launchRocket(owner, from, to, ROCKET_DIRECT, ROCKET_POWER, ROCKET_RANGE); return; }
        launch(owner, kind, from, to, kind == Kind.DOOM_BALL ? 30f : 120f, 0f, -1);
    }

    /** A tank rocket from any shooter (player or AI): direct hit damage, one soft blast, range in blocks. */
    public static void launchRocket(LivingEntity owner, Vec3 from, Vec3 to, float direct, float power, double range) {
        launch(owner, Kind.ROCKET, from, to, direct, power, (int) Math.ceil(range / ROCKET_SPEED));
    }

    private static void launch(LivingEntity owner, Kind kind, Vec3 from, Vec3 to, float direct, float power, int life) {
        P p = new P();
        p.level = (ServerLevel) owner.level();
        p.direct = direct;
        p.power = power;
        p.owner = owner;
        p.kind = kind;
        p.pos = from;
        Vec3 dir = to.subtract(from);
        dir = dir.lengthSqr() < 1e-4 ? owner.getLookAngle() : dir.normalize();
        double speed = switch (kind) { case ROCKET -> ROCKET_SPEED; case DOOM_BALL -> 3.0; case DOOM_GIANT -> 2.2; };
        p.vel = dir.scale(speed);
        p.life = life > 0 ? life : switch (kind) { case ROCKET -> 75; case DOOM_BALL -> 220; case DOOM_GIANT -> 280; };
        synchronized (LIST) { LIST.add(p); }
        launched++;
    }

    public static void tick() {
        synchronized (LIST) {
            Iterator<P> it = LIST.iterator();
            while (it.hasNext()) {
                P p = it.next();
                if (!step(p)) it.remove();
            }
        }
    }

    /** One tick of flight; false when the projectile is finished. */
    private static boolean step(P p) {
        if (!p.owner.isAlive() || p.owner.level() != p.level) { ownerGone++; return false; }
        if (--p.life < 0) { expired++; return false; }
        double radius = p.kind == Kind.DOOM_GIANT ? 2.2 : p.kind == Kind.DOOM_BALL ? 0.7 : 0.5;
        int sub = (int) Math.ceil(p.vel.length() / 1.2);
        Vec3 stepV = p.vel.scale(1.0 / sub);
        for (int i = 0; i < sub; i++) {
            Vec3 next = p.pos.add(stepV);
            if (!p.level.hasChunkAt(BlockPos.containing(next))) { unloaded++; return false; }
            BlockHitResult bh = p.level.clip(new ClipContext(p.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p.owner));
            Entity ignore = p.owner.getRootVehicle();
            EntityHitResult eh = ProjectileUtil.getEntityHitResult(p.level, p.owner, p.pos, next,
                    new AABB(p.pos, next).inflate(radius + 0.6),
                    e -> !e.isSpectator() && e.isPickable() && e != p.owner && e != ignore && !e.isPassengerOfSameVehicle(p.owner),
                    (float) radius);
            Vec3 hit = null;
            Entity victim = null;
            if (bh.getType() != HitResult.Type.MISS) hit = bh.getLocation();
            if (eh != null && (hit == null || eh.getLocation().distanceToSqr(p.pos) < hit.distanceToSqr(p.pos))) {
                hit = eh.getLocation();
                victim = eh.getEntity();
            }
            trail(p, hit != null ? hit : next);
            if (hit != null) {
                detonate(p, hit, victim);
                return false;
            }
            p.pos = next;
        }
        return true;
    }

    private static void trail(P p, Vec3 at) {
        ServerLevel l = p.level;
        switch (p.kind) {
            case ROCKET -> {
                l.sendParticles(ParticleTypes.FLAME, true, true, at.x, at.y, at.z, 5, 0.06, 0.06, 0.06, 0.02);
                l.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, at.x, at.y, at.z, 2, 0.1, 0.1, 0.1, 0.0);
                l.sendParticles(ParticleTypes.SMOKE, true, true, at.x, at.y, at.z, 3, 0.2, 0.2, 0.2, 0.0);
                l.sendParticles(ParticleTypes.FIREWORK, true, true, at.x, at.y, at.z, 2, 0.04, 0.04, 0.04, 0.05);
            }
            case DOOM_BALL -> {
                l.sendParticles(GREEN, true, true, at.x, at.y, at.z, 14, 0.28, 0.28, 0.28, 0.0);
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, at.x, at.y, at.z, 2, 0.35, 0.35, 0.35, 0.0);
            }
            case DOOM_GIANT -> {
                l.sendParticles(GREEN_BIG, true, true, at.x, at.y, at.z, 90, 1.5, 1.5, 1.5, 0.0);
                l.sendParticles(DARK, true, true, at.x, at.y, at.z, 30, 1.9, 1.9, 1.9, 0.0);
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, at.x, at.y, at.z, 14, 2.0, 2.0, 2.0, 0.0);
            }
        }
    }

    private static void detonate(P p, Vec3 at, Entity victim) {
        exploded++;
        lastBlastAt = at;
        farthestTravel = Math.max(farthestTravel, p.owner.position().distanceTo(at));
        ServerLevel l = p.level;
        float direct = p.direct;
        if (victim != null && (victim instanceof LivingEntity || victim.isAttackable())) {
            if (victim instanceof LivingEntity le) le.damageCooldownTime = 0;
            if (p.kind == Kind.ROCKET) {
                // a rocket is a warhead, not a bullet: its direct hit counts as an explosion (tanks take x0.5)
                victim.hurtServer(l, l.damageSources().explosion(p.owner, p.owner), direct);
            } else {
                Shooting.SHOOTING = true;
                try { victim.hurtServer(l, p.owner instanceof net.minecraft.world.entity.player.Player pl ? l.damageSources().playerAttack(pl) : l.damageSources().mobAttack(p.owner), direct); }
                finally { Shooting.SHOOTING = false; }
            }
        }
        var rnd = p.owner.getRandom();
        switch (p.kind) {
            case ROCKET -> Shooting.blast(l, p.owner, at, p.power, true);   // one blast (the old 6 extra blasts are gone)
            case DOOM_BALL -> {
                Shooting.blast(l, p.owner, at, 7f, true);
                l.sendParticles(GREEN_BIG, true, true, at.x, at.y, at.z, 80, 2.5, 2.5, 2.5, 0.0);
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, at.x, at.y, at.z, 40, 3.0, 3.0, 3.0, 0.0);
            }
            case DOOM_GIANT -> {
                Shooting.blast(l, p.owner, at, 24f, true);
                for (int i = 0; i < 9; i++) {
                    Vec3 o = new Vec3((rnd.nextDouble() - 0.5) * 34, rnd.nextDouble() * 8 - 3, (rnd.nextDouble() - 0.5) * 34);
                    Shooting.blast(l, p.owner, at.add(o), 8f, true);
                }
                l.sendParticles(GREEN_BIG, true, true, at.x, at.y, at.z, 400, 9.0, 6.0, 9.0, 0.0);
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, at.x, at.y, at.z, 200, 10.0, 7.0, 10.0, 0.0);
                if (p.owner instanceof ServerPlayer sp) Shockwaves.start(sp, l, at, 30);
            }
        }
        l.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 4f, p.kind == Kind.ROCKET ? 0.8f : 0.55f);
    }
}
