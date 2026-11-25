package ethan.warmachines.entity;

import ethan.warmachines.ModItems;
import ethan.warmachines.Projectiles;
import ethan.warmachines.Shooting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The tank (SPEC-00 table): HP 600, climbs 7 blocks, cannon = soft blast 12 + two blasts of 6 around it, direct hit 60,
 * 24 ticks; F = salvo of 2 rockets (direct 25, blast 5, 300 blocks), 50 ticks. Takes x0.2 from bullets, x0.5 from
 * explosions and from iron golems. The numbers are methods so the big tank (phase 4) only overrides them.
 */
public class Tank extends Machine {
    private long nextShot, nextSalvo;
    /** Self-test counters: salvos fired and the game time of the last one. */
    public static int salvos;
    public static long lastSalvoAt;

    public Tank(EntityType<? extends Tank> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 600.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    // spec 07B: speed 0.37 -> 0.4255 (+15%), climb 7 -> 9, a second seat (the commander behind the driver)
    @Override protected float topSpeed() { return 0.4255f; }
    @Override protected float turnPerTick() { return 3.2f; }
    @Override protected int seats() { return 2; }
    @Override protected Item dropItem() { return ModItems.TANK; }
    @Override protected float crushDamageAt(double speed) { return speed > 0.12 ? 18f : 0f; }
    @Override protected float deathBlast() { return 5f; }
    @Override public int maxClimb() { return 9; }

    // ---- spec 07B: two numbered seats on the small tank (driver and commander); the big tank keeps its own five ----
    private static final EntityDataAccessor<String> DATA_TANK_SEATS = SynchedEntityData.defineId(Tank.class, EntityDataSerializers.STRING);
    private final SeatTable table = new SeatTable(this, 2, DATA_TANK_SEATS);
    /** Seat feet in mesh space (+x right, -z front): the driver on the turret, the commander on the back deck. */
    private static final double[][] SEAT = {{0, 1.35, 0}, {0, 1.0, 1.3}};

    private boolean own() { return !(this instanceof BigTank); }

    /** Ethan, 16 Oct 2026: he drives the small tanks (never the big one). */
    @Override public boolean playerDrives() { return own() || TEST_PLAYER_MAY_DRIVE; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_TANK_SEATS, "");
    }

    @Override public int seatNumberOf(Entity e) { return own() ? table.of(e) : super.seatNumberOf(e); }
    @Override public boolean seatIsFree(int s) { return own() ? table.free(s) : super.seatIsFree(s); }
    @Override public double[] seatPointMesh(int s) { return own() ? (s >= 0 && s < 2 ? SEAT[s] : null) : super.seatPointMesh(s); }

    @Override
    public boolean takeSeat(Entity e, int s) {
        if (!own()) return super.takeSeat(e, s);
        if (s >= 0 && !table.free(s)) return false;
        table.pending = s;
        boolean ok = e.startRiding(this);
        table.pending = -1;
        return ok;
    }

    @Override public boolean moveSeat(Entity e, int s) { return own() ? table.move(e, s) : super.moveSeat(e, s); }
    @Override public Entity driverOccupant() { return own() ? table.occupant(0) : super.driverOccupant(); }

    @Override
    protected boolean canAddPassenger(Entity e) {
        if (!own()) return super.canAddPassenger(e);
        if (level().isClientSide()) return true;
        return table.pending >= 0 ? table.free(table.pending) : table.firstFree() >= 0;
    }

    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (own() && !level().isClientSide()) table.added(e);
    }

    @Override
    protected void removePassenger(Entity e) {
        super.removePassenger(e);
        if (own() && !level().isClientSide()) table.removed(e);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_TANK_SEATS.equals(key) && level().isClientSide()) table.read(entityData);
    }

    /** The driver (seat 0) drives and fires the cannon and rockets; the commander looks and shoots all round with his own gun. */
    @Override
    public LivingEntity getControllingPassenger() {
        if (!own()) return super.getControllingPassenger();
        return table.occupant(0) instanceof Player p ? p : null;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        if (!own()) return super.getPassengerAttachmentPoint(passenger, dims, scale);
        double[] m = SEAT[Math.max(0, table.of(passenger))];
        return new Vec3(-m[0], m[1], -m[2]).yRot(-getYRot() * net.minecraft.util.Mth.DEG_TO_RAD);
    }

    /** True if this rider works the tank's cannon (the driver; on the big tank everyone as before). */
    public boolean firesCannon(Entity p) {
        return !own() || getControllingPassenger() == p;
    }

    @Override protected float bulletScale() { return 0.2f; }
    @Override protected float explosionScale() { return 0.5f; }
    @Override protected float golemScale() { return 0.5f; }
    @Override protected float otherScale() { return 0.2f; }

    // cannon and rockets (big tank: 16 + 3 x 7, direct 100, 36 ticks; salvo of 4, 60 ticks)
    public float cannonPower() { return 12f; }
    public int cannonExtraBlasts() { return 2; }
    public float cannonExtraPower() { return 6f; }
    public float cannonDirect() { return 60f; }
    public int cannonCooldown() { return 24; }
    public int rocketSalvo() { return 2; }
    public int rocketCooldown() { return 50; }
    public float rocketDirect() { return 25f; }
    public float rocketPower() { return 5f; }
    public double rocketRange() { return 300.0; }
    /** Height of the gun above the machine's bottom. */
    protected double gunHeight() { return 1.9; }
    /** Where the cannon turns (the big tank's turret is ahead of its middle and tilts with it). */
    protected Vec3 cannonBase() { return new Vec3(getX(), getY() + gunHeight(), getZ()); }

    /** Fires the cannon where the driver is looking (the use key). */
    public void fireCannon(ServerPlayer p) {
        fireCannonAt(p, Projectiles.aimPoint(p, 600));
    }

    /** Fires the cannon at a point (a player's crosshair, or an AI gunner's target). False while reloading. */
    public boolean fireCannonAt(LivingEntity shooter, Vec3 aimPoint) {
        ServerLevel level = (ServerLevel) level();
        long now = level.getGameTime();
        if (now < nextShot) return false;
        // infinite ammo: shells are never used up
        nextShot = now + cannonCooldown();
        shots++;
        lastShotAt = now;
        Vec3 base = cannonBase();
        Vec3 look = aimPoint.subtract(base);
        look = look.lengthSqr() < 1e-4 ? shooter.getLookAngle() : look.normalize();
        Vec3 muzzle = muzzleAt(base, look);
        Vec3 from = shellFrom(base, look, muzzle);
        Vec3 dir = aimPoint.subtract(from);
        dir = (dir.lengthSqr() < 1.0 || dir.dot(look) <= 0) ? look : dir.normalize();
        Vec3 impact;
        Shooting.beforeShellBlast = this::beforeShellBlast;
        try {
            impact = Shooting.shell(shooter, from, dir, 600, 0.15f, cannonDirect(), cannonPower(), cannonExtraBlasts(), cannonExtraPower(), cannonExtraRadius());
        } finally {
            Shooting.beforeShellBlast = null;
        }
        if (impact != null) afterShell(level, impact);
        muzzleEffects(level, muzzle, look);
        onCannonFired();
        // recoil push
        setDeltaMovement(getDeltaMovement().add(look.x * -0.15, 0, look.z * -0.15));
        return true;
    }

    /** Shots fired by any tank and the game time of the last one (self-test). */
    public static int shots;
    public static long lastShotAt;

    // ---- crater settling (phase 4 for the big tank; phase 6 gave the small tank the same, so it always drives out) ----
    /** Blocks the last crater settling removed, and how many shells settled their crater (self-test). */
    public static int lastSettled, settledShells;
    /** The settling box around the impact: columns each way, blocks down and up, the steepest wall step (blocks per column).
     *  The small tank's shell (12 + 2 x 6 within 6 blocks) digs at most 10 deep and undercuts its rim up to about 14 blocks
     *  from the impact; the big tank's (16 + 3 x 7 within 7) up to about 24 (BigTank overrides these). */
    protected int craterR() { return 22; }
    protected int craterDown() { return 14; }
    protected int craterUp() { return 1; }
    protected int craterStep() { return 3; }
    /** PerfStats name of the settling cost. */
    protected String craterPerf() { return "tank-crater"; }
    /** The ground where the shell landed, noted just before its blasts: solid or not, per cell of the settling box. */
    private boolean[] groundBefore;
    private int beforeX, beforeY, beforeZ;

    /** Where this tank's shell landed, just before its blasts go off: notes the ground there. */
    protected void beforeShellBlast(ServerLevel level, Vec3 impact) {
        long t0 = System.nanoTime();
        beforeX = net.minecraft.util.Mth.floor(impact.x); beforeY = net.minecraft.util.Mth.floor(impact.y); beforeZ = net.minecraft.util.Mth.floor(impact.z);
        final int R = craterR(), W = 2 * R + 1, H = craterDown() + craterUp() + 1, yBot = beforeY - craterDown();
        boolean[] g = new boolean[W * W * H];
        net.minecraft.core.BlockPos.MutableBlockPos mp = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) {
            for (int y = 0; y < H; y++) g[(x * W + z) * H + y] = !level.getBlockState(mp.set(beforeX + x - R, yBot + y, beforeZ + z - R)).isAir();
        }
        groundBefore = g;
        ethan.warmachines.PerfStats.SERVER.add(craterPerf(), t0);
    }

    /** After the shell has landed and blown its crater: the crater settles so a tank can drive out of it. */
    protected void afterShell(ServerLevel level, Vec3 impact) {
        if (groundBefore == null) return;
        long t0 = System.nanoTime();
        lastSettled = settleCrater(level, groundBefore, beforeX, beforeY, beforeZ, craterR(), craterDown(), craterUp(), craterStep());
        settledShells++;
        groundBefore = null;
        ethan.warmachines.PerfStats.SERVER.add(craterPerf(), t0);
    }

    /**
     * A shell's crater settles the way loose ground does, so a tank can always drive out of it (SPEC-02/04 "self-exit").
     * The extra blasts go off inside the fresh hole, their force runs on through the air and digs pockets under the rim, so
     * the hole can be wider underground than at the top (an overhanging lip the climb cannot get over). Here the ground over
     * the deepest freshly dug cell of each column caves in, and then the walls slump until no column stands more than STEP
     * blocks per column of distance over a dug column. Only columns the blasts dug, and the ground around them, are touched;
     * air that was there before (a cave, the open air under a floating island) never counts as dug. Returns how many blocks fell.
     */
    /**
     * Phase 11E: a block the shell's blast itself spares stays when the crater settles too: unbreakable blocks (bedrock,
     * barriers, end portal frames) and the ones the war keeps ({@link ethan.warmachines.Shooting#keepBlock}).
     */
    static boolean spared(ServerLevel level, net.minecraft.core.BlockPos p, net.minecraft.world.level.block.state.BlockState st) {
        if (st.getDestroySpeed(level, p) < 0f) return true;
        var keep = ethan.warmachines.Shooting.keepBlock;
        var gate = ethan.warmachines.Shooting.keepGate;
        return keep != null && keep.test(p) || gate != null && gate.test(p);
    }

    static int settleCrater(ServerLevel level, boolean[] before, int cx, int iy, int cz, int R, int DOWN, int UP, int STEP) {
        final int W = 2 * R + 1, H = DOWN + UP + 1, yBot = iy - DOWN, yTop = iy + UP;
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
                    var st = level.getBlockState(mp);
                    if (!st.isAir() && !spared(level, mp, st)) { level.setBlock(mp, air, 3); fell++; }
                }
                top[x * W + z] = yBot + low - 1;
                dug[x * W + z] = true;
            } else {
                // not dug: its ground top (the highest solid block in the box), so the walls can slump into it
                for (int y = H - 1; y >= 0; y--) if (!level.getBlockState(mp.set(wx, yBot + y, wz)).isAir()) { top[x * W + z] = yBot + y; break; }
            }
        }
        // 2. the walls slump: no column stands more than STEP blocks per column of distance over a dug column (a cone up
        // from every dug column; steps in the ground away from the crater are left alone)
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
                if (x > 0 && want[(x - 1) * W + z] != NONE) lim = Math.min(lim, want[(x - 1) * W + z] + STEP);
                if (x < W - 1 && want[(x + 1) * W + z] != NONE) lim = Math.min(lim, want[(x + 1) * W + z] + STEP);
                if (z > 0 && want[x * W + z - 1] != NONE) lim = Math.min(lim, want[x * W + z - 1] + STEP);
                if (z < W - 1 && want[x * W + z + 1] != NONE) lim = Math.min(lim, want[x * W + z + 1] + STEP);
                if (lim < t) { want[x * W + z] = lim; changed = true; }
            }
        }
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) {
            int t = top[x * W + z], w = Math.min(t, want[x * W + z]);
            if (t == NONE) continue;
            for (int y = Math.min(t, yTop); y > w && y >= yBot; y--) {
                mp.set(cx + x - R, y, cz + z - R);
                var st = level.getBlockState(mp);
                if (!st.isAir() && !spared(level, mp, st)) { level.setBlock(mp, air, 3); fell++; }
            }
        }
        return fell;
    }

    /** Where the barrel ends (smoke and flash there). */
    protected Vec3 muzzleAt(Vec3 base, Vec3 look) { return base.add(look.scale(2.4)); }
    /** Where the shell starts its flight (the small tank: the muzzle). */
    protected Vec3 shellFrom(Vec3 base, Vec3 look, Vec3 muzzle) { return muzzle; }
    /** The extra blasts land within this distance of the impact. */
    protected double cannonExtraRadius() { return 6.0; }
    protected void muzzleEffects(ServerLevel level, Vec3 muzzle, Vec3 look) {
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 3f, 0.5f);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 12, 0.2, 0.2, 0.2, 0.05);
    }
    protected void onCannonFired() {}
    /** Where rocket i of a salvo leaves (the small tank: left and right of the turret, pairs stacked). */
    protected Vec3 rocketFrom(int i, Vec3 base, Vec3 dir, Vec3 right) {
        double side = (i % 2 == 0 ? -1 : 1) * (0.9 + (i / 2) * 0.45);
        return base.add(dir.scale(2.0)).add(right.scale(side)).add(0, 0.25 + (i / 2) * 0.35, 0);
    }

    /** F while driving: a salvo of rockets where the driver is looking. The client sends this every tick F is held; the hold
     *  lasts 6 server ticks, so a salvo due while the client hitches still goes on time (a busy test client left gaps of
     *  5 server ticks between its messages; the next salvo went 3 ticks late). */
    public void fireRockets(ServerPlayer p) {
        rocketHeldUntil = ((ServerLevel) level()).getGameTime() + 6;
        rocketHeldBy = p;
        fireRocketsAt(p, Projectiles.aimPoint(p, rocketRange()));
    }

    private long rocketHeldUntil = -1;
    private ServerPlayer rocketHeldBy;

    // ---- SPEC-04B: the small tank in the big tank's vehicle bay (between the side galleries) and on its ramp ----
    /** The big tank whose bay this small tank drives in (each side finds it itself), -1 = none. */
    private int bayId = -1, lastBigId = -1, stillTicks, dockedTill;
    private double bayLastX, bayLastZ;
    public static int bayEntries, bayExits, dockedCount;

    /** The big tank whose bay this tank is in, or null. */
    public BigTank bayTank() {
        if (bayId < 0) return null;
        return level().getEntity(bayId) instanceof BigTank t && t.isAlive() ? t : null;
    }

    public void enterBay(BigTank t) {
        if (bayId != t.getId()) bayEntries++;
        bayId = t.getId();
        lastBigId = -1;
    }

    public void leaveBay() {
        if (bayId >= 0) bayExits++;
        bayId = -1;
        noPhysics = false;
    }

    /** A docked small tank: a player in it gets up onto the bay floor beside it and walks inside the big tank. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (own() && getVehicle() instanceof BigTank bt && bt.isAlive() && passenger instanceof ServerPlayer sp) {
            Vec3 m = bt.worldToMesh(position());
            for (double x : new double[]{2.15, -2.15}) {
                double f = BigTank.floorAt(x, m.z, bt.rampDown());
                if (Double.isNaN(f)) continue;
                ethan.warmachines.Inside.enter(sp, bt, x, f, m.z);
                return bt.meshToWorld(x, f, m.z);
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    /** Keeps a small tank in the bay on the bay floor or the ramp and inside the pit; docks it when it stops on a free slot. */
    private void bayTick() {
        if (getVehicle() instanceof BigTank big) { lastBigId = big.getId(); bayId = -1; dockedTill = tickCount; return; }
        if (getVehicle() != null) return;
        boolean auth = isLocalInstanceAuthoritative();
        BigTank t = bayTank();
        if (t == null && bayId >= 0) leaveBay();
        if (t == null) {
            // just undocked (the bay keeps it), or driving up the lowered ramp from outside
            if (lastBigId >= 0 && level().getEntity(lastBigId) instanceof BigTank lb && lb.isAlive()) { enterBay(lb); t = lb; }
            else if ((tickCount + getId()) % 5 == 0) {
                for (BigTank b : level().getEntitiesOfClass(BigTank.class, getBoundingBox().inflate(24))) {
                    if (!b.rampDown()) continue;
                    Vec3 m = b.worldToMesh(position());
                    if (Math.abs(m.x) < BigTank.BAY_X && m.z > BigTank.STAIR_Z1 && m.z < BigTank.RAMP_END_Z + 1.0 && m.y > -1.5 && m.y < 2.5) {
                        enterBay(b); t = b; break;
                    }
                }
            }
            lastBigId = -1;
            if (t == null) return;
        }
        Vec3 m = t.worldToMesh(position());
        boolean ramp = t.rampDown();
        if (ramp && m.z > BigTank.RAMP_END_Z - 0.2) {
            // rolled off the end of the ramp: on the ground again
            leaveBay();
            return;
        }
        if (auth) {
            double half = BigTank.BAY_X - 1.55;
            double x = net.minecraft.util.Mth.clamp(m.x, -half, half);
            double z = net.minecraft.util.Mth.clamp(m.z, BigTank.STAIR_Z1 + 2.8, ramp ? BigTank.RAMP_END_Z : BigTank.HINGE_Z - 2.8);
            double y = z <= BigTank.HINGE_Z ? BigTank.BAY_Y : BigTank.rampY(z);
            if (Double.isNaN(y)) y = BigTank.BAY_Y;
            Vec3 w = t.meshToWorld(x, y, z);
            setPos(w.x, w.y, w.z);
            Vec3 v = getDeltaMovement();
            setDeltaMovement(v.x, 0, v.z);
            setOnGround(true);
            resetFallDistance();
            noPhysics = true;
        }
        // dock (server): stopped on a free slot for half a second, not just after leaving it
        if (!level().isClientSide()) {
            double moved = Math.abs(m.x - bayLastX) + Math.abs(m.z - bayLastZ);
            bayLastX = m.x; bayLastZ = m.z;
            stillTicks = moved < 0.02 ? stillTicks + 1 : 0;
            if (stillTicks >= 10 && tickCount - dockedTill > 80 && t.tryDock(this)) dockedCount++;
        }
    }

    /** In a bay right now (self-test). */
    public boolean inBay() { return bayId >= 0; }

    @Override
    public void tick() {
        super.tick();
        if (own()) bayTick();
        if (rocketHeldBy != null && level() instanceof ServerLevel sl) {
            long now = sl.getGameTime();
            if (now > rocketHeldUntil || !rocketHeldBy.isAlive() || getControllingPassenger() != rocketHeldBy) rocketHeldBy = null;
            else if (now >= nextSalvo) fireRocketsAt(rocketHeldBy, Projectiles.aimPoint(rocketHeldBy, rocketRange()));
        }
    }

    /** A salvo of rockets from the left and right launchers at a point. False while the launchers reload. */
    public boolean fireRocketsAt(LivingEntity shooter, Vec3 aimPoint) {
        ServerLevel level = (ServerLevel) level();
        long now = level.getGameTime();
        if (now < nextSalvo) return false;
        nextSalvo = now + rocketCooldown();
        salvos++;
        lastSalvoAt = now;
        Vec3 base = cannonBase();
        Vec3 dir = aimPoint.subtract(base);
        dir = dir.lengthSqr() < 1e-4 ? shooter.getLookAngle() : dir.normalize();
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        int n = rocketSalvo();
        for (int i = 0; i < n; i++) {
            double side = (i % 2 == 0 ? -1 : 1) * (0.9 + (i / 2) * 0.45);
            Vec3 from = rocketFrom(i, base, dir, right);
            Projectiles.launchRocket(shooter, from, aimPoint.add(right.scale(side * 0.5)), rocketDirect(), rocketPower(), rocketRange());
        }
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 3f, 0.6f);
        return true;
    }
}
