package ethan.bctest;

import ethan.warmachines.War;
import ethan.warmachines.WarBuild;
import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.FighterJet;
import ethan.warmachines.entity.Machine;
import ethan.warmachines.entity.Tank;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Locale;

/**
 * Ethan, 16 Oct 2026 ("make it so I can take out and ride any of the jets in the hangars"; "I should be able to drive the
 * tanks, but that is it, the mini tanks not the big one"). BCTEST_ONLY=drive on "War world" (Fort Iron built); also in full runs.
 * <ul>
 * <li>T-DR1 a jet parked in a hangar: his right-click puts him in its pilot's seat; W alone rolls it out of the hangar
 *     (picture hangar_jet.png);</li>
 * <li>T-DR2 a small tank in the tank yard with an AI soldier at the wheel: his right-click puts him at the wheel (the
 *     soldier gets out); W drives it (picture drive_tank.png);</li>
 * <li>T-DR3 the big tank still never takes him as its driver.</li>
 * </ul>
 */
public final class DriveTests {
    private DriveTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }

    private static int t, step;
    private static boolean flag0;
    private static GameType mode0;
    private static Vec3 back;
    private static volatile Machine veh;
    private static volatile Vec3 start;
    private static volatile String took = "", what = "";
    private static volatile boolean tookOk, busy;
    private static volatile double moved;
    private static volatile float yaw;

    private static void next() { step++; t = 0; }

    public static boolean tick(Minecraft mc) {
        t++;
        if (mc.player == null) return false;
        if (busy) return false;
        switch (step) {
            case 0 -> {   // T-DR1 a hangar jet
                if (t == 1) {
                    flag0 = Machine.TEST_PLAYER_MAY_DRIVE;
                    Machine.TEST_PLAYER_MAY_DRIVE = false;
                    busy = true;
                    run(mc, () -> {
                        try {
                            ServerPlayer sp = gp(mc);
                            ServerLevel l = sp.level();
                            if (War.active()) War.callOff(l.getServer());
                            mode0 = sp.gameMode.getGameModeForPlayer(); back = sp.position();
                            if (sp.getVehicle() != null) sp.stopRiding();
                            sp.setGameMode(GameType.SURVIVAL);
                            sp.setPermanentlyInvulnerable(true);
                            Vec3 bc = Vec3.atCenterOf(WarBuild.baseCentre);
                            FighterJet j = l.getEntitiesOfClass(FighterJet.class, new AABB(bc, bc).inflate(160, 60, 160), e -> e.isAlive() && !e.isVehicle() && e.onGround())
                                    .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(bc))).orElse(null);
                            if (j == null) { took = "no jet parked in the hangars"; veh = null; return; }
                            board(sp, j);
                            took = "a jet at " + j.blockPosition().toShortString() + ": " + what;
                        } catch (Throwable e) { took = "error " + e; veh = null; }
                        finally { busy = false; }
                    });
                    return false;
                }
                if (veh == null) { pass(false, "T-DR1 he takes a hangar jet out: " + took); next(); return false; }
                // drive run 3: held 6 s it crossed the runway into the base's wall (the eye in the wall, the picture black): 4.5 s
                drive(mc, t, 40, 130, "hangar_jet.png");
                if (t == 140) {
                    measure(mc);
                    return false;
                }
                if (t >= 142) {
                    pass(tookOk && moved >= 12, "T-DR1 he takes a hangar jet out: " + took + "; W alone rolled it " + String.format(Locale.ROOT, "%.1f", moved) + " blocks in 4.5 s (want 12+); the cockpit eye pulled out of a wall in " + ethan.warmachines.client.JetView.eyePulled + " frames, the nose stopped at a wall " + FighterJet.noseStops + " times; pictures hangar_jet.png, hangar_jet_seat.png");
                    getOut(mc);
                    next();
                }
            }
            case 1 -> {   // T-DR2 a small tank in the tank yard, an AI soldier at the wheel
                if (t == 1) {
                    busy = true;
                    run(mc, () -> {
                        try {
                            ServerPlayer sp = gp(mc);
                            ServerLevel l = sp.level();
                            Vec3 bc = Vec3.atCenterOf(WarBuild.baseCentre);
                            Tank tk = l.getEntitiesOfClass(Tank.class, new AABB(bc, bc).inflate(160, 60, 160), e -> e.isAlive() && !(e instanceof BigTank) && e.getVehicle() == null && !e.isVehicle())
                                    .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(bc))).orElse(null);
                            if (tk == null) { took = "no small tank in the base"; veh = null; return; }
                            tk.crewDriver();   // as in a war: an AI soldier at the wheel
                            boolean ai = tk.driverOccupant() instanceof ethan.warmachines.entity.Soldier;
                            board(sp, tk);
                            Entity d = tk.driverOccupant();
                            took = "a small tank at " + tk.blockPosition().toShortString() + " (an AI soldier at the wheel first " + ai + "): " + what;
                        } catch (Throwable e) { took = "error " + e; veh = null; }
                        finally { busy = false; }
                    });
                    return false;
                }
                if (veh == null) { pass(false, "T-DR2 he drives a small tank: " + took); next(); return false; }
                drive(mc, t, 30, 90, "drive_tank.png");
                if (t == 100) { measure(mc); return false; }
                if (t >= 102) {
                    pass(tookOk && moved >= 3, "T-DR2 he drives a small tank: " + took + "; W drove it " + String.format(Locale.ROOT, "%.1f", moved) + " blocks in 3 s (want 3+); picture drive_tank.png");
                    getOut(mc);
                    next();
                }
            }
            case 2 -> {   // T-DR3 the big tank: never its driver
                if (t == 1) {
                    busy = true;
                    run(mc, () -> {
                        try {
                            ServerPlayer sp = gp(mc);
                            ServerLevel l = sp.level();
                            Vec3 bc = Vec3.atCenterOf(WarBuild.baseCentre);
                            BigTank bt = l.getEntitiesOfClass(BigTank.class, new AABB(bc, bc).inflate(200, 60, 200), Entity::isAlive).stream().findFirst().orElse(null);
                            if (bt == null) { took = "no big tank"; tookOk = false; return; }
                            boolean refused = !bt.takeSeat(sp, 0);
                            tookOk = refused && bt.getControllingPassenger() != sp;
                            if (sp.getVehicle() == bt) sp.stopRiding();
                            took = "the driver's seat refused him " + refused + ", at its controls " + (bt.getControllingPassenger() == sp) + ", it lets a player drive " + bt.playerDrives();
                        } catch (Throwable e) { took = "error " + e; tookOk = false; }
                        finally { busy = false; }
                    });
                    return false;
                }
                if (t >= 3) { pass(tookOk, "T-DR3 the big tank never takes him as its driver: " + took); return done(mc); }
            }
            default -> { return done(mc); }
        }
        return false;
    }

    /** Server: he stands beside it and right-clicks it. */
    private static void board(ServerPlayer sp, Machine m) {
        Vec3 side = Vec3.directionFromRotation(0, m.getYRot() + 90f).scale(m.getBbWidth() / 2 + 1.5);
        Vec3 at = m.position().add(side);
        sp.teleportTo(at.x, m.getY() + 0.5, at.z);
        m.interact(sp, InteractionHand.MAIN_HAND, new Vec3(0, 1.0, 0));
        tookOk = sp.getVehicle() == m && m.getControllingPassenger() == sp;
        Entity d = m.driverOccupant();
        what = "aboard " + (sp.getVehicle() == m) + ", at the controls " + (m.getControllingPassenger() == sp)
                + (m.seatPointMesh(1) != null ? ", the back seat holds " + (m.seatIsFree(1) ? "nobody" : "a soldier") : "") + (d != null && d != sp ? ", the driver's seat holds " + d.getType().toShortString() : "");
        veh = m; start = m.position(); yaw = m.getYRot();
    }

    /** Client: look along it, hold W from `from` to `to`, a picture from behind half way. */
    private static void drive(Minecraft mc, int t, int from, int to, String pic) {
        if (t == 5) { mc.player.setYRot(yaw); mc.player.setXRot(0f); }
        if (t == from) { JetViewTests.hideHud(mc, true); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
        if (t >= from && t < to) mc.options.keyUp.setDown(true);
        // drive runs 1 and 2: the jet's chase picture was all black (the camera in open air, light 15): a picture before it
        // moves and one from the seat as well, to find which view goes black
        if (t == from - 8) { mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); JetViewTests.hideHud(mc, true); }
        if (t == from - 2) { camLog(mc, pic + " (parked)"); JetViewTests.shot(mc, pic.replace(".png", "_parked.png")); }
        if (t == to - 30) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (t == to - 24) { camLog(mc, pic + " (seat)"); JetViewTests.shot(mc, pic.replace(".png", "_seat.png")); }
        if (t == to - 18) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (t == to - 6) {
            camLog(mc, pic);
            JetViewTests.shot(mc, pic);
        }

        if (t == to) { mc.options.keyUp.setDown(false); mc.options.setCameraType(CameraType.FIRST_PERSON); JetViewTests.hideHud(mc, false); }
    }

    private static void camLog(Minecraft mc, String pic) {
        var c = mc.gameRenderer.mainCamera();
        var cam = c.position();
        var bp = net.minecraft.core.BlockPos.containing(cam);
        log("dbg " + pic + ": camera at " + String.format(Locale.ROOT, "%.1f %.1f %.1f yaw %.1f pitch %.1f", cam.x, cam.y, cam.z, c.yRot(), c.xRot()) + " in " + mc.level.getBlockState(bp) + ", light " + mc.level.getMaxLocalRawBrightness(bp)
                + ", the vehicle at " + (mc.player.getVehicle() == null ? "none" : mc.player.getVehicle().blockPosition().toShortString()) + ", jet view " + ethan.warmachines.client.JetView.modeShown + " " + String.format(Locale.ROOT, "%.1f", ethan.warmachines.client.JetView.lastDist)
                + ", fps " + mc.getFps());
    }

    private static void measure(Minecraft mc) {
        busy = true;
        run(mc, () -> { Machine m = veh; moved = m == null ? 0 : m.position().subtract(start).horizontalDistance(); busy = false; });
    }

    private static void getOut(Minecraft mc) {
        run(mc, () -> { ServerPlayer sp = gp(mc); if (sp.getVehicle() != null) sp.stopRiding(); });
    }

    private static boolean done(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        JetViewTests.hideHud(mc, false);
        Machine.TEST_PLAYER_MAY_DRIVE = flag0;
        run(mc, () -> {
            ServerPlayer sp = gp(mc);
            if (sp.getVehicle() != null) sp.stopRiding();
            if (back != null) sp.teleportTo(back.x, back.y, back.z);
            if (mode0 != null) sp.setGameMode(mode0);
        });
        return true;
    }
}
