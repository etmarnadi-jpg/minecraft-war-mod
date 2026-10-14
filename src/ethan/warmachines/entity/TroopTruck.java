package ethan.warmachines.entity;

import ethan.warmachines.ModEntities;
import ethan.warmachines.ModItems;
import ethan.warmachines.Shooting;
import ethan.warmachines.War;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * War spec 08: the troop truck ({@code warmachines:troop_truck}): a boxy olive military truck with a canvas back. 10 seats:
 * 0 driver, 1 passenger, 2..9 on two inward-facing benches in the back (even = left, odd = right, front to back).
 * Speed 0.6, HP 200, climbs 3, can be packed.
 * <p>War AI: in war, with soldiers aboard and no player driving, it drives to {@link #STOP_SOUTH} blocks south of the
 * city's gate, stops, lets them out and sends them on to the gate (ADVANCE). Once per load.
 */
public class TroopTruck extends Transport {
    public static final double LENGTH = 7.2, HALF_W = 1.3;
    public static final double STOP_SOUTH = 45;
    private static final double BENCH_X = 0.88, BENCH_FEET = 1.15;
    private static final double[] BENCH_Z = {0.35, 1.25, 2.15, 3.05};
    private boolean ordered;

    public TroopTruck(EntityType<? extends TroopTruck> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 200.0)
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.STEP_HEIGHT, 1.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override protected float topSpeed() { return 0.6f; }
    @Override protected float turnPerTick() { return 3.5f; }
    @Override protected int seats() { return 10; }
    @Override protected Item dropItem() { return ModItems.TROOP_TRUCK; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.35 ? (float) Math.min(40.0, speed * 24.0) : 0f; }
    @Override protected float deathBlast() { return 3.5f; }
    @Override public int maxClimb() { return 3; }

    @Override
    protected float damageTakenScale(DamageSource source) {
        float c = counterScale(source);
        if (c >= 0f) return c;
        if (Shooting.SHOOTING) return 0.4f;
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return 0.9f;
        return 0.6f;
    }

    @Override public double[] seatMesh(int s) {
        if (s == 0) return v(-0.6, 1.0, -2.45);
        if (s == 1) return v(0.6, 1.0, -2.45);
        int b = s - 2;
        return v(b % 2 == 0 ? -BENCH_X : BENCH_X, BENCH_FEET, BENCH_Z[Math.min(3, b / 2)]);
    }

    @Override public float seatYaw(int s) {
        if (s <= 1) return 0f;
        return (s - 2) % 2 == 0 ? 90f : -90f;
    }

    @Override protected double[] exitMesh(int s) {
        if (s == 0) return v(-2.2, 0, -2.5);
        if (s == 1) return v(2.2, 0, -2.5);
        int b = s - 2;
        return v(((b % 4) - 1.5) * 0.7, 0, LENGTH / 2 + 1.3 + (b / 4) * 0.8);
    }

    @Override
    public int seatFor(Entity e) {
        if (e instanceof Player) return firstFree(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
        if (!(e instanceof LivingEntity)) return -1;
        return firstFree(2, 3, 4, 5, 6, 7, 8, 9, 1, 0);
    }

    @Override
    protected int seatForUse(Player p) {
        double[] m = lookedAt(p);
        if (m != null && m[2] > 0.0) {
            int s = firstFree(8, 9, 6, 7, 4, 5, 2, 3);
            if (s >= 0) return s;
        }
        return seatFor(p);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel sl && (tickCount + getId()) % 20 == 0) warOrders(sl);
    }

    /** The war AI: carry the soldiers aboard to 45 blocks south of the gate and let them out there. */
    private void warOrders(ServerLevel sl) {
        if (!War.active()) { ordered = false; return; }
        if (ordered || delivering() || getControllingPassenger() != null) return;
        BlockPos gate = War.cityGate();
        if (gate == null || soldiersAboard().isEmpty()) return;
        Vec3 g = Vec3.atBottomCenterOf(gate);
        Vec3 stop = new Vec3(g.x, sl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) g.x, (int) (g.z + STOP_SOUTH)), g.z + STOP_SOUTH);
        deliver(stop, g);
        ordered = true;
    }

    /** A truck at pos facing yaw with that many riflemen in the back (the base builder and the war manager). */
    public static TroopTruck spawn(ServerLevel level, Vec3 pos, float yaw, int troops) {
        TroopTruck t = ModEntities.TROOP_TRUCK.create(level, EntitySpawnReason.COMMAND);
        if (t == null) return null;
        t.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        t.setYHeadRot(yaw); t.setYBodyRot(yaw);
        level.addFreshEntity(t);
        for (int i = 0; i < Math.min(8, troops); i++) {
            Soldier s = Soldier.spawn(level, pos, i % 4 == 3 ? Soldier.Kind.GUNNER : Soldier.Kind.RIFLEMAN, BlockPos.containing(pos));
            if (s != null && !t.board(s, 2 + i)) s.discard();
        }
        return t;
    }
}
