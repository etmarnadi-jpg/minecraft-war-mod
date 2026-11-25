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
    private static final EntityDataAccessor<Integer> DATA_KIND = SynchedEntityData.defineId(Ordnance.class, EntityDataSerializers.INT);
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

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(DATA_KIND, MISSILE); }

    @Override
    public void snapTo(double x, double y, double z, float yaw, float pitch) {
        super.snapTo(x, y, z, yaw, pitch);
        lastMoved = tickCount;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && tickCount - lastMoved > 20) discard();   // its shot is gone
    }

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected void readAdditionalSaveData(ValueInput in) {}
    @Override protected void addAdditionalSaveData(ValueOutput out) {}
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 256.0 * 256.0; }
}
