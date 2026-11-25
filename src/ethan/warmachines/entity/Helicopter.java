package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Shooting;
import ethan.warmachines.Side;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The helicopter (war phase 7, SPEC-07): a gunship 13 blocks long with a 14-block 4-blade rotor. HP 220 (the Captain
 * 350), bullets do half. Hovers and holds its height by itself; W/S fly forward (1.0) and back (0.4), A/D strafe (0.5),
 * Space climbs (0.35), Left Ctrl (the sprint key) descends (0.3), the mouse turns it (eased, at most 2.5 degrees a tick).
 * The nose dips with speed (up to 14 degrees) and lifts when braking; it rolls into turns and strafes (up to 18). Shift
 * leaves it only on the ground or within 4 blocks of it; Shift+Space 20+ blocks up jumps with a parachute.
 * <p>Seats (normal): 0 pilot, 1..4 door guns (left front, left rear, right front, right rear), 5..8 cabin. The Captain:
 * 0 the AI pilot, 1 the player's ramp gun (only a player may take it; a soldier is never put there), 2..5 door guns,
 * 6..9 cabin. A door gun fires only with a gunner soldier or a player in its seat; each side covers its own half.
 * <p>Mesh space (shared with HeliMesh and HeliRenderer): blocks, +x right, +y up, -z nose, y = 0 under the skids; the
 * model turns about (0, PIVOT_Y, 0) for pitch and roll.
 */
public class Helicopter extends Machine implements GunMount {
    // ---- numbers (SPEC-07) ----
    /** Spec 07B loosened the limits: forward 1.0 -> 1.15 (+15%), climb 0.35 -> 0.42 (+20%), turn 2.5 -> 3.0 degrees a tick (+20%). */
    public static final double FWD = 1.15, BACK = 0.4, STRAFE = 0.5, CLIMB = 0.42, DESCEND = 0.3;
    public static final float MAX_PITCH = 14f, MAX_ROLL = 18f, MAX_YAW_RATE = 3.0f, PITCH_RATE = 1.5f, ROLL_RATE = 2f;
    public static final float HP = 220f, HP_CAPTAIN = 350f, BULLET_SCALE = 0.5f, CREW_SAFE = 0.25f;
    public static final double HARD_LANDING = 0.5, LOW = 4.0, BAIL_HEIGHT = 20, GUN_RANGE = 120, SOUND_RANGE = 80;
    public static final int CAPTAIN_COOLDOWN = 2400, CALL_WAIT = 600;

    // ---- mesh-space points (spec 07B: the bigger, open cabin; HeliMesh grows the phase 7 shape to these units) ----
    public static final double PIVOT_Y = 2.4;
    /**
     * Phase 11C, the fast-rope drop (the war manager's and any AI drop; the player's own Shift+Space jump keeps its
     * parachute): the helicopter hovers ROPE_HOVER above the drop point (and at least ROPE_CLEAR above anything under its
     * rotor), a rope drops from a short arm above each side door (mesh x +-ROPE_X, y ROPE_Y, z ROPE_Z), and the
     * paratroopers slide down one after another, the next on a rope once the one before is ROPE_GAP below the door.
     * The ropes run out and in over ROPE_TICKS (drawn growing and shrinking).
     */
    public static final double ROPE_HOVER = 13, ROPE_CLEAR = 6, ROPE_X = 2.1, ROPE_Y = 3.3, ROPE_Z = -0.65, ROPE_GAP = 4;
    public static final int ROPE_TICKS = 10;
    /**
     * Door gun mounts on open swing arms at the floor edge: left front, left rear, right front, right rear (left = -x).
     * The two on a side are 3.1 apart and nothing stands between them.
     */
    public static final double[][] DOOR_GUN = {{-1.75, 2.0, -2.2}, {-1.75, 2.0, 0.9}, {1.75, 2.0, -2.2}, {1.75, 2.0, 0.9}};
    /** The Captain's ramp gun pintle (fires backward, under the tail boom). */
    public static final double[] RAMP_GUN = {0, 2.18, 3.36};
    /** How far behind the pintle the gunner's feet are (he sits behind the gun, along its aim). */
    public static final double GUNNER_BACK = 0.40;
    /** Seated feet: the cabin floor's top (the seat cushion is 0.62 above these). */
    public static final double FEET_Y = 0.996;
    public static final double[] PILOT_SEAT = {0.5625, FEET_Y, -4.704}, COPILOT_SEAT = {-0.5625, FEET_Y, -4.704};
    /** The troop bench down the middle of the cabin (z from BENCH_Z0 to BENCH_Z1): two back to back, facing the open sides. */
    public static final double BENCH_Z0 = -1.75, BENCH_Z1 = 0.45;
    public static final double[][] CABIN = {{-0.35, FEET_Y, -1.3}, {0.35, FEET_Y, -1.3}, {-0.35, FEET_Y, 0.0}, {0.35, FEET_Y, 0.0}};
    public static final double[][] CABIN_CAPTAIN = CABIN;
    /** Where the muzzle is from the pintle top along the aim (the six-barrel gun at scale 1.2). */
    public static final double MUZZLE = 1.2;
    /** Door gun arcs (spec 07B): 120 degrees round each way from straight out, 80 down, 25 up. */
    public static final float ARC = 120f, ARC_DOWN = 80f, ARC_UP = 25f, RAMP_ARC = 70f, RAMP_UP = 10f;
    /** Phase 14: how far down a player put at the ramp gun looks at first (below the tail boom). */
    public static final float RAMP_LOOK_DOWN = 30f;
    /** Phase 7 numbers kept for the record (PROGRESS.md, T-O3). */
    public static final double OLD_FWD = 1.0, OLD_CLIMB = 0.35;
    public static final float OLD_YAW_RATE = 2.5f;

    public enum Mode { PARKED, SCRAMBLE, TRANSIT, ORBIT, DROP, RETURN, LAND, CALL, FOLLOW, ATTACK, HOVER }
    public enum Order { FOLLOW_PLAYER, ATTACK_CITY, RETURN_BASE }

    private static final EntityDataAccessor<Float> DATA_ROLL = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ROTOR = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> DATA_SEATS = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_CAPTAIN = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_FIRING = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.INT);
    /** Phase 11C: the fast-ropes are out (both side doors). */
    private static final EntityDataAccessor<Boolean> DATA_ROPES = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.BOOLEAN);

    // ---- seats: the entity id in each seat (-1 = free); the server decides, everyone reads the synced copy ----
    private final int[] seat = new int[10];
    private int pendingSeat = -1;

    // ---- flight (on the side that moves it) ----
    public double vx, vy, vz;
    public float roll, rollO, yawRate;
    /** Rotor speed 0..1; rotorAngle (radians, drawing) and last tick's. */
    public float rotor, rotorAngle, rotorAngleO, tailAngle, tailAngleO;
    private boolean holding;
    private double holdY;
    /** Crash damage measured by the pilot's game, sent with the next control message. */
    public float pendingImpact;
    /** Set by the client each tick from Space / the sprint key while this player flies a helicopter. */
    public static boolean clientClimb, clientDescend;
    /** For pictures: hold it where it is with the rotor at this speed. */
    public boolean display;
    private double groundY = Double.NaN;
    private int groundAt = -100;

    // ---- AI ----
    private Mode mode = Mode.PARKED, next = Mode.HOVER;
    private Vec3 target, home, dropPoint, callPoint;
    private double radius = 35, altitude = 35, phase;
    private long modeSince, lastDrop, waitUntil;
    private UUID owner;
    private int dropsLeft = -1;
    private Vec3 apVel;
    private double apY = Double.NaN;
    private float apYaw;
    private int apUntil = -1;
    /** Every AI helicopter in the world (separation). */
    private static final List<Helicopter> FLEET = new ArrayList<>();

    // ---- the Captain ----
    private static final Map<UUID, Helicopter> CAPTAINS = new HashMap<>();
    private static final Map<UUID, Long> CAPTAIN_LOST = new HashMap<>();
    /** Phase 10 sets the base's helipad; the Captain comes from there (else from the sky 80 blocks away). */
    public static Vec3 helipad;

    // ---- self-test counters ----
    public static int landings, hardLandings, wallHits, doorShots, playerDoorShots, refusedSeats, bailouts, crashes, drops, ejected;
    /** Phase 11F self-test: riders who left up high by Shift (on a parachute); this helicopter's own door-gun shots. */
    public static int shiftOffs;
    public int shots;
    /** Phase 11C self-test: ropes put out and pulled in (per helicopter drop), men who took a rope; where the last ropes went out. */
    public static int ropesOut, ropesIn, ropeSlides;
    public static Vec3 lastRopeAt;
    /** Client: how far the ropes are out (0..1), last tick's; server: when they went out, the men on them. */
    public float ropeShown, ropeShownO;
    private long ropeAt = -1;
    private final List<Soldier> ropers = new ArrayList<>();
    private final Soldier[] lastOnRope = new Soldier[2];
    public static double minSeparation = 1e9, lastTouchdownDescent;
    /** Self-test: door-gun shots by seat (soldier gunners). */
    public static final int[] seatShots = new int[10];
    public static float lastImpactDamage;
    public static String lastCaptainLog = "";
    public static final List<String> captainLog = new ArrayList<>();

    /** Client: true for a helicopter whose rider's own crosshair must pass through it (set by the client). */
    public static java.util.function.Predicate<Helicopter> hideFromLocalPick;

    public Helicopter(EntityType<? extends Helicopter> type, Level level) {
        super(type, level);
        setNoGravity(true);
        java.util.Arrays.fill(seat, -1);
        this.lookControl = new net.minecraft.world.entity.ai.control.LookControl(this) {
            @Override protected boolean resetXRotOnTick() { return false; }
        };
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, HP)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.CAMERA_DISTANCE, 22.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_ROLL, 0f);
        b.define(DATA_ROTOR, 0f);
        b.define(DATA_SEATS, "");
        b.define(DATA_CAPTAIN, false);
        b.define(DATA_FIRING, 0);
        b.define(DATA_ROPES, false);
    }

    public boolean isCaptain() { return entityData.get(DATA_CAPTAIN); }

    /** Makes this the Captain's helicopter (black and gold, 350 HP, the player's ramp gun). */
    public void makeCaptain(UUID ownerId) {
        entityData.set(DATA_CAPTAIN, true);
        owner = ownerId;
        var hp = getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(HP_CAPTAIN);
        setHealth(HP_CAPTAIN);
    }

    @Override protected float topSpeed() { return 0.3f; }
    @Override protected float turnPerTick() { return MAX_YAW_RATE; }
    @Override protected int seats() { return isCaptain() ? 10 : 9; }
    @Override protected Item dropItem() { return ModItems.HELICOPTER; }
    @Override protected float crushDamageAt(double speed) { return 0f; }
    @Override protected float deathBlast() { return 4f; }
    @Override public int maxClimb() { return 0; }
    @Override protected boolean explodeOnDeath() { return false; }   // it spins down first (tickDeath)
    @Override protected float bulletScale() { return BULLET_SCALE; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 256.0 * 256.0; }
    @Override public boolean dismountsUnderwater() { return false; }
    @Override protected void tickRidden(Player player, Vec3 input) {}

    @Override
    public boolean isPickable() {
        if (!super.isPickable() || isDeadOrDying()) return false;
        return !(level().isClientSide() && hideFromLocalPick != null && hideFromLocalPick.test(this));
    }

    // ------------------------------------------------------------------ geometry
    private final Quaternionf q = new Quaternionf();
    private final Vector3f tmp = new Vector3f();

    /** A mesh-space point in the world, with the current heading, pitch and roll. */
    public Vec3 meshToWorld(double mx, double my, double mz) {
        q.identity().rotateY((float) Math.toRadians(180f - getYRot()))
                .rotateX((float) Math.toRadians(-getXRot()))
                .rotateZ((float) Math.toRadians(-roll));
        q.transform(tmp.set((float) mx, (float) (my - PIVOT_Y), (float) mz));
        return new Vec3(getX() + tmp.x, getY() + PIVOT_Y + tmp.y, getZ() + tmp.z);
    }

    /** A mesh-space direction in the world (heading only). */
    public Vec3 meshDir(double mx, double my, double mz) {
        return new Vec3(-mx, my, -mz).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    public Vec3 forward() { return meshDir(0, 0, -1); }

    /** Height of the skids above the ground under it (blocks; the motion-blocking height map). */
    public double heightAboveGround() {
        if (!Double.isNaN(groundY) && tickCount - groundAt < 5) return getY() - groundY;
        BlockPos p = blockPosition();
        if (!level().hasChunkAt(p)) return Double.isNaN(groundY) ? 0 : getY() - groundY;
        groundY = level().getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ());
        groundAt = tickCount;
        return getY() - groundY;
    }

    private double groundAt(double x, double z) {
        BlockPos p = BlockPos.containing(x, getY(), z);
        if (!level().hasChunkAt(p)) return getY() - heightAboveGround();
        return level().getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ());
    }

    /** On the ground or within 4 blocks of it: Shift may leave. */
    public boolean lowOrLanded() { return onGround() || heightAboveGround() <= LOW; }

    // ------------------------------------------------------------------ seats
    /** The seat this entity sits in, or -1. */
    public int seatOf(Entity e) {
        if (e == null) return -1;
        int id = e.getId();
        for (int i = 0; i < seat.length; i++) if (seat[i] == id) return i;
        return -1;
    }

    /** Who sits in a seat (null = free). */
    public Entity occupant(int s) {
        if (s < 0 || s >= seat.length || seat[s] < 0) return null;
        // phase 11E: from the rider list, not the world: while a saved helicopter loads, its riders are aboard before the
        // world knows them, and a world lookup gave every door gunner the first door seat (only the last one kept a gun)
        for (Entity e : getPassengers()) if (e.getId() == seat[s]) return e;
        return null;
    }

    private boolean free(int s) { return s >= 0 && s < seats() && occupant(s) == null; }

    // ---- spec 07B: any free seat by right-click, B to swap, safe exits (Machine) ----
    @Override public int seatNumberOf(Entity e) { return seatOf(e); }
    @Override public boolean seatIsFree(int s) { return free(s); }
    @Override public double[] seatPointMesh(int s) { return s >= 0 && s < seats() ? seatMesh(s, isGunSeat(s) ? gunOutYaw(s) : getYRot()) : null; }
    @Override public boolean takeSeat(Entity e, int s) { return board(e, s); }
    // phase 11F: the Captain's pilot is seat 0 like every other's (it was null for the Captain, so an empty pilot's seat
    // was never refilled)
    @Override public Entity driverOccupant() { return occupant(0); }
    /** Phase 11F (Ethan: "the one left is for me"): a right-click on the Captain's helicopter puts him at the ramp gun (seat 1) while it is free. */
    @Override
    public int pickSeat(Player p) {
        if (isCaptain() && free(1)) return 1;
        return super.pickSeat(p);
    }
    @Override
    public boolean moveSeat(Entity e, int s) {
        int old = seatOf(e);
        if (old < 0 || old == s || !free(s) || (s == 1 && isCaptain() && !(e instanceof Player))) return false;
        seat[old] = -1;
        seat[s] = e.getId();
        syncSeats();
        if (!level().isClientSide()) faceOut(e, s);
        return true;
    }
    /** Spec 07B: the crosshair finds the helicopter from the nose to the end of the cabin (its box is only the middle; client/SeatPick). */
    @Override public double[] pickBody() { return new double[]{getBbWidth() / 2, getBbHeight(), 5.6, 3.6}; }
    @Override protected double exitHalfWidth() { return 2.7; }
    @Override protected double exitHalfLength() { return 8.3; }

    public int firstDoorSeat() { return isCaptain() ? 2 : 1; }
    public int firstCabinSeat() { return isCaptain() ? 6 : 5; }

    /** A door gun seat (1..4, the Captain 2..5) or the Captain's ramp gun (1). */
    public boolean isGunSeat(int s) { return s >= 1 && s < firstCabinSeat(); }
    @Override public boolean isGunSeat(Entity e) { return isGunSeat(seatOf(e)); }
    @Override public String gunName(Entity e) { return isRampSeat(seatOf(e)) ? "Captain's gun" : "Door gun"; }
    /** The Captain's seat 1: the player's centre ramp gun. */
    public boolean isRampSeat(int s) { return isCaptain() && s == 1; }

    /** Which seat a newcomer gets (server), -1 = none. Soldiers never get the Captain's seat 1. */
    public int seatFor(Entity e) {
        int door0 = firstDoorSeat(), cab0 = firstCabinSeat(), n = seats();
        if (e instanceof Player) {
            if (isCaptain()) { if (free(1)) return 1; }
            for (int s = door0; s < cab0; s++) if (free(s)) return s;
            for (int s = cab0; s < n; s++) if (free(s)) return s;
            return -1;
        }
        if (e instanceof Soldier so) {
            if (so.kind() == Soldier.Kind.PILOT && free(0)) return 0;
            if (so.kind() == Soldier.Kind.GUNNER) for (int s = door0; s < cab0; s++) if (free(s)) return s;
        } else if (!(e instanceof LivingEntity)) return -1;
        for (int s = cab0; s < n; s++) if (free(s)) return s;
        return -1;
    }

    /** Puts this entity in a chosen seat (server): -1 lets the helicopter choose. The Captain's seat 1 refuses a soldier. */
    public boolean board(Entity e, int s) {
        if (s == 1 && isCaptain() && !(e instanceof Player)) { refusedSeats++; return false; }
        if (s >= 0 && !free(s)) return false;
        pendingSeat = s;
        boolean ok = e.startRiding(this);
        pendingSeat = -1;
        return ok;
    }

    @Override
    protected boolean canAddPassenger(Entity e) {
        if (level().isClientSide()) return true;
        if (pendingSeat >= 0) return free(pendingSeat) && !(pendingSeat == 1 && isCaptain() && !(e instanceof Player));
        int s = seatFor(e);
        if (s < 0 && e instanceof Soldier) refusedSeats++;
        return s >= 0;
    }

    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (level().isClientSide()) return;
        int s = pendingSeat >= 0 ? pendingSeat : seatFor(e);
        if (s < 0) s = firstCabinSeat();   // (cannot happen: canAddPassenger said yes)
        seat[s] = e.getId();
        syncSeats();
        faceOut(e, s);
    }

    /**
     * Phase 14 (complaint 7, best view; withme run 14's pictures: put at the Captain's ramp gun he still looked the way he
     * had been looking, forward into the cabin at the backs of four soldiers, while his gun pointed out of the ramp): a
     * player who takes a gun seat is turned to look out along his gun, a little below level; at the ramp gun 30 degrees
     * down (withme run 17's pictures: 10 down at the ramp put his crosshair on the helicopter's own tail boom and
     * stabiliser, straight behind him; 30 down it is on the ground behind, under the tail).
     */
    private void faceOut(Entity e, int s) {
        if (!(e instanceof net.minecraft.server.level.ServerPlayer sp) || !isGunSeat(s)) return;
        float yaw = gunOutYaw(s), pitch = isRampSeat(s) ? RAMP_LOOK_DOWN : 10f;
        sp.setYRot(yaw); sp.setYHeadRot(yaw); sp.setXRot(pitch);
        sp.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket(yaw, false, pitch, false));
        facedOut++;
        facedAt = level().getGameTime(); refaced = false;
    }

    /** When he was last turned out at a gun seat, and whether the one look-again of the first 3 s was used. */
    private long facedAt = -1;
    private boolean refaced;
    /** Self-test: looks-again, and the last one (how far off he was, his yaw, the gun's). */
    public static int refacedTimes;
    public static String lastReface = "";

    /** Self-test: players turned to look out along their gun on taking a gun seat. */
    public static int facedOut;

    @Override
    protected void removePassenger(Entity e) {
        boolean air = !level().isClientSide() && !onGround() && heightAboveGround() > 1.5;
        super.removePassenger(e);
        if (level().isClientSide()) return;
        int s = seatOf(e);
        if (s >= 0) { seat[s] = -1; syncSeats(); }
        if (air && e instanceof LivingEntity le && !(e instanceof Soldier so && so.kind() == Soldier.Kind.PARATROOPER && !isDeadOrDying()))
            le.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0));
    }

    private void syncSeats() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < seat.length; i++) { if (i > 0) sb.append(','); sb.append(seat[i]); }
        entityData.set(DATA_SEATS, sb.toString());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_SEATS.equals(key) && level().isClientSide()) {
            String[] p = entityData.get(DATA_SEATS).split(",");
            java.util.Arrays.fill(seat, -1);
            for (int i = 0; i < Math.min(p.length, seat.length); i++) {
                try { seat[i] = Integer.parseInt(p[i].trim()); } catch (NumberFormatException ignored) {}
            }
        }
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return occupant(0) instanceof Player p ? p : null;
    }

    /** The AI pilot in seat 0 (a living PILOT soldier), or null. */
    public Soldier aiPilot() {
        return occupant(0) instanceof Soldier s && s.isAlive() ? s : null;
    }

    /** The pintle top of a gun seat, in mesh space, and the way it points when straight out. */
    public double[] gunPivot(int s) {
        if (isRampSeat(s)) return RAMP_GUN;
        int i = s - firstDoorSeat();
        return i >= 0 && i < 4 ? DOOR_GUN[i] : null;
    }

    /** Outward direction of a gun seat in mesh space: -x on the left, +x on the right, +z (backward) for the ramp. */
    public double[] gunOut(int s) {
        if (isRampSeat(s)) return new double[]{0, 0, 1};
        double[] p = gunPivot(s);
        return new double[]{Math.signum(p[0]), 0, 0};
    }

    /** The mesh-space yaw of a gun's outward direction (degrees, 0 = toward -z the nose, positive toward +x). */
    private static float meshYaw(double x, double z) { return (float) Math.toDegrees(Math.atan2(x, -z)); }

    /** Clamps a world yaw to a gun seat's arc (Minecraft yaw, degrees). */
    public float clampGunYaw(int s, float worldYaw) {
        double[] o = gunOut(s);
        float outYaw = getYRot() + meshYaw(o[0], o[2]);   // the world yaw of straight out (mesh +x = the right = yaw + 90)
        float arc = isRampSeat(s) ? RAMP_ARC : ARC;
        return outYaw + Mth.clamp(Mth.wrapDegrees(worldYaw - outYaw), -arc, arc);
    }

    public float clampGunPitch(int s, float xRot) {
        return Mth.clamp(xRot, -(isRampSeat(s) ? RAMP_UP : ARC_UP), ARC_DOWN);
    }

    /** The world yaw of a gun seat's straight-out direction. */
    public float gunOutYaw(int s) {
        double[] o = gunOut(s);
        return getYRot() + meshYaw(o[0], o[2]);
    }

    /** Seated feet position of a seat in mesh space (gunners sit behind their gun along its aim). */
    public double[] seatMesh(int s, float gunWorldYaw) {
        if (s == 0) return PILOT_SEAT;
        if (isGunSeat(s)) {
            double[] p = gunPivot(s);
            float rel = (gunWorldYaw - getYRot()) * Mth.DEG_TO_RAD;   // mesh yaw of the aim
            double dx = Math.sin(rel), dz = -Math.cos(rel);
            return new double[]{p[0] - dx * GUNNER_BACK, FEET_Y, p[2] - dz * GUNNER_BACK};
        }
        int c = s - firstCabinSeat();
        double[][] cab = isCaptain() ? CABIN_CAPTAIN : CABIN;
        return cab[Mth.clamp(c, 0, 3)];
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        int s = seatOf(passenger);
        if (s < 0) { super.positionRider(passenger, move); return; }
        float yaw = getYRot();
        if (isGunSeat(s)) {
            float want = passenger.getYRot();
            if (passenger instanceof Soldier so && !so.aiming()) {
                // not fighting: the gunner turns his gun back to straight out, slowly
                float out = gunOutYaw(s);
                want = passenger.getYRot() + Mth.clamp(Mth.wrapDegrees(out - passenger.getYRot()), -4f, 4f);
            }
            yaw = clampGunYaw(s, want);
        } else if (isRampSeat(s)) yaw = getYRot() + 180f;
        double[] m = seatMesh(s, yaw);
        Vec3 w = meshToWorld(m[0], m[1], m[2]);
        move.accept(passenger, w.x, w.y, w.z);
        // withme run 3 (T-WH10: 3 s after he was turned out at the Captain's centre gun he looked 158 degrees off it, into the
        // cabin; runs 1 and 2 had 7 and 6; cause not proven): in the first 3 s after he is turned out, a look more than 90
        // degrees off his gun turns him out once more
        if (passenger instanceof net.minecraft.server.level.ServerPlayer sp && isGunSeat(s) && !refaced && facedAt >= 0) {
            long since = level().getGameTime() - facedAt;
            float off = Math.abs(Mth.wrapDegrees(sp.getYRot() - gunOutYaw(s)));
            if (since > 5 && since <= 60 && off > 90f) {
                refacedTimes++;
                lastReface = String.format(java.util.Locale.ROOT, "%.0f off after %d ticks (his yaw %.0f, the gun %.0f, the helicopter %.0f)", off, since, sp.getYRot(), gunOutYaw(s), getYRot());
                System.out.println("[war] turned out again at the gun: " + lastReface);
                faceOut(sp, s);
                refaced = true;
            }
        }
        if (passenger instanceof Player pl && isGunSeat(s)) {
            // phase 14 (complaint 7): his view turns with the helicopter (as in a boat), so when it turns he still looks out
            // along his gun, not round into the cabin
            float d = Mth.wrapDegrees(getYRot() - yRotO);
            if (Math.abs(d) > 1e-3f && Math.abs(d) < 45f) { pl.setYRot(pl.getYRot() + d); pl.setYHeadRot(pl.getYHeadRot() + d); }
        }
        if (!(passenger instanceof Player) && passenger instanceof LivingEntity le) {
            if (isGunSeat(s)) {
                le.setYRot(yaw); le.setYBodyRot(yaw); le.setYHeadRot(yaw);
                float px = le.getXRot();
                if (passenger instanceof Soldier so2 && !so2.aiming()) px += Mth.clamp(5f - px, -3f, 3f);   // idle: the barrel eases to just below level
                le.setXRot(clampGunPitch(s, px));
            } else {
                // the pilots face the nose; the troops on the middle bench face out of the open side they sit on
                float face = s == 0 ? getYRot() : getYRot() + (m[0] < 0 ? -90f : 90f);
                le.setYRot(face); le.setYBodyRot(face);
                float d = Mth.wrapDegrees(le.getYHeadRot() - face);
                le.setYHeadRot(face + Mth.clamp(d, -70f, 70f));
                if (s == 0) le.setXRot(8f);
            }
        }
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        int s = seatOf(passenger);
        if (s < 0) return super.getPassengerRidingPosition(passenger);
        double[] m = seatMesh(s, isGunSeat(s) ? clampGunYaw(s, passenger.getYRot()) : getYRot());
        return meshToWorld(m[0], m[1] + 0.62, m[2]);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        // up high (a parachute jump, a crash): out of the open side he sits on; low or landed: onto solid ground (Machine)
        if (!onGround() && heightAboveGround() > LOW) {
            int s = seatOf(passenger);
            double side = s >= 0 && seatMesh(s, getYRot())[0] < 0 ? -1 : 1;
            double[] m = s >= 0 ? seatMesh(s, getYRot()) : new double[]{0, 0, -0.6};
            return meshToWorld(side * 2.75, 1.2, m[2]);
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    // ------------------------------------------------------------------ guns
    /**
     * For a gunner in a door (or the ramp) seat: the point to fire from (the muzzle of that gun turned toward the
     * target), or null when the target is outside this gun's arc (each side covers its own half; the ramp gun the back).
     */
    public Vec3 doorGunFire(Entity gunner, Vec3 target, boolean fire) {
        int s = seatOf(gunner);
        if (!isGunSeat(s)) return null;
        double[] p = gunPivot(s), o = gunOut(s);
        Vec3 pivot = meshToWorld(p[0], p[1], p[2]);
        Vec3 to = target.subtract(pivot);
        double len = to.length();
        if (len < 1.5) return null;
        Vec3 dir = to.scale(1 / len);
        Vec3 out = meshDir(o[0], 0, o[2]);
        double h = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        double cosArc = Math.cos(Math.toRadians(isRampSeat(s) ? RAMP_ARC : ARC));
        if (h < 1e-4 || (dir.x * out.x + dir.z * out.z) / h < cosArc) return null;
        double pitchDown = Math.toDegrees(Math.atan2(-dir.y, h));
        if (pitchDown > ARC_DOWN || pitchDown < -(isRampSeat(s) ? RAMP_UP : ARC_UP)) return null;
        if (fire) {
            doorShots++;
            shots++;
            seatShots[s]++;
            entityData.set(DATA_FIRING, entityData.get(DATA_FIRING) | (1 << s));
            firingAt = tickCount;
        }
        return pivot.add(0, 0.15, 0);   // Shooting draws the flash and tracer 1.2 along (the muzzle) and 0.15 down
    }

    private int firingAt = -100;

    /** Seats whose gun fired in the last 3 ticks (bit per seat): muzzle flash for the guns the renderer draws itself. */
    public int firingShown() { return entityData.get(DATA_FIRING); }

    /**
     * The player in a gun seat fires (Weapons): the muzzle of his gun and where it points (toward his crosshair,
     * clamped to the gun's arc), or null if he is not at a gun.
     */
    public Vec3[] playerGun(Player p) {
        int s = seatOf(p);
        if (!isGunSeat(s)) return null;
        double[] piv = gunPivot(s);
        Vec3 pivot = meshToWorld(piv[0], piv[1], piv[2]);
        float yaw = clampGunYaw(s, p.getYRot()), pitch = clampGunPitch(s, p.getXRot());
        Vec3 aim = p.getEyePosition().add(p.getLookAngle().scale(GUN_RANGE));
        Vec3 dir = aim.subtract(pivot).normalize();
        Vec3 clamped = Vec3.directionFromRotation(pitch, yaw);
        // inside the arc: straight at his crosshair; outside: along the gun's clamped direction
        if (doorGunFire(p, aim, false) == null) dir = clamped;
        playerDoorShots++;
        entityData.set(DATA_FIRING, entityData.get(DATA_FIRING) | (1 << s));
        firingAt = tickCount;
        return new Vec3[]{pivot.add(0, 0.15, 0), dir};
    }

    // ------------------------------------------------------------------ damage
    /** Crew (and riders) are kept safe while the helicopter is at 25% or more of its health. */
    public boolean crewProtected() { return isAlive() && getHealth() >= getMaxHealth() * CREW_SAFE; }

    /** True if this damage must not reach a rider (while crewProtected): bullets, arrows, blasts, blows from outside. */
    public boolean shields(LivingEntity rider, DamageSource source) {
        if (rider.getVehicle() != this || !crewProtected()) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (Shooting.SHOOTING || source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION)) return true;
        Entity by = source.getEntity();
        return by != null && by != rider && by.getVehicle() != this;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);   // (no blast here: explodeOnDeath() is false)
        if (level() instanceof ServerLevel sl) {
            crashes++;
            int k = 0;
            for (Entity p : new ArrayList<>(getPassengers())) {
                int seat = seatOf(p);
                double side = seat >= 0 && seatMesh(seat, getYRot())[0] < 0 ? -1 : (seat < 0 ? (k % 2 == 0 ? 1 : -1) : 1);
                p.stopRiding();
                // thrown out of the doors, each side, spread along the cabin, with a push outward
                Vec3 out = meshToWorld(side * 2.9, 1.1, -3.0 + 1.0 * (k / 2));
                Vec3 push = meshDir(side, 0, 0).scale(0.35);
                if (p instanceof ServerPlayer sp) sp.teleportTo(out.x, out.y, out.z);
                else p.snapTo(out.x, out.y, out.z, p.getYRot(), 0f);
                p.setDeltaMovement(push.x, 0.15, push.z);
                p.needsSync = true;
                if (p instanceof LivingEntity le) le.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0));
                ejected++;
                k++;
            }
            if (isCaptain()) {
                if (owner != null) { CAPTAINS.remove(owner); CAPTAIN_LOST.put(owner, sl.getGameTime()); }
                captainLostAt = sl.getGameTime();
                captainsLost++;
                Entity by = source.getEntity();
                captain("Captain's helicopter destroyed (" + source.getMsgId() + (by == null ? "" : " by " + by.getType().getDescriptionId()
                        + String.format(java.util.Locale.ROOT, " at %.0f %.0f %.0f", by.getX(), by.getY(), by.getZ())) + "); another in " + CAPTAIN_COOLDOWN / 20 + " s");
            }
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2f, 1.3f);
        }
    }

    /** At 0 HP: spins down, falls, and blows up (power 4) where it hits. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (!(level() instanceof ServerLevel sl)) return;
        vy = Math.max(vy - 0.04, -1.4);
        vx *= 0.98; vz *= 0.98;
        float yaw = getYRot() + 15f;
        setYRot(yaw); yBodyRot = yaw; yHeadRot = yaw;
        roll = Mth.clamp(roll + 1.5f, -40f, 40f);
        entityData.set(DATA_ROLL, roll);
        Vec3 v = new Vec3(vx, vy, vz);
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        if (deathTime % 2 == 0) {
            Vec3 e = meshToWorld(0, 4.3, 2.0);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, e.x, e.y, e.z, 3, 0.4, 0.3, 0.4, 0.02);
            sl.sendParticles(ParticleTypes.FLAME, e.x, e.y, e.z, 2, 0.3, 0.2, 0.3, 0.02);
        }
        if (onGround() || horizontalCollision || verticalCollision || isInWater() || deathTime > 300 || getY() < level().getMinY()) {
            sl.explode(this, getX(), getY() + 1.5, getZ(), deathBlast(), Level.ExplosionInteraction.TNT);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ the pilot's game
    /** The pilot's game reports bank, rotor and any crash damage (server). */
    public void control(ServerPlayer from, float bank, float rotorSpeed, float impact) {
        if (getControllingPassenger() != from) return;
        roll = Mth.clamp(bank, -MAX_ROLL - 5, MAX_ROLL + 5);
        rotor = Mth.clamp(rotorSpeed, 0f, 1f);
        entityData.set(DATA_ROLL, roll);
        entityData.set(DATA_ROTOR, rotor);
        if (impact > 0f && impact < 1000f && level() instanceof ServerLevel sl) crashDamage(sl, impact);
    }

    private void crashDamage(ServerLevel sl, float dmg) {
        damageCooldownTime = 0;
        hurtServer(sl, sl.damageSources().flyIntoWall(), dmg);
    }

    /** Rotor speed as everyone sees it. */
    public float rotorShown() { return isLocalInstanceAuthoritative() || !level().isClientSide() && getControllingPassenger() == null ? rotor : entityData.get(DATA_ROTOR); }

    // ------------------------------------------------------------------ tick
    @Override
    public void tick() {
        long t0 = System.nanoTime();
        rollO = roll;
        rotorAngleO = rotorAngle;
        tailAngleO = tailAngle;
        super.tick();
        // Ethan, 15 Oct 2026: the Captain's helicopter is never left standing in a war ("the captain helicopter isn't moving"): the crew fly
        // it to the fight, with him aboard or not (he is a passenger, never the pilot)
        if (isCaptain() && level() instanceof ServerLevel csl && tickCount % 20 == 0 && isAlive()) captainDuty(csl);
        boolean auth = isLocalInstanceAuthoritative();
        if (level().isClientSide()) {
            if (!auth) { roll = entityData.get(DATA_ROLL); rotor = entityData.get(DATA_ROTOR); }
            rotorAngle += rotor * 0.95f;
            ropeShownO = ropeShown;
            ropeShown = entityData.get(DATA_ROPES) ? Math.min(1f, ropeShown + 1f / ROPE_TICKS) : Math.max(0f, ropeShown - 1f / ROPE_TICKS);
            tailAngle += rotor * 1.6f;
            if (rotorAngle > Math.PI * 200) { rotorAngle -= (float) (Math.PI * 200); rotorAngleO -= (float) (Math.PI * 200); }
            if (tailAngle > Math.PI * 200) { tailAngle -= (float) (Math.PI * 200); tailAngleO -= (float) (Math.PI * 200); }
            sound();
        }
        resetFallDistance();
        for (Entity p : getPassengers()) p.resetFallDistance();
        if (level() instanceof ServerLevel sl && !isRemoved()) {
            if (auth) { entityData.set(DATA_ROLL, roll); entityData.set(DATA_ROTOR, rotor); }
            if (tickCount - firingAt > 3 && entityData.get(DATA_FIRING) != 0) entityData.set(DATA_FIRING, 0);
            if (isCaptain() && owner != null && isAlive()) CAPTAINS.putIfAbsent(owner, this);
            if (isAlive()) {
                bailouts(sl);
                ai(sl);
            }
            if (getY() < level().getMinY() - 32) discard();
        }
        PerfStats.of(level()).add("heli", t0);
    }

    /** Phase 11E: every way out of the world (also unloading with its chunk, which skips remove) leaves the fleet list. */
    @Override
    public void onRemoval(RemovalReason reason) {
        super.onRemoval(reason);
        if (!level().isClientSide()) FLEET.remove(this);
    }

    /** Phase 11E: the server stopped or started: the fleet and the Captains of the old world are forgotten. */
    public static void clearAll() { FLEET.clear(); CAPTAINS.clear(); CAPTAIN_LOST.clear(); captainLostAt = -1; }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        FLEET.remove(this);
        if (isCaptain() && owner != null && CAPTAINS.get(owner) == this) CAPTAINS.remove(owner);
    }

    /** Rotor chop and engine whine, heard within 80 blocks; at most one sound every 3 ticks per helicopter (client). */
    private void sound() {
        if (rotor < 0.08f || tickCount % 3 != 0) return;
        Player me = ethan.warmachines.client.LocalView.player();
        if (me == null || me.distanceToSqr(this) > SOUND_RANGE * SOUND_RANGE) return;
        Vec3 hub = meshToWorld(0, 5.3, -0.06);
        if (tickCount % 30 == 0)
            level().playLocalSound(hub.x, hub.y, hub.z, SoundEvents.BEACON_AMBIENT, SoundSource.NEUTRAL, 2.2f * rotor, 1.6f + 0.3f * rotor, false);
        else
            level().playLocalSound(hub.x, hub.y, hub.z, SoundEvents.PHANTOM_FLAP, SoundSource.NEUTRAL, 5f * rotor, 0.42f + 0.12f * rotor, false);
        sounds++;
    }

    /** Self-test: sounds played by this game (client). */
    public static int sounds;

    /** Self-test: riders who left up high with a jetpack on (no parachute). */
    public static int jetpackOuts;

    /** Shift+Space 20+ blocks up: the rider jumps with a parachute (server). */
    private void bailouts(ServerLevel sl) {
        for (Entity e : new ArrayList<>(getPassengers())) {
            if (!(e instanceof ServerPlayer sp)) continue;
            var in = sp.getLastClientInput();
            // phase 11F (Ethan: he rides "ready to get off"; the crew always fly): Shift alone up high gets him off too, on
            // a parachute (low or landed, Shift steps off as before)
            if (in.shift() && (in.jump() && heightAboveGround() >= BAIL_HEIGHT || heightAboveGround() > LOW && !onGround())) {
                shiftOffs++;
                int s = seatOf(sp);
                double side = s >= 0 && seatMesh(s, getYRot())[0] < 0 ? -1 : 1;
                sp.stopRiding();
                Vec3 out = meshToWorld(side * 3.0, 0.5, -0.6);
                sp.teleportTo(out.x, out.y, out.z);
                // Ethan, 16 Oct 2026: with his jetpack on he needs no parachute: it hovers him beside the door (JetpackClient)
                if (sp.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ethan.warmachines.ModItems.JETPACK)) jetpackOuts++;
                else Parachute.open(sl, sp, null);
                bailouts++;
            }
        }
    }

    // ------------------------------------------------------------------ flight
    @Override
    public void travel(Vec3 input) {
        if (isDeadOrDying()) return;
        if (display) { setDeltaMovement(Vec3.ZERO); return; }
        if (!canSimulateMovement()) return;
        long t0 = System.nanoTime();
        flight();
        PerfStats.of(level()).add("heli-flight", t0);
    }

    /** For pictures: hold it still with this rotor speed, nose pitch and roll. */
    public void displayPose(float rotorSpeed, float noseDown, float bank) {
        display = true;
        rotor = rotorSpeed;
        roll = rollO = bank;
        setXRot(noseDown);
        xRotO = noseDown;
        entityData.set(DATA_ROTOR, rotor);
        entityData.set(DATA_ROLL, roll);
    }

    private int flights;
    public static int maxAngleStepSeen;
    /** Self-test: the biggest per-tick change of pitch, roll or yaw seen on this side (degrees). */
    public float maxStep;

    private void flight() {
        flights++;
        LivingEntity pilot = getControllingPassenger();
        Soldier ai = pilot == null ? aiPilot() : null;
        boolean manned = pilot != null || ai != null;
        float yaw = getYRot(), noseDown = getXRot();
        boolean ground = onGround();
        double hag = heightAboveGround();
        double tvx = 0, tvz = 0, tvy;
        float wantYaw = yaw;
        Vec3 fwd = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double tf = 0, ts = 0;
        boolean climb = false, descend = false, aiAlt = false;
        if (pilot instanceof Player p) {
            tf = p.zza > 0.01f ? FWD : p.zza < -0.01f ? -BACK : 0;
            ts = p.xxa > 0.01f ? -STRAFE : p.xxa < -0.01f ? STRAFE : 0;   // A (xxa > 0) is left
            wantYaw = p.getYRot();
            if (level().isClientSide()) { climb = clientClimb && !clientDescend; descend = clientDescend && !clientClimb; }
            tvx = fwd.x * tf + right.x * ts;
            tvz = fwd.z * tf + right.z * ts;
        } else if (ai != null && tickCount <= apUntil && apVel != null) {
            tvx = apVel.x; tvz = apVel.z;
            wantYaw = apYaw;
            aiAlt = !Double.isNaN(apY);
        }
        // rotor: spools up in 1 s with a pilot (lift from 60%), runs down without one
        rotor = manned ? Math.min(1f, rotor + 1f / 20f) : Math.max(0f, rotor - 1f / 80f);
        // vertical: climb / descend / hold the height it stopped at
        if (aiAlt) {
            tvy = Mth.clamp((apY - getY()) * 0.07, -DESCEND, CLIMB);
            holding = false;
        } else if (climb) { tvy = CLIMB; holding = false; }
        else if (descend) { tvy = -DESCEND; holding = false; }
        else {
            if (!holding && Math.abs(vy) < 0.02) { holding = true; holdY = getY(); }
            tvy = holding ? Mth.clamp((holdY - getY()) * 0.08, -0.15, 0.15) : 0;
        }
        if (!manned) { tvx = 0; tvz = 0; tvy = ground ? 0 : -0.05 - 0.3 * (1 - rotor); holding = false; }
        else if (rotor < 0.6f) tvy = ground ? Math.min(tvy, 0) : Math.min(tvy, -0.2 * (1 - rotor));
        // ground effect: it settles gently onto its skids
        if (tvy < 0 && hag < 4) tvy = Math.max(tvy, -0.12 - 0.045 * Math.max(0, hag));
        if (ground && tvy <= 0) { tvx = 0; tvz = 0; }
        // the land ahead is not loaded yet: hover rather than fly into nothing
        if ((tvx * tvx + tvz * tvz) > 0.04 && !level().hasChunkAt(BlockPos.containing(getX() + tvx * 30, getY(), getZ() + tvz * 30))) { tvx = 0; tvz = 0; }
        // horizontal speed eases toward the target (world frame: it drifts through turns)
        double dx = tvx - vx, dz = tvz - vz, dl = Math.sqrt(dx * dx + dz * dz);
        double step = Math.min(0.035, dl * 0.06);
        if (dl > 1e-6) { vx += dx / dl * step; vz += dz / dl * step; }
        vy += Mth.clamp(tvy - vy, -0.03, 0.03);
        if (ground && vy <= 0) { vx *= 0.7; vz *= 0.7; }

        // yaw: eased, at most 2.5 degrees a tick (not while parked)
        float yawTarget = ground && tvy <= 0 && !(pilot instanceof Player) ? 0f : Mth.clamp(Mth.wrapDegrees(wantYaw - yaw) * 0.15f, -MAX_YAW_RATE, MAX_YAW_RATE);
        if (ground && pilot instanceof Player && rotor < 0.6f) yawTarget = 0f;
        yawRate += (yawTarget - yawRate) * 0.3f;
        yawRate = Mth.clamp(yawRate, -MAX_YAW_RATE, MAX_YAW_RATE);
        // pitch and roll from the local speeds (nose down with speed and while speeding up, up while braking)
        double vf = vx * fwd.x + vz * fwd.z, vs = vx * right.x + vz * right.z;
        double tfl = tvx * fwd.x + tvz * fwd.z, tsl = tvx * right.x + tvz * right.z;
        float pT = ground ? 0f : (float) Mth.clamp(10 * vf + 16 * (tfl - vf), -MAX_PITCH, MAX_PITCH);
        float rT = ground ? 0f : (float) Mth.clamp(12 * vs / STRAFE + 8 * (tsl - vs) / STRAFE + yawRate * 3, -MAX_ROLL, MAX_ROLL);
        float dp = Mth.clamp((pT - noseDown) * 0.15f, -PITCH_RATE, PITCH_RATE);
        float dr = Mth.clamp((rT - roll) * 0.2f, -ROLL_RATE, ROLL_RATE);
        noseDown += dp;
        roll += dr;
        yaw += yawRate;
        maxStep = Math.max(maxStep, Math.max(Math.abs(yawRate), Math.max(Math.abs(dp), Math.abs(dr))));
        setYRot(yaw); yBodyRot = yaw; yHeadRot = yaw;
        setXRot(noseDown);

        boolean wasAir = !ground;
        double vyBefore = vy, hs = Math.sqrt(vx * vx + vz * vz);
        Vec3 v = new Vec3(vx, ground && vy <= 0 ? -0.04 : vy, vz);
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        Vec3 after = getDeltaMovement();
        float dmg = 0f;
        if (horizontalCollision) {
            if (hs > 0.6) { dmg = (float) ((hs - 0.6) * 40 + 5); wallHits++; }
            vx = after.x * 0.3; vz = after.z * 0.3;
            holding = false;
        }
        if (verticalCollision) {
            if (wasAir && onGround() && vyBefore < 0) {
                lastTouchdownDescent = -vyBefore;
                if (-vyBefore > HARD_LANDING) { dmg = Math.max(dmg, (float) ((-vyBefore - HARD_LANDING) * 80 + 5)); hardLandings++; }
                else landings++;
            }
            vy = 0;
            holding = false;
        }
        if (dmg > 0f) {
            lastImpactDamage = dmg;
            if (level() instanceof ServerLevel sl) crashDamage(sl, dmg);
            else pendingImpact += dmg;
        }
    }

    public String debugState() {
        return String.format(java.util.Locale.ROOT, "flights=%d y=%.2f hag=%.2f v=(%.2f %.2f %.2f) rotor=%.2f pitch=%.1f roll=%.1f mode=%s ground=%s pilot=%s",
                flights, getY(), heightAboveGround(), vx, vy, vz, rotor, getXRot(), roll, mode, onGround(), getControllingPassenger() != null ? "player" : aiPilot() != null ? "ai" : "none");
    }

    // ------------------------------------------------------------------ the AI pilot
    /** For an AI pilot: fly with this world velocity (horizontal, blocks a tick), toward this height (absolute y, NaN = hold) and heading. Lasts 5 ticks. */
    public void autopilot(Vec3 worldVel, double wantY, float wantYaw) {
        if (level() instanceof ServerLevel sl) worldVel = keepLoaded(sl, worldVel);
        apVel = worldVel;
        apY = wantY;
        apYaw = wantYaw;
        apUntil = tickCount + 5;
    }

    /**
     * Keeps the ground under and ahead of an AI flight loaded and ticking (ender-pearl tickets last 40 ticks; renewed every
     * 5 here, at the helicopter and 40 and 80 ticks ahead), and holds it in place while the chunk 24 blocks ahead is not
     * ticking yet: a fresh chunk can take seconds to generate, and an entity that flies into a chunk that is not ticking
     * stops ticking itself, so it could never renew its tickets again (the Captain froze in mid-air that way).
     */
    private Vec3 keepLoaded(ServerLevel sl, Vec3 v) {
        double h = Math.hypot(v.x, v.z);
        if (mode != Mode.PARKED && (sl.getGameTime() + getId()) % 5 == 0) {
            ticket(sl, getX(), getZ());
            if (h > 0.05) { ticket(sl, getX() + v.x * 40, getZ() + v.z * 40); ticket(sl, getX() + v.x * 80, getZ() + v.z * 80); }
        }
        if (h > 0.05 && !sl.isPositionEntityTicking(BlockPos.containing(getX() + v.x / h * 24, getY(), getZ() + v.z / h * 24))) {
            waitsForGround++;
            return new Vec3(0, v.y, 0);
        }
        return v;
    }
    private static void ticket(ServerLevel sl, double x, double z) {
        sl.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.ENDER_PEARL, new net.minecraft.world.level.ChunkPos(net.minecraft.util.Mth.floor(x) >> 4, net.minecraft.util.Mth.floor(z) >> 4), 3);
    }
    /** Self-test: AI ticks spent holding for the ground ahead to load. */
    public static int waitsForGround;

    public Mode mode() { return mode; }
    public Vec3 target() { return target; }
    public long modeSince() { return modeSince; }

    public void setMode(Mode m) {
        if (m == mode) return;
        if (mode == Mode.DROP && !level().isClientSide()) pullRopes();
        mode = m;
        modeSince = level().getGameTime();
        if (isCaptain()) captain("mode " + m);
    }

    /** Where it comes back to (RETURN); set when it is first given an order. */
    public void setHome(Vec3 h) { home = h; }
    public Vec3 home() { return home; }

    /** SCRAMBLE: climb straight up to 40 above the ground, then the next order (a hover if none). */
    public void scramble(Mode then) { if (home == null) home = position(); next = then == null ? Mode.HOVER : then; setMode(Mode.SCRAMBLE); }
    /** TRANSIT: fly to this point at this height above the ground, then the next order. */
    public void transit(Vec3 to, double alt, Mode then) { if (home == null) home = position(); target = to; altitude = alt; next = then == null ? Mode.HOVER : then; setMode(Mode.TRANSIT); }
    /** ORBIT a point (radius, height above its ground); phase in radians spreads a fleet round the circle. */
    public void orbit(Vec3 centre, double r, double alt, double phaseRad) { if (home == null) home = position(); target = centre; radius = r; altitude = alt; phase = phaseRad; setMode(Mode.ORBIT); }
    /** DROP: hover 70 above the point and send the paratroopers out one a second; then RETURN. */
    public void drop(Vec3 point) { if (home == null) home = position(); dropPoint = point; dropsLeft = -1; setMode(Mode.DROP); }
    /** RETURN: fly home at 35 and LAND there. */
    public void returnBase() { setMode(Mode.RETURN); }
    /** LAND at a point (straight down from above it). */
    public void land(Vec3 at) { target = at; setMode(Mode.LAND); }

    private void ai(ServerLevel sl) {
        if (getControllingPassenger() != null || aiPilot() == null) { FLEET.remove(this); return; }
        if (!FLEET.contains(this)) FLEET.add(this);
        if (sl.getGameTime() % 100 == 0) FLEET.removeIf(h -> h.isRemoved() || h.level() != sl && h.level().getServer() != sl.getServer());   // phase 11E: no stale entries
        long now = sl.getGameTime();
        Vec3 pos = position();
        double gy = getY() - heightAboveGround();
        Vec3 vel = Vec3.ZERO;
        double wantY = Double.NaN;
        float wantYaw = getYRot();
        switch (mode) {
            case PARKED -> { if (!onGround()) wantY = gy; }
            case HOVER -> wantY = Double.isNaN(holdAlt) ? (holdAlt = getY()) : holdAlt;
            case SCRAMBLE -> {
                wantY = gy + 40;
                if (getY() >= gy + 38.5) {
                    if (next == Mode.ORBIT && target != null) setMode(Mode.ORBIT);
                    else if (next == Mode.TRANSIT && target != null) setMode(Mode.TRANSIT);
                    else { holdAlt = getY(); setMode(next); }
                }
            }
            case TRANSIT -> {
                // phase 11E: no destination (an old save, or a lost order): fly home instead of failing on null
                if (target == null) { setMode(Mode.RETURN); break; }
                Vec3 to = flat(target).subtract(flat(pos));
                double d = to.length();
                double ahead = groundAt(getX() + vx * 25, getZ() + vz * 25);
                wantY = Math.max(gy, ahead) + altitude;
                double sp = Math.min(FWD, d * 0.04 + 0.05);
                vel = d > 1e-3 ? to.scale(sp / d) : Vec3.ZERO;
                if (d > 4) wantYaw = yawTo(to);
                if (d < 6) {
                    holdAlt = getY();
                    if (next == Mode.ORBIT) { setMode(Mode.ORBIT); }
                    else if (next == Mode.LAND) setMode(Mode.LAND);
                    else setMode(next);
                }
            }
            case ORBIT, FOLLOW, ATTACK -> {
                Vec3 c = mode == Mode.FOLLOW ? followCentre(sl) : mode == Mode.ATTACK ? attackCentre(sl) : target;
                if (c == null) { setMode(Mode.HOVER); break; }
                // Ethan, 15 Oct 2026 ("the captain helicopter was moving in circles"): the figure-eight is for over the fight; a long
                // way out it flies there first (it used to circle where it stood, the city being past the 300-block search),
                // and with him aboard "follow" holds still instead of circling round himself
                if (mode == Mode.ATTACK && flat(c).subtract(flat(pos)).length() > 110) {
                    Vec3 to = flat(c).subtract(flat(pos));
                    double dd = to.length();
                    double ahead0 = groundAt(getX() + vx * 25, getZ() + vz * 25);
                    wantY = Math.max(gy, ahead0) + altitude;
                    vel = to.scale(FWD / dd);
                    wantYaw = yawTo(to);
                    break;
                }
                if (mode == Mode.FOLLOW && ownerPlayer(sl) != null && ownerPlayer(sl).getVehicle() == this) { vel = Vec3.ZERO; wantY = getY(); break; }
                double r = mode == Mode.FOLLOW ? 25 : radius, alt = mode == Mode.FOLLOW ? 30 : altitude;
                double omega = 0.6 / r;
                double t = now * omega + phase;
                Vec3 want;
                Vec3 tangent;
                if (mode == Mode.ATTACK) {
                    // a figure-eight (lemniscate) 60 out from the city target, at 35
                    double a = 60, s = Math.sin(t * 0.6), co = Math.cos(t * 0.6), den = 1 + s * s;
                    want = c.add(a * co / den, 0, a * s * co / den);
                    double t2 = t + 0.05;
                    double s2 = Math.sin(t2 * 0.6), c2 = Math.cos(t2 * 0.6), den2 = 1 + s2 * s2;
                    // the path's own speed (blocks a tick): the step over 0.05 of t, times t's rate (omega a tick)
                    tangent = new Vec3(a * c2 / den2 - a * co / den, 0, a * s2 * c2 / den2 - a * s * co / den).scale(omega / 0.05);
                    alt = 35;
                } else {
                    want = c.add(Math.cos(t) * r, 0, Math.sin(t) * r);
                    tangent = new Vec3(-Math.sin(t), 0, Math.cos(t)).scale(0.6);
                }
                Vec3 err = flat(want).subtract(flat(pos));
                vel = tangent.add(err.scale(0.08));
                double ahead = groundAt(getX() + vx * 20, getZ() + vz * 20);
                wantY = Math.max(gy, ahead) + alt + (mode == Mode.ORBIT ? 5 * Math.sin(phase * 3) : 0);
                if (vel.horizontalDistance() > 0.15) wantYaw = yawTo(vel);
            }
            case DROP -> {
                if (dropPoint == null) { setMode(Mode.RETURN); break; }
                Vec3 to = flat(dropPoint).subtract(flat(pos));
                double d = to.length();
                // phase 11C: a low hover for the fast-ropes (was 70 up for a parachute jump), clear of roofs under the rotor
                double pg = groundAt(dropPoint.x, dropPoint.z);
                wantY = Math.max(pg + ROPE_HOVER, highestUnder(dropPoint, 7) + ROPE_CLEAR);
                vel = d > 1e-3 ? to.scale(Math.min(FWD, d * 0.05) / d) : Vec3.ZERO;
                if (d > 8) wantYaw = yawTo(to);
                double sp = Math.sqrt(vx * vx + vz * vz);
                boolean steady = d < 4 && sp < 0.5 && Math.abs(getY() - wantY) < 2.5;
                if (ropeAt < 0 && steady) {
                    // ropes out
                    ropeAt = now;
                    entityData.set(DATA_ROPES, true);
                    ropesOut++;
                    lastRopeAt = position();
                    sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.HOSTILE, 1.2f, 0.6f);
                }
                if (ropeAt >= 0 && now - ropeAt >= ROPE_TICKS) {
                    // one man down each rope at a time; the next goes once the one before is ROPE_GAP below the door
                    for (int k = 0; k < 2 && now - lastDrop >= 4; k++) {
                        Soldier prev = lastOnRope[k];
                        if (prev != null && prev.isAlive() && prev.onRope() && ropeAnchor(k == 0 ? -1 : 1).y - prev.getY() < ROPE_GAP) continue;
                        Soldier para = nextParatrooper(k == 0 ? -1 : 1);
                        if (para == null) continue;
                        fastRope(sl, para, k == 0 ? -1 : 1);
                        lastDrop = now;
                    }
                    ropers.removeIf(r -> !r.isAlive() || r.isRemoved() || !r.onRope());
                    if (nextParatrooper() == null && ropers.isEmpty() && now - lastDrop > 10) { dropPoint = null; setMode(Mode.RETURN); }
                }
            }
            case RETURN -> {
                Vec3 h = isCaptain() && helipad != null ? helipad : home != null ? home : pos;
                target = h;
                altitude = 35;
                next = Mode.LAND;
                setMode(Mode.TRANSIT);
            }
            case LAND -> {
                Vec3 at = target != null ? target : pos;
                Vec3 to = flat(at).subtract(flat(pos));
                double d = to.length();
                vel = d > 1e-3 ? to.scale(Math.min(0.5, d * 0.05) / d) : Vec3.ZERO;
                wantY = d < 3 ? gy - 1 : getY();
                if (onGround()) setMode(Mode.PARKED);
            }
            case CALL -> callStep(sl, now, pos, gy);
        }
        if (mode == Mode.CALL) return;   // callStep set its own autopilot
        // never faster than full forward speed; then keep apart from the other AI helicopters
        double hv = vel.horizontalDistance();
        if (hv > FWD) vel = vel.scale(FWD / hv);
        sepDy = 0;
        vel = vel.add(separation());
        hv = vel.horizontalDistance();
        if (hv > FWD * 1.2) vel = vel.scale(FWD * 1.2 / hv);
        if (!Double.isNaN(wantY) && mode != Mode.PARKED && mode != Mode.LAND && heightAboveGround() > 8) wantY += sepDy;
        autopilot(vel, wantY, wantYaw);
    }

    private double holdAlt = Double.NaN;

    private static Vec3 flat(Vec3 v) { return new Vec3(v.x, 0, v.z); }
    private static float yawTo(Vec3 d) { return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f; }

    /** Height step (blocks) this tick to pass another helicopter above or below it (set by separation). */
    private double sepDy;

    /**
     * Keeps the AI helicopters apart. Now: within 14 blocks, a push straight away. Ahead: for each one within 60 blocks, where
     * the two will be closest in the next 2 s at their speeds; if that is under 16 blocks, both turn away from that point
     * and they split by height (the one with the higher id climbs 9, the other drops 9), the way real pilots pass.
     */
    private Vec3 separation() {
        Vec3 push = Vec3.ZERO;
        double threat = 1e9;
        for (Helicopter o : FLEET) {
            if (o == this || o.isRemoved() || o.level() != level()) continue;
            Vec3 d = position().subtract(o.position());
            double l = d.length();
            if (l < minSeparation && l > 0) minSeparation = l;
            if (l > 60) continue;
            if (l < 14 && l > 1e-3) {
                Vec3 h = new Vec3(d.x, 0, d.z);
                double hl = h.length();
                if (hl < 1e-3) h = new Vec3(getId() % 2 == 0 ? 1 : -1, 0, 0);
                else h = h.scale(1 / hl);
                push = push.add(h.scale((14 - l) * 0.06 + (l < 10 ? (10 - l) * 0.12 : 0)));   // harder inside 10
            }
            // closest approach in the next 40 ticks (horizontal)
            double dx = d.x, dz = d.z, wx = vx - o.vx, wz = vz - o.vz, w2 = wx * wx + wz * wz;
            double tc = w2 < 1e-6 ? 0 : Mth.clamp(-(dx * wx + dz * wz) / w2, 0, 40);
            double mx = dx + wx * tc, mz = dz + wz * tc, miss = Math.sqrt(mx * mx + mz * mz);
            if (miss < 16) {
                if (miss < 1e-3) { mx = getId() % 2 == 0 ? 1 : -1; mz = 0; miss = 1; }
                push = push.add(new Vec3(mx / miss, 0, mz / miss).scale((16 - miss) * 0.03));
                // pass above or below the closest threat near our height: the higher one climbs, the lower one sinks
                // (both sides of a pair agree; with several, the closest miss decides, not the last one looked at)
                if (Math.abs(d.y) < 12 && miss < threat) {
                    threat = miss;
                    sepDy = d.y > 0.5 || (Math.abs(d.y) <= 0.5 && getId() > o.getId()) ? 9 : -9;
                }
            }
        }
        return push;
    }

    /**
     * Phase 11C: fresh paratroopers from the base board the cabin (up to n, in free cabin seats), for the war manager's
     * next drop. Returns how many boarded.
     */
    public int reloadParatroopers(ServerLevel sl, int n) {
        int k = 0;
        for (int s = firstCabinSeat(); s < seats() && k < n; s++) {
            if (occupant(s) != null) continue;
            Soldier pa = Soldier.spawn(sl, position(), Soldier.Kind.PARATROOPER, blockPosition(), Soldier.CAMO);
            if (pa == null) break;
            // phase 11E: a reinforcement gunship's fresh men belong to the wave too (they are taken off with it after the war)
            if (entityTags().contains(ethan.warmachines.WarManager.REINF_TAG)) pa.addTag(ethan.warmachines.WarManager.REINF_TAG);
            if (board(pa, s)) k++; else pa.discard();
        }
        return k;
    }

    /** Phase 11C: the top of a fast-rope (side -1 left door, +1 right door), in the world. */
    public Vec3 ropeAnchor(int side) { return meshToWorld(side * ROPE_X, ROPE_Y, ROPE_Z); }

    public boolean ropesOut() { return entityData.get(DATA_ROPES); }

    /** The highest ground or roof within r of p (the motion-blocking height map, every 3 blocks). */
    private double highestUnder(Vec3 p, int r) {
        double top = -1e9;
        for (int dx = -r; dx <= r; dx += 3) for (int dz = -r; dz <= r; dz += 3) {
            BlockPos b = BlockPos.containing(p.x + dx, getY(), p.z + dz);
            if (!level().hasChunkAt(b)) continue;
            top = Math.max(top, level().getHeight(Heightmap.Types.MOTION_BLOCKING, b.getX(), b.getZ()));
        }
        return top > -1e8 ? top : groundAt(p.x, p.z);
    }

    /** A paratrooper leaves his cabin seat and takes the rope on his side down. */
    private void fastRope(ServerLevel sl, Soldier para, int side) {
        para.stopRiding();
        para.startRope(this, side, sl.getGameTime());
        ropers.add(para);
        lastOnRope[side < 0 ? 0 : 1] = para;
        ropeSlides++;
        drops++;
        sl.playSound(null, para.getX(), para.getY(), para.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.HOSTILE, 1f, 1.1f);
    }

    /** The ropes are pulled in (the drop is over, or the helicopter has to leave: anyone still on one slides the rest on his own). */
    private void pullRopes() {
        if (ropeAt >= 0 || entityData.get(DATA_ROPES)) ropesIn++;
        ropeAt = -1;
        entityData.set(DATA_ROPES, false);
        for (Soldier r : ropers) r.ropeLetGo();
        ropers.clear();
        lastOnRope[0] = lastOnRope[1] = null;
    }

    /** The next paratrooper for a side (the cabin seat on that side first, else any). */
    private Soldier nextParatrooper(int side) {
        Soldier any = null;
        for (int s = firstCabinSeat(); s < seats(); s++)
            if (occupant(s) instanceof Soldier so && so.kind() == Soldier.Kind.PARATROOPER) {
                if ((seatMesh(s, getYRot())[0] < 0 ? -1 : 1) == side) return so;
                if (any == null) any = so;
            }
        return any;
    }

    /** True while paratroopers sit in the cabin (the war manager's drops). */
    public boolean hasParatroopers() { return nextParatrooper() != null; }

    private Soldier nextParatrooper() {
        for (int s = firstCabinSeat(); s < seats(); s++)
            if (occupant(s) instanceof Soldier so && so.kind() == Soldier.Kind.PARATROOPER) return so;
        return null;
    }

    /** A paratrooper leaves by the door on his side, falls, and his chute opens 40 above the ground. */
    private void jump(ServerLevel sl, Soldier para) {
        int s = seatOf(para);
        double side = s >= 0 && seatMesh(s, getYRot())[0] < 0 ? -1 : 1;
        para.stopRiding();
        Vec3 out = meshToWorld(side * 2.5, 0.7, -0.5);
        para.snapTo(out.x, out.y, out.z, getYRot() + (float) side * 90f, 0f);
        Vec3 push = meshDir(side, 0, 0).scale(0.25);
        para.setDeltaMovement(push.x, -0.1, push.z);
        para.setAdvanceTarget(dropPoint != null ? dropPoint : position());
        para.jumpedAt = sl.getGameTime();
        para.setOnGround(false);   // (riding never updates it: it may still say the ground he stood on before boarding)
        drops++;
        sl.playSound(null, out.x, out.y, out.z, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.HOSTILE, 1f, 0.8f);
    }

    /** Self-test hook: send the next paratrooper out now (false if none). */
    public boolean jumpNext() {
        if (!(level() instanceof ServerLevel sl)) return false;
        Soldier p = nextParatrooper();
        if (p == null) return false;
        jump(sl, p);
        return true;
    }

    // ------------------------------------------------------------------ the Captain
    private ServerPlayer ownerPlayer(ServerLevel sl) {
        return owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
    }

    private Vec3 followCentre(ServerLevel sl) {
        ServerPlayer p = ownerPlayer(sl);
        if (p == null) return callPoint != null ? callPoint : position();
        if (p.getVehicle() == this) return callPoint != null ? callPoint : position();
        return p.position();
    }

    /** How far from the city's centre a city unit may be for the Captain to attack it (the same as the war counts its fighters). */
    public static final double CITY_REACH = 250;   // the war's own reach (WarManager.refreshCity)

    /** The nearest city unit (from where it is, within 700 blocks; with a city, within CITY_REACH of it); its point is the centre of the figure-eight. */
    private Vec3 attackCentre(ServerLevel sl) {
        if (attackAt != null && sl.getGameTime() - attackFound < 200) return attackAt;
        Entity best = null;
        double bd = 700 * 700;
        // phase 14 (full run 2, T-WH2: in the Claude world the Captain flew him to an iron golem of an old village 400 blocks
        // from the city and circled it for 5 minutes, so he never got to the war): with a city, only its own units count
        var cc = ethan.warmachines.War.cityCentre();
        Vec3 city = cc == null ? null : Vec3.atCenterOf(cc);
        for (Entity e : sl.getEntities((Entity) null, getBoundingBox().inflate(700, 200, 700), e -> e.isAlive() && Side.of(e) == Side.Team.CITY
                && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)
                && (city == null || e.position().distanceToSqr(city.x, e.getY(), city.z) < CITY_REACH * CITY_REACH))) {
            double d = e.distanceToSqr(this);
            if (d < bd) { bd = d; best = e; }
        }
        attackFound = sl.getGameTime();
        attackAt = best != null ? best.position() : (attackAt != null ? attackAt : ethan.warmachines.War.cityCentre() != null ? Vec3.atCenterOf(ethan.warmachines.War.cityCentre()) : position());
        if (best != null) captain("ATTACK_CITY centred on " + best.getType().toShortString() + String.format(java.util.Locale.ROOT, " at %.0f %.0f %.0f", best.getX(), best.getY(), best.getZ()));
        return attackAt;
    }

    private Vec3 attackAt;
    private long attackFound = -1000;
    private boolean descended;

    // ---- phase 11F (Ethan, 15 Oct 2026): "a captain helicopter that is clearly the captain helicopter that has 5 machine
    // guns, 4 soldiers operate them and the one left is for me" ----
    /** When a Captain's helicopter was last destroyed (game time, -1 none since the server started); how many were lost. */
    public static long captainLostAt = -1;
    public static int captainsLost, captainsMade;
    /** This one was sent to the war (it goes back to the helipad when the war ends); it flies a patrol with him aboard in peace. */
    private boolean warSent, patrol;
    private int crewChecks;

    /**
     * Every second on the server, for the Captain's helicopter: it has an owner (the first player), it is always crewed (its
     * gold-helmet pilot; a lost door gunner is replaced within 10 s), and in a war it flies to the fight with the army, with
     * him aboard or not (it is never left standing: parked, hovering or following it is sent again). When the war ends it
     * flies back to the helipad and lands. In peace, when he gets aboard it takes off and circles where it is (40 out, 30
     * up), and back to the helipad when he gets off.
     */
    private void captainDuty(ServerLevel sl) {
        if (owner == null) {
            for (ServerPlayer p : sl.players()) if (!p.isSpectator()) { owner = p.getUUID(); CAPTAINS.putIfAbsent(owner, this); break; }
        }
        if (occupant(0) == null) {
            Soldier pilot = Soldier.spawn(sl, position(), Soldier.Kind.PILOT, blockPosition(), Soldier.GOLD);
            if (pilot != null && !board(pilot, 0)) pilot.discard();
            else if (pilot != null) captain("a new pilot took the controls");
        }
        if (++crewChecks % 10 == 0)
            for (int s = firstDoorSeat(); s < firstCabinSeat(); s++) {
                if (!free(s)) continue;
                Soldier g = Soldier.spawn(sl, position(), Soldier.Kind.GUNNER, blockPosition(), -1);
                if (g == null) continue;
                g.aircrewHelmet();
                if (!board(g, s)) g.discard();
            }
        if (aiPilot() == null) return;
        boolean war = ethan.warmachines.WarManager.running();
        boolean him = false;
        for (Entity e : getPassengers()) if (e instanceof Player) { him = true; break; }
        if (war) {
            // Ethan, 15 Oct 2026 ("me being left out and everything happening without me"): in a war the Captain is his ride.
            // He is not with the army (on foot away from the front, just respawned, in his own car): it goes to him, lands by
            // him and waits as long as it takes. He is aboard: it waits behind the army's line until the army stands outside
            // the city, then takes him in. He is at the front or rides another of the army's machines: it fights there.
            // (him: null in a war nobody plays, the self-test's AI-only wars: then it simply fights)
            ServerPlayer p = ethan.warmachines.WarManager.him(sl.getServer());
            boolean alive = p != null && p.isAlive() && p.level() == sl;
            boolean withArmy = p == null || alive && ethan.warmachines.WarManager.withTheArmy(p);
            patrol = false;
            if (alive && !him && !withArmy) {
                if (mode != Mode.CALL) {
                    if (p.getUUID() != null && !p.getUUID().equals(owner)) { if (owner != null) CAPTAINS.remove(owner); owner = p.getUUID(); CAPTAINS.put(owner, this); }
                    descended = false; hovered = false; landedLogged = false;
                    setMode(Mode.CALL);
                    warFetches++;
                    captain("the war: he is not with the army, so the Captain goes to fetch him (" + (int) p.position().distanceTo(position()) + " blocks away)");
                }
            } else if (radioOrder == Order.FOLLOW_PLAYER || radioOrder == Order.RETURN_BASE) {
                // phase 14 (warfeel run, 16 Oct: his FOLLOW by radio was turned back into ATTACK CITY by the lines below): his
                // order stands; it patches itself up while it keeps to it
                warSent = true;
                if (getHealth() < getMaxHealth() && tickCount % 20 == 0) heal(getMaxHealth() * 0.02f);
            } else if (patching || getHealth() < 0.6f * getMaxHealth()) {
                // phase 14 (the self-test's withme run: the Captain was shot down 30 s into the fight and dropped him alone into
                // the city): hit hard with him aboard, it pulls back behind the army's line, is patched up there and goes back in.
                // Without him too (warfeel run, 16 Oct: alone over the city a ballista shot it down in 20 s, and he then waited
                // 2 minutes for a new one): it keeps itself alive for him
                Vec3 st = ethan.warmachines.WarManager.captainStaging();
                if (!patching) {
                    patching = true; patches++;
                    captain("hit hard" + (him ? " with him aboard" : "") + ": pulls back behind the army's line to patch up");
                    for (Entity e : getPassengers()) if (e instanceof ServerPlayer sp) sp.sendSystemMessage(net.minecraft.network.chat.Component.literal("The Captain's helicopter is hit hard: it pulls back to patch up, then goes back in"), true);
                }
                if (st != null && !(mode == Mode.TRANSIT && target != null && target.distanceToSqr(st) < 4) && !(mode == Mode.HOVER && flat(st).subtract(flat(position())).length() < 12))
                    transit(st, 40, Mode.HOVER);
                if (st == null || flat(st).subtract(flat(position())).length() < 30) heal(getMaxHealth() * 0.04f);
                if (getHealth() >= 0.9f * getMaxHealth()) { patching = false; captain("patched up: back to the fight"); setMode(Mode.HOVER); }
            } else if ((him || p != null) && !ethan.warmachines.WarManager.frontReady()) {
                // phase 14 (warfeel run, 16 Oct: without him it flew ahead of the army, alone over the city, and the ballistas
                // shot it down twice): with him aboard or not, it goes in with the army, never ahead of it
                Vec3 st = ethan.warmachines.WarManager.captainStaging();
                if (st != null && !(mode == Mode.TRANSIT && target != null && target.distanceToSqr(st) < 4) && !(mode == Mode.HOVER && flat(st).subtract(flat(position())).length() < 12)) {
                    transit(st, 40, Mode.HOVER);
                    captain((him ? "with him aboard" : "the war") + ": waits behind the army's line until the army stands outside the city");
                }
            } else if (p != null && !alive) {
                // dead: it waits where it is for him to come back (then it fetches him)
                if (mode == Mode.ATTACK || mode == Mode.CALL || mode == Mode.FOLLOW) { holdAlt = Double.NaN; setMode(Mode.HOVER); captain("he is down: waits for him"); }
            } else if (!warSent || mode == Mode.PARKED || mode == Mode.HOVER || mode == Mode.FOLLOW || mode == Mode.LAND || mode == Mode.ORBIT || mode == Mode.CALL
                    || mode == Mode.TRANSIT && !him) {
                if (!warSent) warFlights++;
                captain("the war: flies to the fight" + (him ? " with him aboard" : " (he is with the army)"));
                warSent = true;
                order(Order.ATTACK_CITY);
            }
        } else {
            radioOrder = null;
            if (warSent) {
                warSent = false;
                if (mode == Mode.ATTACK || mode == Mode.ORBIT || mode == Mode.HOVER) { captain("the war is over: back to the helipad"); returnBase(); }
            }
            if (him && !patrol && (mode == Mode.PARKED || mode == Mode.HOVER || mode == Mode.FOLLOW)) {
                patrol = true;
                captain("the player is aboard: a patrol round here");
                orbit(position(), 40, 30, 0);
            } else if (!him && patrol && mode == Mode.ORBIT) {
                patrol = false;
                captain("the player got off: back to the helipad");
                returnBase();
            }
        }
    }

    /** Self-test: wars the Captain's helicopter was sent to; times in a war it went to fetch him; times it pulled back to patch up. */
    public static int warFlights, warFetches, patches;
    /** Hit hard with him aboard in a war: pulling back behind the army's line to be patched up (phase 14). */
    private boolean patching;

    /** Phase 14: with him aboard in a war the Captain's helicopter is armoured (a third of the damage): it is his ride, not a target that drops him in the city. */
    @Override
    protected float damageTakenScale(DamageSource source) {
        float sc = super.damageTakenScale(source);
        if (isCaptain() && ethan.warmachines.WarManager.running()) for (Entity e : getPassengers()) if (e instanceof Player) return sc / 3f;
        return sc;
    }

    /** Every Captain's helicopter loaded in this world now (alive). */
    public static List<Helicopter> captainsLoaded(ServerLevel sl) {
        List<Helicopter> out = new ArrayList<>();
        for (Helicopter h : CAPTAINS.values()) if (h.isAlive() && !h.isRemoved() && h.level() == sl && !out.contains(h)) out.add(h);
        if (helipad != null)
            for (Helicopter h : sl.getEntitiesOfClass(Helicopter.class, new AABB(helipad, helipad).inflate(600, 300, 600), h -> h.isCaptain() && h.isAlive()))
                if (!out.contains(h)) out.add(h);
        return out;
    }

    /**
     * Phase 11F: one Captain's helicopter waits on the base's helipad: made when the base is built and at the start of every
     * war if there is none (make = true), and again 120 s after one is destroyed (war or peace). Never two: an extra one (an old save
     * loaded next to a new one) without him aboard is taken away with its crew. Returns the one there is, or null (no
     * helipad, its ground not loaded, or the 120 s not over yet). Server.
     */
    public static Helicopter ensureCaptain(ServerLevel sl, boolean make) {
        if (helipad == null) return null;
        List<Helicopter> have = captainsLoaded(sl);
        if (have.size() > 1) {
            Helicopter keep = have.get(0);
            for (Helicopter h : have) for (Entity e : h.getPassengers()) if (e instanceof Player) keep = h;
            for (Helicopter h : have) {
                if (h == keep) continue;
                boolean him = false;
                for (Entity e : h.getPassengers()) if (e instanceof Player) him = true;
                if (him) continue;
                for (Entity e : new ArrayList<>(h.getPassengers())) { e.stopRiding(); e.discard(); }
                h.captain("a second Captain's helicopter: taken away");
                h.discard();
            }
            return keep;
        }
        if (!have.isEmpty()) return have.get(0);
        long now = sl.getGameTime();
        // in a war 10 s (he waits for it: the fight waits for him), else 120 s
        boolean lostWait = captainLostAt >= 0 && now - captainLostAt < (ethan.warmachines.WarManager.running() ? 200 : CAPTAIN_COOLDOWN) && now >= captainLostAt;
        // in peace only a destroyed one is replaced (a Captain flown far off is not loaded, but it is not gone either)
        if (lostWait || !make && captainLostAt < 0) return null;
        BlockPos pad = BlockPos.containing(helipad);
        if (!(make ? sl.hasChunkAt(pad) : sl.isPositionEntityTicking(pad))) return null;
        UUID who = null;
        for (ServerPlayer p : sl.players()) if (!p.isSpectator()) { who = p.getUUID(); break; }
        if (who == null && !sl.players().isEmpty()) who = sl.players().get(0).getUUID();
        float yaw = 180f;
        Helicopter h = spawnGunship(sl, helipad, yaw, true, who);
        if (h == null) return null;
        h.home = helipad;
        h.mode = Mode.PARKED;
        h.modeSince = now;
        if (who != null) CAPTAINS.put(who, h);
        captainLostAt = -1;
        captainsMade++;
        h.captain("waits on the helipad at " + pad.toShortString() + (make ? "" : " (after the last was destroyed)"));
        return h;
    }

    private void callStep(ServerLevel sl, long now, Vec3 pos, double gy) {
        ServerPlayer p = ownerPlayer(sl);
        if (p == null) { setMode(Mode.HOVER); return; }
        if (p.getVehicle() == this && seatOf(p) == 1) {
            captain("the player boarded seat 1");
            callPoint = position();
            setMode(Mode.FOLLOW);
            return;
        }
        Vec3 to = flat(p.position()).subtract(flat(pos));
        double d = to.length();
        Vec3 vel;
        double wantY;
        float wantYaw = getYRot();
        if (d > 10 && !descended) {
            double ahead = groundAt(getX() + vx * 25, getZ() + vz * 25);
            wantY = Math.max(gy, ahead) + 40;
            vel = to.scale(Math.min(FWD, d * 0.04 + 0.05) / d);
            wantYaw = yawTo(to);
        } else {
            // above him: come down, hover 3 above the ground, land if it is flat, and wait with the ramp seat free
            if (!descended) { descended = true; waitUntil = now + CALL_WAIT; landSpot = openSpotNear(sl, p, false); captain("arrived above the player; descending"
                    + (landSpot != null ? " to open ground at " + BlockPos.containing(landSpot).toShortString() + " (he is under a roof)" : "")); }
            // phase 14 (T-WH6: he came back to life inside a base building and it landed on the roof above him): under a
            // roof it lands on the nearest open ground at his own level and tells him where
            if (landSpot != null && now % 40 == 0) {
                Vec3 dl = landSpot.subtract(p.position());
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal("The Captain's helicopter is waiting outside: " + Math.round(dl.horizontalDistance())
                        + " blocks " + compass(dl) + " of you - walk out to it"), true);
            }
            Vec3 spot = landSpot != null ? landSpot : p.position().add(meshDir(1, 0, 0).scale(6));
            // the spot beside him is on a roof or down a drop (T-WH6: it landed on the roof 12 above him): open ground at his level
            if (landSpot == null && !openFlat(sl, (int) Math.floor(spot.x), (int) Math.floor(spot.z), p.getY())) {
                landSpot = openSpotNear(sl, p, true);
                if (landSpot != null) { spot = landSpot; captain("the ground beside him is not at his level: lands on open ground at " + BlockPos.containing(landSpot).toShortString()); }
            }
            Vec3 tt = flat(spot).subtract(flat(pos));
            double td = tt.length();
            vel = td > 1e-3 ? tt.scale(Math.min(0.4, td * 0.05) / td) : Vec3.ZERO;
            boolean flat = flatBelow();
            wantY = flat ? gy - 1 : gy + 3;
            if (Math.abs(getY() - (gy + 3)) < 1.0 && !hovered) { hovered = true; captain("hovering 3 above the ground"); }
            if (onGround() && !landedLogged) { landedLogged = true; captain("landed; waiting with seat 1 free"); }
            // in a war it waits for him as long as it takes (it is his ride to the fight); he walked off: after him
            if (ethan.warmachines.WarManager.running()) {
                if (landSpot == null ? td > 40 : flat(p.position()).distanceTo(flat(landSpot)) > 60) { descended = false; hovered = false; landedLogged = false; landSpot = null; }
            } else if (now > waitUntil) { captain("waited 30 s; following"); callPoint = position(); setMode(Mode.FOLLOW); return; }
        }
        autopilot(vel.add(separation()), wantY, wantYaw);
    }

    private boolean hovered, landedLogged;
    /** Where it lands when he is under a roof (open ground at his level near him), else null. */
    private Vec3 landSpot;

    /** He stands under a roof (the top block over him is 3+ above his feet), or any: the nearest open, flat ground within 40 blocks at his own level, else null. */
    private Vec3 openSpotNear(ServerLevel sl, ServerPlayer p, boolean any) {
        int px = p.getBlockX(), pz = p.getBlockZ();
        double py = p.getY();
        if (!any && sl.getHeight(Heightmap.Types.MOTION_BLOCKING, px, pz) - py < 3) return null;
        for (int r = 6; r <= 40; r += 2)
            for (int k = 0; k < 24; k++) {
                double a = Math.PI * 2 * k / 24;
                int x = px + (int) Math.round(Math.cos(a) * r), z = pz + (int) Math.round(Math.sin(a) * r);
                if (!sl.hasChunkAt(new BlockPos(x, (int) py, z))) continue;
                if (openFlat(sl, x, z, py)) return new Vec3(x + 0.5, sl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5);
            }
        return null;
    }

    /** Open sky and flat ground at about height y over the whole helicopter (its centre and 8 points out to its rotor's reach). */
    private static boolean openFlat(ServerLevel sl, int x, int z, double y) {
        int g = sl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (Math.abs(g - y) > 2) return false;
        for (int[] c : new int[][]{{5, 5}, {-5, 5}, {5, -5}, {-5, -5}, {0, 7}, {0, -7}, {7, 0}, {-7, 0}}) {
            if (!sl.hasChunkAt(new BlockPos(x + c[0], (int) y, z + c[1]))) return false;
            if (Math.abs(sl.getHeight(Heightmap.Types.MOTION_BLOCKING, x + c[0], z + c[1]) - g) > 2) return false;
        }
        return true;
    }

    private static String compass(Vec3 d) {
        String[] n = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
        double deg = Math.toDegrees(Math.atan2(-d.x, d.z));
        return n[Math.floorMod((int) Math.round(deg / 45.0), 8)];
    }

    /** The ground under the skids is within 1 block of level at the four corners. */
    private boolean flatBelow() {
        double g0 = groundAt(getX(), getZ());
        for (double[] c : new double[][]{{2, 3}, {-2, 3}, {2, -3}, {-2, -3}}) {
            Vec3 w = position().add(meshDir(c[0], 0, c[1]));
            if (Math.abs(groundAt(w.x, w.z) - g0) > 1) return false;
        }
        return true;
    }

    private void captain(String what) {
        String s = "[captain] t=" + (level() instanceof ServerLevel sl ? sl.getGameTime() : 0) + " " + what;
        lastCaptainLog = s;
        captainLog.add(s);
        if (captainLog.size() > 200) captainLog.remove(0);
        System.out.println(s);
    }

    /** The Captain's orders (phase 9 radio, phase 10 base). */
    /** Phase 14: his own radio order in a war (FOLLOW or RETURN stands until he gives another or the war ends; null = the war's plan). */
    private Order radioOrder;

    /** His order by radio: in a war the Captain keeps to it (it used to be overridden by the war's plan within a second). */
    public void radioOrder(Order o) { radioOrder = o; patching = false; order(o); }

    public void order(Order o) {
        switch (o) {
            case FOLLOW_PLAYER -> { callPoint = position(); setMode(Mode.FOLLOW); }
            case ATTACK_CITY -> { attackFound = -1000; setMode(Mode.ATTACK); }
            case RETURN_BASE -> setMode(Mode.RETURN);
        }
        captain("order " + o);
    }

    /** The player's Captain helicopter if it is alive (else null). */
    public static Helicopter captainOf(ServerPlayer p) {
        Helicopter h = CAPTAINS.get(p.getUUID());
        return h != null && h.isAlive() && !h.isRemoved() ? h : null;
    }

    /** Calls the Captain: from the helipad, else from the sky 80 blocks away. At most one alive; 120 s after it is lost. */
    public static Helicopter callCaptain(ServerPlayer p) {
        ServerLevel sl = (ServerLevel) p.level();
        Vec3 from;
        if (helipad != null) from = helipad;
        else {
            Vec3 back = Vec3.directionFromRotation(0, p.getYRot() + 180f);
            Vec3 at = p.position().add(back.scale(80));
            int gy = sl.hasChunkAt(BlockPos.containing(at)) ? sl.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z)) : (int) p.getY();
            from = new Vec3(at.x, gy + 40, at.z);
        }
        return callCaptainFrom(p, from);
    }

    /** The same from a chosen point (self-test: 300 blocks away). */
    public static Helicopter callCaptainFrom(ServerPlayer p, Vec3 from) {
        ServerLevel sl = (ServerLevel) p.level();
        Helicopter h = captainOf(p);
        if (h != null) { h.descended = false; h.hovered = false; h.landedLogged = false; h.setMode(Mode.CALL); h.captain("called again"); return h; }
        Long lost = CAPTAIN_LOST.get(p.getUUID());
        long now = sl.getGameTime();
        if (lost != null && now - lost < CAPTAIN_COOLDOWN) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("The Captain's helicopter is not ready: " + (CAPTAIN_COOLDOWN - (now - lost) + 19) / 20 + " s"), true);
            return null;
        }
        float yaw = yawTo(p.position().subtract(from));
        h = spawnGunship(sl, from, yaw, true, p.getUUID());
        if (h == null) return null;
        h.home = from;
        h.rotor = 1f;
        h.descended = false;
        h.mode = Mode.CALL;
        h.modeSince = now;
        CAPTAINS.put(p.getUUID(), h);
        h.captain("called by the player from " + String.format(java.util.Locale.ROOT, "%.0f %.0f %.0f", from.x, from.y, from.z) + ", " + String.format(java.util.Locale.ROOT, "%.0f", from.distanceTo(p.position())) + " blocks away");
        return h;
    }

    /**
     * A helicopter with its crew: a PILOT (the Captain's in the gold helmet), 4 GUNNERs at the doors, 2 PARATROOPERs in
     * the cabin. For phase 10's base and phase 11's fleet. In the air if pos is above the ground (rotor running).
     */
    public static Helicopter spawnGunship(ServerLevel sl, Vec3 pos, float yaw, boolean captain, UUID owner) {
        Helicopter h = ethan.warmachines.ModEntities.HELICOPTER.create(sl, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        if (h == null) return null;
        h.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        h.setYBodyRot(yaw); h.setYHeadRot(yaw);
        if (captain) h.makeCaptain(owner);
        sl.addFreshEntity(h);
        // keep its ground loaded and ticking from the start (it may be far from every player: the Captain is called from 300 away)
        sl.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.ENDER_PEARL, new net.minecraft.world.level.ChunkPos(h.getBlockX() >> 4, h.getBlockZ() >> 4), 3);
        Soldier pilot = Soldier.spawn(sl, pos, Soldier.Kind.PILOT, BlockPos.containing(pos), captain ? Soldier.GOLD : Soldier.CAMO);
        if (pilot != null) h.board(pilot, 0);
        for (int i = 0; i < 4; i++) {
            Soldier g = Soldier.spawn(sl, pos, Soldier.Kind.GUNNER, BlockPos.containing(pos), -1);
            if (g != null) { g.aircrewHelmet(); h.board(g, h.firstDoorSeat() + i); }
        }
        for (int i = 0; i < 2; i++) {
            Soldier pa = Soldier.spawn(sl, pos, Soldier.Kind.PARATROOPER, BlockPos.containing(pos), Soldier.CAMO);
            if (pa != null) h.board(pa, h.firstCabinSeat() + i);
        }
        if (h.heightAboveGround() > 1.0) h.rotor = 1f;   // spawned in the air: already flying
        return h;
    }

    // ------------------------------------------------------------------ saving
    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("HeliCaptain", isCaptain());
        if (owner != null) out.putString("HeliOwner", owner.toString());
        out.putInt("HeliMode", mode.ordinal());
        if (home != null) { out.putDouble("HeliHomeX", home.x); out.putDouble("HeliHomeY", home.y); out.putDouble("HeliHomeZ", home.z); }
        // phase 11E: the order's destination and shape too (a TRANSIT or ORBIT reloaded without them had no target)
        if (target != null) { out.putDouble("HeliTargetX", target.x); out.putDouble("HeliTargetY", target.y); out.putDouble("HeliTargetZ", target.z); }
        out.putInt("HeliNext", next.ordinal());
        out.putDouble("HeliAlt", altitude);
        out.putDouble("HeliRadius", radius);
        out.putDouble("HeliPhase", phase);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(DATA_CAPTAIN, in.getBooleanOr("HeliCaptain", false));
        in.getString("HeliOwner").ifPresent(s -> { try { owner = UUID.fromString(s); } catch (IllegalArgumentException ignored) {} });
        int m = in.getIntOr("HeliMode", 0);
        mode = Mode.values()[Mth.clamp(m, 0, Mode.values().length - 1)];
        if (mode == Mode.CALL || mode == Mode.DROP) mode = Mode.HOVER;
        double hx = in.getDoubleOr("HeliHomeX", Double.NaN);
        if (!Double.isNaN(hx)) home = new Vec3(hx, in.getDoubleOr("HeliHomeY", 0), in.getDoubleOr("HeliHomeZ", 0));
        double tx = in.getDoubleOr("HeliTargetX", Double.NaN);
        if (!Double.isNaN(tx)) target = new Vec3(tx, in.getDoubleOr("HeliTargetY", 0), in.getDoubleOr("HeliTargetZ", 0));
        int nx = in.getIntOr("HeliNext", Mode.HOVER.ordinal());
        next = Mode.values()[Mth.clamp(nx, 0, Mode.values().length - 1)];
        if (next == Mode.CALL || next == Mode.DROP) next = Mode.HOVER;
        altitude = in.getDoubleOr("HeliAlt", 35);
        radius = Math.max(5, in.getDoubleOr("HeliRadius", 35));
        phase = in.getDoubleOr("HeliPhase", 0);
        // a flight order whose destination was not saved (older saves): go home rather than fly to nothing
        if (target == null && mode == Mode.TRANSIT) mode = home != null ? Mode.RETURN : Mode.HOVER;
    }

    /** Self-test: forget the Captain bookkeeping between checks. */
    public static void resetCaptains() { CAPTAINS.clear(); CAPTAIN_LOST.clear(); captainLostAt = -1; }

    /** Self-test: every AI helicopter flying now. */
    public static List<Helicopter> fleet() { return FLEET; }

    /** Every passenger seat, for the self-test log: "0=pilot 1=gunner ...". */
    public String seatsText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < seats(); i++) {
            Entity e = occupant(i);
            sb.append(i).append('=').append(e == null ? "-" : e instanceof Player ? "PLAYER" : e instanceof Soldier so ? so.kind().name() : e.getType().toShortString()).append(' ');
        }
        return sb.toString().trim();
    }

    /** Gun yaw for drawing an empty or player gun seat (world yaw). */
    public float drawGunYaw(int s, float partial) {
        Entity e = occupant(s);
        if (e instanceof Player p) return clampGunYaw(s, p.getViewYRot(partial));
        return gunOutYaw(s);
    }

    public float drawGunPitch(int s, float partial) {
        Entity e = occupant(s);
        if (e instanceof Player p) return clampGunPitch(s, p.getViewXRot(partial));
        return 12f;
    }

    @SuppressWarnings("unused")
    private static AABB box(Vec3 a, double r) { return new AABB(a, a).inflate(r); }
}
