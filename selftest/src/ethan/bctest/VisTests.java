package ethan.bctest;

import ethan.warmachines.ModEntities;
import ethan.warmachines.client.JetView;
import ethan.warmachines.client.RiderView;
import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.FighterJet;
import ethan.warmachines.entity.Machine;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * War phase 11D, step 0 (Ethan, 14 Oct: "it should be best visibility ... in the copter and one of the cars and some of the
 * cars there is no visibility"). T-VIS: from every seat of every vehicle, first person, looking ahead, left and right (a door
 * gunner: out of his door, and 40 degrees toward the nose and the tail), the share of the middle 60% of the screen covered by
 * the vehicle's own parts. Measured like T-JV1: frames with the vehicle and without it (RiderView.hideForTest), taken in turn,
 * for the new view and for the old view (RiderView.classicView: the vehicle fully drawn, the game's own camera and field of
 * view). Pictures phase11d-vis-*.png (ahead: old and new; left and right: new).
 */
public final class VisTests {
    private VisTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static String pc(double d) { return String.format(Locale.ROOT, "%.1f%%", d * 100); }

    /**
     * Pass lines: the share of the view band the vehicle's own parts may cover in the new view. The view band is the middle
     * 60% of the screen's width, from 30% of the screen's height above the middle (the top of the middle box) down to 5%
     * below it: the horizon and everything above it, where the world is. The hood, the door sills and the floor below it are
     * not counted there (they are in the middle-box number logged beside it).
     */
    static final double AHEAD_MAX = 0.03, SIDE_MAX = 0.08;
    static final double BAND_TOP = 0.30, BAND_BOTTOM = 0.05;

    /** share4 over the view band (see above): a pixel counts when both frames with the vehicle agree, both without agree, and the pairs differ. */
    static double band(int[] a, int[] a2, int[] b, int[] b2) {
        int fw = JetViewTests.fw, fh = JetViewTests.fh;
        if (a == null || a2 == null || b == null || b2 == null || a.length != b.length || a2.length != b.length || b2.length != b.length) return -1;
        int x0 = (int) (fw * 0.2), x1 = (int) (fw * 0.8), y0 = (int) (fh * (0.5 - BAND_TOP)), y1 = (int) (fh * (0.5 + BAND_BOTTOM));
        long diff = 0, all = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int i = y * fw + x;
            if (JetViewTests.d3(a[i], a2[i]) <= 48 && JetViewTests.d3(b[i], b2[i]) <= 48 && JetViewTests.d3(a[i], b[i]) > 48 && JetViewTests.d3(a2[i], b2[i]) > 48) diff++;
            all++;
        }
        return all == 0 ? -1 : diff / (double) all;
    }

    /** name, vehicle, seat (-1: walking in the big tank's cabin), looks (yaw from the vehicle's nose, + = right), labels. */
    record Case(String name, String type, int seat, float[] looks, String[] labels) {}
    static final float[] FLR = {0f, -80f, 80f};
    static final String[] FLR_N = {"ahead", "left", "right"};
    static final Case[] CASES = {
            // phase 14 (Ethan, 15 Oct 2026: he is never the driver or pilot; seat 0 is always an AI soldier and the jet has no
            // seat for him): the driver's and pilot's seats are not his views any more, only the seats he can sit in
            new Case("heli_doorgun_left", "heli", 1, new float[]{-90f, -50f, -130f}, new String[]{"out", "outfront", "outback"}),
            new Case("heli_doorgun_right", "heli", 4, new float[]{90f, 50f, 130f}, new String[]{"out", "outfront", "outback"}),
            new Case("heli_cabin", "heli", 5, FLR, FLR_N),
            // phase 14: his own seat, the Captain's ramp gun, looking out of the back (withme run 17: the tail cone over his sights)
            new Case("captain_ramp_gun", "captain", 1, new float[]{180f, 130f, -130f}, new String[]{"out", "outright", "outleft"}),
            // phase 14 (withme run 18's pictures): the same, the helicopter tipped 12 degrees nose down as in forward flight
            new Case("captain_ramp_tipped", "captain_tip", 1, new float[]{180f, 130f, -130f}, new String[]{"out", "outright", "outleft"}),
            new Case("car_passenger", "car", 1, FLR, FLR_N),
            new Case("humvee_gun_passenger", "humvee_gun", 1, FLR, FLR_N),
            new Case("humvee_gun_rear", "humvee_gun", 2, FLR, FLR_N),
            new Case("humvee_gun_gunner", "humvee_gun", 3, FLR, FLR_N),
            new Case("humvee_troop_passenger", "humvee_troop", 1, FLR, FLR_N),
            new Case("humvee_troop_bench", "humvee_troop", 2, FLR, FLR_N),
            new Case("truck_passenger", "truck", 1, FLR, FLR_N),
            new Case("truck_bench", "truck", 2, FLR, FLR_N),
            new Case("tank_commander", "tank", 1, FLR, FLR_N),
            new Case("bigtank_mg", "bigtank", 5, new float[]{-90f, -50f, -130f}, new String[]{"out", "outfront", "outback"}),
            new Case("bigtank_cabin", "bigtank", -1, FLR, FLR_N),
    };
    /** Only these cases (BCTEST_VIS=name,name), for debug runs. */
    static final String PICK = System.getenv("BCTEST_VIS");

    static int ci = -1, li, t, waitT;
    static BlockPos o;
    static Entity sv;   // the server's vehicle
    static double worstAhead, worstSide;
    static int bad, measured;
    static String camSeen = "";
    static final StringBuilder sum = new StringBuilder(), fails = new StringBuilder();
    static net.minecraft.client.CloudStatus clouds0;
    static float fovSeen;
    static double eyeSeen, liftSeen;
    static int hand0;
    static boolean handSeen;
    static final double[] res = new double[2];

    static Vec3 at(double x, double y, double z) { return new Vec3(o.getX() + 0.5 + x, o.getY() + y, o.getZ() + 0.5 + z); }

    static void flags(boolean hide, boolean classic) {
        RiderView.hideForTest = hide; RiderView.classicView = classic;
        JetView.hideForTest = hide; JetView.classicView = classic;
    }

    static EntityType<? extends Entity> typeOf(String k) {
        return switch (k) {
            case "heli", "captain", "captain_tip" -> ModEntities.HELICOPTER;
            case "car" -> ModEntities.CAR;
            case "humvee_gun" -> ModEntities.HUMVEE_GUN;
            case "humvee_troop" -> ModEntities.HUMVEE_TROOP;
            case "truck" -> ModEntities.TROOP_TRUCK;
            case "tank" -> ModEntities.TANK;
            case "bigtank" -> ModEntities.BIG_TANK;
            default -> ModEntities.FIGHTER_JET;
        };
    }

    static void clearMachines(ServerLevel l) {
        for (Entity e : l.getEntities((Entity) null, new AABB(o).inflate(60, 30, 60), e -> e instanceof Machine || e instanceof ethan.warmachines.entity.Soldier
                || e instanceof net.minecraft.world.entity.monster.Monster || e instanceof net.minecraft.world.entity.item.ItemEntity)) {
            if (e instanceof Machine) for (Entity p : new java.util.ArrayList<>(e.getPassengers())) p.stopRiding();
            e.discard();
        }
        sv = null;
    }

    /** Server: a fresh vehicle nose north at the arena's middle, the test player in the case's seat. */
    static void seat(Minecraft mc, Case c) {
        var np = JetViewTests.gp(mc);
        ServerLevel l = np.level();
        if (np.getVehicle() != null) np.stopRiding();
        if (ethan.warmachines.Inside.isInside(np)) ethan.warmachines.Inside.leave(np, false);
        clearMachines(l);
        Entity v = typeOf(c.type).create(l, EntitySpawnReason.COMMAND);
        v.snapTo(at(0, 0, 0).x, at(0, 0, 0).y, at(0, 0, 0).z, 180f, 0f);
        if (v instanceof FighterJet j) j.displayPose(0f, 0f, true);
        if (c.type.startsWith("captain") && v instanceof ethan.warmachines.entity.Helicopter h) {
            h.makeCaptain(null);
            h.displayPose(0f, TIP.equals(c.type) ? TIP_PITCH : 0f, 0f);   // held, no flight (its AI pilot lifted it off in vis runs 4 and 5)
        }
        l.addFreshEntity(v);
        sv = v;
        np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        np.getAbilities().flying = false;
        np.onUpdateAbilities();
        np.teleportTo(at(4, 0, 0).x, at(4, 0, 0).y, at(4, 0, 0).z);
    }

    static void board(Minecraft mc, Case c) {
        var np = JetViewTests.gp(mc);
        if (sv == null) return;
        if (sv instanceof FighterJet) np.startRiding(sv);
        else if (c.seat < 0 && sv instanceof BigTank bt) BigTankWalkTests.putInside(np, bt, -1.2, BigTank.DECK_Y, -9.6);
        else if (sv instanceof Machine m && !m.takeSeat(np, c.seat)) log("dbg T-VIS " + c.name + ": takeSeat " + c.seat + " refused");
    }

    /** The client's vehicle (ridden, or walked in), or null. */
    static Entity cv(Minecraft mc, Case c) {
        if (mc.player == null) return null;
        if (c.seat < 0) return ethan.warmachines.client.InsideTank.tank();
        return mc.player.getVehicle();
    }

    /** Every client tick: the vehicle stays still, nose north; the look is held. */
    static final String TIP = "captain_tip";
    static final float TIP_PITCH = 12f;

    static void hold(Minecraft mc, Case c, float look) {
        Entity v = cv(mc, c);
        if (v == null) return;
        v.setYRot(180f); v.yRotO = 180f;
        if (TIP.equals(c.type)) { v.setXRot(TIP_PITCH); v.xRotO = TIP_PITCH; }
        v.setDeltaMovement(Vec3.ZERO);
        if (v instanceof Machine m) { m.yBodyRot = 180f; m.yBodyRotO = 180f; }
        float yaw = 180f + look;
        mc.player.setYRot(yaw); mc.player.yRotO = yaw;
        mc.player.setYHeadRot(yaw); mc.player.yHeadRotO = yaw;
        mc.player.setXRot(0f); mc.player.xRotO = 0f;
    }

    static boolean picked(Case c) {
        if (PICK == null || PICK.isEmpty()) return true;
        for (String s : PICK.split(",")) if (s.trim().equals(c.name)) return true;
        return false;
    }

    /** Runs one tick of the checks; true when all are done. */
    public static boolean tick(Minecraft mc, BlockPos va) {
        var server = mc.getSingleplayerServer();
        t++;
        if (ci < 0) {
            if (t == 1) {
                o = va.offset(0, 4, 0);
                server.execute(() -> {
                    var np = JetViewTests.gp(mc);
                    ServerLevel l = np.level();
                    if (np.getVehicle() != null) np.stopRiding();
                    clearMachines(l);
                    BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
                    for (int x = -48; x <= 48; x++) for (int z = -48; z <= 48; z++) {
                        l.setBlock(o.offset(x, -1, z), grass, 2);
                        for (int y = 0; y <= 24; y++) if (!l.getBlockState(o.offset(x, y, z)).isAir()) l.setBlock(o.offset(x, y, z), air, 2);
                    }
                    // markers: red ahead (north), blue left (west), yellow right (east), white behind, green on the diagonals
                    int[][] mk = {{0, -34}, {-34, 0}, {34, 0}, {0, 34}, {-24, -24}, {24, -24}};
                    BlockState[] col = {Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState(), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.BLUE).defaultBlockState(), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.YELLOW).defaultBlockState(),
                            Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.WHITE).defaultBlockState(), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIME).defaultBlockState(), Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIME).defaultBlockState()};
                    for (int k = 0; k < mk.length; k++)
                        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 0; y < 9; y++) l.setBlock(o.offset(mk[k][0] + dx, y, mk[k][1] + dz), col[k], 2);
                    np.setPermanentlyInvulnerable(true);
                    if (ethan.warmachines.Doom.isDoom(np)) { ethan.warmachines.Doom.deactivate(np, false); log("dbg T-VIS the Mask of Doom was on: taken off"); }
                    np.removeAllEffects();
                    np.setHealth(np.getMaxHealth());
                    ethan.warmachines.War.setActive(false);
                    JetViewTests.cmd(mc, "time set 6000");
                    JetViewTests.cmd(mc, "weather clear");
                    np.teleportTo(at(4, 0, 6).x, at(4, 0, 6).y, at(4, 0, 6).z);
                    log("dbg T-VIS arena at " + o);
                });
                clouds0 = mc.options.cloudStatus().get();
                mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.gui.hud.getChat().clearMessages(false);   // no earlier test's chat lines in the pictures
                worstAhead = worstSide = 0; bad = 0; measured = 0;
                sum.setLength(0); fails.setLength(0);
                flags(false, false);
            }
            if (t >= 40) { ci = 0; li = 0; t = 0; }
            return false;
        }
        if (ci >= CASES.length) return finish(mc);
        Case c = CASES[ci];
        if (!picked(c)) { ci++; t = 0; return false; }
        // seat the player: spawn at t 1, board at t 6, wait for the client to have him in it (up to 10 s)
        if (li == 0 && t <= 300 && waitT == 0) {
            if (t == 1) { server.execute(() -> seat(mc, c)); JetViewTests.cmd(mc, "time set 6000"); RiderView.lastEye = RiderView.lastLift = 0; }
            if (t == 6) server.execute(() -> board(mc, c));
            if (t > 8 && cv(mc, c) != null) { waitT = t; t = 0; return false; }
            if (t == 300) {
                log("FAIL T-VIS " + c.name + ": the player never got into the seat");
                fails.append(c.name).append(" never seated; ");
                bad++;
                ci++; li = 0; t = 0; waitT = 0;
            }
            return false;
        }
        float look = c.looks[li];
        String label = c.labels[li];
        hold(mc, c, look);
        if (c.type.startsWith("captain") && sv != null) {
            // vis runs 4 and 5: the Captain's helicopter takes an AI pilot and lifted off (30 blocks up, turning) while the
            // pictures were taken; it is held on the ground where it was put, nose north
            Entity h = sv;
            server.execute(() -> {
                Vec3 a = at(0, 0, 0);
                h.snapTo(a.x, a.y, a.z, 180f, TIP.equals(c.type) ? TIP_PITCH : 0f);
                h.setDeltaMovement(Vec3.ZERO);
                h.needsSync = true;
            });
        }
        if (cv(mc, c) == null) {
            log("FAIL T-VIS " + c.name + " " + label + ": the player left the seat");
            fails.append(c.name).append(" left the seat; ");
            bad++;
            flags(false, false);
            ci++; li = 0; t = 0; waitT = 0;
            return false;
        }
        String base = "phase11d-vis-" + c.name + "-" + label;
        // the new view: with, without, with, without; then the old view the same way
        int w = li == 0 ? 30 : 10;   // the first look waits for the chunks and the seat camera to settle
        if (t == 1) { flags(false, false); mc.gui.hud.getChat().clearMessages(false); }   // no chat lines over the view
        if (t == w + 4) {
            JetViewTests.capture(mc, 0);
            fovSeen = mc.gameRenderer.mainCamera().getFov();
            eyeSeen = RiderView.lastEye; liftSeen = RiderView.lastLift; hand0 = RiderView.handHidden + JetView.handHidden;
            Entity cvv = cv(mc, c);
            if (cvv != null) {
                var cam = mc.gameRenderer.mainCamera().position();
                camSeen = String.format(Locale.ROOT, "client seat %d, camera from the vehicle %.2f %.2f %.2f, vehicle yaw %.1f y %.2f, his yaw %.1f pitch %.1f",
                        cvv instanceof Machine mm ? mm.seatNumberOf(mc.player) : -9, cam.x - cvv.getX(), cam.y - cvv.getY(), cam.z - cvv.getZ(),
                        cvv.getYRot(), cvv.getY() - o.getY(), mc.player.getYRot(), mc.player.getXRot());
            }
        }
        if (t == w + 12) handSeen = RiderView.handHidden + JetView.handHidden > hand0;
        if (t == w + 6) flags(true, false);
        if (t == w + 14) JetViewTests.capture(mc, 1);
        if (t == w + 16) flags(false, false);
        if (t == w + 24) JetViewTests.capture(mc, 4);
        if (t == w + 26) JetViewTests.shot(mc, base + "-new.png");
        if (t == w + 30) flags(true, false);
        if (t == w + 38) JetViewTests.capture(mc, 5);
        if (t == w + 40) flags(false, true);
        if (t == w + 54) JetViewTests.capture(mc, 2);
        if (t == w + 56 && li == 0) JetViewTests.shot(mc, base + "-old.png");
        if (t == w + 60) flags(true, true);
        if (t == w + 68) JetViewTests.capture(mc, 3);
        if (t == w + 70) flags(false, true);
        if (t == w + 78) {
            oldA = JetViewTests.frames[2]; JetViewTests.capture(mc, 2);
        }
        if (t == w + 80) flags(true, true);
        if (t == w + 88) { oldB = JetViewTests.frames[3]; JetViewTests.capture(mc, 3); }
        if (t == w + 90) flags(false, false);
        if (t == w + 104) {
            boolean[] g = JetViewTests.got;
            if (!(g[0] && g[1] && g[2] && g[3] && g[4] && g[5])) {
                log("FAIL T-VIS " + c.name + " " + label + ": frames not captured");
                fails.append(c.name).append(" ").append(label).append(" frames missing; ");
                bad++;
            } else {
                int[][] f = JetViewTests.frames;
                double sNew = band(f[0], f[4], f[1], f[5]), sOld = band(oldA, f[2], oldB, f[3]);
                double bNew = JetViewTests.share4(f[0], f[4], f[1], f[5], 0.6);
                String where = JetViewTests.lastBox;
                double bOld = JetViewTests.share4(oldA, f[2], oldB, f[3], 0.6);
                boolean ahead = label.equals("ahead") || label.equals("out");
                double lim = ahead ? AHEAD_MAX : SIDE_MAX;
                boolean ok = sNew >= 0 && sNew <= lim;
                if (ahead) worstAhead = Math.max(worstAhead, sNew); else worstSide = Math.max(worstSide, sNew);
                measured++;
                if (!ok) { bad++; fails.append(c.name).append(" ").append(label).append(" ").append(pc(sNew)).append("; "); }
                log("vis " + c.name + " " + label + ": view band new " + pc(sNew) + " old " + pc(sOld) + "; middle box new " + pc(bNew) + " (where: " + where + ") old " + pc(bOld)
                        + "; field of view " + String.format(Locale.ROOT, "%.0f", fovSeen) + ", eye " + String.format(Locale.ROOT, "%.2f", eyeSeen) + " lifted " + String.format(Locale.ROOT, "%.2f", liftSeen)
                        + ", hand " + (handSeen ? "hidden" : "drawn") + (ok ? "" : " OVER " + pc(lim)) + "; " + camSeen);
                sum.append(String.format(Locale.ROOT, " %s %s %s (old %s; box %s, old %s);", c.name, label, pc(sNew), pc(sOld), pc(bNew), pc(bOld)));
            }
            li++; t = 0;
            if (li >= c.looks.length) {
                li = 0; waitT = 0; ci++;
                server.execute(() -> {
                    var np = JetViewTests.gp(mc);
                    if (np.getVehicle() != null) np.stopRiding();
                    if (ethan.warmachines.Inside.isInside(np)) ethan.warmachines.Inside.leave(np, false);
                });
            }
        }
        return false;
    }

    static int[] oldA, oldB;

    static boolean finish(Minecraft mc) {
        flags(false, false);
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var np = JetViewTests.gp(mc);
            if (np.getVehicle() != null) np.stopRiding();
            if (ethan.warmachines.Inside.isInside(np)) ethan.warmachines.Inside.leave(np, false);
            clearMachines(np.level());
        });
        if (clouds0 != null) mc.options.cloudStatus().set(clouds0);
        boolean ok = bad == 0 && measured > 0;
        log((ok ? "PASS" : "FAIL") + " T-VIS: from every seat the vehicle's own parts cover at most " + pc(worstAhead) + " of the view band (the middle 60% of the screen's width, from the horizon up) looking ahead (want at most "
                + pc(AHEAD_MAX) + ") and " + pc(worstSide) + " looking to the sides (want at most " + pc(SIDE_MAX) + "); " + measured + " looks measured" + (fails.length() > 0 ? "; over: " + fails : ""));
        log("T-VIS all:" + sum);
        var C = ethan.warmachines.PerfStats.CLIENT;
        double a = C.avgMs("rider-view"), m = C.maxMs("rider-view");
        boolean pok = a >= 0 && a < 0.2;
        log((pok ? "PASS" : "FAIL") + " T-VIS cost: the rider view costs avg " + String.format(Locale.ROOT, "%.4f", a) + " max " + String.format(Locale.ROOT, "%.3f", m) + " ms a frame (want avg under 0.2)");
        ci = -1; li = 0; t = 0; waitT = 0;
        return true;
    }
}
