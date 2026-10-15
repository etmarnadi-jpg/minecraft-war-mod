package ethan.bctest;

import ethan.warmachines.ModEntities;
import ethan.warmachines.War;
import ethan.warmachines.WarBuild;
import ethan.warmachines.WarManager;
import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.FighterJet;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.*;

/**
 * War phase 12 (SPEC-12): performance. BCTEST_ONLY=perf, on the built "War world" (selftest/run-bg.sh "War world").
 * <ol>
 * <li>Twelve fixed pictures (p12-*.png) for the zero-quality-loss proof: the same scenes at the same camera spots every
 *     run, the game ticks frozen for each shot, clouds off (they drift with the game time);</li>
 * <li>the war: launched, the frame times (every frame, through {@code FrameMixin}), the server's tick times, the garbage
 *     collector and a Java Flight Recorder profile are recorded; at 1 minute (and 150+ war units) the player flies a jet over
 *     the city at cruise for 75 s, then rides inside the big tank for 75 s; the war is called off at 4:30;</li>
 * <li>the heap after a full GC before the war and 60 s after it (SPEC-12 item 4: grows under 60 MB).</li>
 * </ol>
 * Every number goes to the log as a "PERF" line; nothing here is a pass/fail of the old suite.
 */
public final class PerfTests {
    private PerfTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }
    static void cmd(Minecraft mc, String c) { run(mc, () -> JetViewTests.cmd(mc, c)); }
    static String f1(double d) { return String.format(Locale.ROOT, "%.1f", d); }
    static String f2(double d) { return String.format(Locale.ROOT, "%.2f", d); }

    // ------------------------------------------------------------------ frame times (FrameMixin calls frame() at the start of every frame)
    private static volatile boolean rec;
    private static long lastFrame;
    private static final float[] FR = new float[600_000];
    private static int nf;
    public static void frame() {
        long now = System.nanoTime();
        if (rec && lastFrame != 0 && nf < FR.length) FR[nf++] = (now - lastFrame) / 1e6f;
        lastFrame = now;
    }

    // ------------------------------------------------------------------ server tick times (Fabric start/end of each server tick)
    private static volatile boolean srvRec;
    private static long st0;
    private static final float[] TK = new float[200_000];
    private static volatile int nt;
    private static long cpu0, gcAt0;
    private static int slowLogged;
    private static final java.lang.management.ThreadMXBean TMX = ManagementFactory.getThreadMXBean();
    private static boolean hooked;
    private static void hook() {
        if (hooked) return;
        hooked = true;
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(s -> { st0 = System.nanoTime(); cpu0 = TMX.getCurrentThreadCpuTime(); gcAt0 = gc()[0]; });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (!srvRec || nt >= TK.length) return;
            float ms = (System.nanoTime() - st0) / 1e6f;
            TK[nt++] = ms;
            // a tick over 100 ms: how much of it the server thread was on a core (the rest it waited: other threads, the Mac), and GCs in it
            if (ms > 100 && slowLogged++ < 40) log("PERF slow server tick " + f1(ms) + " ms, the server thread on a core " + f1((TMX.getCurrentThreadCpuTime() - cpu0) / 1e6) + " ms of it, GC collections in it " + (gc()[0] - gcAt0));
        });
    }

    /** A measured stretch: frame and tick indexes, the clock, the collectors. */
    private static final class Win {
        final String name; final int f0, k0; final long c0; final long gcN0, gcMs0, pres0;
        Win(String name) { this.name = name; f0 = nf; k0 = nt; c0 = System.nanoTime(); long[] g = gc(); gcN0 = g[0]; gcMs0 = g[1]; pres0 = presentNanos; }
    }
    /** Time the render thread spends handing the finished frame to the screen (PerfCullMixin on the surface's present: the swap waits for the graphics chip). */
    public static volatile long presentNanos;
    private static long[] gc() {
        long n = 0, ms = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) { n += Math.max(0, b.getCollectionCount()); ms += Math.max(0, b.getCollectionTime()); }
        return new long[]{n, ms};
    }
    private static void report(Win w) {
        double secs = (System.nanoTime() - w.c0) / 1e9;
        int fn = nf - w.f0, kn = nt - w.k0;
        float[] f = Arrays.copyOfRange(FR, w.f0, nf), k = Arrays.copyOfRange(TK, w.k0, nt);
        Arrays.sort(f); Arrays.sort(k);
        double fsum = 0; for (float x : f) fsum += x;
        double avgFps = fn > 0 ? fn / (fsum / 1000.0) : 0;
        // the slowest 1% of frames: the average frame time of the slowest 1%, as FPS; and the 99th percentile frame
        int one = Math.max(1, fn / 100);
        double slowSum = 0; for (int i = fn - one; i < fn; i++) if (i >= 0) slowSum += f[i];
        double low1 = fn > 0 ? 1000.0 / (slowSum / one) : 0, p99 = fn > 0 ? f[Math.min(fn - 1, (int) (fn * 0.99))] : 0;
        double ksum = 0; for (float x : k) ksum += x;
        int over50 = 0, over100 = 0; for (float x : k) { if (x > 50) over50++; if (x > 100) over100++; }
        long[] g = gc();
        log("PERF " + w.name + ": " + f1(secs) + " s; client " + fn + " frames, average " + f1(avgFps) + " FPS, slowest 1% " + f1(low1) + " FPS (99th percentile frame " + f1(p99) + " ms), worst frame "
                + f1(fn > 0 ? f[fn - 1] : 0) + " ms; server " + kn + " ticks = " + f2(kn / secs) + " TPS, tick average " + f2(kn > 0 ? ksum / kn : 0) + " ms, median " + f2(kn > 0 ? k[kn / 2] : 0)
                + " ms, worst " + f1(kn > 0 ? k[kn - 1] : 0) + " ms, over 50 ms " + over50 + ", over 100 ms " + over100 + " (" + f2(over100 / Math.max(secs / 60, 1e-9)) + " a minute); GC " + (g[0] - w.gcN0) + " collections, "
                + (g[1] - w.gcMs0) + " ms in all; frame handed to the screen (present) " + f1(fn > 0 ? (presentNanos - w.pres0) / 1e6 / fn : 0) + " ms of the average " + f1(fn > 0 ? fsum / fn : 0) + " ms frame; frame cap now " + Minecraft.getInstance().getFramerateLimitTracker().getFramerateLimit() + " (" + Minecraft.getInstance().getFramerateLimitTracker().getThrottleReason() + ")");
    }

    private static double heapMb(boolean gc) {
        if (gc) {
            try {
                ManagementFactory.getPlatformMBeanServer().invoke(new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"), "gcRun", null, null);
            } catch (Exception e) { System.gc(); }
        }
        Runtime r = Runtime.getRuntime();
        return (r.totalMemory() - r.freeMemory()) / 1048576.0;
    }
    private static String heapLine(double mb) {
        return f1(mb) + " MB (" + f1(mb * 1048576.0 * 100 / Runtime.getRuntime().maxMemory()) + "% of " + Runtime.getRuntime().maxMemory() / 1048576 + " MB)";
    }

    // ------------------------------------------------------------------ the steps
    private static int step, t;
    private static Vec3 lookAt;
    private static float holdYaw = Float.NaN, holdPitch;
    private static net.minecraft.client.CloudStatus clouds0;

    public static boolean tick(Minecraft mc) {
        t++;
        hold(mc);
        // a player at the keys: without input the game caps itself at 30 FPS after 60 s and 10 FPS after 10 minutes ("reduce FPS
        // when AFK", Ethan's option inactivityFpsLimit "afk"); the test sends no keys, so it tells the game every tick that someone plays
        mc.getFramerateLimitTracker().onInputReceived();
        try {
            switch (step) {
                case 0 -> { if (setup(mc)) next(); }
                case 1 -> { if (pictures(mc)) next(); }
                case 2 -> { if (peace(mc)) next(); }
                case 3 -> { if (war(mc)) next(); }
                case 4 -> { if (after(mc)) { next(); return true; } }
                default -> { return true; }
            }
        } catch (RuntimeException e) {
            log("FAIL T-P step " + step + " threw " + e);
            e.printStackTrace();
            next();
        }
        return false;
    }
    private static void next() { step++; t = 0; }

    /** Every client tick: the spectator camera keeps looking at its point, a rider keeps his look. */
    private static void hold(Minecraft mc) {
        if (mc.player == null) return;
        if (lookAt != null) {
            if (mc.player.isSpectator()) { mc.player.getAbilities().flying = true; mc.player.setDeltaMovement(Vec3.ZERO); }
            mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, lookAt);
        } else if (!Float.isNaN(holdYaw)) {
            mc.player.setYRot(holdYaw); mc.player.yRotO = holdYaw;
            mc.player.setXRot(holdPitch); mc.player.xRotO = holdPitch;
        }
    }
    static void face(Minecraft mc, Vec3 from, Vec3 to) {
        lookAt = to;
        holdYaw = Float.NaN;
        run(mc, () -> {
            ServerPlayer p = gp(mc);
            if (ethan.warmachines.Inside.serverTank(p) != null) ethan.warmachines.Inside.leave(p, false);
            if (p.getVehicle() != null) p.stopRiding();
            if (p.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(from.x, from.y, from.z);
            p.setDeltaMovement(Vec3.ZERO);
        });
    }

    private static boolean setup(Minecraft mc) {
        if (t == 1) {
            hook();
            WarBuildTestsAccess.server = mc.getSingleplayerServer();
            var o = mc.options;
            log("PERF setup: window " + mc.getWindow().getWidth() + " x " + mc.getWindow().getHeight() + " pixels; render distance " + o.renderDistance().get() + ", simulation distance "
                    + o.simulationDistance().get() + ", entity distance " + o.entityDistanceScaling().get() + ", max FPS " + o.framerateLimit().get() + ", particles " + o.particles().get()
                    + ", graphics " + o.graphicsPreset().get() + ", biome blend " + o.biomeBlendRadius().get() + "; heap max " + Runtime.getRuntime().maxMemory() / 1048576 + " MB; JVM "
                    + String.join(" ", ManagementFactory.getRuntimeMXBean().getInputArguments()).replaceAll("-Dminecraft\\.launcher\\S*|--accessToken \\S+", ""));
            log("PERF setup: processors " + Runtime.getRuntime().availableProcessors() + ", city " + WarBuild.cityCentre + ", base " + WarBuild.baseCentre);
            if (WarBuild.cityCentre == null || WarBuild.baseCentre == null) { log("FAIL T-P no city or base on record (run it on \"War world\")"); step = 99; return false; }
            JetViewTests.cmd(mc, "time set 6000"); JetViewTests.cmd(mc, "weather clear");
            JetViewTests.cmd(mc, "gamerule advance_time false");
            JetViewTests.cmd(mc, "gamerule advance_weather false");
            run(mc, () -> { var p = gp(mc); p.setPermanentlyInvulnerable(true); p.getInventory().clearContent();
                if (ethan.warmachines.Doom.isDoom(p)) ethan.warmachines.Doom.deactivate(p, false); });
            if (War.active()) cmd(mc, "war stop");
        }
        return t > 40;
    }

    // ------------------------------------------------------------------ 1: the twelve pictures
    private static BlockPos pad;
    private static final List<Entity> scene = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** A pad spot (x across, y up, z: minus is north) in the world. */
    private static Vec3 at(double x, double y, double z) { return new Vec3(pad.getX() + 0.5 + x, pad.getY() + y, pad.getZ() + 0.5 + z); }
    private static <T extends Entity> T put(ServerLevel l, net.minecraft.world.entity.EntityType<T> type, double x, double y, double z, float yaw) {
        T e = type.create(l, EntitySpawnReason.COMMAND);
        Vec3 p = at(x, y, z);
        e.snapTo(p.x, p.y, p.z, yaw, 0f);
        if (e instanceof Mob m) { m.setNoAi(true); m.setYHeadRot(yaw); m.setYBodyRot(yaw); }
        if (e instanceof ethan.warmachines.entity.Humvee h) h.setPaint(ethan.warmachines.entity.Humvee.OLIVE);   // the paint is random: the same in every run's pictures
        l.addFreshEntity(e);
        scene.add(e);
        return e;
    }
    private static void clearScene() { for (Entity e : scene) { for (Entity p : e.getPassengers()) if (!(p instanceof ServerPlayer)) p.discard(); e.ejectPassengers(); e.discard(); } scene.clear(); }
    private static void ride(ServerPlayer p, Entity v) {
        if (ethan.warmachines.Inside.serverTank(p) != null) ethan.warmachines.Inside.leave(p, false);
        if (p.getVehicle() != null) p.stopRiding();
        p.setGameMode(GameType.SURVIVAL);
        p.teleportTo(v.getX(), v.getY() + 1, v.getZ());
        p.startRiding(v, false, true);
    }

    private record Shot(String name, int delay, CameraType cam) {}
    private static final Shot[] SHOTS = {
            new Shot("p12-jet-cockpit", 200, CameraType.FIRST_PERSON), new Shot("p12-jet-chase", 60, CameraType.THIRD_PERSON_BACK),
            new Shot("p12-heli-outside", 60, CameraType.FIRST_PERSON), new Shot("p12-heli-cabin", 60, CameraType.FIRST_PERSON),
            new Shot("p12-humvee-outside", 60, CameraType.FIRST_PERSON), new Shot("p12-humvee-driver", 60, CameraType.FIRST_PERSON),
            new Shot("p12-bigtank-outside", 60, CameraType.FIRST_PERSON), new Shot("p12-bigtank-inside", 80, CameraType.FIRST_PERSON),
            new Shot("p12-war-scene", 60, CameraType.FIRST_PERSON), new Shot("p12-base", 200, CameraType.FIRST_PERSON),
            new Shot("p12-city", 200, CameraType.FIRST_PERSON), new Shot("p12-city-street", 160, CameraType.FIRST_PERSON)};
    private static int si = -1, sT;
    private static Win padWin;
    private static final List<String> taken = new ArrayList<>();

    private static boolean pictures(Minecraft mc) {
        if (t == 1) {
            clouds0 = mc.options.cloudStatus().get();
            mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
            BlockPos b = WarBuild.baseCentre;
            pad = new BlockPos(b.getX() + 260, 160, b.getZ());
            face(mc, at(0, 8, 30), at(0, 0, 0));
            run(mc, () -> {
                ServerLevel l = gp(mc).level();
                for (int x = -40; x <= 40; x++) for (int z = -44; z <= 40; z++) {
                    l.setBlock(pad.offset(x, -1, z), (x + z & 7) == 0 ? Blocks.STONE.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                    for (int y = 0; y <= 30; y++) if (!l.getBlockState(pad.offset(x, y, z)).isAir()) l.setBlock(pad.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                log("dbg picture pad at " + pad.toShortString());
            });
        }
        if (t < 40) return false;
        // the empty pad for 5 s: what this window can draw with almost nothing in it (the machine's own limit in this test)
        if (t == 40) { rec = true; srvRec = true; padWin = new Win("empty stone pad, nothing in view (the machine's own limit)"); }
        if (t < 140) return false;
        if (t == 140) { report(padWin); rec = false; srvRec = false; }
        if (si < 0) { si = 0; sT = 0; }
        if (si >= SHOTS.length) {
            mc.options.cloudStatus().set(clouds0);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            run(mc, PerfTests::clearScene);
            log("PERF pictures: " + String.join(", ", taken));
            return true;
        }
        Shot s = SHOTS[si];
        sT++;
        if (sT == 1) { scene(mc, s.name); mc.options.setCameraType(s.cam); }
        // a rider's picture waits until his own game has him in the vehicle (or inside the big tank)
        if (sT == 2 && !Float.isNaN(holdYaw) && !riding(mc, s.name) && wait++ < 400) { sT--; if (wait == 400) log("dbg " + s.name + ": the client never had the player aboard"); return false; }
        if (sT == s.delay) cmd(mc, "tick freeze");
        if (sT == s.delay + 20) JetViewTests.hideHud(mc, true);
        if (sT == s.delay + 24) { JetViewTests.shot(mc, s.name + ".png"); taken.add(s.name);
            log("dbg picture " + s.name + ": camera " + f1(mc.gameRenderer.mainCamera().position().x) + " " + f1(mc.gameRenderer.mainCamera().position().y) + " " + f1(mc.gameRenderer.mainCamera().position().z)
                    + ", vehicle " + (mc.player.getVehicle() == null ? "none" : mc.player.getVehicle().getType().toShortString())); }
        if (sT == s.delay + 40) { JetViewTests.hideHud(mc, false); cmd(mc, "tick unfreeze"); }
        if (sT == s.delay + 46) { si++; sT = 0; wait = 0; }
        return false;
    }
    private static int wait;
    private static boolean riding(Minecraft mc, String name) {
        if (name.contains("bigtank-inside")) return ethan.warmachines.client.InsideTank.tank() != null;
        return mc.player.getVehicle() != null;
    }

    /** Sets up one picture's scene (server) and the camera (client). */
    private static void scene(Minecraft mc, String name) {
        switch (name) {
            case "p12-jet-cockpit" -> {
                rider(180f, 8f);
                run(mc, () -> { ServerLevel l = gp(mc).level(); clearScene(); FighterJet j = put(l, ModEntities.FIGHTER_JET, 0, 0, 0, 180f); j.displayPose(0f, 0f, true); ride(gp(mc), j); });
            }
            case "p12-jet-chase" -> rider(180f, 12f);
            case "p12-heli-outside" -> {
                run(mc, () -> { ServerLevel l = gp(mc).level(); clearScene(); put(l, ModEntities.HELICOPTER, 0, 0, 0, 180f); });
                face(mc, at(16, 6, 12), at(0, 2.5, 0));
            }
            case "p12-heli-cabin" -> { rider(180f, 6f); run(mc, () -> ride(gp(mc), scene.get(0))); }
            case "p12-humvee-outside" -> {
                run(mc, () -> { ServerLevel l = gp(mc).level(); clearScene(); put(l, ModEntities.HUMVEE_GUN, 0, 0, 0, 180f); });
                face(mc, at(8, 4, 9), at(0, 1.2, 0));
            }
            case "p12-humvee-driver" -> { rider(180f, 6f); run(mc, () -> ride(gp(mc), scene.get(0))); }
            case "p12-bigtank-outside" -> {
                run(mc, () -> { ServerLevel l = gp(mc).level(); clearScene(); put(l, ModEntities.BIG_TANK, 0, 0, 0, 180f); });
                face(mc, at(30, 14, 26), at(0, 3, 0));
            }
            case "p12-bigtank-inside" -> {
                rider(180f, 6f);
                run(mc, () -> { var p = gp(mc); if (p.getVehicle() != null) p.stopRiding(); p.setGameMode(GameType.SURVIVAL);
                    BigTankWalkTests.putInside(p, (BigTank) scene.get(0), 4.0, BigTank.DECK_Y, -2.8); });
            }
            case "p12-war-scene" -> {
                run(mc, () -> {
                    ServerLevel l = gp(mc).level(); clearScene();
                    put(l, ModEntities.TANK, -9, 0, 6, 180f);
                    put(l, ModEntities.HUMVEE_TROOP, 9, 0, 8, 180f);
                    var kinds = ethan.warmachines.entity.Soldier.Kind.values();
                    for (int i = 0; i < 8; i++) {
                        var s = ethan.warmachines.entity.Soldier.spawn(l, at(-7 + i * 2, 0, -2 - (i % 2) * 2), kinds[i % 4 == 3 ? 5 : i % 3], pad, 0);
                        if (s != null) { s.setNoAi(true); s.snapTo(s.getX(), s.getY(), s.getZ(), 180f, 0f); s.setYHeadRot(180f); s.setYBodyRot(180f); scene.add(s); }
                    }
                    var ranks = ethan.warmachines.entity.VillageDefender.Rank.values();
                    for (int i = 0; i < 6; i++) {
                        var d = ethan.warmachines.entity.VillageDefender.spawn(l, at(-6 + i * 2.4, 0, -22), ranks[i % ranks.length], pad.offset(0, 0, -22), 0f);
                        if (d != null) { d.setNoAi(true); scene.add(d); }
                    }
                    put(l, ModEntities.VILLAGE_CANNON, 10, 0, -26, 0f);
                    put(l, ModEntities.VILLAGE_CATAPULT, -12, 0, -27, 0f);
                });
                face(mc, at(22, 9, 18), at(0, 1, -10));
            }
            case "p12-base" -> { run(mc, PerfTests::clearScene); face(mc, WarBuild.world(true, 0, 70, 60), WarBuild.world(true, 0, 0, -20)); }
            case "p12-city" -> face(mc, WarBuild.world(false, 0, 90, 60), WarBuild.world(false, 0, 0, -5));
            case "p12-city-street" -> face(mc, WarBuild.world(false, 70, 2.2, 0.5), WarBuild.world(false, 30, 3, 0.5));
            default -> {}
        }
    }
    private static void rider(float yaw, float pitch) { lookAt = null; holdYaw = yaw; holdPitch = pitch; }

    // ------------------------------------------------------------------ 2: the war, measured
    private static Win all, jetWin, tankWin;
    private static double heap0;
    private static jdk.jfr.Recording jfr;
    private static FighterJet jet;
    private static int phase, phaseT;
    private static double ang;
    private static Vec3 cc;
    private static final double R = 150, ALT = 62;

    /** Phase 12: the same watcher's place before the war (the city and the army at home), 10 s: what the war itself adds. */
    private static Win peaceWin;
    /** Phase 12 test only: which entities the client skips drawing (0 none, 1 all but the player, 2 the war mod's only); PerfCullMixin reads it. */
    public static volatile int hide;
    private static jdk.jfr.Recording peaceJfr;
    private static boolean peace(Minecraft mc) {
        if (t == 1) { WarTests.observe(mc); lookAt = WarBuild.world(false, 0, 10, 60); holdYaw = Float.NaN; }
        if (t == 60) {
            rec = true; srvRec = true; peaceWin = new Win("the watcher's place before the war (city and base, no war)");
            if (!"0".equals(System.getenv("PERF_JFR"))) {
                try { peaceJfr = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile")); peaceJfr.setName("peace"); peaceJfr.start(); }
                catch (Exception e) { log("dbg peace flight recorder not started: " + e); }
            }
        }
        // what the slow view is made of (measurement only, nothing is kept): the same place with entities not drawn, then looking at the sky
        if (t == 260) { report(peaceWin); hide = 1; peaceWin = new Win("the watcher's place, no entities drawn but the player (test only)"); }
        if (t == 360) { report(peaceWin); hide = 2; peaceWin = new Win("the watcher's place, the war mod's entities not drawn (test only)"); }
        if (t == 460) { report(peaceWin); hide = 0; rider(mc.player.getYRot(), -90f); peaceWin = new Win("the watcher's place looking straight up (test only)"); }
        if (t == 560) {
            report(peaceWin); rec = false; srvRec = false;
            if (peaceJfr != null) {
                try { peaceJfr.stop(); java.nio.file.Path out = mc.gameDirectory.toPath().resolve("perf-peace.jfr"); peaceJfr.dump(out); peaceJfr.close(); log("PERF peace flight recording written: " + out); }
                catch (Exception e) { log("dbg peace flight recording not written: " + e); }
            }
            return true;
        }
        return false;
    }

    /** The war helper threads' counts (an older build without them, measured for "before", says so). */
    private static String workers() {
        try { return ethan.warmachines.WarWorkers.stats(); } catch (Throwable e) { return "no war workers in this build"; }
    }

    private static boolean war(Minecraft mc) {
        if (t == 1) {
            WarTests.observe(mc);
            lookAt = WarBuild.world(false, 0, 10, 60); holdYaw = Float.NaN;
            run(mc, () -> log("PERF before the war: " + items(gp(mc).level())));
            if ("1".equals(System.getenv("PERF_DECAY"))) { ethan.warmachines.Shooting.warDropDecay = true; log("PERF experiment: blasts no player caused drop a share of their blocks (vanilla drop decay)"); }
            heap0 = heapMb(true);
            log("PERF heap before the war: " + heapLine(heap0) + " after a full GC");
            if (!"0".equals(System.getenv("PERF_JFR"))) {
                try {
                    jfr = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
                    jfr.setName("war");
                    jfr.start();
                } catch (Exception e) { log("dbg flight recorder not started: " + e); }
            }
            cmd(mc, "war launch");
            rec = true; srvRec = true;
            all = new Win("the whole war (launch to call off)");
            phase = 0; phaseT = 0;
        }
        phaseT++;
        if (t % 1200 == 0) {
            StringBuilder sb = new StringBuilder();
            double c = WarTests.warCost(sb);
            String cli = "the player's game: " + mc.level.getEntityCount() + " entities, particles " + mc.particleEngine.countParticles();
            run(mc, () -> {
                // phase 12: what the world holds (items on the ground, arrows ... cost every tick too)
                java.util.Map<String, Integer> kinds = new java.util.HashMap<>();
                int nAll = 0;
                for (Entity e : gp(mc).level().getAllEntities()) { nAll++; kinds.merge(e.getType().toShortString(), 1, Integer::sum); }
                StringBuilder top = new StringBuilder();
                kinds.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(8).forEach(x -> top.append(x.getKey()).append(' ').append(x.getValue()).append(", "));
                log("PERF war minute " + t / 1200 + ": " + items(gp(mc).level()) + "; " + cli);
                log("PERF war minute " + t / 1200 + ": war units " + WarTests.warEntities(gp(mc).level()) + ", war systems " + f2(c) + " ms a tick (" + sb.toString().trim() + "), entities " + nAll + " (" + top + "...), "
                        + workers() + ", " + WarManager.lastLine);
            });
        }
        switch (phase) {
            case 0 -> {   // the first minute: the army moves out; then the jet, once 150 war units are about
                if (phaseT >= 1200 && phaseT % 20 == 0) run(mc, () -> { int n = WarTests.warEntities(gp(mc).level()); if (n >= 150 || phaseT >= 2400) { units = n; go = true; } });
                if (go) { go = false; log("PERF the jet goes up: " + units + " war units alive, " + (phaseT / 20) + " s into the war"); startJet(mc); phase = 1; phaseT = 0; }
            }
            case 1 -> {   // the jet at cruise round the city
                FighterJet j = mc.player.getVehicle() instanceof FighterJet fj ? fj : null;
                if (j == null) { if (phaseT > 200) { log("dbg the player is not in the jet after 10 s"); phase = 2; phaseT = 0; } return false; }
                if (jetWin == null) jetWin = new Win("jet at cruise over the city (" + (int) R + " out, " + (int) ALT + " up)");
                Vec3 p = j.position();
                double a = Math.atan2(p.z - cc.z, p.x - cc.x) + 0.45;
                Vec3 aim = new Vec3(cc.x + Math.cos(a) * R, cc.y + ALT, cc.z + Math.sin(a) * R);
                lookAt = null;
                holdYaw = (float) Math.toDegrees(Math.atan2(-(aim.x - p.x), aim.z - p.z));
                holdPitch = (float) net.minecraft.util.Mth.clamp((p.y - (cc.y + ALT)) * 1.5, -12, 12);
                if (phaseT % 400 == 0) log("dbg jet at " + f1(p.x) + " " + f1(p.y) + " " + f1(p.z) + ", speed " + f2(j.speedShown()) + ", " + f1(Math.hypot(p.x - cc.x, p.z - cc.z)) + " from the city centre");
                if (phaseT >= 1500 + 40) {
                    report(jetWin);
                    phase = 2; phaseT = 0;
                    run(mc, () -> { var pl = gp(mc); if (pl.getVehicle() != null) pl.stopRiding(); if (jet != null) jet.discard(); });
                }
            }
            case 2 -> {   // inside the big tank on its way to the gate
                if (phaseT == 1) run(mc, () -> {
                    var bt = WarManager.bigTank();
                    var pl = gp(mc);
                    if (!(bt instanceof BigTank big)) { log("dbg no big tank in the war: the tank part is skipped"); noTank = true; return; }
                    pl.setGameMode(GameType.SURVIVAL);
                    BigTankWalkTests.putInside(pl, big, 4.0, BigTank.DECK_Y, -2.8);
                    log("dbg the player is inside the big tank at " + bt.blockPosition().toShortString() + " (stage " + WarManager.bigTankStage() + ")");
                });
                if (noTank) { phase = 3; phaseT = 0; return false; }
                var it = ethan.warmachines.client.InsideTank.tank();
                if (it == null) { if (phaseT > 400) { log("dbg the client never had the player inside the big tank"); phase = 3; phaseT = 0; } return false; }
                lookAt = null; holdYaw = it.getYRot(); holdPitch = 4f;
                if (tankWin == null) tankWin = new Win("inside the big tank (walk-in cabin, looking ahead)");
                if (phaseT % 400 == 0) log("dbg big tank at " + it.blockPosition().toShortString());
                if (tankWin != null && nf - tankWin.f0 > 0 && (System.nanoTime() - tankWin.c0) / 1e9 >= 75) {
                    report(tankWin);
                    phase = 3; phaseT = 0;
                    run(mc, () -> { var pl = gp(mc); ethan.warmachines.Inside.leave(pl, false); });
                }
            }
            case 3 -> {   // the watcher's place to 4:30, then call it off
                if (phaseT == 2) { WarTests.observe(mc); lookAt = WarBuild.world(false, 0, 10, 60); holdYaw = Float.NaN; }
                if (t >= 5400) {
                    cmd(mc, "war stop");
                    report(all);
                    rec = false; srvRec = false;
                    return true;
                }
            }
            default -> {}
        }
        return false;
    }
    /** Phase 12: the item entities lying about (how many, how old, where), and the arrows. */
    static String items(ServerLevel l) {
        int n = 0, young = 0, arrows = 0, nearCity = 0, nearBase = 0;
        long age = 0;
        Map<String, Integer> what = new HashMap<>();
        Vec3 city = Vec3.atCenterOf(WarBuild.cityCentre), base = Vec3.atCenterOf(WarBuild.baseCentre);
        for (Entity e : l.getAllEntities()) {
            if (e instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow) arrows++;
            if (!(e instanceof net.minecraft.world.entity.item.ItemEntity it)) continue;
            n++;
            age += it.getAge();
            if (it.getAge() < 1200) young++;
            if (e.position().distanceTo(city) < 120) nearCity++;
            if (e.position().distanceTo(base) < 160) nearBase++;
            what.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(it.getItem().getItem()).getPath(), 1, Integer::sum);
        }
        StringBuilder top = new StringBuilder();
        what.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(6).forEach(x -> top.append(x.getKey()).append(' ').append(x.getValue()).append(", "));
        return "items on the ground " + n + " (" + young + " younger than 60 s, average age " + (n > 0 ? age / n / 20 : 0) + " s; " + nearCity + " within 120 of the city centre, "
                + nearBase + " within 160 of the base; " + top + "...), arrows " + arrows;
    }

    private static volatile boolean go, noTank;
    private static volatile int units;

    private static void startJet(Minecraft mc) {
        cc = Vec3.atCenterOf(WarBuild.cityCentre);
        ang = Math.PI * 0.5;   // start on the far side from the base's road
        run(mc, () -> {
            ServerLevel l = gp(mc).level();
            var pl = gp(mc);
            pl.setGameMode(GameType.SURVIVAL);
            Vec3 p = new Vec3(cc.x + Math.cos(ang) * R, cc.y + ALT, cc.z + Math.sin(ang) * R);
            double a2 = ang + 0.3;
            Vec3 q = new Vec3(cc.x + Math.cos(a2) * R, cc.y + ALT, cc.z + Math.sin(a2) * R);
            float yaw = (float) Math.toDegrees(Math.atan2(-(q.x - p.x), q.z - p.z));
            FighterJet j = ModEntities.FIGHTER_JET.create(l, EntitySpawnReason.COMMAND);
            j.snapTo(p.x, p.y, p.z, yaw, 0f);
            j.displayPose(0.6f, 0f, false);
            j.display = false;
            j.spd = FighterJet.CRUISE;
            j.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 600, 4, false, false));
            l.addFreshEntity(j);
            jet = j;
            pl.teleportTo(p.x, p.y + 1, p.z);
            pl.startRiding(j, false, true);
            holdYaw = yaw; holdPitch = 0f;
        });
        lookAt = null;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    // ------------------------------------------------------------------ 3: after the war
    private static boolean after(Minecraft mc) {
        if (t == 1200) {
            double h = heapMb(true);
            log("PERF heap 60 s after the war was called off: " + heapLine(h) + " after a full GC; the war added " + f1(h - heap0) + " MB (SPEC-12 item 4 wants under 60)");
            if (jfr != null) {
                try {
                    jfr.stop();
                    java.nio.file.Path out = mc.gameDirectory.toPath().resolve("perf-war.jfr");
                    jfr.dump(out);
                    jfr.close();
                    log("PERF flight recording written: " + out);
                } catch (Exception e) { log("dbg flight recording not written: " + e); }
            }
            try {
                var pt = ethan.warmachines.WarWorkers.planThreads;
                log("PERF " + ethan.warmachines.WarWorkers.stats() + "; plan steps ran on " + new java.util.TreeSet<>(pt) + (pt.isEmpty() || pt.stream().anyMatch(n -> n.contains("Server")) ? " (NOT the helpers only)" : " (helpers only, never the server thread)"));
            } catch (Throwable e) { log("PERF war workers: none in this build"); }
            log("PERF done");
            return true;
        }
        return false;
    }
}
