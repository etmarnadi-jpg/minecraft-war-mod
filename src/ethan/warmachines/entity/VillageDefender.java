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
    public enum Rank { SWORDSMAN, KNIGHT }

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
    public int face() { return entityData.get(DATA_FACE); }
    public BlockPos post() { return post; }
    public void setPost(BlockPos p) { post = p; }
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
        LivingEntity cur = getTarget();
        boolean war = War.active();
        // drop a target that is gone, unfair, or (in peace) on the other side and not one who just hit me
        if (cur != null && (!cur.isAlive() || !fair(cur) || (!war && Side.of(cur) == Side.Team.MILITARY && !hitBy(cur, now)))) {
            setTarget(null);
            cur = null;
        }
        if ((now + getId()) % 10 != 0) return;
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
                BlockPos to = knight() || War.cityGate() == null ? post : War.cityGate();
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
            if (h != null && hitBy(h, now) && h.isAlive() && fair(h)) { setTarget(h); cur = h; }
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

    private boolean hitBy(LivingEntity e, long now) {
        return getLastHurtByMob() == e && tickCount - getLastHurtByMobTimestamp() < 200;
    }
}
