package ethan.warmachines.entity;

import ethan.warmachines.PerfStats;
import ethan.warmachines.Projectiles;
import ethan.warmachines.Side;
import ethan.warmachines.War;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The city's catapult (war spec 06): a wooden frame on four wheels, a throwing arm on a twisted rope skein with a bucket
 * at its end, a stop bar it slams into. HP 150, bullets do nothing, blasts x1.
 * <p>In war: a unit of the other side between 25 and 130 blocks (ground units only). It turns to it and, when the arm is
 * cocked and a boulder is in the bucket, throws: the arm snaps forward (4 ticks), the boulder leaves the bucket at the top
 * on a 45 degree arc worked out for the distance (exact for the game's gravity of 0.05 a tick, plus an aiming error of
 * about 2% of the range), stone bursts off the frame. The BOULDER: a burning stone, direct 40, blast 6 (vanilla block
 * resistance), 15 to everyone of the other side within 4 blocks. Reload 140 ticks: the arm rests on the stop bar for
 * 100 ticks, then the winch cocks it back over 40 ticks (clicks), and a new boulder sits in the bucket.
 */
public class VillageCatapult extends SiegeEngine {
    /** Arm state (synced): READY cocked with a boulder; THROWN resting against the bar; WINDING being cocked. */
    public static final int READY = 0, THROWN = 1, WINDING = 2;
    private static final EntityDataAccessor<Byte> DATA_ARM = SynchedEntityData.defineId(VillageCatapult.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_ARM_SINCE = SynchedEntityData.defineId(VillageCatapult.class, EntityDataSerializers.INT);
    public static final double MIN_RANGE = 25, RANGE = 130, NOMINAL_SPEED = 2.2, AIM_ERROR = 0.02;
    public static final int RELOAD = 140, WIND = 40, SNAP = 4, RELEASE = 2;
    public static final float TURN = 3f;
    /** Where the boulder leaves the bucket: forward and up from the catapult's feet (the arm's top). */
    public static final double RELEASE_FWD = -0.45, RELEASE_UP = 3.75;

    private long throwAt = -1;
    private Vec3 throwAim;
    /** Self-test: the last throw's aim point and launch speed. */
    public Vec3 lastAim;
    public double lastSpeed;

    public VillageCatapult(EntityType<? extends VillageCatapult> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() { return attributes(150.0); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_ARM, (byte) READY);
        b.define(DATA_ARM_SINCE, 0);
    }

    public int arm() { return entityData.get(DATA_ARM); }
    /** Ticks into the arm's state, by the entity's own age (the client's copy runs on the same clock). */
    public int armSince() { return entityData.get(DATA_ARM_SINCE); }
    private void setArm(int state) { entityData.set(DATA_ARM, (byte) state); entityData.set(DATA_ARM_SINCE, tickCount); }

    /** A city catapult at pos facing yaw (the city builder's call). */
    public static VillageCatapult spawn(ServerLevel level, BlockPos pos, float yaw) { return spawn(level, Vec3.atBottomCenterOf(pos), yaw, Side.Team.CITY); }

    public static VillageCatapult spawn(ServerLevel level, Vec3 pos, float yaw, Side.Team team) {
        VillageCatapult c = ethan.warmachines.ModEntities.VILLAGE_CATAPULT.create(level, EntitySpawnReason.COMMAND);
        if (c == null) return null;
        c.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        c.setYBodyRot(yaw); c.setYHeadRot(yaw);
        c.setTeam(team);
        level.addFreshEntity(c);
        return c;
    }

    public Vec3 releasePoint() {
        double y = Math.toRadians(getYRot());
        return position().add(-Math.sin(y) * RELEASE_FWD, RELEASE_UP, Math.cos(y) * RELEASE_FWD);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        long t0 = System.nanoTime();
        think(level);
        PerfStats.SERVER.add("catapult", t0);
    }

    private void think(ServerLevel level) {
        long now = level.getGameTime();
        // the arm's cycle runs in peace too (a thrown arm is wound back)
        int age = tickCount - armSince();
        if (arm() == THROWN && now >= readyAt - WIND) {
            setArm(WINDING);
        } else if (arm() == WINDING) {
            if (age % 5 == 0) level.playSound(null, getX(), getY(), getZ(), SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.HOSTILE, 0.6f, 0.7f + age * 0.01f);
            if (age >= WIND) {
                setArm(READY);
                level.playSound(null, getX(), getY(), getZ(), SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.HOSTILE, 0.9f, 0.6f);
            }
        }
        if (throwAt >= 0) {   // the arm is snapping forward: the boulder leaves at the top
            if (now >= throwAt) release(level, now);
            return;
        }
        if (!War.fighting()) { target = null; return; }
        if (target != null && (!target.isAlive() || target.isRemoved() || !Side.enemies(this, target) || distanceToSqr(target) > RANGE * RANGE)) target = null;
        if ((now + getId()) % 5 == 0) target = findTarget(level, MIN_RANGE, RANGE, false);
        if (target == null) return;
        Vec3 aim = target.position();
        boolean onIt = turnToward(aim, TURN);
        setAimPitch(45f);
        if (onIt && arm() == READY) {
            setArm(THROWN);
            throwAt = now + RELEASE;
            throwAim = aim;
            readyAt = now + RELOAD;
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.WOOD_BREAK, SoundSource.HOSTILE, 1.5f, 0.6f);
        }
    }

    /** An arcing throw needs only the sky over the path: free if the line from the arm's top to high over the target is clear. */
    @Override
    protected boolean sees(Entity e) {
        Vec3 from = releasePoint();
        if (ethan.warmachines.Smoke.blocks(level(), from, e.getBoundingBox().getCenter())) return false;   // war spec 09: no seeing through smoke
        Vec3 mid = from.add(e.position()).scale(0.5).add(0, from.distanceTo(e.position()) * 0.25, 0);
        return level().clip(new ClipContext(from, mid, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /**
     * The launch velocity for a 45 degree throw from p0 landing at p1, with gravity g a tick applied before each move:
     * after n ticks the stone is n*v sideways and n*v - g*n*(n+1)/2 up, so n*(n+1) = 2*(dx - dy)/g and v = dx/n per axis.
     */
    public static Vec3 throwVelocity(Vec3 p0, Vec3 p1, double g) {
        double dx = Math.hypot(p1.x - p0.x, p1.z - p0.z), dy = p1.y - p0.y;
        double k = Math.max(1e-3, 2 * (dx - dy) / g);
        double n = (-1 + Math.sqrt(1 + 4 * k)) / 2;
        double v = dx / Math.max(1, n);
        double hx = (p1.x - p0.x) / Math.max(1e-6, dx), hz = (p1.z - p0.z) / Math.max(1e-6, dx);
        return new Vec3(hx * v, v, hz * v);
    }

    private void release(ServerLevel level, long now) {
        throwAt = -1;
        Vec3 from = releasePoint();
        var r = getRandom();
        double dist = from.distanceTo(throwAim);
        Vec3 aim = throwAim.add(r.nextGaussian() * dist * AIM_ERROR * 0.7, 0, r.nextGaussian() * dist * AIM_ERROR * 0.7);
        Vec3 vel = throwVelocity(from, aim, Projectiles.BOULDER_GRAVITY);
        lastAim = aim;
        lastSpeed = vel.length();
        countShot(now);
        Ordnance stone = Ordnance.spawn(level, Ordnance.BOULDER, from);
        Projectiles.launchBall(this, Projectiles.Kind.BOULDER, from, vel, stone);
        // the arm slams the stop bar: splinters and grit off the frame, the thump
        var planks = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState());
        VillageCannon.near(level, planks, from.add(0, -0.6, 0), 24, 0.4, 0.15);
        VillageCannon.near(level, ParticleTypes.POOF, from.add(0, -1.2, 0), 8, 0.5, 0.03);
        level.playSound(null, getX(), getY() + 2, getZ(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 1.6f, 0.5f);
    }

    // ------------------------------------------------------------------ client: the arm's angle
    // the client's own clock for the arm (its tickCount is not the server's): when the synced state changes
    private int seenArm = -1, armStartClient = -1000;

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            int a = arm();
            if (a != seenArm) { armStartClient = seenArm < 0 ? tickCount - 1000 : tickCount; seenArm = a; }
        }
    }

    /** Client: the arm's angle from lying back (0 = cocked, pointing back) to resting on the stop bar (1). */
    public float armT(float partial) {
        float age = tickCount - armStartClient + partial;
        return switch (arm()) {
            case READY -> 0f;
            case THROWN -> Math.min(1f, age / SNAP);   // the snap forward
            default -> 1f - Mth.clamp(age / WIND, 0f, 1f);   // cocked back by the winch
        };
    }
}
