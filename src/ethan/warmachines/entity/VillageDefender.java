package ethan.warmachines.entity;

import ethan.warmachines.Golems;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Shooting;
import ethan.warmachines.Side;
import ethan.warmachines.War;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsTargetGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The city's foot soldiers (war spec 06): SWORDSMAN (chainmail under a blue and white tabard, round helmet, iron sword)
 * and KNIGHT (full plate, plumed great helm, kite shield, diamond sword). CITY side.
 * <p>Peace: wanders within 15 blocks of its post (or walks its patrol path when the builder gave one), fights back only
 * when hit, and cuts down monsters that come near. War ({@link War#active()}): swordsmen rush any MILITARY unit (players
 * too, never in creative or spectator) within {@link #RUSH_RADIUS} blocks of the city centre; with nothing to fight they
 * go to the gate. Knights guard the keep: they stay at their post and rush only what comes within {@link #KEEP_RADIUS}
 * of the centre (or within 12 blocks of themselves). Melee: one swing per 20 ticks.
 * <p>Numbers: swordsman HP 80, armour 8, melee 12, speed 0.3, knockback resistance 0.6; knight HP 160, armour 15,
 * melee 18, speed 0.27, knockback resistance 0.9. The knight's shield takes bullets from the front at x0.3. Their blows
 * on machines are scaled by {@link Machine} (half of what a golem's blow does to it). Drops nothing, 5 XP.
 * <p>Cost: one look every 10 ticks per defender (staggered by id); in war, one shared search of the city a 10 ticks.
 */
public class VillageDefender extends PathfinderMob implements Side.Sided {
    public enum Rank { SWORDSMAN, KNIGHT, ARCHER }

    private static final EntityDataAccessor<Byte> DATA_RANK = SynchedEntityData.defineId(VillageDefender.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_FACE = SynchedEntityData.defineId(VillageDefender.class, EntityDataSerializers.BYTE);
    public static final int FACES = 4;
    public static final double RUSH_RADIUS = 80, KEEP_RADIUS = 40, POST_RADIUS = 15, SELF_DEFENCE = 12, MONSTERS = 16;
    /** The knight's shield: bullets from within this many degrees of its front do x{@link #SHIELD_SCALE}. */
    public static final double SHIELD_ARC = 90;
    public static final float SHIELD_SCALE = 0.3f;
    /** A defender's blow on a machine does this much of what a golem's blow would (Machine.damageTakenScale). */
    public static final float VS_MACHINE = 0.5f;

    private BlockPos post;
    private final List<BlockPos> patrol = new ArrayList<>();
    private int patrolAt;
    private long nextWander;
    /** Self-test: blows landed, bullets the shield took, hits taken. */
    public int blows, shieldBlocks;
    public static int totalBlows, totalShieldBlocks;

    public VillageDefender(EntityType<? extends VillageDefender> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 80.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.ATTACK_DAMAGE, 12.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.FOLLOW_RANGE, 96.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_RANK, (byte) 0);
        b.define(DATA_FACE, (byte) 0);
    }

    // ------------------------------------------------------------------ the API for the city builder and the war manager
    /** A defender of this rank at pos with its post there (yaw: which way it faces). */
    public static VillageDefender spawn(ServerLevel level, Vec3 pos, Rank rank, BlockPos post, float yaw) {
        VillageDefender d = ethan.warmachines.ModEntities.DEFENDER.create(level, EntitySpawnReason.COMMAND);
        if (d == null) return null;
        d.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        d.setYHeadRot(yaw); d.setYBodyRot(yaw);
        long seed = Mth.getSeed((int) Math.floor(pos.x), (int) Math.floor(pos.y), (int) Math.floor(pos.z));
        d.setup(rank, (int) Math.floorMod(seed, FACES));
        d.post = post != null ? post : BlockPos.containing(pos);
        level.addFreshEntity(d);
        return d;
    }

    /** Rank and face: sets the rank's numbers (healed to full) and puts the sword in its hand. */
    public void setup(Rank rank, int face) {
        entityData.set(DATA_RANK, (byte) rank.ordinal());
        entityData.set(DATA_FACE, (byte) Mth.clamp(face, 0, FACES - 1));
        boolean k = rank == Rank.KNIGHT;
        if (rank == Rank.ARCHER) {   // war spec 08: HP 50, armour 4, a vanilla bow
            base(Attributes.MAX_HEALTH, 50);
            base(Attributes.ARMOR, 4);
            base(Attributes.ATTACK_DAMAGE, 3);
            base(Attributes.MOVEMENT_SPEED, 0.3);
            base(Attributes.KNOCKBACK_RESISTANCE, 0.3);
            setHealth(getMaxHealth());
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            return;
        }
        base(Attributes.MAX_HEALTH, k ? 160 : 80);
        base(Attributes.ARMOR, k ? 15 : 8);
        base(Attributes.ATTACK_DAMAGE, k ? 18 : 12);
        base(Attributes.MOVEMENT_SPEED, k ? 0.27 : 0.3);
        base(Attributes.KNOCKBACK_RESISTANCE, k ? 0.9 : 0.6);
        setHealth(getMaxHealth());
        // the vanilla sword, with its own damage bonus taken off (the rank's melee number is the whole blow)
        ItemStack st = new ItemStack(k ? Items.DIAMOND_SWORD : Items.IRON_SWORD);
        st.set(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        setItemSlot(EquipmentSlot.MAINHAND, st);
    }

    private void base(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, double v) {
        var inst = getAttribute(a);
        if (inst != null) inst.setBaseValue(v);
    }

    public Rank rank() { return Rank.values()[Mth.clamp(entityData.get(DATA_RANK), 0, Rank.values().length - 1)]; }
    public boolean knight() { return rank() == Rank.KNIGHT; }
    public boolean archer() { return rank() == Rank.ARCHER; }
    public int face() { return entityData.get(DATA_FACE); }
    public BlockPos post() { return post; }
    public void setPost(BlockPos p) { post = p; }

    /**
     * War phase 11B: a keep guard holds a spot in the keep's hall: it goes only for invaders within {@link #GUARD_SEEK} of
     * itself that are also within {@link #GUARD_REACH} of its spot, and otherwise walks back to the spot. Set and cleared
     * by the keep defence ({@code ethan.warmachines.KeepDefence}); not saved, so its own post is never changed and a
     * restart in the middle of a war leaves nothing behind.
     */
    private BlockPos guardSpot;
    public static final double GUARD_SEEK = 24, GUARD_REACH = 30;
    public boolean keepGuard() { return guardSpot != null; }
    public BlockPos guardSpot() { return guardSpot; }
    public void setGuardSpot(BlockPos p) { guardSpot = p; }

    /**
     * War phase 11B: where a swordsman with nothing to fight waits: just inside the gate, a quarter of the way from the
     * gate to the centre, behind the wall and spread across the street (before, they all waited in a crowd in the gateway,
     * in the tanks' sights, and the tanks' shells and rockets killed most of the city's fighters in the first two minutes
     * of every war; half way to the centre, tried first, kept them out of the fight so long that the city won 3 of 3).
     */
    public static final double MUSTER = 0.25;
    public static BlockPos muster(BlockPos centre, BlockPos gate, int id) {
        double gx = gate.getX() + 0.5, gz = gate.getZ() + 0.5, cx = centre.getX() + 0.5, cz = centre.getZ() + 0.5;
        double dx = cx - gx, dz = cz - gz, len = Math.max(1e-3, Math.sqrt(dx * dx + dz * dz));
        double side = (Math.floorMod(id, 7) - 3) * 4.0;
        double x = gx + dx * MUSTER + (-dz / len) * side, z = gz + dz * MUSTER + (dx / len) * side;
        return BlockPos.containing(x, gate.getY(), z);
    }
    /** The wall-walk waypoints it walks in peace, in order and back to the first (empty = wander near its post). */
    public void setPatrol(List<BlockPos> path) { patrol.clear(); if (path != null) patrol.addAll(path); patrolAt = 0; }
    public List<BlockPos> patrol() { return patrol; }

    @Override public Side.Team team() { return Side.Team.CITY; }

    // ------------------------------------------------------------------ rules
    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(3, new MoveTowardsTargetGoal(this, 1.0, 48f));
    }

    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override protected boolean shouldDropLoot(ServerLevel l) { return false; }
    @Override protected void dropEquipment(ServerLevel l) {}
    @Override protected void dropCustomDeathLoot(ServerLevel l, DamageSource s, boolean b) {}
    @Override protected int getBaseExperienceReward(ServerLevel l) { return 5; }
    @Override public boolean canPickUpLoot() { return false; }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.VINDICATOR_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.VINDICATOR_DEATH; }
    @Override protected SoundEvent getAmbientSound() { return null; }

    /** Never hurt by its own side; the knight's shield takes bullets from the front. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (Side.of(source.getEntity()) == Side.Team.CITY) return false;
        if (source.getEntity() != source.getDirectEntity() && Side.of(source.getDirectEntity()) == Side.Team.CITY) return false;
        if (knight() && Shooting.SHOOTING && source.getEntity() != null && fromFront(source.getEntity().position())) {
            amount *= SHIELD_SCALE;
            shieldBlocks++;
            totalShieldBlocks++;
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 0.8f, 1.0f + getRandom().nextFloat() * 0.2f);
        }
        return super.hurtServer(level, source, amount);
    }

    /** Within SHIELD_ARC degrees of where its body faces. */
    public boolean fromFront(Vec3 at) {
        Vec3 d = at.subtract(position());
        double yaw = Math.toRadians(yBodyRot);
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        double h = Math.hypot(d.x, d.z);
        if (h < 1e-4) return true;
        return (d.x * fwd.x + d.z * fwd.z) / h >= Math.cos(Math.toRadians(SHIELD_ARC));
    }

    /** A blow: counted (self-test); a light shove on players comes with every hit. */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit) {
            blows++;
            totalBlows++;
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.8f, knight() ? 0.8f : 1.0f);
        }
        return hit;
    }

    // ------------------------------------------------------------------ saving
    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("DefenderRank", rank().ordinal());
        out.putInt("DefenderFace", face());
        if (post != null) out.putIntArray("DefenderPost", new int[]{post.getX(), post.getY(), post.getZ()});
        if (!patrol.isEmpty()) {
            int[] a = new int[patrol.size() * 3];
            for (int i = 0; i < patrol.size(); i++) { a[i * 3] = patrol.get(i).getX(); a[i * 3 + 1] = patrol.get(i).getY(); a[i * 3 + 2] = patrol.get(i).getZ(); }
            out.putIntArray("DefenderPatrol", a);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(DATA_RANK, (byte) Mth.clamp(in.getIntOr("DefenderRank", 0), 0, Rank.values().length - 1));
        entityData.set(DATA_FACE, (byte) Mth.clamp(in.getIntOr("DefenderFace", 0), 0, FACES - 1));
        in.getIntArray("DefenderPost").filter(a -> a.length == 3).ifPresent(a -> post = new BlockPos(a[0], a[1], a[2]));
        patrol.clear();
        in.getIntArray("DefenderPatrol").ifPresent(a -> { for (int i = 0; i + 2 < a.length; i += 3) patrol.add(new BlockPos(a[i], a[i + 1], a[i + 2])); });
    }

    // ------------------------------------------------------------------ thinking
    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        long t0 = System.nanoTime();
        think(level);
        PerfStats.SERVER.add("defender", t0);
    }

    // one shared list of the military units inside the city, refreshed at most every 10 ticks (all defenders use it)
    private static final List<LivingEntity> INVADERS = new ArrayList<>();
    private static long invadersAt = Long.MIN_VALUE;
    private static BlockPos invadersCentre;

    private static List<LivingEntity> invaders(ServerLevel level, BlockPos centre) {
        long now = level.getGameTime();
        if (now - invadersAt < 10 && centre.equals(invadersCentre)) return INVADERS;
        invadersAt = now;
        invadersCentre = centre;
        INVADERS.clear();
        AABB box = new AABB(centre).inflate(RUSH_RADIUS, RUSH_RADIUS * 0.5, RUSH_RADIUS);
        for (Entity e : level.getEntitiesOfClass(LivingEntity.class, box, x -> x.isAlive() && !x.isSpectator() && Side.of(x) == Side.Team.MILITARY
                && x.getVehicle() == null && x.distanceToSqr(centre.getX() + 0.5, x.getY(), centre.getZ() + 0.5) <= RUSH_RADIUS * RUSH_RADIUS))
            if (fair(e)) INVADERS.add((LivingEntity) e);
        return INVADERS;
    }

    private static boolean fair(Entity e) {
        return !(e instanceof net.minecraft.world.entity.player.Player p) || (!p.isCreative() && !p.isSpectator());
    }

    private void think(ServerLevel level) {
        long now = level.getGameTime();
        if (post == null) post = blockPosition();
        if (tactics(level, now)) return;
        if (archer()) { archerThink(level, now); return; }
        LivingEntity cur = getTarget();
        boolean war = War.fighting();
        // drop a target that is gone, unfair, or (in peace) on the other side and not one who just hit me
        // phase 14 (T-WH7): while the fight waits for him, not even one who just hit me (he himself excepted)
        if (cur != null && (!cur.isAlive() || !fair(cur) || (!war && Side.of(cur) == Side.Team.MILITARY && (!hitBy(cur, now) || waitsFor(cur))))) {
            setTarget(null);
            cur = null;
        }
        if ((now + getId()) % 10 != 0) return;
        BlockPos gs = guardSpot;
        if (war && gs != null) {
            // the keep's hall: whoever comes in (near me and near my spot), else back to my spot
            double gx = gs.getX() + 0.5, gz = gs.getZ() + 0.5, reach2 = GUARD_REACH * GUARD_REACH;
            LivingEntity m = Golems.nearestMilitary(level, this, GUARD_SEEK);
            if (m != null && m.distanceToSqr(gx, m.getY(), gz) > reach2) m = null;
            if (m != null && (cur == null || Side.of(cur) != Side.Team.MILITARY || distanceToSqr(m) + 9 < distanceToSqr(cur))) { setTarget(m); cur = m; }
            if (cur != null && Side.of(cur) == Side.Team.MILITARY && cur.distanceToSqr(gx, cur.getY(), gz) > reach2) { setTarget(null); cur = null; }
            if (cur == null && distanceToSqr(gx, gs.getY(), gz) > 4 && (now + getId()) % 20 == 0)
                getNavigation().moveTo(gx, gs.getY(), gz, 1.1);
            return;
        }
        if (!war && gs != null) guardSpot = null;
        if (war) {
            BlockPos centre = War.cityCentre() != null ? War.cityCentre() : post;
            LivingEntity best = null;
            double bd = Double.MAX_VALUE;
            double keep2 = KEEP_RADIUS * KEEP_RADIUS, self2 = SELF_DEFENCE * SELF_DEFENCE;
            for (LivingEntity e : invaders(level, centre)) {
                if (!e.isAlive()) continue;
                double dc = e.distanceToSqr(centre.getX() + 0.5, e.getY(), centre.getZ() + 0.5), dm = distanceToSqr(e);
                if (knight() && dc > keep2 && dm > self2) continue;   // the knights hold the keep and come out last
                if (dm < bd) { bd = dm; best = e; }
            }
            // a unit riding a machine: the machine is what gets hit
            if (best != null && best.getRootVehicle() instanceof LivingEntity v && v != best) best = v;
            if (best != null && (cur == null || Side.of(cur) != Side.Team.MILITARY || bd + 9 < distanceToSqr(cur))) setTarget(best);
            // a machine that is not in the list (they carry their crews): look near me for it
            if (getTarget() == null) {
                LivingEntity m = Golems.nearestMilitary(level, this, knight() ? SELF_DEFENCE : 24);
                if (m != null && m.distanceToSqr(centre.getX() + 0.5, m.getY(), centre.getZ() + 0.5) <= RUSH_RADIUS * RUSH_RADIUS) setTarget(m);
            }
            if (getTarget() == null) {
                BlockPos to = knight() || War.cityGate() == null ? post : muster(centre, War.cityGate(), getId());
                if (to != null && distanceToSqr(to.getX() + 0.5, to.getY(), to.getZ() + 0.5) > 9 && (now + getId()) % 40 == 0)
                    getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1.0);
            }
            return;
        }
        // peace: monsters near the post are fair game
        if (cur == null) {
            for (Entity e : level.getEntities(this, getBoundingBox().inflate(MONSTERS, 6, MONSTERS),
                    x -> x instanceof net.minecraft.world.entity.monster.Enemy && !(x instanceof net.minecraft.world.entity.monster.Creeper)
                            && x instanceof LivingEntity && x.isAlive() && Side.of(x) == Side.Team.NONE)) {
                setTarget((LivingEntity) e);
                cur = (LivingEntity) e;
                break;
            }
        }
        if (cur == null) {
            LivingEntity h = getLastHurtByMob();
            if (h != null && hitBy(h, now) && h.isAlive() && fair(h) && !waitsFor(h)) { setTarget(h); cur = h; }
        }
        if (cur != null) return;
        var nav = getNavigation();
        if (!patrol.isEmpty()) {
            BlockPos w = patrol.get(patrolAt % patrol.size());
            if (distanceToSqr(w.getX() + 0.5, w.getY(), w.getZ() + 0.5) < 4) { patrolAt = (patrolAt + 1) % patrol.size(); w = patrol.get(patrolAt); }
            if (nav.isDone() || (now + getId()) % 40 == 0) nav.moveTo(w.getX() + 0.5, w.getY(), w.getZ() + 0.5, 0.7);
            return;
        }
        double dp = Math.sqrt(post.distToCenterSqr(position()));
        if (dp > POST_RADIUS) {
            if (nav.isDone() || (now + getId()) % 40 == 0) nav.moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.9);
        } else if (now >= nextWander && nav.isDone()) {
            var r = getRandom();
            nextWander = now + 120 + r.nextInt(200);
            if (r.nextFloat() < 0.6f) {
                double a = r.nextDouble() * Math.PI * 2, d = 2 + r.nextDouble() * (POST_RADIUS - 3);
                nav.moveTo(post.getX() + 0.5 + Math.cos(a) * d, post.getY(), post.getZ() + 0.5 + Math.sin(a) * d, 0.6);
            }
        }
    }

    // ------------------------------------------------------------------ the archer (war spec 08)
    public static final double ARCHER_RANGE = 90, ARROW_SPEED = 3.2;
    public static final float ARROW_DAMAGE = 7f;
    public static final int ARROW_EVERY = 20;
    private LivingEntity shootAt;
    private long nextArrow;
    /** Self-test: arrows loosed (this archer and all of them), and what the last one was aimed at. */
    public int arrows;
    public static int totalArrows;
    public static Entity lastArrowTarget;

    /**
     * Any military unit within 90 blocks it can see, the nearest first: soldiers, the player, machines, helicopters,
     * paratroopers under their canopies (a unit riding a machine: the machine). One vanilla arrow every 20 ticks, aimed
     * ahead of the target and up for the drop, set so the hit does 7. In peace: monsters near its post, and whoever hit it.
     */
    private void archerThink(ServerLevel level, long now) {
        if (shootAt != null && (!shootAt.isAlive() || shootAt.isRemoved() || distanceToSqr(shootAt) > ARCHER_RANGE * ARCHER_RANGE || !fair(shootAt))) shootAt = null;
        if ((now + getId()) % 10 == 0) shootAt = archerSearch(level, now);
        var nav = getNavigation();
        if (shootAt == null) {
            setAggressive(false);
            if (War.active() && War.cityGate() == null && distanceToSqr(post.getX() + 0.5, post.getY(), post.getZ() + 0.5) > 64 && (now + getId()) % 40 == 0)
                nav.moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 1.0);
            else if (!War.active() && (now + getId()) % 40 == 0 && Math.sqrt(post.distToCenterSqr(position())) > POST_RADIUS)
                nav.moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.8);
            return;
        }
        setAggressive(true);
        nav.stop();
        getLookControl().setLookAt(shootAt, 30f, 30f);
        Vec3 d = shootAt.position().subtract(position());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        setYRot(yaw); setYBodyRot(yaw); setYHeadRot(yaw);
        // phase 11D: no arrows while machine-gun rounds land round it (suppressed); near a knight 10% faster
        if (now >= nextArrow && now >= suppressedUntil) { loose(level, shootAt); nextArrow = now + (moraleNear ? ARROW_EVERY_KNIGHT : ARROW_EVERY); if (moraleNear) moraleArrows++; }
        else if (now >= nextArrow && now < suppressedUntil) suppressedArrows++;
    }

    private LivingEntity archerSearch(ServerLevel level, long now) {
        java.util.List<LivingEntity> found = new ArrayList<>();
        boolean war = War.fighting();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(ARCHER_RANGE, ARCHER_RANGE * 0.8, ARCHER_RANGE), x -> x.isAlive() && !x.isSpectator())) {
            LivingEntity t = e;
            if (war && Side.of(e) == Side.Team.MILITARY && fair(e)) {
                if (e.getVehicle() != null && !(e.getVehicle() instanceof Parachute)) {
                    if (e.getRootVehicle() instanceof LivingEntity v && Side.of(v) == Side.Team.MILITARY) t = v; else continue;
                }
            } else if (!(e instanceof net.minecraft.world.entity.monster.Enemy && Side.of(e) == Side.Team.NONE && e.distanceToSqr(post.getX(), post.getY(), post.getZ()) < MONSTERS * MONSTERS * 4)
                    && !(hitBy(e, now) && fair(e) && !waitsFor(e))) continue;
            if (distanceToSqr(t) <= ARCHER_RANGE * ARCHER_RANGE && !found.contains(t)) found.add(t);
        }
        // men first: an arrow does next to nothing to armour, so a tank or a Humvee counts as 40 blocks farther off
        found.sort(java.util.Comparator.comparingDouble(e -> {
            double d = Math.sqrt(distanceToSqr(e));
            return e instanceof Machine && !(e instanceof Helicopter) ? d + 40 : d;
        }));
        int rays = 0;
        for (LivingEntity e : found) {
            if (rays++ >= 3) break;
            if (archerSees(e)) return e;
        }
        return null;
    }

    private boolean archerSees(Entity e) {
        Vec3 from = getEyePosition();
        Vec3 to = e.getBoundingBox().getCenter();
        if (ethan.warmachines.Smoke.blocks(level(), from, to)) return false;   // war spec 09: no seeing through smoke
        return level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** One arrow at the target: lead for its motion, the angle found by flying the arrow (drag 0.99, gravity 0.05). */
    /** Self-test: shots not taken because the target was out of the bow's reach. */
    public static int outOfReach;
    private void loose(ServerLevel level, LivingEntity t) {
        ItemStack bow = getMainHandItem().isEmpty() ? new ItemStack(Items.BOW) : getMainHandItem();
        net.minecraft.world.entity.projectile.arrow.Arrow a = new net.minecraft.world.entity.projectile.arrow.Arrow(level, this, new ItemStack(Items.ARROW), bow);
        a.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
        Vec3 from = a.position();
        Vec3 c = t.getBoundingBox().getCenter();
        Vec3 vel = t.getDeltaMovement();
        if (t instanceof Helicopter || t instanceof FighterJet || t.getVehicle() instanceof Parachute) vel = t.getVehicle() instanceof Parachute pc ? pc.getDeltaMovement() : vel;
        double[] sol = null;
        Vec3 aim = c;
        for (int i = 0; i < 3; i++) {
            sol = arrowSolve(from, aim);
            aim = c.add(vel.multiply(1, 0.5, 1).scale(sol[1]));
        }
        sol = arrowSolve(from, aim);
        double h = Math.hypot(aim.x - from.x, aim.z - from.z);
        double ang = sol[0];
        Vec3 dir = new Vec3((aim.x - from.x) / Math.max(1e-6, h) * Math.cos(ang), Math.sin(ang), (aim.z - from.z) / Math.max(1e-6, h) * Math.cos(ang));
        // phase 11F: a target out of the bow's reach has no flight time (NaN), so the lead and the aim were NaN: the
        // 192 "Invalid entity rotation: NaN" lines of 15 Oct were these arrows (they flew nowhere); no arrow is loosed then
        if (!Double.isFinite(dir.x) || !Double.isFinite(dir.y) || !Double.isFinite(dir.z) || !Double.isFinite(sol[2])) { outOfReach++; return; }
        a.shoot(dir.x, dir.y, dir.z, (float) ARROW_SPEED, 1.0f);
        // the hit does ceil(speed x base damage): set the base so the arrow arriving at its impact speed does 7
        a.setBaseDamage((ARROW_DAMAGE - 0.01) / Math.max(0.5, sol[2]));
        level.addFreshEntity(a);
        arrows++; totalArrows++;
        lastArrowTarget = t;
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.SKELETON_SHOOT, SoundSource.HOSTILE, 1.0f, 0.9f + getRandom().nextFloat() * 0.2f);
    }

    /** {angle (radians up), ticks to reach the target's distance, speed there} for an arrow from p0 that passes p1. */
    static double[] arrowSolve(Vec3 p0, Vec3 p1) {
        double h = Math.hypot(p1.x - p0.x, p1.z - p0.z), dy = p1.y - p0.y;
        double lo = Math.toRadians(-40), hi = Math.toRadians(45);
        double[] best = arrowFly(hi, h);
        for (int i = 0; i < 24; i++) {
            double m = (lo + hi) / 2;
            double[] r = arrowFly(m, h);
            if (Double.isNaN(r[0]) || r[0] < dy) lo = m; else hi = m;
            best = r;
        }
        double ang = (lo + hi) / 2;
        double[] r = arrowFly(ang, h);
        return new double[]{ang, Double.isNaN(r[1]) ? best[1] : r[1], Double.isNaN(r[2]) ? ARROW_SPEED : r[2]};
    }

    /** {height when it has gone h sideways (NaN if never), ticks, speed}: move, then drag 0.99, then gravity 0.05. */
    static double[] arrowFly(double ang, double h) {
        double vx = ARROW_SPEED * Math.cos(ang), vy = ARROW_SPEED * Math.sin(ang), x = 0, y = 0;
        for (int n = 1; n < 200; n++) {
            double nx = x + vx, ny = y + vy;
            if (nx >= h) {
                double f = (h - x) / Math.max(1e-6, vx);
                return new double[]{y + vy * f, n - 1 + f, Math.sqrt(vx * vx + vy * vy)};
            }
            x = nx; y = ny;
            vx *= 0.99; vy *= 0.99; vy -= 0.05;
        }
        return new double[]{Double.NaN, Double.NaN, Double.NaN};
    }

    /** The war waits for him: one of the army's units (not him) is no one to fight back at now. */
    private static boolean waitsFor(LivingEntity e) {
        return War.active() && !War.fighting() && Side.of(e) == Side.Team.MILITARY && !(e instanceof net.minecraft.world.entity.player.Player);
    }

    private boolean hitBy(LivingEntity e, long now) {
        return getLastHurtByMob() == e && tickCount - getLastHurtByMobTimestamp() < 200;
    }

    // ------------------------------------------------------------------ war phase 11D: tactics (Tactics has the plan)
    public static final int ARROW_EVERY_KNIGHT = 18;
    /** Until when machine-gun rounds keep it down (no arrows; a swordsman not in a fight takes cover), out on a sortie, in the breach. */
    public long suppressedUntil = -1, sortieUntil = -1, plugUntil = -1;
    private Vec3 sortieAt, plugSpot, tacSpot, coverFrom;
    private long tacUntil = -1, tacFrom, tacEnd = -1000;
    private int tacKind = -1;
    private Entity tacThing;
    private BlockPos high;
    private boolean moraleNear;
    /** Self-test: arrows held back by suppression, arrows loosed faster near a knight, defenders healed by a cleric after falling back. */
    public static int suppressedArrows, moraleArrows, retreatsHealed, suppressCovers;
    public int tacticKind() { return tacKind; }
    public BlockPos highSpot() { return high; }
    public Vec3 plugSpot() { return plugSpot; }

    /** The archers' high ground: up to this wall-walk spot (when nothing to shoot), then it is its post. */
    public void setHigh(BlockPos p) { high = p; }

    /** Out on a sortie until `until`: for the army near `at`. */
    public void sortie(Vec3 at, long until) {
        sortieAt = at; sortieUntil = until; tacKind = -1; sortieOut = false;
        setTarget(null);   // (the path: in its own tick, staggered: 12 long paths at once cost 20 ms)
    }
    private boolean sortieOut;
    private Vec3 sortieBack;
    private long tacPathAt = -100;

    /** Stand in the breach at `spot` until `until`, fighting whoever comes within 10 of it. */
    public void plug(Vec3 spot, long until) {
        plugSpot = spot; plugUntil = until; tacKind = -1;
        setTarget(null);   // (the path: in its own tick, staggered)
    }

    /** Machine-gun rounds land round it (Tactics.suppress): no arrows for 2 s; a swordsman not at grips with anyone ducks into cover. */
    public void suppress(Entity gunner, long now) {
        boolean fresh = suppressedUntil < now;
        suppressedUntil = now + 40;
        if (!fresh || tacKind >= 0 || sortieUntil >= 0 || plugUntil >= 0 || keepGuard() || !(level() instanceof ServerLevel l)) return;
        LivingEntity t = getTarget();
        if (t != null && distanceToSqr(t) < 36) return;
        Vec3 c = ethan.warmachines.Tactics.coverSpot(l, this, gunner.getEyePosition(), 4.5, 0, null);
        if (c == null) return;
        coverFrom = position();
        start(ethan.warmachines.Tactics.SUPPRESS, c, now + 40, now, null);
        suppressCovers++;
        if (!archer()) setTarget(null);
    }

    /** A shell, boulder or bomb lands near `at` in about 2 s (Tactics.incoming): run out of the blast. */
    public void incoming(Vec3 at, double radius, long now) {
        if (tacKind == ethan.warmachines.Tactics.SHELL || !(level() instanceof ServerLevel l)) return;
        Vec3 away = new Vec3(getX() - at.x, 0, getZ() - at.z);
        double d = away.horizontalDistance();
        away = d < 0.3 ? Vec3.directionFromRotation(0, getYRot()) : away.scale(1 / d);
        double need = Math.max(3, radius + 2.5 - d);
        for (int a : new int[]{0, 40, -40, 80, -80}) {
            Vec3 to = position().add(ethan.warmachines.Tactics.turn(away, a).scale(need));
            BlockPos b = ethan.warmachines.Tactics.stand(l, to.x, to.z, getBlockY());
            if (b == null) continue;
            if (coverFrom == null && archer()) coverFrom = position();
            start(ethan.warmachines.Tactics.SHELL, Vec3.atBottomCenterOf(b), now + 50, now, null);
            return;
        }
    }

    private void start(int k, Vec3 spot, long until, long now, Entity thing) {
        tacKind = k; tacSpot = spot; tacUntil = until; tacFrom = now; tacThing = thing;
        getNavigation().stop();   // the path in its own next tick (a shell warning starts many at once)
    }

    private void end(long now) {
        int k = tacKind;
        tacKind = -1; tacSpot = null; tacThing = null; tacEnd = now;
        getNavigation().stop();
        // an archer goes back to where it stood (it shot from there: the lean out of cover)
        if (archer() && coverFrom != null && (k == ethan.warmachines.Tactics.COVER || k == ethan.warmachines.Tactics.SUPPRESS || k == ethan.warmachines.Tactics.SHELL))
            ethan.warmachines.Tactics.path(this, coverFrom.x, coverFrom.y, coverFrom.z, 1.0, now);
        coverFrom = null;
    }

    private String rankName() { return rank().name().toLowerCase(java.util.Locale.ROOT); }

    /** The tactics (every tick in a war); true when one of them moves it this tick (the rest of think is skipped). */
    private boolean tactics(ServerLevel level, long now) {
        if (!War.fighting() && !ethan.warmachines.Tactics.testOn) {
            if (tacKind >= 0 || sortieUntil >= 0 || plugUntil >= 0 || high != null) { tacKind = -1; sortieUntil = -1; plugUntil = -1; high = null; sortieBack = null; sortieOut = false; coverFrom = null; }
            return false;
        }
        long t0 = System.nanoTime();
        ethan.warmachines.Tactics.ctx = "a city fighter's tactics";
        try {
            var nav = getNavigation();
            if (tacKind >= 0) {
                boolean healed = tacKind == ethan.warmachines.Tactics.RETREAT && getHealth() >= getMaxHealth() * 0.8f;
                if (now >= tacUntil || healed) {
                    if (healed) {
                        retreatsHealed++;
                        if (retreatsHealed <= ethan.warmachines.Tactics.LOG_MAX)
                            ethan.warmachines.Tactics.out("[war] tactic: retreat " + rankName() + " " + ethan.warmachines.Tactics.at(this) + " back to the fight, healed by a cleric to "
                                    + Math.round(getHealth()) + "/" + Math.round(getMaxHealth()) + " in " + (now - tacFrom) / 20 + " s");
                    }
                    end(now);
                    return false;
                }
                if (tacKind == ethan.warmachines.Tactics.RETREAT && (now + getId()) % 20 == 0) {
                    if (tacThing == null || !tacThing.isAlive()) { end(now); return false; }
                    tacSpot = tacThing.position();
                }
                if (tacSpot != null && distanceToSqr(tacSpot.x, getY(), tacSpot.z) > (tacKind == ethan.warmachines.Tactics.RETREAT ? 9 : 0.5)) {
                    if (nav.isDone() && now - tacPathAt >= 5 || (now + getId()) % 10 == 0) { tacPathAt = now; ethan.warmachines.Tactics.path(this, tacSpot.x, tacSpot.y, tacSpot.z, tacKind == ethan.warmachines.Tactics.SHELL ? 1.4 : 1.2, now); }
                } else nav.stop();
                if (getTarget() != null && tacKind != ethan.warmachines.Tactics.SHELL && distanceToSqr(getTarget()) < 9) return false;   // at grips: it fights
                return true;
            }
            if (plugUntil >= 0) {
                if (now > plugUntil) { plugUntil = -1; plugSpot = null; return false; }
                if ((now + getId()) % 10 == 0) {
                    LivingEntity m = Golems.nearestMilitary(level, this, 14);
                    if (m != null && m.distanceToSqr(plugSpot) > 100) m = null;
                    if (m != null) { if (getTarget() != m) setTarget(m); }
                    else {
                        if (getTarget() != null) setTarget(null);
                        if (distanceToSqr(plugSpot) > 2) ethan.warmachines.Tactics.path(this, plugSpot.x, plugSpot.y, plugSpot.z, 1.2, now);
                    }
                }
                return true;
            }
            if (sortieUntil >= 0) {
                if (now > sortieUntil) {
                    // the way back in: to its muster spot inside the gate (only someone at arm's length stops it), 30 s at most
                    if (sortieBack == null) {
                        setTarget(null);
                        BlockPos c = War.cityCentre(), g = War.cityGate();
                        sortieBack = c != null && g != null ? Vec3.atBottomCenterOf(muster(c, g, getId())) : position();
                    }
                    if (ethan.warmachines.Tactics.cityLocal(position())[1] < 98 || distanceToSqr(sortieBack) < 16 || now > sortieUntil + 600) {
                        sortieUntil = -1; sortieBack = null; sortieOut = false;
                        return false;
                    }
                    if ((now + getId()) % 10 == 0) {
                        LivingEntity m = Golems.nearestMilitary(level, this, 3);
                        if (m != null) { if (getTarget() != m) setTarget(m); }
                        else { if (getTarget() != null) setTarget(null); ethan.warmachines.Tactics.path(this, sortieBack.x, sortieBack.y, sortieBack.z, 1.2, now); }
                    }
                    return true;
                }
                if ((now + getId()) % 10 == 0) {
                    // out through the gate first (only someone at arm's length stops it), then at the army near the gate
                    if (!sortieOut && ethan.warmachines.Tactics.cityLocal(position())[1] > 108) { sortieOut = true; sortieUntil = now + ethan.warmachines.Tactics.SORTIE_TICKS; }
                    LivingEntity m = Golems.nearestMilitary(level, this, sortieOut ? 24 : 3);
                    if (m != null) { if (getTarget() != m) setTarget(m); }
                    else {
                        if (getTarget() != null) setTarget(null);
                        Vec3 to = sortieOut ? sortieAt : ethan.warmachines.Tactics.gateOut();
                        if (distanceToSqr(to) > 9) ethan.warmachines.Tactics.path(this, to.x, to.y, to.z, 1.25, now);
                    }
                }
                return true;
            }
            if (keepGuard()) return false;
            // the cleric: a swordsman or knight under 30% falls back to the nearest cleric within 60, back at 80%
            if (!archer() && (now + getId()) % 20 == 11 && getHealth() < getMaxHealth() * 0.3f && now - tacEnd > 400) {
                VillageCleric c = ethan.warmachines.Tactics.clericFor(level, this, 60);
                if (c != null) {
                    start(ethan.warmachines.Tactics.RETREAT, c.position(), now + 600, now, c);
                    setTarget(null);
                    ethan.warmachines.Tactics.log(ethan.warmachines.Tactics.RETREAT, rankName() + " " + ethan.warmachines.Tactics.at(this),
                            "falls back to a cleric " + ethan.warmachines.Tactics.at(c) + " at " + Math.round(getHealth()) + "/" + Math.round(getMaxHealth()) + " health", position(), now);
                    return true;
                }
            }
            if (!archer()) return false;
            // an archer hit in the last 1.5 s: into cover within 5, then back out to where it stood
            LivingEntity h = getLastHurtByMob();
            if (h != null && Side.of(h) == Side.Team.MILITARY && tickCount - getLastHurtByMobTimestamp() < 30 && now - tacEnd > 100 && (now + getId()) % 10 == 0) {
                Vec3 c = ethan.warmachines.Tactics.coverSpot(level, this, h.getEyePosition(), 5, 0, null);
                if (c != null) {
                    coverFrom = position();
                    start(ethan.warmachines.Tactics.COVER, c, now + 60, now, null);
                    ethan.warmachines.Tactics.log(ethan.warmachines.Tactics.COVER, "archer " + ethan.warmachines.Tactics.at(this),
                            "ducks behind the wall " + ethan.warmachines.Tactics.at(c) + ", shot at by a " + h.getType().toShortString() + " " + ethan.warmachines.Tactics.at(h), c, now);
                    return true;
                }
            }
            // a knight within 12: 10% faster
            if ((now + getId()) % 40 == 3) {
                boolean k = ethan.warmachines.Tactics.knightNear(level, this);
                if (k && !moraleNear && ethan.warmachines.Tactics.first(ethan.warmachines.Tactics.MORALE, this))
                    ethan.warmachines.Tactics.log(ethan.warmachines.Tactics.MORALE, "archer " + ethan.warmachines.Tactics.at(this), "shoots 10% faster: a knight within 12", position(), now);
                moraleNear = k;
            }
            // the high ground: up onto the wall-walk while there is nothing to shoot
            if (high != null) {
                double d = distanceToSqr(high.getX() + 0.5, high.getY(), high.getZ() + 0.5);
                if (d < 2.5) { post = high; high = null; }
                else if (shootAt == null) {
                    if (nav.isDone() || (now + getId()) % 20 == 0) nav.moveTo(high.getX() + 0.5, high.getY(), high.getZ() + 0.5, 1.0);
                    return true;
                }
            }
            return false;
        } finally {
            ethan.warmachines.Tactics.cost(ethan.warmachines.Tactics.C_DEFEND, t0, now);
        }
    }
}
