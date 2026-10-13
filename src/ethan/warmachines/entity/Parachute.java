package ethan.warmachines.entity;

import ethan.warmachines.PerfStats;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A parachute (SPEC-07): opened 40 blocks above the ground under a paratrooper (or a player who jumped out of a
 * helicopter with Shift+Space). It carries its rider down at 0.15 blocks a tick, steering toward the drop point (a
 * player steers it with W/A/S/D), lands him unhurt, and its canopy collapses over 40 ticks before it goes. The rider's
 * feet are at this entity's position; the canopy (5 wide, white and olive stripes) is drawn about 5.5 above.
 * Never saved: a game reloaded mid-drop puts the rider on the ground (no fall damage for soldiers anyway).
 */
public class Parachute extends Entity {
    public static final double SINK = 0.15, STEER = 0.12;
    public static final int COLLAPSE_TICKS = 40, OPEN_TICKS = 12;

    private static final EntityDataAccessor<Integer> DATA_LANDED = SynchedEntityData.defineId(Parachute.class, EntityDataSerializers.INT);

    private Vec3 target;
    private int landedAt = -1;
    /** Client: the tick the canopy was first seen, for the opening animation. */
    public int clientBorn = -1;
    /** Self-test: parachutes opened, and the most recent one's sink speed (blocks/tick, positive down). */
    public static int opened, openFails;
    public static double lastSink;

    public Parachute(EntityType<? extends Parachute> type, Level level) {
        super(type, level);
        noPhysics = false;
    }

    /** Opens a parachute under this rider (server). Target: where a soldier steers (null = straight down / the player steers). */
    public static Parachute open(ServerLevel level, LivingEntity rider, Vec3 target) {
        Parachute p = ethan.warmachines.ModEntities.PARACHUTE.create(level, EntitySpawnReason.EVENT);
        if (p == null) return null;
        p.snapTo(rider.getX(), rider.getY(), rider.getZ(), rider.getYRot(), 0f);
        Vec3 v = rider.getDeltaMovement();
        p.setDeltaMovement(v.x, Math.max(v.y, -1.2), v.z);
        p.target = target;
        level.addFreshEntity(p);
        rider.resetFallDistance();
        // forced: a soldier who just left the helicopter has vanilla's 60-tick boarding cooldown, longer than a short fall
        if (!rider.startRiding(p, true, true)) { p.discard(); openFails++; return null; }
        opened++;
        level.playSound(null, rider.getX(), rider.getY() + 4, rider.getZ(), SoundEvents.ARMOR_EQUIP_ELYTRA.value(), SoundSource.HOSTILE, 1.5f, 0.7f);
        return p;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(DATA_LANDED, -1); }

    /** Ticks since it touched down (-1 = still in the air): the canopy collapses over 40. */
    public int landedFor() {
        if (!level().isClientSide()) return landedAt < 0 ? -1 : tickCount - landedAt;
        return clientLanded < 0 ? -1 : Math.max(0, tickCount - clientLanded);
    }

    private int clientLanded = -1;

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 192.0 * 192.0; }
    @Override protected void readAdditionalSaveData(ValueInput in) {}
    @Override protected void addAdditionalSaveData(ValueOutput out) {}
    @Override public LivingEntity getControllingPassenger() { return null; }
    @Override protected boolean canAddPassenger(Entity e) { return getPassengers().isEmpty() && landedAt < 0; }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        move.accept(passenger, getX(), getY(), getZ());
        if (!(passenger instanceof net.minecraft.world.entity.player.Player) && passenger instanceof LivingEntity le) {
            le.setYBodyRot(getYRot());
            le.setYRot(getYRot());
        }
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) { return position(); }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) { return position(); }

    @Override
    public void tick() {
        long t0 = System.nanoTime();
        super.tick();
        if (level().isClientSide()) {
            if (clientBorn < 0) clientBorn = tickCount;
            if (clientLanded < 0 && entityData.get(DATA_LANDED) >= 0) clientLanded = tickCount;
            return;
        }
        ServerLevel sl = (ServerLevel) level();
        Entity rider = getFirstPassenger();
        if (landedAt >= 0) {
            setDeltaMovement(getDeltaMovement().multiply(0.5, 1, 0.5).add(0, -0.08, 0));
            move(MoverType.SELF, getDeltaMovement());
            if (tickCount - landedAt >= COLLAPSE_TICKS) discard();
            PerfStats.of(level()).add("parachute", t0);
            return;
        }
        if (rider == null || !rider.isAlive()) { touchDown(sl, null); return; }
        Vec3 v = getDeltaMovement();
        // sink: eases to 0.15 a tick (the canopy fills in about half a second)
        double vy = v.y + (-SINK - v.y) * 0.25;
        // steer: a soldier toward his drop point, a player with his keys
        double sx = 0, sz = 0;
        if (rider instanceof ServerPlayer sp) {
            var in = sp.getLastClientInput();
            float f = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0), s = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
            Vec3 fw = Vec3.directionFromRotation(0, sp.getYRot());
            Vec3 lf = new Vec3(fw.z, 0, -fw.x);
            sx = (fw.x * f + lf.x * s) * STEER; sz = (fw.z * f + lf.z * s) * STEER;
            setYRot(sp.getYRot());
        } else if (target != null) {
            Vec3 to = new Vec3(target.x - getX(), 0, target.z - getZ());
            double d = to.length();
            if (d > 0.5) { double sp = Math.min(STEER, d * 0.02); sx = to.x / d * sp; sz = to.z / d * sp; }
            if (d > 2) setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f, 3f));
        }
        double vx = v.x + (sx - v.x) * 0.1, vz = v.z + (sz - v.z) * 0.1;
        Vec3 nv = new Vec3(vx, vy, vz);
        setDeltaMovement(nv);
        move(MoverType.SELF, nv);
        lastSink = -vy;
        rider.resetFallDistance();
        if (onGround() || isInWater() || verticalCollision && v.y < 0) touchDown(sl, rider);
        PerfStats.of(level()).add("parachute", t0);
    }

    private void touchDown(ServerLevel sl, Entity rider) {
        landedAt = tickCount;
        entityData.set(DATA_LANDED, tickCount);
        if (rider != null) {
            rider.stopRiding();
            rider.resetFallDistance();
            rider.setDeltaMovement(Vec3.ZERO);
            if (rider instanceof Soldier s) s.landed(sl, sl.getGameTime());
        }
        sl.playSound(null, getX(), getY() + 2, getZ(), SoundEvents.WOOL_PLACE, SoundSource.HOSTILE, 1.2f, 0.6f);
    }
}
