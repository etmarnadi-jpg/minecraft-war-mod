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

    public enum Kind { ROCKET, DOOM_BALL, DOOM_GIANT, MISSILE, BOMB, CANNONBALL, BOULDER, ARTY_SHELL, BOLT }

    private static final class P {
        ServerLevel level; LivingEntity owner; Vec3 pos, vel; Kind kind; int life, age;
        float direct, power;   // direct hit damage and blast power (rockets take theirs from the shot)
        Entity target;         // jet missile: the locked target (null = none or lost)
        Vec3 point;            // jet missile without a lock: the crosshair point it steers to
        Entity visual;         // jet missile and bomb: the model the players see (moved here every tick)
        float splash;          // boulder: damage to everyone (not on the shooter's side) within SPLASH_RADIUS of where it lands
        boolean trebuchet;     // a trebuchet's boulder (counted apart)
        double grav = -1;      // its own gravity (the trebuchet's long throw), or -1 for the kind's
        Object tag;            // war spec 09: the artillery strike this shell belongs to (told where it landed)
        boolean warned;        // phase 11D: the men where it will land have been warned (2 s before)
    }

    // ---- the city's old guns (war spec 06): cannonballs and catapult boulders, fired by a cannon or catapult (a Mob) ----
    public static final double CANNONBALL_SPEED = 3.0, CANNONBALL_GRAVITY = 0.01, BOULDER_GRAVITY = 0.05, SPLASH_RADIUS = 4.0;
    public static final float CANNONBALL_DIRECT = 30f, CANNONBALL_POWER = 3f, BOULDER_DIRECT = 40f, BOULDER_POWER = 6f, BOULDER_SPLASH = 15f;
    /** Self-test: where the last cannonball and boulder landed, how many of each, and when (game time). */
    public static Vec3 lastCannonballAt, lastBoulderAt;
    public static Entity lastBallVictim;
    public static int cannonballsLanded, bouldersLanded, splashHits;
    public static long lastBoulderTick;

    /**
     * A cannonball or boulder from a cannon or catapult: starts at from with velocity vel (blocks a tick); gravity
     * (cannonball 0.01, boulder 0.05 a tick, applied before each move) bends its path. Never hits or hurts its own side
     * (it flies through friends; the blast spares them, {@link Shooting.NoSelfHarm}). Its direct hit counts as an
     * explosion (tanks take x0.5). The blast uses vanilla block resistance.
     */
    public static void launchBall(LivingEntity owner, Kind kind, Vec3 from, Vec3 vel, Entity visual) {
        boolean ball = kind == Kind.CANNONBALL;
        P p = launch(owner, kind, from, from.add(vel), ball ? CANNONBALL_DIRECT : BOULDER_DIRECT, ball ? CANNONBALL_POWER : BOULDER_POWER, -1);
        p.vel = vel;
        p.visual = visual;
        p.splash = ball ? 0f : BOULDER_SPLASH;
        place(p);
    }

    /** Gravity of a kind (blocks a tick per tick), applied before the move. */
    public static double gravity(Kind k) {
        return switch (k) { case BOMB -> BOMB_GRAVITY; case CANNONBALL -> CANNONBALL_GRAVITY; case BOULDER -> BOULDER_GRAVITY;
            case ARTY_SHELL -> SHELL_GRAVITY; case BOLT -> BOLT_GRAVITY; default -> 0.0; };
    }

    // ---- war phase 8: the howitzer's shell, the ballista's bolt, the trebuchet's boulder ----
    /** Howitzer shell: leaves the barrel at 4 blocks a tick on a high arc (gravity 0.036: 440 blocks at most), direct 30, one
     *  blast of 5 with vanilla block resistance (walls dent, they do not fall). */
    public static final double SHELL_SPEED = 4.0, SHELL_GRAVITY = 0.036, BOLT_SPEED = 5.0, BOLT_GRAVITY = 0.006, TREBUCHET_SPEED = 3.2, TREBUCHET_GRAVITY = 0.036;
    public static final float SHELL_DIRECT = 30f, SHELL_POWER = 5f, TREBUCHET_DIRECT = 45f, TREBUCHET_POWER = 7f;
    /** The ballista bolt's direct hit (war spec 08): helicopters 45, jets 30, other machines 35 (tanks x0.5), anyone else 20. */
    public static final float BOLT_HELI = 45f, BOLT_JET = 30f, BOLT_MACHINE = 35f, BOLT_OTHER = 20f;
    /** True while a bolt applies its damage: the machine takes the bolt's own number (Machine). */
    public static boolean BOLT_HIT;
    /** Self-test: shells landed (and where), bolts that hit and what they hit, trebuchet boulders landed. */
    public static int shellsLanded, boltHits, boltsLaunched, trebuchetLanded;
    public static Vec3 lastShellAt;
    public static Entity lastBoltVictim;
    public static final List<Vec3> SHELL_LANDINGS = new ArrayList<>();

    /** A howitzer shell from owner at from with velocity vel (the model rides along). */
    public static void launchShell(LivingEntity owner, Vec3 from, Vec3 vel, Entity visual) { launchShell(owner, from, vel, visual, null); }

    /** War spec 09: a shell of a radio strike; {@link Artillery#landed} hears where it lands. */
    public static void launchShell(LivingEntity owner, Vec3 from, Vec3 vel, Entity visual, Object tag) {
        P p = launch(owner, Kind.ARTY_SHELL, from, from.add(vel), SHELL_DIRECT, SHELL_POWER, 420);
        p.vel = vel;
        p.visual = visual;
        p.tag = tag;
        place(p);
    }

    /** A ballista bolt. */
    public static void launchBolt(LivingEntity owner, Vec3 from, Vec3 vel, Entity visual) {
        P p = launch(owner, Kind.BOLT, from, from.add(vel), BOLT_MACHINE, 0f, 60);
        p.vel = vel;
        p.visual = visual;
        boltsLaunched++;
        place(p);
    }

    /** A trebuchet boulder: the BOULDER with the trebuchet's numbers (direct 45, blast 7, the boulder's splash). */
    public static void launchTrebuchet(LivingEntity owner, Vec3 from, Vec3 vel, Entity visual) {
        P p = launch(owner, Kind.BOULDER, from, from.add(vel), TREBUCHET_DIRECT, TREBUCHET_POWER, 400);
        p.vel = vel;
        p.visual = visual;
        p.splash = BOULDER_SPLASH;
        p.trebuchet = true;
        p.grav = TREBUCHET_GRAVITY;
        place(p);
    }

    /**
     * The launch angle (degrees up, high arc between lo and hi) that lands a projectile of this speed and gravity (applied
     * before each move, as in flight) dy blocks above the launch height at horizontal distance dist; NaN if out of reach.
     */
    public static double arcAngle(double speed, double g, double dist, double dy, double lo, double hi) {
        double dLo = landAt(speed, g, Math.toRadians(lo), dy), dHi = landAt(speed, g, Math.toRadians(hi), dy);
        if (dist > Math.max(dLo, dHi) || dist < Math.min(dLo, dHi)) return Double.NaN;
        boolean falling = dLo > dHi;   // the high arc: farther at the lower angle
        double a = lo, b = hi;
        for (int i = 0; i < 26; i++) {
            double m = (a + b) / 2;
            boolean beyond = landAt(speed, g, Math.toRadians(m), dy) > dist;
            if (beyond == falling) a = m; else b = m;
        }
        return (a + b) / 2;
    }

    /** Horizontal distance where the falling projectile passes height dy (stepped as in flight). */
    static double landAt(double speed, double g, double ang, double dy) {
        double vx = speed * Math.cos(ang), vy = speed * Math.sin(ang), x = 0, y = 0;
        for (int n = 0; n < 1000; n++) {
            vy -= g;
            double ny = y + vy;
            if (vy < 0 && ny <= dy) return x + vx * ((y - dy) / Math.max(1e-6, y - ny));
            y = ny;
            x += vx;
        }
        return x;
    }

    // ---- the jet's missiles and bomb (SPEC-03 "ADDED 12 Oct", SPEC-00 Jet row) ----
    public static final double MISSILE_SPEED = 3.5, MISSILE_TURN = 5.0, MISSILE_CONE = 40.0, BOMB_GRAVITY = 0.08;
    public static final int MISSILE_LIFE = 120, BOMB_LIFE = 600;
    public static final float MISSILE_DIRECT = 30f, MISSILE_POWER = 4f, BOMB_DIRECT = 80f, BOMB_POWER = 8f, BOMB_EXTRA_POWER = 4f;
    public static final double BOMB_EXTRA_RADIUS = 8.0;
    /** Self-test: missile and bomb numbers. */
    public static int missileHits, missileLocksLost, bombsExploded;
    public static double missileMaxTurn;
    public static Entity lastMissileVictim;
    public static Vec3 lastMissileBlast, lastBombBlast;
    public static long lastBombBlastTick;
    public static final List<Vec3> lastBombExtras = new ArrayList<>();

    /**
     * A jet missile: leaves its rail along dir0 (the nose) at 3.5 blocks a tick, then turns at most 5 degrees a tick
     * toward the locked target (lost for good if the target leaves a 40 degree cone around its path) or, with no lock,
     * toward the crosshair point. Direct 30, one blast of 4 (breaks blocks), 120 ticks of life.
     */
    public static void launchMissile(LivingEntity owner, Vec3 from, Vec3 dir0, Entity target, Vec3 point, Entity visual) {
        P p = launch(owner, Kind.MISSILE, from, from.add(dir0), MISSILE_DIRECT, MISSILE_POWER, MISSILE_LIFE);
        p.target = target;
        p.point = target == null ? point : null;
        p.visual = visual;
        place(p);
    }

    /** The jet's bomb: starts with the jet's own velocity and falls (gravity 0.08 a tick², no drag). Direct 80, blast 8, three blasts of 4. */
    public static void dropBomb(LivingEntity owner, Vec3 from, Vec3 vel, Entity visual) {
        P p = launch(owner, Kind.BOMB, from, from.add(vel), BOMB_DIRECT, BOMB_POWER, BOMB_LIFE);
        p.vel = vel;
        p.visual = visual;
        place(p);
    }

    /** Puts the model where the projectile is, nose along its path. */
    private static void place(P p) {
        if (p.visual == null || p.visual.isRemoved()) return;
        Vec3 v = p.vel;
        double h = Math.sqrt(v.x * v.x + v.z * v.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
        float pitchDown = (float) -Math.toDegrees(Math.atan2(v.y, h));
        p.visual.snapTo(p.pos.x, p.pos.y, p.pos.z, yaw, pitchDown);
        p.visual.setDeltaMovement(v);
    }

    /** v turned toward d by at most maxDeg (both any length; returns v's length). */
    static Vec3 turnToward(Vec3 v, Vec3 d, double maxDeg) {
        double len = v.length();
        Vec3 a = v.normalize(), b = d.normalize();
        double ang = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, a.dot(b)))));
        if (ang <= maxDeg || ang < 1e-6) return b.scale(len);
        Vec3 axis = a.cross(b);
        if (axis.lengthSqr() < 1e-12) return v;
        axis = axis.normalize();
        double t = Math.toRadians(maxDeg), c = Math.cos(t), s = Math.sin(t);
        Vec3 r = a.scale(c).add(axis.cross(a).scale(s)).add(axis.scale(axis.dot(a) * (1 - c)));
        return r.normalize().scale(len);
    }

    private static final List<P> LIST = new ArrayList<>();
    /** Phase 11E: the world closed; shells still in the air belonged to it. */
    public static void clearAll() { synchronized (LIST) { LIST.clear(); } }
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
        // phase 11E: the ray only through loaded ground (a 600-block ray loaded far chunks on the server thread); past it, the far point
        Vec3 near = eye.add(p.getLookAngle().scale(Shooting.loadedRange(p.level(), eye, p.getLookAngle(), range)));
        BlockHitResult h = p.level().clip(new ClipContext(eye, near, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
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
        launchDoom(owner, kind, from, to, null);
    }

    /** Doom's arcane missile or Gigabomb with the glowing ball the players see (Ethan, 16 Oct 2026: as in Fortnite); the
     *  Gigabomb's ball is the one he conjured over his head (visual), else a new one. */
    public static void launchDoom(ServerPlayer owner, Kind kind, Vec3 from, Vec3 to, Entity visual) {
        P p = launch(owner, kind, from, to, kind == Kind.DOOM_BALL ? 30f : 120f, 0f, -1);
        if (kind == Kind.DOOM_BALL || kind == Kind.DOOM_GIANT) {
            // made already turned along its path (made facing south, the players' games swung its trail round sideways
            // for its first ticks)
            double h = Math.sqrt(p.vel.x * p.vel.x + p.vel.z * p.vel.z);
            float yaw = (float) Math.toDegrees(Math.atan2(-p.vel.x, p.vel.z)), pitchDown = (float) -Math.toDegrees(Math.atan2(p.vel.y, h));
            p.visual = visual != null ? visual : ethan.warmachines.entity.Ordnance.spawnFx(p.level, kind == Kind.DOOM_BALL
                    ? ethan.warmachines.entity.Ordnance.DOOM_ORB : ethan.warmachines.entity.Ordnance.DOOM_GIGA, from, kind == Kind.DOOM_BALL ? ORB_SIZE : GIGA_SIZE, 0, yaw, pitchDown);
            place(p);
        }
    }

    /** The arcane missile's and the Gigabomb's balls (blocks across the green ball; the halo is twice that). */
    public static final float ORB_SIZE = 1.1f, GIGA_SIZE = 5.0f;

    /** A blast of arcane energy (size = its radius) and, on the ground, its shockwave ring. */
    public static void doomBlast(ServerLevel l, Vec3 at, float size, float ring) {
        ethan.warmachines.entity.Ordnance.spawnFx(l, ethan.warmachines.entity.Ordnance.DOOM_BURST, at, size, size > 8 ? 18 : 11, 0f, 0f);
        if (ring > 0) {
            BlockPos b = BlockPos.containing(at);
            int top = l.hasChunkAt(b) ? l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ()) : b.getY();
            if (at.y - top < 6) ethan.warmachines.entity.Ordnance.spawnFx(l, ethan.warmachines.entity.Ordnance.DOOM_RING, new Vec3(at.x, top + 0.05, at.z), ring, ring > 15 ? 24 : 13, 0f, 0f);
        }
    }

    /** A tank rocket from any shooter (player or AI): direct hit damage, one soft blast, range in blocks. */
    public static void launchRocket(LivingEntity owner, Vec3 from, Vec3 to, float direct, float power, double range) {
        launch(owner, Kind.ROCKET, from, to, direct, power, (int) Math.ceil(range / ROCKET_SPEED));
    }

    private static P launch(LivingEntity owner, Kind kind, Vec3 from, Vec3 to, float direct, float power, int life) {
        P p = new P();
        p.level = (ServerLevel) owner.level();
        p.direct = direct;
        p.power = power;
        p.owner = owner;
        p.kind = kind;
        p.pos = from;
        Vec3 dir = to.subtract(from);
        dir = dir.lengthSqr() < 1e-4 ? owner.getLookAngle() : dir.normalize();
        double speed = switch (kind) { case ROCKET -> ROCKET_SPEED; case DOOM_BALL -> 2.0; case DOOM_GIANT -> 2.2; case MISSILE -> MISSILE_SPEED; case BOMB -> 1.0; case CANNONBALL -> CANNONBALL_SPEED; case BOULDER -> 2.2; case ARTY_SHELL -> SHELL_SPEED; case BOLT -> BOLT_SPEED; };
        p.vel = dir.scale(speed);
        p.life = life > 0 ? life : switch (kind) { case ROCKET -> 75; case DOOM_BALL -> 220; case DOOM_GIANT -> 280; case MISSILE -> MISSILE_LIFE; case BOMB -> BOMB_LIFE; case CANNONBALL -> 160; case BOULDER -> 300; case ARTY_SHELL -> 420; case BOLT -> 60; };
        synchronized (LIST) { LIST.add(p); }
        launched++;
        return p;
    }

    public static void tick() {
        synchronized (LIST) {
            Iterator<P> it = LIST.iterator();
            while (it.hasNext()) {
                P p = it.next();
                if (!step(p)) {
                    if (p.visual != null) p.visual.discard();
                    it.remove();
                } else place(p);
            }
        }
    }

    /** Self-test: shells, boulders and bombs whose landing was foreseen (2 s ahead) and the men warned. */
    public static int warnings;

    /**
     * Phase 11D: where will it land? Its path flown ahead (its gravity, no drag) for up to 44 ticks against the ground's
     * height (every second tick); landing within that, everyone of the other side near there is told to run
     * ({@link Tactics#incoming}). Every 4 ticks a shell, at most 22 height reads.
     */
    private static void warn(P p) {
        long t0 = System.nanoTime();
        Vec3 pos = p.pos, v = p.vel;
        double g = p.kind == Kind.BOMB ? BOMB_GRAVITY : p.grav >= 0 ? p.grav : gravity(p.kind);
        for (int t = 1; t <= 44; t++) {
            v = v.add(0, -g, 0);
            pos = pos.add(v);
            if ((t & 1) == 1 && t < 44) continue;
            BlockPos b = BlockPos.containing(pos);
            if (!p.level.hasChunkAt(b)) return;
            int top = p.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ());
            if (pos.y <= top + 0.5) {
                p.warned = true;
                warnings++;
                double r = p.kind == Kind.BOMB ? 8 : p.kind == Kind.BOULDER ? 6 : 5;
                Tactics.incoming(p.level, new Vec3(pos.x, top, pos.z), r, Side.of(p.owner), p.kind == Kind.BOMB ? "bomb" : p.kind == Kind.BOULDER ? "boulder" : "shell");
                break;
            }
        }
        PerfStats.SERVER.add("shell-warning", t0);
    }

    /** One tick of flight; false when the projectile is finished. */
    private static boolean step(P p) {
        if (!p.owner.isAlive() || p.owner.level() != p.level) { ownerGone++; return false; }
        if (--p.life < 0) { expired++; return false; }
        p.age++;
        if (p.kind == Kind.MISSILE) guide(p);
        if (p.kind == Kind.CANNONBALL || p.kind == Kind.BOULDER || p.kind == Kind.ARTY_SHELL || p.kind == Kind.BOLT) p.vel = p.vel.add(0, -(p.grav >= 0 ? p.grav : gravity(p.kind)), 0);
        if (p.kind == Kind.ARTY_SHELL && p.age % 4 == 0 && p.vel.y < 0)   // the whistle on the way down
            near(p.level, ParticleTypes.SMOKE, p.pos.x, p.pos.y, p.pos.z, 1, 0.02, 0.02, 0.02, 0.0);
        if (p.kind == Kind.BOMB) {
            p.vel = p.vel.add(0, -BOMB_GRAVITY, 0);
            if (p.age % 3 == 0)   // the whistle falls in pitch as it drops
                p.level.playSound(null, p.pos.x, p.pos.y, p.pos.z, SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1.6f,
                        (float) Math.max(0.5, 2.0 - p.age * 0.035));
        }
        if (!p.warned && (p.kind == Kind.BOMB || p.kind == Kind.BOULDER || p.kind == Kind.ARTY_SHELL) && p.age % 4 == 1 && War.active()) warn(p);
        double radius = p.kind == Kind.DOOM_GIANT ? 2.2 : p.kind == Kind.DOOM_BALL ? 0.7 : p.kind == Kind.BOULDER ? 0.6 : 0.5;
        int sub = (int) Math.ceil(p.vel.length() / 1.2);
        Vec3 stepV = p.vel.scale(1.0 / sub);
        for (int i = 0; i < sub; i++) {
            Vec3 next = p.pos.add(stepV);
            if (!p.level.hasChunkAt(BlockPos.containing(next))) { unloaded++; return false; }
            BlockHitResult bh = p.level.clip(new ClipContext(p.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p.owner));
            Entity ignore = p.owner.getRootVehicle();
            EntityHitResult eh = ProjectileUtil.getEntityHitResult(p.level, p.owner, p.pos, next,
                    new AABB(p.pos, next).inflate(radius + 0.6),
                    e -> !e.isSpectator() && e.isPickable() && e != p.owner && e != ignore && !e.isPassengerOfSameVehicle(p.owner)
                            && !Side.friendly(p.owner, e),   // every shot flies through its own side (friendly fire is off, Ethan 15 Oct 2026)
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
                LANDING = true;
                try { detonate(p, hit, victim); } finally { LANDING = false; }
                return false;
            }
            p.pos = next;
        }
        return true;
    }

    /** Missile guidance: at most 5 degrees a tick toward the target (or the crosshair point); the lock is lost outside a 40 degree cone. */
    private static void guide(P p) {
        Vec3 want = null;
        if (p.target != null) {
            if (!p.target.isAlive() || p.target.isRemoved() || p.target.level() != p.level) p.target = null;
            else {
                Vec3 to = p.target.getBoundingBox().getCenter().subtract(p.pos);
                double ang = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, to.normalize().dot(p.vel.normalize())))));
                if (ang > MISSILE_CONE) { p.target = null; missileLocksLost++; }
                else want = to;
            }
        } else if (p.point != null) {
            Vec3 to = p.point.subtract(p.pos);
            if (to.lengthSqr() < 4 || to.dot(p.vel) <= 0) p.point = null;   // passed it: straight on
            else want = to;
        }
        if (want == null) return;
        Vec3 nv = turnToward(p.vel, want, MISSILE_TURN);
        double turned = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, nv.normalize().dot(p.vel.normalize())))));
        missileMaxTurn = Math.max(missileMaxTurn, turned);
        p.vel = nv;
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
            // the glowing orb itself is drawn (DoomFx); a few sparks only, and none in the first ticks right in front of
            // his own face (16 Oct 2026: big green dust from the Gigabomb filled his view as he threw it)
            case DOOM_BALL -> {
                if (p.age > 2 && p.age % 2 == 0) l.sendParticles(GREEN, true, true, at.x, at.y, at.z, 2, 0.3, 0.3, 0.3, 0.0);
                if (p.age % 3 == 0) l.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, at.x, at.y, at.z, 2, 0.4, 0.4, 0.4, 0.05);
            }
            case DOOM_GIANT -> {
                if (p.age > 4) l.sendParticles(GREEN, true, true, at.x, at.y, at.z, 3, 1.6, 1.6, 1.6, 0.0);
                l.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, at.x, at.y, at.z, 6, 2.5, 2.5, 2.5, 0.15);
            }
            case MISSILE -> {   // orange motor flame at the tail, a long white-grey smoke trail behind
                Vec3 back = p.vel.normalize().scale(-0.9);
                Vec3 t = at.add(back);
                l.sendParticles(ParticleTypes.FLAME, true, true, t.x, t.y, t.z, 3, 0.04, 0.04, 0.04, 0.01);
                l.sendParticles(ParticleTypes.SMALL_FLAME, true, true, t.x, t.y, t.z, 2, 0.03, 0.03, 0.03, 0.0);
                l.sendParticles(ParticleTypes.CLOUD, true, true, t.x, t.y, t.z, 2, 0.08, 0.08, 0.08, 0.004);
                l.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, t.x, t.y, t.z, 1, 0.1, 0.1, 0.1, 0.0);
            }
            case BOMB -> {
                if (p.age % 2 == 0) l.sendParticles(ParticleTypes.SMOKE, true, true, at.x, at.y + 0.4, at.z, 1, 0.02, 0.02, 0.02, 0.0);
            }
            case CANNONBALL -> {   // a thin grey wisp behind the ball
                if (p.age % 2 == 0) near(l, ParticleTypes.SMOKE, at.x, at.y, at.z, 1, 0.03, 0.03, 0.03, 0.0);
            }
            case BOULDER -> {      // the burning stone: flames and dark smoke
                near(l, ParticleTypes.FLAME, at.x, at.y, at.z, 2, 0.2, 0.2, 0.2, 0.01);
                if (p.age % 2 == 0) near(l, ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 1, 0.15, 0.15, 0.15, 0.0);
            }
            case ARTY_SHELL -> {   // a faint grey trail
                if (p.age % 2 == 0) near(l, ParticleTypes.SMOKE, at.x, at.y, at.z, 1, 0.04, 0.04, 0.04, 0.0);
            }
            case BOLT -> {         // the bolt's white streak
                Vec3 back = p.vel.normalize().scale(-1.2);
                near(l, ParticleTypes.CLOUD, at.x + back.x, at.y + back.y, at.z + back.z, 1, 0.02, 0.02, 0.02, 0.0);
                near(l, ParticleTypes.CRIT, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.0);
            }
        }
    }

    /** True while a shot that was flying lands (its hits count as "already in the air" if the fight just stopped). */
    public static boolean LANDING;

    private static void detonate(P p, Vec3 at, Entity victim) {
        exploded++;
        lastBlastAt = at;
        farthestTravel = Math.max(farthestTravel, p.owner.position().distanceTo(at));
        ServerLevel l = p.level;
        float direct = p.direct;
        if (p.kind == Kind.BOLT && victim != null && (victim instanceof LivingEntity || victim.isAttackable())) {
            if (victim instanceof LivingEntity le) le.damageCooldownTime = 0;
            float d = victim instanceof ethan.warmachines.entity.Helicopter ? BOLT_HELI : victim instanceof ethan.warmachines.entity.FighterJet ? BOLT_JET
                    : victim instanceof ethan.warmachines.entity.Machine ? BOLT_MACHINE : BOLT_OTHER;
            BOLT_HIT = true;
            try { if (victim.hurtServer(l, l.damageSources().mobAttack(p.owner), d)) { boltHits++; lastBoltVictim = victim; } }
            finally { BOLT_HIT = false; }
        } else if (victim != null && (victim instanceof LivingEntity || victim.isAttackable())) {
            if (victim instanceof LivingEntity le) le.damageCooldownTime = 0;
            if (p.kind == Kind.ARTY_SHELL || p.kind == Kind.ROCKET || p.kind == Kind.MISSILE || p.kind == Kind.BOMB || p.kind == Kind.CANNONBALL || p.kind == Kind.BOULDER) {
                // a rocket is a warhead, not a bullet: its direct hit counts as an explosion (tanks take x0.5)
                victim.hurtServer(l, l.damageSources().explosion(p.owner, p.owner), direct);
            } else {
                Shooting.SHOOTING = true;
                try { victim.hurtServer(l, p.owner instanceof net.minecraft.world.entity.player.Player pl ? l.damageSources().playerAttack(pl) : l.damageSources().mobAttack(p.owner), direct); }
                finally { Shooting.SHOOTING = false; }
            }
        }
        var rnd = p.owner.getRandom();
        if (p.kind == Kind.MISSILE && victim != null) { missileHits++; lastMissileVictim = victim; }
        switch (p.kind) {
            case MISSILE -> {
                lastMissileBlast = at;
                Shooting.blast(l, p.owner, at, p.power, false);
                l.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, at.x, at.y, at.z, 20, 0.8, 0.8, 0.8, 0.03);
            }
            case BOMB -> {
                bombsExploded++;
                lastBombBlast = at;
                lastBombBlastTick = l.getGameTime();
                Shooting.blast(l, p.owner, at, p.power, false);
                lastBombExtras.clear();
                for (int i = 0; i < 3; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, r = 3.0 + rnd.nextDouble() * (BOMB_EXTRA_RADIUS - 3.0);
                    Vec3 o = at.add(Math.cos(a) * r, rnd.nextDouble() * 2 - 1.5, Math.sin(a) * r);
                    lastBombExtras.add(o);
                    Shooting.blast(l, p.owner, o, BOMB_EXTRA_POWER, false);
                }
                // the big smoke column
                l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, at.x, at.y + 1, at.z, 2, 1.5, 0.5, 1.5, 0.0);
                l.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, at.x, at.y + 1, at.z, 60, 2.0, 1.0, 2.0, 0.06);
                l.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, at.x, at.y + 2, at.z, 80, 3.0, 4.0, 3.0, 0.08);
                l.sendParticles(ParticleTypes.FLAME, true, true, at.x, at.y + 1, at.z, 60, 2.5, 1.5, 2.5, 0.1);
                l.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 8f, 0.5f);
            }
            case ROCKET -> Shooting.blast(l, p.owner, at, p.power, true);   // one blast (the old 6 extra blasts are gone)
            case CANNONBALL -> {
                cannonballsLanded++;
                lastCannonballAt = at;
                lastBallVictim = victim;
                Shooting.blast(l, p.owner, at, p.power, false);
                near(l, ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.5, at.z, 14, 0.7, 0.6, 0.7, 0.02);
            }
            case ARTY_SHELL -> {
                shellsLanded++;
                lastShellAt = at;
                synchronized (SHELL_LANDINGS) { SHELL_LANDINGS.add(at); if (SHELL_LANDINGS.size() > 64) SHELL_LANDINGS.remove(0); }
                if (p.tag != null) Artillery.landed(p.tag, at);
                Shooting.blast(l, p.owner, at, p.power, false);
                near(l, ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.5, at.z, 1, 0.3, 0.3, 0.3, 0.0);
                near(l, ParticleTypes.LARGE_SMOKE, at.x, at.y + 1, at.z, 30, 1.6, 1.2, 1.6, 0.04);
                near(l, ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 1, at.z, 8, 1.2, 0.8, 1.2, 0.02);
            }
            case BOLT -> {   // splinters and a thud, no blast
                var wood = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState());
                near(l, wood, at.x, at.y, at.z, 10, 0.2, 0.2, 0.2, 0.1);
            }
            case BOULDER -> {
                if (p.trebuchet) trebuchetLanded++;
                bouldersLanded++;
                lastBoulderAt = at;
                lastBoulderTick = l.getGameTime();
                lastBallVictim = victim;
                Shooting.blast(l, p.owner, at, p.power, false);
                // everyone not on the thrower's side within 4 blocks (the one it struck already took its direct hit)
                if (p.splash > 0f) {
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(SPLASH_RADIUS),
                            e -> e.isAlive() && e != victim && e != p.owner && !Side.friendly(p.owner, e) && e.position().distanceTo(at) <= SPLASH_RADIUS)) {
                        e.damageCooldownTime = 0;
                        if (e.hurtServer(l, l.damageSources().explosion(p.owner, p.owner), p.splash)) splashHits++;
                    }
                }
                // smashed stone flying off, a dust cloud
                var stone = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState());
                near(l, stone, at.x, at.y + 0.5, at.z, 60, 1.2, 0.8, 1.2, 0.25);
                near(l, ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 1, at.z, 10, 1.5, 0.5, 1.5, 0.02);
                near(l, ParticleTypes.LARGE_SMOKE, at.x, at.y + 1, at.z, 20, 1.5, 1.0, 1.5, 0.03);
            }
            case DOOM_BALL -> {
                Shooting.blast(l, p.owner, at, 7f, true);
                doomBlast(l, at, 4.5f, 7f);
                l.sendParticles(GREEN_BIG, true, true, at.x, at.y, at.z, 20, 2.0, 2.0, 2.0, 0.0);
                l.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, at.x, at.y, at.z, 20, 2.0, 2.0, 2.0, 0.3);
            }
            case DOOM_GIANT -> {
                Shooting.blast(l, p.owner, at, 24f, true);
                for (int i = 0; i < 9; i++) {
                    Vec3 o = new Vec3((rnd.nextDouble() - 0.5) * 34, rnd.nextDouble() * 8 - 3, (rnd.nextDouble() - 0.5) * 34);
                    Shooting.blast(l, p.owner, at.add(o), 8f, true);
                    if (i % 3 == 0) doomBlast(l, at.add(o), 4f, 0f);
                }
                doomBlast(l, at, 16f, 30f);
                l.sendParticles(GREEN_BIG, true, true, at.x, at.y, at.z, 60, 9.0, 6.0, 9.0, 0.0);
                l.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, at.x, at.y, at.z, 60, 8.0, 5.0, 8.0, 0.4);
                if (p.owner instanceof ServerPlayer sp) Shockwaves.start(sp, l, at, 30);
            }
        }
        if (p.kind == Kind.BOLT) l.playSound(null, at.x, at.y, at.z, SoundEvents.ARROW_HIT, SoundSource.HOSTILE, 2f, 0.5f);
        else l.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 4f, p.kind == Kind.ROCKET ? 0.8f : 0.55f);
    }

    /** Particles only for players within 128 blocks of the point (SPEC-12: nothing sent further). */
    private static <T extends net.minecraft.core.particles.ParticleOptions> void near(ServerLevel l, T pt, double x, double y, double z,
                                                                                      int n, double dx, double dy, double dz, double sp) {
        for (ServerPlayer pl : l.players())
            if (pl.distanceToSqr(x, y, z) < 128.0 * 128.0) l.sendParticles(pl, pt, true, false, x, y, z, n, dx, dy, dz, sp);
    }
}
