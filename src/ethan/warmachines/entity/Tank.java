package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import ethan.warmachines.Shooting;
import ethan.warmachines.Weapons;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Tank extends Machine {
    private long nextShot;

    public Tank(EntityType<? extends Tank> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 400.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override protected float topSpeed() { return 0.37f; }
    @Override protected float turnPerTick() { return 3.2f; }
    @Override protected int seats() { return 1; }
    @Override protected Item dropItem() { return ModItems.TANK; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.12 ? 18f : 0f; }
    @Override protected float deathBlast() { return 5f; }

    @Override
    protected float damageTakenScale(DamageSource source) {
        return source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) ? 0.25f : 0.2f;
    }

    /** Fires the cannon where the driver is looking. */
    public void fireCannon(ServerPlayer p) {
        ServerLevel level = p.level();
        long now = level.getGameTime();
        if (now < nextShot) return;
        // infinite ammo: shells are never used up
        nextShot = now + 24;
        Vec3 look = p.getLookAngle();
        Vec3 muzzle = new Vec3(getX(), getY() + 1.9, getZ()).add(look.scale(2.4));
        // the barrel is below the driver's eyes: aim the shell at whatever is under the crosshair
        Vec3 eye = p.getEyePosition();
        Vec3 far = eye.add(look.scale(600));
        var bh = level.clip(new net.minecraft.world.level.ClipContext(eye, far,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        Vec3 aimPoint = bh.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? far : bh.getLocation();
        Vec3 dir = aimPoint.subtract(muzzle);
        dir = (dir.lengthSqr() < 1.0 || dir.dot(look) <= 0) ? look : dir.normalize();
        Shooting.shoot(p, muzzle, dir, 600, 0.15f, 30f, 6.0f,
                SoundEvents.GENERIC_EXPLODE.value(), 0.7f, 2.5f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 3f, 0.5f);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 12, 0.2, 0.2, 0.2, 0.05);
        // recoil push
        setDeltaMovement(getDeltaMovement().add(look.x * -0.15, 0, look.z * -0.15));
    }
}
