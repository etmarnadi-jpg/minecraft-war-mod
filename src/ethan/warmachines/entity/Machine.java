package ethan.warmachines.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;

import java.util.List;

/**
 * Base for the drivable machines: steered with W/A/S/D, entered with right-click, left with Shift or Space.
 * War phase 2: every machine climbs walls up to {@link #maxClimb()} blocks (climb assist, also used by the AI driver
 * through {@link #autopilot}), tilts its nose up while climbing (synced {@code pitch}), and scales the damage it takes
 * by kind: bullets, explosions, iron golem hits, everything else.
 */
/** Every machine (tanks, the big tank, cars, jets) is on the MILITARY side (war spec 05). */
public abstract class Machine extends Mob implements ethan.warmachines.Side.Sided {
    @Override public ethan.warmachines.Side.Team team() { return ethan.warmachines.Side.Team.MILITARY; }

    /** Nose-up tilt in degrees (0..MAX_TILT), written by the server, read by every client's renderer. */
    private static final EntityDataAccessor<Float> DATA_PITCH = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.FLOAT);
    public static final float MAX_TILT = 35f;

    protected Machine(EntityType<? extends Machine> type, Level level) {
        super(type, level);
        this.moveControl = new Autopilot(this);
    }

    protected abstract float topSpeed();        // movement "speed" fed to the walking code (top blocks/tick is about 1.6x this)
    protected abstract float turnPerTick();     // degrees per tick at full steering
    protected abstract int seats();
    protected abstract Item dropItem();
    protected abstract float crushDamageAt(double speed);
    /** Highest wall (in blocks) this machine drives up: car 3, tank 7, big tank 9. */
    public abstract int maxClimb();
    /** Upward speed while climbing a wall, blocks per tick (big tank: 0.25). */
    protected double climbLift() { return 0.32; }

    // damage taken, by kind (SPEC-00 table); the car takes 0.6 from everything
    protected float bulletScale() { return 1f; }
    protected float explosionScale() { return 1f; }
    protected float golemScale() { return 1f; }
    protected float otherScale() { return 1f; }

    /**
     * War spec 08: the city's fair counters. A ballista bolt does its own number (x0.5 on tanks); a city archer's arrow does
     * x0.4 on a helicopter and x0.2 on any other machine. -1 when neither applies.
     */
    protected final float counterScale(DamageSource source) {
        if (ethan.warmachines.Projectiles.BOLT_HIT) return this instanceof Tank ? 0.5f : 1f;
        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow
                && ethan.warmachines.Side.of(source.getEntity()) == ethan.warmachines.Side.Team.CITY)
            return this instanceof Helicopter ? 0.4f : 0.2f;
        return -1f;
    }

    protected float damageTakenScale(DamageSource source) {
        float c = counterScale(source);
        if (c >= 0f) return c;
        if (ethan.warmachines.Shooting.SHOOTING) return bulletScale();
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return explosionScale();
        if (source.getEntity() instanceof net.minecraft.world.entity.animal.golem.IronGolem) return golemScale();
        // war spec 06: a defender's sword does half of what a golem's blow does to this machine
        if (source.getEntity() instanceof VillageDefender) return golemScale() * VillageDefender.VS_MACHINE;
        return otherScale();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PITCH, 0f);
    }

    @Override protected void registerGoals() {}
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPickable() { return isAlive(); }
    @Override protected boolean canAddPassenger(Entity e) { return getPassengers().size() < seats(); }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            if (!isVehicle() && !level().isClientSide()) {
                spawnAtLocation((ServerLevel) level(), new ItemStack(dropItem()));
                discard();
            }
            return InteractionResult.SUCCESS;
        }
        if (!isVehicle() || getPassengers().size() < seats()) {
            if (!level().isClientSide()) player.startRiding(this);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 input) {
        return new Vec3(0, 0, player.zza);
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        float s = topSpeed();
        return player.zza < 0 ? s * 0.5f : s;
    }

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        float steer = -player.xxa * turnPerTick() * (player.zza < 0 ? -1f : 1f);
        float yaw = getYRot() + steer;
        setYRot(yaw);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
        setXRot(0f);
        // the driver's side moves the machine (the player's own game for a player driver): climb walls there
        if (isLocalInstanceAuthoritative()) {
            boolean lifting = climbAssist(player.zza > 0);
            stuckCheck(player, player.zza > 0 && !lifting);
        }
    }

    // ---------------------------------------------------------------- climb assist
    /** True while the climb assist is lifting the machine up a wall (on the side that moves it). */
    public boolean climbing;
    /** Nose-up tilt for drawing, smoothed, degrees; tiltO = last tick's value. */
    public float tilt, tiltO;
    /** Height of the last wall the climb assist measured (0 = none); for tests and the AI. */
    public int lastObstacle;
    /** Why the last climb did not start (0 = it did or no wall, 1 = no room to rise, 2 = no room on top of the wall); for tests. */
    public int climbBlocked;
    /** Climbs started by any machine (self-test counter). */
    public static int climbsStarted;
    private int stuckTicks;
    private Vec3 stuckAt = Vec3.ZERO;
    /** The last 5 positions the server saw (a player-driven machine is moved by the player's game). */
    private final Vec3[] seen = new Vec3[5];
    private int seenAt;

    private Vec3 forward() {
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private boolean solid(BlockPos p) {
        var st = level().getBlockState(p);
        return !st.isAir() && !st.getCollisionShape(level(), p).isEmpty();
    }

    /**
     * Height of the solid column straight ahead: looks up to 1.5 blocks beyond the front edge, across the machine's
     * width, counting solid blocks upward from the level of the machine's bottom. Stops counting at maxClimb()+1.
     */
    public int obstacleAhead() {
        Vec3 f = forward();
        Vec3 right = new Vec3(-f.z, 0, f.x);
        double half = getBbWidth() / 2.0;
        // a box turned at an angle reaches further forward at its corners
        double reach = half * (Math.abs(f.x) + Math.abs(f.z));
        int y0 = Mth.floor(getY() + 0.02);
        int limit = maxClimb() + 1;
        int best = 0;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (double d = 0.25; d <= 1.5001; d += 0.4166) {
            for (double w = -half + 0.2; w <= half - 0.2 + 1e-6; w += Math.max(0.3, (2 * half - 0.4) / 6.0)) {
                double x = getX() + f.x * (reach + d) + right.x * w;
                double z = getZ() + f.z * (reach + d) + right.z * w;
                int h = 0;
                while (h < limit && solid(mp.set(Mth.floor(x), y0 + h, Mth.floor(z)))) h++;
                if (h > best) best = h;
            }
        }
        return best;
    }

    /**
     * The climb assist. Call it every tick, before the machine moves, on the side that moves it (the driver's game for
     * a player, the server for the AI). When driven forward against a wall no higher than maxClimb() with room above
     * it, lifts the machine (climbLift() blocks per tick) while keeping the forward push, until its bottom is above the
     * top of the wall; then it rolls on. Returns true while lifting.
     */
    public boolean climbAssist(boolean drivingForward) {
        if (!drivingForward || (!horizontalCollision && !climbing)) { climbing = false; return false; }
        int h = obstacleAhead();
        lastObstacle = h;
        if (h == 0 || h > maxClimb()) { climbing = false; return false; }
        double top = Mth.floor(getY() + 0.02) + h;
        double rise = top - getY() + 0.05;
        if (rise <= 0) { climbing = false; return false; }
        Vec3 f = forward();
        AABB box = getBoundingBox();
        // room to rise: straight up, or a little further back when a lip of the wall hangs over the front (a crater wall
        // dug in under its edge; the lift below then backs out under the lip first); and room on top of the wall to drive
        // onto (a ledge of a quarter block is enough: the next step of a stepped crater wall is climbed after it)
        boolean up = false, onTop = false;
        for (double b = 0; b <= 1.21 && !up; b += 0.3) up = level().noCollision(this, box.move(-f.x * b, rise, -f.z * b));
        for (double d : new double[]{0.8, 0.5, 0.25}) if (!onTop) onTop = level().noCollision(this, box.move(f.x * d, rise, f.z * d));
        if (!up || !onTop) {
            climbBlocked = !up ? 1 : 2;
            climbing = false;
            return false;
        }
        climbBlocked = 0;
        if (!climbing) climbsStarted++;
        climbing = true;
        Vec3 v = getDeltaMovement();
        double push = Math.max(0.12, v.x * f.x + v.z * f.z);
        double lift = Math.min(climbLift(), rise + 0.04);
        double hx = f.x * push, hz = f.z * push;
        if (!level().noCollision(this, box.move(hx, lift, hz))) {
            // a lip of the wall hangs over the front (a crater wall dug in under its edge): lift straight up, or if the
            // nose is already under the lip, back out a little first, the way a driver would
            if (level().noCollision(this, box.move(0, lift, 0))) { hx = 0; hz = 0; }
            else { hx = -f.x * 0.15; hz = -f.z * 0.15; }
        }
        setDeltaMovement(hx, lift, hz);
        return true;
    }

    /** A hole deeper than the climb limit: tell the driver after 3 seconds of pushing on the same spot. */
    private void stuckCheck(Player driver, boolean pushing) {
        if (!pushing || !level().isClientSide()) { stuckTicks = 0; return; }
        if (position().distanceToSqr(stuckAt) > 0.04) { stuckAt = position(); stuckTicks = 0; return; }
        if (++stuckTicks == 60)
            driver.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Too steep to climb: press Space to get out"));
    }

    // ---------------------------------------------------------------- AI driver
    private float apYaw, apThrottle;
    private int apUntil = -1;

    /**
     * For an AI driver (phase 11): drive toward the wanted heading (Minecraft yaw, degrees) at throttle -1..1.
     * Call it every tick while driving; it lasts 5 ticks. Steers at turnPerTick(), slows down in sharp turns and
     * climbs walls up to maxClimb() by itself. Ignored while a player drives.
     */
    public void autopilot(float wantedYaw, float throttle) {
        apYaw = wantedYaw;
        apThrottle = Mth.clamp(throttle, -1f, 1f);
        apUntil = tickCount + 5;
    }

    public void autopilotStop() { apUntil = -1; }

    /** Turns the AI driver's wish into movement; also replaces the vanilla move control (which would stop us). */
    private static final class Autopilot extends MoveControl<Machine> {
        Autopilot(Machine m) { super(m); }

        @Override
        public void tick() {
            Machine m = this.mob;
            if (m.getControllingPassenger() != null || m.tickCount > m.apUntil) {
                m.setZza(0f);
                if (m.getControllingPassenger() == null) m.climbing = false;
                return;
            }
            float diff = Mth.wrapDegrees(m.apYaw - m.getYRot());
            float yaw = m.getYRot() + Mth.clamp(diff, -m.turnPerTick(), m.turnPerTick());
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            m.yHeadRot = yaw;
            float thr = m.apThrottle * (Math.abs(diff) > 60f ? 0.3f : 1f);
            m.setSpeed(m.topSpeed() * (thr < 0 ? 0.5f : 1f) * Math.abs(thr));
            m.setZza(thr == 0 ? 0f : Math.signum(thr));
            m.climbAssist(thr > 0);
        }
    }

    // ---------------------------------------------------------------- tick
    @Override
    public void tick() {
        super.tick();
        updateTilt();
        if (level() instanceof ServerLevel sl && getControllingPassenger() != null) {
            Vec3 v = getDeltaMovement();
            double speed = Math.sqrt(v.x * v.x + v.z * v.z);
            float dmg = crushDamageAt(speed);
            if (dmg > 0f) {
                AABB box = getBoundingBox().inflate(0.35, 0.1, 0.35);
                List<LivingEntity> hit = sl.getEntitiesOfClass(LivingEntity.class, box,
                        e -> e != this && !hasPassenger(e) && !(e instanceof Machine) && e.isAlive());
                for (LivingEntity e : hit) {
                    e.hurtServer(sl, sl.damageSources().generic(), dmg);
                    e.push(v.x * 0.8, 0.4, v.z * 0.8);
                }
            }
        }
    }

    /** Nose up while climbing, smoothly. The side that moves the machine knows; the server tells everyone else. */
    private void updateTilt() {
        tiltO = tilt;
        float target;
        if (isLocalInstanceAuthoritative()) {
            target = climbing ? MAX_TILT : 0f;
        } else if (!level().isClientSide()) {
            // a player drives it from their own game: the server sees it go up fast while hardly moving forward (a
            // climb), not the one-block step of normal driving. Moves can arrive two in one tick, so look 4 ticks back.
            Vec3 now = position();
            Vec3 old = seen[seenAt % seen.length];
            seen[seenAt++ % seen.length] = now;
            double rise = old == null ? 0 : now.y - old.y;
            double flat = old == null ? 0 : Math.hypot(now.x - old.x, now.z - old.z);
            target = rise > 0.8 && flat < rise ? MAX_TILT : 0f;
        } else {
            target = entityData.get(DATA_PITCH);
        }
        tilt += (target - tilt) * 0.25f;
        if (Math.abs(tilt - target) < 0.05f) tilt = target;
        tilt = Mth.clamp(tilt, 0f, MAX_TILT);
        if (!level().isClientSide()) entityData.set(DATA_PITCH, tilt);
    }

    /** The synced nose-up tilt (degrees). */
    public float syncedPitch() { return entityData.get(DATA_PITCH); }

    // ---------------------------------------------------------------- damage
    private java.util.UUID lastPuncher;
    private long lastPunchTick;

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() != null && hasPassenger(source.getEntity())) return false;
        // hit it twice (within 3 seconds) to pack it into your inventory (a punch: not a bullet, not a blast)
        if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p && !ethan.warmachines.Shooting.SHOOTING
                && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
                && source.getDirectEntity() == source.getEntity() && !isVehicle()) {
            long now = level.getGameTime();
            if (p.getUUID().equals(lastPuncher) && now - lastPunchTick <= 60) {
                ItemStack st = new ItemStack(dropItem());
                if (!p.getInventory().add(st) && !st.isEmpty()) p.spawnAtLocation(level, st);
                discard();
                return true;
            }
            lastPuncher = p.getUUID();
            lastPunchTick = now;
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Hit it again to pick it up"), true);
            return false;
        }
        float scale = damageTakenScale(source);
        if (scale <= 0f) return false;
        return super.hurtServer(level, source, amount * scale);
    }

    protected abstract float deathBlast();
    /** False for a machine that blows up later by itself (the helicopter spins down first). */
    protected boolean explodeOnDeath() { return true; }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (explodeOnDeath() && level() instanceof ServerLevel sl) {
            sl.explode(this, getX(), getY() + 0.8, getZ(), deathBlast(), Level.ExplosionInteraction.TNT);
        }
    }
}
