package ethan.warmachines.entity;

import ethan.warmachines.ModEntities;
import ethan.warmachines.ModItems;
import ethan.warmachines.Shooting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * War spec 08: the two Humvees (a modern HMMWV on the car's base: climbs 3, can be packed). Desert tan or olive drab,
 * picked when it first ticks.
 * <p>Troop ({@code warmachines:humvee_troop}, HP 400): seats 0 driver, 1 passenger in the cab; 2..5 on two inward-facing
 * benches under the canvas top (2 left, 3 right, 4 left, 5 right). Enter from the back (use near the back) or the cab.
 * <p>Gun ({@code warmachines:humvee_gun}, HP 400): seats 0 driver, 1 passenger, 2 the rear bench, 3 the gunner standing in
 * the roof hatch at a ring-mounted six-barrel gun with a shield. The gun turns all the way round and from 10 below to 60
 * above level. A player gunner aims with his view and fires with the right button (Weapons, {@link GunMount}); a soldier
 * gunner fires at city units within {@link #GUN_RANGE} by himself, also while the player drives.
 */
public class Humvee extends Transport implements GunMount {
    private static final EntityDataAccessor<Byte> DATA_PAINT = SynchedEntityData.defineId(Humvee.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_GUN_YAW = SynchedEntityData.defineId(Humvee.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_GUN_PITCH = SynchedEntityData.defineId(Humvee.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_FIRING = SynchedEntityData.defineId(Humvee.class, EntityDataSerializers.INT);

    public static final int TAN = 0, OLIVE = 1;
    public static final int GUNNER = 3;
    /** A soldier gunner fights this far; his round flies a little further. */
    public static final double GUN_RANGE = 80, GUN_SHOT = 90, PLAYER_GUN_RANGE = 100;
    /** The gun's tilt limits (degrees above and below level). */
    public static final float GUN_UP = 60f, GUN_DOWN = 10f;

    // ---- the body (mesh space: +x right, +y up, -z front, y 0 = ground; shared with the client mesh) ----
    public static final double LENGTH = 5.6, HALF_W = 1.35, ROOF_Y = 2.32, TOP_Y = 2.62;
    public static final double WHEEL_R = 0.6, WHEEL_X = 1.12, WHEEL_FRONT_Z = -1.85, WHEEL_REAR_Z = 1.75;
    /** The roof ring (its centre), the gun's turning point (the barrel axis) ahead of it, the gunner's feet behind it. */
    public static final double RING_Y = ROOF_Y, RING_Z = 0.55, PIVOT_FWD = 0.55, PIVOT_Y = 2.62, GUNNER_BACK = 0.5, GUNNER_FEET = 1.25;

    private static final double[][] TROOP = {
            v(-0.6, 0.24, -0.15), v(0.6, 0.24, -0.15),
            v(-0.85, 0.38, 0.95), v(0.85, 0.38, 0.95), v(-0.85, 0.38, 2.0), v(0.85, 0.38, 2.0)};
    private static final double[][] GUNSHIP = {
            v(-0.6, 0.24, -0.15), v(0.6, 0.24, -0.15), v(0.85, 0.38, 1.95), null};

    public final boolean gun;
    private int firingAt = -100;
    /** Client: the gun's barrel spin (radians), as the soldier gunner's. */
    public float spin, spinO, spinSpeed;
    /** Self-test: rounds fired by soldier gunners and by players, and the farthest kill-shot range seen. */
    public static int aiShots, playerShots;

    public Humvee(EntityType<? extends Humvee> type, Level level, boolean gun) {
        super(type, level);
        this.gun = gun;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 400.0)
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.STEP_HEIGHT, 1.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_PAINT, (byte) -1);
        b.define(DATA_GUN_YAW, 0f);
        b.define(DATA_GUN_PITCH, 0f);
        b.define(DATA_FIRING, 0);
    }

    // ---- the machine's numbers ----
    @Override protected float topSpeed() { return 0.85f; }
    @Override protected float turnPerTick() { return 4.5f; }
    @Override protected int seats() { return gun ? 4 : 6; }
    @Override protected Item dropItem() { return gun ? ModItems.HUMVEE_GUN : ModItems.HUMVEE_TROOP; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.4 ? (float) Math.min(50.0, speed * 26.0) : 0f; }
    @Override protected float deathBlast() { return 3.5f; }
    @Override public int maxClimb() { return 3; }

    /** Armoured: bullets x0.25, blasts x0.8, a golem's blow x0.6, anything else x0.5 (archers and bolts: the counters). */
    @Override
    protected float damageTakenScale(DamageSource source) {
        float c = counterScale(source);
        if (c >= 0f) return c;
        if (Shooting.SHOOTING) return 0.25f;
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return 0.8f;
        if (source.getEntity() instanceof net.minecraft.world.entity.animal.golem.IronGolem) return 0.6f;
        if (source.getEntity() instanceof VillageDefender) return 0.6f * VillageDefender.VS_MACHINE;
        return 0.5f;
    }

    public int paint() { int p = entityData.get(DATA_PAINT); return p < 0 ? TAN : p; }
    public void setPaint(int p) { entityData.set(DATA_PAINT, (byte) Mth.clamp(p, 0, 1)); }

    // ------------------------------------------------------------------ seats
    @Override public double[] seatMesh(int s) {
        if (gun && s == GUNNER) return gunnerFeet(gunYawRel());
        double[][] t = gun ? GUNSHIP : TROOP;
        return t[Mth.clamp(s, 0, t.length - 1)];
    }

    @Override public float seatYaw(int s) {
        if (s <= 1) return 0f;
        if (gun) return s == 2 ? -90f : gunYawRel();
        return (s % 2 == 0) ? 90f : -90f;   // left bench faces right, right bench faces left
    }

    @Override protected double[] exitMesh(int s) {
        if (s == 0) return v(-2.3, 0, -0.2);
        if (s == 1) return v(2.3, 0, -0.2);
        if (gun && s == GUNNER) return v(2.3, 0, 0.9);
        double x = gun ? 0.6 : (s % 2 == 0 ? -0.6 : 0.6);
        return v(x, 0, LENGTH / 2 + 1.2);
    }

    @Override protected boolean isGunnerSeat(int s) { return gun && s == GUNNER; }

    @Override
    public int seatFor(Entity e) {
        if (e instanceof Player) return gun ? firstFree(0, 1, GUNNER, 2) : firstFree(0, 1, 2, 3, 4, 5);
        if (!(e instanceof LivingEntity)) return -1;
        if (gun) {
            if (e instanceof Soldier so && so.kind() == Soldier.Kind.GUNNER && free(GUNNER)) return GUNNER;
            return firstFree(1, 2, GUNNER, 0);
        }
        return firstFree(2, 3, 4, 5, 1, 0);
    }

    /** Use near the roof of the gun Humvee: the gun; near the back: the benches; else the driver's seat, then the passenger's. */
    @Override
    protected int seatForUse(Player p) {
        double[] m = lookedAt(p);
        if (m != null) {
            if (gun && m[1] > 1.9 && m[2] > -0.6 && free(GUNNER)) return GUNNER;
            if (m[2] > 0.5) {
                int s = gun ? firstFree(2, GUNNER) : firstFree(4, 5, 2, 3);
                if (s >= 0) return s;
            }
        }
        return seatFor(p);
    }

    // ------------------------------------------------------------------ the gun
    /** Mesh-space feet of the gunner for a gun aimed at this mesh yaw: behind the gun, in the hatch. */
    public static double[] gunnerFeet(float relYaw) {
        double r = Math.toRadians(relYaw), dx = Math.sin(r), dz = -Math.cos(r);
        return new double[]{-dx * GUNNER_BACK, GUNNER_FEET, RING_Z - dz * GUNNER_BACK};
    }

    /** Mesh-space turning point of the gun (on the barrel axis) for this mesh yaw. */
    public static double[] gunPivotMesh(float relYaw) {
        double r = Math.toRadians(relYaw), dx = Math.sin(r), dz = -Math.cos(r);
        return new double[]{dx * PIVOT_FWD, PIVOT_Y, RING_Z + dz * PIVOT_FWD};
    }

    /** The gunner (seat 3), or null. */
    public LivingEntity gunner() { return gun && occupant(GUNNER) instanceof LivingEntity le ? le : null; }

    /** The gun's yaw relative to the hull (degrees, 0 = forward, + = toward the right): the gunner's, else the synced one. */
    public float gunYawRel() {
        LivingEntity g = gunner();
        return g != null ? Mth.wrapDegrees(g.getYRot() - getYRot()) : entityData.get(DATA_GUN_YAW);
    }

    /** The gun's pitch (Minecraft xRot: negative = up), clamped to the mount. */
    public float gunPitch() {
        LivingEntity g = gunner();
        return clampPitch(g != null ? g.getXRot() : entityData.get(DATA_GUN_PITCH));
    }

    public static float clampPitch(float xRot) { return Mth.clamp(xRot, -GUN_UP, GUN_DOWN); }

    @Override public boolean isGunSeat(Entity e) { return gun && seatOf(e) == GUNNER; }
    @Override public String gunName(Entity e) { return "Humvee gun"; }

    /** Seats whose gun fired in the last 3 ticks (bit 3 = the roof gun). */
    public int firingShown() { return entityData.get(DATA_FIRING); }

    @Override
    public Vec3 doorGunFire(Entity gunner, Vec3 target, boolean fire) {
        if (!gun || seatOf(gunner) != GUNNER) return null;
        Vec3 centre = meshToWorld(0, PIVOT_Y, RING_Z);
        Vec3 to = target.subtract(centre);
        double h = to.horizontalDistance();
        if (h < 1.0) return null;
        double pitchUp = Math.toDegrees(Math.atan2(to.y, h));
        if (pitchUp > GUN_UP || pitchUp < -GUN_DOWN) return null;
        float worldYaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        double[] p = gunPivotMesh(Mth.wrapDegrees(worldYaw - getYRot()));
        Vec3 pivot = meshToWorld(p[0], p[1], p[2]);
        if (fire) {
            aiShots++;
            entityData.set(DATA_FIRING, 1 << GUNNER);
            firingAt = tickCount;
        }
        return pivot.add(0, 0.15, 0);   // Shooting draws the flash and tracer 1.2 along (the muzzle) and 0.15 down
    }

    @Override
    public Vec3[] playerGun(Player p) {
        if (!gun || seatOf(p) != GUNNER) return null;
        float rel = Mth.wrapDegrees(p.getYRot() - getYRot());
        double[] pm = gunPivotMesh(rel);
        Vec3 pivot = meshToWorld(pm[0], pm[1], pm[2]);
        Vec3 aim = p.getEyePosition().add(p.getLookAngle().scale(PLAYER_GUN_RANGE));
        Vec3 dir = aim.subtract(pivot).normalize();
        float pitch = clampPitch(p.getXRot());
        if (Math.abs(pitch - p.getXRot()) > 0.01f) dir = Vec3.directionFromRotation(pitch, p.getYRot());
        playerShots++;
        entityData.set(DATA_FIRING, 1 << GUNNER);
        firingAt = tickCount;
        return new Vec3[]{pivot.add(0, 0.15, 0), dir};
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        super.positionRider(passenger, move);
        if (gun && seatOf(passenger) == GUNNER && passenger instanceof LivingEntity le && !(passenger instanceof Player)) {
            // a soldier gunner faces his gun's way (set by his aim); not fighting, the gun swings slowly back to the front
            float yaw = le.getYRot();
            if (le instanceof Soldier so && !so.aiming()) yaw += Mth.clamp(Mth.wrapDegrees(getYRot() - yaw), -4f, 4f);
            le.setYRot(yaw); le.setYBodyRot(yaw); le.setYHeadRot(yaw);
            float px = le.getXRot();
            if (le instanceof Soldier so2 && !so2.aiming()) px += Mth.clamp(2f - px, -3f, 3f);
            le.setXRot(clampPitch(px));
        }
    }

    @Override
    protected void faceSeat(LivingEntity le, int s) {
        if (gun && s == GUNNER) return;   // the gunner turns with his gun (above)
        super.faceSeat(le, s);
    }

    // ------------------------------------------------------------------ tick
    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (entityData.get(DATA_PAINT) < 0) setPaint(getRandom().nextInt(2));
            if (gun) {
                LivingEntity g = gunner();
                if (g != null) {
                    entityData.set(DATA_GUN_YAW, Mth.wrapDegrees(g.getYRot() - getYRot()));
                    entityData.set(DATA_GUN_PITCH, clampPitch(g.getXRot()));
                }
                if (tickCount - firingAt > 3 && entityData.get(DATA_FIRING) != 0) entityData.set(DATA_FIRING, 0);
            }
        } else if (gun) {
            spinO = spin;
            float full = Soldier.SPIN_FULL;
            if (firingShown() != 0) spinSpeed = Math.min(full, spinSpeed + full / 6f);
            else spinSpeed = Math.max(0f, spinSpeed - full / 15f);
            spin += spinSpeed;
            if (spin > Math.PI * 200) { spin -= (float) (Math.PI * 200); spinO -= (float) (Math.PI * 200); }
        }
    }

    // ------------------------------------------------------------------ saving
    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("HumveePaint", entityData.get(DATA_PAINT));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(DATA_PAINT, (byte) Mth.clamp(in.getIntOr("HumveePaint", -1), -1, 1));
    }

    // ------------------------------------------------------------------ the API for the base, the war manager and the radio
    /**
     * A Humvee at pos facing yaw, paint -1 = random. gun: a GUNNER soldier at the gun; riders: that many riflemen in the
     * other seats (never the driver's seat). Returns the Humvee (null if it could not be made).
     */
    public static Humvee spawn(ServerLevel level, Vec3 pos, float yaw, boolean gun, int paint, boolean gunner, int riders) {
        EntityType<Humvee> t = gun ? ModEntities.HUMVEE_GUN : ModEntities.HUMVEE_TROOP;
        Humvee h = t.create(level, EntitySpawnReason.COMMAND);
        if (h == null) return null;
        h.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        h.setYHeadRot(yaw); h.setYBodyRot(yaw);
        if (paint >= 0) h.setPaint(paint);
        level.addFreshEntity(h);
        List<Soldier> crew = new ArrayList<>();
        if (gun && gunner) {
            Soldier g = Soldier.spawn(level, pos, Soldier.Kind.GUNNER, BlockPos.containing(pos));
            if (g != null) { g.aircrewHelmet(); h.board(g, GUNNER); }
        }
        for (int i = 0; i < riders; i++) {
            Soldier s = Soldier.spawn(level, pos.add(0, 0, 0), Soldier.Kind.RIFLEMAN, BlockPos.containing(pos));
            if (s != null) crew.add(s);
        }
        for (Soldier s : crew) {
            int seat = gun ? h.firstFree(1, 2) : h.firstFree(2, 3, 4, 5, 1);
            if (seat < 0 || !h.board(s, seat)) s.discard();
        }
        return h;
    }
}
