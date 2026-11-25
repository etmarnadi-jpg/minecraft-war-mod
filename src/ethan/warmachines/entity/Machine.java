package ethan.warmachines.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;

import java.util.List;

/**
 * Base for the drivable machines: steered with W/A/S/D, entered with right-click, left with Shift or Space.
 * War phase 2: every machine climbs walls up to {@link #maxClimb()} blocks (climb assist, also used by the AI driver
 * through {@link #autopilot}), tilts its nose up while climbing (synced {@code pitch}), and scales the damage it takes
 * by kind: bullets, explosions, iron golem hits, everything else.
 */
/** Every machine (tanks, the big tank, cars, jets) is on the MILITARY side (war spec 05). */
public abstract class Machine extends Mob implements ethan.warmachines.Side.Sided {
    @Override public ethan.warmachines.Side.Team team() { return ethan.warmachines.Side.Team.MILITARY; }

    /** Nose-up tilt in degrees (0..MAX_TILT), written by the server, read by every client's renderer. */
    private static final EntityDataAccessor<Float> DATA_PITCH = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.FLOAT);
    public static final float MAX_TILT = 35f;

    protected Machine(EntityType<? extends Machine> type, Level level) {
        super(type, level);
        this.moveControl = new Autopilot(this);
    }

    protected abstract float topSpeed();        // movement "speed" fed to the walking code (top blocks/tick is about 1.6x this)
    protected abstract float turnPerTick();     // degrees per tick at full steering
    protected abstract int seats();
    protected abstract Item dropItem();
    protected abstract float crushDamageAt(double speed);
    /** Highest wall (in blocks) this machine drives up: car 3, tank 7, big tank 9. */
    public abstract int maxClimb();
    /** Upward speed while climbing a wall, blocks per tick (big tank: 0.25). */
    protected double climbLift() { return 0.32; }

    // damage taken, by kind (SPEC-00 table); the car takes 0.6 from everything
    protected float bulletScale() { return 1f; }
    protected float explosionScale() { return 1f; }
    protected float golemScale() { return 1f; }
    protected float otherScale() { return 1f; }

    /**
     * War spec 08: the city's fair counters. A ballista bolt does its own number (x0.5 on tanks); a city archer's arrow does
     * x0.4 on a helicopter and x0.2 on any other machine. -1 when neither applies.
     */
    protected final float counterScale(DamageSource source) {
        if (ethan.warmachines.Projectiles.BOLT_HIT) return this instanceof Tank ? 0.5f : 1f;
        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow
                && ethan.warmachines.Side.of(source.getEntity()) == ethan.warmachines.Side.Team.CITY)
            return this instanceof Helicopter ? 0.4f : 0.2f;
        return -1f;
    }

    protected float damageTakenScale(DamageSource source) {
        float c = counterScale(source);
        if (c >= 0f) return c;
        if (ethan.warmachines.Shooting.SHOOTING) return bulletScale();
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return explosionScale();
        if (source.getEntity() instanceof net.minecraft.world.entity.animal.golem.IronGolem) return golemScale();
        // war spec 06: a defender's sword does half of what a golem's blow does to this machine
        if (source.getEntity() instanceof VillageDefender) return golemScale() * VillageDefender.VS_MACHINE;
        return otherScale();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PITCH, 0f);
    }

    @Override protected void registerGoals() {}
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPickable() { return isAlive(); }
    @Override protected boolean canAddPassenger(Entity e) { return getPassengers().size() < seats(); }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    /** Self-test only (old wheel hand-back counter; unused since Ethan's 15 Oct 21:00 rule that he never drives). */
    public static int wheelsBack;

    /** Whoever sits in the driver's or pilot's seat (seat 0), or null. */
    public Entity driverOccupant() { return getFirstPassenger(); }

    /**
     * Ethan, 15 Oct 2026 (21:00): "I should never be the pilot or the driver for any vehicle, I should be part of the guys
     * sitting down for the ride." The driver's or pilot's seat (seat 0) is always an AI soldier's: an empty one gets a
     * soldier as soon as a player gets in, and a player is never left in it (see {@link #keepOutOfDriverSeat}).
     * Server only.
     */
    protected void ensureAiDriver() {
        if (playerDrives()) return;
        crewDriver();
    }

    /** Phase 14: the war's machines leave the base with an AI soldier at the wheel (before, they drove with the seat empty). */
    public void crewDriver() {
        if (!(level() instanceof ServerLevel sl) || seatPointMesh(0) == null || driverOccupant() != null) return;
        Soldier.Kind k = this instanceof Helicopter || this instanceof FighterJet ? Soldier.Kind.PILOT : Soldier.Kind.RIFLEMAN;
        Soldier s = Soldier.spawn(sl, position(), k, blockPosition());
        if (s != null && !takeSeat(s, 0)) s.discard();
    }

    /** Server, every tick: a player who ended up in the driver's or pilot's seat (any way in) moves to a passenger seat, or gets out. */
    private void keepOutOfDriverSeat() {
        if (playerDrives() || !(driverOccupant() instanceof Player p)) return;
        boolean moved = false;
        for (int s = 1; s < seatCount() && !moved; s++) if (seatPointMesh(s) != null && seatIsFree(s)) moved = moveSeat(p, s);
        if (!moved) p.stopRiding();
        ensureAiDriver();
        if (p instanceof net.minecraft.server.level.ServerPlayer sp) sp.sendSystemMessage(net.minecraft.network.chat.Component.literal("You ride along: the crew drive"), true);
    }

    /**
     * Self-test only (phase 11F): the older driving and flying checks put the test player at the controls; while this is
     * true a player may drive or fly as before 15 Oct (no AI driver is added, he is not moved out of seat 0). The real game
     * never sets it: it is false unless the self-test mod turns it on.
     */
    public static volatile boolean TEST_PLAYER_MAY_DRIVE;

    /**
     * Ethan, 16 Oct 2026 ("I should be able to drive the tanks, but that is it, the mini tanks not the big one"; "make it so I
     * can take out and ride any of the jets in the hangars"): the small tanks he drives and the jets he flies; every other
     * machine he rides as one of the men (the 15 Oct rule).
     */
    public boolean playerDrives() { return TEST_PLAYER_MAY_DRIVE; }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            if (!isVehicle() && !level().isClientSide()) {
                spawnAtLocation((ServerLevel) level(), new ItemStack(dropItem()));
                discard();
            }
            return InteractionResult.SUCCESS;
        }
        // war spec 07B: numbered seats: the free seat nearest to where he looks (nobody has to be the driver first)
        if (seatPointMesh(0) != null) {
            if (player.getVehicle() == this) return InteractionResult.PASS;
            if (level().isClientSide()) return InteractionResult.SUCCESS;
            // a small tank: he drives it (Ethan, 16 Oct 2026); its AI driver gets out (drive run 1: moved to the back seat,
            // he sat right between the chase camera and Ethan and filled the third-person view)
            if (playerDrives() && !TEST_PLAYER_MAY_DRIVE) {
                Entity d = driverOccupant();
                if (d != null && !(d instanceof Player)) d.stopRiding();
                if (driverOccupant() == null && takeSeat(player, 0)) {
                    seatPicks++; drivesTaken++;
                    if (player instanceof net.minecraft.server.level.ServerPlayer sp)
                        sp.sendSystemMessage(net.minecraft.network.chat.Component.literal("You drive the tank: W A S D drive, mouse aims, left-click fires the cannon, F rockets, Shift gets out"), true);
                    return InteractionResult.SUCCESS;
                }
                // another player drives it: a passenger seat, as before
            }
            ensureAiDriver();   // seat 0 is always the crew's
            int s = pickSeat(player);
            // he looked at the driver's seat: the nearest other free seat instead (phase 11F: he still gets in)
            if (s == 0 && !playerDrives()) { s = -1; for (int k = 1; k < seatCount() && s < 0; k++) if (seatPointMesh(k) != null && seatIsFree(k)) s = k; }
            if (s == 0 && !seatIsFree(0)) { s = -1; for (int k = 1; k < seatCount() && s < 0; k++) if (seatPointMesh(k) != null && seatIsFree(k)) s = k; }
            Vec3 e = player.getEyePosition().subtract(position()), d = player.getLookAngle();
            lastPick = String.format(java.util.Locale.ROOT, "picked %d, eye %.2f,%.2f,%.2f look %.2f,%.2f,%.2f", s, e.x, e.y, e.z, d.x, d.y, d.z);
            if (s >= 0 && takeSeat(player, s)) { seatPicks++; return InteractionResult.SUCCESS; }
            // phase 14 (Ethan: never left out; war run 6: he could not get into a troop Humvee full of its squad): every seat
            // taken by the army's soldiers: one of them (not the driver) gets out and gives him his seat
            if (s < 0) {
                Entity give = null;
                int gs = -1;
                for (Entity pe : getPassengers()) {
                    int k = seatNumberOf(pe);
                    if (k >= 1 && pe instanceof Soldier so && so.team() == ethan.warmachines.Side.Team.MILITARY && seatPointMesh(k) != null) { give = pe; gs = k; }
                }
                if (give != null) {
                    give.stopRiding();
                    if (takeSeat(player, gs)) {
                        seatsGiven++;
                        ethan.warmachines.WarManager.gaveSeat((Soldier) give);
                        if (player instanceof net.minecraft.server.level.ServerPlayer sp) sp.sendSystemMessage(net.minecraft.network.chat.Component.literal("A soldier gives you his seat"), true);
                        return InteractionResult.SUCCESS;
                    }
                    takeSeat(give, gs);   // could not seat him after all: the soldier sits down again
                }
            }
            return InteractionResult.PASS;
        }
        // Ethan, 16 Oct 2026 ("make it so I can take out and ride any of the jets in the hangars"): the jet is the one machine
        // he flies himself (hold W to take off); every other machine he still rides as one of the men (15 Oct rule)
        if (playerDrives() && !TEST_PLAYER_MAY_DRIVE && !level().isClientSide() && getPassengers().size() >= seats())
            for (Entity pe : new java.util.ArrayList<>(getPassengers())) if (!(pe instanceof Player)) { pe.stopRiding(); break; }   // its AI pilot climbs out for him
        if (playerDrives() && (!isVehicle() || getPassengers().size() < seats())) {
            if (!level().isClientSide() && player.startRiding(this)) {
                jetsTaken += this instanceof FighterJet ? 1 : 0;
                if (this instanceof FighterJet && player instanceof net.minecraft.server.level.ServerPlayer sp)
                    sp.sendSystemMessage(net.minecraft.network.chat.Component.literal("Your jet: hold W to roll out and take off, mouse to steer, right-click guns, F missiles, Space bomb, Shift to get out"), true);
            }
            return InteractionResult.SUCCESS;
        }
        // one seat and it is the pilot's (the jet): he never flies it
        if (!level().isClientSide()) player.sendOverlayMessage(net.minecraft.network.chat.Component.literal("The pilot flies it: no seat for passengers"));
        return InteractionResult.SUCCESS;
    }

    // ---------------------------------------------------------------- war spec 07B: seat freedom, safe exits
    /** Self-test: seats taken by a right-click, B swaps done, safe exits found. */
    public static int seatPicks, seatSwaps, safeExits, seatsGiven;
    /** Self-test: jets he got into to fly himself, small tanks he took the wheel of. */
    public static int jetsTaken, drivesTaken;
    /** Self-test: the last safe exit's side (-1 left, +1 right, 0 front/back/top) of the machine. */
    public static int lastExitSide;
    /** Self-test: the last right-click seat pick (the seat, his eye from the machine, his look). */
    public static String lastPick = "";

    /** The seat (0..) this rider sits in, or -1 (machines without numbered seats: -1). */
    public int seatNumberOf(Entity e) { return -1; }
    /** True when seat s is free. */
    public boolean seatIsFree(int s) { return false; }
    /** A seat's feet in mesh space (+x right, +y up from the machine's bottom, -z front), or null: no numbered seats. */
    public double[] seatPointMesh(int s) { return null; }
    /** Server: puts a newcomer in seat s. */
    public boolean takeSeat(Entity e, int s) { return false; }
    /** Server: moves a rider already aboard to the free seat s. */
    public boolean moveSeat(Entity e, int s) { return false; }
    /** How many numbered seats (the B key cycles through them). */
    public int seatCount() { return seats(); }
    /** Mesh units to blocks (the transports are drawn 1.2 bigger since spec 07B). */
    public double meshScale() { return 1.0; }

    /** A mesh-space point in the world, heading only (no tilt). */
    public Vec3 flatToWorld(double mx, double my, double mz) {
        double k = meshScale();
        return position().add(new Vec3(-mx * k, my * k, -mz * k).yRot(-getYRot() * Mth.DEG_TO_RAD));
    }

    /** Server, during a right-click: where his crosshair met the machine (from the machine's position), or null. */
    private Vec3 clickAt;

    /** Remembers where the right-click met the machine (the game passes it from the client's crosshair) for pickSeat. */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        clickAt = location;
        try { return super.interact(player, hand, location); } finally { clickAt = null; }
    }

    /**
     * The free seat he points at, -1 if all are taken: a seat within 0.45 of his look line (the nearest along it, so the
     * near one of two seats in line: a bench seat and the one across the bed behind it); otherwise the free seat nearest
     * the spot where his crosshair met the machine (from behind a Humvee: a bench seat at the open back); with no such
     * spot, the seat nearest his look line.
     */
    public int pickSeat(Player p) {
        Vec3 eye = p.getEyePosition(), d = p.getLookAngle();
        int best = -1;
        double bt = Double.MAX_VALUE;
        for (int s = 0; s < seatCount(); s++) {
            double[] m = seatPointMesh(s);
            if (m == null || !seatIsFree(s)) continue;
            Vec3 at = flatToWorld(m[0], m[1] + 0.6, m[2]);
            double t = at.subtract(eye).dot(d);
            if (t > 0 && t < bt && eye.add(d.scale(t)).distanceToSqr(at) < 0.45 * 0.45) { bt = t; best = s; }
        }
        if (best >= 0) return best;
        Vec3 hit = clickAt != null && clickAt.lengthSqr() < 12 * 12 ? position().add(clickAt) : null;
        double bd = Double.MAX_VALUE;
        for (int s = 0; s < seatCount(); s++) {
            double[] m = seatPointMesh(s);
            if (m == null || !seatIsFree(s)) continue;
            Vec3 at = flatToWorld(m[0], m[1] + 0.6, m[2]);
            double dist = hit != null ? hit.distanceToSqr(at) : eye.add(d.scale(Math.max(0, at.subtract(eye).dot(d)))).distanceToSqr(at);
            if (dist < bd) { bd = dist; best = s; }
        }
        return best;
    }

    /**
     * The crosshair's body for a machine longer than its square box: {half width, height, ahead of the middle, behind it}
     * in blocks, turned with the machine; null = the box only (client/SeatPick).
     */
    public double[] pickBody() { return null; }

    /**
     * Client crosshair (client/SeatPick): how far along the look line (eye, unit dir) it meets this machine's long body or
     * passes within 0.9 of one of its seats, up to max; -1 if not. A look from inside the long body counts only at a seat.
     */
    public double pickAlong(Vec3 eye, Vec3 dir, double max) {
        double best = -1;
        double[] b = pickBody();
        if (b != null) {
            float yaw = getYRot() * Mth.DEG_TO_RAD;
            Vec3 le = eye.subtract(position()).yRot(yaw), ld = dir.yRot(yaw);
            AABB box = new AABB(-b[0], 0, -b[3], b[0], b[1], b[2]);
            if (!box.contains(le)) {
                var hit = box.clip(le, le.add(ld.scale(max)));
                if (hit.isPresent()) best = hit.get().distanceTo(le);
            }
        }
        for (int s = 0; s < seatCount(); s++) {
            double[] m = seatPointMesh(s);
            if (m == null) continue;
            Vec3 at = flatToWorld(m[0], m[1] + 0.6, m[2]);
            double t = at.subtract(eye).dot(dir);
            if (t > 0 && t <= max && (best < 0 || t < best) && eye.add(dir.scale(t)).distanceToSqr(at) < 0.81) best = t;
        }
        return best;
    }

    /** B inside: the next free seat after his (server). Returns the new seat, or -1 if every other seat is taken. */
    public int swapSeat(Player p) {
        int n = seatCount(), cur = seatNumberOf(p);
        if (cur < 0 || seatPointMesh(0) == null) return -1;
        for (int k = 1; k < n; k++) {
            int s = (cur + k) % n;
            if (seatIsFree(s) && moveSeat(p, s)) { seatSwaps++; return s; }
        }
        return -1;
    }

    /** Half the machine's width and length plus room to stand: where riders get out beside and behind it. */
    protected double exitHalfWidth() { return getBbWidth() / 2 + 0.8; }
    protected double exitHalfLength() { return getBbWidth() / 2 + 1.2; }

    /**
     * War spec 07B: where a rider gets out, always standing on solid ground and never inside blocks: the side a player
     * looks toward (left or right of the machine; a soldier: his seat's side), then the other side, behind, ahead, and
     * last on top of the machine. Null if there is no such place (the game's own rule then).
     */
    public Vec3 safeExit(LivingEntity rider) {
        int s = seatNumberOf(rider);
        double[] m = s >= 0 ? seatPointMesh(s) : null;
        double sx = m != null ? m[0] : 0, sz = m != null ? m[2] * meshScale() : 0;
        Vec3 right = new Vec3(-1, 0, 0).yRot(-getYRot() * Mth.DEG_TO_RAD);   // mesh +x in the world
        double side = sx < 0 ? -1 : 1;
        if (rider instanceof Player) {
            double d = rider.getLookAngle().dot(right);
            if (Math.abs(d) > 0.15) side = Math.signum(d);
        }
        double hw = exitHalfWidth(), hl = exitHalfLength(), k = meshScale();
        double[][] c = {{side * hw, sz, side}, {side * hw, 0, side}, {-side * hw, sz, -side}, {-side * hw, 0, -side}, {0, hl, 0}, {0, -hl, 0},
                {side * hw, hl * 0.7, side}, {-side * hw, hl * 0.7, -side}, {side * (hw + 1.5), sz, side}, {-side * (hw + 1.5), sz, -side}};
        for (double[] q : c) {
            Vec3 w = flatToWorld(q[0] / k, 0, q[1] / k);
            Vec3 g = standNear(level(), rider, w);
            if (g != null) { safeExits++; lastExitSide = (int) q[2]; return g; }
        }
        Vec3 top = standNear(level(), rider, new Vec3(getX(), getBoundingBox().maxY + 0.05, getZ()));
        if (top != null) { safeExits++; lastExitSide = 0; }
        return top;
    }

    /** A place to stand at this x/z near this height: solid ground under the feet and the rider's box free; null if none 3 up to 4 down. */
    public static Vec3 standNear(Level l, LivingEntity rider, Vec3 c) {
        BlockPos b = BlockPos.containing(c.x, c.y + 0.5, c.z);
        for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3, -4}) {
            BlockPos p = b.above(dy);
            double h = l.getBlockFloorHeight(p);
            if (!net.minecraft.world.entity.vehicle.DismountHelper.isBlockFloorValid(h)) continue;
            Vec3 at = new Vec3(c.x, p.getY() + h, c.z);
            for (net.minecraft.world.entity.Pose pose : rider.getDismountPoses())
                if (net.minecraft.world.entity.vehicle.DismountHelper.canDismountTo(l, at, rider, pose)) return at;
        }
        return null;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Vec3 v = safeExit(passenger);
        return v != null ? v : super.getDismountLocationForPassenger(passenger);
    }

    /** No fall damage for getting out of a machine (a helicopter high up gives a parachute or slow falling instead). */
    @Override
    protected void removePassenger(Entity e) {
        super.removePassenger(e);
        e.resetFallDistance();
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 input) {
        return new Vec3(0, 0, player.zza);
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        float s = topSpeed();
        return player.zza < 0 ? s * 0.5f : s;
    }

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        float steer = -player.xxa * turnPerTick() * (player.zza < 0 ? -1f : 1f);
        float yaw = getYRot() + steer;
        setYRot(yaw);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
        setXRot(0f);
        // the driver's side moves the machine (the player's own game for a player driver): climb walls there
        if (isLocalInstanceAuthoritative()) {
            boolean lifting = climbAssist(player.zza > 0);
            stuckCheck(player, player.zza > 0 && !lifting);
        }
    }

    // ---------------------------------------------------------------- climb assist
    /** True while the climb assist is lifting the machine up a wall (on the side that moves it). */
    public boolean climbing;
    /** Nose-up tilt for drawing, smoothed, degrees; tiltO = last tick's value. */
    public float tilt, tiltO;
    /** Height of the last wall the climb assist measured (0 = none); for tests and the AI. */
    public int lastObstacle;
    /** Why the last climb did not start (0 = it did or no wall, 1 = no room to rise, 2 = no room on top of the wall); for tests. */
    public int climbBlocked;
    /** Climbs started by any machine (self-test counter). */
    public static int climbsStarted;
    private int stuckTicks;
    private Vec3 stuckAt = Vec3.ZERO;
    /** The last 5 positions the server saw (a player-driven machine is moved by the player's game). */
    private final Vec3[] seen = new Vec3[5];
    private int seenAt;

    private Vec3 forward() {
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private boolean solid(BlockPos p) {
        var st = level().getBlockState(p);
        return !st.isAir() && !st.getCollisionShape(level(), p).isEmpty();
    }

    /**
     * Height of the solid column straight ahead: looks up to 1.5 blocks beyond the front edge, across the machine's
     * width, counting solid blocks upward from the level of the machine's bottom. Stops counting at maxClimb()+1.
     */
    /** The top of the highest thing obstacleAhead() found (its collision shape: a fence is 1.5 high), absolute y. */
    public double obstacleTop;

    public int obstacleAhead() {
        Vec3 f = forward();
        Vec3 right = new Vec3(-f.z, 0, f.x);
        double half = getBbWidth() / 2.0;
        // a box turned at an angle reaches further forward at its corners
        double reach = half * (Math.abs(f.x) + Math.abs(f.z));
        int y0 = Mth.floor(getY() + 0.02);
        int limit = maxClimb() + 1;
        int best = 0;
        double topY = y0;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (double d = 0.25; d <= 1.5001; d += 0.4166) {
            for (double w = -half + 0.2; w <= half - 0.2 + 1e-6; w += Math.max(0.3, (2 * half - 0.4) / 6.0)) {
                double x = getX() + f.x * (reach + d) + right.x * w;
                double z = getZ() + f.z * (reach + d) + right.z * w;
                int h = 0;
                while (h < limit && solid(mp.set(Mth.floor(x), y0 + h, Mth.floor(z)))) h++;
                if (h > 0) {
                    // spec 07B: the real top of the top block (a fence or a wall is 1.5 high, a slab 0.5)
                    mp.set(Mth.floor(x), y0 + h - 1, Mth.floor(z));
                    var shape = level().getBlockState(mp).getCollisionShape(level(), mp);
                    double t = y0 + h - 1 + (shape.isEmpty() ? 1.0 : shape.max(net.minecraft.core.Direction.Axis.Y));
                    if (t > topY) topY = t;
                }
                if (h > best) best = h;
            }
        }
        obstacleTop = topY;
        return best;
    }

    /**
     * The climb assist. Call it every tick, before the machine moves, on the side that moves it (the driver's game for
     * a player, the server for the AI). When driven forward against a wall no higher than maxClimb() with room above
     * it, lifts the machine (climbLift() blocks per tick) while keeping the forward push, until its bottom is above the
     * top of the wall; then it rolls on. Returns true while lifting.
     */
    public boolean climbAssist(boolean drivingForward) {
        if (!drivingForward || (!horizontalCollision && !climbing)) { climbing = false; return false; }
        int h = obstacleAhead();
        lastObstacle = h;
        if (h == 0 || h > maxClimb()) { climbing = false; return false; }
        double top = Math.max(Mth.floor(getY() + 0.02) + h, obstacleTop);
        double rise = top - getY() + 0.05;
        if (rise <= 0) { climbing = false; return false; }
        Vec3 f = forward();
        AABB box = getBoundingBox();
        // room to rise: straight up, or a little further back when a lip of the wall hangs over the front (a crater wall
        // dug in under its edge; the lift below then backs out under the lip first); and room on top of the wall to drive
        // onto (a ledge of a quarter block is enough: the next step of a stepped crater wall is climbed after it)
        boolean up = false, onTop = false;
        for (double b = 0; b <= 1.21 && !up; b += 0.3) up = level().noCollision(this, box.move(-f.x * b, rise, -f.z * b));
        for (double d : new double[]{0.8, 0.5, 0.25}) if (!onTop) onTop = level().noCollision(this, box.move(f.x * d, rise, f.z * d));
        if (!up || !onTop) {
            climbBlocked = !up ? 1 : 2;
            climbing = false;
            return false;
        }
        climbBlocked = 0;
        if (!climbing) climbsStarted++;
        climbing = true;
        Vec3 v = getDeltaMovement();
        double push = Math.max(0.12, v.x * f.x + v.z * f.z);
        double lift = Math.min(climbLift(), rise + 0.04);
        double hx = f.x * push, hz = f.z * push;
        if (!level().noCollision(this, box.move(hx, lift, hz))) {
            // a lip of the wall hangs over the front (a crater wall dug in under its edge): lift straight up, or if the
            // nose is already under the lip, back out a little first, the way a driver would
            if (level().noCollision(this, box.move(0, lift, 0))) { hx = 0; hz = 0; }
            else { hx = -f.x * 0.15; hz = -f.z * 0.15; }
        }
        setDeltaMovement(hx, lift, hz);
        return true;
    }

    /** A hole deeper than the climb limit: tell the driver after 3 seconds of pushing on the same spot. */
    private void stuckCheck(Player driver, boolean pushing) {
        if (!pushing || !level().isClientSide()) { stuckTicks = 0; return; }
        if (position().distanceToSqr(stuckAt) > 0.04) { stuckAt = position(); stuckTicks = 0; return; }
        if (++stuckTicks == 60)
            driver.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Too steep to climb: press Space to get out"));
    }

    // ---------------------------------------------------------------- AI driver
    private float apYaw, apThrottle;
    private int apUntil = -1;

    /**
     * For an AI driver (phase 11): drive toward the wanted heading (Minecraft yaw, degrees) at throttle -1..1.
     * Call it every tick while driving; it lasts 5 ticks. Steers at turnPerTick(), slows down in sharp turns and
     * climbs walls up to maxClimb() by itself. Ignored while a player drives.
     */
    public void autopilot(float wantedYaw, float throttle) {
        apYaw = wantedYaw;
        apThrottle = Mth.clamp(throttle, -1f, 1f);
        apUntil = tickCount + 5;
    }

    public void autopilotStop() { apUntil = -1; }

    /** Turns the AI driver's wish into movement; also replaces the vanilla move control (which would stop us). */
    private static final class Autopilot extends MoveControl<Machine> {
        Autopilot(Machine m) { super(m); }

        @Override
        public void tick() {
            Machine m = this.mob;
            if (m.getControllingPassenger() != null || m.tickCount > m.apUntil) {
                m.setZza(0f);
                if (m.getControllingPassenger() == null) m.climbing = false;
                return;
            }
            float diff = Mth.wrapDegrees(m.apYaw - m.getYRot());
            float yaw = m.getYRot() + Mth.clamp(diff, -m.turnPerTick(), m.turnPerTick());
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            m.yHeadRot = yaw;
            float thr = m.apThrottle * (Math.abs(diff) > 60f ? 0.3f : 1f);
            m.setSpeed(m.topSpeed() * (thr < 0 ? 0.5f : 1f) * Math.abs(thr));
            m.setZza(thr == 0 ? 0f : Math.signum(thr));
            m.climbAssist(thr > 0);
        }
    }

    // ---------------------------------------------------------------- tick
    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) keepOutOfDriverSeat();
        updateTilt();
        if (level() instanceof ServerLevel sl && getControllingPassenger() != null) {
            Vec3 v = getDeltaMovement();
            double speed = Math.sqrt(v.x * v.x + v.z * v.z);
            float dmg = crushDamageAt(speed);
            if (dmg > 0f) {
                AABB box = getBoundingBox().inflate(0.35, 0.1, 0.35);
                List<LivingEntity> hit = sl.getEntitiesOfClass(LivingEntity.class, box,
                        e -> e != this && !hasPassenger(e) && !(e instanceof Machine) && e.isAlive() && crushes(e) && !ethan.warmachines.Side.friendly(this, e));   // friendly fire off: never runs over its own side
                for (LivingEntity e : hit) {
                    e.hurtServer(sl, sl.damageSources().generic(), dmg);
                    e.push(v.x * 0.8, 0.4, v.z * 0.8);
                }
            }
        }
    }

    /** The most nose-up tilt while climbing (degrees); the 28-block big tank tilts less. */
    protected float maxTilt() { return MAX_TILT; }

    /** True if this creature in the way gets crushed (the big tank never crushes people walking inside it). */
    protected boolean crushes(LivingEntity e) { return true; }

    /** Nose up while climbing, smoothly. The side that moves the machine knows; the server tells everyone else. */
    private void updateTilt() {
        tiltO = tilt;
        float target;
        if (isLocalInstanceAuthoritative()) {
            target = climbing ? maxTilt() : 0f;
        } else if (!level().isClientSide()) {
            // a player drives it from their own game: the server sees it go up fast while hardly moving forward (a
            // climb), not the one-block step of normal driving. Moves can arrive two in one tick, so look 4 ticks back.
            Vec3 now = position();
            Vec3 old = seen[seenAt % seen.length];
            seen[seenAt++ % seen.length] = now;
            double rise = old == null ? 0 : now.y - old.y;
            double flat = old == null ? 0 : Math.hypot(now.x - old.x, now.z - old.z);
            target = rise > 0.8 && flat < rise ? maxTilt() : 0f;
        } else {
            target = entityData.get(DATA_PITCH);
        }
        tilt += (target - tilt) * 0.25f;
        if (Math.abs(tilt - target) < 0.05f) tilt = target;
        tilt = Mth.clamp(tilt, 0f, maxTilt());
        if (!level().isClientSide()) entityData.set(DATA_PITCH, tilt);
    }

    /** The synced nose-up tilt (degrees). */
    public float syncedPitch() { return entityData.get(DATA_PITCH); }

    // ---------------------------------------------------------------- damage
    private java.util.UUID lastPuncher;
    private long lastPunchTick;

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() != null && hasPassenger(source.getEntity())) return false;
        // hit it twice (within 3 seconds) to pack it into your inventory (a punch: not a bullet, not a blast)
        if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p && !ethan.warmachines.Shooting.SHOOTING
                && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
                && source.getDirectEntity() == source.getEntity() && !isVehicle()) {
            long now = level.getGameTime();
            if (p.getUUID().equals(lastPuncher) && now - lastPunchTick <= 60) {
                ItemStack st = new ItemStack(dropItem());
                if (!p.getInventory().add(st) && !st.isEmpty()) p.spawnAtLocation(level, st);
                discard();
                return true;
            }
            lastPuncher = p.getUUID();
            lastPunchTick = now;
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Hit it again to pick it up"), true);
            return false;
        }
        float scale = damageTakenScale(source);
        if (scale <= 0f) return false;
        return super.hurtServer(level, source, amount * scale);
    }

    protected abstract float deathBlast();
    /** False for a machine that blows up later by itself (the helicopter spins down first). */
    protected boolean explodeOnDeath() { return true; }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (explodeOnDeath() && level() instanceof ServerLevel sl) {
            sl.explode(this, getX(), getY() + 0.8, getZ(), deathBlast(), Level.ExplosionInteraction.TNT);
        }
    }
}
