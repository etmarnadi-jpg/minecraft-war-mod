package ethan.warmachines.client;

import ethan.warmachines.Inside;
import ethan.warmachines.InsideTankPayload;
import ethan.warmachines.PerfStats;
import ethan.warmachines.TankBayPayload;
import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.Tank;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Walking inside the big tank (SPEC-04B), the player's own game. The tank carries him: every tick, after the game has
 * moved him by his own keys, his new spot is read in the tank's frame as it was LAST tick (that is how far he walked
 * inside it), kept inside the walls, on the floor, out of the furniture and under the ceiling, and put back into the
 * world with the tank's frame as it is NOW. So he stands still in a moving, turning, climbing tank, and walks in it as on
 * the ground; the server follows his reports (no "moved wrongly": he has no block collision while inside, on both sides).
 *
 * <p>He gets in by walking up the lowered ramp (or the server puts him in: right-click from outside, standing up from a
 * seat) and out by walking off the end of the lowered ramp. Nothing here allocates per tick.
 */
public final class InsideTank {
    private InsideTank() {}

    private static BigTank tank;
    /** Where he stands in the tank (mesh space), and the tank's pose last tick. */
    private static double lx, ly, lz;
    private static double px, py, pz;
    private static float pyaw, ptilt;
    private static boolean confirmed, onFloor;
    private static int waitTicks, undockCooldown, leftAt = -100, ticks;
    private static final double[] TMP = new double[3];

    /** Self-test: ticks carried, walks in by the ramp, walks out, moves stopped by a wall or furniture, carry cost. */
    public static int carried, rampIns, rampOuts, blockedMoves, orders, undocks, jumpsKept;
    public static long nanos;
    /** Self-test: the last local spot (mesh) after the carry. */
    public static volatile double lastX, lastY, lastZ;

    /** The big tank the local player walks in, or null. */
    public static BigTank tank() { return tank; }

    /** Where he stands inside (mesh space), or null. */
    public static double[] local() { return tank == null ? null : new double[]{lx, ly, lz}; }

    public static void init() {
        Inside.clientInside = p -> tank != null && p == Minecraft.getInstance().player;
        ClientPlayNetworking.registerGlobalReceiver(InsideTankPayload.TYPE, (payload, context) -> onServer(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> tank = null);
        ClientTickEvents.END_CLIENT_TICK.register(InsideTank::tick);
    }

    /** Self-test only: stands the local player at this spot of the tank he walks in (mesh), as if he had walked there. */
    public static void testPlace(double x, double y, double z) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (tank == null || p == null) return;
        lx = x; ly = y; lz = z;
        snapshot(tank);
        BigTank.toWorld(tank.getX(), tank.getY(), tank.getZ(), tank.getYRot(), tank.tilt, lx, ly, lz, TMP);
        p.setPos(TMP[0], TMP[1], TMP[2]);
        p.setDeltaMovement(0, 0, 0);
        onFloor = true;
    }

    /** B while walking inside: the driver drives where you look (again: stops). */
    public static void driveOrder() {
        if (tank == null) return;
        ClientPlayNetworking.send(new TankBayPayload(TankBayPayload.DRIVE_ORDER, tank.getId()));
        orders++;
    }

    /** A message about a tank this game has not been told of yet (it was just made): tried again for 2 s. */
    private static InsideTankPayload pending;
    private static int pendingTicks;

    private static void onServer(InsideTankPayload msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        pending = null;
        if (msg.tank() < 0) { tank = null; return; }
        if (!(mc.level.getEntity(msg.tank()) instanceof BigTank t)) { pending = msg; pendingTicks = 40; return; }
        if (tank == t) { confirmed = true; return; }   // he walked in by the ramp: his game already carries him
        start(t, msg.x(), msg.y(), msg.z());
        confirmed = true;
        // the server put him there (a teleport is on its way); stand there now so the first carry starts right
        BigTank.toWorld(t.getX(), t.getY(), t.getZ(), t.getYRot(), t.tilt, lx, ly, lz, TMP);
        mc.player.setPos(TMP[0], TMP[1], TMP[2]);
        mc.player.setDeltaMovement(0, 0, 0);
    }

    private static void start(BigTank t, double x, double y, double z) {
        tank = t;
        lx = x; ly = y; lz = z;
        snapshot(t);
        confirmed = false;
        waitTicks = 0;
        onFloor = true;
    }

    private static void snapshot(BigTank t) {
        px = t.getX(); py = t.getY(); pz = t.getZ();
        pyaw = t.getYRot(); ptilt = t.tilt;
    }

    private static void tick(Minecraft mc) {
        ticks++;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) { tank = null; return; }
        if (pending != null && --pendingTicks >= 0) {
            InsideTankPayload m = pending;
            if (mc.level.getEntity(m.tank()) instanceof BigTank) onServer(m);
        } else pending = null;
        long t0 = System.nanoTime();
        try {
            undockFromBay(mc, p);
            if (tank == null) { tryEnter(p); return; }
            BigTank t = tank;
            if (t.isRemoved() || !t.isAlive() || p.isPassenger() || p.isSpectator()) { tank = null; return; }
            if (!confirmed && ++waitTicks > 20) { tank = null; return; }   // the server did not take him in
            carry(p, t);
        } finally {
            if (tank != null) PerfStats.CLIENT.add("bigtank-carry", t0);
            nanos += System.nanoTime() - t0;
        }
    }

    /** Walked up the lowered ramp of a big tank: he is inside now (the server is told and checks it). */
    private static void tryEnter(LocalPlayer p) {
        if (p.isPassenger() || p.isSpectator() || (p.tickCount & 1) != 0 || ticks - leftAt < 20) return;
        for (BigTank t : p.level().getEntitiesOfClass(BigTank.class, p.getBoundingBox().inflate(22))) {
            if (!t.rampDown() || !t.isAlive()) continue;
            BigTank.toMesh(t.getX(), t.getY(), t.getZ(), t.getYRot(), t.tilt, p.getX(), p.getY(), p.getZ(), TMP);
            double x = TMP[0], y = TMP[1], z = TMP[2];
            // on the ramp itself (he leaves past RAMP_END_Z - 0.25: the gap between keeps a step off the end from counting as a step in)
            if (Math.abs(x) > BigTank.BAY_X - 0.35 || z < BigTank.HINGE_Z - 0.3 || z > BigTank.RAMP_END_Z - 0.5) continue;
            double fl = z >= BigTank.HINGE_Z ? BigTank.rampY(Math.min(z, BigTank.RAMP_END_Z)) : BigTank.BAY_Y;
            if (Double.isNaN(fl) || y < fl - 0.7 || y > fl + 1.2) continue;
            start(t, x, Math.max(y, fl), z);
            ClientPlayNetworking.send(new TankBayPayload(TankBayPayload.ENTER, t.getId()));
            rampIns++;
            return;
        }
    }

    /** The floor at a spot for him, or NaN if he cannot stand there (walls, furniture, a docked small tank). */
    private static double floor(BigTank t, double x, double z, boolean ramp) {
        double f = BigTank.floorAt(x, z, ramp);
        if (Double.isNaN(f)) return f;
        if (f < BigTank.DECK_Y - 0.5 && t.dockedAt(x, z, 0.3)) return Double.NaN;
        return f;
    }

    private static void carry(LocalPlayer p, BigTank t) {
        boolean ramp = t.rampDown();
        // how far he walked this tick, in the tank's frame as it was
        BigTank.toMesh(px, py, pz, pyaw, ptilt, p.getX(), p.getY(), p.getZ(), TMP);
        double nx = TMP[0], ny = TMP[1], nz = TMP[2];
        // a jump of more than a block in one tick is not a step: the server put him back where it last saw him (its copy
        // of the tank runs a few ticks ahead of this one). He stays where he stands in the tank.
        if (Math.abs(nx - lx) > 1.0 || Math.abs(nz - lz) > 1.0 || Math.abs(ny - ly) > 1.5) { nx = lx; ny = ly; nz = lz; jumpsKept++; }
        // the ramp rising under him: into the bay
        if (!ramp && lz > BigTank.HINGE_Z - 0.35) { lz = BigTank.HINGE_Z - 0.35; ly = BigTank.BAY_Y; }
        // off the end of the lowered ramp (or off its side near the bottom): out on the ground
        if (ramp && (nz > BigTank.RAMP_END_Z - 0.25 || nz > BigTank.HINGE_Z + 1.6 && Math.abs(nx) > BigTank.BAY_X - 0.25)) {
            leave(p, t);
            return;
        }
        double f0 = floor(t, lx, lz, ramp);
        if (Double.isNaN(f0)) f0 = ly;
        double x = nx, z = nz;
        double f = floor(t, x, z, ramp);
        if (Double.isNaN(f) || Math.abs(f - f0) > 0.6) {
            // slide along what stopped him: x alone, then z alone
            double fx = floor(t, nx, lz, ramp), fz = floor(t, lx, nz, ramp);
            if (!Double.isNaN(fx) && Math.abs(fx - f0) <= 0.6) { x = nx; z = lz; f = fx; }
            else if (!Double.isNaN(fz) && Math.abs(fz - f0) <= 0.6) { x = lx; z = nz; f = fz; }
            else { x = lx; z = lz; f = f0; }
            blockedMoves++;
        }
        double y = ny;
        Vec3 v = p.getDeltaMovement();
        double vy = v.y;
        boolean floorNow;
        if (y <= f || onFloor && vy <= 0 && y - f < 0.4) {
            // on the floor (walking down stairs and the ramp he stays on them)
            y = f;
            vy = 0;
            floorNow = true;
        } else floorNow = false;
        double ceil = BigTank.CEIL_Y - 1.85;
        if (y > ceil) { y = ceil; if (vy > 0) vy = 0; }
        lx = x; ly = y; lz = z;
        // and back into the world with the tank's frame as it is now
        BigTank.toWorld(t.getX(), t.getY(), t.getZ(), t.getYRot(), t.tilt, lx, ly, lz, TMP);
        p.setPos(TMP[0], TMP[1], TMP[2]);
        p.setDeltaMovement(v.x, vy, v.z);
        p.setOnGround(floorNow);
        p.resetFallDistance();
        onFloor = floorNow;
        // he turns with the tank
        float dyaw = net.minecraft.util.Mth.wrapDegrees(t.getYRot() - pyaw);
        if (dyaw != 0f) p.setYRot(p.getYRot() + dyaw);
        snapshot(t);
        lastX = lx; lastY = ly; lastZ = lz;
        carried++;
    }

    private static void leave(LocalPlayer p, BigTank t) {
        ClientPlayNetworking.send(new TankBayPayload(TankBayPayload.LEAVE, t.getId()));
        tank = null;
        leftAt = ticks;
        // he keeps the tank's speed as he steps off
        Vec3 tv = t.getDeltaMovement();
        p.setDeltaMovement(p.getDeltaMovement().add(tv.x, 0, tv.z));
        p.resetFallDistance();
        rampOuts++;
    }

    /** Driving a docked small tank: pressing forward rolls it out of its slot (the server lowers the ramp). */
    private static void undockFromBay(Minecraft mc, LocalPlayer p) {
        if (undockCooldown > 0) undockCooldown--;
        if (!(p.getVehicle() instanceof Tank small) || !(small.getVehicle() instanceof BigTank big) || small.getControllingPassenger() != p) return;
        if (mc.gui.screen() != null || !mc.options.keyUp.isDown() || undockCooldown > 0) return;
        ClientPlayNetworking.send(new TankBayPayload(TankBayPayload.UNDOCK, big.getId()));
        undockCooldown = 10;
        undocks++;
    }
}
