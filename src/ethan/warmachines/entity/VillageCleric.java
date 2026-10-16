package ethan.warmachines.entity;

import ethan.warmachines.PerfStats;
import ethan.warmachines.Side;
import ethan.warmachines.War;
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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * War spec 08: the city's cleric ({@code warmachines:village_cleric}): HP 40, unarmed, a purple and white robe and a
 * staff. Every {@link #HEAL_EVERY} ticks it heals the most hurt city unit within {@link #HEAL_RANGE} blocks (defenders,
 * golems, other clerics, cannons, catapults, ballistae, trebuchets) by {@link #HEAL} with hearts, and in war gives each
 * unit it heals one golden shield (4 absorption) per war. In war it follows about 4 blocks behind the nearest knight and
 * runs from any military unit within {@link #FLEE} blocks.
 */
public class VillageCleric extends PathfinderMob implements Side.Sided {
    private static final EntityDataAccessor<Byte> DATA_FACE = SynchedEntityData.defineId(VillageCleric.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_CASTS = SynchedEntityData.defineId(VillageCleric.class, EntityDataSerializers.INT);
    public static final int HEAL_EVERY = 30;
    public static final float HEAL = 8f, SHIELD = 4f;
    public static final double HEAL_RANGE = 20, FLEE = 8, BEHIND = 4, FOLLOW = 48;

    private BlockPos post;
    private final Set<UUID> shielded = new HashSet<>();
    private boolean wasWar;
    /** Self-test: health given, heals cast, shields given (this cleric and all of them). */
    public float healed;
    public int casts, shields;
    public static float totalHealed;
    public static int totalShields, flees;

    public VillageCleric(EntityType<? extends VillageCleric> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_FACE, (byte) 0);
        b.define(DATA_CASTS, 0);
    }

    public int face() { return entityData.get(DATA_FACE); }
    /** Heals cast so far (synced: the client raises the staff when it changes). */
    public int castsSynced() { return entityData.get(DATA_CASTS); }
    public void setPost(BlockPos p) { post = p; }

    public static VillageCleric spawn(ServerLevel level, Vec3 pos, BlockPos post, float yaw) {
        VillageCleric c = ethan.warmachines.ModEntities.VILLAGE_CLERIC.create(level, EntitySpawnReason.COMMAND);
        if (c == null) return null;
        c.snapTo(pos.x, pos.y, pos.z, yaw, 0f);
        c.setYHeadRot(yaw); c.setYBodyRot(yaw);
        c.entityData.set(DATA_FACE, (byte) Math.floorMod(Mth.getSeed((int) pos.x, (int) pos.y, (int) pos.z), 4));
        c.post = post != null ? post : BlockPos.containing(pos);
        level.addFreshEntity(c);
        return c;
    }

    @Override public Side.Team team() { return Side.Team.CITY; }

    @Override protected void registerGoals() { goalSelector.addGoal(0, new FloatGoal(this)); }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override protected boolean shouldDropLoot(ServerLevel l) { return false; }
    @Override protected void dropEquipment(ServerLevel l) {}
    @Override protected int getBaseExperienceReward(ServerLevel l) { return 3; }
    @Override public boolean canPickUpLoot() { return false; }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.VILLAGER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.VILLAGER_DEATH; }
    @Override protected SoundEvent getAmbientSound() { return null; }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (Side.of(source.getEntity()) == Side.Team.CITY) return false;
        if (source.getEntity() != source.getDirectEntity() && Side.of(source.getDirectEntity()) == Side.Team.CITY) return false;
        return super.hurtServer(level, source, amount);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt("ClericFace", face());
        if (post != null) out.putIntArray("ClericPost", new int[]{post.getX(), post.getY(), post.getZ()});
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(DATA_FACE, (byte) Mth.clamp(in.getIntOr("ClericFace", 0), 0, 3));
        in.getIntArray("ClericPost").filter(a -> a.length == 3).ifPresent(a -> post = new BlockPos(a[0], a[1], a[2]));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        long t0 = System.nanoTime();
        think(level);
        PerfStats.SERVER.add("cleric", t0);
    }

    /** True for the units a cleric heals: anything of the city's that lives, villagers aside. */
    static boolean patient(Entity e) {
        return e instanceof LivingEntity le && le.isAlive() && Side.of(e) == Side.Team.CITY
                && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager);
    }

    private void think(ServerLevel level) {
        long now = level.getGameTime();
        if (post == null) post = blockPosition();
        boolean war = War.active();
        if (war != wasWar) { shielded.clear(); wasWar = war; }
        if ((now + getId()) % HEAL_EVERY == 0) healSomeone(level, war);
        if ((now + getId()) % 10 == 0) move(level, now, war);
    }

    private void healSomeone(ServerLevel level, boolean war) {
        LivingEntity best = null;
        float worst = 1f;
        for (Entity e : level.getEntities(this, getBoundingBox().inflate(HEAL_RANGE), VillageCleric::patient)) {
            LivingEntity le = (LivingEntity) e;
            if (distanceToSqr(le) > HEAL_RANGE * HEAL_RANGE || le.getHealth() >= le.getMaxHealth()) continue;
            float f = le.getHealth() / le.getMaxHealth();
            if (f < worst) { worst = f; best = le; }
        }
        if (best == null && getHealth() < getMaxHealth()) best = this;
        if (best == null) return;
        float before = best.getHealth();
        best.heal(HEAL);
        float got = best.getHealth() - before;
        healed += got; totalHealed += got; casts++;
        entityData.set(DATA_CASTS, castsSynced() + 1);
        Vec3 at = best.position().add(0, best.getBbHeight() * 0.8, 0);
        level.sendParticles(ParticleTypes.HEART, at.x, at.y, at.z, 4, best.getBbWidth() * 0.4, 0.3, best.getBbWidth() * 0.4, 0.05);
        Vec3 staff = position().add(0, 2.2, 0);
        level.sendParticles(ParticleTypes.END_ROD, staff.x, staff.y, staff.z, 6, 0.15, 0.15, 0.15, 0.02);
        // a trail of light from the staff to the patient
        Vec3 d = at.subtract(staff);
        int n = (int) Math.min(16, d.length() * 1.5);
        for (int i = 1; i < n; i++) {
            Vec3 p = staff.add(d.scale(i / (double) n));
            level.sendParticles(ParticleTypes.ENCHANT, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0);
        }
        level.playSound(null, best.getX(), best.getY(), best.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.2f, 1.2f);
        if (war && best != this && !shielded.contains(best.getUUID()) && shield(best)) {
            shielded.add(best.getUUID());   // phase 11E: marked only once the shield really took
            shields++; totalShields++;
            level.sendParticles(ParticleTypes.WAX_ON, at.x, at.y, at.z, 12, best.getBbWidth() * 0.5, 0.5, best.getBbWidth() * 0.5, 0.1);
            level.playSound(null, best.getX(), best.getY(), best.getZ(), SoundEvents.ARMOR_EQUIP_GOLD.value(), SoundSource.HOSTILE, 1.0f, 1.0f);
        }
    }

    /** Phase 11E: the shield's room in the patient's absorption (its maximum is 0 unless something raised it). */
    private static final net.minecraft.resources.Identifier SHIELD_ID = net.minecraft.resources.Identifier.fromNamespaceAndPath("warmachines", "cleric_shield");

    /**
     * Phase 11E: gives the patient SHIELD points of absorption. Minecraft clamps absorption to the MAX_ABSORPTION attribute
     * (0 for most mobs), so the old plain set gave nothing: the maximum is raised by SHIELD first (a transient modifier).
     * True if the patient now has the shield.
     */
    private static boolean shield(LivingEntity e) {
        var a = e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_ABSORPTION);
        if (a == null) return false;
        if (!a.hasModifier(SHIELD_ID)) a.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(SHIELD_ID, SHIELD,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        e.setAbsorptionAmount(Math.max(e.getAbsorptionAmount(), SHIELD));
        return e.getAbsorptionAmount() >= SHIELD - 0.01f;
    }

    private void move(ServerLevel level, long now, boolean war) {
        var nav = getNavigation();
        // run from the army
        LivingEntity threat = null;
        double td = FLEE * FLEE;
        for (Entity e : level.getEntities(this, getBoundingBox().inflate(FLEE), x -> x instanceof LivingEntity && x.isAlive() && Side.of(x) == Side.Team.MILITARY
                && !(x instanceof net.minecraft.world.entity.player.Player p && (p.isCreative() || p.isSpectator())))) {
            double d = distanceToSqr(e);
            if (d < td) { td = d; threat = (LivingEntity) e; }
        }
        if (threat != null) {
            Vec3 away = position().subtract(threat.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 1e-3) away = new Vec3(1, 0, 0);
            Vec3 to = position().add(away.normalize().scale(10));
            nav.moveTo(to.x, to.y, to.z, 1.4);
            flees++;
            return;
        }
        if (war) {
            VillageDefender knight = null;
            double kd = FOLLOW * FOLLOW;
            for (VillageDefender d : level.getEntitiesOfClass(VillageDefender.class, getBoundingBox().inflate(FOLLOW), x -> x.isAlive() && x.knight())) {
                double dd = distanceToSqr(d);
                if (dd < kd) { kd = dd; knight = d; }
            }
            if (knight != null) {
                double y = Math.toRadians(knight.yBodyRot);
                Vec3 behind = knight.position().add(Math.sin(y) * BEHIND, 0, -Math.cos(y) * BEHIND);
                if (distanceToSqr(behind) > 4) nav.moveTo(behind.x, behind.y, behind.z, 1.1);
                return;
            }
        }
        if (Math.sqrt(post.distToCenterSqr(position())) > 10 && (nav.isDone() || (now + getId()) % 40 == 0))
            nav.moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.8);
    }
}
