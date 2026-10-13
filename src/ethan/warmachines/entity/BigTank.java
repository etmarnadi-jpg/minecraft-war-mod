package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Shooting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/**
 * The big tank ("daddy tank", war phase 4, SPEC-04): the biggest machine. A 6 x 6 hitbox 4.6 high (the model is 12
 * long, so it overhangs the box 3 blocks front and back), a cabin with five seats (seat 0 = the player who drives and
 * fires; seats 1..4 for any living thing, the soldiers of phase 5), bullet-proof (bullets, arrows and thrown things do
 * nothing to it or to anyone inside; a spark shows where a bullet hits), explosions x0.25, iron golems x0.3.
 * Cannon: a soft blast of 16 plus 3 blasts of 7, direct hit 100, every 36 ticks, fired from the end of its 9-block
 * barrel. F: 4 rockets from the two pods (direct 25, blast 5), every 60 ticks. Climbs walls of 9 at 0.25 a tick.
 *
 * Health: the game caps any creature at 1024 health, so the big tank has 1000 and every hit counts a third: it takes
 * exactly as much as a 3000 HP machine would ({@link #hp()} gives the 3000-scale number).
 *
 * Mesh space (shared with client/BigTankMesh): blocks, +x right, +y up, -z front, 0 = the ground under the middle.
 */
public class BigTank extends Tank {
    public static final float HEALTH = 1000f, HP_SCALE = 3f, MAX_HP = HEALTH * HP_SCALE;
    /** Where each rider's hips sit (mesh space). Seat 0 = driver and gunner (front middle); 1, 3 left; 2, 4 right. */
    public static final float[][] SEATS = {
            {0f, 3.1f, -2.25f}, {-1.25f, 3.1f, -0.85f}, {1.25f, 3.1f, -0.85f}, {-1.25f, 3.1f, 0.95f}, {1.25f, 3.1f, 0.95f}};
    /** The turret turns about (0, *, TURRET_Z); the barrel pitches about the trunnion; the barrel ends 9.05 beyond the trunnions. */
    public static final float TURRET_Z = 0f, TRUNNION_Y = 4.88f, TRUNNION_Z = -1.95f, BARREL_END_Z = -11.0f;
    /** The rocket pods: centre of each pod (mesh space, right pod; the left one is mirrored). */
    public static final float POD_X = 1.98f, POD_Y = 5.05f, POD_Z = -0.4f;
    /** The nose-up tilt turns the model about this line (the back bottom edge of the model). */
    public static final float PIVOT_Z = 6.0f;
    public static final float MIN_ELEV = -8f, MAX_ELEV = 22f;

    /** Shots fired (synced: every client recoils the barrel when it goes up). */
    private static final EntityDataAccessor<Integer> DATA_SHOTS = SynchedEntityData.defineId(BigTank.class, EntityDataSerializers.INT);

    /** Self-test counters: bullets/arrows the armour stopped, sparks shown and where the last one was. */
    public static int bulletsStopped, sparks;
    public static Vec3 lastSpark;
    /** Set by the client: true when this tank must not be picked by the local player's crosshair (he sits inside it). */
    public static Predicate<BigTank> hideFromLocalPick;

    // ---- client only: the drawing state (treads, turret, barrel recoil) ----
    /** How far each track has run, blocks (left = -x side). */
    public float treadL, treadR, treadLO, treadRO;
    /** Turret angle relative to the hull (degrees, + = to the right) and barrel elevation (degrees, + = up). */
    public float turretRel, turretRelO, gunElev, gunElevO;
    /** Barrel recoil, blocks (0 = in battery). */
    public float recoil, recoilO;
    private int shotsSeen = -1;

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
                .add(Attributes.CAMERA_DISTANCE, 15.0)   // third person: the camera sits behind the whole 12-block tank
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SHOTS, 0);
    }

    // ---- the numbers (SPEC-00 table, SPEC-04) ----
    @Override protected float topSpeed() { return 0.30f; }
    @Override protected float turnPerTick() { return 2.2f; }
    @Override protected int seats() { return 5; }
    @Override protected Item dropItem() { return ModItems.BIG_TANK; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.1 ? 40f : 0f; }
    @Override protected float deathBlast() { return 8f; }
    @Override public int maxClimb() { return 9; }
    @Override protected double climbLift() { return 0.25; }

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

    // ---- the cannon fires from the end of the 9-block barrel ----
    @Override
    protected Vec3 muzzleAt(Vec3 base, Vec3 look) {
        // the model: the barrel pivots on trunnions 1.95 ahead of the turret centre and ends 9.05 beyond them
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1e-6 ? Vec3.ZERO : flat.normalize();
        Vec3 tip = base.add(flat.scale(-TRUNNION_Z)).add(look.scale(TRUNNION_Z - BARREL_END_Z));
        // the barrel pokes into a wall: the shell leaves where it meets the wall
        var hit = level().clip(new ClipContext(base, tip, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS ? tip : hit.getLocation().subtract(look.scale(0.3));
    }

    /** The shell starts inside the barrel (so nothing standing under the barrel is skipped); the tank itself is never hit. */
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
    }

    /** Blocks the last crater settling removed (self-test). */
    public static int lastSettled;
    /** The settling box: 32 columns each way (the extra blasts' force runs through the fresh hole and can dig 24 blocks
     *  out from the impact underground, and the slumped walls need room beyond that), 18 down, 1 up. */
    private static final int CRATER_R = 32, CRATER_DOWN = 18, CRATER_UP = 1, CRATER_STEP = 3;
    /** The ground where the shell landed, noted just before its blasts: solid or not, per cell of the settling box. */
    private boolean[] groundBefore;
    private int beforeX, beforeY, beforeZ;

    @Override
    protected void beforeShellBlast(ServerLevel level, Vec3 impact) {
        long t0 = System.nanoTime();
        beforeX = Mth.floor(impact.x); beforeY = Mth.floor(impact.y); beforeZ = Mth.floor(impact.z);
        final int R = CRATER_R, W = 2 * R + 1, H = CRATER_DOWN + CRATER_UP + 1, yBot = beforeY - CRATER_DOWN;
        boolean[] g = new boolean[W * W * H];
        net.minecraft.core.BlockPos.MutableBlockPos mp = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) {
            for (int y = 0; y < H; y++) g[(x * W + z) * H + y] = !level.getBlockState(mp.set(beforeX + x - R, yBot + y, beforeZ + z - R)).isAir();
        }
        groundBefore = g;
        PerfStats.SERVER.add("bigtank-crater", t0);
    }

    @Override
    protected void afterShell(ServerLevel level, Vec3 impact) {
        if (groundBefore == null) return;
        long t0 = System.nanoTime();
        lastSettled = settleCrater(level, groundBefore, beforeX, beforeY, beforeZ);
        groundBefore = null;
        PerfStats.SERVER.add("bigtank-crater", t0);
    }

    /**
     * The big shell's crater settles the way loose ground does, so a tank can always drive out of it (SPEC-04: "self-exit
     * like the small tank"). The extra blasts go off inside the fresh hole, their force runs on through the air and digs
     * pockets under the rim, so the hole can be wider underground than at the top. Here the ground over the deepest
     * freshly dug cell of each column caves in, and then the walls slump until no column stands more than CRATER_STEP
     * blocks per column of distance over a dug column. Only columns the blasts dug, and the ground around them, are touched; air that
     * was there before (a cave, the open air under a floating island) never counts as dug. Returns how many blocks fell.
     */
    static int settleCrater(ServerLevel level, boolean[] before, int cx, int iy, int cz) {
        final int R = CRATER_R, W = 2 * R + 1, H = CRATER_DOWN + CRATER_UP + 1, yBot = iy - CRATER_DOWN, yTop = iy + CRATER_UP;
        net.minecraft.core.BlockPos.MutableBlockPos mp = new net.minecraft.core.BlockPos.MutableBlockPos();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        final int NONE = Integer.MIN_VALUE;
        int[] top = new int[W * W];
        java.util.Arrays.fill(top, NONE);
        boolean[] dug = new boolean[W * W];
        int fell = 0;
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) {
            int wx = cx + x - R, wz = cz + z - R, base = (x * W + z) * H;
            // ground higher than the box (a hill): left as it is
            if (!level.getBlockState(mp.set(wx, yTop + 1, wz)).isAir()) continue;
            int low = -1;
            for (int y = 0; y < H && low < 0; y++)
                if (before[base + y] && level.getBlockState(mp.set(wx, yBot + y, wz)).isAir()) low = y;
            if (low >= 0) {
                // 1. the ground over the deepest dug cell caves in
                for (int y = low + 1; y < H; y++) {
                    mp.set(wx, yBot + y, wz);
                    if (!level.getBlockState(mp).isAir()) { level.setBlock(mp, air, 3); fell++; }
                }
                top[x * W + z] = yBot + low - 1;
                dug[x * W + z] = true;
            } else {
                // not dug: its ground top (the highest solid block in the box), so the walls can slump into it
                for (int y = H - 1; y >= 0; y--) if (!level.getBlockState(mp.set(wx, yBot + y, wz)).isAir()) { top[x * W + z] = yBot + y; break; }
            }
        }
        // 2. the walls slump: no column stands more than CRATER_STEP blocks per column of distance over a dug column (a cone
        // up from every dug column; steps in the ground away from the crater are left alone)
        final int FREE = Integer.MAX_VALUE / 2;
        int[] want = new int[W * W];
        for (int k = 0; k < W * W; k++) want[k] = top[k] == NONE ? NONE : dug[k] ? top[k] : FREE;
        boolean changed = true;
        for (int pass = 0; pass < 4 * R && changed; pass++) {
            changed = false;
            for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) {
                int t = want[x * W + z];
                if (t == NONE) continue;
                int lim = t;
                if (x > 0 && want[(x - 1) * W + z] != NONE) lim = Math.min(lim, want[(x - 1) * W + z] + CRATER_STEP);
                if (x < W - 1 && want[(x + 1) * W + z] != NONE) lim = Math.min(lim, want[(x + 1) * W + z] + CRATER_STEP);
                if (z > 0 && want[x * W + z - 1] != NONE) lim = Math.min(lim, want[x * W + z - 1] + CRATER_STEP);
                if (z < W - 1 && want[x * W + z + 1] != NONE) lim = Math.min(lim, want[x * W + z + 1] + CRATER_STEP);
                if (lim < t) { want[x * W + z] = lim; changed = true; }
            }
        }
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) {
            int t = top[x * W + z], w = Math.min(t, want[x * W + z]);
            if (t == NONE) continue;
            for (int y = Math.min(t, yTop); y > w && y >= yBot; y--) {
                mp.set(cx + x - R, y, cz + z - R);
                if (!level.getBlockState(mp).isAir()) { level.setBlock(mp, air, 3); fell++; }
            }
        }
        return fell;
    }

    /** Rockets leave the 2 x 2 tubes of the left and right pods on the turret sides, alternately. */
    @Override
    protected Vec3 rocketFrom(int i, Vec3 base, Vec3 dir, Vec3 right) {
        double side = i % 2 == 0 ? -1 : 1;
        double up = (i / 2) % 2 == 0 ? -0.17 : 0.17;
        return new Vec3(getX(), getY() + POD_Y, getZ()).add(right.scale(side * POD_X)).add(0, up, 0).add(dir.scale(1.2));
    }

    // ---- bullet-proof ----
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        long t0 = System.nanoTime();
        try {
            if (Shooting.SHOOTING || source.is(DamageTypeTags.IS_PROJECTILE)) {
                // the armour and the windows stop it: no damage, no knockback; a spark where it struck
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
            return super.hurtServer(level, source, amount);
        } finally {
            PerfStats.SERVER.add("bigtank-hit", t0);
        }
    }

    /** Every hit counts a third (health 1000 = 3000 HP). */
    @Override
    protected float damageTakenScale(DamageSource source) {
        return super.damageTakenScale(source) / HP_SCALE;
    }

    /** True if this damage must not reach someone sitting inside (bullets, arrows, blasts, blows from outside). */
    public boolean shields(LivingEntity rider, DamageSource source) {
        if (rider.getVehicle() != this) return false;
        if (Shooting.SHOOTING || source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION)) return true;
        Entity by = source.getEntity();
        return by != null && by != rider && by.getVehicle() != this && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    // ---- seats ----
    /** The seat (0..4) this passenger sits in, or -1. A player is always seat 0; without one the crew sit in 1..4. */
    public int seatOf(Entity e) {
        List<Entity> ps = getPassengers();
        int i = ps.indexOf(e);
        if (i < 0) return -1;
        return ps.get(0) instanceof Player ? i : i + 1;
    }

    @Override
    protected boolean canAddPassenger(Entity e) {
        if (!(e instanceof LivingEntity)) return false;
        List<Entity> ps = getPassengers();
        if (ps.size() >= 5) return false;
        if (e instanceof Player) return true;
        int crew = 0;
        for (Entity p : ps) if (!(p instanceof Player)) crew++;
        return crew < 4;
    }

    /** Seat point in mesh space, turned with the nose-up tilt (about the back bottom edge, like the model). */
    public static Vec3 seatMesh(int seat, float tiltDeg) {
        float[] s = SEATS[Mth.clamp(seat, 0, 4)];
        double t = Math.toRadians(tiltDeg), c = Math.cos(t), sn = Math.sin(t);
        double dz = s[2] - PIVOT_Z;
        double y = s[1] * c - dz * sn, z = PIVOT_Z + dz * c + s[1] * sn;
        return new Vec3(s[0], y, z);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        Vec3 m = seatMesh(Math.max(0, seatOf(passenger)), tilt);
        // mesh (+x right, -z front) to the entity's own frame (+x left, +z front), then turned with the hull
        return new Vec3(-m.x, m.y, -m.z).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    /** Soldiers sit facing forward and turn their heads at most 80 degrees; players look where they like. */
    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        super.positionRider(passenger, move);
        if (passenger instanceof LivingEntity le && !(passenger instanceof Player)) {
            le.setYBodyRot(getYRot());
            float d = Mth.wrapDegrees(le.getYHeadRot() - getYRot());
            le.setYHeadRot(getYRot() + Mth.clamp(d, -80f, 80f));
        }
    }

    /** A sealed cabin: nobody is thrown out under water. */
    @Override
    public boolean dismountsUnderwater() { return false; }

    @Override
    public boolean isPickable() {
        if (!super.isPickable()) return false;
        return !(level().isClientSide() && hideFromLocalPick != null && hideFromLocalPick.test(this));
    }

    /**
     * Phase 5 hook (SPEC-04 "Soldiers aboard"): a crew member in seats 1..4 may fire at a target through the window on
     * its side. Returns the point to fire from (just outside that window, so the tank's own hull never blocks the shot;
     * Shooting.shoot already ignores the shooter's own vehicle), or null when the target is on the other side, behind
     * the hull, or the shooter is not crew. Phase 5's Soldier AI calls this, then Shooting.shoot from the point.
     */
    public Vec3 crewFire(LivingEntity crew, Vec3 target) {
        int seat = seatOf(crew);
        if (seat < 1) return null;
        float[] s = SEATS[seat];
        double side = Math.signum(s[0]);   // -1 left, +1 right (mesh)
        // the window point in mesh space: on the cabin wall beside the seat, at window height
        Vec3 meshPt = new Vec3(side * 2.45, 3.9, s[2]);
        Vec3 world = meshToWorld(meshPt);
        Vec3 out = meshToWorld(new Vec3(side * 3.45, 3.9, s[2])).subtract(world).normalize();
        Vec3 to = target.subtract(world);
        if (to.lengthSqr() < 1e-6 || to.normalize().dot(out) < 0.15) return null;   // must be out of that side
        return world.add(out.scale(0.4));
    }

    /** A point in mesh space to the world (hull yaw only; the tilt is ignored). */
    public Vec3 meshToWorld(Vec3 m) {
        return position().add(new Vec3(-m.x, m.y, -m.z).yRot(-getYRot() * Mth.DEG_TO_RAD));
    }

    // ---- tick ----
    @Override
    public void tick() {
        long t0 = System.nanoTime();
        super.tick();
        if (level().isClientSide()) clientTick();
        PerfStats.of(level()).add("bigtank", t0);
    }

    /** Tread travel, turret and barrel angles, barrel recoil: only for drawing. */
    private void clientTick() {
        treadLO = treadL; treadRO = treadR;
        turretRelO = turretRel; gunElevO = gunElev; recoilO = recoil;
        double dx = getX() - xo, dz = getZ() - zo;
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        double fwd = dx * -Mth.sin(yaw) + dz * Mth.cos(yaw);
        if (Math.abs(fwd) > 3) fwd = 0;   // a teleport, not driving
        float turn = Mth.wrapDegrees(getYRot() - yRotO) * Mth.DEG_TO_RAD * 2.25f;   // yaw up = turning right: the left track runs faster
        treadL += (float) fwd + turn;
        treadR += (float) fwd - turn;
        LivingEntity rider = getControllingPassenger();
        if (rider != null) {
            turretRel = Mth.wrapDegrees(rider.getYRot() - getYRot());
            gunElev = Mth.clamp(-rider.getXRot(), MIN_ELEV, MAX_ELEV);
        }
        // keep the old angles continuous across the wrap at 180
        if (turretRel - turretRelO > 180f) turretRelO += 360f;
        if (turretRel - turretRelO < -180f) turretRelO -= 360f;
        int shots = entityData.get(DATA_SHOTS);
        // the barrel slams back 0.85 when it fires and runs out again over 7 ticks
        if (shotsSeen >= 0 && shots != shotsSeen) recoil = 0.85f;
        else recoil = Math.max(0f, recoil - 0.12f);
        shotsSeen = shots;
    }
}
