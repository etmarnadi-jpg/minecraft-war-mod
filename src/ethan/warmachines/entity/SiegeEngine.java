package ethan.warmachines.entity;

import ethan.warmachines.Shooting;
import ethan.warmachines.Side;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The city's old guns (war spec 06): a cannon or a catapult. A Mob that never walks (no goals, cannot be pushed), turns
 * on the spot toward its target. Its side is a synced byte: placed by the city builder = CITY, placed from the item =
 * MILITARY (the player's own). Bullets do nothing to it; blasts (and blows) hurt it x1; its own side never hurts it.
 * Only fights in war. Cost: one search every 5 ticks, staggered by id, at most 3 sight rays a search.
 */
public abstract class SiegeEngine extends Mob implements Side.Sided {
    private static final EntityDataAccessor<Byte> DATA_TEAM = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_AIM_PITCH = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_SHOTS = SynchedEntityData.defineId(SiegeEngine.class, EntityDataSerializers.INT);

    protected Entity target;
    protected long readyAt;
    /** Per engine, for the self-test and the war manager: shots fired and the game time of each of the last two. */
    public int shots;
    public long lastShotTick = -1, prevShotTick = -1;

    protected SiegeEngine(EntityType<? extends SiegeEngine> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0f);
    }

    protected static AttributeSupplier.Builder attributes(double hp) {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, hp)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_TEAM, (byte) Side.Team.CITY.ordinal());
        b.define(DATA_AIM_PITCH, 0f);
        b.define(DATA_SHOTS, 0);
    }

    // ------------------------------------------------------------------ side, aim, shots
    @Override public Side.Team team() { return Side.Team.values()[Mth.clamp(entityData.get(DATA_TEAM), 0, 2)]; }
    public void setTeam(Side.Team t) { entityData.set(DATA_TEAM, (byte) t.ordinal()); }
    /** The barrel's (or arm's aim) elevation, degrees up (synced). */
    public float aimPitch() { return entityData.get(DATA_AIM_PITCH); }
    protected void setAimPitch(float p) { entityData.set(DATA_AIM_PITCH, p); }
    /** Shots so far (synced: the client starts the recoil or the throw when it changes). */
    public int shotsSynced() { return entityData.get(DATA_SHOTS); }
    protected void countShot(long now) {
        shots++;
        prevShotTick = lastShotTick;
        lastShotTick = now;
        entityData.set(DATA_SHOTS, shotsSynced() + 1);
    }
    public Entity target() { return target; }

    // ------------------------------------------------------------------ rules
    @Override protected void registerGoals() {}
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity e) {}
    @Override public void push(double x, double y, double z) {}
    @Override protected boolean shouldDropLoot(ServerLevel l) { return false; }
    @Override protected void dropEquipment(ServerLevel l) {}
    @Override protected void dropCustomDeathLoot(ServerLevel l, DamageSource s, boolean b) {}
    @Override protected int getBaseExperienceReward(ServerLevel l) { return 0; }
    @Override public boolean canPickUpLoot() { return false; }
    @Override public boolean causeFallDamage(double dist, float mult, DamageSource src) { return false; }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR; }
    @Override protected SoundEvent getAmbientSound() { return null; }
    @Override public boolean isPickable() { return !isRemoved(); }

    /** Bullets do nothing; its own side never hurts it; blasts and blows x1. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (Shooting.SHOOTING) return false;
        if (Side.friendly(this, source.getEntity())) return false;
        if (source.getEntity() != source.getDirectEntity() && Side.friendly(this, source.getDirectEntity())) return false;
        return super.hurtServer(level, source, amount);
    }

    /** Breaks apart: planks and smoke. */
    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel l) {
            var planks = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState());
            l.sendParticles(planks, getX(), getY() + 0.8, getZ(), 50, 0.8, 0.5, 0.8, 0.2);
            l.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.8, getZ(), 12, 0.6, 0.4, 0.6, 0.02);
        }
        super.die(source);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("SiegeTeam", team().ordinal());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        setTeam(Side.Team.values()[Mth.clamp(in.getIntOr("SiegeTeam", Side.Team.CITY.ordinal()), 0, 2)]);
    }

    // ------------------------------------------------------------------ targets
    /** Never moves by itself (gravity only). */
    @Override
    public void travel(Vec3 in) { super.travel(Vec3.ZERO); }

    /** Living units of the other side within [minR, maxR] (villagers never; players in creative or spectator never),
     *  nearest first, the first visible one (at most 3 rays). */
    protected Entity findTarget(ServerLevel level, double minR, double maxR, boolean jets) {
        AABB box = getBoundingBox().inflate(maxR, maxR * 0.6, maxR);
        var found = level.getEntities(this, box, e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && Side.enemies(this, e)
                && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)
                && (jets || !(e instanceof FighterJet))
                && e.getVehicle() == null && fair(e));
        found.sort(java.util.Comparator.comparingDouble(this::distanceToSqr));
        int rays = 0;
        for (Entity e : found) {
            double d = Math.sqrt(distanceToSqr(e));
            if (d < minR || d > maxR) continue;
            if (rays++ >= 3) break;
            if (sees(e)) return e;
        }
        return null;
    }

    static boolean fair(Entity e) {
        return !(e instanceof net.minecraft.world.entity.player.Player p) || (!p.isCreative() && !p.isSpectator());
    }

    /** One ray from the muzzle height to the target's middle (an arcing throw only needs the sky: the catapult overrides). */
    protected boolean sees(Entity e) {
        Vec3 from = position().add(0, 1.2, 0);
        Vec3 to = e.getBoundingBox().getCenter();
        if (ethan.warmachines.Smoke.blocks(level(), from, to)) return false;   // war spec 09: no seeing through smoke
        return level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** Turns the whole engine toward a point, at most maxDeg a tick; true when it points within 3 degrees. */
    protected boolean turnToward(Vec3 at, float maxDeg) {
        float want = (float) (Mth.atan2(at.z - getZ(), at.x - getX()) * Mth.RAD_TO_DEG) - 90f;
        float d = Mth.wrapDegrees(want - getYRot());
        float step = Mth.clamp(d, -maxDeg, maxDeg);
        float yaw = getYRot() + step;
        setYRot(yaw); setYBodyRot(yaw); setYHeadRot(yaw);
        yRotO = yaw - step;
        return Math.abs(d - step) < 3f;
    }
}
