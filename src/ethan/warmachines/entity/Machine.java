package ethan.warmachines.entity;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;

import java.util.List;

/** Base for the drivable machines: steered with W/A/S/D, entered with right-click, left with Shift. */
public abstract class Machine extends Mob {
    protected Machine(EntityType<? extends Machine> type, Level level) {
        super(type, level);
    }

    protected abstract float topSpeed();        // movement "speed" fed to the walking code (top blocks/tick is about 1.6x this)
    protected abstract float turnPerTick();     // degrees per tick at full steering
    protected abstract int seats();
    protected abstract Item dropItem();
    protected abstract float crushDamageAt(double speed);
    protected abstract float damageTakenScale(DamageSource source);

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
                if (!player.hasInfiniteMaterials() || true) {
                    spawnAtLocation((ServerLevel) level(), new ItemStack(dropItem()));
                }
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
        this.yRotO = this.yRotO;
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
        setXRot(0f);
    }

    @Override
    public void tick() {
        super.tick();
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

    private java.util.UUID lastPuncher;
    private long lastPunchTick;

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() != null && hasPassenger(source.getEntity())) return false;
        // hit it twice (within 3 seconds) to pack it into your inventory
        if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p && !ethan.warmachines.Shooting.SHOOTING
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
        return super.hurtServer(level, source, amount * damageTakenScale(source));
    }

    protected abstract float deathBlast();

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel sl) {
            sl.explode(this, getX(), getY() + 0.8, getZ(), deathBlast(), Level.ExplosionInteraction.TNT);
        }
    }
}
