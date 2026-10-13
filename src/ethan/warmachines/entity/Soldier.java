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
 * ({@link BigTank#crewFire}).
 * <p>Guns: the player's table with damage x0.7 and spread +1.5 deg, own magazine, real reloads (it stands still, crouched),
 * bursts (rifle 3..5, gunner 10..20 then 20 ticks off, pistol one shot every 15). Only fights in war ({@link War#active()}),
 * only the CITY side, never its own side; vanilla mobs are not its business.
 * <p>Cost: one target search every 10 ticks (staggered by id), path recomputed every 20, at most one ray a tick (a sight
 * check or a shot, never both).
 */
public class Soldier extends PathfinderMob implements Side.Sided {
    public enum Kind { RIFLEMAN, GUNNER, PISTOLEER, PILOT, PARATROOPER }
    public enum Mode { GUARD, ADVANCE, RETREAT, HOLD }

    private static final EntityDataAccessor<Byte> DATA_KIND = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_VARIANT = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_FACE = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_MODE = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_FLAGS = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_SHOTS = SynchedEntityData.defineId(Soldier.class, EntityDataSerializers.INT);

    public static final int AIMING = 1, FIRING = 2, RELOADING = 4;
    public static final int CAMO = 0, BLACK = 1, GOLD = 2, FACES = 6;
    /** A helicopter door gunner sees and fires this far (SPEC-07); his round flies a little further. */
    public static final double HELI_RANGE = 120, HELI_SHOT = 130;
    /** Self-test: when this paratrooper left the helicopter (game time), and when he landed. */
    public long jumpedAt = -1, landedAt = -1;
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
        float blackChance = switch (kind) { case RIFLEMAN -> 0.3f; case GUNNER -> 0.65f; case PISTOLEER -> 0.4f; case PILOT -> 0f; case PARATROOPER -> 0f; };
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
    /** Which way it faces when standing (GUARD scans around it, HOLD stands still facing it, e.g. a parade row). */
    public void setHoldYaw(float yaw) { holdYaw = yaw; }
    /** The order to march: ADVANCE toward t. */
    public void advance(Vec3 t) { advanceTarget = t; setMode(Mode.ADVANCE); }
    public Entity target() { return target; }

    public GunItem gun() {
        return switch (kind()) { case RIFLEMAN, PARATROOPER -> ModItems.AK; case GUNNER -> ModItems.MACHINE_GUN; default -> ModItems.PISTOL; };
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
            gear(EquipmentSlot.HEAD, k != Kind.RIFLEMAN ? null : black ? ModItems.BLACK_COMBAT_HELMET : ModItems.COMBAT_HELMET);
            gear(EquipmentSlot.CHEST, black ? ModItems.BLACK_TACTICAL_VEST : ModItems.TACTICAL_VEST);
            gear(EquipmentSlot.LEGS, black ? ModItems.BLACK_COMBAT_PANTS : ModItems.COMBAT_PANTS);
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
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && kind() == Kind.PARATROOPER && jumpedAt >= 0 && landedAt < 0) paraHurt++;
        return hurt;
    }

    /** Falls with the normal death animation and drops nothing; the helmet pops off in a small puff. */
    @Override
    public void die(DamageSource source) {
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
        if (home != null) out.putIntArray("SoldierHome", new int[]{home.getX(), home.getY(), home.getZ()});
        if (advanceTarget != null) {
            out.putDouble("SoldierTargetX", advanceTarget.x); out.putDouble("SoldierTargetY", advanceTarget.y); out.putDouble("SoldierTargetZ", advanceTarget.z);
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
        in.getIntArray("SoldierHome").filter(a -> a.length == 3).ifPresent(a -> home = new BlockPos(a[0], a[1], a[2]));
        double tx = in.getDoubleOr("SoldierTargetX", Double.NaN);
        if (!Double.isNaN(tx)) advanceTarget = new Vec3(tx, in.getDoubleOr("SoldierTargetY", 0), in.getDoubleOr("SoldierTargetZ", 0));
        inMag = gun().magazine;
    }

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
        GunItem gun = gun();
        // reload finishing
        if (reloadDoneAt > 0 && now >= reloadDoneAt) {
            inMag = gun.magazine;
            reloadDoneAt = 0;
            reloadDoneCount++;
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.CROSSBOW_LOADING_END, SoundSource.HOSTILE, 0.7f, 1.2f);
        }
        Entity veh = getVehicle();
        boolean heli = veh instanceof Helicopter;
        boolean seated = veh instanceof BigTank || heli || veh instanceof Parachute;
        if (kind() == Kind.PARATROOPER && veh == null && jumpedAt >= 0 && landedAt < 0) freeFall(level, now);
        double range = heli ? HELI_RANGE : seated ? SEAT_RANGE : mode() == Mode.ADVANCE ? ADVANCE_RANGE : GUARD_RANGE;
        boolean mayFight = War.active() || hitByCityRecently(now);
        // in a helicopter only a door gunner fights (the pilot flies, the cabin waits for the jump); a pilot never fires; nor does anyone under a canopy
        if (kind() == Kind.PILOT || veh instanceof Parachute || heli && !(kind() == Kind.GUNNER && ((Helicopter) veh).isGunSeat(this))) mayFight = false;
        if (veh == null && jumpedAt >= 0 && landedAt < 0 && !onGround()) mayFight = false;
        if (mode() == Mode.RETREAT && !hitByCityRecently(now)) mayFight = false;
        // the target: searched every 10 ticks (staggered), sight checked one candidate a tick, the target itself every 5
        if (!mayFight) { target = null; candidates.clear(); }
        else {
            if (target != null && (!target.isAlive() || target.isRemoved() || distanceToSqr(target) > range * range || !Side.enemies(this, target))) { target = null; targetVisible = false; }
            if ((now + getId()) % 10 == 0) scan(level, range);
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
        if (engaged) lastSawTarget = now;
        // movement by mode
        if (seated) {
            getNavigation().stop();
        } else if (reloadDoneAt > 0) {
            getNavigation().stop();   // reloading: stand still, crouched
        } else {
            move(level, now, engaged);
        }
        // aim and fire
        if (engaged) {
            Vec3 aimAt = aimPoint(target);
            face(aimAt);
            if (reloadDoneAt == 0 && raysThisTick == 0 && now >= nextShotAt) tryFire(level, now, gun, aimAt, seated);
        } else if (!seated) {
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

    /** One ray: can I see it (from the window when seated)? */
    private boolean sees(Entity e) {
        raysThisTick++;
        Vec3 from = getEyePosition();
        if (getVehicle() instanceof BigTank bt) {
            Vec3 w = bt.crewFire(this, e.getBoundingBox().getCenter());
            if (w == null) return false;   // not out of my side's windows
            from = w;
        } else if (getVehicle() instanceof Helicopter h) {
            Vec3 w = h.doorGunFire(this, e.getBoundingBox().getCenter(), false);
            if (w == null) return false;   // not in my door's half
            from = w;
        }
        Vec3 to = new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ());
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
        if (burstLeft <= 0) {
            if (now < pauseUntil) return;
            var r = getRandom();
            burstLeft = switch (kind()) { case RIFLEMAN, PARATROOPER -> 3 + r.nextInt(3); case GUNNER -> 10 + r.nextInt(11); default -> 1; };
            double err = Math.sqrt(distanceToSqr(target)) * 0.035;   // this burst's aiming error, about 2 degrees
            burstError = new Vec3((r.nextDouble() - 0.5) * 2 * err, (r.nextDouble() - 0.5) * err, (r.nextDouble() - 0.5) * 2 * err);
        }
        Vec3 from = getEyePosition().add(0, -0.25, 0);
        double range = Math.min(gun.range, RANGE);
        if (seated && getVehicle() instanceof BigTank bt) {
            Vec3 w = bt.crewFire(this, aimAt);
            if (w == null) return;
            from = w;
        } else if (seated && getVehicle() instanceof Helicopter h) {
            Vec3 w = h.doorGunFire(this, aimAt, true);
            if (w == null) return;
            from = w;
            range = HELI_SHOT;
        }
        Vec3 dir = aimAt.subtract(from).normalize();
        raysThisTick++;
        long t0 = System.nanoTime();
        Shooting.shoot(this, from, dir, range, gun.spreadDeg + ModItems.SOLDIER_EXTRA_SPREAD, gun.damage * ModItems.SOLDIER_DAMAGE,
                Math.max(0f, gun.blastPower), gun.sound, gun.pitch, 1.1f, gun.flash);   // never the pistol's block breaking: see PROGRESS.md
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
        nextShotAt = now + (kind() == Kind.PISTOLEER || kind() == Kind.PILOT ? 15 : gun.cooldownTicks);
        if (burstLeft <= 0) {
            var r = getRandom();
            pauseUntil = now + switch (kind()) { case RIFLEMAN, PARATROOPER -> 20 + r.nextInt(21); case GUNNER -> 20; default -> 15; };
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

    /** Walking by order. */
    private void move(ServerLevel level, long now, boolean engaged) {
        var nav = getNavigation();
        switch (mode()) {
            case GUARD -> {
                if (engaged) { nav.stop(); return; }
                double dh = home == null ? 0 : Math.sqrt(home.distToCenterSqr(position()));
                if (dh > GUARD_RADIUS) {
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
}
