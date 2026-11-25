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
    /** Debug runs only (phase 11D): BCTEST_ONLY=tactics runs just the staged tactics checks (T-S2, T-S3). */
    static final boolean ONLY_TAC = "tactics".equals(System.getenv("BCTEST_ONLY"));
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
                case 1 -> { if (ONLY_TAC) { step = 3; t = 0; } else if (triggers(mc)) next(); }
                case 2 -> { if (settle(mc, 1800)) next(); }
                case 3 -> { if (TacticsTests.staged(mc)) { next(); if (ONLY_TAC) return true; } }   // phase 11D: T-S2 cover, T-S3 the medic
                case 4 -> { if (bigWar(mc)) next(); }
                case 5 -> { if (callOff(mc)) next(); }
                case 6 -> { if (victory(mc)) next(); }
                case 7 -> { if (finish(mc)) { next(); return true; } }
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
    static void face(Minecraft mc, Vec3 from, Vec3 to, GameType mode) {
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
    static void observe(Minecraft mc) {
        face(mc, WarBuild.world(false, 0, 130, 230), WarBuild.world(false, 0, 10, 60), GameType.SPECTATOR);
    }

    // pictures: one at a time, each with its own wait for the chunks to draw
    private record Pic(String name, Vec3 from, Vec3 to, int delay, boolean hud) {}
    private static final ArrayDeque<Pic> PICS = new ArrayDeque<>();
    private static final List<String> taken = new ArrayList<>();
    static final Set<String> asked = new HashSet<>();
    private static Pic cur;
    private static int picT;
    /** No picture being taken or waiting. */
    static boolean picIdle() { return cur == null && PICS.isEmpty(); }
    static void pic(String name, Vec3 from, Vec3 to, int wait, boolean hud) {
        if (!asked.add(name)) return;
        PICS.add(new Pic(name, from, to, wait, hud));
    }
    private static int picHeld, ropeHeld;
    /** Men on a fast-rope within 9 up or down and 45 across (8 once the camera is at the gunship) of where the picture looks (the client view of them). */
    private static int ropeMenInView(Minecraft mc, Pic p) {
        int n = 0;
        if (mc.level == null) return 0;
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof ethan.warmachines.entity.Soldier so && so.onRope() && Math.hypot(e.getX() - p.to.x, e.getZ() - p.to.z) < (ropeAimed ? 8 : 45)
                    && e.getY() > p.to.y - 9 && e.getY() < p.to.y + 9) n++;
        return n;
    }
    private static boolean ropeAimed, tacAimed, tacAsked;
    private static int tacHeld;
    /** A man 2.5 to 8 under a gunship on its rope (the client's view) within r of c: the camera 18 in front of that gunship, level with it, looking at the middle of the ropes. */
    private static Vec3[] ropeView(Minecraft mc, Vec3 c, double r) {
        if (mc.level == null) return null;
        for (var e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ethan.warmachines.entity.Soldier so) || !so.onRope() || Math.hypot(e.getX() - c.x, e.getZ() - c.z) > r) continue;
            for (var h : mc.level.entitiesForRendering()) {
                if (!(h instanceof ethan.warmachines.entity.Helicopter) || Math.hypot(h.getX() - e.getX(), h.getZ() - e.getZ()) > 6 || e.getY() > h.getY() - 2.5 || e.getY() < h.getY() - 8) continue;   // a man 2.5 to 8 below it: on the way down
                // ahead of it, behind it, then the sides and corners: the first spot in the open with a clear view of the ropes and the gunship
                Vec3 mid = new Vec3(h.getX(), (h.getY() + e.getY()) / 2 - 2, h.getZ());
                for (int a : new int[]{0, 180, 45, -45, 135, -135, 90, -90}) {
                    Vec3 cam = h.position().add(Vec3.directionFromRotation(0, h.getYRot() + a).scale(18)).add(0, 1, 0);
                    if (!mc.level.getBlockState(BlockPos.containing(cam)).isAir()) continue;
                    boolean clear = true;
                    for (Vec3 tgt : new Vec3[]{mid, h.position().add(0, 1, 0), e.position().add(0, 1, 0)})
                        if (mc.level.clip(new net.minecraft.world.level.ClipContext(cam, tgt, net.minecraft.world.level.ClipContext.Block.VISUAL,
                                net.minecraft.world.level.ClipContext.Fluid.NONE, h)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) clear = false;
                    if (clear) return new Vec3[]{cam, mid};
                }
            }
        }
        return null;
    }
    /** The fast-rope picture: from the side of the main street in front of the keep, looking at the middle drop spot 7 up (the camera then moves to the gunship). */
    private static void ropePic(String name) {
        Vec3 spot = WarManager.ropeSpot(1);
        Vec3 side = WarBuild.world(false, 1, 0, 0).subtract(WarBuild.world(false, 0, 0, 0)).normalize();
        ropeHeld = 0;
        ropeAimed = false;
        pic(name, spot.add(side.scale(30)).add(0, 12, 0), spot.add(0, 6.5, 0), 60, false);
    }
    private static boolean jetInView(Pic p) {
        Vec3 look = p.to.subtract(p.from).normalize();
        for (Vec3 jp : WarManager.jetPositions()) {
            Vec3 v = jp.subtract(p.from);
            double d = v.length();
            if (d > 20 && d < 75 && v.normalize().dot(look) > Math.cos(Math.toRadians(25))) return true;   // near enough to be drawn
        }
        return false;
    }
    private static int waveHeld;
    private static boolean heliNear(Minecraft mc, Vec3 cam) {
        if (mc.level == null) return false;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof ethan.warmachines.entity.Helicopter && e.position().distanceTo(cam) < 12) return true;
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
        // phase 11C: the fast-rope picture waits (up to 90 s) until a man is on a rope near the keep; then the camera moves in front of
        // that gunship (18 ahead, level with it, looking at the middle of its ropes) and shoots 8 ticks later if a man is still on a rope
        if (cur.name.startsWith("phase11-paratroopers") && picT == cur.delay - 1) {
            if (!ropeAimed) {
                Vec3[] v = ropeView(mc, cur.to, 120);
                if (v != null) {
                    cur = new Pic(cur.name, v[0], v[1], cur.delay, cur.hud);
                    face(mc, v[0], v[1], GameType.SPECTATOR);
                    ropeAimed = true;
                    picT = cur.delay - 9;
                    log("dbg picture " + cur.name + ": a man on a rope, the camera moves in front of his gunship at " + f1(v[0].x) + " " + f1(v[0].y) + " " + f1(v[0].z));
                } else if (ropeHeld++ < 1800) picT--;
            } else if (ropeMenInView(mc, cur) < 1 && ropeHeld++ < 1800) { ropeAimed = false; picT--; }
        }
        if (cur.name.startsWith("phase11-paratroopers") && picT == cur.delay + 3) log("dbg picture " + cur.name + ": " + ropeMenInView(mc, cur) + " men half way down a rope near the view (held " + ropeHeld / 20 + " s)");
        // phase 11C: the wave's pictures wait (up to 10 s) while a helicopter is within 12 of the camera (one filled the view in fair run 9)
        if (cur.name.startsWith("phase11c-") && picT == cur.delay - 1 && heliNear(mc, cur.from) && waveHeld++ < 200) picT--;
        // phase 11D: a tactic's picture moves to a unit doing that tactic right now, on its open side (TacticsTests.liveView);
        // none doing it: it waits (up to 10 s; the sortie's men getting out of the gate and the wave on its two routes 60 s)
        if (cur.name.startsWith("phase11d-") && !cur.name.startsWith("phase11d-staged") && !cur.name.startsWith("phase11d-scout") && picT == cur.delay - 1 && !tacAimed) {
            // the search runs on the server thread: ask, hold the picture until the answer is in, then aim
            if (!tacAsked) { tacAsked = true; TacticsTests.liveAsk(mc, cur.name); picT--; tacHeld++; return; }
            if (!TacticsTests.liveDone) { picT--; tacHeld++; return; }
            tacAsked = false;
            Vec3[] v = TacticsTests.liveView(mc);
            int cap = cur.name.startsWith("phase11d-sortie") || cur.name.startsWith("phase11d-pincer") || cur.name.startsWith("phase11d-high-ground") ? 1200 : 200;
            if (v != null) {
                tacAimed = true;
                boolean far = v[0].distanceTo(cur.from) > 24;   // a new place: its chunks and the units in them need 3 s to be drawn
                cur = new Pic(cur.name, v[0], v[1], cur.delay, cur.hud);
                face(mc, v[0], v[1], GameType.SPECTATOR);
                picT = cur.delay - (far ? 60 : 10);
                log("dbg picture " + cur.name + ": aimed at a unit doing it now, the camera at " + f1(v[0].x) + " " + f1(v[0].y) + " " + f1(v[0].z) + " (waited " + tacHeld / 20 + " s)");
            } else if (tacHeld++ < cap) picT--;
            else { tacAimed = true; log("dbg picture " + cur.name + ": nobody doing it now after " + tacHeld / 20 + " s, the first view"); }
        }
        if (picT == cur.delay && !cur.hud) JetViewTests.hideHud(mc, true);
        if (picT == cur.delay + 4) { JetViewTests.shot(mc, cur.name + ".png"); taken.add(cur.name); tacAimed = false; tacHeld = 0; }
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
            "flag", "war-scoreboard", "war-sounds", "radar", "radar-wall", "radar-wall-copy", "smoke", "flares", "sandbags", "shell-warning"};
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

    private static double heapMax, heapBase = -1;
    /**
     * Used heap in % of the most. Phase 11C: the game runs with -XX:+DisableExplicitGC (launch/argv.template.json), so
     * System.gc() did nothing and the "after a GC" figure was the raw heap with all its garbage (it swung 62-87% from one
     * minute to the next). A real full GC is asked for through the JVM's diagnostic command GC.run (what jcmd does),
     * which that flag does not block; System.gc() only if that is not there.
     */
    private static double heapNow(boolean gc) {
        if (gc) {
            try {
                java.lang.management.ManagementFactory.getPlatformMBeanServer().invoke(new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"), "gcRun", null, null);
            } catch (Exception e) { System.gc(); }
        }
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
        if (t <= 40 || WarBuild.running) return false;   // phase 14: an old world's road is laid again first (a few seconds)
        if (!roadChecked) { roadChecked = true; run(mc, () -> roadCheck(level(mc))); }
        return true;
    }

    /** Phase 14 (T-R1): the road from the city's gate to the base's gate never climbs more than 1 block over 2 along it
     *  (war run 2: its last 14 blocks climbed 23, and after the war nothing got back up into the base). */
    private static boolean roadChecked;
    private static void roadCheck(ServerLevel l) {
        Vec3 c0 = WarBuild.world(false, 0.5, 0, 0.5), ax = WarBuild.world(false, 0.5, 0, 1.5).subtract(c0);
        Vec3 b = Vec3.atCenterOf(WarBuild.baseCentre).subtract(c0);
        int d = (int) Math.round(b.x * ax.x + b.z * ax.z);
        int z0 = WarBuild.CITY_HALF - 6, z1 = d - WarBuild.BASE_HZ + 6;
        int[] h = new int[z1 - z0 + 1];
        for (int i = 0; i < h.length; i++) {
            Vec3 p = WarBuild.world(false, 0.5, 0, z0 + i + 0.5);
            int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
            l.getChunk(x >> 4, z >> 4);
            h[i] = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        }
        int worst = 0, at = 0, steps2 = 0;
        for (int i = 2; i < h.length; i++) { int r = Math.abs(h[i] - h[i - 2]); if (r > worst) { worst = r; at = i; } }
        for (int i = 1; i < h.length; i++) if (Math.abs(h[i] - h[i - 1]) > 1) steps2++;
        Vec3 w = WarBuild.world(false, 0.5, 0, z0 + at + 0.5);
        pass(worst <= 1 && steps2 == 0, "T-R1 the road between the gates climbs at most 1 block in 2 (machines and men can drive and walk back up to the base): "
                + h.length + " blocks from y " + h[0] + " to y " + h[h.length - 1] + ", the steepest " + worst + " up in 2 blocks at " + (int) w.x + ", " + (int) w.z
                + ", steps over 1 block " + steps2 + " (the start: " + WarBuild.roadGrade + ")");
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
        if (t == 1) {
            observe(mc); heapMax = 0; costMax = 0; msptMax = 0; checked = false; convoyFrom = null;
            ropeBase = ethan.warmachines.entity.Helicopter.ropesOut; paraAt = -1; reinfPicAt = -1; reinfChecked = false;
            reinfRuleCheck();
            heapBase = heapNow(true);   // before the war: what the heap holds already (the world, the earlier tests)
            log("dbg heap before the war " + String.format(Locale.ROOT, "%.0f", heapBase) + "% of " + Runtime.getRuntime().maxMemory() / 1048576 + " MB after a full GC");
        }
        if (t == 20) { cmd(mc, "war launch"); launchedAt = now(mc); TacticsTests.newWar(""); KeepMovingTests.newWar(); PlanTests.newWar(""); }
        if (t > 20) { TacticsTests.warTick(mc, true); PlanTests.warTick(mc); KeepMovingTests.tick(mc, now(mc) - launchedAt, !War.active()); if (War.active()) KeepMovingTests.playerOut(mc, now(mc) - launchedAt); }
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
            // phase 11C: the paratroopers come down ropes from a hovering gunship; the picture looks at the first one to put its ropes out
            // phase 11C: the camera goes to the street when the first drop is ordered and waits there for men on the ropes
            if (WarManager.paraDrops > 0 && War.flag() != null && !asked.contains("phase11-paratroopers")) ropePic("phase11-paratroopers");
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
                    + "), server " + String.format(Locale.ROOT, "%.1f", mspt) + " ms/tick, war entities " + warEnts + ", heap " + String.format(Locale.ROOT, "%.0f", h) + "% after a full GC (" + String.format(Locale.ROOT, "%+.0f", h - heapBase) + " since before the war)"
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
            // phase 11C: also no leak in the war itself: the war adds under 15 points to what the heap held before it
            // (measured in a war-only run: 28-29% before and during the war, the war added about 1)
            pass(heapMax < 80 && heapMax - heapBase < 15, "T-F2g the heap stayed under 80% of the most (after a full GC, once a minute) and the war added under 15 points: at most " + String.format(Locale.ROOT, "%.0f", heapMax) + "% ("
                    + String.format(Locale.ROOT, "%.0f", heapBase) + "% before the war, the war added at most " + String.format(Locale.ROOT, "%.0f", heapMax - heapBase) + ")");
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
        if (t > 140 && t % 20 == 0) reinfPicTick("phase11c-reinforcements");
        // the war goes on to 8 minutes (the paratroopers, the gate), then it is called off
        boolean fin = t >= 20 + 9600 && !picBusy() || !War.active() && t > 200;
        if (fin) { reinfWarCheck("the war", (now(mc) - launchedAt) / 20); TacticsTests.warEnd("the big war", true); PlanTests.warEnd("the big war"); }
        return fin;
    }

    // phase 11C: the reinforcement wave (Ethan's story arc)
    private static int reinfPicAt = -1;
    private static boolean reinfChecked;
    /** The rule on numbers: before minute 3 never, a losing army yes, an army doing as well as the city or better never. */
    private static void reinfRuleCheck() {
        String a = WarManager.reinforceWhy(150, 20, 100, 120, 140, true, 0), b = WarManager.reinforceWhy(200, 30, 100, 120, 140, true, 0), c = WarManager.reinforceWhy(200, 30, 100, 10, 140, true, 0),
                d = WarManager.reinforceWhy(400, 60, 100, 120, 140, false, 0), e = WarManager.reinforceWhy(400, 60, 100, 120, 140, true, 0), f = WarManager.reinforceWhy(600, 30, 100, 60, 140, true, 60),
                g = WarManager.reinforceWhy(300, 36, 100, 30, 142, true, 0);
        pass(a == null && b != null && c == null && d != null && e == null && f == null && g != null, "T-F7a the reinforcement rule: at 2:30 losing badly " + (a == null ? "no" : "YES") + " (want no); at 3:20 army 30% city 86% "
                + (b == null ? "NO" : "yes") + " (want yes); at 3:20 army 30% city 7% (the army winning) " + (c == null ? "no" : "YES") + " (want no); at 6:40 the gate holding, army 60% city 86% "
                + (d == null ? "NO" : "yes") + " (want yes); the same with the gate breached " + (e == null ? "no" : "YES") + " (want no); at 10:00 army 30% with the flag 60% taken " + (f == null ? "no" : "YES")
                + " (want no); at 5:00 army 36% city 21% (fair run 1's shape) " + (g == null ? "NO" : "yes") + " (want yes)");
    }
    /** After a war: called at most once, never before 3 minutes, only when losing; if called in time, the wave got there and fought. */
    private static void reinfWarCheck(String name, long warSecs) {
        if (reinfChecked) return;
        reinfChecked = true;
        boolean called = WarManager.reinfCalls > 0;
        long at = WarManager.reinfAtSecs;
        boolean once = WarManager.reinfCalls <= 1, late = at >= WarManager.REINF_FROM, losing = WarManager.reinfFlagPct < 50 && WarManager.reinfCityShare > WarManager.REINF_CITY_BEATEN;
        boolean judge = called && warSecs - at >= 150;
        boolean out = WarManager.reinfSpawned >= WarManager.REINF_PLAN.length(), fought = WarManager.reinfArrived > 0 && WarManager.reinfKills > 0;
        pass(once && (!called || late && losing) && (!judge || out && fought), "T-F7 " + name + ": reinforcements called " + WarManager.reinfCalls + " time(s) (want 0 or 1)"
                + (called ? " at " + at / 60 + ":" + String.format(Locale.ROOT, "%02d", at % 60) + " (want 3:00 or later), the army at " + Math.round(WarManager.reinfArmyShare * 100) + "% of its start, the city at "
                + Math.round(WarManager.reinfCityShare * 100) + "%, the flag " + WarManager.reinfFlagPct + "% (want the city over 10% and the flag under 50%): " + WarManager.reinfWhy + "; " + WarManager.reinfSpawned + " units out, " + WarManager.reinfArrived + " got to the city, their kills "
                + WarManager.reinfKills + (judge ? " (want all out, some there, a kill)" : " (called " + (warSecs - at) + " s before the end: too late to judge the fight)")
                : " (the army was never losing badly enough: at the end army " + WarManager.attackers + " of " + WarManager.attStart + ", city " + WarManager.cityFighters + " of " + WarManager.citySeenMax + ")"));
    }
    /** The wave arriving: once 5 or more of its machines and men on foot (2 or more machines) are within 80 of the gate's outside, from the gate
     *  battle's camera (beside the gate, 16 up), looking at their middle; if that has not happened 2 minutes after the call, a
     *  camera beside the road that sees the most of its machines (a clear line to each). */
    private static void reinfPicTick(String name) {
        if (WarManager.reinfAt < 0 || asked.contains(name)) return;
        if (reinfPicAt < 0) reinfPicAt = t;
        Vec3[] g;
        try { g = WarManager.reinfAtGate(); } catch (RuntimeException e) { return; }   // read off the server thread: next time
        if (g != null && g[1].x >= 5 && g[1].y >= 2) {
            log("dbg reinforcement picture: " + (int) g[1].x + " of the wave at the gate (" + (int) g[1].y + " machines), " + WarManager.reinfSpawned + " units out, looking at " + f1(g[0].x) + " " + f1(g[0].y) + " " + f1(g[0].z)
                    + ", " + (t - reinfPicAt) / 20 + " s after the call");
            pic(name, WarBuild.world(false, 34, 16, 152), g[0].add(0, 1.5, 0), 40, false);
            return;
        }
        if (t - reinfPicAt < 2400) return;
        var lead = WarManager.reinfLead();
        if (lead == null) return;
        Vec3[] v;
        try { v = WarManager.reinfView((ServerLevel) lead.level()); } catch (RuntimeException e) { return; }
        if (v == null) return;
        log("dbg reinforcement picture: none at the gate 2 minutes after the call; " + (int) v[2].x + " of the wave's machines in clear view on the road, looking at " + f1(v[1].x) + " " + f1(v[1].y) + " " + f1(v[1].z));
        pic(name, v[0], v[1], 30, false);
    }

    private static int paraAt = -1, ropeBase;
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
        int worst = 0, ex = 0, minimized = 0;
        boolean inMin = false;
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
                // the game's window being minimized on the Mac (the renderer's "Cannot acquire minimized window", with its stack) is
                // not the war's: written down, not counted (quick war run 9 of phase 11D: 10 such lines, nothing else)
                if (s.contains("Cannot acquire minimized window")) { inMin = true; minimized++; continue; }
                if (inMin && s.contains("\tat ")) continue;
                inMin = false;
                if ((s.contains("Exception") || s.contains("\tat ")) && !s.contains("[BCTEST]")) { ex++; if (ex <= 3) log("dbg log exception line: " + s.substring(0, Math.min(200, s.length()))); }
            }
            if (minimized > 0) log("dbg the game's window was minimized " + minimized + " time(s) in the war (the renderer's exception, not counted)");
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
            for (String w : WarManager.soldiersNotHome()) log("dbg T-F4b not home: " + w);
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
    /** BCTEST_ONLY=fair BCTEST_WAVE=1: not a fairness war. At 1:00 the self-test calls the wave itself; 12 s after its first
     *  machine leaves the base, a camera beside the road that sees the most of its machines takes "phase11c-wave-road"; at
     *  2:30 the war is stopped. Only for the picture of the wave on the road (in a real war it comes only when the army is losing). */
    private static final boolean WAVE_PIC = "1".equals(System.getenv("BCTEST_WAVE"));
    private static int waveFirst = -1;
    private static boolean waveShot(Minecraft mc) {
        if (t == 1200) run(mc, () -> WarManager.forceReinforcements(mc.getSingleplayerServer(), "the self-test's wave picture"));
        if (t > 1200 && t % 10 == 0 && !asked.contains("phase11c-wave-road")) {
            var lead = WarManager.reinfLead();
            if (lead != null && waveFirst < 0) waveFirst = t;
            if (waveFirst > 0 && lead != null) {
                // the first run (23:51) waited 12 s and found 1 machine left on the road (the rest were already at the gate):
                // now the first moment 3 of its machines are in clear view together, or the best after 35 s
                Vec3[] v;
                try { v = WarManager.reinfView((ServerLevel) lead.level()); } catch (RuntimeException e) { v = null; }
                if (v != null && (v[2].x >= 3 || t - waveFirst >= 700)) {
                    log("dbg wave picture: " + (int) v[2].x + " of the wave's machines in clear view, " + WarManager.reinfSpawned + " units out, from " + f1(v[0].x) + " " + f1(v[0].y) + " " + f1(v[0].z)
                            + " looking at " + f1(v[1].x) + " " + f1(v[1].y) + " " + f1(v[1].z));
                    pic("phase11c-wave-road", v[0], v[1], 20, false);
                }
            }
        }
        if (t > 1200 && t % 10 == 5) reinfPicTick("phase11c-wave-gate");   // and the wave arriving at the gate, as in a real war
        if (t >= 3000 && !picBusy()) {
            if (War.active()) cmd(mc, "war stop");
            log("dbg wave picture run done: wave called " + WarManager.reinfCalls + ", " + WarManager.reinfSpawned + " units out, pictures " + String.join(", ", taken));
            return true;
        }
        return false;
    }

    private static boolean fairTick(Minecraft mc) {
        if (fStep == 0) {
            if (t == 1) {
                WarBuildTestsAccess.server = mc.getSingleplayerServer();
                ropeBase = ethan.warmachines.entity.Helicopter.ropesOut; paraAt = -1; reinfPicAt = -1; reinfChecked = false;
                String sd = System.getenv("BCTEST_SEED");
                WarManager.seed = sd == null || sd.isEmpty() ? 1 : Long.parseLong(sd.trim());
                log("dbg fairness war, seed " + WarManager.seed + ": city " + WarBuild.cityCentre + ", base " + WarBuild.baseCentre);
                if (WarBuild.cityCentre == null) { pass(false, "T-F6 no city on record"); return true; }
                JetViewTests.cmd(mc, "time set 6000"); JetViewTests.cmd(mc, "weather clear");
                JetViewTests.cmd(mc, "gamerule advance_time false");
                run(mc, () -> { var p = gp(mc); p.setPermanentlyInvulnerable(true); p.getInventory().clearContent(); });
                observe(mc);
            }
            if (t == 60) { cmd(mc, "war launch"); launchedAt = now(mc); fStep = 1; t = 0; heapMax = 0; costMax = 0; TacticsTests.newWar("-fair"); KeepMovingTests.newWar(); PlanTests.newWar("-fair"); }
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
                        + String.format(Locale.ROOT, "%.2f", c) + " ms/tick, server " + String.format(Locale.ROOT, "%.1f", mc.getSingleplayerServer().getAverageTickTimeNanos() / 1e6) + " ms/tick, heap "
                        + String.format(Locale.ROOT, "%.0f", heapNow(true)) + "% after a full GC, paratroopers joined " + WarManager.parasJoined);
            }
            if (t == 3600) { attMin3 = WarManager.attackers; cityAt3 = WarManager.cityFighters; }
            if (WAVE_PIC) return waveShot(mc);
            TacticsTests.warTick(mc, false);
            PlanTests.warTick(mc);
            KeepMovingTests.tick(mc, now(mc) - launchedAt, !War.active() && t > 100);
            if (t % 20 == 0) {
                if (WarManager.breached) pic("phase11-gate-battle-fair", WarBuild.world(false, 34, 16, 152), WarBuild.world(false, 0, 4, 106), 120, false);
                if (Flag.progress > 0 && War.flag() != null) { Vec3 f = Vec3.atCenterOf(War.flag()); pic("phase11-capture", f.add(12, 8, 12), f, 80, false); }
                if (WarManager.paraDrops > 0 && War.flag() != null && !asked.contains("phase11-paratroopers-fair")) ropePic("phase11-paratroopers-fair");
                reinfPicTick("phase11c-reinforcements-fair");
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
                reinfWarCheck("seed " + WarManager.seed, secs);
                TacticsTests.warEnd("seed " + WarManager.seed, false);
                PlanTests.warEnd("seed " + WarManager.seed);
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
