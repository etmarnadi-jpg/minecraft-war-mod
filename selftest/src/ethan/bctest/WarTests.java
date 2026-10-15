package ethan.bctest;

import ethan.warmachines.Flag;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Radio;
import ethan.warmachines.Side;
import ethan.warmachines.War;
import ethan.warmachines.WarBuild;
import ethan.warmachines.WarManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.*;

/**
 * War phase 11 (SPEC-11): the war itself, in the real built city and base (the full run builds them first; the quick runs
 * BCTEST_ONLY=war and =fair use the copy testworld/"War world" and its warwar.sites).
 * <ul>
 * <li>T-F1 the red and blue buttons, the radio and /war launch|stop each start and stop the war (state, the war manager, the
 *     status sign, the launch counter that the chat line comes with);</li>
 * <li>T-F2 a 5-minute war: a city fighter dies, a military unit within 60 of the wall, a tank through the gate, a jet with 2
 *     strafing passes, no war manager errors, no "Can't keep up" over 2 s, the heap under 80%, the war systems' cost;</li>
 * <li>T-F3 the big tank with its crew from the base to the city's gate, never stuck for more than 10 s;</li>
 * <li>T-F4 the war called off in the middle of the battle: everyone goes home, jets land or circle;</li>
 * <li>T-F5 all the city's fighters killed: VICTORY, PEACE;</li>
 * <li>T-F6 (BCTEST_ONLY=fair, BCTEST_SEED=n): one AI-only war with no player (an invulnerable spectator watches), 12
 *     minutes at most, the counts every minute, the winner;</li>
 * <li>T-F7 the pictures phase11-*.png.</li>
 * </ul>
 */
public final class WarTests {
    private WarTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }
    static void cmd(Minecraft mc, String c) { run(mc, () -> JetViewTests.cmd(mc, c)); }
    static ServerLevel level(Minecraft mc) { return mc.getSingleplayerServer().overworld(); }
    static long now(Minecraft mc) { return level(mc).getGameTime(); }
    static String f1(double d) { return String.format(Locale.ROOT, "%.1f", d); }

    private static int step = 0, t = 0;
    private static boolean fair;
    private static long launchedAt = -1;

    public static boolean tick(Minecraft mc, BlockPos va, boolean fairRun) {
        fair = fairRun;
        t++;
        aim(mc);
        picTick(mc);
        try {
            if (fair) return fairTick(mc);
            switch (step) {
                case 0 -> { if (setup(mc)) next(); }
                case 1 -> { if (triggers(mc)) next(); }
                case 2 -> { if (settle(mc, 1800)) next(); }
                case 3 -> { if (bigWar(mc)) next(); }
                case 4 -> { if (callOff(mc)) next(); }
                case 5 -> { if (victory(mc)) next(); }
                case 6 -> { if (finish(mc)) { next(); return true; } }
                default -> { return true; }
            }
        } catch (RuntimeException e) {
            log("FAIL T-F step " + step + " threw " + e);
            e.printStackTrace();
            next();
        }
        return false;
    }

    private static void next() { step++; t = 0; }

    // ------------------------------------------------------------------ the camera
    private static Vec3 lookAt;
    private static void face(Minecraft mc, Vec3 from, Vec3 to, GameType mode) {
        lookAt = to;
        run(mc, () -> {
            ServerPlayer p = gp(mc);
            if (ethan.warmachines.Doom.isDoom(p)) ethan.warmachines.Doom.deactivate(p, false);
            if (p.gameMode.getGameModeForPlayer() != mode) p.setGameMode(mode);
            p.teleportTo(from.x, from.y, from.z);
            p.setDeltaMovement(Vec3.ZERO);
        });
    }
    private static void aim(Minecraft mc) {
        if (lookAt == null || mc.player == null) return;
        if (mc.player.isSpectator()) { mc.player.getAbilities().flying = true; mc.player.setDeltaMovement(Vec3.ZERO); }
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, lookAt);
    }
    /** The watcher's place: over the road, between the base and the city, 130 up (an invulnerable spectator). */
    private static void observe(Minecraft mc) {
        face(mc, WarBuild.world(false, 0, 130, 230), WarBuild.world(false, 0, 10, 60), GameType.SPECTATOR);
    }

    // pictures: one at a time, each with its own wait for the chunks to draw
    private record Pic(String name, Vec3 from, Vec3 to, int delay, boolean hud) {}
    private static final ArrayDeque<Pic> PICS = new ArrayDeque<>();
    private static final List<String> taken = new ArrayList<>();
    private static final Set<String> asked = new HashSet<>();
    private static Pic cur;
    private static int picT;
    private static void pic(String name, Vec3 from, Vec3 to, int wait, boolean hud) {
        if (!asked.add(name)) return;
        PICS.add(new Pic(name, from, to, wait, hud));
    }
    private static int picHeld;
    private static boolean jetInView(Pic p) {
        Vec3 look = p.to.subtract(p.from).normalize();
        for (Vec3 jp : WarManager.jetPositions()) {
            Vec3 v = jp.subtract(p.from);
            double d = v.length();
            if (d > 20 && d < 75 && v.normalize().dot(look) > Math.cos(Math.toRadians(25))) return true;   // near enough to be drawn
        }
        return false;
    }
    private static boolean picBusy() { return cur != null || !PICS.isEmpty(); }
    private static void picTick(Minecraft mc) {
        if (cur == null) {
            if (PICS.isEmpty()) return;
            cur = PICS.poll();
            picT = 0;
            face(mc, cur.from, cur.to, GameType.SPECTATOR);
            log("dbg picture " + cur.name + " from " + f1(cur.from.x) + " " + f1(cur.from.y) + " " + f1(cur.from.z));
        }
        picT++;
        // the jets' picture waits (up to a minute) until a jet flies inside the view, under 75 blocks away (farther ones are not drawn)
        if (cur.name.startsWith("phase11-air") && picT == cur.delay - 1 && !jetInView(cur) && picHeld++ < 1200) picT--;
        if (picT == cur.delay && !cur.hud) JetViewTests.hideHud(mc, true);
        if (picT == cur.delay + 4) { JetViewTests.shot(mc, cur.name + ".png"); taken.add(cur.name); }
        if (picT == cur.delay + 30) {
            JetViewTests.hideHud(mc, false);
            cur = null;
            if (PICS.isEmpty()) observe(mc);
        }
    }

    // ------------------------------------------------------------------ counting
    static List<LivingEntity> cityFighters(ServerLevel l) {
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(250, 90, 250), e -> e.isAlive()
                && Side.of(e) == Side.Team.CITY && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)))
            if (Math.hypot(e.getX() - c.x, e.getZ() - c.z) <= 250) out.add(e);
        return out;
    }

    static final String[] WAR_SYSTEMS = {"warmanager", "soldier", "defender", "golems", "militia", "cannon", "ballista", "catapult", "trebuchet", "cleric",
            "howitzer", "artillery", "transport", "bigtank", "bigtank-inside", "bigtank-hit", "jet", "jet-flight", "heli", "heli-flight", "parachute",
            "flag", "war-scoreboard", "war-sounds", "radar", "radar-wall", "smoke", "flares", "sandbags"};
    static double warCost(StringBuilder sb) {
        double sum = 0;
        for (String k : WAR_SYSTEMS) {
            double a = PerfStats.SERVER.avgMs(k);
            if (a <= 0) continue;
            sum += a;
            if (a >= 0.2) sb.append(' ').append(k).append('=').append(String.format(Locale.ROOT, "%.2f", a));
        }
        return sum;
    }
    static int warEntities(ServerLevel l) {
        int n = 0;
        for (var e : l.getAllEntities()) if (e.isAlive() && (e.entityTags().contains("war_unit") || e instanceof LivingEntity le && Side.of(le) == Side.Team.CITY
                && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager))) n++;
        return n;
    }

    private static double heapMax;
    private static double heapNow(boolean gc) {
        if (gc) System.gc();
        Runtime r = Runtime.getRuntime();
        return (r.totalMemory() - r.freeMemory()) * 100.0 / r.maxMemory();
    }

    // ------------------------------------------------------------------ setup
    private static boolean setup(Minecraft mc) {
        if (t == 1) {
            WarBuildTestsAccess.server = mc.getSingleplayerServer();
            log("dbg war tests: city " + WarBuild.cityCentre + " rot " + WarBuild.cityRot + ", base " + WarBuild.baseCentre + ", red button " + WarBuild.redButton() + ", flag " + War.flag());
            if (WarBuild.cityCentre == null || WarBuild.baseCentre == null) { pass(false, "T-F the city and the base are not on record (no warwar.sites): the war tests cannot run"); step = 99; return false; }
            JetViewTests.cmd(mc, "time set 6000"); JetViewTests.cmd(mc, "weather clear");
            JetViewTests.cmd(mc, "gamerule advance_time false");
            run(mc, () -> { var p = gp(mc); p.setPermanentlyInvulnerable(true); p.getInventory().clearContent(); });
            if (War.active()) cmd(mc, "war stop");
        }
        return t > 40;
    }

    // ------------------------------------------------------------------ T-F1
    private static int launches0, warsSeen;
    private static Vec3 standAt(BlockPos button) {
        var l = WarBuildTestsAccess.level();
        Direction f = l.getBlockState(button).getValue(ButtonBlock.FACING);
        BlockPos s = button.relative(f, 1).below(1);
        return new Vec3(s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
    }
    private static void onCheck(String what) {
        boolean ok = War.active() && WarManager.running() && WarBuild.signText().contains("WAR") && War.launches > launches0;
        pass(ok, "T-F1 " + what + " launched the war: active " + War.active() + ", the war manager " + WarManager.running() + " (" + WarManager.lastLine
                + "), the status sign \"" + WarBuild.signText() + "\", launches " + launches0 + " -> " + War.launches + " (the chat line \"WAR! The army is moving out.\" comes with each)");
        launches0 = War.launches;
    }
    private static void offCheck(String what) {
        boolean ok = !War.active() && !WarManager.running() && WarBuild.signText().contains("PEACE") && "CALLED OFF".equals(War.lastResult);
        pass(ok, "T-F1 " + what + " called the war off: active " + War.active() + ", the war manager " + WarManager.running() + ", the status sign \"" + WarBuild.signText() + "\", result " + War.lastResult);
    }
    private static boolean triggers(Minecraft mc) {
        BlockPos red = WarBuild.redButton(), blue = WarBuild.blueButton();
        if (t == 1) {
            launches0 = War.launches;
            if (red == null || blue == null) { pass(false, "T-F1 no buttons on record"); t = 240; }
            else face(mc, standAt(red), Vec3.atCenterOf(red), GameType.SURVIVAL);
        }
        if (red != null) {
            if (t == 30) face(mc, standAt(red), Vec3.atCenterOf(red), GameType.SURVIVAL);
            if (t == 40) mc.options.keyUse.setDown(true);
            if (t == 43) mc.options.keyUse.setDown(false);
            if (t == 140) onCheck("the red button (clicked with the use key)");
            if (t == 150) face(mc, standAt(blue), Vec3.atCenterOf(blue), GameType.SURVIVAL);
            if (t == 170) face(mc, standAt(blue), Vec3.atCenterOf(blue), GameType.SURVIVAL);
            if (t == 180) mc.options.keyUse.setDown(true);
            if (t == 183) mc.options.keyUse.setDown(false);
            if (t == 240) offCheck("the blue button");
        }
        if (t == 260) run(mc, () -> {
            var p = gp(mc);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(ethan.warmachines.ModItems.COMMAND_RADIO));
            Radio.setMode(p, 0);
            Radio.use(p);
        });
        if (t == 360) onCheck("the radio (LAUNCH WAR / CALL OFF, the use key)");
        if (t == 370) run(mc, () -> Radio.use(gp(mc)));
        if (t == 430) offCheck("the radio");
        if (t == 450) cmd(mc, "war launch");
        if (t == 550) onCheck("/war launch");
        if (t == 560) cmd(mc, "war stop");
        if (t == 620) { offCheck("/war stop"); run(mc, () -> gp(mc).getInventory().clearContent()); return true; }
        return false;
    }

    /** Lets the units of the short wars get home (and logs where they are). */
    private static boolean settle(Minecraft mc, int ticks) {
        if (t == 1) observe(mc);
        if (t == ticks) {
            StringBuilder sb = new StringBuilder();
            for (var e : WarManager.homeStats().entrySet()) sb.append(' ').append(e.getKey()).append(' ').append(e.getValue()[1]).append('/').append(e.getValue()[0]);
            log("dbg after the short wars, at home:" + sb + "; jets " + WarManager.jetStages());
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ T-F2, T-F3: the war
    private static int city0, cityMin, tankThroughAt = -1, breachT = -1;
    private static boolean nearWall;
    private static double costMax, msptMax;
    private static int warEnts;
    private static boolean bigWar(Minecraft mc) {
        ServerLevel l = level(mc);
        if (t == 1) { observe(mc); heapMax = 0; costMax = 0; msptMax = 0; checked = false; convoyFrom = null; }
        if (t == 20) { cmd(mc, "war launch"); launchedAt = now(mc); }
        if (t == 140) { city0 = WarManager.citySeenMax; cityMin = city0; log("dbg the war is on: " + WarManager.lastLine + "; city fighters " + city0); }
        if (t > 140 && t % 20 == 0) {
            if (WarManager.cityFighters >= 0) cityMin = Math.min(cityMin, WarManager.cityFighters);
            if (!nearWall) run(mc, () -> { if (militaryNearWall(l)) nearWall = true; });
            if (WarManager.breached && breachT < 0) {
                breachT = t;
                pic("phase11-gate-battle", WarBuild.world(false, 34, 16, 152), WarBuild.world(false, 0, 4, 106), 120, false);
            }
            if (WarManager.tanksInside > 0 && tankThroughAt < 0) tankThroughAt = t;
            if (WarManager.baysLaunched > 0) {
                var bt = WarManager.bigTank();
                if (bt != null) { Vec3 p = bt.position(); Vec3 side = Vec3.directionFromRotation(0, bt.getYRot() + 90).scale(20); pic("phase11-bigtank-bay", p.add(side).add(0, 15, 0), p.add(0, 1, 0), 100, false); }
            }
            if (WarManager.paraDrops > 0 && War.flag() != null && !asked.contains("phase11-paratroopers") && paraAt < 0) paraAt = t;
            if (paraAt > 0 && t - paraAt == 140) { Vec3 f = Vec3.atCenterOf(War.flag()); pic("phase11-paratroopers", f.add(30, 25, 30), f.add(0, 30, 0), 60, false); }
            if (Flag.progress > 0) { Vec3 f = Vec3.atCenterOf(War.flag()); pic("phase11-capture", f.add(12, 8, 12), f, 80, false); }
        }
        // the convoy: the ground vehicle with the most others near it, once they are out of the base, seen from its side
        if (t == 500) run(mc, () -> {
            Vec3 base = WarBuild.world(true, 0, 0, 0);
            List<net.minecraft.world.entity.Entity> cars = new ArrayList<>();
            for (var e : l.getEntities((net.minecraft.world.entity.Entity) null, new AABB(base, base).inflate(400, 120, 400), e -> e.isAlive() && e.entityTags().contains("war_unit")
                    && (e instanceof ethan.warmachines.entity.Tank || e instanceof ethan.warmachines.entity.Humvee || e instanceof ethan.warmachines.entity.Transport || e instanceof ethan.warmachines.entity.TroopTruck)))
                if (Math.hypot(e.getX() - base.x, e.getZ() - base.z) > 45) cars.add(e);
            net.minecraft.world.entity.Entity best = null; int most = -1;
            for (var a : cars) { int n = 0; for (var b : cars) if (a.distanceTo(b) < 30) n++; if (n > most) { most = n; best = a; } }
            if (best != null) {
                Vec3 p = best.position(), fwd = Vec3.directionFromRotation(0, best.getYRot());
                convoyFrom = p.add(Vec3.directionFromRotation(0, best.getYRot() + 90).scale(20)).add(fwd.scale(12)).add(0, 12, 0);
                convoyTo = p.add(fwd.scale(-6)).add(0, 1, 0);
                log("dbg convoy picture: " + most + " vehicles near " + best.getType().toShortString() + " at " + best.blockPosition().toShortString());
            }
        });
        if (t == 520) {
            if (convoyFrom != null) pic("phase11-convoy", convoyFrom, convoyTo, 40, false);
            else pic("phase11-convoy", WarBuild.world(true, -14, 26, -150), WarBuild.world(true, -40, 2, -108), 120, false);
        }
        if (t == 3600) { picHeld = 0; pic("phase11-air-over-city", WarBuild.world(false, 30, 50, 112), WarBuild.world(false, 0, 22, 10), 140, false); }
        if (t == 5400 && breachT < 0) pic("phase11-gate-battle", WarBuild.world(false, 34, 16, 152), WarBuild.world(false, 0, 4, 106), 120, false);
        if (t > 20 && (t - 20) % 1200 == 0) {
            double h = heapNow(true);
            heapMax = Math.max(heapMax, h);
            StringBuilder sb = new StringBuilder();
            double c = warCost(sb);
            double mspt = mc.getSingleplayerServer().getAverageTickTimeNanos() / 1e6;
            costMax = Math.max(costMax, c);
            msptMax = Math.max(msptMax, mspt);
            run(mc, () -> warEnts = warEntities(l));
            log("dbg war minute " + (t - 20) / 1200 + ": " + WarManager.lastLine + " | war systems " + String.format(Locale.ROOT, "%.2f", c) + " ms/tick (" + sb.toString().trim()
                    + "), server " + String.format(Locale.ROOT, "%.1f", mspt) + " ms/tick, war entities " + warEnts + ", heap " + String.format(Locale.ROOT, "%.0f", h) + "% after a GC"
                    + ", big tank " + (WarManager.bigTank() == null ? "gone" : "stage " + WarManager.bigTankStage() + " at " + WarManager.bigTank().blockPosition().toShortString()) + ", jets " + WarManager.jetStages());
        }
        // the checks at 5 minutes, or when the war ends sooner (the army can win in 4)
        if (!checked && (t == 20 + 6000 || !War.active() && t > 200)) {
            checked = true;
            if (t < 20 + 6000) log("dbg the war ended (" + War.lastResult + ") after " + (now(mc) - launchedAt) / 20 + " s, before 5 minutes: the T-F2 and T-F3 checks run now");
            pass(cityMin < city0, "T-F2a a city fighter died in 5 minutes: " + city0 + " at the start, " + cityMin + " at the fewest, " + WarManager.cityFighters + " now");
            pass(nearWall, "T-F2b a military unit came within 60 of the city's wall: " + nearWall);
            pass(WarManager.tanksInside > 0, "T-F2c a tank crossed the ditch and went through the breach: " + WarManager.tanksInside + " tanks through (the gate breached " + WarManager.breached
                    + (WarManager.breached ? " by " + WarManager.breachedBy + " after " + (WarManager.breachAt - launchedAt) / 20 + " s" : "") + ")");
            pass(WarManager.maxJetPasses >= 2, "T-F2d a jet made 2 strafing passes: the most by one jet " + WarManager.maxJetPasses + ", all jets " + WarManager.jetPasses);
            pass(WarManager.errors == 0, "T-F2e no errors in the war manager: " + WarManager.errors + (WarManager.errors > 0 ? " (" + WarManager.lastError + ")" : ""));
            int[] lag = lagAndExceptions(mc);
            pass(lag[0] <= 2000 && lag[1] == 0, "T-F2f \"Can't keep up\" never over 2 s (worst " + lag[0] + " ms) and 0 exceptions in the log since the war started (" + lag[1] + ")");
            pass(heapMax < 80, "T-F2g the heap stayed under 80% of the most (after a GC, once a minute): at most " + String.format(Locale.ROOT, "%.0f", heapMax) + "%");
            pass(costMax < 12, "T-F2h the war systems together under 12 ms a tick (the worst minute's averages added up): " + String.format(Locale.ROOT, "%.2f", costMax)
                    + " ms with " + warEnts + " war units and city fighters; the whole server at most " + String.format(Locale.ROOT, "%.1f", msptMax) + " ms a tick");
            var bt = WarManager.bigTank();
            pass(bt != null && WarManager.bigTankStage() >= 1 && WarManager.bigTankMaxStuck <= 200, "T-F3 the big tank with its crew drove from the base to the city's gate, never stuck more than 10 s: "
                    + (bt == null ? "no big tank" : "stage " + WarManager.bigTankStage() + ", " + f1(Math.hypot(bt.getX() - WarBuild.world(false, 0, 0, 118).x, bt.getZ() - WarBuild.world(false, 0, 0, 118).z)) + " from the gate")
                    + ", the longest stop " + WarManager.bigTankMaxStuck / 20.0 + " s (any machine: " + WarManager.maxStuckTicks / 20.0 + " s), bay tanks out " + WarManager.baysLaunched);
            // phase 11B: no machine sits stuck (driving and not getting closer) for more than 45 s: it hops on at 30 s, far at 40
            pass(WarManager.maxStuckTicks <= 820, "T-F3b no machine stuck more than 40 s before it got going again: the longest " + WarManager.maxStuckTicks / 20.0 + " s ("
                    + WarManager.maxStuckRole + "); hops " + WarManager.hops + " (far " + WarManager.farHops + ", side " + WarManager.sideHops + "), route skips " + WarManager.routeSkips + ", turns round deep water " + WarManager.waterTurns);
        }
        // the war goes on to 8 minutes (the paratroopers, the gate), then it is called off
        return t >= 20 + 9600 && !picBusy() || !War.active() && t > 200;
    }

    private static int paraAt = -1;
    private static boolean checked;
    private static volatile Vec3 convoyFrom, convoyTo;

    private static boolean militaryNearWall(ServerLevel l) {
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        for (var e : l.getEntities((net.minecraft.world.entity.Entity) null, new AABB(c, c).inflate(170, 80, 170), e -> e.isAlive() && e.entityTags().contains("war_unit"))) {
            Vec3 a = WarBuild.world(false, 0, 0, 0);
            double dx = Math.abs(e.getX() - c.x), dz = Math.abs(e.getZ() - c.z);
            if (Math.max(dx, dz) < 160 && e.getY() < c.y + 30) return true;
        }
        return false;
    }

    /** The worst "Can't keep up" (ms) and the exceptions in the log since the war started. */
    private static int[] lagAndExceptions(Minecraft mc) {
        int worst = 0, ex = 0;
        try {
            List<String> lines = Files.readAllLines(mc.gameDirectory.toPath().resolve("logs/latest.log"));
            boolean on = false;
            for (String s : lines) {
                if (s.contains("[war] the army moves out")) on = true;
                if (!on) continue;
                int k = s.indexOf("Running ");
                if (s.contains("Can't keep up") && k >= 0) {
                    try { worst = Math.max(worst, Integer.parseInt(s.substring(k + 8, s.indexOf("ms", k)).trim())); } catch (RuntimeException ignored) {}
                }
                if ((s.contains("Exception") || s.contains("\tat ")) && !s.contains("[BCTEST]")) { ex++; if (ex <= 3) log("dbg log exception line: " + s.substring(0, Math.min(200, s.length()))); }
            }
        } catch (Exception e) { log("dbg the log could not be read: " + e); }
        return new int[]{worst, ex};
    }

    // ------------------------------------------------------------------ T-F4: call off and everyone goes home
    private static int offBase;
    private static boolean callOff(Minecraft mc) {
        if (t == 1) {
            offBase = 1;
            if (!War.active()) {
                // the army won (or lost) the big war before it could be called off: a new war is launched and called off after a minute
                log("dbg the war was already over (" + War.lastResult + ") after " + (now(mc) - launchedAt) / 20 + " s: a new war, called off after 60 s");
                cmd(mc, "war launch");
                launchedAt = now(mc);
                offBase = 1200;
            }
        }
        int t = WarTests.t - offBase + 1;
        if (t < 1) return false;
        if (t == 1) {
            log("dbg calling the war off after " + (now(mc) - launchedAt) / 20 + " s: " + WarManager.lastLine);
            if (War.active()) cmd(mc, "war stop");
            face(mc, WarBuild.world(true, -10, 60, -170), WarBuild.world(true, 40, 0, -60), GameType.SPECTATOR);
        }
        if (t == 30) pass(!War.active() && !WarManager.running() && "CALLED OFF".equals(War.lastResult), "T-F4a the war was called off in the middle of the battle: active " + War.active() + ", result " + War.lastResult);
        if (t == 2400) pic("phase11-landing", WarBuild.world(true, 90, 14, -150), WarBuild.world(true, 61, 4, -60), 100, false);
        if (t % 1200 == 0) {
            StringBuilder sb = new StringBuilder();
            for (var e : WarManager.homeStats().entrySet()) sb.append(' ').append(e.getKey()).append(' ').append(e.getValue()[1]).append('/').append(e.getValue()[0]).append(e.getValue()[2] > 0 ? " (" + e.getValue()[2] + " still fighting)" : "");
            log("dbg " + t / 20 + " s after the call off, at home:" + sb + "; jets " + WarManager.jetStages() + ", landed " + WarManager.landed + ", written off " + WarManager.writtenOff);
        }
        if (t == 6000) {
            int alive = 0, home = 0, fighting = 0, sAlive = 0, sHome = 0;
            for (var e : WarManager.homeStats().entrySet()) {
                int[] c = e.getValue();
                if (e.getKey().equals("jet") || e.getKey().equals("post") || e.getKey().equals("howitzer")) { fighting += c[2]; continue; }
                alive += c[0]; home += c[1]; fighting += c[2];
                if (e.getKey().equals("troop") || e.getKey().equals("sniper") || e.getKey().equals("pilot")) { sAlive += c[0]; sHome += c[1]; }
            }
            boolean jetsOk = true;
            for (String s : WarManager.jetStages()) if (!(s.equals("home") || s.equals("final") || s.equals("rollout") || s.equals("hold") || s.equals("wait"))) jetsOk = false;
            pass(fighting == 0 && home * 10 >= alive * 7, "T-F4b 5 minutes after the call off everyone is going home or there: " + home + " of " + alive + " at home (soldiers " + sHome + " of " + sAlive
                    + "), " + fighting + " still fighting");
            if (WarManager.jetStages().isEmpty() && WarManager.landed == 0) jetsOk = false;   // no jet left to land is no proof
            pass(jetsOk, "T-F4c the jets landed or circle the base: " + WarManager.jetStages() + ", landed " + WarManager.landed + ", written off " + WarManager.writtenOff);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ T-F5: victory
    private static long victoryAt = -1;
    private static boolean victory(Minecraft mc) {
        ServerLevel l = level(mc);
        if (t == 1) {
            face(mc, WarBuild.world(false, 20, 40, 170), WarBuild.world(false, 0, 20, 30), GameType.SPECTATOR);
            // the big war before may have been won (every city fighter dead): the city then gets 6 swordsmen back first,
            // so this war has fighters to beat (the city never restocks by itself; Militia waves come only after 105 s)
            run(mc, () -> {
                if (!cityFighters(l).isEmpty() || ethan.warmachines.Militia.SPOTS.isEmpty()) return;
                int n = 0;
                for (int i = 0; i < 6; i++) {
                    BlockPos s = ethan.warmachines.Militia.SPOTS.get(i % ethan.warmachines.Militia.SPOTS.size());
                    if (ethan.warmachines.entity.VillageDefender.spawn(l, Vec3.atBottomCenterOf(s).add(i % 3 - 1, 0, i / 3), ethan.warmachines.entity.VillageDefender.Rank.SWORDSMAN, s, 0f) != null) n++;
                }
                log("dbg T-F5 the city had no fighters left from the last war: " + n + " swordsmen put back first");
            });
            cmd(mc, "war launch");
            launchedAt = now(mc);
            victoryAt = -1;
        }
        if (t >= 900 && t <= 1500 && t % 20 == 0 && War.active()) run(mc, () -> {
            int n = 0;
            for (LivingEntity e : cityFighters(l)) { e.kill(l); n++; }
            if (n > 0) log("dbg T-F5 killed " + n + " city fighters (" + (now(mc) - launchedAt) / 20 + " s into the war)");
        });
        if (victoryAt < 0 && t > 900 && !War.active()) {
            victoryAt = t;
            JetViewTests.hideHud(mc, false);
        }
        if (victoryAt > 0 && t == victoryAt + 30) { JetViewTests.shot(mc, "phase11-victory.png"); taken.add("phase11-victory"); }
        if (victoryAt > 0 && t == victoryAt + 80 || t == 1700) {
            pass("VICTORY".equals(War.lastResult) && !War.active() && WarBuild.signText().contains("PEACE"), "T-F5 with every city fighter killed the war ends in VICTORY and PEACE: result \"" + War.lastResult
                    + "\", active " + War.active() + ", the status sign \"" + WarBuild.signText() + "\"" + (victoryAt > 0 ? ", " + (victoryAt - 900) / 20 + " s after the first kills" : ""));
            if (War.active()) cmd(mc, "war stop");
            return true;
        }
        return false;
    }

    private static boolean finish(Minecraft mc) {
        if (t == 1) log("dbg pictures: " + String.join(", ", taken) + " (asked for " + asked + ")");
        return t > 40 && !picBusy();
    }

    // ------------------------------------------------------------------ T-F6: a fairness war (AI only)
    private static int fStep, att0, attMin3 = -1, cityAt3 = -1;
    private static boolean fairTick(Minecraft mc) {
        if (fStep == 0) {
            if (t == 1) {
                WarBuildTestsAccess.server = mc.getSingleplayerServer();
                String sd = System.getenv("BCTEST_SEED");
                WarManager.seed = sd == null || sd.isEmpty() ? 1 : Long.parseLong(sd.trim());
                log("dbg fairness war, seed " + WarManager.seed + ": city " + WarBuild.cityCentre + ", base " + WarBuild.baseCentre);
                if (WarBuild.cityCentre == null) { pass(false, "T-F6 no city on record"); return true; }
                JetViewTests.cmd(mc, "time set 6000"); JetViewTests.cmd(mc, "weather clear");
                JetViewTests.cmd(mc, "gamerule advance_time false");
                run(mc, () -> { var p = gp(mc); p.setPermanentlyInvulnerable(true); p.getInventory().clearContent(); });
                observe(mc);
            }
            if (t == 60) { cmd(mc, "war launch"); launchedAt = now(mc); fStep = 1; t = 0; heapMax = 0; costMax = 0; }
            return false;
        }
        if (fStep == 1) {
            long secs = (now(mc) - launchedAt) / 20;
            if (t == 1200) { att0 = Math.max(att0, WarManager.attackers); }
            if (t < 1200 && t % 20 == 0) att0 = Math.max(att0, WarManager.attackers);
            if (t % 1200 == 0 && t > 0) {
                StringBuilder sb = new StringBuilder();
                double c = warCost(sb);
                costMax = Math.max(costMax, c);
                log("FAIR seed " + WarManager.seed + " minute " + t / 1200 + ": military attackers " + WarManager.attackers + " (all units " + WarManager.militaryAlive + "), city fighters "
                        + WarManager.cityFighters + ", breached " + WarManager.breached + ", jet passes " + WarManager.jetPasses + ", flag " + Flag.progress * 100 / Flag.FULL + "%, war systems "
                        + String.format(Locale.ROOT, "%.2f", c) + " ms/tick, server " + String.format(Locale.ROOT, "%.1f", mc.getSingleplayerServer().getAverageTickTimeNanos() / 1e6) + " ms/tick");
            }
            if (t == 3600) { attMin3 = WarManager.attackers; cityAt3 = WarManager.cityFighters; }
            if (t % 20 == 0) {
                if (WarManager.breached) pic("phase11-gate-battle-fair", WarBuild.world(false, 34, 16, 152), WarBuild.world(false, 0, 4, 106), 120, false);
                if (Flag.progress > 0 && War.flag() != null) { Vec3 f = Vec3.atCenterOf(War.flag()); pic("phase11-capture", f.add(12, 8, 12), f, 80, false); }
                if (WarManager.paraDrops > 0 && War.flag() != null && paraAt < 0) paraAt = t;
                if (paraAt > 0 && t - paraAt == 140) { Vec3 f = Vec3.atCenterOf(War.flag()); pic("phase11-paratroopers-fair", f.add(30, 25, 30), f.add(0, 30, 0), 60, false); }
            }
            boolean over = !War.active() && t > 100;
            boolean cap = t >= 20 * 60 * 12;
            if (over || cap) {
                String winner = over ? ("VICTORY".equals(War.lastResult) ? "MILITARY" : "DEFEAT".equals(War.lastResult) ? "CITY" : War.lastResult) : "CITY (held for 12 minutes)";
                if (cap && War.active()) cmd(mc, "war stop");
                int c0 = WarManager.citySeenMax;
                log("FAIR RESULT seed " + WarManager.seed + ": winner " + winner + " after " + secs + " s (" + secs / 60 + ":" + String.format(Locale.ROOT, "%02d", secs % 60) + "); military attackers "
                        + att0 + " -> " + WarManager.attackers + ", city fighters " + c0 + " -> " + WarManager.cityFighters + "; gate breached " + WarManager.breached
                        + (WarManager.breached ? " at " + (WarManager.breachAt - launchedAt) / 20 + " s by " + WarManager.breachedBy : "") + ", flag " + Flag.progress * 100 / Flag.FULL
                        + "%, jet passes " + WarManager.jetPasses + ", tanks through " + WarManager.tanksInside + ", paratrooper drops " + WarManager.paraDrops + ", gunships sent home " + WarManager.retiredHelis + " (repaired and back " + WarManager.repairedHelis + "), war systems worst minute "
                        + String.format(Locale.ROOT, "%.2f", costMax) + " ms/tick, manager errors " + WarManager.errors);
                boolean milWin = winner.startsWith("MILITARY");
                pass(!(milWin || winner.startsWith("CITY") && over) || secs >= 360, "T-F6 seed " + WarManager.seed + ": no side won in under 6 minutes (" + winner + " after " + secs + " s)");
                if (attMin3 < 0) { attMin3 = WarManager.attackers; cityAt3 = WarManager.cityFighters; }   // over before 3 minutes: the counts at the end
                boolean early = attMin3 >= 0 && att0 > 0 && attMin3 * 10 < att0 || cityAt3 >= 0 && c0 > 0 && cityAt3 * 10 < c0;
                pass(!early, "T-F6 seed " + WarManager.seed + ": no side lost more than 90% in the first 3 minutes (military " + att0 + " -> " + attMin3 + ", city " + c0 + " -> " + cityAt3 + ")");
                if (milWin) { victoryPic = t; JetViewTests.hideHud(mc, false); }
                fStep = 2; t = 0;
            }
            return false;
        }
        if (victoryPic > 0 && t == 25) { JetViewTests.shot(mc, "phase11-victory-fair.png"); taken.add("phase11-victory-fair"); }
        if (t == 60) log("dbg pictures: " + String.join(", ", taken));
        return t > 80 && !picBusy();
    }
    private static int victoryPic = -1;
}
