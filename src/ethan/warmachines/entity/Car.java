package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class Car extends Machine {
    /** Spec 07B: the car's two numbered seats (0 = the driver, 1 = the passenger; the same order as the passenger attachments in ModEntities); the transports keep their own. */
    private static final EntityDataAccessor<String> DATA_CAR_SEATS = SynchedEntityData.defineId(Car.class, EntityDataSerializers.STRING);
    private final SeatTable table = new SeatTable(this, 2, DATA_CAR_SEATS);
    private static final double[][] SEAT = {{0.45, 0.0, -0.25}, {-0.45, 0.0, -0.25}};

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

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_CAR_SEATS, "");
    }

    // ~1.6 x 0.95 = about 1.5 blocks a tick = about 30 blocks a second, five times sprinting
    // spec 07B: speed 0.95 -> 1.14 (+20%), turn 5.5 -> 6.875 (+25%), climb 3 -> 4
    @Override protected float topSpeed() { return 1.14f; }
    @Override protected float turnPerTick() { return 6.875f; }
    @Override protected int seats() { return 2; }
    @Override protected Item dropItem() { return ModItems.CAR; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.45 ? (float) Math.min(40.0, speed * 22.0) : 0f; }
    @Override protected float deathBlast() { return 3f; }
    @Override protected float damageTakenScale(DamageSource source) { float c = counterScale(source); return c >= 0f ? c : 0.6f; }
    @Override public int maxClimb() { return 4; }

    // ---- spec 07B: numbered seats (only the plain car; Transport has its own) ----
    private boolean own() { return !(this instanceof Transport); }

    @Override public int seatNumberOf(Entity e) { return own() ? table.of(e) : super.seatNumberOf(e); }
    @Override public boolean seatIsFree(int s) { return own() ? table.free(s) : super.seatIsFree(s); }
    @Override public double[] seatPointMesh(int s) { return own() ? (s >= 0 && s < 2 ? SEAT[s] : null) : super.seatPointMesh(s); }

    @Override
    public boolean takeSeat(Entity e, int s) {
        if (!own()) return super.takeSeat(e, s);
        if (s >= 0 && !table.free(s)) return false;
        table.pending = s;
        boolean ok = e.startRiding(this);
        table.pending = -1;
        return ok;
    }

    @Override public boolean moveSeat(Entity e, int s) { return own() ? table.move(e, s) : super.moveSeat(e, s); }
    @Override public Entity driverOccupant() { return own() ? table.occupant(0) : super.driverOccupant(); }

    @Override
    protected boolean canAddPassenger(Entity e) {
        if (!own()) return super.canAddPassenger(e);
        if (level().isClientSide()) return true;
        return table.pending >= 0 ? table.free(table.pending) : table.firstFree() >= 0;
    }

    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (own() && !level().isClientSide()) table.added(e);
    }

    @Override
    protected void removePassenger(Entity e) {
        super.removePassenger(e);
        if (own() && !level().isClientSide()) table.removed(e);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_CAR_SEATS.equals(key) && level().isClientSide()) table.read(entityData);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        if (!own()) return super.getControllingPassenger();
        return table.occupant(0) instanceof Player p ? p : null;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        if (!own()) return super.getPassengerAttachmentPoint(passenger, dims, scale);
        int s = Math.max(0, table.of(passenger));
        return getAttachments().get(net.minecraft.world.entity.EntityAttachment.PASSENGER, s, getYRot());
    }
}
