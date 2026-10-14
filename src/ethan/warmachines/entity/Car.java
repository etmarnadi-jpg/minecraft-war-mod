package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class Car extends Machine {
    public Car(EntityType<? extends Car> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 80.0)
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.STEP_HEIGHT, 1.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    // ~1.6 x 0.95 = about 1.5 blocks a tick = about 30 blocks a second, five times sprinting
    @Override protected float topSpeed() { return 0.95f; }
    @Override protected float turnPerTick() { return 5.5f; }
    @Override protected int seats() { return 2; }
    @Override protected Item dropItem() { return ModItems.CAR; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.45 ? (float) Math.min(40.0, speed * 22.0) : 0f; }
    @Override protected float deathBlast() { return 3f; }
    @Override protected float damageTakenScale(DamageSource source) { float c = counterScale(source); return c >= 0f ? c : 0.6f; }
    @Override public int maxClimb() { return 3; }
}
