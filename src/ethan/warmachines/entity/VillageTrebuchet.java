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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * War spec 08: the city's trebuchet ({@code warmachines:village_trebuchet}): a tall counterweight engine, HP 200, range
 * 80 to 260, reload 220 ticks. It throws a BOULDER (speed 3.2, blast 7, direct 45) on a high arc solved for the distance.
 * Targets: howitzers, tanks and the big tank first, then the nearest military unit. One search every 20 ticks
 * (staggered), at most 3 sky checks. The arm's cycle (cocked, the throw, wound back) is synced like the catapult's.
 */
public class VillageTrebuchet extends SiegeEngine {
    public static final int READY = 0, THROWN = 1, WINDING = 2;
    private static final EntityDataAccessor<Byte> DATA_ARM = SynchedEntityData.defineId(VillageTrebuchet.class, EntityDataSerializers.BYTE);
    public static final double MIN_RANGE = 80, RANGE = 260, AIM_ERROR = 0.008;
    public static final int RELOAD = 220, WIND = 80, SNAP = 10, RELEASE = 6, SEARCH = 20;
    public static final float TURN = 1.5f, LO = 45f, HI = 80f;
    /** The arm's axle above the feet, and where the boulder leaves the sling (ahead of and above the axle). */
    public static final double AXLE_Y = 4.6, RELEASE_FWD = 1.6, RELEASE_UP = 9.4;

    private long throwAt = -1;
    private Vec3 throwAim;
    /** Self-test: the last throw's aim point, its angle, and throws so far. */
    public Vec3 lastAim;
    public double lastAngle;
    public int throwsMade;

    public VillageTrebuchet(EntityType<? extends VillageTrebuchet> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() { return attributes(200.0); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_ARM, (byte) READY);
    }

    public int arm() { return entityData.get(DATA_ARM); }
    private void setArm(int s) { entityData.set(DATA_ARM, (byte) s); }

    public static VillageTrebuchet spawn(ServerLevel level, BlockPos pos, float yaw) { return spawn(level, Vec3.atBottomCenterOf(pos), yaw, Side.Team.CITY); }

    public static VillageTrebuchet spawn(ServerLevel level, Vec3 pos, float yaw, Side.Team team) {
        VillageTrebuchet c = ethan.warmachines.ModEntities.VILLAGE_TREBUCHET.create(level, EntitySpawnReason.COMMAND);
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
        PerfStats.SERVER.add("trebuchet", t0);
    }

    private long armAt;

    private void think(ServerLevel level) {
        long now = level.getGameTime();
        if (arm() == THROWN && now >= readyAt - WIND) { setArm(WINDING); armAt = now; }
        else if (arm() == WINDING) {
            if ((now - armAt) % 8 == 0) level.playSound(null, getX(), getY(), getZ(), SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.HOSTILE, 0.7f, 0.55f);
            if (now - armAt >= WIND) { setArm(READY); level.playSound(null, getX(), getY(), getZ(), SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.HOSTILE, 1.0f, 0.45f); }
        }
        if (throwAt >= 0) { if (now >= throwAt) release(level, now); return; }
        if (!War.fighting()) { target = null; return; }
        if (target != null && (!target.isAlive() || target.isRemoved() || !Side.enemies(this, target) || distanceToSqr(target) > RANGE * RANGE)) target = null;
        if ((now + getId()) % SEARCH == 0) target = search(level);
        if (target == null) return;
        Vec3 aim = target.position();
        boolean onIt = turnToward(aim, TURN);
        setAimPitch(60f);
        if (onIt && arm() == READY && now >= readyAt) {
            setArm(THROWN);
            armAt = now;
            throwAt = now + RELEASE;
            throwAim = aim;
            readyAt = now + RELOAD;
            level.playSound(null, getX(), getY() + 3, getZ(), SoundEvents.WOOD_BREAK, SoundSource.HOSTILE, 2.0f, 0.45f);
        }
    }

    /** Howitzers, tanks and the big tank first, then the nearest; within 80..260; at most 3 sky checks. */
    private Entity search(ServerLevel level) {
        List<Entity> found = level.getEntities(this, getBoundingBox().inflate(RANGE, 120, RANGE), e -> e instanceof LivingEntity && e.isAlive()
                && !e.isSpectator() && Side.enemies(this, e) && e.getVehicle() == null && fair(e)
                && !(e instanceof FighterJet) && !(e instanceof Helicopter && !e.onGround()));
        found.removeIf(e -> { double d = Math.hypot(e.getX() - getX(), e.getZ() - getZ()); return d < MIN_RANGE || d > RANGE; });
        found.sort(java.util.Comparator.comparingDouble(e -> (e instanceof Howitzer || e instanceof Tank ? 0 : 1e8) + distanceToSqr(e)));
        int rays = 0;
        for (Entity e : found) {
            if (rays++ >= 3) break;
            if (sees(e)) return e;
        }
        return null;
    }

    /** An arcing throw only needs the sky over the first part of the path. */
    @Override
    protected boolean sees(Entity e) {
        Vec3 from = releasePoint();
        if (ethan.warmachines.Smoke.blocks(level(), from, e.getBoundingBox().getCenter())) return false;   // war spec 09: no seeing through smoke
        Vec3 mid = from.add(e.position()).scale(0.5).add(0, from.distanceTo(e.position()) * 0.4, 0);
        return level().clip(new ClipContext(from, mid, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void release(ServerLevel level, long now) {
        throwAt = -1;
        Vec3 from = releasePoint();
        var r = getRandom();
        double dist = Math.hypot(throwAim.x - from.x, throwAim.z - from.z);
        Vec3 aim = throwAim.add(r.nextGaussian() * dist * AIM_ERROR, 0, r.nextGaussian() * dist * AIM_ERROR);
        dist = Math.hypot(aim.x - from.x, aim.z - from.z);
        double ang = Projectiles.arcAngle(Projectiles.TREBUCHET_SPEED, Projectiles.TREBUCHET_GRAVITY, dist, aim.y - from.y, LO, HI);
        if (Double.isNaN(ang)) ang = LO;
        lastAim = aim;
        lastAngle = ang;
        throwsMade++;
        double a = Math.toRadians(ang), hx = (aim.x - from.x) / Math.max(1e-6, dist), hz = (aim.z - from.z) / Math.max(1e-6, dist);
        Vec3 vel = new Vec3(hx * Math.cos(a), Math.sin(a), hz * Math.cos(a)).scale(Projectiles.TREBUCHET_SPEED);
        countShot(now);
        Ordnance stone = Ordnance.spawn(level, Ordnance.BOULDER, from);
        Projectiles.launchTrebuchet(this, from, vel, stone);
        var planks = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState());
        VillageCannon.near(level, planks, position().add(0, AXLE_Y, 0), 20, 0.6, 0.15);
        VillageCannon.near(level, ParticleTypes.POOF, position().add(0, 0.6, 0), 14, 1.2, 0.04);
        level.playSound(null, getX(), getY() + 4, getZ(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 2.2f, 0.4f);
    }

    // ------------------------------------------------------------------ client: the arm
    private int seenArm = -1, armStartClient = -1000;

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            int a = arm();
            if (a != seenArm) { armStartClient = seenArm < 0 ? tickCount - 1000 : tickCount; seenArm = a; }
        }
    }

    /** Client: the arm from cocked (0: the long arm low at the back, the weight up) to thrown (1: the long arm high in front). */
    public float armT(float partial) {
        float age = tickCount - armStartClient + partial;
        return switch (arm()) {
            case READY -> 0f;
            case THROWN -> Math.min(1f, age / SNAP);
            default -> 1f - Mth.clamp(age / WIND, 0f, 1f);
        };
    }
}
