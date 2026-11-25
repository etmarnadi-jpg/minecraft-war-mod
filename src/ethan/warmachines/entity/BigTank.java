package ethan.warmachines.entity;

import ethan.warmachines.Inside;
import ethan.warmachines.ModItems;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Shooting;
import ethan.warmachines.Side;
import ethan.warmachines.War;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/**
 * The big tank (war phase 4, rebuilt as a walk-in land ship in phase 8C, SPEC-04B). About 14 wide, 28 long and 8 tall
 * (the turret on top): a lower hull on two long tracks, and above the deck (y 3) a crew hall 12.6 wide, 5 tall and 27
 * long whose walls and roof are one clear glass band all round (thin frame bars only), so the crew and the player see out
 * on every side. The front half is the crew deck (driver and co-driver at the front with their levers, the turret basket
 * in the middle with the gunner, the loader and the raised commander, four pintle machine guns at the glass, a medical
 * corner, an ammunition rack, a map table); the back half is a vehicle bay (a pit between two side galleries) for two small
 * tanks with a ramp that drops at the back. The hitbox is a 12 x 12 square 8 tall (the game only has square boxes); the
 * body overhangs it 8 blocks ahead and behind.
 *
 * <p>The player walks inside it standing still and driving (Inside, client/InsideTank: carried in the tank's own frame).
 * Riders sit in numbered seats (0 driver, 1 co-driver, 2 turret gunner, 3 commander, 4 loader, 5..8 machine guns,
 * 9 medic, 10..11 the bay's two small tanks). The crew really work it: the soldier in seat 0 drives (the autopilot is his
 * hands on the levers), the gunner turns the turret and fires the cannon, the loader loads each shell, the machine gunners
 * fire out of the glass ports.
 *
 * <p>Health: the game caps any creature at 1024 health, so the big tank has 1000 and every hit counts a third (3000 HP).
 *
 * <p>Mesh space (shared with client/BigTankMesh): blocks, +x right, +y up, -z front, 0 = the ground under the middle.
 */
public class BigTank extends Tank implements GunMount {
    public static final float HEALTH = 1000f, HP_SCALE = 3f, MAX_HP = HEALTH * HP_SCALE;

    // ------------------------------------------------------------------ the shape (mesh space)
    /** Outer hull: half width, nose and tail. */
    public static final float HALF_X = 7.0f, NOSE_Z = -14.0f, TAIL_Z = 14.6f;
    /** The glass band: side walls at x = +-GLASS_X, front at GLASS_FRONT, back (over the ramp) at GLASS_REAR. */
    public static final float GLASS_X = 6.6f, GLASS_FRONT = -13.6f, GLASS_REAR = 14.4f;
    /** The deck floor, the top of the armoured sill (where the glass starts), the ceiling (the glass roof). */
    public static final float DECK_Y = 3.0f, SILL_Y = 3.5f, CEIL_Y = 8.0f, ROOF_Y = 8.12f;
    /** The vehicle bay: a pit |x| < BAY_X with its floor at BAY_Y from the stairs (STAIR_Z0..STAIR_Z1) to the hinge. */
    public static final float BAY_X = 2.8f, BAY_Y = 0.9f, STAIR_Z0 = -0.5f, STAIR_Z1 = 2.5f, HINGE_Z = 14.4f;
    /** The ramp: hinged at (BAY_Y, HINGE_Z), RAMP_LEN long; down it lies at RAMP_ANGLE with its end on the ground. */
    public static final float RAMP_LEN = 3.7f;
    public static final float RAMP_ANGLE = (float) Math.toDegrees(Math.asin(BAY_Y / RAMP_LEN));
    public static final float RAMP_END_Z = HINGE_Z + RAMP_LEN * (float) Math.cos(Math.toRadians(RAMP_ANGLE));
    /** The ramp closed: it stands up to this height. */
    public static final float RAMP_TOP_Y = BAY_Y + RAMP_LEN;
    /** The turret turns about (0, *, TURRET_Z); the barrel pitches about the trunnions and ends at BARREL_END_Z. */
    public static final float TURRET_Z = -4.0f, TRUNNION_Y = 9.1f, TRUNNION_Z = -7.3f, BARREL_END_Z = -18.8f;
    /** The rocket pods on the turret sides (right pod; the left one mirrored). */
    public static final float POD_X = 3.6f, POD_Y = 9.25f, POD_Z = -3.8f;
    /** The nose-up tilt turns the model about this line (near the back bottom edge). */
    public static final float PIVOT_Z = 14.0f;
    public static final float MIN_ELEV = -8f, MAX_ELEV = 22f;
    /** At most this much nose-up tilt while climbing (a 28-block body). */
    public static final float BIG_TILT = 15f;

    // ------------------------------------------------------------------ the seats
    public static final int DRIVER = 0, CODRIVER = 1, GUNNER = 2, COMMANDER = 3, LOADER = 4, MG_FIRST = 5, MG_LAST = 8,
            MEDIC = 9, BAY_FIRST = 10, SEAT_COUNT = 12;
    /** Seats a player may take with a right-click or B. */
    public static final int[] PLAYER_SEATS = {CODRIVER, 5, 6, 7, 8};   // never the driver (Ethan, 15 Oct)
    /** Feet of the fixed seats (mesh); the gunner and loader ride the turret basket (basketFeet), the gunners sit behind their gun. */
    public static final double[] DRIVER_FEET = {0, DECK_Y, -11.55}, CODRIVER_FEET = {2.4, DECK_Y, -11.55},
            COMMANDER_FEET = {0, DECK_Y + 0.95, TURRET_Z + 1.85}, MEDIC_FEET = {-4.05, DECK_Y, -11.3};
    /** The basket seats relative to the turret axis before it turns: the gunner left of the trunk, the loader right of it. */
    public static final double[] GUNNER_REL = {-1.2, 0, 0.2}, LOADER_REL = {1.3, 0, 0.3};
    /** Where the loader puts the shell: the breech on the trunk (relative to the turret axis, before it turns). */
    public static final double[] BREECH_REL = {0.45, DECK_Y + 1.25, -0.15};
    /** The driver's two steering levers: pivots on the floor (mesh) and their length. */
    public static final double LEVER_X = 0.42, LEVER_Y = DECK_Y + 0.12, LEVER_Z = -12.0, LEVER_LEN = 0.78;
    /** The four pintle machine guns (pivot = the pintle top): front pair on the deck, back pair on the bay galleries. */
    public static final double[][] MG_PIVOT = {{-6.05, DECK_Y + 1.004, -8.3}, {6.05, DECK_Y + 1.004, -8.3},
            {-6.05, DECK_Y + 1.004, 6.6}, {6.05, DECK_Y + 1.004, 6.6}};
    public static final double GUNNER_BACK = Helicopter.GUNNER_BACK;
    /** Gun arcs either side of straight out, and down / up (degrees). */
    public static final float MG_ARC = 80f, MG_DOWN = 60f, MG_UP = 30f;
    public static final double MG_RANGE = 80.0, MG_SHOT = 100.0;
    /** The two bay slots: centre of each small tank (mesh). */
    public static final double[][] SLOT = {{0, BAY_Y, 5.6}, {0, BAY_Y, 11.4}};
    /** The medical corner (heal zone centre, radius) and the ammunition rack (centre, radius) on the deck. */
    public static final double MED_X = -5.0, MED_Z = -11.4, MED_R = 2.6, RACK_X = 5.75, RACK_Z = -5.5, RACK_R = 2.1;

    // ------------------------------------------------------------------ synced data
    private static final EntityDataAccessor<Integer> DATA_SHOTS = SynchedEntityData.defineId(BigTank.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_BIG_SEATS = SynchedEntityData.defineId(BigTank.class, EntityDataSerializers.STRING);
    /** Turret angle from the hull (degrees, + = right) and gun elevation, set by the server (the AI gunner, a player driver). */
    private static final EntityDataAccessor<Float> DATA_TURRET = SynchedEntityData.defineId(BigTank.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ELEV = SynchedEntityData.defineId(BigTank.class, EntityDataSerializers.FLOAT);
    /** The ramp wanted down (1) or up (0); seat firing bits (machine guns) ; medic at work. */
    private static final EntityDataAccessor<Byte> DATA_RAMP = SynchedEntityData.defineId(BigTank.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_FIRING = SynchedEntityData.defineId(BigTank.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_MEDIC = SynchedEntityData.defineId(BigTank.class, EntityDataSerializers.BYTE);

    private final SeatTable seats = new SeatTable(this, SEAT_COUNT, DATA_BIG_SEATS);

    // ------------------------------------------------------------------ self-test counters
    public static int bulletsStopped, sparks;
    public static Vec3 lastSpark;
    public static int mgShots, cannonByCrew, loads, docks, launches, ejected;
    /** Set by the client: true when this tank must not be picked by the local player's crosshair (he is inside it). */
    public static Predicate<BigTank> hideFromLocalPick;

    // ------------------------------------------------------------------ client drawing state
    public float treadL, treadR, treadLO, treadRO;
    public float turretRel, turretRelO, gunElev, gunElevO;
    public float recoil, recoilO;
    /** The ramp: 0 = closed (standing up), 1 = down on the ground (both sides animate it the same way). */
    public float rampT, rampTO;
    /** The driver's levers (-1 back .. 1 forward), smoothed, and the loader's arm (0..1 through one load), client. */
    public float leverL, leverR, leverLO, leverRO, loadT, loadTO;
    /** The hand wheels' turn (degrees, follows the turret). */
    public float wheelSpin, wheelSpinO;
    private int shotsSeen = -1;

    // ------------------------------------------------------------------ server state
    private Entity gunTarget;
    private int gunTargetAt;
    private Vec3 driveTarget;
    private int driveUntil;
    private int rampHoldUntil;
    private int firingAt = -100;
    /** The bay jobs: a small tank being sent out or called back (server). */
    private Tank launching, recalling;
    private Vec3 launchTo;
    private int jobUntil, recallStage;

    public BigTank(EntityType<? extends BigTank> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.CAMERA_DISTANCE, 26.0)   // third person: the camera sits behind the whole 28-block tank
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SHOTS, 0);
        builder.define(DATA_BIG_SEATS, "");
        builder.define(DATA_TURRET, 0f);
        builder.define(DATA_ELEV, 0f);
        builder.define(DATA_RAMP, (byte) 0);
        builder.define(DATA_FIRING, 0);
        builder.define(DATA_MEDIC, (byte) 0);
    }

    // ------------------------------------------------------------------ the numbers (SPEC-00 table, SPEC-04)
    @Override protected float topSpeed() { return 0.30f; }
    @Override protected float turnPerTick() { return 2.2f; }
    @Override protected int seats() { return SEAT_COUNT; }
    @Override protected Item dropItem() { return ModItems.BIG_TANK; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.1 ? 40f : 0f; }
    @Override protected float deathBlast() { return 8f; }
    @Override public int maxClimb() { return 9; }
    @Override protected double climbLift() { return 0.25; }
    @Override protected float maxTilt() { return BIG_TILT; }

    @Override protected float bulletScale() { return 0f; }
    @Override protected float explosionScale() { return 0.25f; }
    @Override protected float golemScale() { return 0.3f; }
    @Override protected float otherScale() { return 0.2f; }

    @Override public float cannonPower() { return 16f; }
    @Override public int cannonExtraBlasts() { return 3; }
    @Override public float cannonExtraPower() { return 7f; }
    @Override public float cannonDirect() { return 100f; }
    @Override public int cannonCooldown() { return 36; }
    @Override protected double cannonExtraRadius() { return 7.0; }
    @Override public int rocketSalvo() { return 4; }
    @Override public int rocketCooldown() { return 60; }
    @Override public float rocketDirect() { return 25f; }
    @Override public float rocketPower() { return 5f; }
    @Override protected double gunHeight() { return TRUNNION_Y; }

    /** Health on the 3000 scale (what the spec calls HP). */
    public float hp() { return getHealth() * HP_SCALE; }

    // ------------------------------------------------------------------ the frame: mesh space <-> world
    /** A mesh point to the world for a given pose (yaw and nose-up tilt about PIVOT_Z), written into out[0..2]. */
    public static void toWorld(double px, double py, double pz, float yaw, float tilt, double mx, double my, double mz, double[] out) {
        double t = Math.toRadians(tilt), c = Math.cos(t), s = Math.sin(t);
        double dz = mz - PIVOT_Z;
        double y = my * c - dz * s, z = PIVOT_Z + dz * c + my * s;
        // mesh (+x right, -z front) to the entity's frame (+x left, +z front), then turned with the hull
        double ex = -mx, ez = -z;
        double a = -yaw * Mth.DEG_TO_RAD, ca = Math.cos(a), sa = Math.sin(a);
        out[0] = px + ex * ca + ez * sa;
        out[1] = py + y;
        out[2] = pz - ex * sa + ez * ca;
    }

    /** A world point to mesh space for a given pose (the inverse of toWorld), into out[0..2]. */
    public static void toMesh(double px, double py, double pz, float yaw, float tilt, double wx, double wy, double wz, double[] out) {
        double dx = wx - px, dy = wy - py, dzw = wz - pz;
        double a = yaw * Mth.DEG_TO_RAD, ca = Math.cos(a), sa = Math.sin(a);
        double ex = dx * ca + dzw * sa, ez = -dx * sa + dzw * ca;
        double mx = -ex, y1 = dy, z1 = -ez;
        double t = Math.toRadians(tilt), c = Math.cos(t), s = Math.sin(t);
        double d1 = z1 - PIVOT_Z;
        out[0] = mx;
        out[1] = y1 * c + d1 * s;
        out[2] = PIVOT_Z - y1 * s + d1 * c;
    }

    /** A mesh point to the world (current pose, with the tilt). */
    public Vec3 meshToWorld(Vec3 m) { return meshToWorld(m.x, m.y, m.z); }

    public Vec3 meshToWorld(double mx, double my, double mz) {
        double[] o = new double[3];
        toWorld(getX(), getY(), getZ(), getYRot(), tilt, mx, my, mz, o);
        return new Vec3(o[0], o[1], o[2]);
    }

    /** A world point in mesh space (current pose). */
    public Vec3 worldToMesh(Vec3 w) {
        double[] o = new double[3];
        toMesh(getX(), getY(), getZ(), getYRot(), tilt, w.x, w.y, w.z, o);
        return new Vec3(o[0], o[1], o[2]);
    }

    /** A mesh direction in the world (yaw only). */
    public Vec3 meshDir(double x, double y, double z) {
        return new Vec3(-x, y, -z).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    /** The world yaw of a mesh direction (degrees, Minecraft yaw). */
    public float meshYawToWorld(double x, double z) { return getYRot() + (float) Math.toDegrees(Math.atan2(x, -z)); }

    // ------------------------------------------------------------------ the inside: floor, walls, things to walk round
    /** The ramp's surface height at mesh z while it is down (rampT = 1); NaN off the ramp. */
    public static double rampY(double z) {
        if (z < HINGE_Z || z > RAMP_END_Z + 0.05) return Double.NaN;
        return BAY_Y - (z - HINGE_Z) * Math.tan(Math.toRadians(RAMP_ANGLE));
    }

    /**
     * The floor under a person standing at mesh (x, z), or NaN if that spot is not walkable inside (outside the walls, in
     * a piece of furniture). rampDown: the ramp lies on the ground.
     */
    public static double floorAt(double x, double z, boolean rampDown) {
        final double R = 0.3;   // the person's half width
        if (Math.abs(x) <= BAY_X - R && z > HINGE_Z - R) {
            // the back of the bay and the ramp: open only while the ramp is down
            if (!rampDown) return Double.NaN;
            return z > HINGE_Z ? rampY(z) : BAY_Y;
        }
        if (Math.abs(x) > GLASS_X - 0.08 - R || z < GLASS_FRONT + 0.08 + R || z > HINGE_Z - R) return Double.NaN;
        if (blocked(x, z, R)) return Double.NaN;
        if (Math.abs(x) < BAY_X && z > STAIR_Z0) {
            if (z >= STAIR_Z1) return BAY_Y;
            // the stairs: 7 steps down from the deck (drawn as steps, walked as a slope)
            return DECK_Y - (z - STAIR_Z0) / (STAIR_Z1 - STAIR_Z0) * (DECK_Y - BAY_Y);
        }
        return DECK_Y;
    }

    /** Furniture and machines a person cannot walk into (circles and boxes in the x-z plane, mesh). */
    static boolean blocked(double x, double z, double r) {
        // the turret basket round the trunk (the gunner's and the loader's places turn with it)
        if (sq(x) + sq(z - TURRET_Z) < sq(1.75 + r)) return true;
        // the commander's raised seat behind it
        if (inBox(x, z, r, -0.65, TURRET_Z + 1.3, 0.65, TURRET_Z + 2.4)) return true;
        // the driver's seat and levers, the dashboard across the front, the co-driver's seat
        if (inBox(x, z, r, -0.75, -12.6, 0.75, -11.0)) return true;
        if (inBox(x, z, r, -3.4, GLASS_FRONT, 3.4, -12.55)) return true;
        if (inBox(x, z, r, 1.85, -12.2, 2.95, -11.0)) return true;
        // the medical bed and its cabinet, the ammunition rack, the map table, the radio desk
        if (inBox(x, z, r, -6.6, -12.9, -4.75, -10.1)) return true;
        if (inBox(x, z, r, 5.3, -6.7, 6.6, -4.3)) return true;
        if (inBox(x, z, r, 2.3, -9.0, 3.7, -7.9)) return true;
        if (inBox(x, z, r, 4.4, -13.6, 6.6, -12.3)) return true;
        // the machine guns' seats at the glass
        for (double[] p : MG_PIVOT) if (sq(x - (p[0] - Math.signum(p[0]) * 0.3)) + sq(z - p[2]) < sq(0.6 + r)) return true;
        // the bunks on the left gallery
        if (inBox(x, z, r, -6.6, 2.6, -5.35, 5.8)) return true;
        return false;
    }

    static boolean inBox(double x, double z, double r, double x0, double z0, double x1, double z1) {
        return x > x0 - r && x < x1 + r && z > z0 - r && z < z1 + r;
    }

    static double sq(double a) { return a * a; }

    /** True if a docked small tank stands at this spot of the bay (mesh x, z) for a person of half width r. */
    public boolean dockedAt(double x, double z, double r) {
        for (int i = 0; i < 2; i++) {
            if (seats.occupant(BAY_FIRST + i) == null) continue;
            if (Math.abs(x - SLOT[i][0]) < 1.5 + r && Math.abs(z - SLOT[i][2]) < 2.75 + r) return true;
        }
        return false;
    }

    /** The ramp is down (on the ground), so people and small tanks can use it. */
    public boolean rampDown() { return rampT > 0.95f; }

    // ------------------------------------------------------------------ the cannon fires from the end of the barrel
    @Override
    protected Vec3 cannonBase() {
        return meshToWorld(0, TRUNNION_Y, TURRET_Z);
    }

    @Override
    protected Vec3 muzzleAt(Vec3 base, Vec3 look) {
        // the barrel pivots on trunnions ahead of the turret axis and ends 10.5 beyond them
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1e-6 ? Vec3.ZERO : flat.normalize();
        Vec3 tip = base.add(flat.scale(TURRET_Z - TRUNNION_Z)).add(look.scale(TRUNNION_Z - BARREL_END_Z));
        var hit = level().clip(new ClipContext(base, tip, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS ? tip : hit.getLocation().subtract(look.scale(0.3));
    }

    @Override
    protected Vec3 shellFrom(Vec3 base, Vec3 look, Vec3 muzzle) {
        return base.add(look.scale(1.0));
    }

    @Override
    protected void muzzleEffects(ServerLevel level, Vec3 m, Vec3 look) {
        level.sendParticles(ParticleTypes.EXPLOSION, m.x, m.y, m.z, 2, 0.2, 0.2, 0.2, 0.0);
        level.sendParticles(ParticleTypes.FLAME, m.x, m.y, m.z, 16, 0.25, 0.25, 0.25, 0.08);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, m.x, m.y, m.z, 30, 0.5, 0.4, 0.5, 0.06);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, m.x, m.y, m.z, 6, 0.6, 0.3, 0.6, 0.02);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 4f, 0.45f);
    }

    @Override
    protected void onCannonFired() {
        entityData.set(DATA_SHOTS, entityData.get(DATA_SHOTS) + 1);
        loads++;
    }

    @Override protected int craterR() { return 32; }
    @Override protected int craterDown() { return 18; }
    @Override protected String craterPerf() { return "bigtank-crater"; }

    /** Rockets leave the 2 x 2 tubes of the left and right pods on the turret sides, alternately. */
    @Override
    protected Vec3 rocketFrom(int i, Vec3 base, Vec3 dir, Vec3 right) {
        double side = i % 2 == 0 ? -1 : 1;
        double up = (i / 2) % 2 == 0 ? -0.17 : 0.17;
        Vec3 flat = new Vec3(dir.x, 0, dir.z);
        flat = flat.lengthSqr() < 1e-6 ? Vec3.ZERO : flat.normalize();
        return new Vec3(base.x, getY() + POD_Y + up, base.z).add(right.scale(side * POD_X)).add(flat.scale(TURRET_Z - POD_Z)).add(dir.scale(1.2));
    }

    /** Only the driver (seat 0, a player) fires the cannon and the rockets; the machine gunners fire their own guns. */
    @Override
    public boolean firesCannon(Entity p) {
        return p instanceof Player && seatOf(p) == DRIVER;
    }

    // ------------------------------------------------------------------ bullet-proof
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        long t0 = System.nanoTime();
        try {
            if (Shooting.SHOOTING || source.is(DamageTypeTags.IS_PROJECTILE)) {
                bulletsStopped++;
                Vec3 at = Shooting.SHOOTING && Shooting.lastHitAt != null ? Shooting.lastHitAt
                        : source.getDirectEntity() != null ? source.getDirectEntity().position() : null;
                if (at != null) {
                    sparks++;
                    lastSpark = at;
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 6, 0.05, 0.05, 0.05, 0.25);
                    level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 3, 0.02, 0.02, 0.02, 0.2);
                    if (sparks % 3 == 0)
                        level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.18f, 1.9f);
                }
                return false;
            }
            // nobody inside hurts his own tank (a punch from the deck, a player walking into it)
            Entity by = source.getEntity();
            if (by instanceof Player p && Inside.serverTank(p) == this) return false;
            return super.hurtServer(level, source, amount);
        } finally {
            PerfStats.SERVER.add("bigtank-hit", t0);
        }
    }

    @Override
    protected float damageTakenScale(DamageSource source) {
        return super.damageTakenScale(source) / HP_SCALE;
    }

    /** True if this damage must not reach someone aboard (a rider, a docked small tank): bullets, arrows, blasts, blows from outside. */
    public boolean shields(LivingEntity rider, DamageSource source) {
        if (rider.getVehicle() != this && !(rider.getVehicle() != null && rider.getVehicle().getVehicle() == this)) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (Shooting.SHOOTING || source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION)) return true;
        Entity by = source.getEntity();
        return by != null && by != rider && by.getRootVehicle() != this;
    }

    /** The crush under the tracks never hits people walking inside it. */
    @Override
    protected boolean crushes(LivingEntity e) {
        if (e instanceof Player p && Inside.serverTank(p) == this) return false;
        return !(e.getRootVehicle() == this);
    }

    // ------------------------------------------------------------------ seats
    @Override public int seatNumberOf(Entity e) { return seats.of(e); }
    @Override public int seatOf(Entity e) { return seats.of(e); }
    @Override public int seatCount() { return MG_LAST + 1; }
    /** Who sits in seat s (null = nobody). */
    public Entity occupant(int s) { return seats.occupant(s); }

    public static boolean playerSeat(int s) {
        for (int p : PLAYER_SEATS) if (p == s) return true;
        return false;
    }

    /** A seat a player can take: free, or the driver's seat while a soldier drives and the co-driver's seat is free (he moves over). */
    @Override
    public boolean seatIsFree(int s) {
        if (!playerSeat(s)) return false;
        if (seats.free(s)) return true;
        return s == DRIVER && seats.occupant(DRIVER) instanceof Soldier && seats.free(CODRIVER);
    }

    @Override
    public double[] seatPointMesh(int s) {
        if (s < 0 || s > MG_LAST) return null;
        return feet(s, turretRel);
    }

    /** Feet of a seat (mesh) with the turret at this angle; the machine gunners sit behind their gun's straight-out line. */
    public double[] feet(int s, float turret) {
        switch (s) {
            case DRIVER: return DRIVER_FEET;
            case CODRIVER: return CODRIVER_FEET;
            case COMMANDER: return COMMANDER_FEET;
            case MEDIC: return MEDIC_FEET;
            case GUNNER: return basket(GUNNER_REL, turret);
            case LOADER: return basket(LOADER_REL, turret);
            default:
                if (s >= MG_FIRST && s <= MG_LAST) {
                    double[] p = MG_PIVOT[s - MG_FIRST];
                    return new double[]{p[0] - Math.signum(p[0]) * GUNNER_BACK, DECK_Y, p[2]};
                }
                if (s >= BAY_FIRST && s < SEAT_COUNT) return SLOT[s - BAY_FIRST];
                return DRIVER_FEET;
        }
    }

    /** A point on the turret basket (relative to the turret axis, before it turns) turned with the turret, mesh space. */
    public static double[] basket(double[] rel, float turret) {
        double t = Math.toRadians(turret), c = Math.cos(t), s = Math.sin(t);
        double x = rel[0] * c - rel[2] * s, z = rel[0] * s + rel[2] * c;
        return new double[]{x, rel[1] == 0 ? DECK_Y : rel[1], TURRET_Z + z};
    }

    /** Which seat a newcomer gets (server), -1 = none. */
    public int seatFor(Entity e) {
        if (e instanceof Player) {
            for (int s : PLAYER_SEATS) if (seats.free(s)) return s;
            return -1;
        }
        if (e instanceof Tank && !(e instanceof BigTank)) return firstFree(BAY_FIRST, BAY_FIRST + 1);
        if (e instanceof Soldier so) {
            int k = switch (so.kind()) {
                case GUNNER -> firstFree(5, 7, 6, 8, GUNNER);
                case MEDIC -> firstFree(MEDIC);
                case PISTOLEER -> firstFree(COMMANDER);
                case ENGINEER -> firstFree(LOADER);
                case RIFLEMAN, PARATROOPER, SNIPER -> firstFree(DRIVER, GUNNER, LOADER, COMMANDER);
                default -> -1;
            };
            if (k >= 0) return k;
            return firstFree(5, 7, 6, 8, DRIVER, GUNNER, LOADER, COMMANDER, MEDIC, CODRIVER);
        }
        // any other creature put aboard by a command or a test: a gun seat first, then the crew stations
        if (e instanceof LivingEntity) return firstFree(5, 7, 6, 8, GUNNER, LOADER, COMMANDER, MEDIC, CODRIVER);
        return -1;
    }

    private int firstFree(int... list) {
        for (int s : list) if (seats.free(s)) return s;
        return -1;
    }

    @Override
    public boolean takeSeat(Entity e, int s) {
        if (s < 0) return e.startRiding(this);
        if (e instanceof Player && s == DRIVER && !TEST_PLAYER_MAY_DRIVE) return false;   // Ethan, 15 Oct: he never drives (the self-test's old big tank checks excepted)
        if (!seats.free(s)) return false;
        boolean was = Inside.serverTank(e) == this;
        seats.pending = s;
        boolean ok = e.startRiding(this);
        seats.pending = -1;
        if (ok && was && e instanceof ServerPlayer sp) Inside.leave(sp, false);
        return ok;
    }

    @Override
    public boolean moveSeat(Entity e, int s) {
        if (e instanceof Player && !playerSeat(s)) return false;
        return seats.move(e, s);
    }

    /** B in a seat: the next free player seat. */
    @Override
    public int swapSeat(Player p) {
        int cur = seats.of(p);
        if (cur < 0) return -1;
        int at = 0;
        for (int i = 0; i < PLAYER_SEATS.length; i++) if (PLAYER_SEATS[i] == cur) at = i;
        for (int k = 1; k < PLAYER_SEATS.length; k++) {
            int s = PLAYER_SEATS[(at + k) % PLAYER_SEATS.length];
            if (seats.free(s) && seats.move(p, s)) { seatSwaps++; return s; }
        }
        return -1;
    }

    @Override
    protected boolean canAddPassenger(Entity e) {
        if (level().isClientSide()) return true;
        if (!(e instanceof LivingEntity)) return false;
        if (seats.pending >= 0) return seats.free(seats.pending);
        return seatFor(e) >= 0;
    }

    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (level().isClientSide()) return;
        int s = seats.pending >= 0 ? seats.pending : seatFor(e);
        if (s < 0) s = seats.firstFree();
        if (s >= 0) seats.put(e, s);
    }

    @Override
    protected void removePassenger(Entity e) {
        super.removePassenger(e);
        if (!level().isClientSide()) seats.removed(e);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_BIG_SEATS.equals(key) && level().isClientSide()) seats.read(entityData);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return seats.occupant(DRIVER) instanceof Player p ? p : null;
    }

    /** The soldier at the controls (seat 0), or null. */
    @Override public Entity driverOccupant() { return seats.occupant(DRIVER); }

    public Soldier aiDriver() { return seats.occupant(DRIVER) instanceof Soldier s && s.isAlive() ? s : null; }

    /** The crosshair finds the whole 28-block body (its box is the middle 12). */
    @Override public double[] pickBody() { return new double[]{HALF_X, CEIL_Y + 0.2, -NOSE_Z, TAIL_Z}; }
    @Override protected double exitHalfWidth() { return HALF_X + 1.2; }
    @Override protected double exitHalfLength() { return -NOSE_Z + 1.5; }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        int s = seats.of(passenger);
        if (s < 0) { super.positionRider(passenger, move); return; }
        double[] f;
        float yaw;
        if (s >= MG_FIRST && s <= MG_LAST) {
            float want = passenger.getYRot();
            if (passenger instanceof Soldier so && !so.aiming())
                want = passenger.getYRot() + Mth.clamp(Mth.wrapDegrees(gunOutYaw(s) - passenger.getYRot()), -4f, 4f);
            yaw = clampGunYaw(s, want);
            f = gunnerFeet(s, yaw);
        } else if (s >= BAY_FIRST) {
            f = SLOT[s - BAY_FIRST];
            yaw = getYRot() + 180f;   // docked facing the ramp, ready to drive out
        } else {
            f = feet(s, turretRel);
            yaw = seatYaw(s);
        }
        Vec3 w = meshToWorld(f[0], f[1], f[2]);
        move.accept(passenger, w.x, w.y, w.z);
        if (passenger instanceof Tank t) {
            t.setYRot(yaw); t.yRotO = yaw; t.setYBodyRot(yaw); t.setYHeadRot(yaw); t.setXRot(0f);
            return;
        }
        if (!(passenger instanceof Player) && passenger instanceof LivingEntity le) {
            if (s >= MG_FIRST && s <= MG_LAST) {
                le.setYRot(yaw); le.setYBodyRot(yaw); le.setYHeadRot(yaw);
                float px = le.getXRot();
                if (passenger instanceof Soldier so2 && !so2.aiming()) px += Mth.clamp(5f - px, -3f, 3f);
                le.setXRot(clampGunPitch(s, px));
            } else {
                le.setYRot(yaw); le.setYBodyRot(yaw);
                float head = yaw;
                if (s == COMMANDER) {
                    // the commander scans with his binoculars: toward the gunner's target, or slowly side to side
                    head = gunTargetYawOr(yaw + 35f * Mth.sin(tickCount * 0.025f));
                    head = yaw + Mth.clamp(Mth.wrapDegrees(head - yaw), -100f, 100f);
                    le.setXRot(-2f);
                } else if (s == DRIVER || s == CODRIVER) {
                    le.setXRot(4f);
                } else if (s == GUNNER) {
                    le.setXRot(-gunElev * 0.5f);
                } else if (s == LOADER) {
                    le.setXRot(18f);
                } else if (s == MEDIC) {
                    le.setXRot(20f);
                }
                le.setYHeadRot(head);
            }
        }
    }

    /** Which way a crew member faces (world yaw). */
    public float seatYaw(int s) {
        return switch (s) {
            case GUNNER -> getYRot() + turretRel;
            case LOADER -> {
                double[] b = basket(BREECH_REL, turretRel), l = basket(LOADER_REL, turretRel);
                yield meshYawToWorld(b[0] - l[0], b[2] - l[2]);
            }
            case MEDIC -> getYRot() - 90f;
            default -> getYRot();
        };
    }

    private float gunTargetYawOr(float fallback) {
        if (level().isClientSide()) return getYRot() + turretRel + Mth.sin(tickCount * 0.02f) * 6f;
        if (gunTarget == null || !gunTarget.isAlive()) return fallback;
        Vec3 d = gunTarget.position().subtract(position());
        return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        int s = seats.of(passenger);
        if (s < 0) return super.getPassengerRidingPosition(passenger);
        double[] f = s >= MG_FIRST && s <= MG_LAST ? gunnerFeet(s, clampGunYaw(s, passenger.getYRot())) : s >= BAY_FIRST ? SLOT[s - BAY_FIRST] : feet(s, turretRel);
        return meshToWorld(f[0], f[1] + 0.62, f[2]);
    }

    /** A sealed hull: nobody is thrown out under water. */
    @Override
    public boolean dismountsUnderwater() { return false; }

    /**
     * Getting up from a seat (Shift): a player stands up on the deck beside his seat and walks inside; a soldier the
     * same (he stands outside: soldiers leave by the ramp). A docked small tank rolls out of its slot (launchTank).
     */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        int s = seats.of(passenger);
        if (passenger instanceof ServerPlayer sp && s >= 0 && s < BAY_FIRST && isAlive() && !isRemoved()) {
            double[] f = feet(s, turretRel);
            double[] stand = standSpot(f[0], f[2]);
            Vec3 w = meshToWorld(stand[0], stand[1], stand[2]);
            Inside.enter(sp, this, stand[0], stand[1], stand[2]);
            return w;
        }
        if (passenger instanceof Tank && s >= BAY_FIRST) {
            double[] f = SLOT[s - BAY_FIRST];
            return meshToWorld(f[0], f[1], f[2]);
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    /** The nearest free spot to stand on the deck near mesh (x, z): {x, floor, z}. */
    public double[] standSpot(double x, double z) {
        for (double r = 0.8; r < 4.0; r += 0.4)
            for (int k = 0; k < 16; k++) {
                double a = Math.PI * 2 * k / 16;
                double px = x + Math.cos(a) * r, pz = z + Math.sin(a) * r;
                double fl = floorAt(px, pz, rampDown());
                if (!Double.isNaN(fl) && !dockedAt(px, pz, 0.3) && Math.abs(fl - DECK_Y) < 0.01) return new double[]{px, fl, pz};
            }
        return new double[]{3.5, DECK_Y, -1.5};
    }

    @Override
    public boolean isPickable() {
        if (!super.isPickable()) return false;
        return !(level().isClientSide() && hideFromLocalPick != null && hideFromLocalPick.test(this));
    }

    // ------------------------------------------------------------------ right-click: walk in, sit down, pack it up
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            if (level().isClientSide()) return InteractionResult.SUCCESS;
            if (playersAboard() == 0) {
                pack((ServerPlayer) player);
                return InteractionResult.SUCCESS;
            }
            player.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Someone is aboard: it cannot be packed up"));
            return InteractionResult.SUCCESS;
        }
        if (player.getVehicle() == this) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        ServerPlayer sp = (ServerPlayer) player;
        if (Inside.serverTank(sp) == this) {
            // walking inside: right-click a seat to sit in it
            ensureAiDriver();   // phase 11F: the driver's seat is always an AI soldier's (Ethan, 15 Oct: he never drives)
            int s = pickSeat(player);
            if (s >= 0 && !playerSeat(s)) s = firstFree(PLAYER_SEATS);   // he looked at a crew seat: the nearest one of his instead
            if (s >= 0 && takeSeat(player, s)) { seatPicks++; return InteractionResult.SUCCESS; }
            return InteractionResult.PASS;
        }
        // from outside: in through the side hatch onto the deck
        double[] at = standSpot(3.6, -1.6);
        Vec3 w = meshToWorld(at[0], at[1], at[2]);
        sp.teleportTo(w.x, w.y, w.z);
        Inside.enter(sp, this, at[0], at[1], at[2]);
        ensureAiDriver();   // phase 14: walking in, he finds an AI soldier at the controls (he never drives), so it can drive him
        sp.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Inside the big tank: right-click a seat to sit, B: the driver drives where you look"));
        return InteractionResult.SUCCESS;
    }

    /** Players riding in it, walking in it, or driving a docked small tank. */
    public int playersAboard() {
        int n = Inside.countIn(this);
        for (Entity e : getIndirectPassengers()) if (e instanceof Player) n++;
        return n;
    }

    /** Shift+right-click with nobody aboard: into the inventory; the crew go home with it, docked small tanks come out as items. */
    private void pack(ServerPlayer p) {
        ServerLevel sl = (ServerLevel) level();
        for (Entity e : List.copyOf(getPassengers())) {
            if (e instanceof Tank t && !(e instanceof BigTank)) {
                e.stopRiding();
                ItemStack st = new ItemStack(ModItems.TANK);
                if (!p.getInventory().add(st) && !st.isEmpty()) p.spawnAtLocation(sl, st);
                t.discard();
            } else if (e instanceof Soldier) {
                e.stopRiding();
                e.discard();
            }
        }
        ItemStack st = new ItemStack(ModItems.BIG_TANK);
        if (!p.getInventory().add(st) && !st.isEmpty()) p.spawnAtLocation(sl, st);
        discard();
    }

    // ------------------------------------------------------------------ a fresh tank: the crew and the two small tanks
    /** Puts a full crew (driver, gunner, commander, loader, 4 machine gunners, medic) and 2 small tanks in the bay (server). */
    public void crewUp() {
        if (!(level() instanceof ServerLevel sl)) return;
        Soldier.Kind[] kinds = {Soldier.Kind.RIFLEMAN, Soldier.Kind.RIFLEMAN, Soldier.Kind.PISTOLEER, Soldier.Kind.ENGINEER,
                Soldier.Kind.GUNNER, Soldier.Kind.GUNNER, Soldier.Kind.GUNNER, Soldier.Kind.GUNNER, Soldier.Kind.MEDIC};
        int[] want = {DRIVER, GUNNER, COMMANDER, LOADER, 5, 6, 7, 8, MEDIC};
        for (int i = 0; i < kinds.length; i++) {
            if (!seats.free(want[i])) continue;
            Soldier s = Soldier.spawn(sl, position().add(0, DECK_Y, 0), kinds[i], blockPosition());
            if (s == null) continue;
            if (!takeSeat(s, want[i])) s.discard();
        }
        for (int i = 0; i < 2; i++) {
            if (!seats.free(BAY_FIRST + i)) continue;
            Tank t = ethan.warmachines.ModEntities.TANK.create(sl, net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
            if (t == null) continue;
            Vec3 w = meshToWorld(SLOT[i][0], SLOT[i][1], SLOT[i][2]);
            t.snapTo(w.x, w.y, w.z, getYRot() + 180f, 0f);
            sl.addFreshEntity(t);
            if (!takeSeat(t, BAY_FIRST + i)) t.discard();
        }
    }

    // ------------------------------------------------------------------ the machine guns (GunMount)
    @Override public boolean isGunSeat(Entity e) { int s = seats.of(e); return s >= MG_FIRST && s <= MG_LAST; }
    @Override public boolean isDriverSeat(Entity e) { return seats.of(e) == DRIVER; }
    @Override public String gunName(Entity e) { return "Machine gun"; }

    public double[] gunPivot(int s) { return s >= MG_FIRST && s <= MG_LAST ? MG_PIVOT[s - MG_FIRST] : null; }

    /** The world yaw of a gun seat's straight-out direction. */
    public float gunOutYaw(int s) {
        double[] p = gunPivot(s);
        return meshYawToWorld(Math.signum(p[0]), 0);
    }

    public float clampGunYaw(int s, float worldYaw) {
        float out = gunOutYaw(s);
        return out + Mth.clamp(Mth.wrapDegrees(worldYaw - out), -MG_ARC, MG_ARC);
    }

    public float clampGunPitch(int s, float xRot) { return Mth.clamp(xRot, -MG_UP, MG_DOWN); }

    /** The gunner's feet (mesh) for his gun turned to this world yaw: behind the pintle along the aim. */
    public double[] gunnerFeet(int s, float gunWorldYaw) {
        double[] p = gunPivot(s);
        float rel = (gunWorldYaw - getYRot()) * Mth.DEG_TO_RAD;
        double dx = Math.sin(rel), dz = -Math.cos(rel);
        return new double[]{p[0] - dx * GUNNER_BACK, DECK_Y, p[2] - dz * GUNNER_BACK};
    }

    @Override
    public Vec3 doorGunFire(Entity gunner, Vec3 target, boolean fire) {
        int s = seats.of(gunner);
        if (s < MG_FIRST || s > MG_LAST) return null;
        double[] p = gunPivot(s);
        Vec3 pivot = meshToWorld(p[0], p[1], p[2]);
        Vec3 to = target.subtract(pivot);
        double len = to.length();
        if (len < 1.5) return null;
        Vec3 dir = to.scale(1 / len);
        Vec3 out = meshDir(Math.signum(p[0]), 0, 0);
        double h = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        if (h < 1e-4 || (dir.x * out.x + dir.z * out.z) / h < Math.cos(Math.toRadians(MG_ARC))) return null;
        double pitchDown = Math.toDegrees(Math.atan2(-dir.y, h));
        if (pitchDown > MG_DOWN || pitchDown < -MG_UP) return null;
        if (fire) {
            mgShots++;
            entityData.set(DATA_FIRING, entityData.get(DATA_FIRING) | (1 << s));
            firingAt = tickCount;
        }
        return pivot.add(0, 0.15, 0);
    }

    @Override
    public Vec3[] playerGun(Player pl) {
        int s = seats.of(pl);
        if (s < MG_FIRST || s > MG_LAST) return null;
        double[] piv = gunPivot(s);
        Vec3 pivot = meshToWorld(piv[0], piv[1], piv[2]);
        float yaw = clampGunYaw(s, pl.getYRot()), pitch = clampGunPitch(s, pl.getXRot());
        Vec3 aim = pl.getEyePosition().add(pl.getLookAngle().scale(MG_SHOT));
        Vec3 dir = aim.subtract(pivot).normalize();
        if (doorGunFire(pl, aim, false) == null) dir = Vec3.directionFromRotation(pitch, yaw);
        entityData.set(DATA_FIRING, entityData.get(DATA_FIRING) | (1 << s));
        firingAt = tickCount;
        return new Vec3[]{pivot.add(0, 0.15, 0), dir};
    }

    /** Seats whose gun fired in the last 3 ticks (bit per seat). */
    public int firingShown() { return entityData.get(DATA_FIRING); }

    /** The way the gun at seat s points (world yaw, pitch) for drawing. */
    public float drawGunYaw(int s, float partial) {
        Entity e = seats.occupant(s);
        if (e instanceof Player p) return clampGunYaw(s, p.getViewYRot(partial));
        if (e instanceof LivingEntity le) return clampGunYaw(s, le.getYRot());
        return gunOutYaw(s);
    }

    public float drawGunPitch(int s, float partial) {
        Entity e = seats.occupant(s);
        if (e instanceof Player p) return clampGunPitch(s, p.getViewXRot(partial));
        if (e instanceof LivingEntity le) return clampGunPitch(s, le.getXRot());
        return 5f;
    }

    /**
     * Older hook (SPEC-04): a crew member may fire through the glass at a target. Machine gunners fire from their gun's
     * muzzle (doorGunFire); the other stations do not fire small arms. Kept for phase 9-11 callers.
     */
    public Vec3 crewFire(LivingEntity crew, Vec3 target) {
        return isGunSeat(crew) ? doorGunFire(crew, target, false) : null;
    }

    /** The medic is working on a hurt player in the medical corner (synced; the client poses him). */
    public boolean medicBusy() { return entityData.get(DATA_MEDIC) != 0; }

    public void setMedicBusy(boolean on) {
        if ((entityData.get(DATA_MEDIC) != 0) != on) entityData.set(DATA_MEDIC, (byte) (on ? 1 : 0));
    }

    // ------------------------------------------------------------------ the ramp
    /** Server: ramp down (true) or up; it stays where it is put for at least 2 seconds. */
    public void setRamp(boolean down) {
        entityData.set(DATA_RAMP, (byte) (down ? 1 : 0));
        rampHoldUntil = tickCount + 40;
    }

    public boolean rampWanted() { return entityData.get(DATA_RAMP) != 0; }

    // ------------------------------------------------------------------ the bay: send a small tank out, call it back (phase 11)
    /** How many small tanks are docked. */
    public int bayCount() {
        int n = 0;
        for (int i = 0; i < 2; i++) if (seats.occupant(BAY_FIRST + i) != null) n++;
        return n;
    }

    /** The docked small tank in slot i (0, 1), or null. */
    public Tank docked(int i) { return seats.occupant(BAY_FIRST + i) instanceof Tank t ? t : null; }

    /**
     * Phase 11 hook: sends a docked small tank out (server). The ramp drops, the tank rolls down it and drives on 12
     * blocks behind the big tank (its own autopilot), unless a player drives it (then he drives it out himself).
     * False if it is not docked here.
     */
    public boolean launchTank(Tank t) {
        int s = seats.of(t);
        if (s < BAY_FIRST) return false;
        setRamp(true);
        // a tank still rolling out from an earlier launch stops where it is
        if (launching != null && launching != t && launching.getVehicle() == null && launching.getControllingPassenger() == null) launching.autopilotStop();
        launching = t;
        // each slot has its own spot out there (left or right of the ramp's line), so two launched tanks never meet
        launchTo = meshToWorld(s == BAY_FIRST ? -5 : 5, 0, RAMP_END_Z + 12);
        jobUntil = tickCount + 400;
        return true;
    }

    /** Phase 11 hook: calls a small tank back into a free slot (server): it drives to the ramp, up it and onto the slot. */
    public boolean recallTank(Tank t) {
        if (t.getVehicle() != null || bayCount() >= 2) return false;
        setRamp(true);
        recalling = t;
        recallStage = 0;
        jobUntil = tickCount + 900;
        return true;
    }

    /** A small tank in the bay or on the ramp, stopped on a free slot: it docks (server). */
    public boolean tryDock(Tank t) {
        if (t.getVehicle() != null || launching == t || bayCount() >= 2) return false;
        Vec3 m = worldToMesh(t.position());
        // the nearest free slot, if it stopped in the bay lane near it (the two slots are 5.8 apart: no gap between them)
        int best = -1;
        double bd = 3.0;
        for (int i = 0; i < 2; i++) {
            double dz = Math.abs(m.z - SLOT[i][2]);
            if (seats.free(BAY_FIRST + i) && Math.abs(m.x - SLOT[i][0]) < 1.5 && Math.abs(m.y - SLOT[i][1]) < 1.5 && dz < bd) { bd = dz; best = i; }
        }
        if (best < 0) return false;
        t.leaveBay();
        seats.pending = BAY_FIRST + best;
        boolean ok = t.startRiding(this, true, false);
        seats.pending = -1;
        if (ok) { docks++; if (recalling == t) recalling = null; }
        return ok;
    }

    private void bayJobs(ServerLevel sl) {
        if (launching != null) {
            Tank t = launching;
            if (!t.isAlive() || tickCount > jobUntil) {
                if (t.getVehicle() == null && t.getControllingPassenger() == null) t.autopilotStop();
                launching = null;
            }
            else if (t.getVehicle() == this) {
                if (rampDown()) {
                    int s = seats.of(t);
                    double[] f = SLOT[s - BAY_FIRST];
                    t.stopRiding();
                    Vec3 w = meshToWorld(f[0], f[1], f[2]);
                    float yaw = getYRot() + 180f;
                    t.snapTo(w.x, w.y, w.z, yaw, 0f);
                    t.enterBay(this);
                    launches++;
                }
            } else if (t.getControllingPassenger() == null) {
                // rolling out: down the ramp and on behind the tank
                Vec3 d = launchTo.subtract(t.position());
                if (d.horizontalDistanceSqr() < 4.0) { t.autopilotStop(); launching = null; }
                else t.autopilot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f, 0.7f);
            } else launching = null;
        }
        if (recalling != null) {
            Tank t = recalling;
            if (!t.isAlive() || tickCount > jobUntil || t.getVehicle() != null) {
                if (t.isAlive() && t.getVehicle() == null && t.getControllingPassenger() == null) t.autopilotStop();
                recalling = null;
                return;
            }
            // the deeper slot first, so a second small tank can still drive in behind it
            int slot = seats.free(BAY_FIRST) ? 0 : 1;
            // 0: drive (forward) to a spot 6 behind the ramp; 1: turn on the spot to face away from the big tank;
            // 2: back up to the ramp's end; 3: back up the ramp onto the slot (it docks facing out, ready to drive out)
            if (recallStage == 1) {
                float face = getYRot() + 180f;
                t.autopilot(face, 0f);
                if (Math.abs(Mth.wrapDegrees(face - t.getYRot())) < 6f) recallStage = 2;
                return;
            }
            Vec3 goal = recallStage == 0 ? meshToWorld(0, 0, RAMP_END_Z + 6.0) : recallStage == 2 ? meshToWorld(0, 0, RAMP_END_Z - 0.5)
                    : meshToWorld(SLOT[slot][0], SLOT[slot][1], SLOT[slot][2]);
            Vec3 d = goal.subtract(t.position());
            if (d.horizontalDistanceSqr() < (recallStage == 3 ? 0.3 : 4.0)) {
                if (recallStage < 3) recallStage++;
                else { t.autopilotStop(); t.setDeltaMovement(Vec3.ZERO); tryDock(t); }
            } else {
                // facing well off the way: turn on the spot first (driving while turning only circles round the goal)
                float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
                boolean back = recallStage >= 2;
                float face = back ? yaw + 180f : yaw;
                boolean off = Math.abs(Mth.wrapDegrees(face - t.getYRot())) > 25f;
                t.autopilot(face, off ? 0f : back ? -0.8f : 0.7f);
            }
        }
    }

    /** Self-test: the stage of the call-back (0 to the spot behind, 1 turning, 2 backing to the ramp, 3 up it), -1 if none. */
    public int recallStage() { return recalling == null ? -1 : recallStage; }

    // ------------------------------------------------------------------ orders: the driver drives
    /** Server: the soldier driver drives toward this point (null stops him). Lasts up to 2 minutes. */
    public void orderDrive(Vec3 to) {
        driveTarget = to;
        driveUntil = tickCount + 2400;
        if (to == null) autopilotStop();
    }

    public Vec3 driveTarget() { return driveTarget; }

    /** B inside: the driver drives 60 blocks the way the player looks; B again stops him. */
    public void driveOrderFrom(ServerPlayer p) {
        if (aiDriver() == null) { p.sendOverlayMessage(net.minecraft.network.chat.Component.literal("No driver at the controls")); return; }
        if (driveTarget != null) { orderDrive(null); p.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Driver: stopping")); return; }
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = meshDir(0, 0, -1);
        orderDrive(position().add(flat.normalize().scale(60)));
        p.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Driver: moving out"));
    }

    // ------------------------------------------------------------------ the turret gunner
    /** Server: the gunner aims at this (null = his own choice); forced targets are fired at whatever they are. */
    private Entity forcedGunTarget;

    public void orderGunner(Entity target) { forcedGunTarget = target; gunTarget = target; }

    public Entity gunTarget() { return gunTarget; }

    private void gunnerTick(ServerLevel sl) {
        LivingEntity driver = getControllingPassenger();
        if (driver != null) {
            // a player drives: the turret follows his look
            setTurret(Mth.wrapDegrees(driver.getYRot() - getYRot()), Mth.clamp(-driver.getXRot(), MIN_ELEV, MAX_ELEV));
            return;
        }
        Entity gunner = seats.occupant(GUNNER);
        if (!(gunner instanceof Soldier g) || !g.isAlive()) return;
        if (forcedGunTarget != null && (!forcedGunTarget.isAlive() || forcedGunTarget.isRemoved())) forcedGunTarget = null;
        if (forcedGunTarget != null) gunTarget = forcedGunTarget;
        else if ((tickCount + getId()) % 20 == 0) gunTarget = findGunTarget(sl);
        if (gunTarget != null && (!gunTarget.isAlive() || gunTarget.isRemoved() || gunTarget.distanceToSqr(this) > 96 * 96)) gunTarget = null;
        float cur = entityData.get(DATA_TURRET), el = entityData.get(DATA_ELEV);
        if (gunTarget == null) {
            // nothing to shoot: back to straight ahead, slowly
            setTurret(cur + Mth.clamp(-cur, -1.5f, 1.5f), el + Mth.clamp(-el, -1f, 1f));
            return;
        }
        Vec3 base = cannonBase();
        Vec3 aim = gunTarget.position().add(0, gunTarget.getBbHeight() * 0.5, 0);
        Vec3 d = aim.subtract(base);
        float wantYaw = Mth.wrapDegrees((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f - getYRot());
        float wantEl = Mth.clamp((float) Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), MIN_ELEV, MAX_ELEV);
        float dy = Mth.wrapDegrees(wantYaw - cur);
        float ny = cur + Mth.clamp(dy, -2.5f, 2.5f), ne = el + Mth.clamp(wantEl - el, -1.5f, 1.5f);
        setTurret(ny, ne);
        // the cannon: at the city's units in a war 20+ blocks away, or at an ordered target; never at monsters near home
        boolean mayShoot = forcedGunTarget != null || (War.fighting() && Side.of(gunTarget) == Side.Team.CITY && d.length() >= 20);
        if (mayShoot && Math.abs(dy) < 2f && Math.abs(wantEl - ne) < 2f) {
            Vec3 aimPt = base.add(Vec3.directionFromRotation(-ne, getYRot() + ny).scale(d.length()));
            if (fireCannonAt(g, aimPt)) cannonByCrew++;
        }
    }

    private Entity findGunTarget(ServerLevel sl) {
        AABB box = getBoundingBox().inflate(80, 30, 80);
        Entity best = null;
        double bd = Double.MAX_VALUE;
        for (Entity e : sl.getEntities(this, box, e -> e instanceof LivingEntity le && le.isAlive() && !e.isSpectator()
                && (e instanceof net.minecraft.world.entity.monster.Enemy || (War.fighting() && Side.of(e) == Side.Team.CITY
                && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager))))) {
            double d = e.distanceToSqr(this);
            if (d < bd) { bd = d; best = e; }
        }
        return best;
    }

    private void setTurret(float yaw, float elev) {
        yaw = Mth.wrapDegrees(yaw);
        if (Math.abs(Mth.wrapDegrees(yaw - entityData.get(DATA_TURRET))) > 0.01f) entityData.set(DATA_TURRET, yaw);
        if (Math.abs(elev - entityData.get(DATA_ELEV)) > 0.01f) entityData.set(DATA_ELEV, elev);
        turretRel = yaw;
        gunElev = elev;
    }

    // ------------------------------------------------------------------ tick
    @Override
    public void tick() {
        long t0 = System.nanoTime();
        super.tick();
        rampTO = rampT;
        float want = rampWanted() ? 1f : 0f;
        rampT += Mth.clamp(want - rampT, -0.05f, 0.05f);
        if (level() instanceof ServerLevel sl) serverTick(sl);
        else clientTick();
        PerfStats.of(level()).add("bigtank", t0);
    }

    private void serverTick(ServerLevel sl) {
        turretRelO = turretRel;
        gunnerTick(sl);
        // the AI driver: his hands on the levers are the autopilot
        Soldier drv = aiDriver();
        if (driveTarget != null) {
            if (drv == null || getControllingPassenger() != null || tickCount > driveUntil) orderDrive(null);
            else {
                Vec3 d = driveTarget.subtract(position());
                if (d.horizontalDistanceSqr() < 16) orderDrive(null);
                else autopilot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f, 1f);
            }
        }
        bayJobs(sl);
        // the ramp: down when stopped and someone wants it (a walker in the bay, a player waiting behind, a bay job), up when driving
        Vec3 v = getDeltaMovement();
        double speed = Math.sqrt(v.x * v.x + v.z * v.z);
        boolean moving = speed > 0.06 || driveTarget != null || getControllingPassenger() != null && Math.abs(getControllingPassenger().zza) > 0;
        if (tickCount > rampHoldUntil) {
            boolean wantDown = !moving && (launching != null || recalling != null || Inside.wantsRamp(this) || playerBehind(sl));
            if (wantDown != rampWanted() && (wantDown || moving || tickCount > rampHoldUntil + 60)) setRamp(wantDown);
        }
        if (moving && rampWanted() && launching == null && recalling == null) setRamp(false);
        if (tickCount - firingAt > 3 && entityData.get(DATA_FIRING) != 0) entityData.set(DATA_FIRING, 0);
        if (tickCount % 20 == 0 && medicBusy() && Inside.countIn(this) == 0) setMedicBusy(false);
    }

    /** A player outside standing near the back of the ramp (he wants in). */
    private boolean playerBehind(ServerLevel sl) {
        if ((tickCount & 7) != 0) return rampWanted();
        for (ServerPlayer p : sl.players()) {
            // on foot, or driving a small tank of his own (out of the bay, or back to it)
            boolean small = p.getVehicle() instanceof Tank st && !(st instanceof BigTank) && st.getVehicle() == null && st.getControllingPassenger() == p;
            if (p.isSpectator() || p.getVehicle() != null && !small || Inside.serverTank(p) != null || p.distanceToSqr(this) > 30 * 30) continue;
            Vec3 m = worldToMesh(p.position());
            if (Math.abs(m.x) < 4 && m.z > (small ? STAIR_Z1 : HINGE_Z) && m.z < RAMP_END_Z + (small ? 10 : 6) && Math.abs(m.y) < 3) return true;
        }
        return false;
    }

    /** Tread travel, turret and barrel angles, levers, the loader, barrel recoil: only for drawing. */
    private void clientTick() {
        treadLO = treadL; treadRO = treadR;
        turretRelO = turretRel; gunElevO = gunElev; recoilO = recoil;
        leverLO = leverL; leverRO = leverR; loadTO = loadT; wheelSpinO = wheelSpin;
        double dx = getX() - xo, dz = getZ() - zo;
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        double fwd = dx * -Mth.sin(yaw) + dz * Mth.cos(yaw);
        if (Math.abs(fwd) > 3) fwd = 0;   // a teleport, not driving
        float dYaw = Mth.wrapDegrees(getYRot() - yRotO);
        float turn = dYaw * Mth.DEG_TO_RAD * 5.6f;   // yaw up = turning right: the left track runs faster
        treadL += (float) fwd + turn;
        treadR += (float) fwd - turn;
        LivingEntity rider = getControllingPassenger();
        if (rider != null && rider == ethan.warmachines.client.LocalView.player()) {
            turretRel = Mth.wrapDegrees(rider.getYRot() - getYRot());
            gunElev = Mth.clamp(-rider.getXRot(), MIN_ELEV, MAX_ELEV);
        } else {
            float t = entityData.get(DATA_TURRET);
            turretRel = turretRel + Mth.wrapDegrees(t - turretRel) * 0.5f;
            gunElev += (entityData.get(DATA_ELEV) - gunElev) * 0.5f;
        }
        if (turretRel - turretRelO > 180f) turretRelO += 360f;
        if (turretRel - turretRelO < -180f) turretRelO -= 360f;
        wheelSpin += Mth.wrapDegrees(turretRel - turretRelO) * 8f + (gunElev - gunElevO) * 10f;
        // the driver's levers: both forward to go, one forward and one back to turn (left lever forward = turn right)
        float thr = (float) Mth.clamp(fwd / 0.3, -1, 1), steer = Mth.clamp(dYaw / 2.2f, -1f, 1f);
        float wl = Mth.clamp(thr * 0.75f + steer * 0.6f, -1f, 1f), wr = Mth.clamp(thr * 0.75f - steer * 0.6f, -1f, 1f);
        leverL += (wl - leverL) * 0.35f;
        leverR += (wr - leverR) * 0.35f;
        int shots = entityData.get(DATA_SHOTS);
        if (shotsSeen >= 0 && shots != shotsSeen) { recoil = 0.85f; loadT = 0.001f; }
        else recoil = Math.max(0f, recoil - 0.12f);
        shotsSeen = shots;
        // the loader: after each shot he takes a shell from the rack, swings it to the breech and rams it home (1.6 s)
        if (loadT > 0f) { loadT += 1f / 32f; if (loadT >= 1f) loadT = 0f; }
    }

    // ------------------------------------------------------------------ leaving the world: everyone out safely
    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel) everyoneOut();
        super.die(source);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (level() instanceof ServerLevel && reason.shouldDestroy()) everyoneOut();
        super.remove(reason);
    }

    /** Puts every player walking inside on safe ground outside (server); riders get out through the normal safe exit. */
    public void everyoneOut() {
        for (ServerPlayer p : Inside.playersIn(this)) {
            Vec3 at = outsideSpot(p);
            Inside.leave(p, true);
            Inside.shelter(p, 30);   // out of the hatch before the wreck blows: its blast does not reach him
            if (at != null) p.teleportTo(at.x, at.y, at.z);
            p.resetFallDistance();
            ejected++;
        }
    }

    /** A safe place to stand outside beside the hull, nearest first. */
    public Vec3 outsideSpot(LivingEntity who) {
        Vec3 m = worldToMesh(who.position());
        double side = m.x < 0 ? -1 : 1;
        double[][] c = {{side * (HALF_X + 1.3), m.z}, {-side * (HALF_X + 1.3), m.z}, {side * (HALF_X + 1.3), 0}, {-side * (HALF_X + 1.3), 0},
                {0, RAMP_END_Z + 1.5}, {0, NOSE_Z - 1.5}, {side * (HALF_X + 3), m.z}, {-side * (HALF_X + 3), m.z}};
        for (double[] q : c) {
            Vec3 w = meshToWorld(q[0], 0, q[1]);
            Vec3 g = standNear(level(), who, w);
            if (g != null) return g;
        }
        return standNear(level(), who, new Vec3(getX(), getBoundingBox().maxY + 0.1, getZ()));
    }
}
