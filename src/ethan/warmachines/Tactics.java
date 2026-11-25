package ethan.warmachines;

import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.FighterJet;
import ethan.warmachines.entity.Helicopter;
import ethan.warmachines.entity.Humvee;
import ethan.warmachines.entity.Machine;
import ethan.warmachines.entity.Soldier;
import ethan.warmachines.entity.Tank;
import ethan.warmachines.entity.TroopTruck;
import ethan.warmachines.entity.VillageCleric;
import ethan.warmachines.entity.VillageDefender;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * War phase 11D (SPEC-11D, STRATEGY-LIST.md "new" items): the fighting's tactics, for both sides where it makes sense.
 * <ul>
 * <li>COVER: a soldier or archer under fire looks for a spot within 7 blocks with a block between it and the shooter (a few
 *     standable spots round it, a quick look for something solid on the shooter's side, then at most 4 rays) and runs
 *     there; from cover it leans out every 1.5 s to fire and back in ({@link Soldier}, {@link VillageDefender}). Next to a
 *     friendly tank, truck or Humvee the lee of the machine counts as cover (MOVING COVER), and soldiers walking the same
 *     way as one of our machines walk behind it.</li>
 * <li>SHELL COVER: a shell, boulder or bomb that will land within about 2 s warns everyone of the other side near where
 *     it will land ({@link #incoming}); they run out of the blast, to cover if there is some.</li>
 * <li>HIGH GROUND: some of the army's line take the high ground in front of the city (4+ up, in sight of the gate,
 *     within 40 of the line; after the breach, on the way to the gate, for 45 s of covering fire); the city's archers
 *     already hold the towers and the wall-walk.</li>
 * <li>BOUNDING: two groups of the army's troops on a long walk take turns: one moves about 18 blocks while the other
 *     stands and fires ({@link #boundMoves}); FLANK: when the front is stuck for 60 s, 8 riflemen go round to the
 *     weakest stretch of the front wall (after the breach: round inside the gate); PINCER: the reinforcement wave's ground
 *     units come by two routes at once.</li>
 * <li>RETREAT: a soldier under 30% health (or whose squad is down to under 40%) falls back to the nearest medic and goes
 *     back when healed; a swordsman under 30% falls back to a cleric.</li>
 * <li>SUPPRESS: machine gunners and door gunners keep firing at where an enemy was last seen; a city unit near where the
 *     rounds land ducks into cover for 2 s and does not fire meanwhile ({@link #suppress}).</li>
 * <li>ARMOUR: after the breach infantry near a tank follow it (behind it, within 8) through the gate.</li>
 * <li>SORTIE: when the army has under 40% of its start near the gate (after the breach), 8-12 swordsmen and 2 golems
 *     rush out at it and come back after 20 s; PLUG: when the gate is breached 4 swordsmen and a golem stand in the gap;
 *     RETAKE: while the flag is being taken, 6 more defenders run to it ({@link KeepDefence}).</li>
 * <li>SCOUT: a jet over the city, a sniper with a target or a flare marks the city's units it sees on the radar and the
 *     map wall for 30 s ({@link #revealed}); the army's tanks and gunners prefer marked targets a little.</li>
 * <li>MORALE: within 12 of an officer (or the Captain's helicopter) soldiers fire 10% faster and ignore the retreat rule
 *     once; city archers within 12 of a knight shoot 10% faster.</li>
 * </ul>
 * Each tactic logs {@code [war] tactic: <name> <who> <why>} (the first {@link #LOG_MAX} of each a war) and is counted in
 * {@link #COUNT} (the war manager's minute line). Cost: every search is staggered (every 10 to 40 ticks per unit) and
 * cheap (a few block reads, at most 4 rays); timed per system ({@link #SYSTEMS}) in {@link PerfStats} and here for the
 * whole war ({@link #avgMs}, {@link #worstMs}).
 */
public final class Tactics {
    private Tactics() {}

    public static final String[] NAMES = {"cover", "moving-cover", "shell-cover", "high-ground", "bounding", "flank", "pincer", "retreat",
            "suppress", "armour", "sortie", "plug", "retake", "scout", "morale"};
    public static final int COVER = 0, MOVING = 1, SHELL = 2, HIGH = 3, BOUND = 4, FLANK = 5, PINCER = 6, RETREAT = 7, SUPPRESS = 8,
            ARMOUR = 9, SORTIE = 10, PLUG = 11, RETAKE = 12, SCOUT = 13, MORALE = 14;
    /** Times each tactic was used this war, and where and when it last was (the self-test's pictures). */
    public static final int[] COUNT = new int[NAMES.length];
    public static final Vec3[] LAST_AT = new Vec3[NAMES.length];
    public static final long[] LAST_TICK = new long[NAMES.length];
    private static final int[] LOGGED = new int[NAMES.length];
    public static final int LOG_MAX = 25;

    /** Self-test hooks: tactic events counted since the game started (never reset). */
    public static final int[] EVER = new int[NAMES.length];
    /** Self-test: the soldiers' and defenders' own tactics also outside a war (the staged checks T-S2, T-S3). */
    public static volatile boolean testOn;
    /** Self-test T-S4: the last sortie's and plug's men, and when (game time). */
    public static final List<VillageDefender> SORTIE_MEN = new ArrayList<>(), PLUG_MEN = new ArrayList<>();
    public static volatile long sortieAt = -1, plugAt = -1;
    /** Self-test: sortie checks put off because the army was in the gate's passage. */
    public static int sortieBlocked;
    /** Self-test: the last sortie check found the army in the gate's passage. */
    public static volatile boolean gateBusy;
    public static long flankAt() { return flankAt; }
    public static long flank2At() { return flank2At; }

    /** Self-test: where the flanking group is (the middle of those on foot with a flank route), null if none. */
    public static Vec3 flankersAt() {
        double x = 0, y = 0, z = 0;
        int n = 0;
        for (WarManager.Unit u : WarManager.units()) if (u.alive() && u.flank != null && u.e.getVehicle() == null) { x += u.e.getX(); y += u.e.getY(); z += u.e.getZ(); n++; }
        return n == 0 ? null : new Vec3(x / n, y / n, z / n);
    }
    public static int flankers() { int n = 0; for (WarManager.Unit u : WarManager.units()) if (u.alive() && u.flank != null) n++; return n; }

    /** Self-test T-S4: a sortie now from the gate at the army's nearest unit outside (or 30 out of the gate). */
    public static int sortieNow(ServerLevel l, String why) {
        Vec3 go = WarManager.gateOut();
        Entity best = null;
        double bd = 60 * 60;
        for (WarManager.Unit u : WarManager.units()) if (u.alive() && u.e.getVehicle() == null && u.role == WarManager.Role.TROOP) {
            double d = u.e.distanceToSqr(go);
            if (d < bd && WarManager.local(false, u.e.position())[1] > 108) { bd = d; best = u.e; }
        }
        return sortie(l, WarManager.gateIn(), best != null ? best.position() : WarManager.city(0, 1, 135), why, l.getGameTime());
    }
    /** The city's frame (the self-test's places). */
    public static Vec3 cityPoint(double lx, double ly, double lz) { return WarManager.city(lx, ly, lz); }
    public static double[] cityLocal(Vec3 w) { return WarManager.local(false, w); }
    /** The keep's hall under the flag (the self-test's flag check). */
    public static Vec3 keepHall() { return WarManager.keepHall(); }
    /** Outside the city's gate (the sortie goes out this way). */
    public static Vec3 gateOut() { return WarManager.gateOut(); }

    public static void log(int k, String who, String why, Vec3 at, long now) {
        COUNT[k]++;
        EVER[k]++;
        if (at != null) { LAST_AT[k] = at; LAST_TICK[k] = now; }
        if (LOGGED[k]++ < LOG_MAX) out("[war] tactic: " + NAMES[k] + " " + who + " " + why);
    }

    // the tactics' log lines wait here and are printed at the start of the next war-manager tick, outside the tactics'
    // cost books (quick war runs 4 and 6: single calls of 11.7 and 26.0 ms with no GC that only logged a line; printing
    // goes through Minecraft's logger to two files). The printing's own time is checked in flushLog.
    private static final List<String> PENDING = new ArrayList<>();
    public static void out(String line) { if (PENDING.size() < 400) PENDING.add(line); }
    /** Self-test: the slowest printing of the waiting lines (ms) and how many lines it was. */
    public static double flushWorstMs;
    public static int flushWorstLines;

    public static void flushLog() {
        if (PENDING.isEmpty()) return;
        long t0 = System.nanoTime();
        int n = PENDING.size();
        for (String line : PENDING) System.out.println(line);
        PENDING.clear();
        double ms = (System.nanoTime() - t0) / 1e6;
        if (ms > flushWorstMs) { flushWorstMs = ms; flushWorstLines = n; }
        if (ms > 2.5 && flushSlow++ < 20) System.out.println(String.format(Locale.ROOT, "[war] tactic log: printing %d lines took %.2f ms", n, ms));
    }
    private static int flushSlow;

    public static String counts() {
        StringBuilder sb = new StringBuilder("tactics");
        for (int k = 0; k < NAMES.length; k++) sb.append(k == 0 ? " " : ", ").append(NAMES[k]).append(' ').append(COUNT[k]);
        return sb.toString();
    }

    // ------------------------------------------------------------------ cost
    public static final String[] SYSTEMS = {"tactic-cover", "tactic-retreat", "tactic-suppress", "tactic-group", "tactic-scout", "tactic-morale", "tactic-defend"};
    public static final int C_COVER = 0, C_RETREAT = 1, C_SUPPRESS = 2, C_GROUP = 3, C_SCOUT = 4, C_MORALE = 5, C_DEFEND = 6;
    private static final long[] tickNs = new long[SYSTEMS.length], sumNs = new long[SYSTEMS.length], maxNs = new long[SYSTEMS.length];
    private static final int[] ticks = new int[SYSTEMS.length];
    private static long foldTick = Long.MIN_VALUE;

    /** Adds the time since t0 to a tactics system (PerfStats and the war's own book). */
    public static void cost(int sys, long t0, long now) {
        long d = System.nanoTime() - t0;
        PerfStats.SERVER.add(SYSTEMS[sys], t0);
        if (now != foldTick) fold(now);
        tickNs[sys] += d;
        // a slow call: was the JVM's garbage collector at work in this tick (its pause lands in whatever code runs)?
        // (phase 11F: against the count at the tick's start, so a pause inside the tick's first call counts too: the fold
        // below runs after that call and read the count with the pause already in it)
        if (d > 1_000_000 && !gcTick[sys] && gcCount() != (tickWall > 0 && tickWall <= t0 ? gcAtTickStart : gcAtFold)) gcTick[sys] = true;
        // a slow call: did the server thread run all that time? Its own CPU time since the tick began (read only now, for a
        // slow call; the tick's start is read by tickStart) against the clock: the gap is time it was not running (the Mac
        // busy with other programs, a JVM-wide pause); half the call or more not running marks the tick
        double off = -1;
        if (d > 2_500_000 && tickWall > 0 && tickWall <= t0 && TMX != null) {
            off = ((System.nanoTime() - tickWall) - (TMX.getCurrentThreadCpuTime() - tickCpu)) / 1e6;
            if (off * 1e6 > d / 2.0) stallTick[sys] = true;
        }
        if (d > 2_500_000 && spikes++ < 30)
            out(String.format(Locale.ROOT, "[war] tactic cost: a slow call, %s %.2f ms (%s)%s%s%s", SYSTEMS[sys], d / 1e6, ctx, gcTick[sys] ? ", the garbage collector ran this tick" : "",
                    lastPathAt >= t0 ? String.format(Locale.ROOT, ", a path in it took %.2f ms", lastPathMs) : "",
                    off >= 0 ? String.format(Locale.ROOT, ", the server thread was not running for %.2f ms of this tick so far", off) : ""));
    }

    private static final java.lang.management.ThreadMXBean TMX = cpuBean();
    private static long tickCpu, tickWall;
    private static java.lang.management.ThreadMXBean cpuBean() {
        try {
            var b = java.lang.management.ManagementFactory.getThreadMXBean();
            return b.isCurrentThreadCpuTimeSupported() ? b : null;
        } catch (RuntimeException e) { return null; }
    }

    /** The start of each server tick (in a war or a staged test): the thread's CPU time and the clock, for the slow-call check. */
    public static void tickStart() {
        if (TMX == null || !War.active() && !testOn) { tickWall = 0; return; }
        if (!TMX.isThreadCpuTimeEnabled()) TMX.setThreadCpuTimeEnabled(true);
        tickCpu = TMX.getCurrentThreadCpuTime();
        gcAtTickStart = gcCount();
        tickWall = System.nanoTime();
    }
    private static long gcAtTickStart;

    /** What the tactics code was doing (the slow-call lines). */
    public static String ctx = "";
    private static int spikes;
    private static final boolean[] gcTick = new boolean[SYSTEMS.length], stallTick = new boolean[SYSTEMS.length];
    private static final int[] stallTicks = new int[SYSTEMS.length];
    private static long gcAtFold;
    private static final long[] maxNsClean = new long[SYSTEMS.length];
    private static final int[] gcTicks = new int[SYSTEMS.length];

    static long gcCount() {
        long n = 0;
        for (var b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, b.getCollectionCount());
        return n;
    }

    private static void fold(long now) {
        for (int k = 0; k < SYSTEMS.length; k++) {
            if (tickNs[k] == 0) { gcTick[k] = false; stallTick[k] = false; continue; }
            sumNs[k] += tickNs[k];
            maxNs[k] = Math.max(maxNs[k], tickNs[k]);
            if (gcTick[k]) gcTicks[k]++;
            else if (stallTick[k]) stallTicks[k]++;
            else maxNsClean[k] = Math.max(maxNsClean[k], tickNs[k]);
            ticks[k]++;
            tickNs[k] = 0;
            gcTick[k] = false; stallTick[k] = false;
        }
        foldTick = now;
        gcAtFold = gcCount();
    }

    /** Average ms in a tick it ran, this war (-1 if it never ran). */
    public static double avgMs(int sys) { fold(foldTick + 1); return ticks[sys] == 0 ? -1 : sumNs[sys] / 1e6 / ticks[sys]; }
    /** The worst tick, and the worst tick without a garbage-collector pause in it, and how many ticks had one. */
    public static double worstMs(int sys) { return maxNs[sys] / 1e6; }
    public static double worstCleanMs(int sys) { return maxNsClean[sys] / 1e6; }
    public static int gcTicks(int sys) { return gcTicks[sys]; }
    /** Ticks with a slow call during which the server thread was not running for half of it or more (left out of the clean worst). */
    public static int stallTicks(int sys) { return stallTicks[sys]; }
    public static int ticksRan(int sys) { return ticks[sys]; }

    /** Self-test T-S6: units seen inside blocks (the longest run, ticks), and units that swapped tactics too often. */
    public static int stuckMax, oscillating;
    public static String stuckWhat = "", oscWhat = "";

    // ------------------------------------------------------------------ the war's state
    private static final Map<Integer, Long> REVEALED = new HashMap<>();
    private static final Map<IronGolem, Object[]> GOLEM = new WeakHashMap<>();   // {spot Vec3, until Long, kind Integer}
    private static final Set<UUID> BROKEN = new HashSet<>();
    private static final Set<Integer> LOGGED_IDS = new HashSet<>();
    private static final Map<Integer, Integer> STUCK = new HashMap<>();
    private static final List<Vec3> HIGH_SPOTS = new ArrayList<>();
    private static boolean highDone, plugDone, pincerLogged;
    private static int highTries;
    private static long highTryAt = -100000;
    private static long lastSortie = -100000, flankAt = -1, flank2At = -1, lastBoundLog = -1;
    private static int pincerSide;
    public static volatile long sortieUntil = -1;

    public static void newWar() { sortieBlocked = 0; gateBusy = false;
        pathWorstMs = 0; flushWorstMs = 0; flushWorstLines = 0;
        Arrays.fill(COUNT, 0);
        Arrays.fill(LOGGED, 0);
        Arrays.fill(LAST_AT, null);
        Arrays.fill(sumNs, 0); Arrays.fill(maxNs, 0); Arrays.fill(ticks, 0); Arrays.fill(tickNs, 0); Arrays.fill(maxNsClean, 0); Arrays.fill(gcTicks, 0); Arrays.fill(gcTick, false); Arrays.fill(stallTicks, 0); Arrays.fill(stallTick, false); spikes = 0; groupSlow = 0;
        REVEALED.clear(); GOLEM.clear(); BROKEN.clear(); LOGGED_IDS.clear(); STUCK.clear(); HIGH_SPOTS.clear();
        highDone = false; plugDone = false; pincerLogged = false; fhQ = null; fhTick = -1; fhNs = 0; highTries = 0; highTryAt = -100000;
        lastSortie = -100000; flankAt = -1; flank2At = -1; lastBoundLog = -1; pincerSide = 0; sortieUntil = -1;
        SORTIE_MEN.clear(); PLUG_MEN.clear(); sortieAt = -1; plugAt = -1;
        stuckMax = 0; oscillating = 0; stuckWhat = ""; oscWhat = "";
    }

    /** True the first time this id is seen for this key (one log line per unit and tactic). */
    public static boolean first(int key, Entity e) { return LOGGED_IDS.add(key * 1_000_000 + Math.floorMod(e.getId(), 1_000_000)); }

    public static String at(Entity e) { return "at " + e.getBlockX() + "," + e.getBlockZ(); }
    public static String at(Vec3 v) { return "at " + Mth.floor(v.x) + "," + Mth.floor(v.z); }
    public static String name(Entity e) {
        if (e instanceof Soldier s) return s.kind().name().toLowerCase(Locale.ROOT);
        if (e instanceof VillageDefender d) return d.rank().name().toLowerCase(Locale.ROOT);
        return e.getType().toShortString();
    }

    // ------------------------------------------------------------------ cover
    public static boolean solid(ServerLevel l, BlockPos b) { return !l.getBlockState(b).getCollisionShape(l, b).isEmpty(); }

    /** A standable block near s (y within 2 of y0): two free blocks over a solid one, no water. */
    public static BlockPos stand(ServerLevel l, double x, double z, int y0) {
        for (int dy : new int[]{0, 1, -1, 2, -2}) {
            BlockPos b = BlockPos.containing(x, y0 + dy, z);
            if (!l.hasChunkAt(b)) return null;
            if (!solid(l, b) && !solid(l, b.above()) && solid(l, b.below()) && l.getFluidState(b).isEmpty()) return b;
        }
        return null;
    }

    public static Vec3 turn(Vec3 v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new Vec3(v.x * c - v.z * s, 0, v.x * s + v.z * c);
    }

    /** Self-test: cover searches made and rays they cast. */
    public static int searches, rays;

    /**
     * A covered spot for e from the threat (an eye position): the lee of one of the given friendly machines, else a
     * standable spot 1.5..rMax blocks off (at least awayMin from the threat) with something solid between it and the
     * threat: a block next to it on the threat's side, then one ray from the threat to the body (at most 4 rays).
     * Null if none.
     */
    public static Vec3 coverSpot(ServerLevel l, Mob e, Vec3 threat, double rMax, double awayMin, List<? extends Entity> machines) {
        searches++;
        Vec3 p = e.position();
        Vec3 away = new Vec3(p.x - threat.x, 0, p.z - threat.z);
        away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
        if (machines != null) for (Entity v : machines) {
            Vec3 d = new Vec3(v.getX() - threat.x, 0, v.getZ() - threat.z);
            if (d.lengthSqr() < 1e-4) continue;
            Vec3 s = v.position().add(d.normalize().scale(v.getBbWidth() / 2 + 1.3));
            if (s.distanceTo(p) > rMax + 4 || hd(s, threat) < awayMin) continue;
            BlockPos sp = stand(l, s.x, s.z, Mth.floor(v.getY()));
            if (sp != null) return Vec3.atBottomCenterOf(sp);
        }
        int cast = 0;
        double[] radii = {1.5, 3, 4.5, 6, 7.5};
        int[] angs = {0, 45, -45, 90, -90, 135, -135, 180};
        for (double r : radii) {
            if (r > rMax) break;
            for (int a : angs) {
                Vec3 s = p.add(turn(away, a).scale(r));
                if (hd(s, threat) < awayMin) continue;
                BlockPos sp = stand(l, s.x, s.z, Mth.floor(p.y));
                if (sp == null) continue;
                double cx = sp.getX() + 0.5, cz = sp.getZ() + 0.5;
                Vec3 tw = new Vec3(threat.x - cx, 0, threat.z - cz);
                if (tw.lengthSqr() < 1e-4) continue;
                tw = tw.normalize();
                BlockPos f = BlockPos.containing(cx + tw.x, sp.getY(), cz + tw.z);
                if (!solid(l, f) && !solid(l, f.above())) continue;   // nothing at all on the threat's side: not cover
                if (cast++ >= 4) return null;
                rays++;
                Vec3 body = new Vec3(cx, sp.getY() + 0.9, cz);
                var hit = l.clip(new ClipContext(threat, body, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
                if (hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceToSqr(body) > 0.09) return Vec3.atBottomCenterOf(sp);
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ paths (every tactic move goes through here)
    /** At most this many tactic paths a tick, server-wide; each one a leg of at most LEG blocks with a small search. */
    public static final int PATHS_PER_TICK = 3;
    public static final double LEG = 16;
    private static long budgetTick = Long.MIN_VALUE;
    private static int budget;
    /** Self-test: tactic paths made, and asked for over the tick's budget (they wait a tick or more). */
    public static int paths, pathsDeferred;
    /** Self-test: the slowest tactic path search (ms); the last one's time and when it ended (the slow-call lines). */
    public static double pathWorstMs, lastPathMs;
    static long lastPathAt;

    /**
     * Sends m toward (x, y, z): a path to it, or for a far place to a standable spot LEG blocks on toward it (the next leg
     * comes with the next call), with the path search cut to about a third (a failed search of a full 64-block range cost
     * up to 11 ms). No path: straight at it. False when the tick's budget is used up (the caller tries again later).
     */
    public static boolean path(Mob m, double x, double y, double z, double speed, long now) {
        if (now != budgetTick) { budgetTick = now; budget = 0; pathNsTick = 0; }
        if (budget >= PATHS_PER_TICK || pathNsTick >= PATH_NS_PER_TICK) { pathsDeferred++; return false; }
        budget++;
        paths++;
        long f0 = System.nanoTime();
        try { return path0(m, x, y, z, speed); } finally { pathNsTick += System.nanoTime() - f0; }
    }

    /** Phase 11F: once the tick's tactic paths took this long, the next one waits a tick (T-S5: three slow path searches in one tick made the 4.6-5.6 ms worst ticks of 15 Oct). */
    static final long PATH_NS_PER_TICK = 1_200_000;
    private static long pathNsTick;

    private static boolean path0(Mob m, double x, double y, double z, double speed) {
        Vec3 p = m.position();
        double dx = x - p.x, dz = z - p.z, dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > LEG && m.level() instanceof ServerLevel l) {
            double f = LEG / dist, gx = p.x + dx * f, gz = p.z + dz * f;
            BlockPos b = stand(l, gx, gz, Mth.floor(p.y + (y - p.y) * f));
            x = b != null ? b.getX() + 0.5 : gx; y = b != null ? b.getY() : p.y; z = b != null ? b.getZ() + 0.5 : gz;
        }
        var nav = m.getNavigation();
        nav.setMaxVisitedNodesMultiplier(0.35f);
        boolean ok;
        long p0 = System.nanoTime();
        try { ok = nav.moveTo(x, y, z, speed); } finally { nav.resetMaxVisitedNodesMultiplier(); }
        lastPathAt = System.nanoTime();
        lastPathMs = (lastPathAt - p0) / 1e6;
        pathWorstMs = Math.max(pathWorstMs, lastPathMs);
        if (!ok) m.getMoveControl().setWantedPosition(x, y, z, speed);
        return true;
    }

    /** One ray: is a block between the threat and e's body? */
    public static boolean covered(ServerLevel l, Entity e, Vec3 threat) {
        rays++;
        Vec3 body = new Vec3(e.getX(), e.getY() + 0.9, e.getZ());
        var hit = l.clip(new ClipContext(threat, body, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceToSqr(body) > 0.09;
    }

    static double hd(Vec3 a, Vec3 b) { double dx = a.x - b.x, dz = a.z - b.z; return Math.sqrt(dx * dx + dz * dz); }

    /** Our ground machines within r of e (the army's moving cover). */
    public static List<Machine> friendlyMachines(ServerLevel l, Entity e, double r) {
        return l.getEntitiesOfClass(Machine.class, e.getBoundingBox().inflate(r, 4, r), m -> m.isAlive()
                && (m instanceof Tank || m instanceof Humvee || m instanceof TroopTruck) && !(m instanceof BigTank) && Side.of(m) == Side.Team.MILITARY);
    }

    // ------------------------------------------------------------------ shells and bombs (Projectiles calls this)
    /** A shell, boulder or bomb will land at `at` in about 2 s: everyone of the other side near it runs for cover. */
    public static void incoming(ServerLevel l, Vec3 at, double radius, Side.Team from, String what) {
        if (!War.active()) return;
        long now = l.getGameTime(), t0 = System.nanoTime();
        ctx = "shell warning";
        AABB box = new AABB(at, at).inflate(radius + 4, 10, radius + 4);
        int n = 0;
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, box, x -> x.isAlive() && x.getVehicle() == null
                && (x instanceof Soldier || x instanceof VillageDefender) && Side.of(x) != from)) {
            if (hd(e.position(), at) > radius + 4) continue;
            if (e instanceof Soldier s) { s.incoming(at, radius, now); n++; }
            else if (e instanceof VillageDefender d) { d.incoming(at, radius, now); n++; }
        }
        if (n > 0) log(SHELL, n + (from == Side.Team.MILITARY ? " city fighters" : " soldiers"), "run for cover: a " + what + " lands " + at(at) + " in 2 s", at, now);
        cost(C_COVER, t0, now);
    }

    // ------------------------------------------------------------------ suppression (the gunners call this)
    /** Machine-gun rounds land round `at`: the city's units within 4 duck for 2 s. Returns how many. */
    public static int suppress(ServerLevel l, Entity gunner, Vec3 at, boolean blind, long now) {
        if (!War.active()) return 0;
        long t0 = System.nanoTime();
        ctx = "suppressing fire";
        int n = 0;
        for (VillageDefender d : l.getEntitiesOfClass(VillageDefender.class, new AABB(at, at).inflate(4, 3, 4), x -> x.isAlive() && !x.keepGuard() && !x.king())) {
            if (d.suppressedUntil < now) n++;
            d.suppress(gunner, now);
        }
        if (n > 0 || blind) log(SUPPRESS, "a " + (gunner.getVehicle() instanceof Helicopter ? "door gunner" : gunner.getVehicle() != null ? "roof gunner" : "machine gunner") + " " + at(gunner),
                (blind ? "fires at where the enemy was last seen " : "fires on ") + at(at) + ": " + n + " city fighters duck", at, now);
        cost(C_SUPPRESS, t0, now);
        return n;
    }

    // ------------------------------------------------------------------ the medic, the cleric, the officer
    public static Soldier medicFor(ServerLevel l, Soldier s, double r) {
        Soldier best = null;
        double bd = r * r;
        for (Soldier m : l.getEntitiesOfClass(Soldier.class, s.getBoundingBox().inflate(r, 20, r), x -> x != s && x.isAlive() && x.kind() == Soldier.Kind.MEDIC && x.getVehicle() == null)) {
            double d = m.distanceToSqr(s);
            if (d < bd) { bd = d; best = m; }
        }
        return best;
    }

    public static VillageCleric clericFor(ServerLevel l, VillageDefender d, double r) {
        VillageCleric best = null;
        double bd = r * r;
        for (VillageCleric c : l.getEntitiesOfClass(VillageCleric.class, d.getBoundingBox().inflate(r, 20, r), LivingEntity::isAlive)) {
            double x = c.distanceToSqr(d);
            if (x < bd) { bd = x; best = c; }
        }
        return best;
    }

    /** An officer (pistoleer) or the Captain's helicopter within 12. */
    public static boolean officerNear(ServerLevel l, Soldier s) {
        AABB b = s.getBoundingBox().inflate(12, 6, 12);
        if (!l.getEntitiesOfClass(Soldier.class, b, x -> x != s && x.isAlive() && x.kind() == Soldier.Kind.PISTOLEER && x.distanceToSqr(s) < 144).isEmpty()) return true;
        return !l.getEntitiesOfClass(Helicopter.class, s.getBoundingBox().inflate(12, 12, 12), h -> h.isAlive() && h.isCaptain()).isEmpty();
    }

    public static boolean knightNear(ServerLevel l, VillageDefender d) {
        return !l.getEntitiesOfClass(VillageDefender.class, d.getBoundingBox().inflate(12, 6, 12), x -> x != d && x.isAlive() && x.knight() && x.distanceToSqr(d) < 144).isEmpty();
    }

    /** True if this soldier's squad is down to under 40% (worked out by the group tick every 40 ticks). */
    public static boolean squadBroken(Soldier s) { return BROKEN.contains(s.getUUID()); }

    // ------------------------------------------------------------------ scouting
    public static boolean revealed(Entity e, long now) {
        Long u = REVEALED.get(e.getId());
        return u != null && u > now;
    }
    public static int revealedNow(long now) {
        int n = 0;
        for (long u : REVEALED.values()) if (u > now) n++;
        return n;
    }

    /** Marks the city's units within r of p for 30 s; returns how many were new. */
    static int reveal(List<LivingEntity> city, Vec3 p, double r, long now) {
        int fresh = 0;
        for (LivingEntity e : city) {
            if (!e.isAlive() || hd(e.position(), p) > r) continue;
            Long old = REVEALED.put(e.getId(), now + 600);
            if (old == null || old < now) fresh++;
        }
        return fresh;
    }

    // ------------------------------------------------------------------ golems' orders (sortie, plug)
    /** Golems.tick asks: a golem with an order goes for the army near its spot, else walks to the spot. True if it has one. */
    public static boolean hasGolemOrder(IronGolem g) { return GOLEM.containsKey(g); }

    public static boolean golemOrder(ServerLevel l, IronGolem g, long now) {
        Object[] o = GOLEM.get(g);
        if (o == null) return false;
        long t0 = System.nanoTime();
        ctx = "a golem's order";
        try {
            Vec3 spot = (Vec3) o[0];
            long until = (Long) o[1];
            if (now > until) {
                GOLEM.remove(g);
                if (g.getTarget() != null && hd(g.getTarget().position(), spot) > 20) g.setTarget(null);
                BlockPos gate = War.cityGate();
                if (gate != null) path(g, gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5, 1.0, now);
                return false;
            }
            int kind = (Integer) o[2];
            double reach = kind == PLUG ? 8 : 40;
            LivingEntity m = Golems.nearestMilitary(l, g, reach);
            if (m != null && (kind != PLUG || hd(m.position(), spot) < 10)) { if (g.getTarget() != m) g.setTarget(m); }
            else {
                if (g.getTarget() != null) g.setTarget(null);
                if (hd(g.position(), spot) > 1.5 && (g.getNavigation().isDone() || (now / 10 + g.getId()) % 4 == 0)) path(g, spot.x, spot.y, spot.z, 1.1, now);   // a new path every 40 ticks at most
            }
            return true;
        } finally { cost(C_DEFEND, t0, now); }
    }

    // ------------------------------------------------------------------ sortie and plug (also called by the self-test)
    /** The swordsmen and golems nearest `from`: up to n swordsmen (no knights, archers or keep guards) and g golems. */
    static List<VillageDefender> swordsmen(ServerLevel l, Vec3 from, double r, int n, boolean knights) {
        List<VillageDefender> out = l.getEntitiesOfClass(VillageDefender.class, new AABB(from, from).inflate(r, 20, r), d -> d.isAlive() && !d.archer() && !d.king() && (knights || !d.knight())
                && !d.keepGuard() && d.sortieUntil < 0 && d.plugUntil < 0);
        out.sort(Comparator.comparingDouble(d -> d.distanceToSqr(from)));
        return out.size() > n ? new ArrayList<>(out.subList(0, n)) : out;
    }
    static List<IronGolem> golems(ServerLevel l, Vec3 from, double r, int n) {
        List<IronGolem> out = l.getEntitiesOfClass(IronGolem.class, new AABB(from, from).inflate(r, 20, r), g -> g.isAlive() && !GOLEM.containsKey(g));
        out.sort(Comparator.comparingDouble(g -> g.distanceToSqr(from)));
        return out.size() > n ? new ArrayList<>(out.subList(0, n)) : out;
    }

    /** A sortie: up to 12 swordsmen and 2 golems near `gate` rush at `enemy` for 20 s. Returns the swordsmen sent. */
    public static int sortie(ServerLevel l, Vec3 gate, Vec3 enemy, String why, long now) {
        ctx = "a sortie";
        List<VillageDefender> men = swordsmen(l, gate, 90, 12, true);   // swordsmen and knights (not the keep's guards)
        if (men.size() < 4) { out("[war] sortie: only " + men.size() + " swordsmen and knights free within 90 of the gate (4 needed): none goes out"); return 0; }
        List<IronGolem> gs = golems(l, gate, 90, 2);
        // each man has 30 s to get out of the gate; his 20 s out there start when he is past it (VillageDefender)
        for (VillageDefender d : men) d.sortie(enemy, now + SORTIE_OUT_TICKS);
        for (IronGolem g : gs) GOLEM.put(g, new Object[]{enemy, now + SORTIE_OUT_TICKS + SORTIE_TICKS, SORTIE});
        SORTIE_MEN.clear(); SORTIE_MEN.addAll(men); sortieAt = now;
        lastSortie = now;
        sortieUntil = now + SORTIE_OUT_TICKS + SORTIE_TICKS;
        log(SORTIE, men.size() + " swordsmen and knights and " + gs.size() + " golems out of the gate", "at the army " + at(enemy) + ": " + why, enemy, now);
        return men.size();
    }
    public static final int SORTIE_TICKS = 400, SORTIE_OUT_TICKS = 600;
    /** The plug ends now (the self-test's staged breach, before its staged sortie). */
    public static void endPlug(long now) {
        for (VillageDefender d : PLUG_MEN) if (d.plugUntil > now) d.plugUntil = now;
        GOLEM.values().removeIf(o -> (Integer) o[2] == PLUG);
    }

    /** A breach at `hole` (across = the wall's direction): 4 swordsmen and a golem stand in the gap for 60 s. */
    public static int plug(ServerLevel l, Vec3 hole, Vec3 across, String what, long now) {
        ctx = "the plug";
        List<VillageDefender> men = swordsmen(l, hole, 70, 4, false);
        // fewer than 4 swordsmen within 70 (quick war run 9: the gate fell at 1:35, 1 swordsman near it): knights too, from 130
        if (men.size() < 4) men = swordsmen(l, hole, 130, 4, true);
        List<IronGolem> gs = golems(l, hole, 70, 1);
        Vec3 a = across.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : across.normalize();
        int k = 0;
        for (VillageDefender d : men) { d.plug(hole.add(a.scale((k - 1.5) * 1.6)), now + 1200); k++; }
        for (IronGolem g : gs) GOLEM.put(g, new Object[]{hole, now + 1200, PLUG});
        PLUG_MEN.clear(); PLUG_MEN.addAll(men); plugAt = now;
        if (men.size() + gs.size() > 0) log(PLUG, men.size() + " swordsmen and " + gs.size() + " golem" + (gs.size() == 1 ? "" : "s"), "stand in the " + what + " " + at(hole), hole, now);
        return men.size() + gs.size();
    }

    // ------------------------------------------------------------------ the army's group tactics (the war manager calls this every tick)
    /** Bounding: does group g (0 or 1) move now? A 200-tick cycle: each group moves 130 ticks of it, so one always covers. */
    public static boolean boundMoves(int g, long now, long t0) { return Math.floorMod(now - t0 + g * 100, 200) < 130; }

    /** The nearest high ground to a man, null if there is none. */
    public static Vec3 highSpot(ServerLevel l, Vec3 near) {
        if (!highDone) { findHigh(l); if (!highDone) return null; }
        Vec3 best = null;
        double bd = 1e18;
        for (Vec3 h : HIGH_SPOTS) { double d = h.distanceToSqr(near); if (d < bd) { bd = d; best = h; } }
        return best;
    }

    /** Phase 14: a spot a man could not reach in 60 s is dropped (no path up from where the men are), so the next man tries
     *  another; the last one is kept. */
    public static void dropHigh(Vec3 spot) { if (spot != null && HIGH_SPOTS.size() > 1) HIGH_SPOTS.remove(spot); }

    /** Self-test: the high ground found this war. */
    public static List<Vec3> highSpots() { return HIGH_SPOTS; }

    /** Self-test: what the high-ground scan found. */
    public static String highWhat = "";

    // the scan's state: it runs a little each tick (at most FH_BUDGET of work a tick) until done (quick war run 5: in one go it
    // took 5.7 ms)
    private static boolean inGroup;
    private static int groupSlow;
    private static int[] fhH, fhGc, fhQ;
    private static boolean[] fhSeen;
    private static int fhQh, fhQt, fhReached, fhCx, fhCz, fhTicks;
    private static double fhG0;
    private static long fhTick = -1, fhNs;
    private static List<Vec3> fhCands;
    private static final int FH_R = 44, FH_N = 2 * FH_R + 1;
    private static final long FH_BUDGET = 700_000;   // ns a tick


    /**
     * Once a war: columns within 40 of the line's centre, 4..20 above it, in sight of the gate, outside the ditch; 6 at most,
     * 5 apart. Only ground a man can walk up to from the line counts: a flood fill over the columns from the line's centre,
     * one block up or three down between neighbours, no water (quick war run 4: 6 spots found on hilltops nobody could
     * climb to, the men walked at them for 60 s and gave up).
     */
    static void findHigh(ServerLevel l) {
        long now = l.getGameTime();
        if (now == fhTick) return;   // one slice a tick
        fhTick = now;
        long t0 = System.nanoTime();
        ctx = "the high-ground scan";
        final int R = FH_R, N = FH_N;
        if (fhQ == null) {
            Vec3 c = WarManager.city(0, 1, 150);
            double g0 = WarManager.ground(l, c.x, c.z);
            if (Double.isNaN(g0)) return;
            fhG0 = g0; fhCx = Mth.floor(c.x); fhCz = Mth.floor(c.z);
            fhH = new int[N * N]; fhGc = new int[N * N]; fhQ = new int[N * N]; fhSeen = new boolean[N * N];
            Arrays.fill(fhH, Integer.MIN_VALUE); Arrays.fill(fhGc, Integer.MIN_VALUE);   // each column's ground, looked up once
            fhQh = 0; fhQt = 0; fhReached = 0; fhTicks = 0; fhNs = 0;
            fhQ[fhQt++] = R * N + R; fhSeen[R * N + R] = true; fhH[R * N + R] = (int) g0;
            fhCands = new ArrayList<>();
        }
        fhTicks++;
        double g0 = fhG0;
        int[] h = fhH, gc = fhGc, queue = fhQ;
        boolean[] seen = fhSeen;
        int cx = fhCx, cz = fhCz, n = 0;
        while (fhQh < fhQt) {
            if ((++n & 63) == 0 && System.nanoTime() - t0 > FH_BUDGET) { fhNs += System.nanoTime() - t0; if (!inGroup) cost(C_GROUP, t0, now); return; }
            int i = queue[fhQh++], ix = i / N, iz = i % N;
            fhReached++;
            int x = cx - R + ix, z = cz - R + iz, g = h[i];
            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int jx = ix + o[0], jz = iz + o[1];
                if (jx < 0 || jz < 0 || jx >= N || jz >= N) continue;
                int j = jx * N + jz;
                if (seen[j] || (jx - R) * (jx - R) + (jz - R) * (jz - R) > R * R) continue;
                if (gc[j] == Integer.MIN_VALUE) { double gn = WarManager.ground(l, x + o[0] + 0.5, z + o[1] + 0.5); gc[j] = Double.isNaN(gn) ? Integer.MAX_VALUE : (int) gn; }
                int gi = gc[j];
                if (gi == Integer.MAX_VALUE || gi > g + 1 || gi < g - 3) continue;
                BlockPos b = new BlockPos(x + o[0], gi, z + o[1]);
                if (!l.getFluidState(b.below()).isEmpty() || !l.getFluidState(b).isEmpty()) continue;
                if (!l.getBlockState(b.above()).getCollisionShape(l, b.above()).isEmpty()) continue;   // no head room
                seen[j] = true; h[j] = gi; queue[fhQt++] = j;
            }
            // a hilltop a man can walk onto: 4..20 above the line, outside the ditch, ground (not a tree trunk), a plateau
            // (at least 3 of the 4 columns 2 away within 2 of it), within 40 of the line's centre
            if (g < g0 + 4 || g > g0 + 20 || (ix - R) * (ix - R) + (iz - R) * (iz - R) > 1600) continue;
            Vec3 p = new Vec3(x + 0.5, g, z + 0.5);
            if (WarManager.local(false, p)[1] < 124) continue;
            BlockPos b = new BlockPos(x, g, z);
            var under = l.getBlockState(b.below());
            if (under.is(net.minecraft.tags.BlockTags.LOGS) || under.is(net.minecraft.tags.BlockTags.LEAVES) || stand(l, x + 0.5, z + 0.5, g) == null) continue;
            int flat = 0;
            for (int[] o : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
                double gn = WarManager.ground(l, x + o[0] + 0.5, z + o[1] + 0.5);
                if (!Double.isNaN(gn) && Math.abs(gn - g) <= 2) flat++;
            }
            if (flat >= 3) fhCands.add(p);
        }
        if (System.nanoTime() - t0 > FH_BUDGET / 2) { fhNs += System.nanoTime() - t0; if (!inGroup) cost(C_GROUP, t0, now); return; }   // the rays next tick
        List<Vec3> cands = fhCands;
        cands.sort(Comparator.comparingDouble((Vec3 v) -> -v.y));
        Vec3 gate = WarManager.portcullis().add(0, 1.5, 0);
        int cast = 0;
        for (Vec3 v : cands) {
            if (HIGH_SPOTS.size() >= 6 || cast >= 24) break;
            boolean apart = true;
            for (Vec3 hs : HIGH_SPOTS) if (hd(hs, v) < 5) { apart = false; break; }
            if (!apart) continue;
            cast++;
            Vec3 eye = v.add(0, 1.6, 0);
            var hit = l.clip(new ClipContext(eye, gate, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(gate) < 4) HIGH_SPOTS.add(v);
        }
        fhNs += System.nanoTime() - t0;
        highDone = true;
        highWhat = fhReached + " columns walkable from the line, " + cands.size() + " of them 4+ up, " + cast + " rays, " + HIGH_SPOTS.size() + " spots in sight of the gate (the line's ground y " + (int) g0
                + String.format(Locale.ROOT, ", %.1f ms over %d ticks)", fhNs / 1e6, fhTicks);
        fhQ = null; fhH = null; fhGc = null; fhSeen = null; fhCands = null;
        out("[war] high ground in front of the city: " + highWhat);
        if (!inGroup) cost(C_GROUP, t0, now);   // (inside the group tick it is counted there, once)
    }

    /** The war manager's tick (only while the war runs). */
    static void groupTick(ServerLevel l, long now, long t0, List<WarManager.Unit> units) {
        long c0 = System.nanoTime();
        ctx = "the group tick";
        inGroup = true;
        String part = "";
        try {
            if ((now - t0) % 40 == 17) { squads(units); part = "squads"; }
            if ((now - t0) % 40 == 27) { flank(l, now, t0, units); part = "flank"; }
            if ((now - t0) % 40 == 7) { highSend(l, now, units); part = "high-ground send"; }
            if ((now - t0) % 40 == 37) { sortieCheck(l, now, t0, units); part = "sortie check"; }
            if (!plugDone && WarManager.breached) {
                plugDone = true;
                Vec3 a = WarManager.city(-4, 1, 97), b = WarManager.city(4, 1, 97);
                plug(l, WarManager.city(0, 1, 97), b.subtract(a), "breached gate", now);
                part += " + gate plug";
            }
            // bounding: one line at each swap when both groups have men on a long walk
            if (Math.floorMod(now - t0, 100) == 50) {   // mid-leg: one group moves, the other stands (at 0 and 100 both overlap)
                int movers = 0, holders = 0;
                for (WarManager.Unit u : units) if (u.bounding && u.alive()) { if (boundMoves(u.line & 1, now, t0)) movers++; else holders++; }
                for (WarManager.Unit u : units) u.bounding = false;
                if (movers >= 2 && holders >= 2) {
                    String g = boundMoves(0, now, t0) && !boundMoves(1, now, t0) ? "A" : boundMoves(1, now, t0) && !boundMoves(0, now, t0) ? "B" : "A and B";
                    Vec3 where = null;
                    for (WarManager.Unit u : units) if (u.alive() && u.role == WarManager.Role.TROOP && u.e.getVehicle() == null) { where = u.e.position(); break; }
                    log(BOUND, "group " + g + " (" + movers + " men) moves about 18 blocks", "while the other " + holders + " stand and fire", where, now);
                }
            }
        } finally {
            inGroup = false;
            // phase 14 (war run 10: the group's worst tick 4.80 ms, no single call over 2.5): which part it was
            long d = System.nanoTime() - c0;
            if (d > 2_000_000 && groupSlow++ < 12) out(String.format(Locale.ROOT, "[war] tactic cost: the group tick %.2f ms (%s)", d / 1e6, part.isEmpty() ? "bounding" : part));
            cost(C_GROUP, c0, now);
        }
        if ((now - t0) % 20 == 9) scout(l, now, units);
        if ((now - t0) % 40 == 31) stuckCheck(l, now, units);
    }

    /** Squads (8 of the line in turn): one down to under 40% of its men falls back to regroup at the medic. */
    private static void squads(List<WarManager.Unit> units) {
        Map<Integer, int[]> n = new HashMap<>();
        for (WarManager.Unit u : units) {
            if (u.role != WarManager.Role.TROOP || u.line < 0 || !(u.e instanceof Soldier s) || s.kind() == Soldier.Kind.PARATROOPER) continue;
            int[] c = n.computeIfAbsent(u.line / 8, k -> new int[2]);
            c[0]++;
            if (u.alive()) c[1]++;
        }
        BROKEN.clear();
        for (WarManager.Unit u : units) {
            if (u.role != WarManager.Role.TROOP || !u.alive() || u.line < 0) continue;
            int[] c = n.get(u.line / 8);
            if (c != null && c[0] >= 5 && c[1] * 10 < c[0] * 4) BROKEN.add(u.id);
        }
    }

    /** Flank: the front stuck 60 s (troops at the line with the gate standing; or, after the breach, nobody nearer the flag
     *  than 60 for a minute): 8 riflemen and gunners go round. */
    private static void flank(ServerLevel l, long now, long t0, List<WarManager.Unit> units) {
        boolean pre = !WarManager.breached;
        if (pre ? flankAt >= 0 : flank2At >= 0) return;
        ctx = "the flank check";
        long atLine = Long.MAX_VALUE;
        int lineMen = 0;
        for (WarManager.Unit u : units)
            if (u.alive() && u.role == WarManager.Role.TROOP && u.stageAt > 0 && u.e.getVehicle() == null && ("line".equals(u.why) || "high".equals(u.why))) { lineMen++; atLine = Math.min(atLine, u.stageAt); }
        if (pre && (lineMen < 8 || now - atLine < 1200)) return;
        if (!pre) {
            // phase 14 (war run 5: the army reached the flag inside a minute of the breach, so "nobody nearer than 60 for a
            // minute" never came and the war had no flank at all, T-S1): 30 s after the breach a squad goes round anyway,
            // through the gate and along the wall, while the rest go straight in
            if (now - WarManager.breachAt < 600) return;
            if (War.flag() == null) return;
        }
        // the weak side: the stretch of the front wall with fewer of the city's fighters near it
        int left = 0, right = 0;
        for (LivingEntity e : WarManager.cityList()) {
            if (!e.isAlive()) continue;
            double[] lc = WarManager.local(false, e.position());
            if (lc[1] < 70 || lc[1] > 125) continue;
            if (lc[0] < -10) left++; else if (lc[0] > 10) right++;
        }
        int side = left <= right ? -1 : 1;
        List<WarManager.Unit> pick = new ArrayList<>();
        for (WarManager.Unit u : units)
            if (u.alive() && u.role == WarManager.Role.TROOP && u.flank == null && u.highForce == null && u.e.getVehicle() == null && u.e instanceof Soldier s
                    && (s.kind() == Soldier.Kind.RIFLEMAN || s.kind() == Soldier.Kind.GUNNER) && !s.retreating()) pick.add(u);
        if (pick.size() < 4) return;
        pick.sort(Comparator.comparingDouble(u -> -side * WarManager.local(false, u.e.position())[0]));
        int n = Math.min(8, pick.size());
        List<Vec3> route = pre ? List.of(WarManager.city(side * 78, 1, 152), WarManager.city(side * 62, 1, 124))
                : List.of(WarManager.gateOut(), WarManager.gateIn(), WarManager.city(side * 24, 1, 78), WarManager.city(side * 12, 1, 40));
        for (int i = 0; i < n; i++) { WarManager.Unit u = pick.get(i); u.flank = route; u.flankWp = 0; u.flankPre = pre; }
        if (pre) flankAt = now; else flank2At = now;
        log(FLANK, n + " riflemen and gunners go round the " + (side < 0 ? "left" : "right"),
                pre ? "to the weak wall (" + Math.min(left, right) + " city fighters there, " + Math.max(left, right) + " on the other side): the front has been stuck " + (now - atLine) / 20 + " s"
                        : "through the gate and along the wall to hit the defenders from the side, while the rest go straight in", route.get(route.size() - 1), now);
    }

    /**
     * Phase 14 (war run 5: the gate fell 3 s after the line formed, the man walking up to the high ground was sent through
     * the gate instead, and the war had no high ground at all, T-S1): with nobody on the high ground yet, 15 s after the
     * breach (or 2 minutes into a war whose gate still stands) the two riflemen or gunners nearest a high spot climb it
     * and give covering fire for 45 s; one not up in 75 s gives the spot up and the next two try another (4 tries a war).
     */
    private static void highSend(ServerLevel l, long now, List<WarManager.Unit> units) {
        if (COUNT[HIGH] > 0 || highTries >= 4 || now - highTryAt < 1500) return;
        if (WarManager.breached ? now - WarManager.breachAt < 300 : now - WarManager.t0() < 2400) return;
        for (WarManager.Unit u : units) if (u.alive() && u.highForce != null) return;
        ctx = "the high-ground send";
        if (!highDone) { findHigh(l); if (!highDone) return; }
        if (HIGH_SPOTS.isEmpty()) return;
        Vec3 best = null;
        double bd = 1e18;
        for (Vec3 h : HIGH_SPOTS)
            for (WarManager.Unit u : units)
                if (sendable(u)) { double d = hd(u.e.position(), h); if (d < 90 && d < bd) { bd = d; best = h; } }
        if (best == null) return;
        final Vec3 spot = best;
        List<WarManager.Unit> pick = new ArrayList<>();
        for (WarManager.Unit u : units) if (sendable(u) && hd(u.e.position(), spot) < 90) pick.add(u);
        pick.sort(Comparator.comparingDouble(u -> hd(u.e.position(), spot)));
        for (int i = 0; i < Math.min(2, pick.size()); i++) { pick.get(i).highForce = spot; pick.get(i).highForceAt = now; }
        highTries++;
        highTryAt = now;
        out("[war] " + Math.min(2, pick.size()) + " men are sent up to the high ground at " + BlockPos.containing(spot).toShortString()
                + String.format(Locale.ROOT, " (nearest %.0f away, try %d)", bd, highTries));
    }

    private static boolean sendable(WarManager.Unit u) {
        return u.alive() && u.role == WarManager.Role.TROOP && u.flank == null && u.highForce == null && u.e.getVehicle() == null
                && u.e instanceof Soldier s && (s.kind() == Soldier.Kind.RIFLEMAN || s.kind() == Soldier.Kind.GUNNER) && !s.retreating()
                && WarManager.local(false, u.e.position())[1] > 99;   // still outside the walls
    }

    /** Sortie: after the breach, the army has fewer than 40% of its start near the gate (and some there): the city rushes out. */
    private static void sortieCheck(ServerLevel l, long now, long t0, List<WarManager.Unit> units) {
        if (!WarManager.breached || now - t0 < 3000 || now - lastSortie < 1800 || WarManager.attStart <= 0) return;
        Vec3 go = WarManager.gateOut();
        int near = 0;
        Entity closest = null;
        double cd = 1e18;
        for (WarManager.Unit u : units) {
            if (!u.alive() || u.e.getVehicle() != null || u.role == WarManager.Role.JET || u.role == WarManager.Role.HELI || u.role == WarManager.Role.PILOT || u.role == WarManager.Role.POST || u.role == WarManager.Role.HOWITZER) continue;
            double d = hd(u.e.position(), go);
            double[] lc = WarManager.local(false, u.e.position());
            if (d > 50 || lc[1] < 108) continue;
            near++;
            if (d < cd) { cd = d; closest = u.e; }
        }
        if (closest == null || near * 10 >= WarManager.attStart * 4) return;
        // the way out must be open: not while the army is inside the walls (quick war runs 6 and 7: the sorties met the army in
        // the gate street and fought there, 2 of 48 men got out; run 9: with the street clear, 5 men met the army elsewhere in
        // the city on their way to the gate and fell there); asked again in 2 s
        int inGate = 0;
        for (WarManager.Unit u : units) {
            if (!u.alive() || u.e.getVehicle() != null || u.role == WarManager.Role.JET || u.role == WarManager.Role.HELI) continue;
            double[] lc = WarManager.local(false, u.e.position());
            if (Math.abs(lc[0]) < 110 && lc[1] > -110 && lc[1] < 110 && Math.abs(u.e.getY() - WarBuild.cityCentre.getY()) < 12) inGate++;
        }
        gateBusy = inGate > 2;
        if (gateBusy) { sortieBlocked++; return; }
        sortie(l, WarManager.gateIn(), closest.position(), "only " + near + " of the army's " + WarManager.attStart + " are near the gate (under 40%)", now);
        lastSortie = now;   // tried (sent or not): again in 90 s at the soonest
    }

    /** Scouting: jets over the city, snipers with a target, burning flares mark the city's units for 30 s. */
    private static void scout(ServerLevel l, long now, List<WarManager.Unit> units) {
        long t0 = System.nanoTime();
        ctx = "scouting";
        List<LivingEntity> city = WarManager.cityList();
        BlockPos cc = WarBuild.cityCentre;
        if (city.isEmpty() || cc == null) return;
        Vec3 c = Vec3.atCenterOf(cc);
        for (WarManager.Unit u : units) {
            if (!u.alive()) continue;
            if (u.role == WarManager.Role.JET && u.e instanceof FighterJet j && j.getVehicle() == null) {
                if (hd(j.position(), c) > 170 || j.getY() - cc.getY() > 120 || j.getY() - cc.getY() < 8) continue;
                int fresh = reveal(city, j.position(), 60, now);
                if (fresh >= 3 && now - u.scoutAt > 400) { u.scoutAt = now; log(SCOUT, "a jet " + at(j), "flies over and marks " + fresh + " city units on the radar and the map wall for 30 s", j.position(), now); }
            } else if (u.e instanceof Soldier s && s.kind() == Soldier.Kind.SNIPER && s.getVehicle() == null && s.target() != null && s.target().isAlive()) {
                int fresh = reveal(city, s.target().position(), 8, now);
                if (fresh >= 1 && now - u.scoutAt > 400) { u.scoutAt = now; log(SCOUT, "a sniper " + at(s), "spots " + fresh + " city units " + at(s.target()) + " for the radar and the map wall", s.target().position(), now); }
            }
        }
        for (Flares.Flare f : Flares.FLARES) {
            if (f.level != l || !f.hanging()) continue;
            int fresh = reveal(city, f.pos, 40, now);
            if (fresh >= 1) log(SCOUT, "a flare " + at(f.pos), "lights up " + fresh + " city units for the radar and the map wall", f.pos, now);
        }
        if (REVEALED.size() > 400) REVEALED.values().removeIf(v -> v < now);
        cost(C_SCOUT, t0, now);
    }

    /** T-S6: soldiers and defenders inside blocks (the longest run), every 40 ticks. */
    private static void stuckCheck(ServerLevel l, long now, List<WarManager.Unit> units) {
        long t0 = System.nanoTime();
        Set<Integer> seen = new HashSet<>();
        for (WarManager.Unit u : units) {
            if (!u.alive() || !(u.e instanceof Soldier s) || s.getVehicle() != null) continue;
            if (s.isInWall()) {
                int k = STUCK.merge(s.getId(), 40, Integer::sum);
                seen.add(s.getId());
                if (k > stuckMax) { stuckMax = k; stuckWhat = name(s) + " " + at(s) + " (tactic " + (s.tacticKind() < 0 ? "none" : NAMES[s.tacticKind()]) + ")"; }
            }
            if (s.tacticSwaps() > 8) { oscillating++; oscWhat = name(s) + " " + at(s) + " swapped tactics " + s.tacticSwaps() + " times in 30 s"; s.resetSwaps(); }
        }
        STUCK.keySet().retainAll(seen);
        cost(C_GROUP, t0, now);
    }

    /** Pincer: the wave's ground units take turns, left and right of the road's end (two routes at once). */
    static void pincer(WarManager.Unit u, long now) {
        int side = (pincerSide++ & 1) == 0 ? -1 : 1;
        if (!u.route.isEmpty()) u.route.remove(u.route.size() - 1);
        u.route.add(WarManager.city(side * 36, 1, 188));
        u.route.add(WarManager.city(side * 24, 1, 166));
        String what = u.role.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        log(PINCER, "a reinforcement " + what, "takes the " + (side < 0 ? "left" : "right") + " route round the road's end (the wave comes two ways at once)", u.route.get(u.route.size() - 1), now);
    }
}
