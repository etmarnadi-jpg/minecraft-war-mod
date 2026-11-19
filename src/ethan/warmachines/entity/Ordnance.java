package ethan.warmachines.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What the players SEE of a jet missile or bomb, or a cannonball or catapult boulder, in flight: a model only (the flight, hits and blasts are in
 * {@link ethan.warmachines.Projectiles}, which moves this every tick and removes it when the shot ends). Never saved,
 * cannot be hit, removes itself if nothing moves it any more.
 */
public class Ordnance extends Entity {
    public static final int MISSILE = 0, BOMB = 1, CANNONBALL = 2, BOULDER = 3, SHELL = 4, BOLT = 5;
    /** Ethan, 16 Oct 2026 (Doom's attacks as in Fortnite): an arcane missile, the Mystical Gigabomb, a blast of arcane energy,
     *  the shockwave ring, the magic circle he casts from. The last three live a set time and stand still. */
    public static final int DOOM_ORB = 6, DOOM_GIGA = 7, DOOM_BURST = 8, DOOM_RING = 9, DOOM_CIRCLE = 10;
    private static final EntityDataAccessor<Integer> DATA_KIND = SynchedEntityData.defineId(Ordnance.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SIZE = SynchedEntityData.defineId(Ordnance.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LIFE = SynchedEntityData.defineId(Ordnance.class, EntityDataSerializers.INT);
    private int lastMoved;

    public Ordnance(EntityType<? extends Ordnance> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public static Ordnance spawn(ServerLevel level, int kind, net.minecraft.world.phys.Vec3 at) {
        Ordnance o = ethan.warmachines.ModEntities.ORDNANCE.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (o == null) return null;
        o.entityData.set(DATA_KIND, kind);
        o.snapTo(at.x, at.y, at.z, 0f, 0f);
        level.addFreshEntity(o);
        return o;
    }

    public int kind() { return entityData.get(DATA_KIND); }
    public float size() { return entityData.get(DATA_SIZE); }
    public int life() { return entityData.get(DATA_LIFE); }
    public void setSize(float s) { entityData.set(DATA_SIZE, s); }

    /** A Doom effect: size (blocks), life in ticks (0 = moved by its shot like the rest), facing yaw / pitch (the circle). */
    public static Ordnance spawnFx(ServerLevel level, int kind, net.minecraft.world.phys.Vec3 at, float size, int life, float yaw, float pitch) {
        Ordnance o = ethan.warmachines.ModEntities.ORDNANCE.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (o == null) return null;
        o.entityData.set(DATA_KIND, kind);
        o.entityData.set(DATA_SIZE, size);
        o.entityData.set(DATA_LIFE, life);
        o.snapTo(at.x, at.y, at.z, yaw, pitch);
        level.addFreshEntity(o);
        fx++;
        return o;
    }

    /** Self-test: Doom effects made. */
    public static int fx;

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(DATA_KIND, MISSILE); b.define(DATA_SIZE, 1f); b.define(DATA_LIFE, 0); }

    @Override
    public void snapTo(double x, double y, double z, float yaw, float pitch) {
        super.snapTo(x, y, z, yaw, pitch);
        lastMoved = tickCount;
    }

    @Override
    public void tick() {
        super.tick();
        int life = life();
        if (!level().isClientSide() && (life > 0 ? tickCount > life : tickCount - lastMoved > 20)) discard();   // its time is up, or its shot is gone
    }

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected void readAdditionalSaveData(ValueInput in) {}
    @Override protected void addAdditionalSaveData(ValueOutput out) {}
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 256.0 * 256.0; }
}
