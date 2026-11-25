package ethan.bctest;

import ethan.warmachines.Inside;
import ethan.warmachines.ModEntities;
import ethan.warmachines.ModItems;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Shooting;
import ethan.warmachines.Weapons;
import ethan.warmachines.client.BigTankMesh;
import ethan.warmachines.client.InsideTank;
import ethan.warmachines.client.JetMesh;
import ethan.warmachines.client.SoldierRenderState;
import ethan.warmachines.client.TankCrewPose;
import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.Machine;
import ethan.warmachines.entity.Soldier;
import ethan.warmachines.entity.Tank;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * War phase 8C (SPEC-04B): the walk-in big tank. T-W1 walk in by the ramp and stand while it drives 40+ blocks with
 * a 90 degree turn and a 3-block climb; T-W2 walls, ceiling, out by the ramp; T-W3 nothing hurts inside, healing,
 * medical corner, ammunition rack; T-W4 the crew fights (machine gunners, the turret gunner follows, the loader loads
 * each shot, the driver's levers); T-W5 the two small tanks out and back (AI and player-driven); T-W6 the tank
 * destroyed with the player inside; 1a the glass (360 pictures on real ground, colour through the glass, armour share);
 * T-W8 pictures; T-W9 the carry cost. Pictures phase8c-*.png (testrun/screenshots).
 */
public final class BigTankWalkTests {
    private BigTankWalkTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static String f2(double d) { return String.format(Locale.ROOT, "%.2f", d); }
    static String f1(double d) { return String.format(Locale.ROOT, "%.1f", d); }
    static String pc(double d) { return String.format(Locale.ROOT, "%.1f%%", d * 100); }

    private static int step = 0, t = 0, wi = 0;
    private static BlockPos o;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    /** The server's big tank of the current check. */
    private static volatile BigTank sv;
    private static volatile Tank smallA, smallB;
    private static final List<Entity> made = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<String> pics = new ArrayList<>();
    private static final double D = BigTank.DECK_Y;

    static Vec3 at(double x, double y, double z) { return new Vec3(o.getX() + 0.5 + x, o.getY() + y, o.getZ() + 0.5 + z); }

    /** Runs one tick of the checks; true when all are done. */
    public static boolean tick(Minecraft mc, BlockPos va) {
        t++;
        if (o == null) o = va.offset(0, 4, 0);
        try {
            switch (step) {
                case 0 -> { if (setup(mc)) next(); }
                case 1 -> { if (enterByRamp(mc)) next(); }
                case 2 -> { if (drive(mc)) next(); }
                case 3 -> { if (walls(mc)) next(); }
                case 4 -> { if (walkOut(mc)) next(); }
                case 5 -> { if (safety(mc)) next(); }
                case 6 -> { if (medical(mc)) next(); }
                case 7 -> { if (crewFight(mc)) next(); }
                case 8 -> { if (loader(mc)) next(); }
                case 9 -> { if (stations(mc)) next(); }
                case 10 -> { if (outside(mc)) next(); }
                case 11 -> { if (bay(mc)) next(); }
                case 12 -> { if (playerSmall(mc)) next(); }
                case 13 -> { if (landscape(mc)) next(); }
                case 14 -> { if (meshBand(mc)) next(); }
                case 15 -> { if (wreck(mc)) next(); }
                case 16 -> { if (perf(mc)) next(); }
                default -> { finish(mc); return true; }
            }
        } catch (RuntimeException e) {
            log("FAIL T-W step " + step + " threw " + e);
            e.printStackTrace();
            next();
        }
        return false;
    }

    private static void next() {
        Minecraft mc = Minecraft.getInstance();
        keysOff(mc);
        JetViewTests.hideHud(mc, false);
        step++; t = 0; wi = 0; wiSeen = -1;
    }

    static void keysOff(Minecraft mc) {
        mc.options.keyUp.setDown(false); mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false); mc.options.keyRight.setDown(false);
        mc.options.keyJump.setDown(false); mc.options.keySprint.setDown(false);
        mc.options.keyAttack.setDown(false); mc.options.keyUse.setDown(false);
    }

    // ------------------------------------------------------------------ helpers
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }

    static void fill(ServerLevel l, BlockPos b, int x0, int x1, int y0, int y1, int z0, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) l.setBlock(b.offset(x, y, z), s, 2);
    }

    static void clear(ServerLevel l, BlockPos c) {
        AABB box = new AABB(c).inflate(170, 60, 170);
        for (Entity e : l.getEntities((Entity) null, box, e -> e instanceof Machine || e instanceof Soldier || e instanceof net.minecraft.world.entity.monster.Monster
                || e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof net.minecraft.world.entity.projectile.Projectile)) {
            for (Entity p : new ArrayList<>(e.getPassengers())) if (!(p instanceof ServerPlayer)) p.stopRiding();
            if (e.getVehicle() != null) e.stopRiding();
            e.discard();
        }
        made.clear();
    }

    /** The client's copy of the server tank. */
    static BigTank ct(Minecraft mc) {
        BigTank s = sv;
        return s == null || mc.level == null ? null : mc.level.getEntity(s.getId()) instanceof BigTank b ? b : null;
    }

    static void aim(Minecraft mc, Vec3 p) { if (mc.player != null) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, p); }

    /** Aims the local player at a mesh point of the client's tank. */
    static void aimMesh(Minecraft mc, double x, double y, double z) {
        BigTank c = ct(mc);
        if (c != null) aim(mc, c.meshToWorld(x, y, z));
    }

    private static long fr0;
    private static int held;

    /**
     * A picture when `now` (the caller's clock) reaches `at`, the HUD hidden, after 4 fresh frames. True = the caller
     * holds its clock this tick (waiting for frames).
     */
    static boolean pic(Minecraft mc, int now, int at, String name) {
        if (now == at - 4) { JetViewTests.hideHud(mc, true); fr0 = ethan.warmachines.client.SeatPick.calls; held = 0; }
        if (now == at && ethan.warmachines.client.SeatPick.calls - fr0 < 4 && held < 200) { held++; return true; }
        if (now == at) {
            JetViewTests.shot(mc, name);
            pics.add(name);
            Vec3 cp = mc.gameRenderer.mainCamera().position();
            BigTank c = ct(mc);
            String m = "";
            if (c != null) { Vec3 mm = c.worldToMesh(cp); m = ", camera in the tank's frame " + f2(mm.x) + "," + f2(mm.y) + "," + f2(mm.z); }
            log("dbg picture " + name + ": view " + mc.options.getCameraType() + ", yaw " + f1(mc.player.getYRot()) + ", pitch " + f1(mc.player.getXRot()) + m
                    + ", walking inside " + (InsideTank.tank() != null) + ", riding " + (mc.player.getVehicle() == null ? "-" : mc.player.getVehicle().getType().toShortString()));
        }
        if (now == at + 2) JetViewTests.hideHud(mc, false);
        return false;
    }

    private static int wiSeen = -1, wiSince, assists;

    /**
     * Walks the local player (inside) through mesh waypoints by holding forward; true when the last is reached. Stuck
     * 15 s on one waypoint (furniture in a straight line), he is stood on it and the help is counted and logged.
     */
    static boolean walkTo(Minecraft mc, double[][] pts) {
        BigTank c = ct(mc);
        double[] l = InsideTank.local();
        if (c == null || l == null) { mc.options.keyUp.setDown(false); return false; }
        while (wi < pts.length && Math.hypot(pts[wi][0] - l[0], pts[wi][1] - l[2]) < 0.4) wi++;
        if (wi != wiSeen) { wiSeen = wi; wiSince = t; }
        if (wi < pts.length && t - wiSince > 300) {
            assists++;
            log("dbg T-W walking: stuck 15 s at " + f2(l[0]) + "," + f2(l[2]) + " on the way to " + f2(pts[wi][0]) + "," + f2(pts[wi][1]) + ": stood there by the test (help " + assists + ")");
            double f = BigTank.floorAt(pts[wi][0], pts[wi][1], c.rampDown());
            if (!Double.isNaN(f)) InsideTank.testPlace(pts[wi][0], f, pts[wi][1]);
            wiSince = t;
            return false;
        }
        if (wi >= pts.length) { mc.options.keyUp.setDown(false); return true; }
        double dx = pts[wi][0] - l[0], dz = pts[wi][1] - l[2];
        mc.player.setYRot(c.meshYawToWorld(dx, dz));
        mc.player.setXRot(8f);
        mc.options.keyUp.setDown(true);
        return false;
    }

    /** Server: the player now walks inside the tank at mesh (x, y, z) (as the hatch does). */
    static void putInside(ServerPlayer np, BigTank tk, double x, double y, double z) {
        if (np.getVehicle() != null) np.stopRiding();
        np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        np.getAbilities().flying = false;
        np.onUpdateAbilities();
        Vec3 w = tk.meshToWorld(x, y, z);
        np.teleportTo(w.x, w.y, w.z);
        Inside.enter(np, tk, x, y, z);
    }

    /** Client: stands the player at a mesh spot of the tank he walks in (or asks the server to put him in). */
    static void placeInside(Minecraft mc, double x, double y, double z) {
        BigTank c = ct(mc);
        if (c != null && InsideTank.tank() == c) InsideTank.testPlace(x, y, z);
        else mc.getSingleplayerServer().execute(() -> putInside(gp(mc), sv, x, y, z));
    }

    /** A walkable deck spot about r from mesh (x, z), or null. */
    static double[] freeSpot(BigTank c, double x, double z, double r, double prefer) {
        for (int k = 0; k < 24; k++) {
            double a = prefer + Math.PI * 2 * (k % 2 == 0 ? k / 2 : -(k + 1) / 2) / 24.0;
            double px = x + Math.sin(a) * r, pz = z - Math.cos(a) * r;
            double f = BigTank.floorAt(px, pz, false);
            if (!Double.isNaN(f) && Math.abs(f - D) < 0.01 && !c.dockedAt(px, pz, 0.3)) return new double[]{px, pz};
        }
        return null;
    }

    static boolean inBlock(Minecraft mc) {
        var p = mc.player;
        return !mc.level.getBlockState(BlockPos.containing(p.getX(), p.getY() + 0.2, p.getZ())).getCollisionShape(mc.level, BlockPos.containing(p.getX(), p.getY() + 0.2, p.getZ())).isEmpty()
                || !mc.level.getBlockState(BlockPos.containing(p.getEyePosition())).getCollisionShape(mc.level, BlockPos.containing(p.getEyePosition())).isEmpty();
    }

    static BigTank makeTank(ServerLevel l, Vec3 p, boolean docked) {
        BigTank tk = ModEntities.BIG_TANK.create(l, EntitySpawnReason.COMMAND);
        tk.snapTo(p.x, p.y, p.z, -90f, 0f);   // nose east: mesh -z is world +x, mesh +x (right) is world +z
        l.addFreshEntity(tk);
        tk.crewUp();
        if (!docked) for (int i = 0; i < 2; i++) { Tank d = tk.docked(i); if (d != null) { d.stopRiding(); d.discard(); } }
        made.add(tk);
        return tk;
    }

    // ------------------------------------------------------------------ 0: the arena (a stone field with a 3-block plateau to the east)
    private static boolean setup(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (t == 1) server.execute(() -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            if (np.getVehicle() != null) np.stopRiding();
            Inside.leave(np, false);
            clear(l, o);
            if (ethan.warmachines.Doom.isDoom(np)) { ethan.warmachines.Doom.deactivate(np, false); log("dbg T-W the Mask of Doom was on: off for these checks"); }
            fill(l, o, -55, 95, -1, -1, -50, 50, STONE);
            fill(l, o, -55, 95, 0, 16, -50, 50, AIR);
            fill(l, o, 18, 95, 0, 2, -50, 50, STONE);
            for (int x = -50; x <= 90; x += 10) for (int z = -45; z <= 45; z += 15) l.setBlock(o.offset(x, x >= 18 ? 2 : -1, z), Blocks.RED_SANDSTONE.defaultBlockState(), 2);   // markers set into the floor (nothing to bump into)
            JetViewTests.cmd(mc, "time set 6000");
            JetViewTests.cmd(mc, "weather clear");
            ethan.warmachines.War.setActive(false);
            np.setPermanentlyInvulnerable(true);
            np.getInventory().clearContent();
            np.setHealth(20f);
            BigTank tk = makeTank(l, at(0, 0, 0), false);
            sv = tk;
            Vec3 behind = tk.meshToWorld(0, 0, BigTank.RAMP_END_Z + 3.0);
            OpenTests.standAt(mc, behind, false);
            log("dbg T-W arena at " + o + ": a big tank with " + tk.getPassengers().size() + " crew (bay empty), the player behind its ramp");
        });
        if (t == 3) { PerfStats.CLIENT.flush(); server.execute(PerfStats.SERVER::flush); }
        return t >= 50;
    }

    // ------------------------------------------------------------------ 1: T-W1a in by the ramp, to the marked point on the deck
    private static int rampIns0, inAt;
    private static boolean enterByRamp(Minecraft mc) {
        BigTank c = ct(mc);
        if (t == 1) { rampIns0 = InsideTank.rampIns; inAt = -1; }
        if (c == null) { if (t > 100) { log("FAIL T-W1a: the client has no big tank"); return true; } return false; }
        if (InsideTank.tank() == null) {
            if (t % 60 == 0) {
                double[] m = new double[3];
                BigTank.toMesh(c.getX(), c.getY(), c.getZ(), c.getYRot(), c.tilt, mc.player.getX(), mc.player.getY(), mc.player.getZ(), m);
                log("dbg T-W1a t " + t + ": he is at mesh " + f2(m[0]) + "," + f2(m[1]) + "," + f2(m[2]) + " (ramp end z " + f2(BigTank.RAMP_END_Z) + "), ramp down " + c.rampDown()
                        + ", tank yaw " + f1(c.getYRot()) + ", his yaw " + f1(mc.player.getYRot()) + ", speed " + f2(mc.player.getDeltaMovement().horizontalDistance()) + ", screen " + mc.gui.screen()
                        + ", mode " + (mc.gameMode == null ? "?" : mc.gameMode.getPlayerMode()) + ", passenger " + mc.player.isPassenger());
            }
            mc.player.setYRot(c.meshYawToWorld(0, -1));
            mc.player.setXRot(10f);
            mc.options.keyUp.setDown(c.rampDown());
        } else {
            if (inAt < 0) { inAt = t; log("dbg T-W1a: inside at tick " + t + " (the ramp was down: " + c.rampDown() + ")"); }
            if (walkTo(mc, new double[][]{{0, 6.0}, {0, 2.0}, {0, -0.9}})) {
                double[] l = InsideTank.local();
                boolean ok = InsideTank.rampIns > rampIns0 && l != null && Math.abs(l[1] - D) < 0.05;
                final int tt = t;
                mc.getSingleplayerServer().execute(() -> {
                    boolean srv = Inside.serverTank(gp(mc)) == sv;
                    log((ok && srv ? "PASS" : "FAIL") + " T-W1a: he walked up the lowered ramp into the bay (inside after " + inAt + " ticks), down the bay and up the stairs onto the deck in "
                            + tt + " ticks; he stands at the marked point " + (l == null ? "?" : f2(l[0]) + "," + f2(l[1]) + "," + f2(l[2])) + " (deck " + D + "), the server has him inside " + srv);
                });
                return true;
            }
        }
        if (t > 900) { log("FAIL T-W1a: not on the deck after 45 s (inside " + (InsideTank.tank() != null) + ", ramp down " + c.rampDown() + ")"); return true; }
        return false;
    }

    // ------------------------------------------------------------------ 2: T-W1 he stands while the AI driver drives 3 legs
    private static volatile int leg;
    private static double[] start;
    private static double drift, path, yaw0, prevYaw, lastX, lastZ, minY, maxY, levR, levL, maxTilt;
    private static int lost, inBlocks, outside, turnTicksR, turnTicksL;
    private static final double[][] LEGS = {{34, 0}, {34, 26}, {70, 26}};

    private static boolean drive(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        BigTank c = ct(mc);
        if (c == null) return true;
        if (t == 1) {
            start = InsideTank.local();
            drift = 0; path = 0; lost = 0; inBlocks = 0; outside = 0; levR = 0; levL = 0; turnTicksR = 0; turnTicksL = 0; maxTilt = 0;
            yaw0 = prevYaw = c.getYRot(); lastX = c.getX(); lastZ = c.getZ(); minY = maxY = c.getY() - o.getY();
            leg = 0;
            server.execute(() -> sv.orderDrive(at(LEGS[0][0], 3, LEGS[0][1])));
            log("dbg T-W1 drive: start spot " + (start == null ? "?" : f2(start[0]) + "," + f2(start[1]) + "," + f2(start[2])));
        }
        if (start == null) { log("FAIL T-W1: he is not inside at the start"); return true; }
        // look out of the right side while it drives (a picture of the deck and the landscape going by)
        mc.player.setYRot(c.meshYawToWorld(0.8, -1)); mc.player.setXRot(12f);
        if (pic(mc, t, 120, "phase8c-inside_driving.png")) t--;
        double[] l = InsideTank.local();
        if (l == null || InsideTank.tank() == null) lost++;
        else {
            drift = Math.max(drift, Math.sqrt((l[0] - start[0]) * (l[0] - start[0]) + (l[1] - start[1]) * (l[1] - start[1]) + (l[2] - start[2]) * (l[2] - start[2])));
            Vec3 m = c.worldToMesh(mc.player.position());
            if (Math.abs(m.x) > BigTank.GLASS_X || m.z < BigTank.GLASS_FRONT || m.z > BigTank.HINGE_Z || m.y < -0.6 || m.y > BigTank.CEIL_Y) outside++;
            if (inBlock(mc)) inBlocks++;
        }
        path += Math.hypot(c.getX() - lastX, c.getZ() - lastZ);
        lastX = c.getX(); lastZ = c.getZ();
        minY = Math.min(minY, c.getY() - o.getY()); maxY = Math.max(maxY, c.getY() - o.getY());
        maxTilt = Math.max(maxTilt, c.tilt);
        float dy = Mth.wrapDegrees(c.getYRot() - (float) prevYaw);
        prevYaw = c.getYRot();
        float diff = c.leverL - c.leverR;
        if (dy > 0.8f) { levR = Math.max(levR, diff); turnTicksR++; }
        if (dy < -0.8f) { levL = Math.min(levL, diff); turnTicksL++; }
        if (t % 5 == 0) server.execute(() -> {
            if (sv.driveTarget() == null && leg < LEGS.length) {
                leg++;
                if (leg < LEGS.length) sv.orderDrive(at(LEGS[leg][0], 3, LEGS[leg][1]));
            }
        });
        if (t % 40 == 0) log("dbg T-W1 t=" + t + " leg " + leg + " tank at " + f1(c.getX() - o.getX()) + "," + f1(c.getY() - o.getY()) + "," + f1(c.getZ() - o.getZ()) + " yaw " + f1(c.getYRot())
                + " tilt " + f1(c.tilt) + ", his spot " + (l == null ? "-" : f2(l[0]) + "," + f2(l[1]) + "," + f2(l[2])) + ", levers " + f2(c.leverL) + "/" + f2(c.leverR));
        if (leg >= LEGS.length || t > 1600) {
            double turned = Mth.wrapDegrees(c.getYRot() - (float) yaw0);
            boolean ok = leg >= LEGS.length && drift < 0.3 && lost == 0 && inBlocks == 0 && outside == 0 && path >= 40 && maxY - minY >= 2.9;
            log((ok ? "PASS" : "FAIL") + " T-W1: he stood still on the deck while the AI driver drove " + f1(path) + " blocks (3 legs: east, a right turn south, a left turn east; want 40+),"
                    + " climbing " + f1(maxY - minY) + " blocks onto the plateau (want 3; most tilt " + f1(maxTilt) + " deg): his spot in the tank moved at most " + f2(drift)
                    + " (want under 0.3), " + lost + " ticks not inside, " + inBlocks + " ticks in a block, " + outside + " ticks outside the walls; net turn " + f1(turned) + " deg, " + (t) + " ticks");
            boolean ok2 = turnTicksR > 5 && turnTicksL > 5 && levR > 0.2 && levL < -0.2;
            log((ok2 ? "PASS" : "FAIL") + " T-W4b levers: turning right the left lever is ahead of the right one by up to " + f2(levR) + " (" + turnTicksR + " ticks), turning left by "
                    + f2(levL) + " (" + turnTicksL + " ticks) (want over 0.2 one way and under -0.2 the other: the driver's levers follow the steering)");
            server.execute(() -> {
                double[] sl = Inside.local(gp(mc));
                double[] cl = InsideTank.local();
                log("dbg T-W1 the server's idea of his spot " + (sl == null ? "none" : f2(sl[0]) + "," + f2(sl[1]) + "," + f2(sl[2])) + " vs his game's " + (cl == null ? "none" : f2(cl[0]) + "," + f2(cl[1]) + "," + f2(cl[2]))
                        + "; the server carried him " + Inside.mirrored + " times, his game kept his spot over " + InsideTank.jumpsKept + " jumps");
                sv.orderDrive(null);
            });
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 3: T-W2a he walks into the walls and jumps: he never leaves the inside
    private static int blocked0, wallOut, wallBlock;
    private static double maxHead;
    private static final double[][] DIRS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {-1, -0.3}, {0.7, -0.7}};

    private static boolean walls(Minecraft mc) {
        BigTank c = ct(mc);
        if (c == null || InsideTank.tank() == null) { log("FAIL T-W2a: not inside the tank"); return true; }
        if (t == 1) { blocked0 = InsideTank.blockedMoves; wallOut = 0; wallBlock = 0; maxHead = 0; }
        int k = (t - 1) / 90;
        double[] l = InsideTank.local();
        if (l != null) {
            if (Math.abs(l[0]) > BigTank.GLASS_X - 0.3 || l[2] < BigTank.GLASS_FRONT + 0.3 || l[2] > BigTank.HINGE_Z || l[1] < BigTank.BAY_Y - 0.01 || l[1] + 1.8 > BigTank.CEIL_Y + 0.01) wallOut++;
            if (inBlock(mc)) wallBlock++;
            maxHead = Math.max(maxHead, l[1] + 1.8);
        }
        if (k < DIRS.length) {
            mc.player.setYRot(c.meshYawToWorld(DIRS[k][0], DIRS[k][1])); mc.player.setXRot(5f);
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(k == 1);
            if ((t - 1) % 90 == 89) log("dbg T-W2a walk " + k + " toward " + DIRS[k][0] + "," + DIRS[k][1] + ": stopped at " + (l == null ? "-" : f2(l[0]) + "," + f2(l[1]) + "," + f2(l[2])));
            return false;
        }
        // jumping on the spot
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(true);
        if (t < DIRS.length * 90 + 60) return false;
        mc.options.keyJump.setDown(false);
        boolean ok = wallOut == 0 && wallBlock == 0 && InsideTank.blockedMoves > blocked0;
        log((ok ? "PASS" : "FAIL") + " T-W2a: he walked into the right wall, along the gallery to the back wall, at the edge of the pit, to the front past the ammunition rack, to the left side"
                + " and the front corner, and jumped: " + wallOut + " ticks outside the walls or through the ceiling, " + wallBlock + " ticks in a block (want 0 and 0), "
                + (InsideTank.blockedMoves - blocked0) + " steps stopped by a wall or furniture; his head went no higher than " + f2(maxHead) + " (ceiling " + BigTank.CEIL_Y + ")");
        return true;
    }

    // ------------------------------------------------------------------ 4: T-W2b he walks down into the bay and out by the ramp, unhurt
    private static int outs0, outAt;
    private static float hp0;

    private static boolean walkOut(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (t == 1) {
            outs0 = InsideTank.rampOuts; outAt = -1;
            server.execute(() -> { var np = gp(mc); np.setPermanentlyInvulnerable(false); np.setHealth(20f); hp0 = 20f; });
        }
        if (t < 3) return false;
        BigTank c = ct(mc);
        if (outAt < 0 && InsideTank.tank() == null && InsideTank.rampOuts > outs0) outAt = t;
        if (outAt < 0) {
            if (t == 3) { wi = 0; wiSeen = -1; }
            walkTo(mc, new double[][]{{4.0, -2.2}, {1.6, -0.9}, {1.6, 3.6}, {0, 8}, {0, 24}});
            if (t > 1000) { log("FAIL T-W2b: still inside after 50 s (ramp down " + (c != null && c.rampDown()) + ", spot " + java.util.Arrays.toString(InsideTank.local()) + ")"); return true; }
            return false;
        }
        mc.options.keyUp.setDown(t < outAt + 15);
        if (t < outAt + 40) return false;
        boolean ground = mc.player.onGround() && !inBlock(mc);
        if (!ground && t < outAt + 100) return false;   // a step in the air off the ramp's end: give him time to land
        Vec3 m = c == null ? Vec3.ZERO : c.worldToMesh(mc.player.position());
        if (!ground) log("dbg T-W2b after: on ground " + mc.player.onGround() + ", in a block " + inBlock(mc) + ", at mesh " + f2(m.x) + "," + f2(m.y) + "," + f2(m.z) + " (world y "
                + f2(mc.player.getY()) + ", block below " + mc.level.getBlockState(mc.player.blockPosition().below()) + "), fall speed " + f2(mc.player.getDeltaMovement().y)
                + ", no physics " + mc.player.noPhysics + ", flying " + mc.player.getAbilities().flying + ", tank y " + (c == null ? "-" : f2(c.getY())));
        server.execute(() -> {
            var np = gp(mc);
            boolean ok = Inside.serverTank(np) == null && np.getHealth() >= hp0 && ground && m.z > BigTank.RAMP_END_Z - 0.5;
            log((ok ? "PASS" : "FAIL") + " T-W2b: he walked down the stairs, through the bay and out down the lowered ramp: outside after " + outAt + " ticks, on the ground "
                    + ground + " " + f1(m.z - BigTank.RAMP_END_Z) + " behind the ramp's end, inside off on the server " + (Inside.serverTank(np) == null) + ", health " + hp0 + " -> " + np.getHealth() + " (want no damage)");
            np.setPermanentlyInvulnerable(true);
        });
        return true;
    }

    // ------------------------------------------------------------------ 5: T-W3 in through the hatch; nothing hurts; healing
    private static volatile long healG0 = -1, fireG0 = -1;
    private static volatile boolean fireJudged;
    private static boolean safety(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (t == 1) server.execute(() -> {
            var np = gp(mc);
            np.setPermanentlyInvulnerable(false);
            np.setHealth(20f);
            var r = np.interactOn(sv, InteractionHand.MAIN_HAND, Vec3.ZERO);
            double[] l = Inside.local(np);
            log((Inside.serverTank(np) == sv ? "PASS" : "FAIL") + " T-W3a: a right-click from outside puts him inside through the side hatch (" + r + ") at "
                    + (l == null ? "-" : f2(l[0]) + "," + f2(l[1]) + "," + f2(l[2])));
        });
        if (t == 30) server.execute(() -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            float h0 = np.getHealth();
            int blocked0 = Inside.damageBlocked;
            // 100 AK bullets from a man 8 blocks off the left side, aimed at his head
            Vec3 sp = sv.meshToWorld(-BigTank.HALF_X - 8, 0, -1.6);
            var shooter = EntityTypes.HUSK.create(l, EntitySpawnReason.COMMAND);
            shooter.snapTo(sp.x, sp.y, sp.z, 0f, 0f);
            shooter.setNoAi(true); shooter.setSilent(true);
            l.addFreshEntity(shooter);
            made.add(shooter);
            var ak = ModItems.AK;
            Vec3 eye = shooter.getEyePosition();
            int hits = 0;
            for (int i = 0; i < 100; i++) {
                Vec3 dd = np.getEyePosition().subtract(eye).normalize();
                if (Shooting.shoot(shooter, eye, dd, ak.range, 0f, ak.damage, ak.blastPower, ak.sound, ak.pitch, 0.3f, 0) != null) hits++;
            }
            float h1 = np.getHealth();
            // a power-4 blast 1.5 off the right side
            Vec3 bp = sv.meshToWorld(BigTank.HALF_X + 1.5, 1, -1.6);
            l.explode(null, bp.x, bp.y, bp.z, 4f, Level.ExplosionInteraction.NONE);
            float h2 = np.getHealth();
            // a zombie's blow (a zombie beside him), an arrow, a fall
            var z = EntityTypes.ZOMBIE.create(l, EntitySpawnReason.COMMAND);
            Vec3 zp = np.position().add(0.8, 0, 0);
            z.snapTo(zp.x, zp.y, zp.z, 0f, 0f);
            z.setNoAi(true); z.setSilent(true);
            l.addFreshEntity(z);
            made.add(z);
            boolean blow = z.doHurtTarget(l, np);
            var arrow = EntityTypes.ARROW.create(l, EntitySpawnReason.COMMAND);
            arrow.snapTo(np.getX(), np.getY() + 1, np.getZ(), 0f, 0f);
            boolean arr = np.hurtServer(l, l.damageSources().arrow(arrow, shooter), 6f);
            boolean fall = np.hurtServer(l, l.damageSources().fall(), 8f);
            np.igniteForSeconds(5f);
            fireG0 = l.getGameTime();
            fireJudged = false;
            float h3 = np.getHealth();
            boolean ok = h1 == h0 && h2 == h0 && h3 == h0 && !blow && !arr && !fall;
            log((ok ? "PASS" : "FAIL") + " T-W3b: walking inside he takes no damage: 100 AK bullets at his head from outside (" + hits + " hit something) " + h0 + " -> " + h1
                    + ", a power-4 blast beside the hull -> " + h2 + ", a zombie's blow (landed " + blow + "), an arrow (" + arr + "), a fall (" + fall + ") -> " + h3
                    + "; " + (Inside.damageBlocked - blocked0) + " hits stopped by the tank (want no change at all)");
            shooter.discard(); z.discard();
        });
        // judged 2 server ticks after the fire (in a busy full run the server can lag the client's count)
        // (polled on the server thread, so it is judged at the first moment 2 or more server ticks have passed)
        if (t >= 31 && !fireJudged && fireG0 >= 0) {
            server.execute(() -> {
            var np = gp(mc);
            long dt = np.level().getGameTime() - fireG0;
            if (fireJudged || dt < 2) return;
            fireJudged = true;
            log((np.isOnFire() ? "FAIL" : "PASS") + " T-W3c: set on fire inside, the fire is out " + dt + " server ticks later (on fire " + np.isOnFire() + ", want false)");
            np.setHealth(4f);
            healG0 = np.level().getGameTime();
            });
        }
        if (t > 36 && healG0 >= 0 && server.overworld().getGameTime() - healG0 >= 200) {
            healG0 = -1;
            server.execute(() -> {
                var np = gp(mc);
                log((np.getHealth() >= 14f ? "PASS" : "FAIL") + " T-W3d: on the deck his health went from 4 to " + f1(np.getHealth()) + " in 10 s (want 14 or more: about 1 a second)");
            });
            return true;
        }
        return t > 600;
    }

    // ------------------------------------------------------------------ 6: T-W3 the medical corner (faster, the medic at work) and the ammunition rack
    private static int sub6, subT;
    private static volatile boolean medicSeen;
    private static boolean medical(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (t == 1) { sub6 = 0; medicSeen = false; }
        if (sub6 == 0) {
            if (walkTo(mc, new double[][]{{3.0, -0.9}, {-3.2, -0.9}, {-3.3, -6.5}, {-3.6, -9.4}})) {
                sub6 = 1; subT = t;
                server.execute(() -> { var np = gp(mc); np.setHealth(4f); healG0 = np.level().getGameTime(); });
            }
            if (t > 900) { log("FAIL T-W3e: did not reach the medical corner (spot " + java.util.Arrays.toString(InsideTank.local()) + ")"); return true; }
            return false;
        }
        if (sub6 == 1) {
            if (t - subT == 30) server.execute(() -> medicSeen = sv.medicBusy());
            aimMesh(mc, -4.3, D + 0.9, -11.3);
            if (pic(mc, t - subT, 40, "phase8c-medic.png")) t--;
            if (healG0 >= 0 && server.overworld().getGameTime() - healG0 >= 100) {
                healG0 = -1;
                server.execute(() -> {
                    var np = gp(mc);
                    log((np.getHealth() >= 15f && medicSeen ? "PASS" : "FAIL") + " T-W3e: in the medical corner his health went from 4 to " + f1(np.getHealth())
                            + " in 5 s (want 15 or more: faster than the 1 a second on the deck), the medic at work " + medicSeen);
                    np.setHealth(20f);
                    Weapons.ammo(np, ModItems.AK).inMag = 3;
                    np.getInventory().add(new net.minecraft.world.item.ItemStack(ModItems.AK));
                });
                sub6 = 2; subT = t; wi = 0; wiSeen = -1;
            }
            return false;
        }
        if (sub6 == 2) {
            if (t - subT < 4) return false;
            if (walkTo(mc, new double[][]{{-3.3, -6.5}, {-3.0, -1.0}, {3.0, -1.0}, {4.2, -5.0}})) { sub6 = 3; subT = t; }
            if (t > 2400) { log("FAIL T-W3f: did not reach the ammunition rack"); return true; }
            return false;
        }
        if (t - subT == 20) server.execute(() -> {
            var np = gp(mc);
            int in = Weapons.ammo(np, ModItems.AK).inMag;
            log((in == ModItems.AK.magazine && Inside.resupplied > 0 ? "PASS" : "FAIL") + " T-W3f: at the ammunition rack his AK magazine went from 3 to " + in + " of " + ModItems.AK.magazine
                    + " (\"Resupplied\" shown " + Inside.resupplied + " times)");
            np.getInventory().clearContent();
        });
        return t - subT > 22;
    }

    // ------------------------------------------------------------------ 7: T-W4 the machine gunners shoot husks outside; the turret follows
    private static final List<Mob> husks = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final Entity[] mgCrew = new Entity[4];
    private static volatile int kills, moved, mg0, gunTargetId = -1;
    private static double bestErr, turretMoved, lastTurret, fightTurn;
    private static volatile int farId = -1;

    private static boolean crewFight(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        BigTank c = ct(mc);
        if (t == 1) {
            kills = 0; moved = 0; bestErr = 999; turretMoved = 0; lastTurret = c == null ? 0 : c.turretRel; gunTargetId = -1;
            server.execute(() -> {
                ServerLevel l = gp(mc).level();
                husks.clear();
                double[][] spots = {{17, -9}, {19, 1}, {16, 9}, {21, -2}, {-17, -9}, {-19, 1}, {-16, 9}, {-21, -2}};
                for (double[] s : spots) {
                    Vec3 w = sv.meshToWorld(s[0], 0, s[1]);
                    var h = EntityTypes.HUSK.create(l, EntitySpawnReason.COMMAND);
                    h.snapTo(w.x, Math.max(w.y, o.getY() + 3), w.z, 0f, 0f);
                    h.setPersistenceRequired();
                    l.addFreshEntity(h);
                    husks.add(h);
                    made.add(h);
                }
                for (int i = 0; i < 4; i++) mgCrew[i] = sv.occupant(BigTank.MG_FIRST + i);
                mg0 = BigTank.mgShots;
            });
        }
        if (c == null) return true;
        // he watches the right front gunner from beside the map table (the gunner, his gun and the land outside in view)
        if (t == 40 && InsideTank.tank() != null) InsideTank.testPlace(3.0, D, -10.6);
        aimMesh(mc, 6.0, D + 1.3, -8.3);
        if (pic(mc, t, 50, "phase8c-mg_gunner.png")) t--;   // early: the gunners clear the 8 husks in about 5 s
        if (t % 10 == 0) server.execute(() -> {
            int k = 0;
            for (Mob h : husks) if (!h.isAlive()) k++;
            kills = k;
            int m = 0;
            for (int i = 0; i < 4; i++) if (mgCrew[i] == null || sv.seatOf(mgCrew[i]) != BigTank.MG_FIRST + i) m++;
            moved = Math.max(moved, m);
            Entity g = sv.gunTarget();
            gunTargetId = g == null ? -1 : g.getId();
            if (t % 20 == 0) { Entity gn = sv.occupant(BigTank.GUNNER); log("dbg T-W4 fight t " + t + ": gunner " + (gn == null ? "none" : gn.getType().toShortString()) + ", gun target " + (g == null ? "none" : g.getType().toShortString() + " " + f1(g.distanceTo(sv)))
                    + ", turret " + f1(sv.turretRel) + ", driver " + (sv.getControllingPassenger() == null ? "AI/none" : "player") + ", husks alive " + (8 - kills)); }
        });
        float tr = c.turretRel;
        turretMoved += Math.abs(Mth.wrapDegrees(tr - (float) lastTurret));
        lastTurret = tr;
        Entity gt = gunTargetId < 0 ? null : mc.level.getEntity(gunTargetId);
        if (gt != null && gt.isAlive() && t > 60) {
            Vec3 d = gt.position().subtract(c.meshToWorld(0, 0, BigTank.TURRET_Z));   // from the turret's pivot (it stands ahead of the middle)
            float want = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            bestErr = Math.min(bestErr, Math.abs(Mth.wrapDegrees(want - (c.getYRot() + tr))));
        }
        if ((kills >= 8 && t > 60) || t >= 820) {
            int shots = BigTank.mgShots - mg0;
            boolean ok = kills >= 5 && t <= 820 && moved == 0 && shots > 0;
            log((ok ? "PASS" : "FAIL") + " T-W4: the 4 machine gunners at the glass killed " + kills + " of 8 husks outside in " + f1(t / 20.0) + " s (want 5 or more in 40 s), "
                    + shots + " machine-gun rounds (each draws a tracer), " + moved + " gunners left their station (want 0)");
            fightTurn = turretMoved;   // the aim is judged at the ordered target in the next step (a husk lives only a second or two here)
            server.execute(() -> { for (Mob h : husks) h.discard(); husks.clear(); });
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 8: T-W4b the cannon fires at an ordered target: the loader loads each shot
    private static volatile int loads0, loadsNow;
    private static int cycles, freezeAt, picState;
    private static boolean inCycle, loaderPic;
    private static float peak;
    private static double handTravel;
    private static final float[] idleHand = new float[3];
    private static Mob far;

    /** Server: the ordered target, a still husk 66 blocks off the tank's left side over the void (its crater digs only air). */
    private static void spawnFar(ServerLevel l) {
        Vec3 w = at(70, 3, -62);
        far = EntityTypes.HUSK.create(l, EntitySpawnReason.COMMAND);
        far.snapTo(w.x, w.y, w.z, 0f, 0f);
        far.setNoAi(true); far.setNoGravity(true); far.setPersistenceRequired();
        l.addFreshEntity(far);
        farId = far.getId();
        made.add(far);
        sv.orderGunner(far);
    }

    private static boolean loader(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        BigTank c = ct(mc);
        if (c == null) return true;
        if (t == 1) {
            cycles = 0; inCycle = false; peak = 0; handTravel = 0; loaderPic = false; freezeAt = -1; picState = 0; farId = -1; bestErr = 999;
            server.execute(() -> {
                ServerLevel l = gp(mc).level();
                loads0 = BigTank.loads;
                spawnFar(l);
            });
        }
        Entity ld = c.occupant(BigTank.LOADER);
        if (t == 2 && ld instanceof Soldier s) { SoldierRenderState st = new SoldierRenderState(); TankCrewPose.extract(c, BigTank.LOADER, s, st, 1f); System.arraycopy(st.crewR, 0, idleHand, 0, 3); }
        if (ld instanceof Soldier s && c.loadT > 0f) {
            SoldierRenderState st = new SoldierRenderState();
            TankCrewPose.extract(c, BigTank.LOADER, s, st, 1f);
            double dd = Math.sqrt(Math.pow(st.crewR[0] - idleHand[0], 2) + Math.pow(st.crewR[1] - idleHand[1], 2) + Math.pow(st.crewR[2] - idleHand[2], 2));
            handTravel = Math.max(handTravel, dd);
        }
        // the turret on the ordered target: its bearing from the turret's pivot against where the turret points
        Entity ft = farId < 0 ? null : mc.level.getEntity(farId);
        if (ft != null && ft.isAlive()) {
            Vec3 d = ft.position().subtract(c.meshToWorld(0, 0, BigTank.TURRET_Z));
            float want = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            bestErr = Math.min(bestErr, Math.abs(Mth.wrapDegrees(want - (c.getYRot() + c.turretRel))));
        }
        if (c.loadT > 0f) { inCycle = true; peak = Math.max(peak, c.loadT); }
        else if (inCycle) { inCycle = false; if (peak > 0.9f) cycles++; peak = 0; }
        // stand 2.8 from the loader (beside the turret basket) and watch him; a picture as he carries the shell
        double[] lf = c.feet(BigTank.LOADER, c.turretRel);
        if (t == 3 || t % 100 == 0) {
            double[] sp = freeSpot(c, lf[0], lf[2], 2.9, Math.atan2(4.0 - lf[0], -(-1.6 - lf[2])));
            if (sp != null) placeInside(mc, sp[0], D, sp[1]);
        }
        aimMesh(mc, lf[0], D + 1.0, lf[2]);
        if (picState == 0 && c.loadT > 0.38f && c.loadT < 0.5f) { JetViewTests.cmd(mc, "tick freeze"); freezeAt = t; picState = 1; JetViewTests.hideHud(mc, true); }
        if (picState == 1 && t == freezeAt + 4) { JetViewTests.shot(mc, "phase8c-loader.png"); pics.add("phase8c-loader.png"); loaderPic = true; log("dbg picture phase8c-loader.png: loadT " + f2(c.loadT)); }
        if (picState == 1 && t == freezeAt + 6) { JetViewTests.cmd(mc, "tick unfreeze"); JetViewTests.hideHud(mc, false); picState = 2; }
        if (t % 10 == 0) server.execute(() -> {
            loadsNow = BigTank.loads - loads0;
            if (far == null || !far.isAlive()) spawnFar(gp(mc).level());   // each shell kills the target: a new one, the same order
        });
        // (the last shot's load shows on this game a moment after the server counts the shot: wait for it)
        if (picState != 1 && !inCycle && (loadsNow >= 3 && cycles >= loadsNow - 1 && t > 60 || t > 700)) {
            int shots = loadsNow;
            boolean ok = shots >= 2 && cycles >= shots - 1 && handTravel >= 6;
            log((ok ? "PASS" : "FAIL") + " T-W4b loader: the turret gunner fired the cannon " + shots + " times at the ordered target; the loader went through " + cycles
                    + " full loads (shell from the rack to the breech; want one per shot; the newest shot's load may still be on its way), his right hand moved up to " + f1(handTravel) + " px from rest (want 6+); picture " + loaderPic);
            boolean ok2 = fightTurn > 20 && bestErr < 3;
            log((ok2 ? "PASS" : "FAIL") + " T-W4b turret: the gunner turned the turret " + f1(fightTurn) + " deg following the husks, then onto the ordered target: best aim "
                    + f2(bestErr) + " deg off it (want under 3; he fires only when on target)");
            server.execute(() -> { sv.orderGunner(null); if (far != null) far.discard(); });
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 9: T-W4b / T-W8 the stations and the deck, first person from inside
    private static boolean stations(Minecraft mc) {
        BigTank c = ct(mc);
        if (c == null) return true;
        double[] dr = BigTank.DRIVER_FEET, cm = BigTank.COMMANDER_FEET;
        double[] gu = c.feet(BigTank.GUNNER, c.turretRel);
        // {stand x, stand z, look x, look y, look z}
        double[][] views = {
                {1.3, -8.6, dr[0], D + 0.9, dr[2] - 0.3},     // the driver at his levers
                {0, 0, gu[0], D + 1.0, gu[2]},                  // the gunner at his hand wheels (spot found below)
                {3.1, -1.1, cm[0], cm[1] + 1.2, cm[2]},         // the commander with binoculars
                {4.6, 1.6, -1.5, D + 1.4, -9.5},                // the crew deck, looking forward
                {1.6, -0.9, 0, BigTank.BAY_Y + 1.2, 12.0},      // the bay and the ramp, from the top of the stairs
                {-3.0, -6.0, -2.0, D + 1.4, -13.5},             // the front glass and the driver's station from the left
        };
        String[] names = {"phase8c-driver.png", "phase8c-gunner.png", "phase8c-commander.png", "phase8c-deck.png", "phase8c-bay.png", "phase8c-front_glass.png"};
        int k = (t - 1) / 40, r = (t - 1) % 40;
        if (k >= views.length) {
            log("PASS T-W4b/T-W8 inside pictures taken (" + String.join(", ", names) + "; with phase8c-medic, phase8c-loader, phase8c-mg_gunner): the builder looks at each one;"
                    + " crew poses worked out so far by role " + java.util.Arrays.toString(TankCrewPose.posed));
            return true;
        }
        double[] v = views[k];
        if (r == 0) {
            double sx = v[0], sz = v[1];
            if (k == 1) { double[] sp = freeSpot(c, gu[0], gu[2], 2.7, Math.atan2(-3.0 - gu[0], -(-6.5 - gu[2]))); if (sp != null) { sx = sp[0]; sz = sp[1]; } }
            placeInside(mc, sx, D, sz);
        }
        if (k == 1) { double[] g2 = c.feet(BigTank.GUNNER, c.turretRel); aimMesh(mc, g2[0], D + 1.0, g2[2]); }
        else aimMesh(mc, v[2], v[3], v[4]);
        if (pic(mc, r, 34, names[k])) t--;
        return false;
    }

    // ------------------------------------------------------------------ 10: T-W8 outside pictures
    private static boolean outside(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        BigTank c = ct(mc);
        if (c == null) return true;
        double H = BigTank.HALF_X;
        double[][] views = {
                {H + 24, 6, 0, 0, 4, 0},                  // the side
                {16, 10, -40, 0, 4, -2},                  // front three-quarter
                {H + 3.6, 5.6, -8.3, 4.6, 4.4, -8.3},     // through the glass at the right front gunner
                {-H - 3.6, 5.6, -2.0, 0, 4.2, -2.0},      // through the left glass across the deck
                {-22, 20, 32, 0, 3, 0},                   // high from behind
        };
        String[] names = {"phase8c-out_side.png", "phase8c-out_front34.png", "phase8c-out_glass_gunner.png", "phase8c-out_glass_deck.png", "phase8c-out_rear_high.png"};
        if (t == 1) server.execute(() -> Inside.leave(gp(mc), false));
        int k = (t - 3) / 40, r = (t - 3) % 40;
        if (t < 3) return false;
        if (k >= views.length) {
            log("PASS T-W8 outside pictures taken (" + String.join(", ", names) + "): the builder looks at each one");
            return true;
        }
        double[] v = views[k];
        if (r == 0) { Vec3 w = c.meshToWorld(v[0], v[1] - 1.62, v[2]); server.execute(() -> OpenTests.standAt(mc, w, true)); }
        aimMesh(mc, v[3], v[4], v[5]);
        if (pic(mc, r, 34, names[k])) t--;
        return false;
    }

    // ------------------------------------------------------------------ 11: T-W5 two small tanks: out (AI), free 20 s, one called back in
    private static int b11, bT, freeBad, picRamp = -1;
    private static boolean bay(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (t == 1) {
            b11 = 0; freeBad = 0; picRamp = -1;
            server.execute(() -> {
                // a fresh big tank at a known spot on the plateau, nose east: the bay, its ramp and both parking spots
                // behind it lie on flat ground (where the drive left the first one depends on the drive)
                ServerLevel l = gp(mc).level();
                for (Entity p : new ArrayList<>(sv.getPassengers())) { p.stopRiding(); p.discard(); }
                sv.discard();
                sv = makeTank(l, at(70, 3, 0), true);
                log("dbg T-W5 a fresh big tank at " + f1(sv.getX() - o.getX()) + "," + f1(sv.getY() - o.getY()) + "," + f1(sv.getZ() - o.getZ()) + " yaw " + f1(sv.getYRot()));
                smallA = sv.docked(0); smallB = sv.docked(1);
                log((sv.bayCount() == 2 ? "PASS" : "FAIL") + " T-W5a: 2 small tanks docked in the bay (" + sv.bayCount() + ")");
                Vec3 w = sv.meshToWorld(-10, 7 - 1.62, BigTank.RAMP_END_Z + 16);
                OpenTests.standAt(mc, w, true);
            });
            return false;
        }
        BigTank c = ct(mc);
        if (c == null) { if (t > 100) { log("FAIL T-W5: the client has no big tank"); return true; } return false; }
        aimMesh(mc, 0, 1.4, 12.0);
        if (t == 40) server.execute(() -> { if (smallA != null) sv.launchTank(smallA); bT = 0; });
        Tank a = smallA == null ? null : (Tank) mc.level.getEntity(smallA.getId());
        // the picture: the ramp down and the first small tank rolling out
        if (picRamp < 0 && a != null && a.getVehicle() == null) {
            Vec3 m = c.worldToMesh(a.position());
            if (m.z > BigTank.HINGE_Z - 2.5) { JetViewTests.cmd(mc, "tick freeze"); JetViewTests.hideHud(mc, true); picRamp = t; }
        }
        if (picRamp > 0 && t == picRamp + 4) { JetViewTests.shot(mc, "phase8c-out_rear_ramp.png"); pics.add("phase8c-out_rear_ramp.png"); }
        if (picRamp > 0 && t == picRamp + 6) { JetViewTests.cmd(mc, "tick unfreeze"); JetViewTests.hideHud(mc, false); }
        if (t < 50) return false;
        // server: step the bay jobs
        final int tt = t;
        server.execute(() -> {
            Tank A = smallA, B = smallB;
            if (A == null || B == null) return;
            switch (b11) {
                case 0 -> { if (A.getVehicle() == null && !A.inBay() && A.position().distanceTo(sv.meshToWorld(0, 0, BigTank.RAMP_END_Z)) > 8) { b11 = 1; bT = tt; log("dbg T-W5 the first small tank is out at tick " + tt); } }
                case 1 -> {
                    // the second goes out 3 s later (each slot has its own parking spot behind the big tank)
                    if (tt - bT >= 60) { sv.launchTank(B); b11 = 2; }
                }
                case 2 -> { if (B.getVehicle() == null && !B.inBay() && B.position().distanceTo(sv.meshToWorld(0, 0, BigTank.RAMP_END_Z)) > 8) { b11 = 3; bT = tt; log("dbg T-W5 the second small tank is out at tick " + tt); } }
                case 3 -> {
                    if (A.getVehicle() != null || B.getVehicle() != null || A.inBay() || B.inBay() || !A.isAlive() || !B.isAlive()) freeBad++;
                    if (tt - bT >= 400) {
                        log((freeBad == 0 ? "PASS" : "FAIL") + " T-W5b: both small tanks drove out down the ramp by themselves and stayed free 20 s (" + freeBad + " bad checks; first at "
                                + f1(A.position().distanceTo(sv.position())) + ", second at " + f1(B.position().distanceTo(sv.position())) + " from the big tank)");
                        sv.recallTank(A);
                        b11 = 4; bT = tt;
                    }
                }
                case 4 -> {
                    if ((tt - bT) % 100 == 50) {
                        Vec3 m = sv.worldToMesh(A.position());
                        log("dbg T-W5c call-back: small tank at " + f1(m.x) + "," + f1(m.y) + "," + f1(m.z) + " yaw off the big tank's " + f1(net.minecraft.util.Mth.wrapDegrees(A.getYRot() - sv.getYRot()))
                                + ", stage " + sv.recallStage() + ", ramp down " + sv.rampDown() + ", in the bay " + A.inBay() + ", speed " + f2(A.getDeltaMovement().horizontalDistance()));
                    }
                    if (A.getVehicle() == sv) {
                        log("PASS T-W5c: the first small tank was called back, drove up the ramp backwards and docked in slot " + (sv.docked(0) == A ? 0 : 1) + " after " + f1((tt - bT) / 20.0) + " s");
                        b11 = 5;
                    } else if (tt - bT > 800) {
                        Vec3 m = sv.worldToMesh(A.position());
                        log("FAIL T-W5c: the called-back small tank did not dock in 40 s (at " + f1(m.x) + "," + f1(m.y) + "," + f1(m.z) + " in the big tank's frame, in the bay " + A.inBay() + ")");
                        b11 = 5;
                    }
                }
                default -> {}
            }
        });
        return b11 >= 5 || t > 3000;
    }

    // ------------------------------------------------------------------ 12: T-W5 the player drives the second small tank in and out
    private static int p12, p12T;
    private static volatile boolean dockedB, outB;
    private static boolean playerSmall(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        BigTank c = ct(mc);
        if (c == null) return true;
        if (t == 1) {
            p12 = 0; dockedB = false; outB = false;
            server.execute(() -> {
                var np = gp(mc);
                np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                np.getAbilities().flying = false; np.onUpdateAbilities();
                if (smallB != null) np.startRiding(smallB);
            });
            return false;
        }
        if (t < 20) return false;
        Tank b = mc.player.getVehicle() instanceof Tank tk ? tk : null;
        if (b == null) { if (t > 60) { log("FAIL T-W5d: the player is not driving the small tank"); return true; } return false; }
        Vec3 m = c.worldToMesh(b.position());
        if (p12 == 0) {
            // in: line up behind the ramp, then straight up it into the bay to the free slot
            double[][] wp = {{0, BigTank.RAMP_END_Z + 7}, {0, BigTank.SLOT[1][2] - 0.6}};
            int w = m.z > BigTank.RAMP_END_Z + 7.5 && wi == 0 ? 0 : 1;
            if (w == 1) wi = 1;
            Vec3 to = c.meshToWorld(wp[w][0], 0, wp[w][1]);
            Vec3 d = to.subtract(b.position());
            float want = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            float diff = Mth.wrapDegrees(want - b.getYRot());
            mc.options.keyRight.setDown(diff > 3f);
            mc.options.keyLeft.setDown(diff < -3f);
            boolean there = w == 1 && m.z < BigTank.SLOT[1][2] + 0.5;
            mc.options.keyUp.setDown(!there && Math.abs(diff) < 30f);
            if (t % 40 == 0) log("dbg T-W5d in: small tank at " + f1(m.x) + "," + f1(m.y) + "," + f1(m.z) + " yaw off " + f1(diff) + ", ramp down " + c.rampDown() + ", in the bay " + b.inBay());
            if (there) { keysOff(mc); p12 = 1; p12T = t; }
            if (t > 1600) { keysOff(mc); log("FAIL T-W5d: could not drive the small tank into the bay (at " + f1(m.x) + "," + f1(m.y) + "," + f1(m.z) + ")"); return true; }
            return false;
        }
        if (p12 == 1) {
            if ((t - p12T) % 10 == 0) server.execute(() -> dockedB = smallB != null && smallB.getVehicle() == sv);
            if (dockedB) {
                log("PASS T-W5d: the player drove the small tank up the ramp into the bay and it docked (" + f1((t - p12T) / 20.0) + " s after he stopped)");
                p12 = 2; p12T = t;
            } else if (t - p12T > 200) {
                log("FAIL T-W5d: the player's small tank stopped in the bay but did not dock in 10 s (at " + f1(m.x) + "," + f1(m.y) + "," + f1(m.z) + ")");
                p12 = 2; p12T = t;
            }
            return false;
        }
        // out: forward undocks it, the ramp drops, he drives it down
        mc.player.setXRot(10f);
        mc.options.keyUp.setDown(true);
        if ((t - p12T) % 10 == 0) server.execute(() -> outB = smallB != null && smallB.getVehicle() == null && !smallB.inBay() && sv.worldToMesh(smallB.position()).z > BigTank.RAMP_END_Z + 3);
        if (outB || t - p12T > 600) {
            keysOff(mc);
            log((outB ? "PASS" : "FAIL") + " T-W5e: forward in the docked small tank: it rolled out of its slot, down the ramp and onto the ground under the player's control ("
                    + f1((t - p12T) / 20.0) + " s; now " + f1(m.z - BigTank.RAMP_END_Z) + " behind the ramp's end)");
            server.execute(() -> gp(mc).stopRiding());
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 13: 1a the glass on real ground: 360 pictures from inside, colour through the glass
    private static BlockPos g;
    private static volatile BigTank landTank;
    private static boolean landscape(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (t == 1) server.execute(() -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            int gx = o.getX() - 260, gz = o.getZ();   // far enough that the floating test arena is not in the pictures' sky
            // load the land there first (an unloaded column reads as the bottom of the world)
            for (int cx = (gx - 40) >> 4; cx <= (gx + 40) >> 4; cx++) for (int cz = (gz - 30) >> 4; cz <= (gz + 30) >> 4; cz++) l.getChunk(cx, cz);
            int s = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
            if (s <= l.getMinY() + 1) s = o.getY() - 40;
            g = new BlockPos(gx, s, gz);
            fill(l, g, -24, 24, -4, -2, -12, 12, Blocks.DIRT.defaultBlockState());
            fill(l, g, -24, 24, -1, -1, -12, 12, Blocks.GRASS_BLOCK.defaultBlockState());
            fill(l, g, -24, 24, 0, 16, -12, 12, AIR);
            clear(l, g);
            JetViewTests.cmd(mc, "time set 6000");   // midday light for the pictures
            // he goes there first (flying beside the pad), so the land round it is loaded and ticking when the tank comes
            OpenTests.standAt(mc, new Vec3(gx + 0.5, s + 6, gz - 20.5), true);
        });
        if (t == 40) server.execute(() -> {
            ServerLevel l = gp(mc).level();
            BigTank tk = makeTank(l, new Vec3(g.getX() + 0.5, g.getY(), g.getZ() + 0.5), true);
            landTank = tk;
            sv = tk;
            log("dbg T-W 1a: a big tank on the real ground at " + g + " (a flat pad 49 x 25; the land beyond as it is)");
        });
        if (t == 52) server.execute(() -> putInside(gp(mc), landTank, 4.0, D, -2.8));
        if (t < 54) return false;
        BigTank c = ct(mc);
        String[] names = {"phase8c-360_000.png", "phase8c-360_045.png", "phase8c-360_090.png", "phase8c-360_135.png", "phase8c-360_180.png", "phase8c-360_225.png",
                "phase8c-360_270.png", "phase8c-360_315.png", "phase8c-360_up.png", "phase8c-360_roof.png"};
        int c0 = 180 + names.length * 30;
        if (c == null && t <= c0) { if (t > 240) { log("FAIL 1a: no tank on the ground"); return true; } return false; }
        // 8 looks round (every 45 degrees from straight ahead) and 2 up, after 7 s for the land to load
        int first = 180;
        int k = (t - first) / 30, r = (t - first) % 30;
        if (t >= first && k < names.length) {
            if (r == 0 && InsideTank.tank() != null) InsideTank.testPlace(4.0, D, -2.8);
            if (k < 8) { double a = Math.toRadians(45 * k); mc.player.setYRot(c.meshYawToWorld(Math.sin(a), -Math.cos(a))); mc.player.setXRot(2f); }
            else { mc.player.setYRot(c.meshYawToWorld(0.3, -1)); mc.player.setXRot(k == 8 ? -45f : -88f); }
            if (pic(mc, r, 24, names[k])) t--;
            return false;
        }
        // colour through the glass: the same camera with and without the tank (right side, roof)
        if (t == c0) { landEye = c.meshToWorld(4.0, D + 1.62, 4.0); landYaw = c.meshYawToWorld(1, 0); }   // on the right gallery: the roof above is glass, clear of the turret (it turns)
        Vec3 eye = landEye;
        float yawR = landYaw;
        if (t == c0) server.execute(() -> { var np = gp(mc); Inside.leave(np, false); OpenTests.standAt(mc, eye.subtract(0, 1.62, 0), true); });
        // no clouds for the comparison (they drift between the two shots), daylight held
        if (t == c0 + 2) { fovSaved = mc.options.fovEffectScale().get(); mc.options.fovEffectScale().set(0.0); cloudsSaved = mc.options.cloudStatus().get(); mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF); JetViewTests.cmd(mc, "gamerule advance_time false"); }
        if (t > c0 + 2) {
            mc.player.setYRot(yawR); mc.player.setXRot(t < c0 + 50 || (t >= c0 + 90 && t < c0 + 130) ? 0f : -89.9f);
            // he stays exactly at the eye spot for all four pictures (nothing may push him: the views must match)
            mc.player.setPos(eye.x, eye.y - 1.62, eye.z);
            mc.player.setDeltaMovement(0, 0, 0);
        }
        // the world stands still for the pictures (a villager or a mob walking through the middle would count as tint)
        if (t == c0 + 30) { JetViewTests.hideHud(mc, true); JetViewTests.cmd(mc, "tick freeze"); }
        if (t == c0 + 40 || t == c0 + 110) log("dbg 1a colour picture " + (t == c0 + 40 ? "with" : "without") + " the tank: eye " + f2(mc.player.getEyePosition().x) + "," + f2(mc.player.getEyePosition().y) + ","
                + f2(mc.player.getEyePosition().z) + " (want " + f2(eye.x) + "," + f2(eye.y) + "," + f2(eye.z) + "), yaw " + f1(mc.player.getYRot()) + ", pitch " + f1(mc.player.getXRot()));
        if (t == c0 + 40) JetViewTests.capture(mc, 0);
        if (t == c0 + 70) JetViewTests.capture(mc, 1);
        if (t == c0 + 74) server.execute(() -> { for (Entity p : new ArrayList<>(landTank.getPassengers())) { p.stopRiding(); p.discard(); } landTank.discard(); });
        if (t == c0 + 110) JetViewTests.capture(mc, 2);
        if (t == c0 + 140) JetViewTests.capture(mc, 3);
        // the pictures come back a few frames later (read back from the graphics card): wait for all four (up to 5 s)
        if (t >= c0 + 144 && t < c0 + 244) { boolean[] gt = JetViewTests.got; if (!(gt[0] && gt[1] && gt[2] && gt[3])) return false; }
        if (t >= c0 + 144) {
            JetViewTests.cmd(mc, "tick unfreeze");
            JetViewTests.hideHud(mc, false);
            mc.options.fovEffectScale().set(fovSaved);
            mc.options.cloudStatus().set(cloudsSaved);
            JetViewTests.cmd(mc, "gamerule advance_time true");
            int[][] f = JetViewTests.frames;
            double side = colourDiff(f[0], f[2], 0.12), roof = colourDiff(f[1], f[3], 0.12);
            double whole = JetViewTests.share(f[0], f[2], 1.0);
            boolean ok = side >= 0 && side < 0.06 && roof >= 0 && roof < 0.06;
            log((ok ? "PASS" : "FAIL") + " 1a colour: through the right side glass the middle of the view differs " + pc(side) + " from the same view with no tank, through the roof glass "
                    + pc(roof) + " (want under 6%: clear, not tinted; the whole side view differs " + pc(whole) + ", the frame and deck at its edges; pictures back after "
                    + (t - c0 - 140) + " ticks)");
            return true;
        }
        return false;
    }

    private static double fovSaved;
    private static net.minecraft.client.CloudStatus cloudsSaved = net.minecraft.client.CloudStatus.FANCY;
    private static Vec3 landEye = Vec3.ZERO;
    private static float landYaw;

    /** Mean colour difference (0..1, all three channels) in the centred box (fraction f of width and height). */
    static double colourDiff(int[] a, int[] b, double f) {
        if (a == null || b == null || a.length != b.length) return -1;
        int fw = JetViewTests.fw, fh = JetViewTests.fh;
        int x0 = (int) (fw * (0.5 - f / 2)), x1 = (int) (fw * (0.5 + f / 2)), y0 = (int) (fh * (0.5 - f / 2)), y1 = (int) (fh * (0.5 + f / 2));
        double sum = 0;
        long n = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int p = a[y * fw + x], q = b[y * fw + x];
            sum += Math.abs((p & 255) - (q & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs(((p >> 16) & 255) - ((q >> 16) & 255));
            n++;
        }
        return n == 0 ? -1 : sum / (n * 3 * 255.0);
    }

    // ------------------------------------------------------------------ 14: 1a the wall band is glass: armour share from the mesh; the glass texture
    /**
     * Each wall of the band (knee height to the ceiling) as a grid of 5 cm cells: every solid quad lying in that wall
     * (within 0.3 of the glass plane) marks the cells it covers. The ramp (a door) is not part of the band.
     */
    private static boolean meshBand(Minecraft mc) {
        JetMesh.Part[] solid = {BigTankMesh.HULL, BigTankMesh.LIT};
        final float GX = 6.75f, GF = -13.75f, GR = 14.5f, lo = BigTank.SILL_Y + 0.05f, hi = BigTank.CEIL_Y - 0.05f;
        final double cell = 0.05;
        // wall: 0 left (u = z), 1 right (u = z), 2 front (u = x), 3 rear right (u = x 2.9..GX), 4 rear left (u = x -GX..-2.9)
        double[][] span = {{GF + 0.1, GR - 0.1}, {GF + 0.1, GR - 0.1}, {-GX + 0.1, GX - 0.1}, {2.9, GX - 0.1}, {-GX + 0.1, -2.9}};
        long all = 0, cov = 0;
        StringBuilder sb = new StringBuilder();
        for (int wall = 0; wall < 5; wall++) {
            int nu = (int) ((span[wall][1] - span[wall][0]) / cell), ny = (int) ((hi - lo) / cell);
            boolean[] grid = new boolean[nu * ny];
            for (JetMesh.Part p : solid) {
                float[] v = p.v;
                for (int q = 0; q + 3 < p.vertices; q += 4) {
                    double[] pu = new double[4], py = new double[4];
                    boolean near = true;
                    for (int k = 0; k < 4 && near; k++) {
                        int i = (q + k) * 8;
                        float x = v[i], yy = v[i + 1], z = v[i + 2];
                        double w = wall == 0 ? -x : wall == 1 ? x : wall == 2 ? -z : z;
                        double plane = wall < 2 ? GX : wall == 2 ? -GF : GR;
                        if (Math.abs(w - plane) > 0.3) near = false;
                        if (wall == 3 && x < 2.8f || wall == 4 && x > -2.8f) near = false;
                        pu[k] = wall < 2 ? z : x; py[k] = yy;
                    }
                    if (!near) continue;
                    double u0 = Math.min(Math.min(pu[0], pu[1]), Math.min(pu[2], pu[3])), u1 = Math.max(Math.max(pu[0], pu[1]), Math.max(pu[2], pu[3]));
                    double y0 = Math.min(Math.min(py[0], py[1]), Math.min(py[2], py[3])), y1 = Math.max(Math.max(py[0], py[1]), Math.max(py[2], py[3]));
                    int iu0 = Math.max(0, (int) ((u0 - span[wall][0]) / cell)), iu1 = Math.min(nu - 1, (int) ((u1 - span[wall][0]) / cell));
                    int iy0 = Math.max(0, (int) ((y0 - lo) / cell)), iy1 = Math.min(ny - 1, (int) ((y1 - lo) / cell));
                    for (int a = iu0; a <= iu1; a++) for (int b = iy0; b <= iy1; b++) {
                        if (grid[a * ny + b]) continue;
                        double cu = span[wall][0] + (a + 0.5) * cell, cy = lo + (b + 0.5) * cell;
                        if (inTri(cu, cy, pu[0], py[0], pu[1], py[1], pu[2], py[2]) || inTri(cu, cy, pu[0], py[0], pu[2], py[2], pu[3], py[3])) grid[a * ny + b] = true;
                    }
                }
            }
            long cv = 0;
            for (boolean b : grid) if (b) cv++;
            sb.append(new String[]{" left", " right", " front", " rear right", " rear left"}[wall]).append(" ").append(pc(grid.length == 0 ? 0 : cv / (double) grid.length));
            all += grid.length; cov += cv;
        }
        double share = cov / (double) Math.max(1, all);
        log((share < 0.05 ? "PASS" : "FAIL") + " 1a armour: of the wall band from knee height to the ceiling all round, " + pc(share) + " is solid (frame bars, gun-port rings; want under 5%):" + sb);
        // the glass itself: its texture patch (the colour and how much it shows)
        try (var in = mc.getResourceManager().open(net.minecraft.resources.Identifier.fromNamespaceAndPath("warmachines", "textures/entity/big_tank.png"))) {
            var img = com.mojang.blaze3d.platform.NativeImage.read(in);
            int p = img.getPixel(3, 963);   // the glass patch: colour patch (0, 0), in the bottom 64 rows (v 960..975)
            int al = (p >>> 24) & 255, r = (p >> 16) & 255, gg = (p >> 8) & 255, b = p & 255;
            img.close();
            int spread = Math.max(r, Math.max(gg, b)) - Math.min(r, Math.min(gg, b));
            boolean ok = al <= 20 && spread <= 12 && Math.min(r, Math.min(gg, b)) >= 230;
            log((ok ? "PASS" : "FAIL") + " 1a glass texture: colour " + r + "," + gg + "," + b + " (colourless: channels within " + spread + "), opacity " + pc(al / 255.0) + " (want 8% or less)");
        } catch (Exception e) {
            log("FAIL 1a glass texture: could not read it (" + e + ")");
        }
        return true;
    }

    static boolean inTri(double px, double py, double ax, double ay, double bx, double by, double cx, double cy) {
        double d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by);
        double d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy);
        double d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay);
        double area = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay);
        if (Math.abs(area) < 1e-6) return false;
        boolean neg = d1 < 0 || d2 < 0 || d3 < 0, pos = d1 > 0 || d2 > 0 || d3 > 0;
        return !(neg && pos);
    }

    // ------------------------------------------------------------------ 15: T-W6 the tank destroyed with the player inside
    private static boolean wreck(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (t == 1) server.execute(() -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            clear(l, o);
            fill(l, o, -30, 30, -1, -1, -30, 30, STONE);
            fill(l, o, -30, 30, 0, 14, -30, 30, AIR);
            BigTank tk = makeTank(l, at(0, 0, 0), true);
            sv = tk;
            np.setPermanentlyInvulnerable(false);
            np.setHealth(20f);
        });
        if (t == 10) server.execute(() -> putInside(gp(mc), sv, 4.0, D, -2.8));
        if (t == 40) server.execute(() -> {
            var np = gp(mc);
            log("dbg T-W6 before: inside " + (Inside.serverTank(np) == sv) + ", health " + np.getHealth());
            sv.kill(np.level());
        });
        if (t == 100) server.execute(() -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            boolean free = l.noCollision(np, np.getBoundingBox().deflate(0.05));
            Vec3 m = new Vec3(np.getX() - (o.getX() + 0.5), np.getY() - o.getY(), np.getZ() - (o.getZ() + 0.5));
            double off = Math.hypot(m.x, m.z);
            // gone = dead (a busy full run may not have played the 20-tick death to the end yet)
            boolean gone = sv.isRemoved() || !sv.isAlive();
            boolean ok = np.isAlive() && np.getHealth() >= 15f && Inside.serverTank(np) == null && free && gone && off > BigTank.HALF_X;
            log((ok ? "PASS" : "FAIL") + " T-W6: the big tank destroyed with him inside: he was put out beside the hull (" + f1(off) + " from its middle, " + f1(m.y) + " up), alive "
                    + np.isAlive() + ", health " + np.getHealth() + " (want 15+: the wreck's blast does not reach him), not in a block " + free + ", the tank gone " + gone);
            np.setPermanentlyInvulnerable(true);
            np.setHealth(20f);
        });
        return t >= 104;
    }

    // ------------------------------------------------------------------ 16: T-W9 the cost of the carry
    private static boolean perf(Minecraft mc) {
        if (t == 1) {
            var C = PerfStats.CLIENT;
            double a = C.avgMs("bigtank-carry"), m = C.maxMs("bigtank-carry"), ra = C.avgMs("bigtank-render"), rm = C.maxMs("bigtank-render");
            log("perf bigtank-carry avg " + String.format(Locale.ROOT, "%.4f", a) + " ms, max " + String.format(Locale.ROOT, "%.4f", m) + " ms; bigtank-render avg " + f2(ra) + " max " + f2(rm)
                    + "; " + BigTankMesh.triangles() + " triangles; carried " + InsideTank.carried + " ticks");
            log((a >= 0 && a < 0.3 ? "PASS" : "FAIL") + " T-W9: carrying him costs " + String.format(Locale.ROOT, "%.4f", a) + " ms a tick on average (want under 0.3), worst "
                    + String.format(Locale.ROOT, "%.3f", m) + " ms");
            mc.getSingleplayerServer().execute(() -> {
                var S = PerfStats.SERVER;
                log("perf bigtank-inside (server) avg " + String.format(Locale.ROOT, "%.4f", S.avgMs("bigtank-inside")) + " ms, max " + String.format(Locale.ROOT, "%.3f", S.maxMs("bigtank-inside"))
                        + " ms; bigtank (server) avg " + String.format(Locale.ROOT, "%.3f", S.avgMs("bigtank")) + " max " + String.format(Locale.ROOT, "%.3f", S.maxMs("bigtank")));
            });
        }
        return t >= 3;
    }

    private static void finish(Minecraft mc) {
        keysOff(mc);
        JetViewTests.hideHud(mc, false);
        log("T-W pictures (" + pics.size() + "): " + String.join(", ", pics));
        log((assists == 0 ? "PASS" : "FAIL") + " T-W walking: the test had to stand him past furniture " + assists + " times (0 = he walked every route himself)");
        mc.getSingleplayerServer().execute(() -> {
            var np = gp(mc);
            Inside.leave(np, false);
            if (np.getVehicle() != null) np.stopRiding();
            clear(np.level(), o);
            if (g != null) clear(np.level(), g);
            np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            np.setPermanentlyInvulnerable(true);
        });
    }
}
