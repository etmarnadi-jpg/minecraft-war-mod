package ethan.warmachines.entity;

import ethan.warmachines.PerfStats;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * War spec 08: a wheeled machine with numbered seats (the two Humvees and the troop truck). Seat 0 is the driver; the
 * others sit where {@link #seatMesh} says, facing {@link #seatYaw}. The server decides who sits where and syncs it as a
 * string (the helicopter's way). The AI order {@link #deliver}: drive to a point with the soldiers aboard, stop, let them
 * out and send them on (ADVANCE).
 */
public abstract class Transport extends Car {
    private static final EntityDataAccessor<String> DATA_SEATS = SynchedEntityData.defineId(Transport.class, EntityDataSerializers.STRING);

    protected final int[] seat = new int[12];
    private int pendingSeat = -1;

    // ---- the AI drive order ----
    private Vec3 stopAt, sendTo;
    private int stuckTicks;
    private Vec3 lastPos;
    /** Self-test: soldiers let out by AI orders, and how far each delivery drove. */
    public static int unloaded;
    public double drove;

    protected Transport(EntityType<? extends Transport> type, Level level) {
        super(type, level);
        java.util.Arrays.fill(seat, -1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DATA_SEATS, "");
    }

    // ------------------------------------------------------------------ geometry (heading only; the climb tilt is small)
    /** Seated feet position of a seat in mesh space (+x right, +y up, -z front, y 0 = ground). */
    public abstract double[] seatMesh(int s);
    /** Which way a seat faces in mesh yaw (degrees, 0 = forward, +90 = toward +x, the right). */
    public abstract float seatYaw(int s);

    /**
     * Spec 07B: the transports are drawn and sized 1.2 bigger than in phase 8 (roomier beds, benches and gun ring); mesh
     * units stay the phase 8 ones and turn into blocks here.
     */
    public static final double SCALE = 1.2;
    /** Height of a sitting rider's seat above his feet: kept the same in blocks when the body grows (hips stay on the seat). */
    static final double SIT = 0.5;

    @Override public double meshScale() { return SCALE; }

    public Vec3 meshToWorld(double mx, double my, double mz) {
        return position().add(new Vec3(-mx * SCALE, my * SCALE, -mz * SCALE).yRot(-getYRot() * Mth.DEG_TO_RAD));
    }

    /** A seat's feet in the world: a sitting rider's feet sit SIT below the grown seat (a standing gunner: as the mesh says). */
    public Vec3 seatWorld(int s) {
        double[] m = seatMesh(s);
        Vec3 w = meshToWorld(m[0], m[1], m[2]);
        return isGunnerSeat(s) ? w : w.add(0, (SCALE - 1) * SIT, 0);
    }

    public Vec3 meshDir(double mx, double my, double mz) {
        return new Vec3(-mx, my, -mz).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    /** A world point in mesh space. */
    public double[] worldToMesh(Vec3 w) {
        Vec3 v = w.subtract(position()).yRot(getYRot() * Mth.DEG_TO_RAD);
        return new double[]{-v.x / SCALE, v.y / SCALE, -v.z / SCALE};
    }

    // ------------------------------------------------------------------ seats
    public int seatOf(Entity e) {
        if (e == null) return -1;
        int id = e.getId();
        for (int i = 0; i < seat.length; i++) if (seat[i] == id) return i;
        return -1;
    }

    public Entity occupant(int s) {
        if (s < 0 || s >= seat.length || seat[s] < 0) return null;
        // phase 11E: from the rider list, not the world (a saved vehicle's riders are aboard before the world knows them)
        for (Entity e : getPassengers()) if (e.getId() == seat[s]) return e;
        return null;
    }

    public boolean free(int s) { return s >= 0 && s < seats() && occupant(s) == null; }

    // ---- spec 07B: any free seat by right-click (Machine.pickSeat), B to swap, safe exits (Machine.safeExit) ----
    @Override public int seatNumberOf(Entity e) { return seatOf(e); }
    @Override public boolean seatIsFree(int s) { return free(s); }
    @Override public double[] seatPointMesh(int s) { return s >= 0 && s < seats() ? seatMesh(s) : null; }
    @Override public boolean takeSeat(Entity e, int s) { return board(e, s); }
    @Override public Entity driverOccupant() { return occupant(0); }
    @Override
    public boolean moveSeat(Entity e, int s) {
        int old = seatOf(e);
        if (old < 0 || old == s || !free(s)) return false;
        seat[old] = -1;
        seat[s] = e.getId();
        syncSeats();
        return true;
    }

    /** Which seat a newcomer gets (server), -1 = none. */
    public abstract int seatFor(Entity e);

    /** Puts this entity in a chosen seat (server): -1 lets the machine choose. */
    public boolean board(Entity e, int s) {
        if (s >= 0 && !free(s)) return false;
        pendingSeat = s;
        boolean ok = e.startRiding(this);
        pendingSeat = -1;
        return ok;
    }

    @Override
    protected boolean canAddPassenger(Entity e) {
        if (level().isClientSide()) return true;
        if (pendingSeat >= 0) return free(pendingSeat);
        return seatFor(e) >= 0;
    }

    @Override
    protected void addPassenger(Entity e) {
        super.addPassenger(e);
        if (level().isClientSide()) return;
        int s = pendingSeat >= 0 ? pendingSeat : seatFor(e);
        if (s < 0) for (int i = 0; i < seats(); i++) if (free(i) || seat[i] == e.getId()) { s = i; break; }
        if (s >= 0) { seat[s] = e.getId(); syncSeats(); }
    }

    @Override
    protected void removePassenger(Entity e) {
        super.removePassenger(e);
        if (level().isClientSide()) return;
        int s = seatOf(e);
        // phase 14 (war run 10: 8 of 9 transports reached the front empty): who leaves a transport on the way, and why
        if (e instanceof Soldier && ethan.warmachines.War.active() && outLogs < 12) {
            outLogs++;
            StringBuilder why = new StringBuilder();
            int k = 0;
            StackTraceElement[] st = new Throwable().getStackTrace();
            boolean planned = false;
            for (StackTraceElement f : st) if (f.getMethodName().equals("unload") || f.getMethodName().equals("dismount")) planned = true;
            if (planned) outLogs--;
            else for (StackTraceElement f : st) {
                String c = f.getClassName();
                if (c.contains("Transport") && f.getMethodName().equals("removePassenger")) continue;
                if (k++ > 0) why.append(" < ");
                why.append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(f.getMethodName()).append(':').append(f.getLineNumber());
                if (k >= 6) break;
            }
            if (!planned) System.out.println("[war] a soldier leaves a " + getType().toShortString() + " at " + blockPosition().toShortString() + " (seat " + s + ", alive " + e.isAlive() + "): " + why);
        }
        if (s >= 0) { seat[s] = -1; syncSeats(); }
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

    /** The first free seat among these, or -1. */
    protected int firstFree(int... seats) {
        for (int s : seats) if (free(s)) return s;
        return -1;
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        int s = seatOf(passenger);
        if (s < 0) { super.positionRider(passenger, move); return; }
        Vec3 w = seatWorld(s);
        move.accept(passenger, w.x, w.y, w.z);
        if (!(passenger instanceof Player) && passenger instanceof LivingEntity le) faceSeat(le, s);
    }

    /** A non-player rider faces his seat's way (the head may turn 70 degrees). */
    protected void faceSeat(LivingEntity le, int s) {
        float yaw = getYRot() + seatYaw(s);
        le.setYRot(yaw); le.setYBodyRot(yaw);
        float d = Mth.wrapDegrees(le.getYHeadRot() - yaw);
        le.setYHeadRot(yaw + Mth.clamp(d, -70f, 70f));
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        int s = seatOf(passenger);
        if (s < 0) return super.getPassengerRidingPosition(passenger);
        return seatWorld(s).add(0, 0.62, 0);
    }

    /** The body's length in mesh units (where riders get out behind it). */
    protected abstract double bodyLength();

    @Override protected double exitHalfLength() { return bodyLength() * SCALE / 2 + 1.0; }

    /**
     * Spec 07B: the crosshair finds the machine over its whole length (the box is square and shorter than the body), so a
     * right-click at the driver's door or the back of the bed reaches it and picks the seat there (client/SeatPick).
     */
    @Override public double[] pickBody() { return new double[]{getBbWidth() / 2, getBbHeight(), bodyLength() * SCALE / 2, bodyLength() * SCALE / 2}; }

    // ------------------------------------------------------------------ riders
    public List<Soldier> soldiersAboard() {
        List<Soldier> l = new ArrayList<>();
        for (Entity e : getPassengers()) if (e instanceof Soldier so && so.isAlive()) l.add(so);
        return l;
    }

    /** Puts these soldiers in free seats (server; never the driver's seat unless that is the only one left for them). */
    public int load(List<Soldier> troops) {
        int n = 0;
        for (Soldier so : troops) if (so.isAlive() && so.getVehicle() == null && board(so, -1)) n++;
        return n;
    }

    // ------------------------------------------------------------------ the AI drive order
    /**
     * Drive to stopAt by itself (only while no player drives), stop there, let every soldier out and send them on to
     * sendTo (ADVANCE). Null stopAt cancels.
     */
    public void deliver(Vec3 stopAt, Vec3 sendTo) {
        this.stopAt = stopAt;
        this.sendTo = sendTo;
        this.drove = 0;
        this.lastPos = position();
        this.stuckTicks = 0;
    }

    public boolean delivering() { return stopAt != null; }

    /** Let every soldier out now and send them on (ADVANCE to sendTo, or GUARD where they stand). */
    private static int outLogs;

    public int unload(Vec3 sendTo) {
        int n = 0;
        int k = 0;
        for (Soldier so : soldiersAboard()) {
            if (isGunnerSeat(seatOf(so))) continue;   // a gunner stays at his gun
            if (seatOf(so) == 0) continue;   // phase 14: the driver stays at the wheel (the machine drives on with the army)
            so.stopRiding();
            // spread them a little behind the machine so they do not stand in one block
            Vec3 p = so.position().add(meshDir((k % 3 - 1) * 1.1, 0, (k / 3) * 0.9));
            if (level().noCollision(so, so.getBoundingBox().move(p.subtract(so.position())))) so.setPos(p);
            k++;
            if (sendTo != null) so.advance(sendTo.add((k % 5 - 2) * 2.0, 0, (k / 5) * 2.0));
            else { so.setHome(so.blockPosition()); so.setMode(Soldier.Mode.GUARD); }
            n++;
        }
        unloaded += n;
        return n;
    }

    /**
     * Phase 14 (war run 11: one catapult boulder killed a whole truck's squad, 12 men, and a trebuchet stone the five in a
     * troop Humvee; the trucks that carried men never got them to the front): inside a troop carrier (any seat but the roof
     * gun) nothing from outside gets through while it stands; when it is destroyed they get out alive.
     */
    public boolean shelters(Entity rider, net.minecraft.world.damagesource.DamageSource source) {
        if (!isAlive() || rider.getVehicle() != this || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        int s = seatOf(rider);
        if (s < 0 || isGunnerSeat(s)) return false;
        Entity from = source.getEntity();
        if (from != null && from.getRootVehicle() == this) return false;   // (nobody aboard hurts another; the side rule keeps that off anyway)
        sheltered++;
        return true;
    }

    /** Self-test / log: hits kept off the men inside. */
    public static int sheltered;

    /** A seat whose rider stays aboard on unload (the gun Humvee's gunner). */
    protected boolean isGunnerSeat(int s) { return false; }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel sl && stopAt != null) {
            long t0 = System.nanoTime();
            driveTick(sl);
            PerfStats.SERVER.add("transport", t0);
        }
    }

    private void driveTick(ServerLevel sl) {
        if (getControllingPassenger() != null) return;   // a player drives: the order waits
        Vec3 here = position();
        if (lastPos != null) drove += here.subtract(lastPos).horizontalDistance();
        lastPos = here;
        Vec3 to = stopAt.subtract(here);
        double d = to.horizontalDistance();
        if (d < 3.5) {
            autopilotStop();
            setDeltaMovement(getDeltaMovement().multiply(0.3, 1, 0.3));
            if (getDeltaMovement().horizontalDistance() < 0.08) {
                Vec3 s = sendTo;
                stopAt = null;
                sendTo = null;
                unload(s);
            }
            return;
        }
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        float thr = d < 12 ? 0.35f : 1f;
        autopilot(yaw, thr);
    }

    // ------------------------------------------------------------------ helpers for subclasses
    protected static double[] v(double x, double y, double z) { return new double[]{x, y, z}; }

    /** Self-test: every transport nearby. */
    public static List<Transport> near(ServerLevel l, Vec3 at, double r) {
        return l.getEntitiesOfClass(Transport.class, new AABB(at, at).inflate(r));
    }

    /** Packs to its item like any machine (punch twice, or Shift+use when empty). */
    public ItemStack packed() { return new ItemStack(dropItem()); }
}
