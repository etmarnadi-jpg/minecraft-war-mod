package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Shooting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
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
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The fighter jet (war phase 3, SPEC-03 / SPEC-00 numbers): HP 250, hitbox 2.4 x 1.6, stall 0.7, cruise 1.8 (throttle
 * 0.6), max 2.8 blocks/tick. Flies smoothly: every angle eases toward its target each tick (yaw at most 3.0, pitch 2.2,
 * roll 6 degrees a tick), banks into turns by itself (roll = yaw rate x 14, at most 75), throttle on W/S, stalls
 * gently, takes off at 1.0 with the nose 8+ degrees up, lands with the gear down. Twin cannons (use key): one round a
 * tick from alternating wing roots, damage 4, range 300, spread 0.4, converging at 150 blocks; 60 rounds then 40 ticks
 * to cool (the jet's reload), infinite ammo. Missiles on F: 4 on twin rails under the pylons, one every 40 ticks, 300
 * ticks to reload all 4 after the last, guided toward the entity under the crosshair within 150 blocks. One bomb on
 * Space (in the air only): falls with the jet's speed, 1500 ticks (75 s) to the next. Ethan, 12 Oct (SPEC-03 "ADDED").
 *
 * Who moves it: a player pilot's own game (like every vehicle a player drives in Minecraft); the server for the AI
 * ({@link #autopilot(float, float, float)}, phase 11) and for a jet with nobody in it. The flight code is the same
 * ({@link #flight}). Mesh space (shared with the renderer): blocks, +x right wing, +y up, -z nose, y = 0 is the ground
 * under the wheels; the model turns about (0, PIVOT_Y, 0).
 */
public class FighterJet extends Machine {
    // ---- numbers (SPEC-00 "Jet") ----
    public static final double STALL = 0.7, CRUISE = 1.8, MAX = 2.8, LIFTOFF = 1.0, LEVEL = 1.0, GEAR_SPEED = 0.9;
    public static final float MAX_YAW_RATE = 3.0f, MAX_PITCH_RATE = 2.2f, ROLL_RATE = 5.5f, MAX_ROLL = 75f, PITCH_LIMIT = 80f;
    public static final float THROTTLE_STEP = 0.012f;
    /**
     * Ethan, 15 Oct 2026 (phase 11E): the take-off is W alone. On the runway W brings the throttle to full in 2 s
     * (GROUND_THROTTLE_STEP a tick); at LIFTOFF speed with W held the jet lifts off by itself and climbs at AUTO_CLIMB degrees
     * nose-up (eased like every pitch change), whatever the mouse says. The climb hands over to the mouse smoothly (over
     * AUTO_FADE ticks) once he moves the mouse up or down more than AUTO_MOUSE degrees from where it was at lift-off, or
     * the jet is AUTO_HANDOVER blocks above the runway. Before: lift-off needed the mouse pitched up 8 degrees at speed 1.0.
     */
    public static final float GROUND_THROTTLE_STEP = 0.025f, AUTO_CLIMB = 12f, AUTO_MOUSE = 4f;
    public static final double AUTO_HANDOVER = 30;
    public static final int AUTO_FADE = 50;
    /** Self-test: take-offs by the W-only lift-off. */
    public static int autoLiftoffs;
    /** The W-only climb's share of the nose's aim (1 = the climb, 0 = the mouse), the runway's height and the mouse at lift-off. */
    private float assist;
    private boolean assistFading;
    private double liftY;
    private float liftMouse;
    public static final int HEAT_ROUNDS = 60, COOL_TICKS = 40, GEAR_TICKS = 12;
    public static final float GUN_DAMAGE = 4f, GUN_SPREAD = 0.4f;
    public static final double GUN_RANGE = 300, CONVERGE = 150;

    // ---- mesh-space points ----
    public static final double PIVOT_Y = 1.6;
    /** Where the rider sits (the riding point; the pilot's eyes are about 1 block above it). */
    public static final double[] SEAT = {0, 1.66, -3.3};
    /** The two cannons at the wing roots. */
    public static final double[] GUN_L = JetGeometry.GUN_L, GUN_R = JetGeometry.GUN_R;
    public static final double[][] MISSILE_POS = JetGeometry.MISSILE_POS;
    public static final double[] BOMB_POS = JetGeometry.BOMB_POS;

    private static final EntityDataAccessor<Float> DATA_THROTTLE = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ROLL = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_GEAR = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_HEAT = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_OVERHEAT = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SPEED = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_MISSILES = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MSL_RELOAD = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_BOMB = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_FIRING = SynchedEntityData.defineId(FighterJet.class, EntityDataSerializers.INT);

    // ---- missiles and the bomb (SPEC-03 "ADDED 12 Oct", SPEC-00 Jet row) ----
    public static final int MISSILES = 4, MISSILE_GAP = 40, MISSILE_RELOAD = 300, BOMB_RELOAD = 1500;
    public static final double MISSILE_LOCK_RANGE = 150, MISSILE_LOCK_DEG = 3.5;
    private int missiles = MISSILES;
    private long missileUntil = -1, lastMissileAt = -1000, missileReloadUntil;
    private LivingEntity missileBy;
    private boolean bombLoaded = true;
    private long bombReadyAt;
    public static int missilesFired, bombsDropped, bombRefused;
    public static long lastMissileTick, missileReloadStart, missileReloadDone, lastBombTick, bombReloadedTick;
    public static Entity lastMissileTarget;
    public static Vec3 lastMissileDir0, lastBombRelease, lastBombVel;

    // ---- flight state (on the side that moves the jet; the others read the synced copies) ----
    /** Airspeed, blocks per tick. */
    public double spd;
    /** 0..1. */
    public float throttle;
    /** Bank, degrees, positive = right wing down. rollO = last tick's. */
    public float roll, rollO;
    /** Gear extension 0 (up) .. 1 (down), animated over 12 ticks; gearO = last tick's. */
    public float gear = 1f, gearO = 1f;
    public float yawRate, pitchRate;
    private double sink;
    private boolean gearWant = true;
    /** Crash damage measured by the pilot's game, sent to the server with the next control message. */
    public float pendingImpact;
    /** For screenshots: holds the jet still where it is (no flight), afterburner/gear from the fields. */
    public boolean display;

    // ---- AI (phase 11) ----
    private float apYaw, apPitch, apThrottle;
    private int apUntil = -1;
    private Vec3 aiAim;

    // ---- guns (server) ----
    private long triggerUntil = -1, overheatUntil, lastRoundAt = -100;
    private LivingEntity triggerBy;
    private float heat;
    private boolean leftNext = true;

    // ---- eject ----
    private int ejectedAt = -1;

    // ---- self-test counters ----
    public static int rounds, overheats, landings, hardLandings, wallHits, ejects, unmannedCrashes, chunkHolds, noseStops;
    /** The nose's height (mesh) where a wall ahead stops it on the ground: above the 1.1 step it climbs lips with. */
    private static final double[] NOSE_PROBE_Y = {1.3, 2.0};
    public static long lastRoundTick, lastOverheatTick, burstStartTick;
    public static int roundsAtOverheat, roundsWhileCooling;
    public static float lastImpactDamage;
    public static double lastTouchdownDescent, lastTouchdownSpeed;

    public FighterJet(EntityType<? extends FighterJet> type, Level level) {
        super(type, level);
        setNoGravity(true);   // the flight code makes its own lift and sink (and no server "flying vehicle" kick)
        // a Mob's look control levels its pitch every tick on the server, which would pin an AI or empty jet's nose
        this.lookControl = new net.minecraft.world.entity.ai.control.LookControl(this) {
            @Override protected boolean resetXRotOnTick() { return false; }
        };
    }

    /** Holds the jet still for a picture: throttle (afterburner above 0.7), bank and gear as given. */
    public void displayPose(float thr, float bank, boolean gearDown) {
        display = true;
        throttle = thr;
        roll = rollO = bank;
        gearWant = gearDown;
        gear = gearO = gearDown ? 1f : 0f;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 250.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.STEP_HEIGHT, 1.1)   // spec 07B: taxiing over lips and slabs (on the ground only; flight unchanged)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.CAMERA_DISTANCE, 17.0)   // third person: the camera sits behind the whole 15-block jet
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_THROTTLE, 0f);
        builder.define(DATA_ROLL, 0f);
        builder.define(DATA_GEAR, true);
        builder.define(DATA_HEAT, 0f);
        builder.define(DATA_OVERHEAT, 0);
        builder.define(DATA_SPEED, 0f);
        builder.define(DATA_MISSILES, MISSILES);
        builder.define(DATA_MSL_RELOAD, 0);
        builder.define(DATA_BOMB, 0);
        builder.define(DATA_FIRING, 0);
    }

    /** Missiles on the rails (0..4), ticks until the 4 are back (0 = not reloading), ticks until the bomb is back (0 = on the rack). */
    public int missilesShown() { return entityData.get(DATA_MISSILES); }
    public int missileReloadShown() { return entityData.get(DATA_MSL_RELOAD); }
    public int bombReloadShown() { return entityData.get(DATA_BOMB); }
    /** The wing that fired this tick: 0 none, 1 left, 2 right (muzzle flash). */
    public int firingShown() { return entityData.get(DATA_FIRING); }

    @Override protected float topSpeed() { return 0.3f; }          // not used: the jet has its own flight
    @Override protected float turnPerTick() { return MAX_YAW_RATE; }
    @Override protected int seats() { return 1; }
    /** Ethan, 16 Oct 2026: any jet, from the hangars or his kit, is his to fly. */
    @Override public boolean playerDrives() { return true; }
    @Override protected Item dropItem() { return ModItems.FIGHTER_JET; }
    @Override protected float crushDamageAt(double speed) { return 0f; }   // no ramming damage to others
    @Override protected float deathBlast() { return 2f; }                  // only when HP hits 0
    @Override public int maxClimb() { return 0; }                           // a jet does not climb walls
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 256.0 * 256.0; }

    // ------------------------------------------------------------------ synced views
    /** Gear wanted down (pilot's game: sent to the server). */
    public boolean gearWanted() { return gearWant; }

    /** Heat 0..1 of the cannons (1 while cooling after an overheat). */
    public float heatShown() { return entityData.get(DATA_HEAT); }
    /** Ticks left to cool after an overheat (0 = guns ready). */
    public int overheatShown() { return entityData.get(DATA_OVERHEAT); }
    /** Throttle as everyone sees it (the pilot's own game uses its own value). */
    public float throttleShown() { return isLocalInstanceAuthoritative() ? throttle : entityData.get(DATA_THROTTLE); }
    public float speedShown() { return isLocalInstanceAuthoritative() ? (float) spd : entityData.get(DATA_SPEED); }

    // ------------------------------------------------------------------ geometry
    private final Quaternionf q = new Quaternionf();
    private final Vector3f tmp = new Vector3f();

    /** A mesh-space point in the world, with the jet's current heading, pitch and bank. */
    public Vec3 meshToWorld(double mx, double my, double mz) {
        q.identity().rotateY((float) Math.toRadians(180f - getYRot()))
                .rotateX((float) Math.toRadians(-getXRot()))
                .rotateZ((float) Math.toRadians(-roll));
        q.transform(tmp.set((float) mx, (float) (my - PIVOT_Y), (float) mz));
        return new Vec3(getX() + tmp.x, getY() + PIVOT_Y + tmp.y, getZ() + tmp.z);
    }

    /** The nose direction (unit vector). */
    public Vec3 noseDir() {
        double yaw = Math.toRadians(getYRot()), p = Math.toRadians(-getXRot());
        double c = Math.cos(p);
        return new Vec3(-Math.sin(yaw) * c, Math.sin(p), Math.cos(yaw) * c);
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        return meshToWorld(SEAT[0], SEAT[1], SEAT[2]);
    }

    /** In the air the pilot is thrown up and clear of the jet; on the ground he steps down beside the cockpit. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (!onGround()) return meshToWorld(0, 4.5, -3.3);
        return super.getDismountLocationForPassenger(passenger);
    }

    // ------------------------------------------------------------------ AI hook (phase 11)
    /**
     * For an AI pilot: fly toward this heading (Minecraft yaw), nose pitch (degrees, positive = nose UP) and throttle
     * 0..1. Lasts 5 ticks; call it every tick or every few. Same smooth flight as a player: angles ease, it banks by
     * itself, takes off from the ground once fast enough with the nose 8+ up. Ignored while a player flies it.
     */
    public void autopilot(float desiredYaw, float desiredPitch, float throttle01) {
        apYaw = desiredYaw;
        apPitch = Mth.clamp(desiredPitch, -PITCH_LIMIT, PITCH_LIMIT);
        apThrottle = Mth.clamp(throttle01, 0f, 1f);
        apUntil = tickCount + 5;
    }

    /** Machine's two-number autopilot (yaw, throttle): level flight for a jet. */
    @Override
    public void autopilot(float wantedYaw, float throttle01) { autopilot(wantedYaw, 0f, throttle01); }

    @Override
    public void autopilotStop() { apUntil = -1; }

    /** For an AI gunner: hold the trigger for 2 ticks, aiming the cannons at this point. */
    public void aiFire(Vec3 aimPoint) {
        aiAim = aimPoint;
        triggerHeld(this);
    }

    // ------------------------------------------------------------------ guns
    /** The trigger is held (pilot's use key, or the AI): fires one round a tick for the next 2 ticks. */
    public void triggerHeld(LivingEntity by) {
        if (level() instanceof ServerLevel sl) {
            triggerUntil = sl.getGameTime() + 2;
            triggerBy = by;
        }
    }

    private void gunsTick(ServerLevel sl) {
        long now = sl.getGameTime();
        if (overheatUntil > 0 && now >= overheatUntil) { overheatUntil = 0; heat = 0; }
        boolean trigger = now <= triggerUntil && triggerBy != null && triggerBy.isAlive();
        if (trigger && overheatUntil == 0) fireRound(sl, now);
        else if (overheatUntil == 0 && heat > 0 && now - lastRoundAt > 5) heat = Math.max(0f, heat - 0.5f);
        entityData.set(DATA_HEAT, overheatUntil > 0 ? 1f : heat / HEAT_ROUNDS);
        entityData.set(DATA_OVERHEAT, overheatUntil > 0 ? (int) (overheatUntil - now) : 0);
        entityData.set(DATA_FIRING, now - lastRoundAt <= 1 ? (leftNext ? 2 : 1) : 0);
        ordnanceTick(sl, now);
    }

    // ------------------------------------------------------------------ missiles and the bomb
    /** F is held (pilot) or tapped: fires a missile now if one is ready, then one every 40 ticks while held. */
    public void missileHeld(LivingEntity by) {
        if (level() instanceof ServerLevel sl) {
            long now = sl.getGameTime();
            // the client says "held" every client tick; a frame hitch on a busy client left up to 5 server ticks without one
            // (measured), so the hold lasts 6 ticks (a 2-tick window let a hitch push the next launch 2 ticks late: 42, not 40)
            if (now - lastHeldAt > 1 && now - lastHeldAt < 20) heldGapMax = Math.max(heldGapMax, now - lastHeldAt);
            lastHeldAt = now;
            missileUntil = now + 6;
            missileBy = by;
        }
    }

    private long lastHeldAt = -1000;
    /** Self-test: the longest gap (server ticks) between two "F held" messages from the client. */
    public static long heldGapMax;

    /** Space (the pilot): drops the bomb if it is on the rack and the jet is in the air. */
    public void bombPressed(Player by) {
        if (getControllingPassenger() == by && level() instanceof ServerLevel sl) releaseBomb(sl, by);
    }

    /** For an AI pilot (phase 11): a missile at this target (null = straight ahead), same 40-tick gap and reload. */
    public boolean fireMissile(Entity target) {
        if (!(level() instanceof ServerLevel sl)) return false;
        long now = sl.getGameTime();
        if (missiles <= 0 || now - lastMissileAt < MISSILE_GAP) return false;
        LivingEntity shooter = getControllingPassenger() != null ? getControllingPassenger() : this;
        launchMissile(sl, now, shooter, target, position().add(noseDir().scale(300)));
        return true;
    }

    /** For an AI pilot (phase 11): drops the bomb (false if it is not loaded or the jet is on the ground). */
    public boolean dropBomb() {
        if (!(level() instanceof ServerLevel sl)) return false;
        return releaseBomb(sl, getControllingPassenger() != null ? getControllingPassenger() : this);
    }

    private void ordnanceTick(ServerLevel sl, long now) {
        if (missiles == 0 && missileReloadUntil > 0 && now >= missileReloadUntil) {
            missiles = MISSILES;
            missileReloadUntil = 0;
            missileReloadDone = now;
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.PLAYERS, 1f, 0.8f);
        }
        if (now <= missileUntil && missileBy != null && missileBy.isAlive() && missiles > 0 && now - lastMissileAt >= MISSILE_GAP) {
            Entity target = pickTarget(missileBy);
            Vec3 point = missileBy instanceof net.minecraft.server.level.ServerPlayer sp ? ethan.warmachines.Projectiles.aimPoint(sp, 300)
                    : position().add(noseDir().scale(300));
            launchMissile(sl, now, missileBy, target, point);
        }
        if (!bombLoaded && now >= bombReadyAt) {
            bombLoaded = true;
            bombReloadedTick = now;
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 0.8f, 0.7f);
        }
        entityData.set(DATA_MISSILES, missiles);
        entityData.set(DATA_MSL_RELOAD, missileReloadUntil > 0 ? (int) Math.max(0, missileReloadUntil - now) : 0);
        entityData.set(DATA_BOMB, bombLoaded ? 0 : (int) Math.max(1, bombReadyAt - now));
    }

    /** The living thing under the shooter's crosshair within 150 blocks (within 3.5 degrees, in plain sight), or null. */
    private Entity pickTarget(LivingEntity by) {
        Vec3 eye = by.getEyePosition(), look = by.getLookAngle();
        Entity best = null;
        double bestAng = MISSILE_LOCK_DEG;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(eye, eye).inflate(MISSILE_LOCK_RANGE),
                e -> e.isAlive() && e != by && e != this && !e.isSpectator() && e.getRootVehicle() != this)) {
            Vec3 c = e.getBoundingBox().getCenter();
            Vec3 to = c.subtract(eye);
            double d = to.length();
            if (d > MISSILE_LOCK_RANGE || d < 4) continue;
            double ang = Math.toDegrees(Math.acos(Mth.clamp(to.scale(1 / d).dot(look), -1.0, 1.0)));
            if (ang >= bestAng) continue;
            var hit = level().clip(new net.minecraft.world.level.ClipContext(eye, c, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, by));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            best = e;
            bestAng = ang;
        }
        return best;
    }

    private void launchMissile(ServerLevel sl, long now, LivingEntity by, Entity target, Vec3 point) {
        int i = MISSILES - missiles;
        double[] m = MISSILE_POS[i];
        Vec3 lead = by instanceof Player ? new Vec3(getX() - xo, getY() - yo, getZ() - zo) : Vec3.ZERO;
        Vec3 from = meshToWorld(m[0], m[1], m[2]).add(lead);
        Vec3 dir0 = noseDir();
        var visual = Ordnance.spawn(sl, Ordnance.MISSILE, from);
        ethan.warmachines.Projectiles.launchMissile(by, from, dir0, target, point, visual);
        missiles--;
        lastMissileAt = now;
        missilesFired++;
        lastMissileTick = now;
        lastMissileTarget = target;
        lastMissileDir0 = dir0;
        if (missiles == 0) { missileReloadUntil = now + MISSILE_RELOAD; missileReloadStart = now; }
        sl.playSound(null, from.x, from.y, from.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 3f, 0.55f);
        sl.playSound(null, from.x, from.y, from.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2f, 0.5f);
    }

    private boolean releaseBomb(ServerLevel sl, LivingEntity by) {
        if (!bombLoaded || onGround()) { bombRefused++; return false; }
        long now = sl.getGameTime();
        boolean pilotMoves = by instanceof Player && by.getVehicle() == this;
        // a player's jet is moved by his game, so the server's own motion is zero: the bomb leaves at the speed he reports, along the nose
        Vec3 vel = pilotMoves ? noseDir().scale(spd) : getDeltaMovement();
        Vec3 from = meshToWorld(BOMB_POS[0], BOMB_POS[1], BOMB_POS[2]).add(pilotMoves ? vel : Vec3.ZERO);
        var visual = Ordnance.spawn(sl, Ordnance.BOMB, from);
        ethan.warmachines.Projectiles.dropBomb(by, from, vel, visual);
        bombLoaded = false;
        bombReadyAt = now + BOMB_RELOAD;
        bombsDropped++;
        lastBombTick = now;
        lastBombRelease = from;
        lastBombVel = vel;
        sl.playSound(null, from.x, from.y, from.z, SoundEvents.PISTON_CONTRACT, SoundSource.PLAYERS, 1.5f, 0.6f);
        return true;
    }

    private void fireRound(ServerLevel sl, long now) {
        LivingEntity shooter = triggerBy;
        double[] g = leftNext ? GUN_L : GUN_R;
        leftNext = !leftNext;
        // the pilot's game moves the jet: the server is a tick behind, so put the gun where the pilot sees it
        Vec3 lead = shooter instanceof Player ? new Vec3(getX() - xo, getY() - yo, getZ() - zo) : Vec3.ZERO;
        Vec3 muzzle = meshToWorld(g[0], g[1], g[2]).add(lead);
        Vec3 aim;
        if (shooter instanceof Player p && p.getVehicle() == this) aim = p.getEyePosition().add(lead).add(p.getLookAngle().scale(CONVERGE));
        else if (aiAim != null) aim = aiAim;
        else aim = muzzle.add(noseDir().scale(CONVERGE));
        Vec3 dir = aim.subtract(muzzle);
        dir = dir.lengthSqr() < 1e-6 ? noseDir() : dir.normalize();
        Shooting.cannonRound(shooter, muzzle, dir, GUN_RANGE, GUN_SPREAD, GUN_DAMAGE, rounds % 3 == 0);
        if (lastOverheatTick > 0 && now > lastOverheatTick && now - lastOverheatTick < COOL_TICKS) roundsWhileCooling++;
        rounds++;
        if (now - lastRoundTick > 1) burstStartTick = now;
        lastRoundTick = now;
        lastRoundAt = now;
        heat += 1f;
        sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 0.45f, 1.9f + random.nextFloat() * 0.15f);
        if (rounds % 4 == 0) sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.06f, 2.0f);
        if (heat >= HEAT_ROUNDS) {
            overheatUntil = now + COOL_TICKS;
            overheats++;
            lastOverheatTick = now;
            roundsAtOverheat = rounds;
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.7f, 1.2f);
        }
    }

    // ------------------------------------------------------------------ riding
    /** The jet has its own flight; nothing of the machines' ground steering or climbing. */
    @Override
    protected void tickRidden(Player player, Vec3 input) {}

    @Override
    protected void removePassenger(Entity passenger) {
        boolean eject = !onGround() && !isRemoved() && isAlive() && passenger instanceof Player;
        super.removePassenger(passenger);
        if (eject && !level().isClientSide()) {
            ejectedAt = tickCount;
            ejects++;
            ((Player) passenger).addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0));
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.2f, 0.7f);
        }
    }

    // ------------------------------------------------------------------ tick
    @Override
    public void tick() {
        long t0 = System.nanoTime();
        rollO = roll;
        gearO = gear;
        super.tick();   // flight runs in here (travel) on the side that moves the jet
        boolean auth = isLocalInstanceAuthoritative();
        if (!auth && level().isClientSide()) {
            roll = entityData.get(DATA_ROLL);
            throttle = entityData.get(DATA_THROTTLE);
            spd = entityData.get(DATA_SPEED);
        }
        boolean down = auth ? gearWant : entityData.get(DATA_GEAR);
        gear = Mth.clamp(gear + (down ? 1f : -1f) / GEAR_TICKS, 0f, 1f);
        resetFallDistance();
        for (Entity p : getPassengers()) p.resetFallDistance();
        if (level() instanceof ServerLevel sl && !isRemoved()) {
            if (auth) {   // the server moves it (AI or nobody): it tells the others
                entityData.set(DATA_THROTTLE, throttle);
                entityData.set(DATA_ROLL, roll);
                entityData.set(DATA_GEAR, gearWant);
                entityData.set(DATA_SPEED, (float) spd);
            }
            gunsTick(sl);
            if (getY() < level().getMinY() - 32) discard();
        }
        PerfStats.of(level()).add("jet", t0);
    }

    /** The pilot's game reports throttle, speed, bank, gear and any crash damage (server). */
    public void control(net.minecraft.server.level.ServerPlayer from, float thr, float speed, float bank, boolean gearDown, boolean trigger, float impact) {
        if (getControllingPassenger() != from) return;
        // the trigger state comes with every control message: held keeps the guns going through a few late messages
        // (a busy pilot's game can miss server ticks), released stops them at once
        if (level() instanceof ServerLevel sl) {
            if (trigger) { triggerUntil = sl.getGameTime() + 5; triggerBy = from; }
            else if (triggerBy == from) triggerUntil = -1;
        }
        throttle = Mth.clamp(thr, 0f, 1f);
        spd = Mth.clamp(speed, 0f, 3.2f);
        roll = Mth.clamp(bank, -MAX_ROLL, MAX_ROLL);
        gearWant = gearDown;
        entityData.set(DATA_THROTTLE, throttle);
        entityData.set(DATA_ROLL, roll);
        entityData.set(DATA_GEAR, gearDown);
        entityData.set(DATA_SPEED, (float) spd);
        if (impact > 0f && impact < 1000f && level() instanceof ServerLevel sl) crashDamage(sl, impact);
    }

    private void crashDamage(ServerLevel sl, float dmg) {
        damageCooldownTime = 0;
        hurtServer(sl, sl.damageSources().flyIntoWall(), dmg);
    }

    // ------------------------------------------------------------------ flight
    @Override
    public void travel(Vec3 input) {
        if (display) { setDeltaMovement(Vec3.ZERO); return; }
        if (!canSimulateMovement()) return;   // the pilot's game moves it, not this side
        long t0 = System.nanoTime();
        flight();
        PerfStats.of(level()).add("jet-flight", t0);
    }

    private int flights;
    /** For the self-test's log: who flies it, and since when it is empty. */
    public String debugState() {
        return "flights=" + flights + " ejectedAt=" + ejectedAt + " tick=" + tickCount + " ground=" + onGround() + " ap=" + apUntil + " spd=" + String.format("%.2f", spd) + " noAi=" + isNoAi();
    }

    private void flight() {
        flights++;
        LivingEntity pilot = getControllingPassenger();
        float yaw = getYRot();
        float pitchUp = -getXRot();
        boolean ground = onGround();
        float wantYaw = yaw, wantPitch = ground ? 0f : pitchUp;
        float steer = 0f;
        boolean brake = false;
        boolean player = pilot instanceof Player;
        if (pilot instanceof Player p) {
            wantYaw = p.getYRot();
            float mouse = -p.getXRot();
            wantPitch = mouse;
            boolean w = p.zza > 0.01f;
            if (w) throttle = Math.min(1f, throttle + (ground ? GROUND_THROTTLE_STEP : THROTTLE_STEP));
            else if (p.zza < -0.01f) { throttle = Math.max(0f, throttle - THROTTLE_STEP); brake = true; }
            steer = p.xxa;
            // Ethan 15 Oct: W alone takes off (see GROUND_THROTTLE_STEP). Armed on the runway at lift-off speed with W held
            // (a landing, with W let go, never lifts off again by itself); the climb then eases over to the mouse.
            if (ground) {
                if (assist <= 0f && w && spd >= LIFTOFF) { assist = 1f; assistFading = false; liftY = getY(); liftMouse = mouse; autoLiftoffs++; }
                else if (assist > 0f && spd < LIFTOFF) assist = 0f;
            } else if (assist > 0f) {
                if (!assistFading && (Math.abs(mouse - liftMouse) > AUTO_MOUSE || getY() - liftY >= AUTO_HANDOVER)) assistFading = true;
                if (assistFading) assist = Math.max(0f, assist - 1f / AUTO_FADE);
            }
            if (assist > 0f && mouse < AUTO_CLIMB) wantPitch = mouse + (AUTO_CLIMB - mouse) * assist;
        } else if (tickCount <= apUntil) {
            wantYaw = apYaw;
            wantPitch = apPitch;
            throttle += Mth.clamp(apThrottle - throttle, -THROTTLE_STEP, THROTTLE_STEP);
            brake = ground && apThrottle < 0.05f;
        } else if (ejectedAt >= 0) {
            // nobody aboard after an eject: flies on for 3 seconds, then dives
            wantPitch = tickCount - ejectedAt < 60 ? pitchUp : -35f;
        } else if (ground) {
            throttle = Math.max(0f, throttle - 0.02f);   // parked: engine back to idle
            brake = true;
        }

        // angle rates grow with speed, from 0.35 of the maximum at the stall to all of it at cruise
        float k = (float) Mth.clamp(0.35 + 0.65 * (spd - STALL) / (CRUISE - STALL), 0.35, 1.0);
        float yawTarget;
        if (ground) {
            yawTarget = player ? -steer * 1.8f : Mth.clamp(Mth.wrapDegrees(wantYaw - yaw) * 0.1f, -1.8f, 1.8f);
            if (spd < 0.02 && player) yawTarget *= 0.5f;
        } else {
            yawTarget = Mth.clamp(Mth.wrapDegrees(wantYaw - yaw) * 0.15f, -MAX_YAW_RATE * k, MAX_YAW_RATE * k);
        }
        yawRate += (yawTarget - yawRate) * 0.5f;
        yawRate = Mth.clamp(yawRate, -MAX_YAW_RATE, MAX_YAW_RATE);

        boolean rotate = !ground || (spd >= LIFTOFF && wantPitch >= 8f);
        float pTarget;
        if (!rotate) {
            pTarget = Mth.clamp(-pitchUp * 0.3f, -MAX_PITCH_RATE, MAX_PITCH_RATE);   // wheels on the runway: level
        } else if (!ground && spd < STALL) {
            // stall: the nose drops by itself, gently, whatever the stick says (unless he pushes it down harder)
            float drop = Math.max(-1.2f, (-40f - pitchUp) * 0.05f);
            float want = Mth.clamp((wantPitch - pitchUp) * 0.15f, -MAX_PITCH_RATE * k, MAX_PITCH_RATE * k);
            pTarget = Math.min(drop, want);
        } else {
            float want = Mth.clamp(wantPitch, -PITCH_LIMIT, PITCH_LIMIT);
            pTarget = Mth.clamp((want - pitchUp) * 0.15f, -MAX_PITCH_RATE * k, MAX_PITCH_RATE * k);
        }
        pitchRate += (pTarget - pitchRate) * 0.5f;
        pitchRate = Mth.clamp(pitchRate, -MAX_PITCH_RATE, MAX_PITCH_RATE);

        yaw = yaw + yawRate;
        pitchUp = Mth.clamp(pitchUp + pitchRate, -PITCH_LIMIT, PITCH_LIMIT);
        float rollTarget = ground ? 0f : Mth.clamp(yawRate * 16f, -MAX_ROLL, MAX_ROLL);
        roll += Mth.clamp(rollTarget - roll, -ROLL_RATE, ROLL_RATE);

        // airspeed: thrust toward the throttle's speed, drag, climbing costs speed and diving gains it
        double tgt = throttle <= 0.6f ? throttle / 0.6 * CRUISE : CRUISE + (throttle - 0.6) / 0.4 * (MAX - CRUISE);
        double sinP = Math.sin(Math.toRadians(pitchUp));
        boolean rolling = ground && pitchUp < 0.5f;
        if (rolling) {
            spd += (tgt - spd) * (tgt > spd ? 0.025 : 0.012);
            if (brake) spd -= 0.03;
        } else {
            spd += (tgt - spd) * 0.02 - sinP * 0.045;
        }
        spd = Mth.clamp(spd, 0.0, 3.2);
        // the land ahead is not loaded yet: slow to idle rather than fly into nothing
        double yawR = Math.toRadians(yaw), cp = Math.cos(Math.toRadians(pitchUp));
        Vec3 dir = new Vec3(-Math.sin(yawR) * cp, sinP, Math.cos(yawR) * cp);
        if (spd > 0.85) {
            Vec3 ahead = position().add(dir.x * (spd * 20 + 16), 0, dir.z * (spd * 20 + 16));
            if (!level().hasChunkAt(BlockPos.containing(ahead))) { spd = Math.max(0.85, spd - 0.1); chunkHolds++; }
        }

        // lift comes from speed: below 1.0 it sinks gently, below the stall much more (never a sudden drop)
        double sinkT = 0;
        if (!rolling) {
            if (spd < LEVEL) sinkT -= (LEVEL - spd) * 0.25;
            if (spd < STALL) sinkT -= (STALL - spd) / STALL * 0.6;
            sink += (sinkT - sink) * 0.06;
        } else sink = 0;
        Vec3 v = rolling ? new Vec3(dir.x * spd, -0.08, dir.z * spd) : dir.scale(spd).add(0, sink, 0);
        // phase 14 (drive run 3: Ethan rolled a hangar jet out with W and on across the apron into the base's wall; its box
        // is 2.4 long, the jet 15, so the nose and the cockpit with him in it went 4 blocks into the wall and his screen went
        // black): a block at the nose's height just ahead of the nose stops it like a wall against its box: on the ground it
        // stands (A and D still turn it); in the air it hits the wall (drive run 5: W alone had lifted it off 2 up first)
        boolean noseBlocked = false;
        if (spd > 0.01) {
            for (double y : NOSE_PROBE_Y) {
                BlockPos b = BlockPos.containing(meshToWorld(0, y, -7.6 - spd));
                if (!level().getBlockState(b).getCollisionShape(level(), b).isEmpty()) { noseBlocked = true; noseStops++; break; }
            }
            if (noseBlocked) v = rolling ? new Vec3(0, -0.08, 0) : new Vec3(0, v.y, 0);
        }

        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        setXRot(-pitchUp);

        boolean wasAir = !ground;
        double vyBefore = v.y, s3 = v.length();
        setDeltaMovement(v);
        move(MoverType.SELF, v);

        // contact with the land
        float dmg = 0f;
        if (wasAir && (horizontalCollision || noseBlocked) && spd > 1.2) {
            dmg = (float) (spd * 40.0);
            wallHits++;
            spd *= 0.5;
            pitchRate = MAX_PITCH_RATE;   // bounces nose up a little (still eased)
        } else if (horizontalCollision) {
            spd *= 0.6;
        }
        if (noseBlocked && !wasAir) spd = 0;
        else if (noseBlocked) spd = Math.min(spd, 0.3);
        if (wasAir && onGround() && vyBefore < 0) {
            double descent = -vyBefore;
            lastTouchdownDescent = descent;
            lastTouchdownSpeed = s3;
            if (descent >= 0.35 || s3 > 1.2) {
                dmg = Math.max(dmg, (float) Math.max((s3 - 1.2) * 60.0, (descent - 0.35) * 60.0 + 5.0));
                hardLandings++;
            } else landings++;
            sink = 0;
            spd = spd * Math.max(0.0, Math.cos(Math.toRadians(pitchUp)));
        }
        if (dmg > 0f) {
            lastImpactDamage = dmg;
            if (level() instanceof ServerLevel sl) crashDamage(sl, dmg);
            else pendingImpact += dmg;
        }
        // nobody aboard after an eject: the first touch of anything ends it, harmlessly (peace)
        if (ejectedAt >= 0 && pilot == null && (horizontalCollision || verticalCollision || isInWater()) && level() instanceof ServerLevel sl) {
            crashHarmless(sl);
            return;
        }
        gearWant = onGround() || spd < GEAR_SPEED;
    }

    /** War manager (phase 11): a jet that could not land in 5 minutes is written off, harmlessly (its pilot too). */
    public void vanishSafely() {
        if (!(level() instanceof ServerLevel sl)) return;
        for (Entity p : java.util.List.copyOf(getPassengers())) if (!(p instanceof net.minecraft.world.entity.player.Player)) { p.stopRiding(); p.discard(); }
        crashHarmless(sl);
    }

    /** An unmanned jet that comes down in peace: smoke, fire and a bang, no damage to anything, and it is gone. */
    private void crashHarmless(ServerLevel sl) {
        unmannedCrashes++;
        sl.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1, getZ(), 1, 0, 0, 0, 0);
        sl.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 30, 1.5, 1, 1.5, 0.05);
        sl.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME, getX(), getY() + 1, getZ(), 20, 1.2, 0.8, 1.2, 0.05);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 2f, 0.8f);
        discard();
    }
}
