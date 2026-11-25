package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Shooting;
import ethan.warmachines.Side;
import ethan.warmachines.War;
import ethan.warmachines.item.GunItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * One of my soldiers (war spec 05): rifleman (AK), gunner (rotary machine gun), pistoleer (officer, pistol) or pilot
 * (flight suit, pistol). Camouflage or all-black uniform (about 60/40, seeded by where it was spawned), six faces.
 * <p>Orders ({@link Mode}): GUARD (stay within 12 blocks of home, scan left and right, fight what comes within 45 blocks
 * in war), ADVANCE (march to {@link #advanceTarget}, stop to fire at anything of the city's within 40 blocks, march on),
 * RETREAT (go home, fight only when hit), HOLD (stand facing {@link #holdYaw}, e.g. in a parade row; still fights).
 * In a big tank seat: never moves, fires at the nearest city unit within 50 blocks out of its window
 * (the big tank's machine gunners at their pintle guns, BigTank as a GunMount).
 * <p>Guns: the player's table with damage x0.7 and spread +1.5 deg, own magazine, real reloads (it stands still, crouched),
 * bursts (rifle 3..5, gunner 10..20 then 20 ticks off, pistol one shot every 15). Only fights in war ({@link War#active()}),
 * only the CITY side, never its own side; vanilla mobs are not its business.
 * <p>Cost: one target search every 10 ticks (staggered by id), path recomputed every 20, at most one ray a tick (a sight
 * check or a shot, never both).
 */
public class Soldier extends PathfinderMob implements Side.Sided {
    public enum Kind { RIFLEMAN, GUNNER, PISTOLEER, PILOT, PARATROOPER, MEDIC, SNIPER, ENGINEER }
    public enum Mode { GUARD, ADVANCE, RETREAT, HOLD }

    private static final EntityDataAccessor<Byte> DATA_KIND = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_VARIANT = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_FACE = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_MODE = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_FLAGS = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_SHOTS = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);
    /** Ethan, 16 Oct 2026: 0 no jetpack, 1 a jetpack on his back, 2 flying on it (flames). */
    private static final EntityDataAccessor<Byte> DATA_JET = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);

    public static final int AIMING = 1, FIRING = 2, RELOADING = 4, ROPING = 8;
    public static final int CAMO = 0, BLACK = 1, GOLD = 2, FACES = 6;
    /** A helicopter door gunner sees and fires this far (SPEC-07); his round flies a little further. */
    public static final double HELI_RANGE = 120, HELI_SHOT = 130;
    /** Self-test: when this paratrooper left the helicopter (game time), and when he landed. */
    public long jumpedAt = -1, landedAt = -1;
    /**
     * Phase 11C, the fast-rope: the helicopter whose rope he is on, its side (-1 left, +1 right), the rope's line (x, z)
     * and when he took it. On the rope he slides down at ROPE_SPEED (with a short grip-on at the top and a brake at the
     * foot), facing the helicopter, both hands on the rope, never hurt by the drop.
     */
    private Helicopter ropeHeli;
    private int ropeSide;
    private double ropeX, ropeZ;
    private float ropeYaw;
    private long ropeFrom = -1;
    public static final double ROPE_SPEED = 0.35, ROPE_START = 0.12, ROPE_BRAKE = 0.15;
    /** Phase 11C: in a war the paratroopers are the army's picked men: their rounds do the gun's damage x this (the others x
     *  ModItems.SOLDIER_DAMAGE 0.45). Fair runs 1-4: squads of 8-12 died at the keep's door to 6 knights and swordsmen (an AK
     *  round did 1.7 through a knight's plate), the flag never moved and the city held every war; at 0.8 the army won
     *  fair runs 5-6 (8:18, 6:37), so 0.6. Phase 11D: with the tactics (cover, the medics, bounding, high ground, morale) the
     *  army won all three fair wars at 0.6 (6:57 the city wiped out; 10:00 and 10:44 the flag taken by paratroopers and rope
     *  teams, 19 and 21 joined), so 0.5. Phase 11E: with the attacker count fixed (riders were counted twice) and the fix
     *  round's other fixes, the army won all three fair wars at 0.5 (9:54, 8:25, 8:19, every one by the flag), so 0.4. */
    public static final float PARA_WAR_DAMAGE = 0.4f;
    /** Self-test: men down a rope, the fastest slide speed seen (blocks a tick), falls taken after a rope (want 0). */
    public static int ropeLanded, ropeFallHurt;
    /** Self-test (phase 11E): men loaded mid-rope who took their line again. */
    public static int ropeResumed;
    public static double ropeTopSpeed;
    /** Self-test: paratroopers landed, and how many of them were hurt on the way down. */
    public static int paraLanded, paraHurt;
    /** How far a soldier's round flies (they fight within 50 blocks; a shorter ray is a cheaper shot). */
    public static final double RANGE = 96;
    public static final double GUARD_RADIUS = 12, GUARD_RANGE = 45, ADVANCE_RANGE = 40, SEAT_RANGE = 50, CLOSE = 15;

    // ---- server state ----
    private BlockPos home;
    private Vec3 advanceTarget;
    private float holdYaw;
    private int inMag = -1;
    private long reloadDoneAt, nextShotAt, pauseUntil, lastShotAt = -100, lastSawTarget = -100, standingSince, nextWander;
    private int burstLeft;
    private Vec3 burstError = Vec3.ZERO;
    private Entity target;
    private boolean targetVisible;
    private final List<Entity> candidates = new ArrayList<>();
    private int raysThisTick;

    /** Per soldier, for the self-test and the war manager: shots fired, reloads started and finished. */
    public int shotCount, reloadCount, reloadDoneCount;
    /** Every soldier together (self-test). */
    public static int totalShots, maxRaysInATick;

    // ---- client state: the machine gun's barrel spin (radians) ----
    public float spin, spinO, spinSpeed;
    public static final float SPIN_FULL = 1.15f;
    /** Client: how far into the aiming pose and into the reloading pose (0..1, eased over a few ticks). */
    public float aimT, aimTO, reloadT, reloadTO;
    private int lastShotsSeen, recoilTicks;
    public float recoil, recoilO;

    public Soldier(EntityType<? extends Soldier> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_KIND, (byte) 0);
        b.define(DATA_VARIANT, (byte) 0);
        b.define(DATA_FACE, (byte) 0);
        b.define(DATA_MODE, (byte) 0);
        b.define(DATA_FLAGS, (byte) 0);
        b.define(DATA_SHOTS, 0);
        b.define(DATA_JET, (byte) 0);
    }

    // ------------------------------------------------------------------ the API for the base builder, war manager and radio
    /** A soldier of this kind at pos, guarding home; uniform picked at random, seeded by the position (60 camo / 40 black overall). */
    public static Soldier spawn(ServerLevel level, Vec3 pos, Kind kind, BlockPos home) { return spawn(level, pos, kind, home, -1); }

    /** Same with the uniform chosen: variant CAMO or BLACK, or -1 for the seeded random mix. */
    public static Soldier spawn(ServerLevel level, Vec3 pos, Kind kind, BlockPos home, int variant) {
        Soldier s = ethan.warmachines.ModEntities.SOLDIER.create(level, EntitySpawnReason.COMMAND);
        if (s == null) return null;
        long seed = Mth.getSeed((int) Math.floor(pos.x), (int) Math.floor(pos.y), (int) Math.floor(pos.z));
        java.util.Random r = new java.util.Random(seed);
        float blackChance = switch (kind) { case RIFLEMAN -> 0.3f; case GUNNER -> 0.65f; case PISTOLEER -> 0.4f; case PILOT -> 0f; case PARATROOPER -> 0f; case MEDIC -> 0.3f; case SNIPER -> 0f; case ENGINEER -> 0.35f; };
        int v = variant >= 0 ? variant : (r.nextFloat() < blackChance ? BLACK : CAMO);
        float yaw = level.getRandom().nextFloat() * 360f;
        s.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        s.setYHeadRot(yaw); s.setYBodyRot(yaw);
        s.setup(kind, v, r.nextInt(FACES));
        s.home = home != null ? home : BlockPos.containing(pos);
        s.holdYaw = yaw;
        level.addFreshEntity(s);
        return s;
    }

    /** Kind, uniform and face; puts on the matching gear and gun. */
    public void setup(Kind kind, int variant, int face) {
        entityData.set(DATA_KIND, (byte) kind.ordinal());
        entityData.set(DATA_VARIANT, (byte) variant);
        entityData.set(DATA_FACE, (byte) Mth.clamp(face, 0, FACES - 1));
        dress();
        inMag = gun().magazine;
        if (kind == Kind.PILOT) {   // a pilot: no gun, 30 HP (SPEC-07)
            var hp = getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(30.0);
            setHealth(30f);
        }
    }

    public Kind kind() { return Kind.values()[Mth.clamp(entityData.get(DATA_KIND), 0, Kind.values().length - 1)]; }
    public int variant() { return entityData.get(DATA_VARIANT); }
    public int face() { return entityData.get(DATA_FACE); }
    public Mode mode() { return Mode.values()[Mth.clamp(entityData.get(DATA_MODE), 0, Mode.values().length - 1)]; }
    public int flags() { return entityData.get(DATA_FLAGS); }
    public boolean aiming() { return (flags() & AIMING) != 0; }
    public boolean firing() { return (flags() & FIRING) != 0; }
    public boolean reloading() { return (flags() & RELOADING) != 0; }
    /** Phase 11C: sliding down a fast-rope (server: the rope state; client: the synced flag). */
    public boolean onRope() { return level().isClientSide() ? (flags() & ROPING) != 0 : ropeFrom >= 0; }

    /** Takes the rope on this side of the helicopter (he has just left his cabin seat). */
    public void startRope(Helicopter h, int side, long now) {
        ropeHeli = h;
        ropeSide = side;
        Vec3 a = h.ropeAnchor(side);
        Vec3 out = h.meshDir(side, 0, 0).normalize();   // outward from the door
        ropeX = a.x; ropeZ = a.z;
        // he faces the helicopter, the rope in front of his chest
        ropeYaw = (float) (Mth.atan2(-out.z, -out.x) * Mth.RAD_TO_DEG) - 90f;
        snapTo(a.x + out.x * 0.3, a.y - 1.9, a.z + out.z * 0.3, ropeYaw, 30f);
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        resetFallDistance();
        getNavigation().stop();
        jumpedAt = now;
        ropeFrom = now;
        entityData.set(DATA_FLAGS, (byte) ROPING);
    }

    /** The helicopter has to go: he keeps sliding down the line where the rope was. */
    public void ropeLetGo() { ropeHeli = null; }

    /** One tick on the rope: down the line, then on the ground he is landed (and marches like a paratrooper under a canopy did). */
    private void ropeStep(ServerLevel level, long now) {
        if (ropeHeli != null && (!ropeHeli.isAlive() || ropeHeli.isRemoved() || !ropeHeli.ropesOut())) ropeHeli = null;
        Vec3 out = Vec3.directionFromRotation(0, ropeYaw).scale(-0.3);   // from the rope to his body (behind his front)
        if (ropeHeli != null) { Vec3 a = ropeHeli.ropeAnchor(ropeSide); ropeX = a.x; ropeZ = a.z; }
        double gx = ropeX + out.x, gz = ropeZ + out.z;
        int gy = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(gx), Mth.floor(gz));
        double left = getY() - gy;
        if ((onGround() && now - ropeFrom > 3) || left <= 0.05 || isInWater() || now - ropeFrom > 400) {
            ropeFrom = -1;
            ropeHeli = null;
            setNoGravity(false);
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            entityData.set(DATA_FLAGS, (byte) 0);
            ropeLanded++;
            landed(level, now);
            return;
        }
        long t = now - ropeFrom;
        double v = t < 4 ? ROPE_START : left < 2.5 ? ROPE_BRAKE : ROPE_SPEED;
        v = Math.min(v, left);
        ropeTopSpeed = Math.max(ropeTopSpeed, v);
        setDeltaMovement((gx - getX()) * 0.5, -v, (gz - getZ()) * 0.5);
        setYRot(ropeYaw); setYBodyRot(ropeYaw); setYHeadRot(ropeYaw);
        setXRot(30f);
        resetFallDistance();
        getNavigation().stop();
        if (flags() != ROPING) entityData.set(DATA_FLAGS, (byte) ROPING);
    }
    public int shotsSynced() { return entityData.get(DATA_SHOTS); }

    public void setMode(Mode m) {
        entityData.set(DATA_MODE, (byte) m.ordinal());
        getNavigation().stop();
        standingSince = level().getGameTime();
    }
    public void setHome(BlockPos p) { home = p; }
    public BlockPos home() { return home; }
    public void setAdvanceTarget(Vec3 t) { advanceTarget = t; }
    public Vec3 advanceTarget() { return advanceTarget; }

    /** Log (a soldier stuck on his way): what he is doing now, his target, his path. */
    public String debugState() {
        var nav = getNavigation();
        var path = nav.getPath();
        return "mode " + mode() + ", target " + (target == null ? "none" : target.getType().toShortString() + " " + (int) distanceTo(target) + " away")
                + ", path " + (path == null ? "none" : path.getNodeCount() + " nodes to " + path.getTarget().toShortString() + (path.canReach() ? "" : " (cannot reach)")
                + ", at node " + path.getNextNodeIndex()) + ", nav done " + nav.isDone() + ", on the ground " + onGround() + ", in water " + isInWater();
    }
    /** Which way it faces when standing (GUARD scans around it, HOLD stands still facing it, e.g. a parade row). */
    public void setHoldYaw(float yaw) { holdYaw = yaw; }
    /** The order to march: ADVANCE toward t. */
    public void advance(Vec3 t) { advanceTarget = t; setMode(Mode.ADVANCE); }
    public Entity target() { return target; }

    public GunItem gun() {
        return switch (kind()) { case RIFLEMAN, PARATROOPER -> ModItems.AK; case GUNNER -> ModItems.MACHINE_GUN; case SNIPER -> ModItems.SNIPER_RIFLE; default -> ModItems.PISTOL; };
    }

    /** The gun he fires now: the mounted gun when he stands at one (a Humvee's roof gun, a helicopter's door gun). */
    public GunItem gunNow() {
        return getVehicle() instanceof GunMount gm && gm.isGunSeat(this) ? ModItems.MACHINE_GUN : gun();
    }

    /** The gear: combat helmet for riflemen (the officer a beret and the gunner a bandana, drawn by the gear layer), vest, pants, boots, in the
     *  soldier's colour; the pilot wears the flight helmet and suit. No armour bonus on the stacks: the soldier's 6 stays. */
    private void dress() {
        boolean black = variant() == BLACK;
        Kind k = kind();
        if (k == Kind.PILOT) {
            gear(EquipmentSlot.HEAD, ModItems.PILOT_HELMET);
            gear(EquipmentSlot.CHEST, ModItems.FLIGHT_SUIT);
            gear(EquipmentSlot.LEGS, ModItems.FLIGHT_SUIT_LEGS);
            gear(EquipmentSlot.FEET, ModItems.FLIGHT_BOOTS);
        } else if (k == Kind.PARATROOPER) {   // combat helmet and boots; the jump suit and harness are the skin and the gear layer
            gear(EquipmentSlot.HEAD, ModItems.COMBAT_HELMET);
            gear(EquipmentSlot.CHEST, null);
            gear(EquipmentSlot.LEGS, null);
            gear(EquipmentSlot.FEET, ModItems.COMBAT_BOOTS);
        } else {
            gear(EquipmentSlot.HEAD, k != Kind.RIFLEMAN && k != Kind.MEDIC ? null : black ? ModItems.BLACK_COMBAT_HELMET : ModItems.COMBAT_HELMET);
            // the sniper wears no vest or trousers over his ghillie suit (the skin and the gear layer's strips are the suit)
            gear(EquipmentSlot.CHEST, k == Kind.SNIPER ? null : black ? ModItems.BLACK_TACTICAL_VEST : ModItems.TACTICAL_VEST);
            gear(EquipmentSlot.LEGS, k == Kind.SNIPER ? null : black ? ModItems.BLACK_COMBAT_PANTS : ModItems.COMBAT_PANTS);
            gear(EquipmentSlot.FEET, black ? ModItems.BLACK_COMBAT_BOOTS : ModItems.COMBAT_BOOTS);
        }
        setItemSlot(EquipmentSlot.MAINHAND, k == Kind.PILOT ? ItemStack.EMPTY : new ItemStack(gun()));
    }

    /** A helicopter door gunner: the combat helmet (the headset over it is drawn while he sits at the gun). */
    public void aircrewHelmet() {
        gear(EquipmentSlot.HEAD, variant() == BLACK ? ModItems.BLACK_COMBAT_HELMET : ModItems.COMBAT_HELMET);
    }

    private void gear(EquipmentSlot slot, net.minecraft.world.item.Item it) {
        if (it == null) { setItemSlot(slot, ItemStack.EMPTY); return; }
        ItemStack st = new ItemStack(it);
        st.set(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        setItemSlot(slot, st);
    }

    @Override public Side.Team team() { return Side.Team.MILITARY; }

    // ------------------------------------------------------------------ rules
    @Override protected void registerGoals() {}
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override public boolean causeFallDamage(double dist, float mult, DamageSource src) { return false; }
    @Override protected boolean shouldDropLoot(ServerLevel l) { return false; }
    @Override protected void dropEquipment(ServerLevel l) {}
    @Override protected void dropCustomDeathLoot(ServerLevel l, DamageSource s, boolean b) {}
    @Override protected int getBaseExperienceReward(ServerLevel l) { return 0; }
    @Override public boolean canPickUpLoot() { return false; }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.PLAYER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.PLAYER_DEATH; }

    /** Never hurt by its own side (the player's shells, other soldiers, the machines), never by falling. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (Side.of(source.getEntity()) == Side.Team.MILITARY) return false;
        if (source.getEntity() != source.getDirectEntity() && Side.of(source.getDirectEntity()) == Side.Team.MILITARY) return false;
        // helicopter crew: safe while the helicopter is at 25% health or more (SPEC-07)
        if (getVehicle() instanceof Helicopter h && h.shields(this, source)) return false;
        if (getVehicle() instanceof Parachute && source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) return false;
        // phase 11C: never hurt by the fast-rope drop (on the rope, or the first second after it)
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FALL) && (ropeFrom >= 0 || landedAt >= 0 && level.getGameTime() - landedAt < 20 && jumpedAt >= 0)) { ropeFallHurt++; return false; }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && Side.of(source.getEntity()) == Side.Team.CITY) { cityHitAt = level.getGameTime(); cityHitFrom = source.getEntity().getEyePosition(); }
        if (hurt && kind() == Kind.PARATROOPER && jumpedAt >= 0 && landedAt < 0) paraHurt++;
        return hurt;
    }

    /** Falls with the normal death animation and drops nothing; the helmet pops off in a small puff. */
    @Override
    public void die(DamageSource source) {
        if (jetFlying) { jetFlying = false; jetShotDown++; setNoGravity(false); entityData.set(DATA_JET, (byte) 1); }   // he falls, not floats
        if (level() instanceof ServerLevel l && !getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
            Vec3 h = getEyePosition().add(0, 0.3, 0);
            l.sendParticles(ParticleTypes.POOF, h.x, h.y, h.z, 6, 0.15, 0.1, 0.15, 0.02);
            l.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, getItemBySlot(EquipmentSlot.HEAD).getItem()),
                    h.x, h.y, h.z, 4, 0.1, 0.1, 0.1, 0.12);
            setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        }
        super.die(source);
    }

    // ------------------------------------------------------------------ saving
    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("SoldierKind", kind().ordinal());
        out.putInt("SoldierVariant", variant());
        out.putInt("SoldierFace", face());
        out.putInt("SoldierMode", mode().ordinal());
        out.putFloat("SoldierHoldYaw", holdYaw);
        if (jetpack()) out.putBoolean("SoldierJetpack", true);
        if (home != null) out.putIntArray("SoldierHome", new int[]{home.getX(), home.getY(), home.getZ()});
        if (advanceTarget != null) {
            out.putDouble("SoldierTargetX", advanceTarget.x); out.putDouble("SoldierTargetY", advanceTarget.y); out.putDouble("SoldierTargetZ", advanceTarget.z);
        }
        // phase 11E: a man saved on a fast-rope keeps his line, so after a reload he slides on down it (not hangs there forever)
        if (ropeFrom >= 0) {
            out.putBoolean("SoldierOnRope", true);
            out.putDouble("SoldierRopeX", ropeX); out.putDouble("SoldierRopeZ", ropeZ); out.putFloat("SoldierRopeYaw", ropeYaw); out.putInt("SoldierRopeSide", ropeSide);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(DATA_KIND, (byte) Mth.clamp(in.getIntOr("SoldierKind", 0), 0, Kind.values().length - 1));
        entityData.set(DATA_VARIANT, (byte) Mth.clamp(in.getIntOr("SoldierVariant", 0), 0, 2));
        entityData.set(DATA_FACE, (byte) Mth.clamp(in.getIntOr("SoldierFace", 0), 0, FACES - 1));
        entityData.set(DATA_MODE, (byte) Mth.clamp(in.getIntOr("SoldierMode", 0), 0, Mode.values().length - 1));
        holdYaw = in.getFloatOr("SoldierHoldYaw", getYRot());
        entityData.set(DATA_JET, (byte) (in.getBooleanOr("SoldierJetpack", false) ? 1 : 0));
        if (jetpack()) setNoGravity(false);   // saved in flight: he comes down (no fall damage) and flies on from the ground
        in.getIntArray("SoldierHome").filter(a -> a.length == 3).ifPresent(a -> home = new BlockPos(a[0], a[1], a[2]));
        double tx = in.getDoubleOr("SoldierTargetX", Double.NaN);
        if (!Double.isNaN(tx)) advanceTarget = new Vec3(tx, in.getDoubleOr("SoldierTargetY", 0), in.getDoubleOr("SoldierTargetZ", 0));
        inMag = gun().magazine;
        // phase 11E: back on his rope after a reload (the helicopter is not known yet: he slides down the saved line). A soldier
        // only ever floats on a rope, so a man loaded floating without one (saved by an older build) gets his weight back.
        if (in.getBooleanOr("SoldierOnRope", false)) {
            ropeX = in.getDoubleOr("SoldierRopeX", getX()); ropeZ = in.getDoubleOr("SoldierRopeZ", getZ());
            ropeYaw = in.getFloatOr("SoldierRopeYaw", getYRot()); ropeSide = in.getIntOr("SoldierRopeSide", 1);
            ropeResume = true;
            setNoGravity(true);
        } else if (isNoGravity() && !isNoAi()) setNoGravity(false);   // a posed (no-AI) soldier may float on purpose
    }

    /** Phase 11E: loaded mid-rope; the first think takes the rope again. */
    private boolean ropeResume;

    // ------------------------------------------------------------------ tick
    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            long t0 = System.nanoTime();
            clientTick();
            PerfStats.CLIENT.add("soldier", t0);
        }
    }

    private void clientTick() {
        aimTO = aimT;
        reloadTO = reloadT;
        aimT = approach(aimT, aiming() && !reloading() ? 1f : 0f, 0.25f, 0.12f);
        reloadT = approach(reloadT, reloading() ? 1f : 0f, 0.2f, 0.2f);
        spinO = spin;
        recoilO = recoil;
        int s = shotsSynced();
        if (s != lastShotsSeen) { lastShotsSeen = s; recoilTicks = 2; }
        if (jetState() == 2) jetFlames();
        recoil = recoilTicks > 0 ? 1f : recoil * 0.5f;
        if (recoilTicks > 0) recoilTicks--;
        // the barrels spin up over 6 ticks while firing and run down over 15 ticks after. Full speed is drawn at 1.15 radians a
        // tick (about 3.7 turns a second): a real rotary gun turns far faster, but at the game's 20 ticks and 60 frames a
        // second a faster spin strobes (six barrels look still at whole multiples of 60 degrees a frame); this reads as spinning
        float full = SPIN_FULL;
        if (kind() == Kind.GUNNER && firing()) spinSpeed = Math.min(full, spinSpeed + full / 6f);
        else spinSpeed = Math.max(0f, spinSpeed - full / 15f);
        spin += spinSpeed;
        if (spin > Math.PI * 200) { spin -= (float) (Math.PI * 200); spinO -= (float) (Math.PI * 200); }
    }

    private static float approach(float v, float to, float up, float down) {
        return v < to ? Math.min(to, v + up) : Math.max(to, v - down);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        // swim (what a mob's float goal does; a soldier has no goals): on the way home soldiers drowned in the lake by the road
        if (getVehicle() == null && isInWater() && getFluidHeight(net.minecraft.tags.FluidTags.WATER) > getFluidJumpThreshold()) getJumpControl().jump();
        // the soldier's own work (targets, sight, orders, firing) is timed; the body's physics are the same as any mob's
        long t0 = System.nanoTime();
        int shots0 = shotCount;
        think(level);
        PerfStats.SERVER.add("soldier", t0);
        long dt = System.nanoTime() - t0;
        if (dt > worstNs && level.getGameTime() >= worstFrom) { worstNs = dt; worstWhat = kind() + " " + mode() + " at game tick " + level.getGameTime() + (shotCount > shots0 ? ", fired" : "") + (target != null ? ", target " + target.getType().toShortString() : "")
                + (shotCount > shots0 ? String.format(java.util.Locale.ROOT, ", the shot %.2f ms, the case %.2f ms", lastShootNs / 1e6, lastBrassNs / 1e6) : "") + ", shot number " + totalShots; }
    }

    /** Self-test: the slowest single soldier think so far (ns) and what it was doing. */
    /** Self-test: the worst think is only counted from this game tick on (the war's first second shows one-time warm-up). */
    public static long worstFrom;
    public static long worstNs, shootNsSum, brassNsSum, shotsTimed;
    private static long lastShootNs, lastBrassNs;
    public static String worstWhat = "";

    private void think(ServerLevel level) {
        if (inMag < 0) inMag = gun().magazine;
        if (home == null) home = blockPosition();
        long now = level.getGameTime();
        raysThisTick = 0;
        GunItem gun = gunNow();
        if (gun != lastGun) { if (lastGun != null) inMag = gun.magazine; lastGun = gun; }
        // reload finishing
        if (reloadDoneAt > 0 && now >= reloadDoneAt) {
            inMag = gun.magazine;
            reloadDoneAt = 0;
            reloadDoneCount++;
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.CROSSBOW_LOADING_END, SoundSource.HOSTILE, 0.7f, 1.2f);
        }
        if (ropeResume) { ropeResume = false; ropeHeli = null; ropeFrom = now; jumpedAt = now; landedAt = -1; resetFallDistance(); entityData.set(DATA_FLAGS, (byte) ROPING); ropeResumed++; }
        // phase 11C: on a fast-rope he does nothing else (no aim, no walking: both hands on the rope)
        if (ropeFrom >= 0) { target = null; candidates.clear(); ropeStep(level, now); return; }
        Entity veh = getVehicle();
        boolean heli = veh instanceof Helicopter;
        boolean gunSeat = veh instanceof GunMount gm && gm.isGunSeat(this);
        boolean seated = veh != null;
        if (kind() == Kind.PARATROOPER && veh == null && jumpedAt >= 0 && landedAt < 0) freeFall(level, now);
        // the big tank's machine gunners (SPEC-04B) fight monsters at any time and the city in a war
        boolean tankGun = gunSeat && veh instanceof BigTank;
        double range = heli ? HELI_RANGE : tankGun ? BigTank.MG_RANGE : gunSeat ? Humvee.GUN_RANGE : seated ? SEAT_RANGE : kind() == Kind.SNIPER ? SNIPER_RANGE
                : mode() == Mode.ADVANCE ? ADVANCE_RANGE : GUARD_RANGE;
        // (phase 14: while the fight waits for him nobody fires back either: a golem's blocked swing no longer starts a duel)
        boolean held = War.active() && !War.fighting();
        boolean mayFight = (held ? tankGun : War.fighting() || hitByCityRecently(now) || tankGun) || forced != null;
        if (held && target != null && target != forced && !(target instanceof net.minecraft.world.entity.monster.Enemy)) { target = null; targetVisible = false; }
        if (held) lastTargetPos = null;   // phase 14 (T-WH7): no suppressing fire at where the city's men were while the fight waits   // the big tank's gunners: monsters only
        // in a helicopter only a door gunner fights (the pilot flies, the cabin waits for the jump); a pilot never fires; nor does anyone under a canopy;
        // in any other machine only the man at a mounted gun and the big tank's crew at their windows
        if (kind() == Kind.PILOT || veh instanceof Parachute || heli && !(kind() == Kind.GUNNER && gunSeat)) mayFight = false;
        if (veh != null && !gunSeat) mayFight = false;
        if (veh == null && jumpedAt >= 0 && landedAt < 0 && !onGround()) mayFight = false;
        if (mode() == Mode.RETREAT && !hitByCityRecently(now)) mayFight = false;
        // the medic fights only when he is shot at (SPEC-08)
        if (kind() == Kind.MEDIC && !hitByCityRecently(now) && forced == null) mayFight = false;
        if (forced != null && (!forced.isAlive() || forced.isRemoved())) forced = null;
        // the target: searched every 10 ticks (staggered), sight checked one candidate a tick, the target itself every 5
        if (!mayFight) { target = null; candidates.clear(); lastTargetPos = null; }
        else {
            if (target != null && (!target.isAlive() || target.isRemoved())) lastTargetPos = null;
            if (target != null && (!target.isAlive() || target.isRemoved() || distanceToSqr(target) > range * range || (target != forced && !Side.enemies(this, target) && !(tankGun && target instanceof net.minecraft.world.entity.monster.Enemy)))) { target = null; targetVisible = false; }
            if (forced != null && target != forced && distanceToSqr(forced) <= range * range) { target = forced; targetVisible = true; burstLeft = 0; }
            if (forced == null && (now + getId()) % (kind() == Kind.SNIPER ? 20 : 10) == 0) { if (tankGun) tankScan(level, range); else scan(level, range); }
            if (target != null && (now + getId()) % 5 == 0 && now >= nextShotAt) {
                targetVisible = sees(target);
                if (!targetVisible) { candidates.add(0, target); target = null; }   // lost sight: look at the others first
            }
            if ((target == null || !targetVisible) && !candidates.isEmpty() && raysThisTick == 0) {
                Entity c = candidates.remove(0);
                if (c.isAlive() && !c.isRemoved() && sees(c)) { target = c; targetVisible = true; burstLeft = 0; pauseUntil = Math.max(pauseUntil, now + 6); }
            }
        }
        boolean engaged = target != null && targetVisible;
        if (engaged) { lastSawTarget = now; lastTargetPos = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ()); }
        // phase 11D: the tactics (cover, shells, the medic, walking behind our machines, the officer)
        if ((War.fighting() || ethan.warmachines.Tactics.testOn) && kind() != Kind.PILOT) tactics(level, now, engaged, seated);
        else if (tacKind >= 0) endTactic(now);
        boolean tacRun = tacKind >= 0 && (tacKind == ethan.warmachines.Tactics.SHELL || tacKind == ethan.warmachines.Tactics.RETREAT);
        // movement by mode
        boolean working = false;
        if (!seated && !engaged && reloadDoneAt == 0 && !tacRun) {
            if (kind() == Kind.MEDIC) working = medicWork(level, now);
            else if (kind() == Kind.ENGINEER) working = engineerWork(level, now);
        }
        if (!seated && kind() == Kind.ENGINEER && mode() == Mode.ADVANCE) wallWork(level, now, engaged);
        if (jetFlying && (seated || ropeFrom >= 0)) jetEnd(now);
        if (jetFlying) {
            jetStep(level, now);   // on his jetpack: nothing else moves him
        } else if (seated) {
            getNavigation().stop();
        } else if (tacRun) {
            tacMove(now);   // out of a shell's blast, back to the medic: even while reloading
        } else if (working) {
            // walking to a patient or a machine (medicWork / engineerWork move him)
        } else if (reloadDoneAt > 0) {
            getNavigation().stop();   // reloading: stand still, crouched
        } else if (tacKind >= 0) {
            tacMove(now);   // to cover and out to fire, behind a tank or truck
        } else {
            move(level, now, engaged);
        }
        // aim and fire
        if (engaged) {
            Vec3 aimAt = aimPoint(target);
            face(aimAt);
            if (reloadDoneAt == 0 && raysThisTick == 0 && now >= nextShotAt) tryFire(level, now, gun, aimAt, seated);
        } else if (mayFight && War.fighting() && gun == ModItems.MACHINE_GUN && lastTargetPos != null && now - lastSawTarget >= 10 && now - lastSawTarget <= SUPPRESS_TICKS
                && !tacRun && reloadDoneAt == 0 && raysThisTick == 0 && now >= nextShotAt && distanceToSqr(lastTargetPos) < range * range) {
            // phase 11D, suppressing fire: the machine gunner keeps firing at where the enemy was last seen (the rounds make
            // the city's men there duck: Tactics.suppress at each burst)
            face(lastTargetPos);
            tryFire(level, now, gun, lastTargetPos, seated);
        } else if (!seated && !working) {
            idleLook(now);
        }
        // synced flags for the renderer
        int f = 0;
        if (target != null && now - lastSawTarget < 40) f |= AIMING;
        if (now - lastShotAt <= 3) f |= FIRING;
        if (reloadDoneAt > 0) f |= RELOADING;
        if (f != flags()) entityData.set(DATA_FLAGS, (byte) f);
        if (raysThisTick > maxRaysInATick) maxRaysInATick = raysThisTick;
    }

    private boolean hitByCityRecently(long now) {
        LivingEntity h = getLastHurtByMob();
        return h != null && h.isAlive() && Side.of(h) == Side.Team.CITY && tickCount - getLastHurtByMobTimestamp() < 200;
    }

    /** City units within range, best first: within 15 blocks first, then golems and defenders, then the rest (cannons);
     *  ordinary villagers are never chosen (only hit when they stand in the line of fire). */
    private void scan(ServerLevel level, double range) {
        candidates.clear();
        if (kind() == Kind.SNIPER) { sniperScan(level, range); return; }
        AABB box = getBoundingBox().inflate(range, range * 0.5, range);
        List<Entity> found = level.getEntities(this, box, e -> e.isAlive() && !e.isSpectator()
                && Side.of(e) == Side.Team.CITY && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)
                && distanceToSqr(e) <= range * range);
        found.sort(java.util.Comparator.comparingDouble(e -> {
            double d = distanceToSqr(e);
            int band = d <= CLOSE * CLOSE ? 0 : e instanceof LivingEntity ? 1 : 2;
            return band * 1e7 + d;
        }));
        for (int i = 0; i < Math.min(6, found.size()); i++) if (found.get(i) != target) candidates.add(found.get(i));
        LivingEntity h = getLastHurtByMob();   // whoever just shot at me comes first
        if (h != null && h != target && Side.of(h) == Side.Team.CITY && h.isAlive() && distanceToSqr(h) <= range * range) { candidates.remove(h); candidates.add(0, h); }
    }

    /** The big tank's machine gunner: monsters (any time) and, in a war, the city's units, nearest first. */
    private void tankScan(ServerLevel level, double range) {
        candidates.clear();
        boolean war = War.fighting();
        AABB box = getBoundingBox().inflate(range, range * 0.5, range);
        List<Entity> found = level.getEntities(this, box, e -> e.isAlive() && !e.isSpectator() && distanceToSqr(e) <= range * range
                && (e instanceof net.minecraft.world.entity.monster.Enemy && e instanceof LivingEntity
                    || war && Side.of(e) == Side.Team.CITY && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)));
        found.sort(java.util.Comparator.comparingDouble(this::distanceToSqr));
        for (int i = 0; i < Math.min(6, found.size()); i++) if (found.get(i) != target) candidates.add(found.get(i));
    }

    /** One ray: can I see it (from the window when seated)? */
    private boolean sees(Entity e) {
        raysThisTick++;
        Vec3 from = getEyePosition();
        if (getVehicle() instanceof GunMount h && h.isGunSeat(this)) {
            Vec3 w = h.doorGunFire(this, e.getBoundingBox().getCenter(), false);
            if (w == null) return false;   // not in my gun's arc
            from = w;
        }
        Vec3 to = new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ());
        if (ethan.warmachines.Smoke.blocks(level(), from, to)) return false;   // war spec 09: no seeing through smoke
        var hit = level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, this));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Body centre with a small lead for its motion, plus this burst's own aiming error (so not every burst lands). */
    private Vec3 aimPoint(Entity e) {
        Vec3 c = new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.55, e.getZ());
        double t = Math.sqrt(distanceToSqr(e)) / 40.0;   // ticks of flight at the drawn tracer speed: a little lead
        return c.add(e.getDeltaMovement().multiply(1, 0, 1).scale(t * 3)).add(burstError);
    }

    private void face(Vec3 at) {
        Vec3 d = at.subtract(getEyePosition());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
        setYRot(yaw); setYHeadRot(yaw); setYBodyRot(yaw); setXRot(pitch);
    }

    private void tryFire(ServerLevel level, long now, GunItem gun, Vec3 aimAt, boolean seated) {
        if (inMag <= 0) { startReload(level, now, gun); return; }
        // the Humvee's roof gun sits on a ring mount: braced, so a third of a soldier's aiming error, 1 degree of spread and the mount's full damage (MOUNT_GUN_DAMAGE)
        boolean mounted = seated && getVehicle() instanceof Humvee hm && hm.isGunSeat(this);
        if (burstLeft <= 0) {
            if (now < pauseUntil) return;
            var r = getRandom();
            boolean mg = gun == ModItems.MACHINE_GUN;
            burstLeft = mg ? 10 + r.nextInt(11) : switch (kind()) { case RIFLEMAN, PARATROOPER -> 3 + r.nextInt(3); default -> 1; };
            // this burst's aiming error, about 2 degrees; the sniper's about 0.07 degrees; on the ring mount about 0.7
            double err = Math.sqrt(distanceToSqr(target != null ? target.position() : aimAt)) * (kind() == Kind.SNIPER && !mg ? SNIPER_ERROR : mounted ? 0.012 : 0.035);
            burstError = new Vec3((r.nextDouble() - 0.5) * 2 * err, (r.nextDouble() - 0.5) * err, (r.nextDouble() - 0.5) * 2 * err);
            // phase 11D: a machine gun's burst makes the city's men where it lands duck (and fire less) for 2 s
            if (mg && War.active()) ethan.warmachines.Tactics.suppress(level, this, aimAt, target == null || !targetVisible, now);
        }
        Vec3 from = getEyePosition().add(0, -0.25, 0);
        double range = Math.min(gun.range, RANGE);
        if (seated && getVehicle() instanceof GunMount h && h.isGunSeat(this)) {
            Vec3 w = h.doorGunFire(this, aimAt, true);
            if (w == null) return;
            from = w;
            range = h instanceof Helicopter ? HELI_SHOT : h instanceof BigTank ? BigTank.MG_SHOT : Humvee.GUN_SHOT;
        }
        boolean sniper = kind() == Kind.SNIPER && gun == ModItems.SNIPER_RIFLE;
        if (sniper) range = SNIPER_SHOT;
        Vec3 dir = aimAt.subtract(from).normalize();
        raysThisTick++;
        long t0 = System.nanoTime();
        if (sniper) { Shooting.whiteTracer = true; sniperShots++; }
        float hpBefore = target instanceof LivingEntity tl ? tl.getHealth() + tl.getAbsorptionAmount() : 0f;
        Shooting.shoot(this, from, dir, range, sniper ? 0f : mounted ? 1.0f : gun.spreadDeg + ModItems.SOLDIER_EXTRA_SPREAD, mounted ? ModItems.MOUNT_GUN_DAMAGE : gun.damage * (kind() == Kind.PARATROOPER && ethan.warmachines.War.active() ? PARA_WAR_DAMAGE : ModItems.SOLDIER_DAMAGE),
                Math.max(0f, gun.blastPower), gun.sound, gun.pitch, 1.1f, gun.flash);   // never the pistol's block breaking: see PROGRESS.md
        Shooting.whiteTracer = false;
        if (sniper && target instanceof LivingEntity tl2) {
            float took = hpBefore - (tl2.getHealth() + tl2.getAbsorptionAmount());
            if (took > 0.01f) sniperHits++;
            lastSniperHit = took;
            System.out.println(String.format(java.util.Locale.ROOT, "[war] sniper shot at %s %.0f blocks: took %.1f HP (%.1f left)",
                    tl2.getType().toShortString(), Math.sqrt(distanceToSqr(tl2)), took, tl2.getHealth()));
        }
        long t1 = System.nanoTime();
        brass(level, from, dir);
        lastShootNs = t1 - t0; lastBrassNs = System.nanoTime() - t1;
        shootNsSum += lastShootNs; brassNsSum += lastBrassNs; shotsTimed++;
        inMag--;
        shotCount++;
        totalShots++;
        lastShotAt = now;
        entityData.set(DATA_SHOTS, shotsSynced() + 1);
        burstLeft--;
        nextShotAt = now + (gun == ModItems.PISTOL ? 15 : gun.cooldownTicks);
        if (burstLeft <= 0) {
            var r = getRandom();
            pauseUntil = now + (gun == ModItems.MACHINE_GUN ? 20 : switch (kind()) { case RIFLEMAN, PARATROOPER -> 20 + r.nextInt(21); case SNIPER -> gun.cooldownTicks; default -> 15; });
        }
        if (moraleNear) {
            // phase 11D: near an officer 10% faster (the fraction of a tick carried over, so it is 10% on average)
            moraleCarry += 0.1 * (nextShotAt - now) + (burstLeft <= 0 ? 0.1 * (pauseUntil - now) : 0);
            while (moraleCarry >= 1) { moraleCarry -= 1; if (burstLeft <= 0 && pauseUntil > now + 1) pauseUntil--; else if (nextShotAt > now + 1) nextShotAt--; }
            moraleShots++;
        }
        if (inMag <= 0) startReload(level, now, gun);
    }

    /** A spent case flies out to the right of the gun. */
    private void brass(ServerLevel level, Vec3 from, Vec3 dir) {
        Vec3 right = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 at = from.add(dir.scale(0.4)).add(right.scale(0.25)).add(0, -0.1, 0);
        level.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, net.minecraft.world.item.Items.GOLD_NUGGET),
                at.x, at.y, at.z, 0, right.x * 0.25, 0.18, right.z * 0.25, 1.0);
    }

    private void startReload(ServerLevel level, long now, GunItem gun) {
        if (reloadDoneAt > 0) return;
        reloadDoneAt = now + gun.reloadTicks;
        reloadCount++;
        burstLeft = 0;
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.CROSSBOW_LOADING_MIDDLE, SoundSource.HOSTILE, 0.7f, 1.1f);
    }

    /**
     * A paratrooper out of the door: falls (no fall damage), and 40 blocks above the ground his parachute opens; he then
     * comes down at 0.15 a tick steering for his drop point (Parachute), and on landing advances on the nearest city unit.
     */
    private void freeFall(ServerLevel level, long now) {
        freeFallCalls++;
        if ((onGround() && now - jumpedAt > 2) || isInWater()) { lastFreeFall = "landed without a canopy at y " + (int) getY() + " after " + (now - jumpedAt) + " ticks"; landed(level, now); return; }
        int gy = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ());
        if (getY() - gy <= 40 || now - jumpedAt > 200) {
            var p = Parachute.open(level, this, advanceTarget);
            if (p == null) lastFreeFall = "the canopy did not open at y " + (int) getY() + " (ground " + gy + ")";
        }
    }

    /** Self-test: free-fall ticks seen, and the last thing that went wrong in one. */
    public static int freeFallCalls;
    public static String lastFreeFall = "";

    /** Down: his canopy is collapsing; he marches on the nearest city unit within 150 blocks (else on his drop point). */
    public void landed(ServerLevel level, long now) {
        if (landedAt >= 0) return;
        landedAt = now;
        paraLanded++;
        resetFallDistance();
        home = blockPosition();
        Entity best = null;
        double bd = 150 * 150;
        for (Entity e : level.getEntities(this, getBoundingBox().inflate(150, 64, 150), e -> e.isAlive() && Side.of(e) == Side.Team.CITY
                && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager))) {
            double d = distanceToSqr(e);
            if (d < bd) { bd = d; best = e; }
        }
        advance(best != null ? best.position() : advanceTarget != null ? advanceTarget : position());
    }

    // ------------------------------------------------------------------ the jetpack (Ethan, 16 Oct 2026)
    /** A flight only for this far or more; at most this long; the next one not before this many ticks after landing. */
    public static final double JET_MIN = 18;
    public static final int JET_MAX_TICKS = 600, JET_REST = 100;
    /** Cruise this high over the highest ground on the way; top speed (blocks a tick). */
    public static final double JET_CRUISE = 9, JET_SPEED = 0.55;
    private boolean jetFlying;
    private long jetFrom, jetNext;
    private Vec3 jetTo;
    private double jetLandY;
    private int jetBumps;
    /** Self-test: flights started and ended, on the ground at the end, the longest one (ticks), the highest above the ground. */
    public static int jetFlights, jetLandings, jetLandedOk, jetTimeouts, jetShotDown;
    public static long jetLongest;
    public static double jetHighest;

    public int jetState() { return entityData.get(DATA_JET); }
    public boolean jetpack() { return jetState() > 0; }
    public boolean jetFlying() { return jetFlying; }
    /** Puts a jetpack on his back (on = true) or takes it off. Server. */
    public void setJetpack(boolean on) {
        if (!on && jetFlying) jetEnd(level().getGameTime());
        entityData.set(DATA_JET, (byte) (on ? 1 : 0));
    }

    /** The highest ground (or tree, or roof) at x z; Integer.MIN_VALUE where the world is not loaded (never loaded for this). */
    private static int top(ServerLevel l, double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        if (!l.hasChunkAt(bx, bz)) return Integer.MIN_VALUE;
        return l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, bx, bz);
    }

    /**
     * A jetpack man on his way somewhere far (JET_MIN or more) flies there: only from open sky (nothing over his head) to
     * open ground at the place (its top within 6 blocks of it, so never onto a roof over it or a cliff above it); not while
     * resting after a flight, nor in water. True when he took off.
     */
    /** Open ground to land on at that place: the top there within 6 blocks of it (not a roof over it, nor a cliff above it). */
    public static boolean jetLandable(ServerLevel l, Vec3 dest) {
        if (dest == null) return false;
        int t = top(l, dest.x, dest.z);
        return t != Integer.MIN_VALUE && Math.abs(t - dest.y) <= 6;
    }

    /** Self-test: his own flights, and why the last try did not take off. */
    public int jetMine;
    public String jetWhyNot = "";

    private boolean jetTry(ServerLevel l, long now, Vec3 dest, double dist) {
        if (dest == null || dist < JET_MIN || now < jetNext || !onGround() || isInWater() || getVehicle() != null || ropeFrom >= 0) {
            jetWhyNot = dest == null ? "no place" : dist < JET_MIN ? "near (" + (int) dist + ")" : now < jetNext ? "resting" : !onGround() ? "not on the ground" : isInWater() ? "in water" : getVehicle() != null ? "aboard" : "on a rope";
            return false;
        }
        if (top(l, getX(), getZ()) > Mth.floor(getY()) + 1) { jetWhyNot = "a roof over him"; return false; }   // a roof or a tree over him
        if (!jetLandable(l, dest)) { jetWhyNot = "the place not landable (ground " + top(l, dest.x, dest.z) + ", the place y " + (int) dest.y + ")"; return false; }
        jetWhyNot = "";
        jetMine++;
        int land = top(l, dest.x, dest.z);
        jetTo = dest; jetLandY = land; jetFlying = true; jetFrom = now; jetBumps = 0;
        setNoGravity(true);
        getNavigation().stop();
        entityData.set(DATA_JET, (byte) 2);
        jetFlights++;
        return true;
    }

    /** One tick of flight: up to cruise over the highest ground ahead, along, then straight down onto the place. */
    private void jetStep(ServerLevel l, long now) {
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);   // the walking legs stay out of it
        Vec3 to = new Vec3(jetTo.x - getX(), 0, jetTo.z - getZ());
        double d = to.length();
        double g = Math.max(top(l, getX(), getZ()), jetLandY);
        if (d > 1) {
            Vec3 dir = to.scale(1 / d);
            for (int k = 4; k <= 28 && k < d + 4; k += 4) g = Math.max(g, top(l, getX() + dir.x * k, getZ() + dir.z * k));
        }
        boolean down = d <= 4;
        // (going down it always sinks a little: without gravity he would hang a hair over the ground)
        double vy = down ? Mth.clamp((jetLandY - getY()) * 0.2 - 0.08, -0.45, 0.15) : Mth.clamp((g + JET_CRUISE - getY()) * 0.15, -0.35, 0.45);
        double sp = down ? Math.min(0.2, d * 0.1) : Math.min(JET_SPEED, 0.08 + d * 0.06);
        double vx = d > 0.05 ? to.x / d * sp : 0, vz = d > 0.05 ? to.z / d * sp : 0;
        if (horizontalCollision) { jetBumps++; vy = 0.45; vx *= 0.3; vz *= 0.3; }   // a wall or a tree in the way: up over it
        setDeltaMovement(vx, vy, vz);
        resetFallDistance();
        if (d > 0.5 && target == null) { float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z)); setYRot(yaw); setYBodyRot(yaw); setYHeadRot(yaw); }
        jetHighest = Math.max(jetHighest, getY() - top(l, getX(), getZ()));
        if (onGround() && (down || now - jetFrom > 20)) { if (down) jetLandedOk++; jetEnd(now); return; }
        if (now - jetFrom > JET_MAX_TICKS) { jetTimeouts++; jetEnd(now); }   // never hangs in the air: he drops (no fall damage)
    }

    private void jetEnd(long now) {
        jetLongest = Math.max(jetLongest, now - jetFrom);
        jetFlying = false;
        jetNext = now + JET_REST;
        setNoGravity(false);
        resetFallDistance();
        jetLandings++;
        entityData.set(DATA_JET, (byte) 1);
        if (home == null || mode() == Mode.ADVANCE) standingSince = now;
    }

    /** Client: the two nozzles' flames and smoke while he flies. */
    private void jetFlames() {
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double bx = Mth.sin(yaw) * 0.38, bz = -Mth.cos(yaw) * 0.38, sx = Mth.cos(yaw) * 0.17, sz = Mth.sin(yaw) * 0.17;
        for (int side = -1; side <= 1; side += 2) {
            double x = getX() + bx + sx * side, y = getY() + 0.62, z = getZ() + bz + sz * side;
            level().addParticle(ParticleTypes.FLAME, x, y, z, 0, -0.3, 0);
            if (tickCount % 3 == 0) level().addParticle(ParticleTypes.SMOKE, x, y - 0.3, z, 0, -0.08, 0);
        }
        if (tickCount % 6 == 0) level().playLocalSound(getX(), getY(), getZ(), SoundEvents.BLAZE_BURN, SoundSource.HOSTILE, 0.3f, 1.4f, false);
    }

    /** Walking by order. */
    private void move(ServerLevel level, long now, boolean engaged) {
        var nav = getNavigation();
        switch (mode()) {
            case GUARD -> {
                if (engaged) { nav.stop(); return; }
                if (kind() == Kind.SNIPER) { perchMove(level, now); return; }
                double dh = home == null ? 0 : Math.sqrt(home.distToCenterSqr(position()));
                if (dh > GUARD_RADIUS) {
                    if (jetpack() && jetTry(level, now, Vec3.atBottomCenterOf(home), dh)) return;
                    if ((now + getId()) % 20 == 0) nav.moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 1.0);
                } else if (now >= nextWander && nav.isDone()) {
                    var r = getRandom();
                    nextWander = now + 160 + r.nextInt(240);
                    if (r.nextFloat() < 0.5f) {   // half the time stand and scan, half the time a few slow steps
                        double a = r.nextDouble() * Math.PI * 2, d = 2 + r.nextDouble() * 5;
                        nav.moveTo(home.getX() + 0.5 + Math.cos(a) * d, home.getY(), home.getZ() + 0.5 + Math.sin(a) * d, 0.55);
                    }
                }
            }
            case ADVANCE -> {
                if (advanceTarget == null) { setMode(Mode.GUARD); return; }
                Vec3 to = advanceTarget.subtract(position());
                double dist = to.horizontalDistance();
                if (engaged && (burstLeft > 0 || now < pauseUntil - 10)) { nav.stop(); standingSince = now; return; }   // stop to fire, walk again after the burst
                if (dist < 2.0) { nav.stop(); return; }
                if (jetpack() && !engaged && jetTry(level, now, advanceTarget, dist)) return;
                if ((now + getId()) % 20 == 0 || (nav.isDone() && now - standingSince >= 10)) {
                    // a waypoint at most 32 blocks on, so long marches never ask for a huge path (a new path at most every 10 ticks)
                    Vec3 w = dist <= 32 ? advanceTarget : position().add(to.scale(32 / dist));
                    if (!nav.moveTo(w.x, w.y, w.z, 1.15)) {
                        // no path there: never stand still without a target, step straight on
                        getMoveControl().setWantedPosition(w.x, w.y, w.z, 1.15);
                    }
                    standingSince = now;
                }
            }
            case RETREAT -> {
                if (home == null) return;
                if (jetpack() && jetTry(level, now, Vec3.atBottomCenterOf(home), Math.sqrt(home.distToCenterSqr(position())))) return;
                if (Math.sqrt(home.distToCenterSqr(position())) < 3) { nav.stop(); setMode(Mode.GUARD); return; }
                if ((now + getId()) % 20 == 0 || nav.isDone()) nav.moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 1.2);
            }
            case HOLD -> nav.stop();
        }
    }

    /** Not fighting: a sentry scans slowly left and right around its facing; on parade (HOLD) it looks straight ahead. */
    private void idleLook(long now) {
        if (!getNavigation().isDone()) { setXRot(0f); return; }
        float yaw = holdYaw;
        if (mode() == Mode.GUARD) yaw += 40f * Mth.sin((now + getId() * 37) * (float) (Math.PI * 2 / 220.0));
        setYRot(yaw); setYHeadRot(yaw); setYBodyRot(yaw);
        setXRot(0f);
    }

    // ------------------------------------------------------------------ war spec 08: medic, sniper, engineer
    /** The sniper sees and fires this far; his aiming error per block; the nearest he chooses (closer only when shot at). */
    public static final double SNIPER_RANGE = 210, SNIPER_SHOT = 220, SNIPER_ERROR = 0.0012, SNIPER_MIN = 50;
    /** The medic: looks for the most hurt soldier or player within 25 blocks every 20 ticks, heals 6 every 20 ticks from 4 blocks. */
    public static final double MEDIC_RANGE = 25, MEDIC_REACH = 4;
    public static final float MEDIC_HEAL = 6f;
    /** The engineer: repairs a hurt machine within 6 blocks by 30 every 40 ticks, walks to one within 24. */
    public static final double ENGINEER_REACH = 6, ENGINEER_SEEK = 24;
    public static final float REPAIR = 30f;
    public static final int WALL_EVERY = 1200;

    private GunItem lastGun;
    private Entity forced;
    private LivingEntity patient, machine;
    private long nextHeal, nextRepair, nextWallAt;
    private BlockPos perch;
    /** Self-test: health the medics gave, repairs, sniper rounds and hits, the last sniper hit's damage. */
    public float healGiven, repairGiven;
    public static float totalHealGiven, totalRepairGiven;
    public static int sniperShots, sniperHits, repairs, walls;
    public static float lastSniperHit;
    /** Self-test: when this medic first stood within reach of the patient, and when the patient got its first heal. */
    public long reachedAt = -1, firstHealAt = -1;

    /** Orders this soldier to shoot at e (any side; the radio and the self-test). Null clears it. */
    public void orderTarget(Entity e) { forced = e; target = e; targetVisible = e != null; burstLeft = 0; candidates.clear(); }

    /** Sniper: city units 50..210 blocks away (nearer only the one who shot him), knights and cannon crews (defenders within
     *  6 blocks of a siege engine) first, then the nearest; never the engines themselves; at most 6 candidates. */
    private void sniperScan(ServerLevel level, double range) {
        AABB box = getBoundingBox().inflate(range, range * 0.5, range);
        List<Entity> found = level.getEntities(this, box, e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator()
                && Side.of(e) == Side.Team.CITY && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)
                && !(e instanceof SiegeEngine) && distanceToSqr(e) <= range * range && distanceToSqr(e) >= SNIPER_MIN * SNIPER_MIN);
        java.util.Map<Entity, Integer> band = new java.util.HashMap<>();
        for (Entity e : found) {
            int b = 2;
            if (e instanceof VillageDefender d) {
                if (d.knight()) b = 0;
                else if (!level.getEntitiesOfClass(SiegeEngine.class, d.getBoundingBox().inflate(6), x -> x.isAlive() && Side.of(x) == Side.Team.CITY).isEmpty()) b = 0;
                else b = 1;
            }
            band.put(e, b);
        }
        found.sort(java.util.Comparator.comparingDouble(e -> band.get(e) * 1e7 + distanceToSqr(e)));
        for (int i = 0; i < Math.min(6, found.size()); i++) if (found.get(i) != target) candidates.add(found.get(i));
        LivingEntity h = getLastHurtByMob();
        if (h != null && h != target && Side.of(h) == Side.Team.CITY && h.isAlive() && distanceToSqr(h) <= range * range) { candidates.remove(h); candidates.add(0, h); }
    }

    /** Sniper on guard: up to the highest open ground within 10 blocks of his post, and stays there. */
    private void perchMove(ServerLevel level, long now) {
        var nav = getNavigation();
        if (perch == null && home != null) {
            int best = Integer.MIN_VALUE;
            for (int dx = -10; dx <= 10; dx += 2) for (int dz = -10; dz <= 10; dz += 2) {
                int x = home.getX() + dx, z = home.getZ() + dz;
                if (!level.hasChunkAt(new BlockPos(x, home.getY(), z))) continue;
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (y > best && y - home.getY() < 24) { best = y; perch = new BlockPos(x, y, z); }
            }
            if (perch == null) perch = home;
        }
        if (perch == null) return;
        double d = Math.sqrt(perch.distToCenterSqr(position().x, perch.getY() + 0.5, position().z));
        if (d > 1.5 && ((now + getId()) % 20 == 0 || nav.isDone())) {
            if (!nav.moveTo(perch.getX() + 0.5, perch.getY(), perch.getZ() + 0.5, 1.0)) perch = home;
        } else if (d <= 1.5) nav.stop();
    }

    /** Self-test: the medic's state (T-S3's debug line). */
    public String medicState(long now) {
        return "patient " + (patient == null ? "none" : patient.getType().toShortString() + " " + Math.round(patient.getHealth()) + "/" + Math.round(patient.getMaxHealth())
                + String.format(java.util.Locale.ROOT, " %.1f away", Math.sqrt(distanceToSqr(patient)))) + ", next heal in " + (nextHeal - now) + ", reloading " + (reloadDoneAt > 0)
                + ", tactic " + tacKind + ", mode " + mode() + ", target " + (target == null ? "none" : target.getType().toShortString() + " seen " + targetVisible) + ", seated " + (getVehicle() != null);
    }

    /** Medic: to the most hurt soldier or player within 25 blocks (never a machine), and 6 health every 20 ticks within 4. */
    private boolean medicWork(ServerLevel level, long now) {
        if ((now + getId()) % 20 == 0 || (patient != null && (!patient.isAlive() || patient.getHealth() >= patient.getMaxHealth()))) patient = findPatient(level);
        if (patient == null) return false;
        var nav = getNavigation();
        double d = Math.sqrt(distanceToSqr(patient));
        if (d > MEDIC_REACH) {
            reachedAt = -1;
            if ((now + getId()) % 10 == 0 || nav.isDone()) nav.moveTo(patient, 1.25);
            return true;
        }
        nav.stop();
        if (reachedAt < 0) reachedAt = now;
        Vec3 at = patient.getEyePosition();
        face(at.add(0, -0.6, 0));
        if (now >= nextHeal) {
            nextHeal = now + 20;
            float before = patient.getHealth();
            patient.heal(MEDIC_HEAL);
            float got = patient.getHealth() - before;
            healGiven += got; totalHealGiven += got;
            if (firstHealAt < 0) firstHealAt = now;
            level.sendParticles(ParticleTypes.HEART, at.x, at.y + 0.3, at.z, 3, 0.3, 0.2, 0.3, 0.05);
            level.playSound(null, patient.getX(), patient.getY(), patient.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.8f, 1.4f);
            entityData.set(DATA_SHOTS, shotsSynced());   // (no shot: the hands work, the gun stays down)
        }
        return true;
    }

    private LivingEntity findPatient(ServerLevel level) {
        LivingEntity best = null;
        float worst = 1f;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(MEDIC_RANGE, 12, MEDIC_RANGE),
                x -> x != this && x.isAlive() && (x instanceof Soldier || (x instanceof net.minecraft.world.entity.player.Player p && !p.isSpectator()))
                        && x.getVehicle() == null && x.getHealth() < x.getMaxHealth())) {
            if (distanceToSqr(e) > MEDIC_RANGE * MEDIC_RANGE) continue;
            float f = e.getHealth() / e.getMaxHealth();
            if (f < worst) { worst = f; best = e; }
        }
        return best;
    }

    /** Engineer: to a hurt machine of ours within 24 blocks, and 30 every 40 ticks within 6, with sparks. */
    private boolean engineerWork(ServerLevel level, long now) {
        if ((now + getId()) % 20 == 0 || (machine != null && (!machine.isAlive() || hp(machine) >= maxHp(machine)))) machine = findMachine(level);
        if (machine == null) return false;
        var nav = getNavigation();
        double d = Math.sqrt(distanceToSqr(machine)) - machine.getBbWidth() / 2;
        if (d > ENGINEER_REACH - 1) {
            if ((now + getId()) % 10 == 0 || nav.isDone()) nav.moveTo(machine, 1.15);
            if (d > ENGINEER_REACH) return true;
        } else nav.stop();
        face(machine.getBoundingBox().getCenter());
        if (now >= nextRepair) {
            nextRepair = now + 40;
            float before = hp(machine);
            machine.heal(machine instanceof BigTank ? REPAIR / BigTank.HP_SCALE : REPAIR);
            float got = hp(machine) - before;
            repairGiven += got; totalRepairGiven += got; repairs++;
            Vec3 c = machine.getBoundingBox().getCenter();
            Vec3 at = position().add(c.subtract(position()).normalize().scale(Math.max(0.5, Math.sqrt(distanceToSqr(machine)) - machine.getBbWidth() / 2))).add(0, 1.0, 0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 14, 0.25, 0.25, 0.25, 0.25);
            level.sendParticles(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 3, 0.1, 0.1, 0.1, 0.01);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.5f, 1.6f);
        }
        return true;
    }

    private static float hp(LivingEntity m) { return m instanceof BigTank bt ? bt.hp() : m.getHealth(); }
    private static float maxHp(LivingEntity m) { return m instanceof BigTank ? BigTank.MAX_HP : m.getMaxHealth(); }

    private LivingEntity findMachine(ServerLevel level) {
        LivingEntity best = null;
        double bd = ENGINEER_SEEK * ENGINEER_SEEK;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(ENGINEER_SEEK, 10, ENGINEER_SEEK),
                x -> x.isAlive() && (x instanceof Machine || x instanceof Howitzer) && Side.of(x) == Side.Team.MILITARY && hp(x) < maxHp(x) - 0.5f)) {
            double d = distanceToSqr(e);
            if (d < bd) { bd = d; best = e; }
        }
        return best;
    }

    /** Engineer advancing in war: a sandbag wall 6 blocks ahead, facing the enemy (one a minute; at most 6 stand). */
    private void wallWork(ServerLevel level, long now, boolean engaged) {
        if (!War.fighting() || now < nextWallAt || (now + getId()) % 20 != 0 || advanceTarget == null) return;
        Vec3 enemy = engaged && target != null ? target.position() : advanceTarget;
        double d = enemy.subtract(position()).horizontalDistance();
        if (!engaged && d > 16) return;   // he builds where the fight is: in sight of the enemy, or at his objective
        if (d < 8) enemy = position().add(enemy.subtract(position()).normalize().scale(10));
        Vec3 dd = enemy.subtract(position());
        float yaw = (float) (Mth.atan2(dd.z, dd.x) * Mth.RAD_TO_DEG) - 90f;
        if (ethan.warmachines.Sandbags.build(level, position(), yaw, 6)) { walls++; nextWallAt = now + WALL_EVERY; }
        else nextWallAt = now + 100;
    }

    // ------------------------------------------------------------------ war phase 11D: tactics (Tactics has the plan)
    /** Suppressing fire lasts this long after the target was last seen (ticks). */
    public static final int SUPPRESS_TICKS = 120;
    private int tacKind = -1;
    private Vec3 tacSpot, tacPeek, lastTargetPos, cityHitFrom;
    private long tacFrom, tacUntil, tacEnd = -1000, cityHitAt = -1000, coverNext, retreatAgainAt, moraleAt = -1000;
    private Entity tacThing;   // the machine he walks behind, the medic he falls back to
    private boolean tacReached, moraleNear, moraleUsed;
    private double moraleCarry;
    private int swaps;
    private long swapsFrom;
    /** Self-test: shots fired 10% faster near an officer; cover taken (and the slowest from the hit to being in cover, ticks);
     *  men who fell back to a medic and came back healed. */
    public static int moraleShots, coversTaken, coversReached, retreatsHealed;
    public static long coverSlowest = -1, coverFastest = -1;
    public static String lastHealed = "";
    /** Self-test T-S2: when this soldier got into cover after a hit (game time), -1 if not. */
    public long coverReachedAt = -1;

    public int tacticKind() { return tacKind; }
    public Vec3 tacticSpot() { return tacSpot; }
    public boolean retreating() { return tacKind == ethan.warmachines.Tactics.RETREAT; }
    public int tacticSwaps() { return swaps; }
    public void resetSwaps() { swaps = 0; }
    public boolean moraleNear() { return moraleNear; }

    private long tacPathAt = -100;

    private void startTactic(int k, Vec3 spot, long until, long now, Entity thing) {
        if (tacKind != k) {
            if (now - swapsFrom > 600) { swapsFrom = now; swaps = 0; }
            swaps++;
        }
        tacKind = k; tacSpot = spot; tacUntil = until; tacFrom = now; tacThing = thing; tacReached = false; tacPeek = null;
        getNavigation().stop();
    }

    private void endTactic(long now) {
        if (tacKind < 0) return;
        tacKind = -1; tacSpot = null; tacPeek = null; tacThing = null; tacEnd = now;
        getNavigation().stop();
        standingSince = now - 20;   // the order's walk starts again at once
    }

    /** A shell, boulder or bomb lands near `at` in about 2 s (Tactics.incoming): run out of the blast. */
    public void incoming(Vec3 at, double radius, long now) {
        if (getVehicle() != null || ropeFrom >= 0 || tacKind == ethan.warmachines.Tactics.SHELL || !(level() instanceof ServerLevel l)) return;
        Vec3 away = new Vec3(getX() - at.x, 0, getZ() - at.z);
        double d = away.horizontalDistance();
        away = d < 0.3 ? Vec3.directionFromRotation(0, getYRot()) : away.scale(1 / d);
        double need = Math.max(3, radius + 2.5 - d);
        for (int a : new int[]{0, 40, -40, 80, -80}) {
            Vec3 to = position().add(ethan.warmachines.Tactics.turn(away, a).scale(need));
            BlockPos b = ethan.warmachines.Tactics.stand(l, to.x, to.z, getBlockY());
            if (b == null) continue;
            startTactic(ethan.warmachines.Tactics.SHELL, Vec3.atBottomCenterOf(b), now + 50, now, null);
            return;
        }
    }

    private void tactics(ServerLevel level, long now, boolean engaged, boolean seated) {
        long t0 = System.nanoTime();
        ethan.warmachines.Tactics.ctx = "a soldier's tactics";
        try {
            // the officer (cached every 40 ticks): 10% faster, and one retreat ignored
            if ((now + getId()) % 40 == 5) {
                // only men who fire (not the medic, not the officer himself; seated only at a gun), only in a war
                boolean fires = kind() != Kind.MEDIC && kind() != Kind.PISTOLEER && (!seated || getVehicle() instanceof GunMount gm && gm.isGunSeat(this));
                boolean m = fires && War.active() && ethan.warmachines.Tactics.officerNear(level, this);
                if (m && !moraleNear && ethan.warmachines.Tactics.first(ethan.warmachines.Tactics.MORALE, this))
                    ethan.warmachines.Tactics.log(ethan.warmachines.Tactics.MORALE, kindName() + " " + ethan.warmachines.Tactics.at(this) + (seated ? " (seated)" : ""),
                            "fires 10% faster: an officer within 12", position(), now);
                moraleNear = m;
                ethan.warmachines.Tactics.cost(ethan.warmachines.Tactics.C_MORALE, t0, now);
                t0 = System.nanoTime();
            }
            if (seated || ropeFrom >= 0 || jumpedAt >= 0 && landedAt < 0) { if (tacKind >= 0) endTactic(now); return; }
            if (tacKind >= 0) {
                if (now >= tacUntil) { endTactic(now); return; }
                int k = tacKind;
                ethan.warmachines.Tactics.ctx = "a soldier's tactics: " + ethan.warmachines.Tactics.NAMES[k] + " going on";
                if (k == ethan.warmachines.Tactics.RETREAT) { retreatStep(level, now); return; }
                if (k == ethan.warmachines.Tactics.MOVING || k == ethan.warmachines.Tactics.ARMOUR) { followStep(now, engaged); return; }
                if (k == ethan.warmachines.Tactics.COVER && !tacReached && tacSpot != null && distanceToSqr(tacSpot.x, getY(), tacSpot.z) < 0.8) {
                    tacReached = true;
                    coverReachedAt = now;
                    coversReached++;
                    long took = now - cityHitAt;
                    if (took >= 0 && took < 400) { coverSlowest = Math.max(coverSlowest, took); coverFastest = coverFastest < 0 ? took : Math.min(coverFastest, took); }
                }
                return;
            }
            // the medic: under 30% (or the squad down to under 40%) fall back to the nearest medic within 100
            if ((now + getId()) % 20 == 11 && kind() != Kind.MEDIC && kind() != Kind.SNIPER && now >= retreatAgainAt) {
                boolean low = getHealth() < getMaxHealth() * 0.3f, broken = !low && ethan.warmachines.Tactics.squadBroken(this);
                if (low || broken) {
                    Soldier medic = ethan.warmachines.Tactics.medicFor(level, this, 100);
                    if (medic != null) {
                        if (moraleNear && !moraleUsed && low) {
                            moraleUsed = true;
                            retreatAgainAt = now + 400;
                            ethan.warmachines.Tactics.log(ethan.warmachines.Tactics.MORALE, kindName() + " " + ethan.warmachines.Tactics.at(this),
                                    String.format(java.util.Locale.ROOT, "stays in the fight at %.0f/%.0f health: an officer is near (ignores the retreat once)", getHealth(), getMaxHealth()), position(), now);
                        } else {
                            startTactic(ethan.warmachines.Tactics.RETREAT, medic.position(), now + (low ? 1200 : 300), now, medic);
                            retreatAgainAt = now + 1200;
                            ethan.warmachines.Tactics.log(ethan.warmachines.Tactics.RETREAT, kindName() + " " + ethan.warmachines.Tactics.at(this),
                                    String.format(java.util.Locale.ROOT, "falls back to the medic %s (%.0f away): %s", ethan.warmachines.Tactics.at(medic), Math.sqrt(distanceToSqr(medic)),
                                            low ? String.format(java.util.Locale.ROOT, "%.0f/%.0f health", getHealth(), getMaxHealth()) : "his squad is down to under 40%"), position(), now);
                        }
                        ethan.warmachines.Tactics.cost(ethan.warmachines.Tactics.C_RETREAT, t0, now);
                        t0 = System.nanoTime();
                        return;
                    }
                }
            }
            // cover: hit by the city in the last 1.5 s: a spot within 7 with a block between me and the shooter
            ethan.warmachines.Tactics.ctx = "a soldier's tactics: cover";
            if (cityHitFrom != null && now - cityHitAt <= 30 && now >= coverNext && now - tacEnd > 60 && (now + getId()) % 5 == 0) {
                coverNext = now + 10;
                List<ethan.warmachines.entity.Machine> mach = ethan.warmachines.Tactics.friendlyMachines(level, this, 9);
                Vec3 c = ethan.warmachines.Tactics.coverSpot(level, this, cityHitFrom, 7.5, 2, mach);
                if (c != null) {
                    boolean lee = false;
                    for (var m : mach) if (Math.hypot(m.getX() - c.x, m.getZ() - c.z) < m.getBbWidth() / 2 + 2.2) { lee = true; break; }
                    startTactic(lee ? ethan.warmachines.Tactics.MOVING : ethan.warmachines.Tactics.COVER, c, now + 120, now, null);
                    tacKind = ethan.warmachines.Tactics.COVER;   // both are cover from here on (leaning out the same way)
                    // the lean-out spot: back toward where he was hit (he could see the shooter from there), at most 2 blocks
                    Vec3 back = position().subtract(c);
                    double bl = back.horizontalDistance();
                    tacPeek = bl < 0.5 ? null : c.add(back.x / bl * Math.min(2, bl), 0, back.z / bl * Math.min(2, bl));
                    coversTaken++;
                    ethan.warmachines.Tactics.log(lee ? ethan.warmachines.Tactics.MOVING : ethan.warmachines.Tactics.COVER, kindName() + " " + ethan.warmachines.Tactics.at(this),
                            String.format(java.util.Locale.ROOT, "takes cover %s (%.1f away)%s, shot at from %s", ethan.warmachines.Tactics.at(c), Math.sqrt(distanceToSqr(c)),
                                    lee ? " in the lee of one of our machines" : " behind a block", ethan.warmachines.Tactics.at(cityHitFrom)), c, now);
                }
                return;
            }
            // walk behind a tank, truck or Humvee of ours going the same way (after the breach behind a tank: through the gap)
            ethan.warmachines.Tactics.ctx = "a soldier's tactics: moving cover";
            if (mode() == Mode.ADVANCE && advanceTarget != null && !engaged && (now + getId()) % 20 == 13 && now - tacEnd > 40 && kind() != Kind.MEDIC && kind() != Kind.ENGINEER) {
                Vec3 go = advanceTarget.subtract(position());
                double gd = go.horizontalDistance();
                if (gd > 14) {
                    Entity best = null;
                    double bd = 1e9;
                    for (var m : ethan.warmachines.Tactics.friendlyMachines(level, this, 20)) {
                        Vec3 v = m.getDeltaMovement();
                        double sp = v.horizontalDistance();
                        if (sp < 0.04) continue;
                        if ((v.x * go.x + v.z * go.z) / (sp * gd) < 0.64) continue;   // within 50 degrees of my way
                        if ((m.getX() - getX()) * go.x + (m.getZ() - getZ()) * go.z < -2 * gd) continue;   // well behind me
                        double d = distanceToSqr(m);
                        if (d < bd) { bd = d; best = m; }
                    }
                    if (best != null) {
                        boolean armour = best instanceof Tank && ethan.warmachines.WarManager.breached;
                        int k = armour ? ethan.warmachines.Tactics.ARMOUR : ethan.warmachines.Tactics.MOVING;
                        startTactic(k, behind(best), now + 400, now, best);
                        ethan.warmachines.Tactics.log(k, kindName() + " " + ethan.warmachines.Tactics.at(this),
                                (armour ? "follows a tank through the breach, " : "walks behind a ") + best.getType().toShortString() + " " + ethan.warmachines.Tactics.at(best)
                                        + " going his way (" + (int) Math.sqrt(bd) + " away)", position(), now);
                    }
                }
                return;
            }
        } catch (RuntimeException ex) {
            ethan.warmachines.WarManager.errors++;
            ethan.warmachines.WarManager.lastError = "soldier tactics: " + ex;
            endTactic(now);
        } finally {
            ethan.warmachines.Tactics.cost(ethan.warmachines.Tactics.C_COVER, t0, now);
        }
    }

    private String kindName() { return kind().name().toLowerCase(java.util.Locale.ROOT); }

    /** Behind the machine (3 past its back) and a little to one side (by his id), at its height. */
    private Vec3 behind(Entity m) {
        Vec3 v = m.getDeltaMovement();
        Vec3 f = v.horizontalDistance() > 0.02 ? new Vec3(v.x, 0, v.z).normalize() : Vec3.directionFromRotation(0, m.getYRot()).multiply(1, 0, 1).normalize();
        double side = (getId() & 1) == 0 ? -1.4 : 1.4;
        return m.position().add(f.scale(-(m.getBbWidth() / 2 + 2.5))).add(-f.z * side, 0, f.x * side);
    }

    /** Behind our machine while it goes our way and stays within 25 (after the breach, a tank: within 8 of it). */
    private void followStep(long now, boolean engaged) {
        Entity m = tacThing;
        if (m == null || !m.isAlive() || m.isRemoved() || distanceToSqr(m) > 25 * 25 || advanceTarget == null) { endTactic(now); return; }
        Vec3 v = m.getDeltaMovement();
        Vec3 go = advanceTarget.subtract(position());
        double sp = v.horizontalDistance(), gd = go.horizontalDistance();
        if (gd < 10) { endTactic(now); return; }
        if (sp < 0.02) { if (now - tacFrom > 100 && (now + getId()) % 20 == 0) endTactic(now); return; }   // stopped: wait a little, then on with the order
        if ((v.x * go.x + v.z * go.z) / (sp * gd) < 0.3) { endTactic(now); return; }
        if ((now + getId()) % 5 == 0) tacSpot = behind(m);
    }

    /** Back to the medic until healed (80%), or the squad's 15 s regroup is over. */
    private void retreatStep(ServerLevel level, long now) {
        boolean low = tacUntil - tacFrom > 300;
        if (getHealth() >= getMaxHealth() * 0.8f && (low || now - tacFrom > 300)) {
            if (low) {
                retreatsHealed++;
                lastHealed = String.format(java.util.Locale.ROOT, "%s healed to %.0f/%.0f in %d s", kindName(), getHealth(), getMaxHealth(), (now - tacFrom) / 20);
                if (retreatsHealed <= ethan.warmachines.Tactics.LOG_MAX)
                    ethan.warmachines.Tactics.out("[war] tactic: retreat " + kindName() + " " + ethan.warmachines.Tactics.at(this) + " back to the fight, " + lastHealed);
            }
            endTactic(now);
            return;
        }
        if ((now + getId()) % 20 == 0) {
            Entity m = tacThing;
            if (m == null || !m.isAlive()) {
                Soldier n = ethan.warmachines.Tactics.medicFor(level, this, 100);
                if (n == null) { endTactic(now); return; }
                tacThing = n;
                m = n;
            }
            tacSpot = m.position();
        }
    }

    /** Walks to the tactic's spot (from cover, out to the lean-out spot every 1.5 s to fire, and back). */
    private void tacMove(long now) {
        Vec3 to = tacSpot;
        if (to == null) { getNavigation().stop(); return; }
        if (tacKind == ethan.warmachines.Tactics.COVER && tacReached && tacPeek != null && (now - tacFrom) % 50 >= 30) to = tacPeek;
        double near = tacKind == ethan.warmachines.Tactics.RETREAT ? 3.0 : tacKind == ethan.warmachines.Tactics.MOVING || tacKind == ethan.warmachines.Tactics.ARMOUR ? 1.5 : 0.6;
        var nav = getNavigation();
        if (distanceToSqr(to.x, getY(), to.z) < near * near) { nav.stop(); return; }
        double speed = tacKind == ethan.warmachines.Tactics.SHELL ? 1.45 : tacKind == ethan.warmachines.Tactics.RETREAT ? 1.25 : tacKind == ethan.warmachines.Tactics.COVER ? 1.45 : 1.2;
        // a new path when the last one is done (a failed path leaves it done: not a new one every tick), or every 10 ticks when
        // the path goes elsewhere (a moving medic or machine, the next leg); not a new one every 10 ticks on the way to the same
        // spot (each new path made the man stop and start: quick war run 7's staged cover took 3.2 s to a spot 6.3 away)
        BlockPos nt = nav.getTargetPos();
        boolean elsewhere = nt == null || Math.abs(nt.getX() + 0.5 - to.x) > 1.2 || Math.abs(nt.getZ() + 0.5 - to.z) > 1.2;
        if (nav.isDone() && now - tacPathAt >= 5 || elsewhere && now - tacPathAt >= 10) {
            tacPathAt = now;
            ethan.warmachines.Tactics.path(this, to.x, to.y, to.z, speed, now);
        }
    }
}
