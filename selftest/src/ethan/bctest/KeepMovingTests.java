package ethan.bctest;

import ethan.warmachines.WarManager;
import ethan.warmachines.entity.Machine;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * War phase 11F (manager's addendum, 15 Oct):
 * <ul>
 * <li>T-E14 the war's ground machines never stand still ({@code WarManager.keepMoving}): after the launch every army
 * ground machine is sampled at 10, 30, 60, 120 and 300 s; none moves under 3 blocks AND drives under 6 blocks in all
 * between two samples (except one
 * destroyed, one a player rides, one docked in the big tank's bay, the big tank standing for its ramp, a unit that is
 * done, and a machine that had not left yet at the first of the two); none is still inside the base's walls after 60 s;
 * none sits in water or inside blocks at two samples in a row; the roam drives are counted; the big tank still launched
 * its bay tanks and a transport still unloaded.</li>
 * <li>T-E15 (the scripted war only) the player gets into a war Humvee or truck out on the road: he rides as a passenger
 * (Ethan, 15 Oct: he never drives), the AI driver keeps the wheel and it keeps going (3+ blocks while he sits 3 s); he
 * gets out: still the AI driver, and it drives on, 5+ blocks in the 15 s after.</li>
 * </ul>
 * Judged on server game time (the client may run ahead or behind).
 */
public final class KeepMovingTests {
    private KeepMovingTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }

    private static final long[] AT = {200, 600, 1200, 2400, 6000};
    private static final List<Map<UUID, WarManager.GroundSample>> SAMPLES = new ArrayList<>();
    private static int next;
    private static boolean judged;
    private static final List<String> still = new ArrayList<>(), inBase = new ArrayList<>(), wet = new ArrayList<>();
    private static int roams0, bays0, unloads0;

    public static void newWar() {
        SAMPLES.clear(); next = 0; judged = false;
        still.clear(); inBase.clear(); wet.clear();
        roams0 = WarManager.roams; bays0 = WarManager.baysLaunched; unloads0 = WarManager.unloads;
        e15 = 0; e15Veh = null; e15Ai = null; e15Done = false; e15Seat = false; e15Took = false;
    }

    /** Every client tick of the war; warTicks = server game time since the launch; over = the war ended. */
    public static void tick(Minecraft mc, long warTicks, boolean over) {
        if (judged) return;
        if (next < AT.length && warTicks >= AT[next] && !over) {
            final int k = next++;
            mc.getSingleplayerServer().execute(() -> sample(mc.getSingleplayerServer().overworld(), k));
        }
        if (next >= AT.length && SAMPLES.size() >= AT.length || over && warTicks > 200) {
            judged = true;
            mc.getSingleplayerServer().execute(KeepMovingTests::judge);
        }
    }

    private static String name(WarManager.GroundSample s) {
        return s.role().toLowerCase(Locale.ROOT) + " at " + (int) s.pos().x + "," + (int) s.pos().y + "," + (int) s.pos().z;
    }

    private static void sample(ServerLevel l, int k) {
        Map<UUID, WarManager.GroundSample> now = new LinkedHashMap<>();
        for (var s : WarManager.groundSamples(l)) now.put(s.id(), s);
        int alive = 0, out = 0, water = 0, wall = 0;
        for (var s : now.values()) if (s.alive()) { alive++; if (!s.inBase()) out++; if (s.water()) water++; if (s.inWall()) wall++; }
        log("dbg T-E14 sample at " + AT[k] / 20 + " s: " + alive + " ground machines alive, " + out + " outside the base, in water " + water + ", inside blocks " + wall + ", roams so far " + (WarManager.roams - roams0));
        if (k > 0 && SAMPLES.size() == k) {
            var prev = SAMPLES.get(k - 1);
            for (var s : now.values()) {
                var p = prev.get(s.id());
                if (p == null || !s.alive() || !p.alive()) continue;
                boolean excused = s.player() || p.player() || s.docked() || p.docked() || s.done() || p.done() || !p.departed();
                double moved = s.pos().subtract(p.pos()).horizontalDistance(), drove = s.odo() - p.odo();
                // still = it got under 3 blocks away AND drove under 6 blocks in all (a big tank shuffling 8 forward and 8 back
                // at its firing place ends where it began but is never stationary)
                if (moved < 3 && drove < 6 && !excused) still.add(name(s) + " moved " + String.format(Locale.ROOT, "%.1f", moved) + " (drove " + String.format(Locale.ROOT, "%.1f", drove) + ") from " + AT[k - 1] / 20 + " to " + AT[k] / 20 + " s (stage " + s.stage() + ")");
                if ((s.water() && p.water() || s.inWall() && p.inWall()) && moved < 3 && !s.docked()) wet.add(name(s) + (s.water() ? " in water" : " inside blocks") + " at " + AT[k - 1] / 20 + " and " + AT[k] / 20 + " s");
            }
        }
        if (AT[k] >= 1200) for (var s : now.values()) if (s.alive() && s.inBase() && !s.docked() && !s.player() && AT[k] == 1200) inBase.add(name(s) + " (stage " + s.stage() + ", left " + s.departed() + ")");
        while (SAMPLES.size() < k) SAMPLES.add(new HashMap<>());
        SAMPLES.add(now);
    }

    private static void judge() {
        int roams = WarManager.roams - roams0, bays = WarManager.baysLaunched - bays0, unloads = WarManager.unloads - unloads0;
        boolean ok = still.isEmpty() && inBase.isEmpty() && wet.isEmpty() && bays > 0 && unloads > 0 && SAMPLES.size() >= 3;
        pass(ok, "T-E14 the war's ground machines keep moving: samples " + SAMPLES.size() + " (at 10, 30, 60, 120, 300 s); still for a whole gap " + (still.isEmpty() ? "none" : still.size() + ": " + String.join("; ", still.subList(0, Math.min(8, still.size()))))
                + "; inside the base after 60 s " + (inBase.isEmpty() ? "none" : inBase.size() + ": " + String.join("; ", inBase.subList(0, Math.min(8, inBase.size()))))
                + "; in water or blocks twice " + (wet.isEmpty() ? "none" : String.join("; ", wet)) + "; roam drives " + roams + " (" + WarManager.roamTicks + " ticks); the big tank's bay launched " + bays
                + " (want 1+), transports unloaded " + unloads + " (want 1+)");
    }

    // ------------------------------------------------------------------ T-E15
    private static int e15;
    private static long e15At;
    private static Machine e15Veh;
    private static Entity e15Ai;
    private static Vec3 e15Exit;
    private static boolean e15Done, e15Took, e15Seat;
    private static double e15Rode, e15Odo;
    private static int wheels0;

    /** The scripted war only: from 90 s (server time since the launch). Returns true when done. */
    public static boolean playerOut(Minecraft mc, long warTicks) {
        if (e15Done) return true;
        var srv = mc.getSingleplayerServer();
        if (e15 == 0 && warTicks >= 1800) {
            e15 = 1; e15At = -1;
            srv.execute(() -> {
                ServerLevel l = srv.overworld();
                ServerPlayer np = JetViewTests.gp(mc);
                Machine pick = null;
                for (var s : WarManager.groundSamples(l)) {
                    if (!s.alive() || s.inBase() || s.done() || s.player() || !s.role().equals("GUN_HUMVEE") && !s.role().equals("TRANSPORT")) continue;
                    if (l.getEntity(s.id()) instanceof Machine m && m.driverOccupant() != null && !(m.driverOccupant() instanceof net.minecraft.world.entity.player.Player)) { pick = m; break; }
                }
                if (pick == null) { log("dbg T-E15 no war Humvee or truck out on the road with an AI driver at 90 s"); e15 = 9; return; }
                e15Veh = pick; e15Ai = pick.driverOccupant(); wheels0 = Machine.wheelsBack;
                np.setGameMode(GameType.SURVIVAL);
                np.setPermanentlyInvulnerable(true);
                np.teleportTo(pick.getX() + 3, pick.getY() + 1, pick.getZ());
                pick.interact(np, net.minecraft.world.InteractionHand.MAIN_HAND, new Vec3(1.0, 1.0, 0.0));
                e15Took = np.getVehicle() == pick && pick.getControllingPassenger() != np && pick.driverOccupant() == e15Ai;
                e15Exit = pick.position();
                e15Odo = WarManager.odometer(pick);
                log("dbg T-E15 he got into a " + pick.getType().toShortString() + " at " + pick.blockPosition().toShortString() + ": aboard " + (np.getVehicle() == pick) + ", at the wheel " + (pick.getControllingPassenger() == np) + ", the AI driver " + (pick.driverOccupant() == e15Ai ? "still at the wheel" : e15Ai.getVehicle() == pick ? "in a rear seat" : "out"));
                e15At = l.getGameTime();
                e15 = 2;
            });
            return false;
        }
        if (e15 == 9) { pass(false, "T-E15 no war Humvee or truck with an AI driver out on the road at 90 s to test"); e15Done = true; return true; }
        if (e15 == 2 && e15At > 0 && srv.overworld().getGameTime() >= e15At + 60) {
            e15 = 3;
            srv.execute(() -> {
                ServerPlayer np = JetViewTests.gp(mc);
                // how far it got, or how far it drove in all (a truck turning round at its stop drives, not stands)
                e15Rode = Math.max(e15Veh.position().subtract(e15Exit).horizontalDistance(), WarManager.odometer(e15Veh) - e15Odo);
                np.stopRiding();
                e15Exit = e15Veh.position();
                e15Odo = WarManager.odometer(e15Veh);
                e15At = srv.overworld().getGameTime();
                e15 = 4;
            });
            return false;
        }
        if (e15 == 4 && srv.overworld().getGameTime() >= e15At + 40 && !e15Seat) {
            e15Seat = true;
            srv.execute(() -> {
                boolean back = e15Veh.driverOccupant() == e15Ai;
                log("dbg T-E15 2 s after he got out: the AI driver back at the wheel " + back + " (" + (Machine.wheelsBack - wheels0) + " retakes)");
            });
            WarTests.observe(mc);   // back to the spectator's view over the war
            return false;
        }
        if (e15 == 4 && srv.overworld().getGameTime() >= e15At + 300) {
            e15 = 5;
            srv.execute(() -> {
                boolean alive = e15Veh.isAlive();
                // how far it got from where he got out, or how far it drove in all (going back and forth counts: never stationary)
                double moved = Math.max(e15Veh.position().subtract(e15Exit).horizontalDistance(), WarManager.odometer(e15Veh) - e15Odo);
                boolean back = e15Veh.driverOccupant() == e15Ai;
                pass(e15Took && (back || !alive) && (moved >= 5 || !alive) && (e15Rode >= 3 || !alive), "T-E15 he got into a war " + e15Veh.getType().toShortString() + " as a passenger with the AI driver at the wheel " + e15Took
                        + ", it went " + String.format(Locale.ROOT, "%.1f", e15Rode) + " blocks with him aboard in 3 s (want 3+), he got out: the AI driver at the wheel " + back + ", it drove "
                        + String.format(Locale.ROOT, "%.1f", moved) + " blocks in the 15 s after (want 5+)" + (alive ? "" : " (destroyed meanwhile)"));
                e15Done = true;
            });
        }
        return e15Done;
    }
}
