package ethan.warmachines;

import ethan.warmachines.entity.BigTank;
import ethan.warmachines.entity.FighterJet;
import ethan.warmachines.entity.Helicopter;
import ethan.warmachines.entity.Howitzer;
import ethan.warmachines.entity.Humvee;
import ethan.warmachines.entity.Machine;
import ethan.warmachines.entity.SiegeEngine;
import ethan.warmachines.entity.Soldier;
import ethan.warmachines.entity.Tank;
import ethan.warmachines.entity.Transport;
import ethan.warmachines.entity.TroopTruck;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * War phase 11 (SPEC-11): the war manager. When the war is launched (the red button, the radio, /war launch: any of
 * them, it watches {@link War#active()}) it takes the army of Fort Iron and sends it at Stonehaven:
 * <ul>
 * <li>the big tank leads with its crew, drives out of its hangar and down the road, stops 60 from the gate and sends its
 *     two small tanks down the ramp; the 4 tanks of the tank yard follow in a column and spread out 22 apart 55 from the
 *     gate, turn their hulls and fire: the city's engines first, then golems, then fighters, then the closed gate until it
 *     is breached, then they drive through it; stuck for 4 s: back up 8 and turn 30 degrees;</li>
 * <li>the soldiers board the troop Humvees and trucks (the gun Humvees get gunners), are carried to 45 from the gate and
 *     form a 30-wide line 32 from the wall; after the breach they press on through the gate, go for any fighter within 40
 *     and otherwise into the keep's hall under the flag (the hall counts as the flag: {@link Flag#HALL}); a fighter they
 *     stand next to for 30 s without killing (up a wall, inside a block) is left to the tanks and jets; snipers take high ground 70 out; medics follow the line; engineers follow the tanks (and blow the gate with a
 *     charge if the tanks have not breached it after 4 minutes, or after 90 s with no tank left); the 12 tower gunners stay at their posts;</li>
 * <li>the 10 jets take off from the runway one every 3 s, climb to 70 above the city and make strafing runs (dive at about
 *     10 degrees from 45 up, 40 rounds at most, pull up at 25 above the ground), a missile at engines and golems;</li>
 * <li>the 10 gunships scramble one a second, fly to 80 from the city and circle points of it (radius 40, 30-45 up) where
 *     the fewest ballistae are; once the gate is breached and 7 minutes have passed, one gunship a minute drops its 2
 *     paratroopers in front of the keep's door (phase 11B; they go in for the hall); below 40% health a gunship goes home, is patched up there and comes back.</li>
 * </ul>
 * The war ends in VICTORY when no city fighter is left within 250 of the centre (or the flag is taken: {@link Flag}),
 * in DEFEAT when every ground unit of the attack is dead and no player is fighting near the city. After the end or a call
 * off, everyone goes home: soldiers walk back to their posts, vehicles drive back to their places, jets line up and land
 * (or circle the base and, after 5 minutes, are written off), gunships fly home and land. Every unit carries the tag
 * {@code war_unit} and its home ({@code warhome:x,y,z,yaw,mode}) so a restart in the middle sends them home too.
 * <p>Never stuck for good: the road from the base gate to the city is cleared once a war (15 wide, 10 high, lamp posts
 * moved out to the edge) so the big tank fits; a ground machine with no progress for 30 s hops to the first free spot
 * ahead ({@code hop}); a soldier with no progress for 45 s steps 4 or 8 blocks on, up to 7 up (out of a crater or a
 * cave); soldiers swim. While the war runs, explosions near the city do not dig below the city's floor minus 5 inside the
 * walls, or more than 4 below the ground as first seen outside them ({@link #keepBelow}).
 * <p>R33: one pass a tick over the units it runs (cheap steering), the thinking staggered over 10 ticks, the city's
 * fighters counted once every 40 ticks into a list everyone picks targets from, chunk tickets (ender pearl, 2 s) where the
 * units are. Cost logged as "warmanager".
 */
public final class WarManager {
    private WarManager() {}

    enum Role { TANK, BAY_TANK, BIG_TANK, TRANSPORT, GUN_HUMVEE, JET, HELI, TROOP, SNIPER, POST, HOWITZER, PILOT }

    static final class Unit {
        final UUID id;
        Entity e;
        final Role role;
        int idx;
        Vec3 home;
        float homeYaw;
        String homeMode = "";
        int stage;
        long stageAt, departAt;
        /** A tank at its place before the breach: its next shell goes at the gate (every other one). */
        boolean gateTurn;
        // keepMoving (Ethan, 15 Oct): the idle clock and the short drive
        Vec3 kmPos, roamTo, roamFrom;
        /** Self-test (T-E14, T-E15): blocks driven in all this war (each tick's move on the flat, not hops), and where it was last tick. */
        double odo;
        Vec3 odoLast;
        long kmAt, roamUntil, roamAt;
        boolean roamFlip, roamShuffle, roamBack;   // phase 14: the big tank shuffles along its own length (roamBack: in reverse)
        float roamYaw;
        final List<Vec3> route = new ArrayList<>();
        int wp;
        // stuck detection (ground vehicles)
        Vec3 checkPos;
        long checkAt, backUntil, stuckSince = -1, progAt;
        Vec3 progTarget;
        double progBest;
        float backYaw;
        int maxStuckTicks;
        long blockedSince = -1;
        int footLogged = -1;
        /** Phase 14: the next time a way round the base's buildings may be worked out for it (baseDetour). */
        long detourAt;
        // phase 11B: the last driveTo call (a gap restarts the stuck clock), the deep-water detour (worked out every 10 ticks)
        long lastDrive = -1, waterAt = -1;
        float waterOff;
        // fighting
        Vec3 slot, sendTo, lastOrder;
        Entity target;
        long nextShot;
        // jets
        int passes, rounds, attempts;
        long holdSince = -1;
        // helicopters
        boolean retired, dropped;
        Vec3 orbitCentre;
        // soldiers
        int line;
        boolean done, lostLogged;
        LivingEntity chase;
        long nearAt, musterUntil = -1;
        String why = "";
        final java.util.Set<Integer> skip = new java.util.HashSet<>();
        // phase 11D tactics: the bounding group's leg (its cycle and where it goes), the flanking route, the last scout report
        boolean bounding, flankPre, highLogged, stuckLogged;
        long boundPhase = Long.MIN_VALUE, scoutAt = -100000, highAt, highFrom;
        boolean highGave;
        Vec3 boundTo, highForce;   // phase 14: sent up to this high ground (Tactics.highSend)
        long highForceAt;
        List<Vec3> flank;
        int flankWp;
        // Ethan, 15 Oct 2026: the fight waits for him (held: it stands on the line outside the city; its two ends of the line)
        boolean held, heldOrder, holdSide;
        /** Phase 14: roam drives in a row that got nowhere (in a crater, wedged): at 3 it hops out. */
        int roamFails;
        Vec3 holdAt, holdDir;
        long holdFlipAt;

        Unit(Entity e, Role role) { this.e = e; this.id = e.getUUID(); this.role = role; }
        boolean alive() { return e != null && e.isAlive() && !e.isRemoved(); }
    }

    // ------------------------------------------------------------------ state
    static final List<Unit> UNITS = new ArrayList<>();
    private static final Map<UUID, Unit> BY_ID = new HashMap<>();
    /** Phase 14: a soldier got out of his seat for the player: he fights on foot with the line from here. Server thread. */
    public static void gaveSeat(Soldier s) {
        Unit u = BY_ID.get(s.getUUID());
        if (u != null && u.role == Role.TROOP) { u.line = lineNext++; u.lastOrder = null; }
    }
    /** Phase 14: one of the war's own army (the radio's REINFORCE limit leaves them out). Server thread. */
    public static boolean armyUnit(Entity e) { Unit u = BY_ID.get(e.getUUID()); return u != null && !u.done; }
    private static boolean running;
    private static long t0;
    /** City fighters near the city (refreshed every 40 ticks). */
    private static final List<LivingEntity> CITY = new ArrayList<>();
    private static long cityAt = -1, musterAt = -1;
    private static int lineNext, slowLogs;

    // what the self-test and the report read
    public static volatile boolean breached;
    public static volatile long breachAt = -1;
    public static volatile String breachedBy = "";
    /** Seconds into the war before the first paratrooper drop on the keep (fair round 12: 0 of 3 for the army, its men on the
     *  ground down to 13 to 36 and 0 to 9 of them inside the walls by minute 7, so the keep's storms were 3 to 9 men against
     *  the hall's guards: 420 -> 360, one more drop before the 12 minutes are up). */
    public static final int DROP_FROM = 360;
    /** Phase 11C: gunships that drop together each minute (was 1: 2 paratroopers a minute died at the keep's door). */
    public static final int DROP_TOGETHER = 3;
    /** Phase 11C: fresh paratroopers a gunship takes on at home (its whole cabin; 2 died one by one at the keep's door in fair runs 1-2). */
    public static final int PARA_RELOAD = 4;
    /** Phase 11C: landed paratroopers wait where they landed until this many stand together (or PARA_MUSTER ticks), then go in as one. */
    public static final int PARA_SQUAD = 8, PARA_MUSTER = 400;
    public static int squadsIn;
    private static long lastDrop;
    private static int dropLeft;
    /** Phase 11C: where each paratrooper of a drop belongs (his gunship's pad), so he walks home after the war. */
    private static final Map<UUID, Vec3> PARA_HOME = new HashMap<>();
    /** Self-test and the minute line: paratroopers who landed and joined the attack this war. */
    public static int parasJoined, paraReloads, paraLanded0, paraHurt0, jumps0;
    /** Phase 14: transports that took firm ground below a ledge their place was on. */
    public static int ledgeStops;
    public static int jetPasses, maxJetPasses, tanksInside, landed, writtenOff, chargesBlown, unloads, baysLaunched, paraDrops, retiredHelis, repairedHelis;
    public static volatile int cityFighters = -1, citySeenMax, attackers, militaryAlive;
    public static volatile int bigTankMaxStuck, maxStuckTicks;
    public static volatile long lastWarSecs;
    public static final List<String> minutes = Collections.synchronizedList(new ArrayList<>());
    public static volatile String lastLine = "";
    /** Fairness tests: a seed for the small random choices (target ties, orbit points), -1 = the game's own random. */
    public static long seed = -1;
    private static Random rnd = new Random();
    /** Sanity for the test: the war manager's own errors (caught so one bad unit never stops the war). */
    public static int errors;
    public static String lastError = "";

    public static boolean running() { return running; }
    /** Phase 11D: when the war started (game time), and the city's fighters near the city (refreshed every 40 ticks). */
    static long t0() { return t0; }
    static List<LivingEntity> cityList() { return CITY; }
    public static List<Unit> units() { return UNITS; }

    // ------------------------------------------------------------------ the frames
    static Vec3 city(double lx, double ly, double lz) { return WarBuild.world(false, lx + 0.5, ly, lz + 0.5); }
    static Vec3 base(double lx, double ly, double lz) { return WarBuild.world(true, lx + 0.5, ly, lz + 0.5); }

    /** World point to the frame's (lx, lz) (city or base). */
    /** Inside the city's walls (city frame x and z within 99). */
    static boolean insideCity(Vec3 w) { double[] lc = local(false, w); return Math.abs(lc[0]) <= 99 && Math.abs(lc[1]) <= 99; }

    static double[] local(boolean ofBase, Vec3 w) {
        BlockPos c = ofBase ? WarBuild.baseCentre : WarBuild.cityCentre;
        double ox = c.getX(), oz = c.getZ(), x = w.x, z = w.z;
        return switch (((WarBuild.cityRot % 4) + 4) % 4) {
            case 1 -> new double[]{z - oz - 0.5, ox + 1 - x - 0.5};
            case 2 -> new double[]{ox + 1 - x - 0.5, oz + 1 - z - 0.5};
            case 3 -> new double[]{oz + 1 - z - 0.5, x - ox - 0.5};
            default -> new double[]{x - ox - 0.5, z - oz - 0.5};
        };
    }

    static float yawTo(Vec3 d) { return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f; }
    static Vec3 flat(Vec3 v) { return new Vec3(v.x, 0, v.z); }
    static double hdist(Vec3 a, Vec3 b) { double dx = a.x - b.x, dz = a.z - b.z; return Math.sqrt(dx * dx + dz * dz); }

    static double ground(ServerLevel l, double x, double z) {
        BlockPos p = BlockPos.containing(x, 0, z);
        if (!l.hasChunkAt(p)) return Double.NaN;
        return l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
    }

    private static boolean ready() { return WarBuild.cityCentre != null && WarBuild.baseCentre != null; }

    // ------------------------------------------------------------------ tick
    public static void tick(MinecraftServer server) {
        Tactics.flushLog();   // phase 11D: the tactics' log lines of the last tick
        ServerLevel l = server.overworld();
        long now = l.getGameTime();
        boolean war = War.active();
        if (war && ready()) updateWithHim(l, now); else if (!war) withHim = true;
        if (!war) ethan.warmachines.entity.VillageDefender.kingWatch(l, now);   // Ethan, 16 Oct 2026: the King on the keep's throne
        if (war && !running) {
            // muster: the base's chunks are loaded first (the war can be launched from anywhere: the radio, /war launch)
            if (!ready()) return;
            Vec3 bc = Vec3.atCenterOf(WarBuild.baseCentre);
            if (musterAt < 0) musterAt = now;
            if (now % 20 == (musterAt % 20)) l.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, new ChunkPos(Mth.floor(bc.x) >> 4, Mth.floor(bc.z) >> 4), 9);
            boolean loaded = l.areEntitiesLoaded(ChunkPos.pack(Mth.floor(bc.x) >> 4, Mth.floor(bc.z) >> 4)) && l.isPositionEntityTicking(BlockPos.containing(bc));
            if (!(loaded && now - musterAt >= 30 || now - musterAt > 200)) return;
            musterAt = -1;
            start(l, now);
        }
        if (!war) musterAt = -1;
        if (!war && running) end(l, now);
        if (now % 20 == 11) sendPanels(server, l, now, false);
        else if (now % 4 == 3) sendPanels(server, l, now, true);   // phase 14: what he should do now changed (he got in): at once
        // phase 11F: a destroyed Captain's helicopter is replaced on the helipad after its 120 s (war or peace)
        if (now % 100 == 47 && ethan.warmachines.entity.Helicopter.captainLostAt >= 0) ethan.warmachines.entity.Helicopter.ensureCaptain(l, false);
        if (now % 40 == 17) ItemSweep.sweep(l);   // phase 14: the war's loose blocks into fuller stacks (lag; nothing lost)
        if (!CLIMBING.isEmpty()) climbStep();
        if (UNITS.isEmpty()) return;
        long t = System.nanoTime();
        try {
            Set<Long> tickets = (now % 20 == 0) ? new HashSet<>() : null;
            boolean gated = running && gateHolds(l, now);
            if (running) {
                if (now % 40 == 3) refreshCity(l, now);
                if (now % 40 == 23) checkEnd(server, l, now);
                if (now % 40 == 33 && withHim) checkReinforce(l, now);
                if (now % 20 == 9 && !frontOpened) checkFront(l, now);
                reinfSpawn(l, now);
                if (now % 40 == 13) checkBreach(l, now);
                if (withHim && (now - t0) % 1200 == 0 && now > t0) minuteLine(l, now);
                if (tickets != null) cityTickets(l, tickets);
                if (!roadDone) roadworks(l);
                baseFloorTick(l, now);
                if (now % 10 == 3) holdBigTank(now);
                if (withHim) {
                    if (now % 20 == 5) WarPlan.tick(l, now, t0, UNITS);   // Ethan, 16 Oct 2026: both sides fight to a plan
                    KeepDefence.tick(l, now);
                    Tactics.groupTick(l, now, t0, UNITS);
                }
            }
            if (tickets != null) { Vec3 bc = Vec3.atCenterOf(WarBuild.baseCentre); ticket(l, bc.x, bc.z, 9, tickets); }
            for (int i = 0; i < UNITS.size(); i++) {
                Unit u = UNITS.get(i);
                if (u.done) continue;
                if (!u.alive()) {
                    if (!u.lostLogged && u.e != null) {
                        u.lostLogged = true;
                        System.out.println("[war] lost: a " + u.role.name().toLowerCase(Locale.ROOT) + " (" + (u.e.isRemoved() ? "removed: " + u.e.getRemovalReason() : "dead") + ") at "
                                + u.e.blockPosition().toShortString() + (u.e instanceof LivingEntity le && le.getLastDamageSource() != null ? ", last hit " + le.getLastDamageSource().getMsgId()
                                + (le.getLastDamageSource().getEntity() != null ? " by " + le.getLastDamageSource().getEntity().getType().toShortString() : "") : ""));
                    }
                    if (!refind(l, u, now)) continue;
                    u.lostLogged = false;
                }
                long ut = System.nanoTime(), sh0 = Shooting.shellNanos;
                try {
                    if (running) {
                        if (gated) {}
                        else if (withHim) { if (u.held) release(u, now); warStep(l, u, i, now); }
                        else holdStep(l, u, i, now);
                    }
                    else homeStep(l, u, i, now);
                } catch (RuntimeException ex) {
                    errors++;
                    lastError = u.role + ": " + ex;
                    if (errors < 20) { System.out.println("[war] manager error (" + u.role + "): " + ex); ex.printStackTrace(); }
                }
                long took = System.nanoTime() - ut;
                if (took > 15_000_000L && slowLogs++ < 30) System.out.println("[war] slow step: " + u.role + " stage " + u.stage + " took " + took / 1_000_000 + " ms"
                        + (Shooting.shellNanos > sh0 ? " (a shell: " + (Shooting.shellNanos - sh0) / 1_000_000 + " ms, its ray " + Math.round(Shooting.lastShellRange) + " blocks)" : ""));
                if (tickets != null && u.alive() && !u.done) unitTicket(l, u, tickets);
                // a jet outruns a 2-second ticket: its own every 5 ticks, where it is and 40 and 80 ahead
                if (u.role == Role.JET && u.alive() && !u.done && u.stage != J_WAIT && u.e.getVehicle() == null && (now + i) % 5 == 0) {
                    Vec3 f = flat(((FighterJet) u.e).noseDir());
                    f = f.lengthSqr() < 1e-4 ? Vec3.ZERO : f.normalize();
                    for (int k = 0; k <= 2; k++) {
                        Vec3 a = u.e.position().add(f.scale(40 * k));
                        l.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, new ChunkPos(Mth.floor(a.x) >> 4, Mth.floor(a.z) >> 4), 3);
                    }
                }
            }
            if (!running && now % 20 == 0) reinfGoHome(l);
            if (!running && now % 100 == 0) {
                boolean any = false;
                // phase 11E: the wave's units still standing keep the list until they are taken off (reinfGoHome)
                for (Unit u : UNITS) if (u.alive() && (!u.done || u.e.entityTags().contains(REINF_TAG))) { any = true; break; }
                if (!any) { System.out.println("[war] everyone is home"); UNITS.clear(); BY_ID.clear(); }
            }
        } finally {
            PerfStats.SERVER.add("warmanager", t);
        }
    }

    /** A unit whose entity was unloaded and loaded again (a new object): find it by its id now and then. */
    private static boolean refind(ServerLevel l, Unit u, long now) {
        if (u.e != null && u.e.isRemoved() && u.e.getRemovalReason() != null && u.e.getRemovalReason().shouldDestroy()) { u.done = true; return false; }
        if (u.e != null && !u.e.isRemoved() && !u.e.isAlive()) { u.done = true; return false; }   // dead (dying)
        if ((now + u.idx) % 40 != 0) return false;
        Entity e = l.getEntity(u.id);
        if (e != null && e.isAlive()) { u.e = e; return true; }
        return false;
    }

    // ------------------------------------------------------------------ launch: the roster and the orders
    private static void start(ServerLevel l, long now) {
        running = true;
        // phase 11F: the Captain's helicopter waits on the helipad at the start of every war (and flies out with the army)
        try { ethan.warmachines.entity.Helicopter.ensureCaptain(l, true); } catch (RuntimeException ex) { System.out.println("[war] the Captain's helicopter: " + ex); }
        t0 = now;
        marchAt = now; frontOpened = false; frontAt = -1; heldTicks = 0; holds = 0; heldHits = 0; heldBlasts = 0; himState = ""; highGiveUps = 0; stuckDetail = 0; HELD_BY.clear(); ENV_HELD.clear(); heldInFlight = 0; heldEnv = 0; roadFeet = 0; heldSince = -1;
        KeepDefence.newWar();
        WarPlan.newWar();
        Tactics.newWar();
        warLevel = l;
        COL_TOP.clear();
        Shooting.keepBlock = WarManager::keepBelow;
        Shooting.keepGate = WarManager::gateHeld;
        rnd = seed >= 0 ? new Random(seed) : new Random();
        breached = false; breachAt = -1; breachedBy = "";
        jetPasses = 0; maxJetPasses = 0; tanksInside = 0; chargesBlown = 0; unloads = 0; baysLaunched = 0; paraDrops = 0; retiredHelis = 0; repairedHelis = 0; lastDrop = -100000; dropLeft = 0; parasJoined = 0; paraReloads = 0; squadsIn = 0; paraLanded0 = Soldier.paraLanded; paraHurt0 = Soldier.paraHurt; jumps0 = Helicopter.drops;
        PARA_HOME.clear();
        reinfAt = -1; reinfAtSecs = -1; reinfWhy = ""; reinfCalls = 0; reinfSpawned = 0; reinfArrived = 0; reinfKills = 0; attStart = 0; reinfNext = 0; reinfArmyShare = -1; reinfCityShare = -1; reinfFlagPct = -1;
        REINF_SEEN.clear();
        cityFighters = -1; citySeenMax = 0; bigTankMaxStuck = 0; maxStuckTicks = 0;
        errors = 0; lastError = ""; hops = 0; farHops = 0; waterTurns = 0; routeSkips = 0; detours = 0; baseFree = null; baseSum = null; baseFreeNext = null; sideHops = 0; maxStuckRole = "";
        minutes.clear();
        KILLS.clear();
        CITY.clear(); cityAt = -1;
        // whoever was still on the way home from the last war joins again (they keep their homes)
        List<Unit> old = new ArrayList<>(UNITS);
        UNITS.clear(); BY_ID.clear();
        Set<Entity> seen = new HashSet<>();
        for (Unit u : old) if (u.alive()) seen.add(u.e);
        AABB box = new AABB(Vec3.atCenterOf(WarBuild.baseCentre), Vec3.atCenterOf(WarBuild.baseCentre)).inflate(120, 70, 130);
        List<Entity> found = new ArrayList<>(l.getEntities((Entity) null, box, e -> e.isAlive() && isOurs(e)));
        for (Entity e : seen) if (!found.contains(e)) found.add(e);
        // phase 11C: an earlier war's reinforcement wave never stays on at the base (the army would grow every war)
        for (Entity e : l.getAllEntities()) if (e.isAlive() && e.entityTags().contains(REINF_TAG)) { found.remove(e); reinfRemove(e); }
        for (Entity e : l.getAllEntities()) if (e.isAlive() && e.entityTags().contains("war_unit") && !found.contains(e) && isOurs(e) && !e.entityTags().contains(REINF_TAG)) found.add(e);
        found.removeIf(e -> e.isRemoved() || e.entityTags().contains(REINF_TAG));
        // a player's machine (he rides it, or drives a docked tank) is his: the AI never takes it
        found.removeIf(e -> e.getRootVehicle() != e && !(e instanceof Soldier) || hasPlayer(e) || e instanceof Helicopter h && h.isCaptain());
        // sort: the order things leave in
        List<Unit> tanks = new ArrayList<>(), pool = new ArrayList<>(), jets = new ArrayList<>(), helis = new ArrayList<>(), foot = new ArrayList<>();
        Unit big = null;
        int baseFloor = WarBuild.baseCentre.getY();
        for (Entity e : found) {
            Unit u;
            if (e instanceof BigTank) { u = add(e, Role.BIG_TANK); big = u; }
            else if (e instanceof Tank) { u = add(e, Role.TANK); tanks.add(u); }
            else if (e instanceof Humvee hv) { u = add(e, hv.getType() == ModEntities.HUMVEE_GUN ? Role.GUN_HUMVEE : Role.TRANSPORT); pool.add(u); }
            else if (e instanceof TroopTruck) { u = add(e, Role.TRANSPORT); pool.add(u); }
            else if (e instanceof FighterJet) { u = add(e, Role.JET); jets.add(u); }
            else if (e instanceof Helicopter) { u = add(e, Role.HELI); helis.add(u); }
            else if (e instanceof Howitzer) { u = add(e, Role.HOWITZER); }
            else if (e instanceof Soldier s) {
                // crews stay with their machines (soldiers still aboard a troop carrier from the last war ride along as troops)
                if (s.getVehicle() != null && !(s.getVehicle() instanceof Transport && !(s.getVehicle() instanceof Humvee hv0 && hv0.seatOf(s) == Humvee.GUNNER))) continue;
                if (s.getVehicle() instanceof Machine mv && mv.driverOccupant() == s) continue;   // a driver stays at the wheel (phase 14)
                Role r = s.kind() == Soldier.Kind.PILOT ? Role.PILOT
                        : s.kind() == Soldier.Kind.SNIPER ? Role.SNIPER
                        : s.kind() == Soldier.Kind.GUNNER && s.getY() >= baseFloor + 6 ? Role.POST : Role.TROOP;
                u = add(e, r);
                if (r == Role.TROOP || r == Role.SNIPER) foot.add(u);
            }
        }
        // departure times
        long t = now + 20;
        if (big != null) { big.departAt = t; crewBigTank(l, (BigTank) big.e); }
        for (int i = 0; i < helis.size(); i++) { Unit h = helis.get(i); h.departAt = now + 40 + i * 20L; }
        tanks.sort(Comparator.comparingDouble(u -> local(true, u.e.position())[0] * -1));   // east-most first (nearest the street)
        for (int i = 0; i < tanks.size(); i++) tanks.get(i).departAt = now + 60 + i * 60L;
        for (int i = 0; i < jets.size(); i++) { Unit j = jets.get(i); j.departAt = now + 100 + i * 60L; pilotFor(l, (FighterJet) j.e); }
        // the motor pool: the front row first, east-most first in each row
        pool.sort(Comparator.comparingDouble((Unit u) -> Math.round(local(true, u.e.position())[1] / 5.0) * 1000.0 - local(true, u.e.position())[0]));
        // (phase 11F, T-E14: every machine out of the base within 60 s; was 300 + 50 each, the last of 14 left at 47 s and
        // was still inside at 60 s)
        // (phase 14, war run 3: 3 of them still inside at 60 s, queued in the lane to the gate: 100 + 20 each, the last
        // leaves at 18 s)
        for (int i = 0; i < pool.size(); i++) pool.get(i).departAt = now + 100 + i * 20L;
        // phase 14 (Ethan: "seat 0 is always an AI soldier"): every Humvee, truck and tank leaves with a driver at the wheel
        for (Unit u : pool) if (u.e instanceof Machine m && !hasPlayer(m)) m.crewDriver();
        for (Unit u : tanks) if (u.e instanceof Machine m && !hasPlayer(m)) m.crewDriver();
        // Ethan, 16 Oct 2026 ("the big tank is so big that it gets in the way of other tanks"): it was first out and the
        // slowest, so the column bunched up behind it on the road. It waits until the others are out of the base (holdBigTank;
        // war run 14: leaving at a set time after the last of them it crossed the trucks' lane at the gate while they queued)
        seatThePlayer(l, pool);
        // boarding: gunners to the gun Humvees, everyone else of the attack into the troop Humvees and trucks
        List<Soldier> riders = new ArrayList<>();
        for (Unit u : foot) if (u.e.getVehicle() == null) riders.add((Soldier) u.e);
        riders.sort(Comparator.comparingInt((Soldier s) -> s.kind() == Soldier.Kind.GUNNER ? 0 : 1));
        for (Unit u : pool) if (u.role == Role.GUN_HUMVEE) {
            Humvee hv = (Humvee) u.e;
            if (hv.occupant(Humvee.GUNNER) != null || riders.isEmpty()) continue;
            Soldier g = riders.remove(0);
            if (!hv.board(g, Humvee.GUNNER)) riders.add(g);
        }
        // medics and engineers last (the last trucks), snipers with the first
        riders.sort(Comparator.comparingInt((Soldier s) -> s.kind() == Soldier.Kind.SNIPER ? 0 : s.kind() == Soldier.Kind.MEDIC || s.kind() == Soldier.Kind.ENGINEER ? 2 : 1));
        // Ethan, 16 Oct 2026 ("give some other select soldiers on my team a jetpack"): JET_MEN riflemen wear jetpacks; they
        // ride nothing, they fly out to the line and, once the wall is open, over it into the city (and home after)
        List<Soldier> jetMen = new ArrayList<>();
        for (Soldier s : riders) if (s.jetpack()) { if (jetMen.size() < JET_MEN && s.kind() == Soldier.Kind.RIFLEMAN) jetMen.add(s); else s.setJetpack(false); }
        for (Soldier s : riders) if (jetMen.size() < JET_MEN && s.kind() == Soldier.Kind.RIFLEMAN && !s.jetpack()) { s.setJetpack(true); jetMen.add(s); }
        riders.removeAll(jetMen);
        jetMenOut = jetMen.size();
        if (!jetMen.isEmpty()) System.out.println("[war] " + jetMen.size() + " riflemen fly out on jetpacks");
        for (Unit u : pool) if (u.role == Role.TRANSPORT) {
            Transport tr = (Transport) u.e;
            List<Soldier> take = new ArrayList<>();
            int free = 0;
            for (int s = 1; s < 12; s++) if (tr.free(s)) free++;
            while (free-- > 0 && !riders.isEmpty()) take.add(riders.remove(0));
            int n = tr.load(take);
            for (Soldier s : take) if (s.getVehicle() == null) riders.add(s);
            if (n > 0) System.out.println("[war] " + n + " soldiers board a " + (tr instanceof TroopTruck ? "troop truck" : "troop Humvee"));
        }
        // anyone left over walks (they leave with the motor pool); the jetpack men first
        riders.addAll(0, jetMen);
        int k = 0;
        lineNext = 0;
        for (Soldier s : riders) { Unit u = BY_ID.get(s.getUUID()); if (u != null) { u.departAt = now + 300 + (k++) * 10L; u.line = lineNext++; } }
        // routes for the ground machines
        for (Unit u : UNITS) if (isGround(u)) planRoute(u);
        // phase 14 (T-S1, war run 2: the pincer came only with the reinforcement wave, and that war needed none): the gun
        // Humvees come round the road's end by two routes, left and right in turn, in every war
        for (Unit u : UNITS) if (u.role == Role.GUN_HUMVEE) Tactics.pincer(u, now);
        int[] n = new int[Role.values().length];
        for (Unit u : UNITS) n[u.role.ordinal()]++;
        roamStuckLogs = 0;
        StringBuilder sb = new StringBuilder("[war] the army moves out:");
        for (Role r : Role.values()) if (n[r.ordinal()] > 0) sb.append(' ').append(r.name().toLowerCase(Locale.ROOT)).append(' ').append(n[r.ordinal()]);
        System.out.println(sb);
        lastLine = sb.toString();
    }

    /**
     * Ethan, 15 Oct 2026 ("the military destroys the city before I can even join a vehicle ... I'm not part of anything"): when the
     * war starts the player is put in the army, aboard the Captain's helicopter (his gun seat) if there is one, else a troop Humvee
     * or truck of the motor pool, else a tank's back seat; he is a passenger, never the driver or pilot, and Shift gets him off.
     */
    private static void seatThePlayer(ServerLevel l, List<Unit> pool) {
        gateWho = null; gateStart = -1;
        if (aiOnly) return;   // the self-test's AI-only wars: its player stays where the test puts him (T-F1 presses the blue button next)
        net.minecraft.server.level.ServerPlayer who = null;
        double best = Double.MAX_VALUE;
        for (net.minecraft.server.level.ServerPlayer p : l.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double d = p.position().distanceToSqr(Vec3.atCenterOf(WarBuild.baseCentre));
            if (d < best) { best = d; who = p; }
        }
        if (who == null) return;
        if (who.getVehicle() != null) {
            // already aboard the army (one of its machines, or the Captain's helicopter): he goes with it
            Entity root = who.getRootVehicle();
            if (BY_ID.containsKey(root.getUUID()) || root instanceof Helicopter hc && hc.isCaptain()) {
                playerSeated++;
                System.out.println("[war] the player is already aboard the army's " + root.getType().toShortString() + ": he goes with it");
                return;
            }
            // flying a jet himself (Ethan, 16 Oct 2026: the hangar jets are his to fly): he flies with the army; never pulled out
            // of it (in the air that would drop him)
            // (and driving a small tank: he drives it with the army)
            if (root instanceof Machine rm && rm.playerDrives() && root.getControllingPassenger() == who) {
                playerSeated++;
                who.sendSystemMessage(net.minecraft.network.chat.Component.literal(root instanceof FighterJet ? "WAR! Fly with the army: the city is to the south. The fight starts when you get there."
                        : "WAR! Drive with the army: the city is to the south down the road. The fight starts when you get there."), false);
                System.out.println("[war] the player " + (root instanceof FighterJet ? "flies his own jet" : "drives his own " + root.getType().toShortString()) + " with the army");
                return;
            }
            // his own car, a boat, a horse: the war does not leave him behind in it (Ethan, 15 Oct 2026)
            who.stopRiding();
        }
        // (phase 14: the red button stands 75 blocks from the base centre, so pressing it counted as "away" and he was left on foot
        // while the Captain flew the 75 blocks; anywhere in or next to the base he is seated at once)
        if (best > 160.0 * 160.0) {
            // Ethan, 15 Oct 2026 ("I want it to come to me before I attack the city, otherwise the attack happens without me"): he is away from the
            // base, so the Captain's helicopter is sent to him and the army holds at the base until he is aboard something (or 5 minutes)
            if (ethan.warmachines.entity.Helicopter.callCaptain(who) != null) {
                gateWho = who.getUUID(); gateStart = l.getGameTime();
                who.sendSystemMessage(net.minecraft.network.chat.Component.literal("WAR! The army waits for you. The Captain's helicopter is coming to you: get in. (/war captain calls it again)"), false);
                System.out.println("[war] the army waits for the player (" + (int) Math.sqrt(best) + " blocks from the base); the Captain is sent to him");
            }
            return;
        }
        Machine ride = null;
        String name = "";
        for (Helicopter h : l.getEntitiesOfClass(Helicopter.class, new AABB(Vec3.atCenterOf(WarBuild.baseCentre), Vec3.atCenterOf(WarBuild.baseCentre)).inflate(200, 120, 200), h -> h.isCaptain() && h.isAlive()))
            if (h.seatIsFree(1) && h.takeSeat(who, 1)) { ride = h; name = "the Captain's helicopter (your gun is the centre gun)"; break; }
        if (ride == null) for (Unit u : pool) if (u.role == Role.TRANSPORT && u.e instanceof Transport tr && tr.seatFor(who) >= 0 && tr.takeSeat(who, tr.seatFor(who))) { ride = tr; name = tr instanceof TroopTruck ? "a troop truck" : "a troop Humvee"; break; }
        if (ride == null) for (Unit u : pool) if (u.role == Role.TANK && u.e instanceof Tank t && t.seatIsFree(1) && t.takeSeat(who, 1)) { ride = t; name = "a tank (the back seat)"; break; }
        if (ride == null) return;
        playerSeated++;
        who.sendSystemMessage(net.minecraft.network.chat.Component.literal("WAR! You ride with the army in " + name + ". The crew drive. Shift = get off, B = change seat."), false);
        who.sendSystemMessage(net.minecraft.network.chat.Component.literal("You ride with the army: Shift = get off"), true);
        System.out.println("[war] the player rides with the army in " + name);
    }
    private static UUID gateWho;
    private static long gateStart = -1;
    public static int gatedWars;

    /** True while the army holds for the player to get aboard; on release every clock shifts by the wait. */
    private static boolean gateHolds(ServerLevel l, long now) {
        if (gateStart < 0) return false;
        net.minecraft.server.level.ServerPlayer p = gateWho == null ? null : l.getServer().getPlayerList().getPlayer(gateWho);
        // (Ethan, 15 Oct 2026: no time limit any more: the fight can not start without him anyway, see withHim)
        boolean over = p == null || p.getVehicle() != null;
        if (!over) {
            if ((now - gateStart) % 400 == 200) p.sendSystemMessage(net.minecraft.network.chat.Component.literal("The army waits for you: get into the Captain's helicopter (/war captain)"), true);
            return true;
        }
        long waited = now - gateStart;
        for (Unit u : UNITS) u.departAt += waited;
        t0 += waited;
        gateStart = -1; gateWho = null; gatedWars++; marchAt = now;
        if (p != null) p.sendSystemMessage(net.minecraft.network.chat.Component.literal("The army moves out!"), true);
        System.out.println("[war] the army moves out after waiting " + waited / 20 + " s for the player");
        return false;
    }
    /** Self-test / log: wars in which the player was put in a vehicle at the start. */
    public static int playerSeated;

    // ------------------------------------------------------------------ Ethan, 15 Oct 2026: never without him
    // "the biggest problem I have is me being left out and everything happening without me ... if you are left out: fail".
    // The fight happens only while he is at the front: within FRONT_IN of the city's centre (it stops again past FRONT_OUT, or
    // when he dies or leaves the world's surface). Until then the army moves out and stands on a line HOLD_R out from the
    // city's centre (machines drive up and down it, jets circle behind it, gunships hover behind it), nobody on either side
    // targets, fires at or blasts the other (War.fighting, the damage guard, Shooting.blast), and the war's clock (paratroopers,
    // charges, the reinforcement wave, the militia waves) stands still. The Captain's helicopter goes to fetch him wherever he
    // is and takes him in with the army.
    public static final double FRONT_IN = 250, FRONT_OUT = 320, HOLD_R = 220;
    private static volatile boolean withHim = true;
    /** Self-test hook: an AI-only war (nobody to wait for). A spectator never counts as him either. */
    public static volatile boolean aiOnly;
    private static int highGiveUps;
    /** The army stands outside the city (half its ground machines on the line, or 2 minutes since it moved out): the Captain takes him in. */
    private static boolean frontOpened;
    private static long marchAt = -1;
    /** Self-test / log: ticks the fight waited for him this war, how many times it stopped, when he first got to the front (game time). */
    public static volatile long heldTicks, frontAt = -1;
    public static volatile int holds, heldHits, heldBlasts;
    public static volatile String himState = "";

    public static boolean withHim() { return withHim; }

    /** The one the war waits for: the first player who is not a spectator (dead or alive, in any dimension). */
    public static net.minecraft.server.level.ServerPlayer him(MinecraftServer server) {
        if (aiOnly || server == null) return null;
        for (net.minecraft.server.level.ServerPlayer p : server.getPlayerList().getPlayers()) if (!p.isSpectator()) return p;
        return null;
    }

    /** He is at the front: alive, in the war's world, close to the city. */
    public static boolean atFront(net.minecraft.server.level.ServerPlayer p) {
        if (p == null || !p.isAlive() || WarBuild.cityCentre == null || p.level() != warLevel && warLevel != null) return false;
        return hdist(p.position(), Vec3.atCenterOf(WarBuild.cityCentre)) < (withHim ? FRONT_OUT : FRONT_IN);
    }

    /** The Captain may take him in now (the army stands outside the city, or he was at the front before in this war). */
    public static boolean frontReady() { return !running || frontOpened || frontAt >= 0 || aiOnly; }

    /** Where the Captain waits with him aboard for the army: behind the line, on the base's side, 40 up. */
    public static Vec3 captainStaging() {
        if (WarBuild.cityCentre == null || WarBuild.baseCentre == null) return null;
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        Vec3 d = flat(Vec3.atCenterOf(WarBuild.baseCentre).subtract(c));
        d = d.lengthSqr() < 1 ? new Vec3(0, 0, 1) : d.normalize();
        Vec3 at = c.add(d.scale(HOLD_R + 70));
        return new Vec3(at.x, WarBuild.cityCentre.getY() + 40, at.z);
    }

    private static void updateWithHim(ServerLevel l, long now) {
        net.minecraft.server.level.ServerPlayer p = him(l.getServer());
        boolean was = withHim;
        withHim = p == null || atFront(p);
        if (!running) return;
        if (!withHim) { t0++; heldTicks++; }
        String st = p == null ? "" : !p.isAlive() ? "dead" : p.getVehicle() == null ? "on foot" : p.getRootVehicle() instanceof Helicopter h && h.isCaptain() ? "Captain" : "riding";
        if (was != withHim) {
            if (withHim) {
                if (frontAt < 0) frontAt = now;
                if (!HELD_BY.isEmpty()) { System.out.println("[war] while the fight waited the guard stopped: " + HELD_BY); HELD_BY.clear(); }
                if (!ENV_HELD.isEmpty()) { System.out.println("[war] while the fight waited falls, fire and the like kept off: " + ENV_HELD); ENV_HELD.clear(); }
                System.out.println("[war] he is at the front (" + st + ", " + (int) hdist(p == null ? Vec3.ZERO : p.position(), Vec3.atCenterOf(WarBuild.cityCentre)) + " from the city's centre): the fight is on");
                if (p != null) p.sendSystemMessage(net.minecraft.network.chat.Component.literal("You are at the front: ATTACK!").withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD), true);
            } else {
                holds++; heldSince = now;
                System.out.println("[war] he is not at the front (" + st + "): the fight stops and waits for him");
            }
        }
        if (!st.equals(himState) && p != null && !withHim) System.out.println("[war] while the fight waits: he is " + st);
        himState = st;
        if (!withHim && p != null && p.isAlive() && now % 100 == 0) {
            String msg = st.equals("Captain") ? (frontReady() ? "The Captain takes you to the front: the fight starts when you get there" : "The army forms up outside the city: the Captain takes you in with them")
                    : st.equals("riding") ? "You ride with the army: the fight starts when you reach the front"
                    : "The army waits for you: the Captain's helicopter is coming. Right-click it to get in";
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(msg), true);
        }
    }

    /** Phase 14: the war panel's facts for every player, once a second. */
    private static final java.util.Map<java.util.UUID, String> SENT_TODO = new java.util.concurrent.ConcurrentHashMap<>();
    private static void sendPanels(MinecraftServer server, ServerLevel l, long now, boolean changedOnly) {
        boolean war = War.active();
        int secs = war ? (int) Math.max(0, (now - War.startedAt()) / 20) : 0;
        int flag = Flag.FULL > 0 ? Math.round(100f * Flag.progress / Flag.FULL) : 0;
        for (net.minecraft.server.level.ServerPlayer p : server.getPlayerList().getPlayers()) {
            String todo = todoFor(p, war);
            if (changedOnly && todo.equals(SENT_TODO.get(p.getUUID()))) continue;
            SENT_TODO.put(p.getUUID(), todo);
            lastTodo = todo;
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new WarPanelPayload(war, War.fighting(), secs,
                    war ? Medals.lastMilitaryUnits : 0, war ? Medals.lastCityFighters : 0, war ? Math.max(0, Math.min(100, flag)) : 0, todo));
        }
    }
    public static volatile String lastTodo = "";

    /** The one thing he should do now (the panel's yellow line). */
    static String todoFor(net.minecraft.server.level.ServerPlayer p, boolean war) {
        if (p.isSpectator()) return "";
        if (!war) return WarBuild.redButton() == null ? "No war here yet: the city and the base are not built"
                : "Start the war: press the RED button in Fort Iron's command room (or the radio, or /war launch)";
        if (!running) return "The army is getting ready...";
        if (p != him(p.level().getServer())) return withHim ? "The fight is on" : "The fight waits for the first player";
        if (!p.isAlive()) return "";
        if (withHim) return "You are at the front: FIGHT! Right-click fires";
        Entity r = rideOf(p);
        if (r instanceof Helicopter h && h.isCaptain())
            return frontReady() ? "The Captain is taking you to the front" : "The army is forming up outside the city - you go in with them";
        if (r != null && BY_ID.containsKey(r.getUUID())) return "You ride with the army - the fight starts when you reach the front";
        return "The army waits for YOU: get in the Captain's helicopter (right-click it) - it is coming to you";
    }

    /** The damage guard (ALLOW_DAMAGE, while the fight waits): one side's unit hurting the other's. He himself may; it counts the stopped hits. */
    public static boolean heldHit(Entity victim, net.minecraft.world.damagesource.DamageSource src) {
        Entity a = src.getEntity();
        if (a instanceof Player || victim instanceof Player) return false;
        // phase 14 (T-WH7: a city fighter died of a fall while the fight waited): nothing hurts the war's units while it
        // waits, a fall, fire or a wall they were pushed into included (only /kill and the void still do)
        if (a == null) {
            if (Side.of(victim) == Side.Team.NONE || src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
            heldEnv++;
            ENV_HELD.merge(src.getMsgId() + " " + victim.getType().toShortString(), 1, Integer::sum);
            return true;
        }
        if (!Side.enemies(victim, a)) return false;
        if ((Projectiles.LANDING || src.getDirectEntity() != null && src.getDirectEntity() != a) && inFlight(victim.level().getGameTime())) { heldInFlight++; return true; }
        heldHits++;
        if (a instanceof net.minecraft.world.entity.animal.golem.IronGolem g) Golems.heldSwing(g, victim);
        heldBy(a.getType().toShortString() + (src.getDirectEntity() != null && src.getDirectEntity() != a ? "/" + src.getDirectEntity().getType().toShortString() : "") + " hit " + victim.getType().toShortString());
        return true;
    }

    /** Shots, arrows, shells and boulders already flying when the fight stopped land harmlessly (the first 12 s of a wait): counted apart. */
    public static volatile int heldInFlight;
    /** Falls, fire and the like kept off the war's units while the fight waited. */
    public static volatile int heldEnv;
    /** What those were (cause and unit, counted): logged when the fight starts again. */
    public static final java.util.Map<String, Integer> ENV_HELD = new java.util.concurrent.ConcurrentHashMap<>();
    private static long heldSince = -1;
    public static boolean inFlight(long now) { return heldSince >= 0 && now - heldSince < 240; }

    /** Who still tried to hurt the other side while the fight waited (logged when it starts again; the self-test reads it). */
    public static final java.util.Map<String, Integer> HELD_BY = new java.util.concurrent.ConcurrentHashMap<>();
    public static void heldBy(String what) { HELD_BY.merge(what, 1, Integer::sum); }

    private static void checkFront(ServerLevel l, long now) {
        if (frontAt >= 0) { frontOpened = true; return; }
        if (gateStart >= 0 || marchAt < 0) return;   // the army has not moved out yet (it waits at the base for him)
        int out = 0, held = 0;
        for (Unit u : UNITS) {
            if (!u.alive() || u.done || !isGround(u) || u.e.getVehicle() != null || now < u.departAt) continue;
            out++;
            if (u.held) held++;
        }
        long since = now - marchAt;
        if (out > 0 && held * 2 >= out && since > 200 || since > 2400 || out == 0 && since > 600) {
            frontOpened = true;
            System.out.println("[war] the army stands outside the city (" + held + " of " + out + " ground machines on the line, " + since / 20 + " s after it moved out): the Captain takes him in");
        }
    }

    /** Self-test (phase 14): the army's machines on the ground within r of the city's centre that do not carry him (name and place). */
    public static List<String> machinesNearCity(double r) {
        List<String> out = new ArrayList<>();
        if (WarBuild.cityCentre == null) return out;
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        for (Unit u : UNITS)
            if (u.alive() && !u.done && isGround(u) && u.e.getVehicle() == null && hdist(u.e.position(), c) < r && !playerAboard(u.e))
                out.add(u.e.getType().toShortString() + " at " + u.e.blockPosition().toShortString() + (u.held ? " (held)" : ""));
        return out;
    }

    /** Someone (a player) rides in or on it (or walks inside the big tank). */
    static boolean playerAboard(Entity e) {
        for (Entity x : e.getIndirectPassengers()) if (x instanceof Player) return true;
        return e instanceof BigTank bt && Inside.countIn(bt) > 0;
    }

    /** What he rides (the root of it, or the big tank he walks in), null on foot. */
    public static Entity rideOf(net.minecraft.server.level.ServerPlayer p) {
        BigTank in = Inside.serverTank(p);
        if (in != null) return in;
        return p.getVehicle() == null ? null : p.getRootVehicle();
    }

    /** He is with the army: at the front, or riding one of the army's machines of this war (it takes him there). */
    public static boolean withTheArmy(net.minecraft.server.level.ServerPlayer p) {
        if (atFront(p)) return true;
        Entity r = p == null || !p.isAlive() ? null : rideOf(p);
        return r != null && running && BY_ID.containsKey(r.getUUID());
    }

    /** The fight waits for him: this unit moves out, but stands outside the city and fires at nobody. */
    private static void holdStep(ServerLevel l, Unit u, int i, long now) {
        if (now < u.departAt) return;
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        Vec3 toBase = flat(Vec3.atCenterOf(WarBuild.baseCentre).subtract(c));
        toBase = toBase.lengthSqr() < 1 ? new Vec3(0, 0, 1) : toBase.normalize();
        switch (u.role) {
            case JET -> {
                FighterJet j = (FighterJet) u.e;
                if (j.getVehicle() != null || hasPlayer(j)) return;
                if (u.stage <= J_ROLL) { jet(l, u, j, now); return; }   // the take-off goes on
                if (u.stage == J_RUN || u.stage == J_PULL || u.stage == J_OUT) stage(u, J_CLIMB, now);
                u.held = true;
                double ahead = terrainAhead(l, j, 8);
                circle(j, c.add(toBase.scale(HOLD_R + 130)), 90, WarBuild.cityCentre.getY() + 70, (float) ((ahead + 22) - j.getY()));
            }
            case HELI -> {
                Helicopter h = (Helicopter) u.e;
                if (playerAboard(h)) { if (u.heldOrder) release(u, now); warStep(l, u, i, now); return; }   // it carries him: on to the front
                if ((now + i) % 10 != 0) return;
                if (u.retired || u.stage == 0 || u.stage >= 4) { heli(l, u, h, now); return; }
                if (!u.heldOrder && h.aiPilot() != null && !hasPlayer(h)) {
                    Vec3 side = new Vec3(-toBase.z, 0, toBase.x).scale((u.idx % 3 - 1) * 25);
                    h.transit(c.add(toBase.scale(HOLD_R + 40 + (u.idx % 2) * 20)).add(side), 35, Helicopter.Mode.HOVER);
                    u.heldOrder = true;
                }
                u.held = true;
            }
            case PILOT -> { if ((now + i) % 40 == 0) walkHome(u, (Soldier) u.e); }
            case POST, HOWITZER -> {}
            default -> {
                Entity e = u.e;
                if (e.getVehicle() != null) return;   // aboard: its machine holds for him
                if (playerAboard(e)) { warStep(l, u, i, now); return; }   // it carries him: on to the front
                double d = hdist(e.position(), c);
                if (!u.held && d > HOLD_R) { warStep(l, u, i, now); return; }
                if (!u.held) {
                    u.held = true;
                    Vec3 out = flat(e.position().subtract(c));
                    out = out.lengthSqr() < 1 ? toBase : out.normalize();
                    // halfway between its own way in and the base's side (an earlier war's machine in the city goes out the way the army came)
                    if (d < HOLD_R - 20) out = out.add(toBase).lengthSqr() < 1e-3 ? toBase : out.add(toBase).normalize();
                    u.holdDir = new Vec3(-out.z, 0, out.x);
                    u.holdAt = c.add(out.scale(HOLD_R + 8));
                    u.holdSide = (u.idx & 1) == 0;
                    u.holdFlipAt = now + 300;
                    u.lastOrder = null;
                }
                if (e instanceof Soldier s) {
                    if ((now + i) % 20 == 0) { order(u, s, u.holdAt); unstickWalker(u, s, u.holdAt, now); }
                    return;
                }
                if (!(e instanceof Machine m)) return;
                // machines never stand: up and down 10 either side of their spot on the line (Ethan: "never ever stationary")
                Vec3 spot = u.holdAt.add(u.holdDir.scale(u.holdSide ? 10 : -10));
                boolean there = driveTo(u, m, spot, 3.5, 0.5f, now);
                if (there || now > u.holdFlipAt) { u.holdSide = !u.holdSide; u.holdFlipAt = now + 300; }
            }
        }
    }

    /** The fight is on again: the unit goes back to its own orders. */
    private static void release(Unit u, long now) {
        u.held = false;
        u.lastOrder = null;
        u.progTarget = null;
        u.stuckSince = -1;
        if (u.role == Role.HELI && u.heldOrder) stage(u, 1, now);
        u.heldOrder = false;
    }

    private static Unit add(Entity e, Role r) {
        Unit u = new Unit(e, r);
        u.idx = UNITS.size();
        String h = null;
        for (String tag : e.entityTags()) if (tag.startsWith("warhome:")) h = tag;
        if (h != null) {
            try {
                String[] w = h.substring(8).split(",");
                u.home = new Vec3(Double.parseDouble(w[0]), Double.parseDouble(w[1]), Double.parseDouble(w[2]));
                u.homeYaw = Float.parseFloat(w[3]);
                u.homeMode = w.length > 4 ? w[4] : "";
            } catch (RuntimeException ex) { h = null; }
        }
        if (h == null) {
            u.home = e.position();
            u.homeYaw = e.getYRot();
            u.homeMode = e instanceof Soldier s ? s.mode().name() + ":" + s.getYRot() : "";
            e.addTag("war_unit");
            e.addTag(String.format(Locale.ROOT, "warhome:%.2f,%.2f,%.2f,%.1f,%s", u.home.x, u.home.y, u.home.z, u.homeYaw, u.homeMode.replace(',', ';')));
        }
        u.homeMode = u.homeMode.replace(';', ',');
        UNITS.add(u);
        BY_ID.put(u.id, u);
        return u;
    }

    static boolean isOurs(Entity e) {
        return e instanceof Tank || e instanceof Humvee || e instanceof TroopTruck || e instanceof FighterJet || e instanceof Helicopter
                || e instanceof Howitzer || e instanceof Soldier;
    }

    static boolean hasPlayer(Entity e) {
        // Ethan, 15 Oct: he never drives; a passenger does not stop the crew, only a player at the controls would
        return e instanceof Machine m && m.getControllingPassenger() instanceof Player;
    }

    private static boolean isGround(Unit u) {
        return u.role == Role.TANK || u.role == Role.BIG_TANK || u.role == Role.TRANSPORT || u.role == Role.GUN_HUMVEE;
    }

    /** The big tank's crew: a driver, a gunner and 2 more at least (2 riflemen, 2 gunners) if seats are empty. */
    private static void crewBigTank(ServerLevel l, BigTank bt) {
        int[] seats = {BigTank.DRIVER, BigTank.GUNNER, BigTank.COMMANDER, BigTank.LOADER};
        Soldier.Kind[] kinds = {Soldier.Kind.RIFLEMAN, Soldier.Kind.GUNNER, Soldier.Kind.RIFLEMAN, Soldier.Kind.GUNNER};
        int n = 0;
        for (int i = 0; i < seats.length; i++) {
            if (!bt.seatIsFree(seats[i])) continue;
            Soldier s = Soldier.spawn(l, bt.position().add(0, BigTank.DECK_Y, 0), kinds[i], bt.blockPosition());
            if (s == null) continue;
            if (bt.takeSeat(s, seats[i])) n++; else s.discard();
        }
        if (n > 0) System.out.println("[war] the big tank's crew filled: " + n + " soldiers");
    }

    /** A jet gets a pilot in its seat (once: he stays with it). */
    private static void pilotFor(ServerLevel l, FighterJet j) {
        if (!j.getPassengers().isEmpty()) return;
        Soldier p = Soldier.spawn(l, j.position(), Soldier.Kind.PILOT, j.blockPosition(), Soldier.CAMO);
        if (p == null) return;
        p.aircrewHelmet();
        if (!p.startRiding(j)) p.discard();
    }

    // ------------------------------------------------------------------ the crater floor
    /**
     * Shells, trebuchet stones and bombs hitting the same spot again and again dug pits 40 deep at the city's gate and at
     * the tanks' places (tanks and soldiers fell in and never came out). While the war runs, no blast breaks a block more
     * than 5 under the city's floor inside its walls and ditch, or more than 4 under the column's top as the war first
     * found it outside (Humvees and trucks climb 4: 6-deep craters on the road held gun Humvees for minutes).
     */
    private static final Map<Long, Integer> COL_TOP = new HashMap<>();
    private static ServerLevel warLevel;
    /** Self-test / log: gate blocks the plan kept from blasts before the assault. */
    public static int gateKept;

    /** The gatehouse is barred until the plan's assault (see {@link #keepBelow}): true for its blocks while it is held. */
    static boolean gateHeld(BlockPos pos) {
        if (!running || warLevel == null || WarBuild.cityCentre == null || breached || !WarPlan.holdGate()) return false;
        BlockPos c = WarBuild.cityCentre;
        if (pos.getY() <= c.getY() || pos.getY() > c.getY() + 24) return false;
        Vec3 pc = portcullis();
        if (Math.abs(pos.getX() + 0.5 - pc.x) >= 24 || Math.abs(pos.getZ() + 0.5 - pc.z) >= 24) return false;
        double[] lc = local(false, Vec3.atCenterOf(pos));
        if (lc[0] >= -15.5 && lc[0] <= 15.5 && lc[1] >= 95 && lc[1] <= 108) { gateKept++; return true; }
        return false;
    }

    static boolean keepBelow(BlockPos pos) {
        if (!running || warLevel == null || WarBuild.cityCentre == null) return false;
        BlockPos c = WarBuild.cityCentre;
        // Ethan, 16 Oct 2026 (strategy; war runs plan 1 and 2: shells and bombs at the fighters by the gate opened it 25 s in,
        // before the line had even formed, so the plan never came to anything): the gate is barred and braced until the
        // plan's assault (WarPlan.holdGate): no blast opens it before then, from either side
        // (plan run 3: the gate held but the gatehouse round it was blown flat in 30 s anyway): the whole gatehouse, both
        // towers and the gate between them (x -14..14, z 96..106 in the city's frame); the wall either side still breaks
        // (only the AI's blasts: his own always break it, Shooting.keepGate; he may open it himself whenever he likes)
        double dx = pos.getX() - c.getX(), dz = pos.getZ() - c.getZ();
        if (dx * dx + dz * dz > 330 * 330) return false;
        int floor = c.getY();
        if (Math.abs(dx) <= 116 && Math.abs(dz) <= 116) return pos.getY() < floor - 5;
        long key = BlockPos.asLong(pos.getX(), 0, pos.getZ());
        Integer top = COL_TOP.get(key);
        if (top == null) {
            if (COL_TOP.size() > 200_000) COL_TOP.clear();
            top = warLevel.getHeight(Heightmap.Types.OCEAN_FLOOR, pos.getX(), pos.getZ()) - 1;
            COL_TOP.put(key, top);
        }
        return pos.getY() < Math.min(top, floor + 30) - 4;
    }

    // ------------------------------------------------------------------ roadworks
    /**
     * Worlds built before phase 11 have a road cleared 11 wide and 8 high, with lamp posts 5 from its middle: the big
     * tank (12 wide, 8 high) stopped at the first lamp post out of the base's gate, then at a wooded hill and a birch's
     * leaves hanging over the road at the lake. Once per server run, while the war is on, the road is cleared 15 wide
     * and 10 high above its gravel (the posts within 7 of its middle move out to 8, only where the ground there is near
     * the road's height; elsewhere the post just goes). A few rows a tick from the base's end, holding its own chunk.
     */
    private static boolean roadDone;
    private static int roadRow;
    public static int lampsMoved, roadBlocksCleared;
    private static void roadworks(ServerLevel l) {
        double zBase = local(false, base(-40, 1, -101))[1];
        int last = (int) Math.floor(zBase), first = 118;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (int n = 0; n < 6; n++) {
            int lz = last - roadRow;
            if (lz < first) {
                roadDone = true;
                System.out.println("[war] roadworks: the road is clear for the big tank (" + roadBlocksCleared + " blocks cleared, " + lampsMoved + " lamp posts moved)");
                return;
            }
            Vec3 c = city(0, 0, lz);
            BlockPos cp = BlockPos.containing(c.x, 0, c.z);
            boolean loaded = true;
            for (int lx = -8; lx <= 8 && loaded; lx += 16) { Vec3 w = city(lx, 0, lz); loaded = l.hasChunkAt(BlockPos.containing(w.x, 0, w.z)); }
            if (!loaded || !l.hasChunkAt(cp)) {
                l.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, new ChunkPos(cp.getX() >> 4, cp.getZ() >> 4), 2);
                return;
            }
            // the road's height: the highest of its 7 gravel columns (a crater in one never lowers it)
            int roadY = Integer.MIN_VALUE;
            for (int lx = -3; lx <= 3; lx++) { Vec3 w = city(lx, 0, lz); roadY = Math.max(roadY, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(w.x), Mth.floor(w.z)) - 1); }
            for (int side = -1; side <= 1; side += 2) for (int lx = 4; lx <= 7; lx++) {
                Vec3 w = city(side * lx, 0, lz);
                boolean post = false;
                for (int y = roadY + 1; y <= roadY + 7; y++) {
                    var b = l.getBlockState(mp.set(Mth.floor(w.x), y, Mth.floor(w.z))).getBlock();
                    if (b == net.minecraft.world.level.block.Blocks.COBBLESTONE_WALL || b == net.minecraft.world.level.block.Blocks.DARK_OAK_FENCE
                            || b == net.minecraft.world.level.block.Blocks.LANTERN) { l.setBlock(mp, air, 3); post = true; }
                }
                if (!post) continue;
                lampsMoved++;
                Vec3 o = city(side * 8, 0, lz);
                BlockPos op = BlockPos.containing(o.x, 0, o.z);
                int gy = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, op.getX(), op.getZ());
                if (Math.abs(gy - (roadY + 1)) > 2) continue;
                l.setBlock(op.atY(gy), net.minecraft.world.level.block.Blocks.COBBLESTONE_WALL.defaultBlockState(), 3);
                for (int k = 1; k <= 3; k++) l.setBlock(op.atY(gy + k), net.minecraft.world.level.block.Blocks.DARK_OAK_FENCE.defaultBlockState(), 3);
                l.setBlock(op.atY(gy + 4), net.minecraft.world.level.block.Blocks.LANTERN.defaultBlockState(), 3);
            }
            // 15 wide and 10 high clear above the gravel (hillsides, trees and leaves over the road)
            for (int lx = -7; lx <= 7; lx++) {
                Vec3 w = city(lx, 0, lz);
                for (int y = roadY + 1; y <= roadY + 10; y++) {
                    var st = l.getBlockState(mp.set(Mth.floor(w.x), y, Mth.floor(w.z)));
                    if (st.isAir() || !st.getFluidState().isEmpty()) continue;
                    l.setBlock(mp, air, 2);
                    roadBlocksCleared++;
                }
            }
            roadRow++;
        }
    }

    // ------------------------------------------------------------------ places
    /** The road's points from the base's gate to the staging point 61 out from the city's gate. */
    private static List<Vec3> road() {
        Vec3 a = base(-40, 1, -114), b = city(0, 1, 165);
        List<Vec3> out = new ArrayList<>();
        double d = hdist(a, b);
        int n = Math.max(1, (int) (d / 40));
        for (int i = 1; i <= n; i++) out.add(a.lerp(b, i / (double) n));
        return out;
    }

    /** Inside the base: from a machine's place to the main gate and out (local base points). */
    private static List<Vec3> baseExit(Vec3 home, boolean big) {
        double[] h = local(true, home);
        List<Vec3> out = new ArrayList<>();
        if (big) { out.add(base(h[0], 1, -96)); out.add(base(-40, 1, -114)); return out; }
        if (h[1] >= -43 && h[1] <= -4 && h[0] < -24) { out.add(base(h[0], 1, -44.5)); out.add(base(-22.5, 1, -44.5)); }   // the tank yard
        else if (h[1] >= 32 && h[1] <= 80 && h[0] < -24) { out.add(base(h[0], 1, 30)); out.add(base(-22.5, 1, 30)); }    // the motor pool
        else if (h[0] < -26 || h[0] > -19) out.add(base(-22.5, 1, h[1]));
        // phase 14 (T-E14, plan runs 1 and 2: trucks and tanks turning along the apron to the gate stuck 10 to 50 s on the
        // gate's east post, "bumping" with nothing ahead): the apron is open from z -95 to -91 between the posts (which stand
        // 2 into it, to -96) and the big tank's hangar (-90); along -93.5 a 3.6-wide truck's side was 0.3 into the post.
        // The middle of the open strip, -92.5, keeps 0.7 clear each side
        out.add(base(-22.5, 1, -92.5));
        out.add(base(-40, 1, -92.5));
        out.add(base(-40, 1, -114));
        return out;
    }

    private static void planRoute(Unit u) {
        u.route.clear();
        u.route.addAll(baseExit(u.home, u.role == Role.BIG_TANK));
        u.route.addAll(road());
        // Ethan, 16 Oct 2026 ("the big tank is so big that it gets in the way of other tanks"; fair runs 6: small tanks and
        // trucks stuck behind it at the road's end, its place, where they all turn off): its road ends 44 left of the others'
        if (u.role == Role.BIG_TANK && !u.route.isEmpty()) u.route.set(u.route.size() - 1, bigRoadEnd());
        u.wp = 0;
    }
    /** The big tank's own road end and place: left of the road, between the left two tank places (x -55 and -33, it is 14
     *  wide), its place in front of them and left of the infantry line (x -15 to 15), 50 from the gate. */
    static Vec3 bigRoadEnd() { return city(-44, 1, 185); }
    static Vec3 bigPlace() { return city(-44, 1, 136); }

    /** The city's gate: outside the ditch, and just inside the doors (city frame). */
    static Vec3 gateOut() { return city(0, 1, 118); }
    static Vec3 gateIn() { return city(0, 1, 88); }
    static Vec3 portcullis() { return city(0, 3.5, 105); }
    /** The keep's hall floor under the flag (the flag is on a tower on the roof, 33 up; the hall counts as the flag: {@link Flag#HALL}). */
    static Vec3 keepHall() {
        BlockPos f = War.flag();
        if (f == null) return WarBuild.world(false, 0.5, 1, 0.5);
        return new Vec3(f.getX() + 0.5, WarBuild.cityCentre.getY() + 1, f.getZ() + 0.5);
    }

    /** In front of the keep's door (the keep: x -20..19, z -90..-51 of the city, its door on the gate's side at z -51):
     *  the paratroopers' drop point. */
    /** Phase 11C: the k-th fast-rope spot of a drop, on the main street in front of the keep (12 apart). */
    public static Vec3 ropeSpot(int k) {
        BlockPos f = War.flag();
        double fx = f == null ? 0 : Math.floor(local(false, Vec3.atCenterOf(f))[0]);
        // 12 apart from 9 in front of the door (20 apart from 11 in fair runs 1-2: the men reached the door one group at a time)
        return city(fx, 1, -42 + 12 * k);
    }

    static Vec3 keepDoor() {
        BlockPos f = War.flag();
        if (f == null) return city(0, 1, -45);
        double[] lf = local(false, Vec3.atCenterOf(f));
        return city(Math.floor(lf[0]), 1, -45);
    }

    private static Vec3 tankSlot(int k) { return city(-55 + 22 * (k % 6), 1, 159 + 8 * (k / 6)); }
    static Vec3 lineSpot(int k) { return city(-15 + 3.3 * (k % 10), 1, 140 + 3 * (k / 10)); }

    // ------------------------------------------------------------------ the war, one unit
    private static void warStep(ServerLevel l, Unit u, int i, long now) {
        if (now < u.departAt) return;
        boolean think = (now + i) % 10 == 0;
        switch (u.role) {
            case BIG_TANK -> bigTank(l, u, (BigTank) u.e, now, think);
            case TANK, BAY_TANK -> tank(l, u, (Tank) u.e, now, think);
            case TRANSPORT -> transport(l, u, (Transport) u.e, now, think);
            case GUN_HUMVEE -> gunHumvee(l, u, (Humvee) u.e, now, think);
            case JET -> jet(l, u, (FighterJet) u.e, now);
            case HELI -> { if (think) heli(l, u, (Helicopter) u.e, now); }
            case TROOP, SNIPER -> { if ((now + i) % 20 == 0) soldier(l, u, (Soldier) u.e, now); }
            case PILOT -> { if ((now + i) % 40 == 0) walkHome(u, (Soldier) u.e); }
            case POST, HOWITZER -> {}
        }
        if ((isGround(u) || u.role == Role.BAY_TANK) && u.e instanceof Machine gm) {
            Vec3 p = gm.position();
            if (u.odoLast != null) { double d = p.subtract(u.odoLast).horizontalDistance(); if (d > 0.04 && d < 1.5) u.odo += d; }
            u.odoLast = p;
            keepMoving(l, u, gm, now);
        }
    }

    // ---- Ethan, 15 Oct 2026: "all vehicles at the compound should always be moving out during war and never ever
    // stationary". A ground machine that has moved under 1.5 blocks in the last 1.5 s while the war runs (waiting at its
    // place, boxed in at the motor pool, a tank aiming) is sent on a short drive of its own (10 to 20 blocks, toward its
    // next route point or its place, otherwise round it); the unit's own orders go on underneath and fire when it points
    // right. A big tank that still has a small tank to launch from its bay stands for the ramp first.
    private static void keepMoving(ServerLevel l, Unit u, Machine m, long now) {
        if (hasPlayer(m) || m.getVehicle() != null || u.done || !m.isAlive() || m.isRemoved()) { u.kmPos = null; u.roamUntil = 0; return; }
        // a troop carrier on its last stretch to its stop drives there (it gets its squad out within 10 s at the most)
        if (u.role == Role.TRANSPORT && u.stage == 1) { u.kmPos = null; u.roamUntil = 0; return; }
        if (bigTankHolds(m)) { u.kmPos = null; u.roamUntil = 0; return; }
        if (now < u.roamUntil) {
            Vec3 d = u.roamTo.subtract(m.position());
            double dist = d.horizontalDistance();
            boolean blocked = now - u.roamAt >= 50 && m.position().distanceTo(u.roamFrom) < 2.0;
            if (dist < 3 || blocked) {
                if (blocked) u.roamFlip = !u.roamFlip;
                u.roamFails = blocked ? u.roamFails + 1 : 0;
                u.roamUntil = 0; u.kmPos = m.position(); u.kmAt = now;
                // phase 14: three roams in a row that got nowhere (a Humvee sat 3 minutes in a shell crater at 433,59,-461): out of it
                if (u.roamFails >= 3 && m.getVehicle() == null) {
                    Vec3 a = u.stage == 0 && u.wp < u.route.size() ? u.route.get(u.wp) : u.slot != null ? u.slot : u.home;
                    boolean hopped = hopAround(l, u, m, a, 900) || hopFar(l, u, m, a.subtract(m.position()), Math.max(8, hdist(a, m.position())), 900);
                    if (hopped) { u.roamFails = 0; u.kmPos = m.position(); }
                    if (roamStuckLogs++ < 30) System.out.println("[war] keep moving: " + u.role + " at " + m.blockPosition().toShortString() + " got nowhere 3 times (stage " + u.stage
                            + ", bumping " + m.horizontalCollision + ", on the ground " + m.onGround() + ", in water " + m.isInWater() + "), " + (hopped ? "hopped to " + m.blockPosition().toShortString() : "no free spot to hop to"));
                }
                return;
            }
            if (u.roamShuffle) { m.autopilot(u.roamYaw, u.roamBack ? -0.7f : 0.7f); roamTicks++; return; }
            float yaw = yawTo(d);
            if (dist > 10) yaw = avoidWater(l, u, m, yaw, now);
            m.autopilot(yaw, 0.6f);
            roamTicks++;
            return;
        }
        if (u.kmPos == null || m.position().distanceTo(u.kmPos) >= 1.5) { u.kmPos = m.position(); u.kmAt = now; return; }
        if (now - u.kmAt < 30) return;
        // phase 14 (T-E14, war run 6: the 28-block big tank at its firing place among the craters and parked machines got
        // nowhere on its random drives and stood a whole minute): at its place it shuffles 8 blocks forward and back along its
        // own length, still facing the gate (blocked one way, the next drive goes the other way)
        if (m instanceof BigTank && u.stage >= 1) {
            u.roamShuffle = true;
            u.roamBack = !u.roamBack;
            u.roamYaw = m.getYRot();
            u.roamFrom = m.position();
            u.roamTo = m.position().add(Vec3.directionFromRotation(0, m.getYRot()).scale(u.roamBack ? -8 : 8));
            u.roamAt = now;
            u.roamUntil = now + 100;
            roams++;
            if (roams <= 60) System.out.println("[war] keep moving: BIG_TANK at " + m.blockPosition().toShortString() + " shuffles 8 " + (u.roamBack ? "back" : "forward"));
            return;
        }
        u.roamShuffle = false;
        Vec3 anchor = u.stage == 0 && u.wp < u.route.size() ? u.route.get(u.wp) : u.slot != null ? u.slot : War.flag() != null ? Vec3.atCenterOf(War.flag()) : u.home;
        // phase 14 (T-E14, war run 2: a truck queued at the base's gate, its route point 6 away, was sent off in a random
        // direction, back into the base, and was still beside the command centre a minute into the war): on its way out
        // a machine near its route point roams toward the point after it, never back
        if (u.stage == 0 && u.wp + 1 < u.route.size() && hdist(anchor, m.position()) <= 14) anchor = u.route.get(u.wp + 1);
        Vec3 toA = anchor.subtract(m.position());
        double len = 10 + rnd.nextInt(11);
        float yaw;
        if (u.stage == 0 && nearBase(m.position())) yaw = yawTo(toA) + (u.roamFlip ? -1 : 1) * rnd.nextInt(20);   // in the base's lanes: on toward the gate
        else if (flat(toA).length() > 14) yaw = yawTo(toA) + (u.roamFlip ? -1 : 1) * (15 + rnd.nextInt(55));
        else if (u.stage == 0 || nearBase(m.position())) yaw = yawTo(toA) + (u.roamFlip ? -1 : 1) * rnd.nextInt(30);   // inside the base: on, not round
        else yaw = rnd.nextInt(360);
        // phase 14 (T-E14, war run 3: a truck behind the line rolled back into the same blast crater for 3 minutes): a roam
        // never goes where the ground is 3+ below the machine (a hole) or into deep water; up to 6 headings are tried
        Vec3 to = null;
        // phase 14 (T-E14, plan runs 1-3: on the apron by the base's main gate the random drives sent trucks to the line of
        // the gate's posts, and one beside the east post could only push into it, a minute and more): on the apron (the strip
        // between the hangar and the wall) a machine on its way out drives to the middle of the strip, then the gate, straight
        double[] lb = local(true, m.position());
        if (u.stage == 0 && inBaseWalls(m.position()) && lb[1] < -86) {
            if (lb[1] < -94 && Math.abs(lb[0] + 40) > 7) to = base(Mth.clamp(lb[0], -60, -20), 1, -92.5);   // beside a post: out to the lane first
            else to = anchor;
        }
        for (int k = 0; k < 6 && to == null; k++) {
            float y2 = k == 0 ? yaw : k % 2 == 1 ? yaw + 45f * ((k + 1) / 2) : yaw - 45f * (k / 2);
            double r2 = (y2 + 90) * Mth.DEG_TO_RAD;
            Vec3 c = m.position().add(Math.cos(r2) * len, 0, Math.sin(r2) * len);
            double g = ground(l, c.x, c.z);
            // (fair run 6 seed 3: a truck roamed into a marsh pond a block deep and sat there from 2 to 5 minutes: no water at all)
            if (!Double.isNaN(g) && g >= m.getY() - 2 && !wetTop(l, c.x, c.z) && !towardCity(c, anchor)) to = c;
        }
        if (to == null) {
            double rad = (yaw + 90) * Mth.DEG_TO_RAD;
            to = m.position().add(Math.cos(rad) * len, 0, Math.sin(rad) * len);
            if (towardCity(to, anchor)) to = m.position().add(flat(toA).normalize().scale(len));   // in the ditch or the city: out, toward its place
        }
        u.roamFrom = m.position();
        u.roamTo = to;
        u.roamAt = now;
        u.roamUntil = now + 100;
        roams++;
        if (roams <= 60) System.out.println("[war] keep moving: " + u.role + " at " + m.blockPosition().toShortString() + " was still, drives on to " + BlockPos.containing(u.roamTo).toShortString() + " (stage " + u.stage + ")");
    }
    /**
     * Phase 14 (war runs 9 to 11: random drives a few blocks downhill at a time took trucks and Humvees into the ditch
     * and through the broken gate): a drive's end in the ditch or the city (city frame: inside 128 of the wall's line)
     * when the machine's own place is outside it.
     */
    static boolean towardCity(Vec3 c, Vec3 anchor) {
        if (WarBuild.cityCentre == null) return false;
        double[] lc = local(false, c);
        if (Math.abs(lc[0]) > 130 || Math.abs(lc[1]) > 130) return false;
        double[] la = local(false, anchor);
        return !(Math.abs(la[0]) <= 130 && Math.abs(la[1]) <= 130);
    }

    /** The big tank stands (keepMoving leaves it): no driver at the controls, or a small tank still in its bay near the city (the ramp). */
    static boolean bigTankHolds(Machine m) {
        return m instanceof BigTank bt && (bt.aiDriver() == null || (bt.docked(0) != null || bt.docked(1) != null) && hdist(bt.position(), gateOut()) < 150);
    }

    /** Self-test / log: roam drives started, ticks spent roaming. */
    public static int roams, roamTicks, roamStuckLogs;

    /** Self-test (T-E14, phase 11F): one army ground machine of the war as it is now. */
    public record GroundSample(UUID id, String role, Vec3 pos, boolean alive, boolean departed, boolean inBase, boolean water, boolean inWall,
                               boolean player, boolean docked, boolean done, int stage, double odo) {}

    /** Self-test (T-E15): blocks the war's machine has driven in all (see Unit.odo), -1 if not one of the war's. */
    public static double odometer(Entity e) {
        for (Unit u : UNITS) if (u.e == e) return u.odo;
        return -1;
    }

    /** Self-test (T-E14): every army ground machine (tanks, bay tanks, the big tank, Humvees, trucks) now. Server thread. */
    public static List<GroundSample> groundSamples(ServerLevel l) {
        List<GroundSample> out = new ArrayList<>();
        long now = l.getGameTime();
        for (Unit u : UNITS) {
            if (!(isGround(u) || u.role == Role.BAY_TANK) || u.e == null) continue;
            Entity e = u.e;
            boolean alive = u.alive();
            Vec3 p = e.position();
            double[] lb = WarBuild.baseCentre == null ? new double[]{999, 999} : local(true, p);
            boolean inBase = Math.abs(lb[0]) < BaseBuilder.HX && Math.abs(lb[1]) < BaseBuilder.HZ;
            boolean wall = alive && e.getVehicle() == null && !l.noBlockCollision(e, e.getBoundingBox().deflate(0.35));
            out.add(new GroundSample(u.id, u.role.name(), p, alive, now >= u.departAt, inBase, alive && e.isInWater(), wall,
                    alive && hasPlayer(e), e.getVehicle() != null, u.done || alive && e instanceof Machine m && bigTankHolds(m), u.stage, u.odo));
        }
        return out;
    }

    // ---- driving
    /** Steers a ground machine along its route and to a point; true when there. Backs up 8 and turns 30 when stuck for 4 s. */
    private static boolean driveTo(Unit u, Machine m, Vec3 p, double tol, float thr, long now) {
        if (hasPlayer(m)) return false;
        Vec3 d = p.subtract(m.position());
        double dist = d.horizontalDistance();
        boolean gap = u.lastDrive < 0 || now - u.lastDrive > 40;
        u.lastDrive = now;
        // there: the stuck clock starts again (phase 11B: a tank that sat at its place for two minutes and then had to move
        // on a little was counted as stuck for all that time)
        if (dist < tol) { m.autopilot(m.getYRot(), 0f); u.stuckSince = -1; u.progTarget = p; u.progBest = dist; u.progAt = now; return true; }
        if (now < u.backUntil) { m.autopilot(u.backYaw, -1f); return false; }
        // progress toward this point (the honest "stuck" clock: waiting behind others and backing up count as no progress;
        // a pause in driving, when the unit was doing something else, does not)
        if (gap || u.progTarget == null || u.progTarget.distanceToSqr(p) > 1) { u.progTarget = p; u.progBest = dist; u.progAt = now; }
        else if (dist < u.progBest - 1) { u.progBest = dist; u.progAt = now; }
        int noProg = (int) (now - u.progAt);
        if (noProg > u.maxStuckTicks) {
            u.maxStuckTicks = noProg;
            if (noProg > maxStuckTicks) { maxStuckTicks = noProg; maxStuckRole = u.role.name().toLowerCase(Locale.ROOT) + " at " + m.blockPosition().toShortString(); }
            if (u.role == Role.BIG_TANK) bigTankMaxStuck = Math.max(bigTankMaxStuck, noProg);
        }
        if (noProg < 40) u.stuckLogged = false;
        else if (noProg >= 200 && !u.stuckLogged && (u.role == Role.BIG_TANK || u.role == Role.TANK || stuckDetail++ < 24)) {
            // phase 11D: what is round a stuck tank (in front within 9: soldiers on foot, city fighters, other machines)
            u.stuckLogged = true;
            Vec3 f = flat(d).normalize();
            Map<String, Integer> near = new TreeMap<>();
            for (Entity e : m.level().getEntities(m, m.getBoundingBox().inflate(9, 3, 9), x -> x.isAlive() && !(x instanceof net.minecraft.world.entity.projectile.Projectile))) {
                double ahead = (e.getX() - m.getX()) * f.x + (e.getZ() - m.getZ()) * f.z;
                near.merge((ahead > 0 ? "ahead " : "behind ") + e.getType().toShortString() + (e.getVehicle() != null ? " (riding)" : ""), 1, Integer::sum);
            }
            System.out.println("[war] stuck: " + u.role + " at " + m.blockPosition().toShortString() + " for 10 s, going to " + BlockPos.containing(p).toShortString()
                    + " (" + (int) dist + " away), round it within 9: " + near + ", the block ahead " + m.level().getBlockState(BlockPos.containing(m.position().add(f.scale(m.getBbWidth() / 2 + 1)).add(0, 1, 0))).getBlock().getDescriptionId()
                    + ", at its feet ahead " + m.level().getBlockState(BlockPos.containing(m.position().add(f.scale(m.getBbWidth() / 2 + 1)).add(0, 0.2, 0))).getBlock().getDescriptionId()
                    + ", bumping " + m.horizontalCollision + ", facing off by " + Math.round(Mth.wrapDegrees(m.getYRot() - yawTo(d))) + ", departs in " + (u.departAt - now) / 20 + " s, backing " + (now < u.backUntil));
        }
        if (noProg >= 200 && noProg % 200 == 0)
            System.out.println("[war] stuck: " + u.role + " at " + m.blockPosition().toShortString() + " for " + noProg / 20 + " s, going to " + BlockPos.containing(p).toShortString()
                    + " (" + (int) dist + " away, route point " + u.wp + "/" + u.route.size() + "), blocked " + (u.blockedSince >= 0) + ", stage " + u.stage);
        float yaw = yawTo(d);
        if (dist > 10) yaw = avoidWater((ServerLevel) m.level(), u, m, yaw, now);
        // the last resort (no unit sits stuck forever): 30 s without getting closer, it hops a few blocks on toward the
        // point, to the first free spot with ground under it (then 10 s more before the next hop); from 35 s (nothing
        // near was free: water, a cliff) a longer hop, up to 30 blocks on, onto dry ground
        // (phase 11B: the far hop from 35 s, and at 40 s, when nothing on toward the point is free (a tank among the city's
        // houses was stuck 50 s), any free dry spot round it within 12, nearest to the point first)
        // (phase 14: a machine down in a blast crater, the point 3+ blocks above it, hops from 15 s, not 30: the war's craters
        // by the city's gate held trucks and Humvees 30 s at the bottom)
        int hopAt = p.y - m.getY() >= 3 ? 300 : 600;
        if (noProg >= hopAt && noProg % 100 == 0 && m.getVehicle() == null
                && (hop((ServerLevel) m.level(), u, m, d, dist, noProg) || noProg >= hopAt + 100 && hopFar((ServerLevel) m.level(), u, m, d, dist, noProg)
                    || noProg >= hopAt + 200 && hopAround((ServerLevel) m.level(), u, m, p, noProg))) { u.progAt = now - hopAt + 200; return false; }
        float t = dist < 12 ? Math.min(thr, 0.45f) : thr;
        boolean blocked = blockedAhead(u, m, now);
        if (blocked) t = 0f;
        m.autopilot(yaw, t);
        // progress check every 20 ticks: under 1 block in 4 s while trying to drive = stuck
        if (now - u.checkAt >= 20) {
            if (u.checkPos != null && t > 0) {
                if (u.checkPos.distanceTo(m.position()) > 1.0) { u.stuckSince = -1; u.checkPos = m.position(); }
                else {
                    if (u.stuckSince < 0) u.stuckSince = now - 20;
                    int s = (int) (now - u.stuckSince);
                    if (s >= 80) {
                        double back = m instanceof BigTank ? 0.15 : m instanceof Tank ? 0.21 : 0.4;
                        u.backUntil = now + (long) Math.min(80, 8 / back);
                        u.backYaw = m.getYRot() + (rnd.nextBoolean() ? 30f : -30f);
                        u.stuckSince = now;
                        u.checkPos = m.position();
                    }
                }
            } else { u.checkPos = m.position(); u.stuckSince = -1; }
            u.checkAt = now;
        }
        return false;
    }

    public static int hops;
    /** Phase 14: what is round a stuck truck or Humvee, logged for the first 24 of a war (transports stuck at the motor pool). */
    private static int stuckDetail;
    private static boolean hop(ServerLevel l, Unit u, Machine m, Vec3 d, double dist, int noProg) {
        Vec3 f = new Vec3(d.x, 0, d.z).normalize(), side = new Vec3(-f.z, 0, f.x);
        double step = Math.min(dist - 1, m instanceof BigTank ? 9 : 5);
        if (step < 1) return false;
        AABB box = m.getBoundingBox();
        for (double[] c : new double[][]{{step, 0}, {step, 3}, {step, -3}, {step / 2, 0}, {step, 6}, {step, -6}, {step + 5, 0}}) {
            Vec3 a = m.position().add(f.scale(c[0])).add(side.scale(c[1]));
            for (int dy = 7; dy >= -5; dy--) {   // up to 7 up: out of a crater
                Vec3 to = new Vec3(a.x, Math.floor(m.getY()) + dy, a.z);
                AABB b = box.move(to.subtract(m.position()));
                if (!l.hasChunkAt(BlockPos.containing(to)) || !l.noCollision(m, b) || l.noCollision(m, b.move(0, -0.25, 0))) continue;
                if (!l.getFluidState(BlockPos.containing(to)).isEmpty() || onARoof(m, to.y)) continue;
                System.out.println("[war] hop: " + u.role + " stuck " + (noProg / 20) + " s at " + m.blockPosition().toShortString() + ", moved to " + BlockPos.containing(to).toShortString());
                m.snapTo(to.x, to.y, to.z, yawTo(d), 0f);
                m.setDeltaMovement(Vec3.ZERO);
                hops++;
                return true;
            }
        }
        return false;
    }

    /** The far hop: on toward the point, 6 to 30 blocks, onto dry ground (the top block there not water or lava). */
    private static boolean hopFar(ServerLevel l, Unit u, Machine m, Vec3 d, double dist, int noProg) {
        Vec3 f = new Vec3(d.x, 0, d.z).normalize(), side = new Vec3(-f.z, 0, f.x);
        AABB box = m.getBoundingBox();
        for (double k = 6; k <= Math.min(30, dist - 1); k += 3) {
            for (double sd : new double[]{0, 4, -4, 8, -8}) {
                Vec3 a = m.position().add(f.scale(k)).add(side.scale(sd));
                BlockPos c = BlockPos.containing(a.x, 0, a.z);
                if (!l.hasChunkAt(c)) continue;
                int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ());
                BlockPos under = new BlockPos(c.getX(), top - 1, c.getZ());
                if (!l.getFluidState(under).isEmpty() || Math.abs(top - m.getY()) > 12 || onARoof(m, top)) continue;
                Vec3 to = new Vec3(a.x, top, a.z);
                AABB b = box.move(to.subtract(m.position()));
                if (!l.noCollision(m, b)) continue;
                System.out.println("[war] far hop: " + u.role + " stuck " + (noProg / 20) + " s at " + m.blockPosition().toShortString() + ", moved to " + BlockPos.containing(to).toShortString());
                m.snapTo(to.x, to.y, to.z, yawTo(d), 0f);
                m.setDeltaMovement(Vec3.ZERO);
                hops++;
                farHops++;
                return true;
            }
        }
        return false;
    }
    /** The last resort at 40 s: any free spot on dry ground 3 to 12 blocks round the machine (16 ways), the one nearest to
     *  the point first, no more than 6 up or down. */
    private static boolean hopAround(ServerLevel l, Unit u, Machine m, Vec3 p, int noProg) {
        AABB box = m.getBoundingBox();
        List<Vec3> spots = new ArrayList<>();
        for (int r = 3; r <= 12; r += 3)
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8;
                spots.add(m.position().add(Math.cos(a) * r, 0, Math.sin(a) * r));
            }
        spots.sort(Comparator.comparingDouble(v -> v.distanceToSqr(p.x, v.y, p.z)));
        for (Vec3 a : spots) {
            BlockPos c = BlockPos.containing(a.x, 0, a.z);
            if (!l.hasChunkAt(c)) continue;
            int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ());
            if (!l.getFluidState(new BlockPos(c.getX(), top - 1, c.getZ())).isEmpty() || top - m.getY() > (p.y - m.getY() >= 3 ? 12 : 6) || m.getY() - top > 6 || onARoof(m, top)) continue;
            Vec3 to = new Vec3(a.x, top, a.z);
            if (!l.noCollision(m, box.move(to.subtract(m.position())))) continue;
            System.out.println("[war] side hop: " + u.role + " stuck " + (noProg / 20) + " s at " + m.blockPosition().toShortString() + ", moved to " + BlockPos.containing(to).toShortString());
            m.snapTo(to.x, to.y, to.z, yawTo(p.subtract(to)), 0f);
            m.setDeltaMovement(Vec3.ZERO);
            hops++;
            sideHops++;
            return true;
        }
        return false;
    }
    public static int farHops, waterTurns, routeSkips, sideHops;
    public static volatile String maxStuckRole = "";

    /** Deep water (2 or more blocks) at x, z: the top block there and the one under it are water. */
    /** Water at the surface, any depth. */
    static boolean wetTop(ServerLevel l, double x, double z) {
        BlockPos c = BlockPos.containing(x, 0, z);
        if (!l.hasChunkAt(c)) return false;
        int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING, c.getX(), c.getZ());
        return !l.getFluidState(new BlockPos(c.getX(), top - 1, c.getZ())).isEmpty();
    }

    static boolean deepWater(ServerLevel l, double x, double z) {
        BlockPos c = BlockPos.containing(x, 0, z);
        if (!l.hasChunkAt(c)) return false;
        int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING, c.getX(), c.getZ());
        BlockPos w = new BlockPos(c.getX(), top - 1, c.getZ());
        return !l.getFluidState(w).isEmpty() && !l.getFluidState(w.below()).isEmpty();
    }

    private static boolean wetAhead(ServerLevel l, Machine m, float yaw) {
        Vec3 f = Vec3.directionFromRotation(0, yaw);
        for (int k = 4; k <= 12; k += 4) if (deepWater(l, m.getX() + f.x * k, m.getZ() + f.z * k)) return true;
        return false;
    }

    /**
     * Phase 11B: ground machines steer round deep water. Every 10 ticks it looks 4, 8 and 12 blocks ahead on the way to
     * its point; if any is deep water it turns 15, 30 ... 90 degrees (the side that worked last time first) to the first
     * dry heading. Already in the water, or no dry heading: straight on (the stuck rule and the hops sort it out).
     */
    private static float avoidWater(ServerLevel l, Unit u, Machine m, float yaw, long now) {
        if (now - u.waterAt >= 10 || u.waterAt < 0) {
            u.waterAt = now;
            float was = u.waterOff;
            u.waterOff = 0;
            if (!m.isInWater() && wetAhead(l, m, yaw)) {
                int first = was < 0 ? -1 : 1;
                search:
                for (int k = 1; k <= 6; k++) for (int sg : new int[]{first, -first}) {
                    float o = sg * 15f * k;
                    if (!wetAhead(l, m, yaw + o)) { u.waterOff = o; break search; }
                }
                if (u.waterOff != 0 && was == 0) waterTurns++;
            }
        }
        return yaw + u.waterOff;
    }

    /** Another machine of ours close ahead: wait (but not for more than 6 s: then push on, the stuck rule sorts it out). */
    private static boolean blockedAhead(Unit u, Machine m, long now) {
        if ((now + u.idx) % 4 != 0) return u.blockedSince >= 0 && now - u.blockedSince < 120;
        Vec3 f = Vec3.directionFromRotation(0, m.getYRot());
        double reach = m instanceof BigTank ? 22 : 11;
        boolean b = false;
        for (Unit o : UNITS) {
            if (o == u || !o.alive() || !(o.e instanceof Machine om) || o.e.getVehicle() != null || o.role == Role.JET || o.role == Role.HELI || o.role == Role.HOWITZER) continue;
            Vec3 d = om.position().subtract(m.position());
            double hd = d.horizontalDistance();
            double r = reach + (om instanceof BigTank ? 8 : 0);
            if (hd > r || Math.abs(d.y) > 6 || hd < 0.1) continue;
            if ((d.x * f.x + d.z * f.z) / hd > 0.82) { b = true; break; }
        }
        if (b) { if (u.blockedSince < 0) u.blockedSince = now; }
        else u.blockedSince = -1;
        return b && now - u.blockedSince < 120;
    }

    /** Phase 14: machines sent to the foot of the base's road from under its cliff (this war). */
    public static int roadFeet;

    /** Within 40 of the base's walls (base frame). */
    /** Phase 14 (war run 5: a truck stuck at the barracks' corner hopped 6 up onto its roof and sat there the rest of the
     *  war, T-E14): inside the base's walls the yard is flat, so a hop never lands more than 2 above the machine (a roof). */
    private static boolean onARoof(Entity m, double toY) {
        if (WarBuild.baseCentre == null || toY - m.getY() <= 2) return false;
        double[] lb = local(true, m.position());
        return Math.abs(lb[0]) < BaseBuilder.HX + 2 && Math.abs(lb[1]) < BaseBuilder.HZ + 2;
    }

    private static boolean nearBase(Vec3 p) {
        if (WarBuild.baseCentre == null) return false;
        double[] lb = local(true, p);
        return Math.abs(lb[0]) < BaseBuilder.HX + 40 && Math.abs(lb[1]) < BaseBuilder.HZ + 40;
    }

    /** Phase 14: the first point down the road from the base's gate where the ground is no higher than y + 2 (the road is
     *  the one way up the base's slope). */
    private static Vec3 roadFoot(ServerLevel l, double y) {
        Vec3 a = base(-40, 1, -114), b = city(0, 1, 165);
        double d = hdist(a, b);
        for (double k = 0; k <= Math.min(d, 120); k += 4) {
            Vec3 q = a.lerp(b, k / d);
            double g = ground(l, q.x, q.z);
            if (!Double.isNaN(g) && g <= y + 2) return new Vec3(q.x, g, q.z);
        }
        return null;
    }

    /** Along the route; true when its end is reached. */
    private static boolean followRoute(Unit u, Machine m, float thr, long now) {
        while (u.wp < u.route.size()) {
            Vec3 p = u.route.get(u.wp);
            double tol = u.wp == u.route.size() - 1 ? 4 : m instanceof BigTank ? 6 : 4;
            // phase 14 (Ethan's game, 15 Oct: a Humvee going home drove under the base's gate point, 29 blocks below it,
            // counted it as reached and then sat under the base's cliff trying to climb to its yard): near the base, a point
            // 6+ blocks above the machine is not reached; the machine goes to the foot of the road first and drives up it
            boolean below = p.y - m.getY() > 6 && nearBase(p);
            if (hdist(m.position(), p) < tol && !below) { u.wp++; continue; }
            if (below && hdist(m.position(), p) < 40 && m.level() instanceof ServerLevel sl) {
                Vec3 foot = roadFoot(sl, m.getY());
                if (foot != null && hdist(m.position(), foot) > 5) {
                    if (u.footLogged != u.wp) { u.footLogged = u.wp; roadFeet++;
                        System.out.println("[war] route: " + u.role + " at " + m.blockPosition().toShortString() + " is " + (int) (p.y - m.getY()) + " below its next point: to the foot of the road at " + BlockPos.containing(foot).toShortString()); }
                    driveTo(u, m, foot, 4, thr, now);
                    return false;
                }
            }
            // phase 11B: far off the route's height (fallen off the base's edge) and already nearer a later point than
            // this one is: skip on to it (a Humvee that fell 29 blocks off the base kept trying to climb back to its yard).
            // (Skipping when merely stuck was tried and dropped: inside the base it cut corners into the walls.)
            boolean stuck = false;
            if (Math.abs(p.y - m.getY()) > 12 && u.wp + 1 < u.route.size()) {
                int skip = -1;
                for (int j = u.wp + 1; j < Math.min(u.route.size(), u.wp + 5); j++)
                    if (hdist(m.position(), u.route.get(j)) < hdist(p, u.route.get(j))) skip = j;
                if (skip > 0) {
                    System.out.println("[war] route: " + u.role + " at " + m.blockPosition().toShortString() + " skips to route point " + skip + "/" + u.route.size()
                            + " (" + (stuck ? "stuck " + (now - u.progAt) / 20 + " s" : (int) Math.abs(p.y - m.getY()) + " blocks off the point's height") + ")");
                    u.wp = skip;
                    routeSkips++;
                    continue;
                }
            }
            // phase 14 (T-E14, war run 9: a troop transport pushed out of its lane at the motor pool kept driving back to its
            // first route point, into the barracks and the parked trucks, and was still inside the base after a minute): on
            // its way out, inside the base's walls, 5 s without getting closer (not just waiting behind others), it works
            // out a way round the buildings to the furthest of its next route points it can reach, and drives that
            // (war run 10: the clock was read before its first drive, "no closer for 12551 s", and every machine detoured at
            // once: only the clock of this same point, with no gap in driving, counts)
            if (u.stage == 0 && u.progTarget != null && u.progTarget.distanceToSqr(p) <= 1 && u.lastDrive >= 0 && now - u.lastDrive <= 40
                    && now - u.progAt >= 100 && now >= u.detourAt && u.blockedSince < 0 && inBaseWalls(m.position())
                    && m.level() instanceof ServerLevel sl && baseFree != null) {
                u.detourAt = now + 200;
                // phase 14 (T-E14, plan run 1: a gun Humvee and a troop truck side by side at the base's gate pushed into each
                // other for 50 s, both working out the same way round again and again): wedged against another of ours, the
                // later of the two backs off 2 s and lets the other go first
                Unit jam = null;
                for (Unit o : UNITS)
                    if (o != u && o.idx < u.idx && o.alive() && o.e instanceof Machine om && o.e.getVehicle() == null && o.role != Role.JET && o.role != Role.HELI
                            && o.role != Role.HOWITZER && hdist(om.position(), m.position()) < 5.5 && Math.abs(om.getY() - m.getY()) < 3) { jam = o; break; }
                if (jam != null) {
                    u.backUntil = now + 40;
                    u.backYaw = m.getYRot();
                    baseYields++;
                    System.out.println("[war] route: " + u.role + " at " + m.blockPosition().toShortString() + " wedged against " + jam.role + " in the base: backs off 2 s, lets it go first");
                    continue;
                }
                if (baseDetour(sl, u, m)) continue;
            }
            driveTo(u, m, p, tol, thr, now);
            return false;
        }
        return true;
    }

    static boolean inBaseWalls(Vec3 p) {
        if (WarBuild.baseCentre == null) return false;
        double[] lb = local(true, p);
        return Math.abs(lb[0]) < BaseBuilder.HX - 2 && Math.abs(lb[1]) < BaseBuilder.HZ - 2;
    }

    /** Self-test / log: ways round the base's buildings worked out. */
    public static int detours;
    /** Self-test / log: men who climbed a sheer face up to their high ground. */
    public static int highClimbs;
    /** Self-test / log: machines that backed off in the base for another wedged against them. */
    public static int baseYields;
    /** The base's floor, cell by cell (base frame): true where a machine's wheels can be (nothing solid 0 or 1 above the floor). */
    private static boolean[] baseFree;
    private static int[] baseSum;
    /** The map being read now (a few rows a tick, so no tick pays for the whole floor; war run 10: 5 to 7 ms at once). */
    private static boolean[] baseFreeNext;
    private static int baseFreeRow;
    private static long baseFreeAt = -1;
    private static final int DH = BaseBuilder.HX - 3, DV = BaseBuilder.HZ - 3, DW = 2 * DH + 1, DD = 2 * DV + 1;
    /** The search's work arrays, made once (war run 11: one detour 5 ms, the arrays new each time). */
    private static final int[] D_TARGET = new int[DW * DD], D_PARENT = new int[DW * DD], D_QUEUE = new int[DW * DD];

    /**
     * Phase 14: a way through the base for a machine on its way out (a search over the base's floor, cell by cell, keeping
     * half the machine's width clear of anything solid), from where it is to the furthest of its next 5 route points it can
     * reach; the way is cut to a few straight legs and put into its route in place of the points it no longer needs. False
     * when there is nothing better than driving straight on (or no way at all). The floor map comes from baseFloorTick.
     */
    private static boolean baseDetour(ServerLevel l, Unit u, Machine m) {
        long t0 = System.nanoTime();
        try {
            long now = l.getGameTime();
            // blocked cells counted (summed area table), so "is this square clear" is one look
            int[] sum = baseSum;
            int r = Math.max(1, (int) Math.ceil(m.getBbWidth() / 2 - 0.3));
            double[] sl = local(true, m.position());
            int si = (int) Math.round(sl[0]) + DH, sk = (int) Math.round(sl[1]) + DV;
            if (si < 0 || sk < 0 || si >= DW || sk >= DD) return false;
            // the targets: round each of the next route points inside the walls (within 2), the furthest point wins
            int[] target = D_TARGET;
            Arrays.fill(target, -1);
            for (int j = u.wp; j < Math.min(u.route.size(), u.wp + 5); j++) {
                double[] tl = local(true, u.route.get(j));
                int ti = (int) Math.round(tl[0]) + DH, tk = (int) Math.round(tl[1]) + DV;
                for (int a = ti - 2; a <= ti + 2; a++) for (int b = tk - 2; b <= tk + 2; b++)
                    if (a >= 0 && b >= 0 && a < DW && b < DD) target[a * DD + b] = Math.max(target[a * DD + b], j);
            }
            int[] parent = D_PARENT;
            Arrays.fill(parent, -2);
            int[] queue = D_QUEUE;
            int head = 0, tail = 0, start = si * DD + sk, best = -1, bestJ = -1;
            parent[start] = -1;
            queue[tail++] = start;
            while (head < tail) {
                int c = queue[head++];
                int ci = c / DD, ck = c % DD;
                if (target[c] > bestJ) { bestJ = target[c]; best = c; }
                for (int dir = 0; dir < 4; dir++) {
                    int ni = ci + (dir == 0 ? 1 : dir == 1 ? -1 : 0), nk = ck + (dir == 2 ? 1 : dir == 3 ? -1 : 0);
                    if (ni < 0 || nk < 0 || ni >= DW || nk >= DD) continue;
                    int n = ni * DD + nk;
                    if (parent[n] != -2) continue;
                    // near where it stands it may squeeze (it is there already); everywhere else half its width stays clear
                    boolean nearStart = Math.abs(ni - si) <= r + 1 && Math.abs(nk - sk) <= r + 1;
                    if (nearStart ? !baseFree[n] : !clearSquare(sum, ni, nk, r)) continue;
                    parent[n] = c;
                    queue[tail++] = n;
                }
            }
            if (best < 0) return false;
            // the cells of the way, from where it stands to the target
            List<Integer> cells = new ArrayList<>();
            for (int c = best; c >= 0; c = parent[c]) cells.add(c);
            Collections.reverse(cells);
            // cut to straight legs: from each corner, on to the furthest cell in a clear straight line
            List<Vec3> legs = new ArrayList<>();
            int at = 0;
            while (at < cells.size() - 1) {
                int far = at + 1;
                for (int k = cells.size() - 1; k > at + 1; k--) if (clearLine(sum, cells.get(at), cells.get(k), r, si, sk)) { far = k; break; }
                int c = cells.get(far);
                legs.add(base(c / DD - DH, 1, c % DD - DV));
                at = far;
            }
            if (bestJ == u.wp && legs.size() <= 1) return false;   // straight on is the way already
            List<Vec3> nr = new ArrayList<>(u.route.subList(0, u.wp));
            nr.addAll(legs);
            nr.addAll(u.route.subList(bestJ, u.route.size()));
            u.route.clear();
            u.route.addAll(nr);
            detours++;
            if (detours <= 30) System.out.println("[war] route: " + u.role + " at " + m.blockPosition().toShortString() + " got no closer for " + (now - u.progAt) / 20
                    + " s in the base: a way round the buildings, " + legs.size() + " leg(s), on to route point " + (u.wp + legs.size()) + "/" + u.route.size());
            return true;
        } finally { PerfStats.SERVER.add("base-detour", t0); }
    }

    /** Every tick of a war: 12 more rows of the base's floor map; a whole map is used from then on, read again every 5 minutes. */
    private static void baseFloorTick(ServerLevel l, long now) {
        if (WarBuild.baseCentre == null) return;
        if (baseFreeNext == null) {
            if (baseFree != null && now - baseFreeAt < 6000 && now >= baseFreeAt) return;
            baseFreeNext = new boolean[DW * DD];
            baseFreeRow = 0;
        }
        long t0 = System.nanoTime();
        BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
        int end = Math.min(DW, baseFreeRow + 12);
        for (int i = baseFreeRow; i < end; i++) for (int k = 0; k < DD; k++) {
            Vec3 w = base(i - DH, 1, k - DV);
            boolean ok = true;
            for (int dy = 0; dy < 2 && ok; dy++) {
                bp.set(Mth.floor(w.x), Mth.floor(w.y) + dy, Mth.floor(w.z));
                if (!l.hasChunkAt(bp)) { ok = false; break; }
                ok = l.getBlockState(bp).getCollisionShape(l, bp).isEmpty();
            }
            baseFreeNext[i * DD + k] = ok;
        }
        baseFreeRow = end;
        if (end >= DW) {
            // blocked cells counted (summed area table), so "is this square clear" is one look
            boolean[] f = baseFreeNext;
            int[] sum = new int[(DW + 1) * (DD + 1)];
            for (int i = 0; i < DW; i++) for (int k = 0; k < DD; k++)
                sum[(i + 1) * (DD + 1) + k + 1] = (f[i * DD + k] ? 0 : 1) + sum[i * (DD + 1) + k + 1] + sum[(i + 1) * (DD + 1) + k] - sum[i * (DD + 1) + k];
            baseSum = sum;
            baseFree = f;
            baseFreeAt = now;
            baseFreeNext = null;
        }
        PerfStats.SERVER.add("base-floor", t0);
    }

    /** No blocked cell within r of (i, k) (and all of it inside the map). */
    private static boolean clearSquare(int[] sum, int i, int k, int r) {
        int a0 = i - r, b0 = k - r, a1 = i + r + 1, b1 = k + r + 1;
        if (a0 < 0 || b0 < 0 || a1 > DW || b1 > DD) return false;
        int w = DD + 1;
        return sum[a1 * w + b1] - sum[a0 * w + b1] - sum[a1 * w + b0] + sum[a0 * w + b0] == 0;
    }

    /** A straight drive from cell a to cell b keeps half the width clear all the way (looked at every half cell; round
     *  where it stands (si, sk) only the cells themselves need be free, as in the search). */
    private static boolean clearLine(int[] sum, int a, int b, int r, int si, int sk) {
        double ai = a / DD, ak = a % DD, bi = b / DD, bk = b % DD;
        int n = (int) Math.ceil(Math.max(Math.abs(bi - ai), Math.abs(bk - ak)) * 2);
        for (int s = 1; s < n; s++) {
            double t = (double) s / n;
            int i = (int) Math.round(ai + (bi - ai) * t), k = (int) Math.round(ak + (bk - ak) * t);
            boolean ok = Math.abs(i - si) <= r + 1 && Math.abs(k - sk) <= r + 1 ? baseFree[i * DD + k] : clearSquare(sum, i, k, r);
            if (!ok) return false;
        }
        return true;
    }

    /** The big tank waits in its hangar while any other ground machine of the army is still inside the base (at most until
     *  45 s into the war, so it is out itself by the 60 s check, T-E14). */
    private static void holdBigTank(long now) {
        Unit big = null;
        for (Unit u : UNITS) if (u.role == Role.BIG_TANK && u.alive()) { big = u; break; }
        if (big == null || big.stage != 0 || big.odo > 1 || now < big.departAt || now - t0 >= 900) return;
        for (Unit u : UNITS)
            if (u != big && u.alive() && (u.role == Role.TANK || u.role == Role.TRANSPORT || u.role == Role.GUN_HUMVEE) && !u.done
                    && u.e.getVehicle() == null && inBaseWalls(u.e.position())) {
                big.departAt = now + 10;
                bigHeld++;
                return;
            }
    }
    public static int bigHeld;

    // ---- tanks
    private static void bigTank(ServerLevel l, Unit u, BigTank bt, long now, boolean think) {
        if (bt.aiDriver() == null || hasPlayer(bt)) return;   // no driver left (or a player has it): it stands; the crew fights
        if (u.stage == 0) {
            // phase 14 (T-F3, war run 2: 13 blocks short of the road's end for 15 s, behind the Humvees and a tank parked
            // there, down in a crater): within 16 of the road's end with others in the way, it is there
            boolean crowded = !u.route.isEmpty() && u.wp == u.route.size() - 1 && hdist(bt.position(), u.route.get(u.wp)) < 16
                    && u.blockedSince >= 0 && now - u.blockedSince >= 60;
            if (crowded) { u.wp = u.route.size(); u.stuckSince = -1; u.progAt = now; u.progTarget = null; }
            if (now % 2 == 0 && (crowded || followRoute(u, bt, 1f, now))) { u.stage = 1; u.slot = bigPlace(); }
            if (think && hdist(bt.position(), gateOut()) < 140) launchBay(l, u, bt);
            return;
        }
        if (now % 2 == 0) {
            // phase 14 (T-F3: it stopped 9 to 13 blocks short of its place for 22 s, the machines already parked at the
            // gate in front of it): within 16 of its place with others in the way, it is there
            // (war run 4: 17 to 20 blocks short behind the trucks unloading there: within 24, its own length, with others in
            // the way for 3 s)
            // (war run 6: back from a shuffle 15 from its place, boxed in by Humvees, 12 s: within 24 and no closer for 5 s is there too)
            boolean crowded = hdist(bt.position(), u.slot) < 24 && (u.blockedSince >= 0 && now - u.blockedSince >= 60
                    || u.progTarget != null && u.progTarget.distanceToSqr(u.slot) < 1 && now - u.progAt >= 100);
            // phase 14 (T-F3, war run 3: 6 to 12 blocks from its place, among the craters and the parked machines there, 20 s):
            // the 28-block tank is at its place within 14 of it
            boolean there = crowded || driveTo(u, bt, u.slot, 14, 0.7f, now);
            if (crowded) { u.stuckSince = -1; u.progAt = now; }
            if (there) {
                // face the gate; its own gunner picks the targets (city units within 80)
                Vec3 d = gateOut().subtract(bt.position());
                bt.autopilot(yawTo(d), 0f);
            }
        }
        if (think) launchBay(l, u, bt);
    }

    private static void launchBay(ServerLevel l, Unit u, BigTank bt) {
        for (int i = 0; i < 2; i++) {
            Tank t = bt.docked(i);
            if (t == null || hasPlayer(t)) continue;
            if (bt.getDeltaMovement().horizontalDistance() > 0.05) { bt.autopilot(bt.getYRot(), 0f); return; }   // stop first: the ramp needs it
            if (bt.launchTank(t)) {
                baysLaunched++;
                Unit tu = BY_ID.get(t.getUUID());
                if (tu == null) tu = add(t, Role.BAY_TANK);
                tu.departAt = l.getGameTime() + 160;
                tu.route.clear();
                tu.wp = 0;
                tu.stage = 1;   // straight to its fighting place
                System.out.println("[war] the big tank launches a small tank from its bay");
                return;
            }
        }
    }

    private static int tankIndex(Unit u) {
        int k = 0;
        for (Unit o : UNITS) { if (o == u) return k; if (o.role == Role.TANK || o.role == Role.BAY_TANK) k++; }
        return k;
    }

    private static void tank(ServerLevel l, Unit u, Tank t, long now, boolean think) {
        if (t.getVehicle() != null || hasPlayer(t)) return;   // docked, or a player drives it
        switch (u.stage) {
            case 0 -> { if (now % 2 == 0 && followRoute(u, t, 1f, now)) { u.stage = 1; } }
            case 1 -> {
                if (u.slot == null) u.slot = tankSlot(tankIndex(u));
                if (breached) { u.stage = 3; u.route.clear(); u.route.add(gateOut()); u.route.add(gateIn()); u.wp = 0; break; }
                if (now % 2 == 0 && driveTo(u, t, u.slot, 3, 1f, now)) u.stage = 2;
                if (think) tankShoot(l, u, t, now, 70, false);
            }
            case 2 -> {   // at its place: shoot (engines, golems, fighters, then the gate)
                if (breached && now - breachAt > 100) { u.stage = 3; u.route.clear(); u.route.add(gateOut()); u.route.add(gateIn()); u.wp = 0; break; }
                tankAim(l, u, t, now, think, 110, true);
            }
            case 3 -> {   // through the breach
                if (now % 2 == 0 && followRoute(u, t, 0.8f, now)) { u.stage = 4; tanksInside++; System.out.println("[war] a tank is through the gate"); }
                if (think) tankShoot(l, u, t, now, 60, false);
            }
            default -> {  // inside: hunt near the gate (never deeper than 50 from the centre line of the gate street)
                if (think) {
                    LivingEntity tg = pickCityTarget(t.position(), 90, true);
                    u.target = tg;
                }
                if (u.target != null && u.target.isAlive()) {
                    Vec3 tp = u.target.position();
                    double[] lc = local(false, tp);
                    Vec3 go = lc[1] < 50 ? city(Mth.clamp(lc[0], -40, 40), 1, 55) : tp;
                    double d = hdist(t.position(), tp);
                    if (d > 24 && now % 2 == 0) driveTo(u, t, go, 4, 0.7f, now);
                    else tankAim(l, u, t, now, think, 90, false);
                } else if (now % 2 == 0) driveTo(u, t, gateIn(), 6, 0.5f, now);
            }
        }
    }

    /** Turn the hull to the target and fire when it points there. */
    private static void tankAim(ServerLevel l, Unit u, Tank t, long now, boolean think, double range, boolean gate) {
        if (think || u.target == null || !targetOk(u.target)) {
            if (think) {
                LivingEntity tg = pickCityTarget(t.position(), range, true);
                u.target = tg;
                u.slot = u.slot == null ? t.position() : u.slot;
            }
        }
        Vec3 aim;
        // phase 14 (full run 2, T-F2c: with the softer shells the city's fighters kept coming and the tanks, shooting only
        // them, never opened the gate in 5 minutes): before the breach every other shell from its place goes at the gate
        // Ethan, 16 Oct 2026 (strategy): the gate is the assault's, after the barrage (WarPlan): until then the tanks shoot
        // the city's fighters only (the gate fell in under 30 s before and the plan never came to anything)
        boolean gateNow = gate && !breached && !WarPlan.holdGate();
        if (gateNow && u.gateTurn) aim = portcullis();
        else if (u.target != null && targetOk(u.target)) aim = u.target.position().add(0, u.target.getBbHeight() * 0.5, 0);
        else if (gateNow) aim = portcullis();
        else { if (now % 2 == 0) t.autopilot(t.getYRot(), 0f); return; }
        Vec3 d = aim.subtract(t.position());
        float want = yawTo(d);
        if (now % 2 == 0) t.autopilot(want, 0f);
        float off = Math.abs(Mth.wrapDegrees(want - t.getYRot()));
        if (off < 5f && now >= u.nextShot && now - lastAiShell >= 3) {
            lastAiShell = now;
            Vec3 jitter = new Vec3(rnd.nextGaussian(), rnd.nextGaussian() * 0.5, rnd.nextGaussian()).scale(d.length() * TANK_SPREAD);
            if (t.fireCannonAt(t, aim.add(jitter))) {
                u.nextShot = now + t.cannonCooldown() + TANK_PAUSE + rnd.nextInt(TANK_PAUSE);
                if (gate) u.gateTurn = !u.gateTurn;
                // rockets on a group (3+ fighters within 8 of the target)
                if (u.target != null && countNear(u.target.position(), 8) >= 3) t.fireRocketsAt(t, aim);
            }
        }
    }

    /** On the move: fire at what is in front (no turning). */
    private static void tankShoot(ServerLevel l, Unit u, Tank t, long now, double range, boolean gate) {
        LivingEntity tg = pickCityTarget(t.position(), range, true);
        if (tg == null || now < u.nextShot) return;
        Vec3 aim = tg.position().add(0, tg.getBbHeight() * 0.5, 0);
        float off = Math.abs(Mth.wrapDegrees(yawTo(aim.subtract(t.position())) - t.getYRot()));
        if (off < 12f && now - lastAiShell >= 3 && t.fireCannonAt(t, aim)) { u.nextShot = now + t.cannonCooldown() + TANK_PAUSE + rnd.nextInt(TANK_PAUSE); lastAiShell = now; }
    }
    /**
     * Phase 14 (complaint 20, the city "absolutely slaughtered"; fair run 1 with the softer blasts: tank shells still killed
     * 78 city fighters in the first 3 minutes): each shell is aimed at one fighter and nearly always kills, so what counts is
     * how often they fire. The AI tanks wait 1.5 to 3 s more between shells (one about every 3 to 4 s, was about 1.5 s).
     */
    static final int TANK_PAUSE = 30;
    /** Phase 14: the AI tank's aim spread at one fighter, a share of the range (was 0.012: a sure kill at any range). */
    static final double TANK_SPREAD = 0.03;
    /** One AI tank shell every 3 ticks at most, all tanks together: a shell's blast and crater cost 15-35 ms, two in one tick doubled it. */
    private static long lastAiShell;

    private static boolean targetOk(Entity e) { return e != null && e.isAlive() && !e.isRemoved(); }

    // ---- motor pool
    private static void transport(ServerLevel l, Unit u, Transport tr, long now, boolean think) {
        if (hasPlayer(tr)) return;
        switch (u.stage) {
            case 0 -> {
                if (now % 2 == 0 && followRoute(u, tr, tr instanceof TroopTruck ? 0.55f : 0.42f, now)) {
                    u.stage = 1;
                    int k = transportIndex(u);
                    u.slot = city(-24 + 12 * (k % 5), 1, 153 + 7 * (k / 5));
                }
            }
            case 1 -> {
                // phase 14 (war runs 9 to 11: trucks near their stop never got within 3 of it (a crater, others parked there)
                // and were sent on drives round it, downhill into the ditch and in through the broken gate, men still
                // aboard): within 10 of it and slow, or 10 s without getting closer within 40 of it, the squad gets out there
                boolean there = now % 2 == 0 && driveTo(u, tr, u.slot, 3, 0.4f, now);
                double ds = hdist(tr.position(), u.slot);
                boolean near = ds < 10 && tr.getDeltaMovement().horizontalDistance() < 0.15
                        || ds < 40 && u.progTarget != null && u.progTarget.distanceToSqr(u.slot) < 1 && now - u.progAt >= 200;
                if (there || near) {
                    tr.autopilot(tr.getYRot(), 0f);
                    if (tr.getDeltaMovement().horizontalDistance() < 0.08 || near) {
                        for (Soldier s : tr.soldiersAboard()) {
                            // phase 14 (war run 8: 4 drivers counted as troops "not home" after the war, their home a spot at the
                            // front): the driver and the roof gunner stay aboard, crew of the machine, not men of the line
                            if (tr.driverOccupant() == s || tr instanceof Humvee hv && hv.gunner() == s) continue;
                            Unit su = BY_ID.get(s.getUUID());
                            if (su == null) su = add(s, s.kind() == Soldier.Kind.SNIPER ? Role.SNIPER : Role.TROOP);
                            su.line = lineNext++;
                        }
                        int got = tr.unload(null);
                        unloads += got;
                        // phase 14 (Ethan: never left out): he rode with the squad, so he gets out with them; before, he was
                        // left sitting in the truck as it drove back behind the line
                        for (Entity pe : new ArrayList<>(tr.getPassengers())) if (pe instanceof net.minecraft.server.level.ServerPlayer sp) {
                            sp.stopRiding();
                            sp.sendSystemMessage(net.minecraft.network.chat.Component.literal("Your squad is out at the front: fight with them (the Captain's helicopter comes if you want a ride)"), true);
                            System.out.println("[war] he gets out with his squad at the front");
                        }
                        for (Unit su : UNITS) if ((su.role == Role.TROOP || su.role == Role.SNIPER) && su.e.getVehicle() == null && su.lastOrder == null) soldier(l, su, (Soldier) su.e, now);
                        System.out.println("[war] a transport unloads " + got + " soldiers 45 from the gate (at " + tr.blockPosition().toShortString() + ", " + (int) ds + " from its stop)");
                        // phase 14 (Ethan: "all vehicles ... always moving out during war and never ever stationary"): it stays with
                        // the army behind the line (before, it drove home and parked there for the rest of the war)
                        u.stage = 2;
                        int k = transportIndex(u);
                        u.slot = city(-36 + 18 * (k % 5), 1, 196 + 9 * (k / 5));
                    }
                }
            }
            default -> {   // behind the line; keepMoving roams it there
                // phase 14 (T-E14, war run 3: a truck's place was at the lip of a blast crater; every hop out of it rolled
                // back in, 3 minutes still): 15 s without getting closer, it takes a firm, level place near the old one
                // (phase 14, war plan run 5: a troop Humvee 5 from its place but 7 below it, under a ledge, bumped the face for
                // 15 s, him aboard: near its place and well below or above it, 4 s and it takes firm ground where it is)
                double dsl = hdist(tr.position(), u.slot);
                boolean ledge = dsl < 12 && Math.abs(u.slot.y - tr.getY()) >= 3;
                if (u.progTarget != null && u.progTarget.distanceToSqr(u.slot) < 1 && now - u.progAt > (ledge ? 80 : 300)) {
                    Vec3 f = ledge ? firmSpot(l, tr.position(), tr.position(), 0) : firmSpot(l, u.slot, tr.position());
                    if (f == null && ledge) f = firmSpot(l, u.slot, tr.position());
                    if (f != null) { u.slot = f; u.progTarget = null; ledgeStops++; System.out.println("[war] a transport behind the line takes a firm place at " + BlockPos.containing(f).toShortString() + (ledge ? " (its place was up a ledge)" : "")); }
                }
                if (now % 2 == 0 && driveTo(u, tr, u.slot, 4, 0.45f, now)) tr.autopilot(tr.getYRot(), 0f);
            }
        }
    }

    /** Phase 14: the nearest point to `near` (8 to 24 away, nearer to `from` first) on firm, level ground: dry, and the
     *  ground 3 blocks round it within 1 of its own (no crater lip, no hole), no lower than near's ground less 2. */
    static Vec3 firmSpot(ServerLevel l, Vec3 near, Vec3 from) { return firmSpot(l, near, from, 8); }
    /** As above, from rMin out (0: the point itself first); also open: no tree trunk or canopy over the spot or round it
     *  (phase 14, war run 4: two gun Humvees' flank places were in a wood; they bumped into trunks for 3 minutes). */
    static Vec3 firmSpot(ServerLevel l, Vec3 near, Vec3 from, int rMin) {
        double g0 = ground(l, near.x, near.z);
        Vec3 best = null;
        double bd = 1e18;
        for (int r = rMin; r <= 24; r += 4) {
            for (int a = 0; a < (r == 0 ? 1 : 12); a++) {
                double ang = a * Math.PI / 6;
                double x = near.x + Math.cos(ang) * r, z = near.z + Math.sin(ang) * r;
                double g = ground(l, x, z);
                // (phase 14, fair run 6 seed 3: a truck's firm place was in a marsh pond a block deep: no water at all)
                if (Double.isNaN(g) || !Double.isNaN(g0) && g < g0 - 2 || wetTop(l, x, z)) continue;
                boolean level = true;
                for (int k = 0; k < 4 && level; k++) {
                    double gn = ground(l, x + (k == 0 ? 3 : k == 1 ? -3 : 0), z + (k == 2 ? 3 : k == 3 ? -3 : 0));
                    if (Double.isNaN(gn) || Math.abs(gn - g) > 1) level = false;
                }
                for (int k = 0; k < 5 && level; k++) {
                    int bx = (int) Math.floor(x) + (k == 1 ? 3 : k == 2 ? -3 : 0), bz = (int) Math.floor(z) + (k == 3 ? 3 : k == 4 ? -3 : 0);
                    if (l.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) > ground(l, bx + 0.5, bz + 0.5) + 0.5) level = false;   // leaves over it: a tree
                }
                if (!level) continue;
                double d = r * 100 + hdist(new Vec3(x, g, z), from);
                if (d < bd) { bd = d; best = new Vec3(x, g, z); }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static int transportIndex(Unit u) {
        int k = 0;
        for (Unit o : UNITS) { if (o == u) return k; if (o.role == Role.TRANSPORT) k++; }
        return k;
    }

    private static void gunHumvee(ServerLevel l, Unit u, Humvee hv, long now, boolean think) {
        if (hasPlayer(hv)) return;
        if (u.stage == 0) {
            if (now % 2 == 0 && followRoute(u, hv, 0.42f, now)) {
                u.stage = 1;
                int k = 0;
                for (Unit o : UNITS) { if (o == u) break; if (o.role == Role.GUN_HUMVEE) k++; }
                u.slot = city((k % 2 == 0 ? -1 : 1) * (66 + 9 * (k / 2)), 1, 170);
                Vec3 open = firmSpot(l, u.slot, hv.position(), 0);   // phase 14: on open, level ground (never in a wood)
                if (open != null) u.slot = open;
            }
            return;
        }
        // escort: its place on the flank of the tanks; its gunner fires by himself. The flanks can be a steep wooded hill
        // or a marsh: 20 s without getting closer and it takes its place where it is.
        if (u.progTarget != null && u.progTarget.distanceToSqr(u.slot) < 1 && now - u.progAt > 400 && hv.onGround()) {
            // (phase 14: not a hole: in a crater 3+ below the ground round it, it takes a place 12 back toward the road instead)
            double round = -1e9;
            for (int k = 0; k < 4; k++) { double g = ground(l, hv.getX() + (k == 0 ? 5 : k == 1 ? -5 : 0), hv.getZ() + (k == 2 ? 5 : k == 3 ? -5 : 0)); if (!Double.isNaN(g)) round = Math.max(round, g); }
            Vec3 firm = firmSpot(l, hv.position(), hv.position(), 0);   // phase 14: the nearest open, level ground
            if (firm != null) u.slot = firm;
            else if (round - hv.getY() >= 3) {
                Vec3 back = flat(Vec3.atCenterOf(WarBuild.baseCentre).subtract(hv.position()));
                u.slot = hv.position().add(back.lengthSqr() < 1 ? Vec3.ZERO : back.normalize().scale(12));
            } else u.slot = hv.position();
            u.progTarget = null;
        }
        if (now % 2 == 0 && driveTo(u, hv, u.slot, 3, 0.5f, now)) {
            Vec3 d = gateOut().subtract(hv.position());
            hv.autopilot(yawTo(d), 0f);
        }
    }

    // ---- soldiers
    /** Ethan, 16 Oct 2026: how many riflemen wear jetpacks in a war; how many did in this one. */
    public static final int JET_MEN = 6;
    public static int jetMenOut;

    private static void soldier(ServerLevel l, Unit u, Soldier s, long now) {
        if (s.getVehicle() != null) return;
        if (s.kind() == Soldier.Kind.PILOT) { walkHome(u, s); return; }
        Vec3 want;
        if (s.kind() == Soldier.Kind.PARATROOPER && War.flag() != null && hdist(s.position(), Vec3.atCenterOf(War.flag())) < 120) {
            // landed up on the keep: to the flag itself; landed below: into the hall under it; phase 11C: first they gather
            // where they landed until PARA_SQUAD of them stand together or PARA_MUSTER ticks have gone (fair runs 1-3: they
            // walked in one by one and the hall's guards cut them down at the door, 2 to 4 at a time)
            want = s.getY() > War.flag().getY() - 12 ? Vec3.atBottomCenterOf(War.flag()) : keepHall(); u.why = "flag";
            if (u.musterUntil > 0) {
                int near = 0;
                for (Unit o : UNITS)
                    if (o.role == Role.TROOP && o.alive() && o.e.getVehicle() == null && o.e instanceof Soldier so && so.kind() == Soldier.Kind.PARATROOPER && o.e.distanceTo(s) < 24) near++;
                if (near >= PARA_SQUAD || now >= u.musterUntil) {
                    if (near >= PARA_SQUAD) for (Unit o : UNITS) if (o.musterUntil > 0 && o.alive() && o.e.distanceTo(s) < 24) o.musterUntil = 0;   // the whole squad goes
                    u.musterUntil = 0;
                    squadsIn++;
                } else { want = s.position(); u.why = "muster"; }
            }
        } else if (u.role == Role.SNIPER) {
            if (u.slot == null) u.slot = perch(l, u.line);
            want = u.slot; u.why = "perch";
        } else if (s.kind() == Soldier.Kind.ENGINEER && !breached) {
            want = engineerSpot(l, u, s, now); u.why = "engineer";
        } else if (!breached) {
            u.why = "line";
            Vec3 ls = lineSpot(u.line);
            want = s.kind() == Soldier.Kind.MEDIC ? ls.add(city(0, 0, 8).subtract(city(0, 0, 0))) : ls;
            // at the line for 2.5 minutes with nothing breached: walk on to the gate anyway (not while the plan holds the
            // line: the guns are firing, or the army regroups there)
            if (u.stageAt == 0 && hdist(s.position(), ls) < 4) u.stageAt = now;
            // Ethan, 16 Oct 2026: the plan's assault: the guns have lifted and the smoke is out: for the gate, by bounds
            if (WarPlan.assault() && s.kind() != Soldier.Kind.MEDIC) { want = gateOut(); u.why = "gateOut"; }
            else if (!WarPlan.holdLine() && u.stageAt > 0 && now - u.stageAt > 3000) want = gateOut();
        } else {
            // through the gate, then the nearest fighter, then the flag
            double[] lc = local(false, s.position());
            boolean outside = Math.abs(lc[0]) > 99 || Math.abs(lc[1]) > 99;
            if (outside && s.jetpack()) outside = false;   // a jetpack man flies over the wall
            if (outside && !(Math.abs(lc[0]) < 6 && lc[1] > 88 && lc[1] < 124)) { want = gateOut(); u.why = "gateOut"; }
            else if (outside) { want = gateIn(); u.why = "gateIn"; }
            else {
                LivingEntity tg = pickCityTarget(s.position(), 150, false, u.skip);
                // stood next to it for 30 s and it is still alive (up on a wall, inside a block, behind a wall he cannot
                // see through): leave it to the tanks and jets and go for the next one, in the end the flag
                if (tg != u.chase) { u.chase = tg; u.nearAt = 0; }
                if (tg != null && hdist(s.position(), tg.position()) < 6) {
                    if (u.nearAt == 0) u.nearAt = now;
                    else if (now - u.nearAt > 600) {
                        u.skip.add(tg.getId());
                        System.out.println("[war] a soldier gives up on a " + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(tg.getType()).getPath()
                                + " he cannot reach at " + tg.blockPosition().toShortString() + " (he is at " + s.blockPosition().toShortString() + ")");
                        tg = pickCityTarget(s.position(), 150, false, u.skip);
                        u.chase = tg; u.nearAt = 0;
                    }
                } else u.nearAt = 0;
                if (s.kind() == Soldier.Kind.MEDIC) {
                    // with the nearest soldier on foot; with nobody left to follow, on into the keep (never stands for good)
                    Soldier near = nearestSoldier(s);
                    boolean follow = near != null && near.distanceTo(s) < 60;
                    want = follow ? near.position() : keepHall(); u.why = follow ? "medic" : "keep";
                } else {
                    // a fighter within 40: go for him (he is shot at on the way anyway); else on into the keep's hall, under the flag
                    boolean hunt = tg != null && hdist(s.position(), tg.position()) < (WarPlan.storming(now) ? 12 : 40);
                    want = hunt ? tg.position() : keepHall();
                    u.why = hunt ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(tg.getType()).getPath() : "keep";
                    // Ethan, 16 Oct 2026 (strategy): bound for the keep, he gathers with the others first (WarPlan); a jetpack
                    // man and one already inside the keep go on
                    if (!hunt && !s.jetpack() && !WarPlan.storming(now) && hdist(s.position(), keepHall()) > 30) {
                        Vec3 rp = WarPlan.rallyPoint();
                        want = rp.add((s.getId() % 7 - 3) * 1.5, 0, (s.getId() / 7 % 3 - 1) * 1.5);
                        u.why = "rally";
                    }
                }
            }
        }
        if (want != null && u.role == Role.TROOP && s.jetpack() && s.jetFlying()) return;   // in the air: on his way
        if (want != null && u.role == Role.TROOP && s.jetpack() && hdist(s.position(), want) >= Soldier.JET_MIN && Soldier.jetLandable(l, want)) {
            order(u, s, want);   // straight there: he flies (no bounding, no flanking walk)
            return;
        }
        if (want != null && u.role == Role.TROOP) {
            want = tactic(l, u, s, want, now);
            unstickWalker(u, s, want, now);
            order(u, s, bound(u, s, want, now));
            return;
        }
        order(u, s, want);
    }

    /**
     * Phase 11D: the flanking group's route (Tactics.flank chose them), and the high ground for every third man of the
     * line (riflemen and gunners) before the breach.
     */
    private static Vec3 tactic(ServerLevel l, Unit u, Soldier s, Vec3 want, long now) {
        if (u.flank != null) {
            if (u.flankPre && breached || s.retreating()) u.flank = null;
            else {
                while (u.flankWp < u.flank.size() - 1 && hdist(s.position(), u.flank.get(u.flankWp)) < 5) u.flankWp++;
                Vec3 f = u.flank.get(u.flankWp);
                if (!u.flankPre && u.flankWp == u.flank.size() - 1 && hdist(s.position(), f) < 5) u.flank = null;
                else { u.why = "flank"; return f; }
            }
        }
        if (u.highForce != null) {
            Vec3 h = u.highForce;
            if (s.retreating() || (u.highAt == 0 && now - u.highForceAt > 1500)) {
                if (u.highAt == 0) { Tactics.dropHigh(h); System.out.println("[war] high ground not reached in 75 s: " + s.kind().name().toLowerCase(Locale.ROOT) + " at " + s.blockPosition().toShortString() + ", the spot " + BlockPos.containing(h).toShortString() + " (dropped)"); }
                u.highForce = null;
            } else {
                // phase 14 (T-S1, plan run 4: three tries, each man stood at the foot of the spot, 1 to 2 blocks off and 4 below,
                // a minute and more: the cratered ground left a sheer face with no way up): at the foot, 10 s in, he climbs it
                double up = h.y - s.getY();
                if (u.highAt == 0 && hdist(s.position(), h) < 4.5 && up >= 2.5 && up <= 9 && now - u.highForceAt > 200 && s.onGround()) {
                    BlockPos hp = BlockPos.containing(h);
                    if (l.getBlockState(hp).getCollisionShape(l, hp).isEmpty() && l.getBlockState(hp.above()).getCollisionShape(l, hp.above()).isEmpty()) {
                        s.teleportTo(h.x, hp.getY(), h.z);
                        s.getNavigation().stop();
                        highClimbs++;
                        System.out.println("[war] high ground: " + s.kind().name().toLowerCase(Locale.ROOT) + " climbs the " + (int) Math.round(up) + "-block face up to " + hp.toShortString());
                    }
                }
                if (hdist(s.position(), h) < 4 && Math.abs(s.getY() - h.y) < 3) {
                    if (u.highAt == 0) u.highAt = now;
                    if (!u.highLogged) {
                        u.highLogged = true;
                        Tactics.log(Tactics.HIGH, s.kind().name().toLowerCase(Locale.ROOT) + " " + Tactics.at(s), String.format(Locale.ROOT,
                                "takes the high ground %.0f above the line, in sight of the gate%s", h.y - ground(l, lineSpot(Math.max(0, u.line)).x, lineSpot(Math.max(0, u.line)).z),
                                breached ? " (covering fire for the men going in)" : ""), h, now);
                    }
                }
                if (u.highAt > 0 && now - u.highAt > 900) u.highForce = null;   // 45 s of covering fire, then on
                else { u.why = "high"; return h; }
            }
        }
        // before the breach: from the line; after it: on the way to the gate, 45 s of covering fire from there (then on in);
        // a spot not reached in 60 s is given up (no path up)
        boolean pre = !breached && "line".equals(u.why), post = breached && "gateOut".equals(u.why);
        if (u.highAt == 0 && u.highFrom > 0 && now - u.highFrom > 1200 && !u.highGave) {
            u.highGave = true;
            Vec3 gave = Tactics.highSpot(l, s.position());
            if (highGiveUps++ < 6) System.out.println("[war] high ground not reached in 60 s: " + s.kind().name().toLowerCase(Locale.ROOT) + " at " + s.blockPosition().toShortString()
                    + ", the spot " + BlockPos.containing(gave == null ? s.position() : gave).toShortString() + ", why " + u.why + " (the spot is dropped)");
            Tactics.dropHigh(gave);
        }
        if ((pre || post) && u.line % 3 == 1 && (s.kind() == Soldier.Kind.RIFLEMAN || s.kind() == Soldier.Kind.GUNNER)
                && !(post && s.getY() < ground(l, lineSpot(u.line).x, lineSpot(u.line).z) - 4)
                && !(pre && u.stageAt > 0 && now - u.stageAt > 3000) && !(u.highAt > 0 && now - u.highAt > (pre ? 3000 : 900))
                && !(u.highAt == 0 && u.highFrom > 0 && now - u.highFrom > 1200)) {
            Vec3 h = Tactics.highSpot(l, s.position());
            if (h != null && hdist(h, lineSpot(u.line)) < 60 && hdist(s.position(), h) < 70) {
                if (u.highFrom == 0) u.highFrom = now;
                if (hdist(s.position(), h) < 4 && Math.abs(s.getY() - h.y) < 3) {
                    if (pre && u.stageAt == 0) u.stageAt = now;
                    if (u.highAt == 0) u.highAt = now;
                    if (!u.highLogged) {
                        u.highLogged = true;
                        Tactics.log(Tactics.HIGH, s.kind().name().toLowerCase(Locale.ROOT) + " " + Tactics.at(s), String.format(Locale.ROOT,
                                "takes the high ground %.0f above the line, in sight of the gate%s", h.y - ground(l, lineSpot(u.line).x, lineSpot(u.line).z),
                                pre ? "" : " (covering fire for the men going in)"), h, now);
                    }
                }
                u.why = "high";
                return h;
            }
        }
        return want;
    }

    /** Phase 11D, bounding: on a long walk (over 24) the two groups (the line's halves) take turns: ~18 blocks on, then stand and fire. */
    private static Vec3 bound(Unit u, Soldier s, Vec3 want, long now) {
        if (want == null) return null;
        String w = u.why;
        boolean walk = "line".equals(w) || "gateOut".equals(w) || "gateIn".equals(w) || "keep".equals(w) || "high".equals(w) || "flank".equals(w);
        Soldier.Kind k = s.kind();
        if (!walk || hdist(s.position(), want) < 24 || k == Soldier.Kind.MEDIC || k == Soldier.Kind.ENGINEER || k == Soldier.Kind.PARATROOPER || u.line < 0) { u.boundTo = null; return want; }
        u.bounding = true;
        int g = u.line & 1;
        long ph = Math.floorDiv(now - t0 + g * 100, 200);
        if (Tactics.boundMoves(g, now, t0)) {
            if (u.boundPhase != ph || u.boundTo == null) {
                u.boundPhase = ph;
                Vec3 d = flat(want.subtract(s.position())).normalize();
                u.boundTo = new Vec3(s.getX() + d.x * 18, s.getY(), s.getZ() + d.z * 18);
            }
            return u.boundTo;
        }
        u.boundTo = null;
        return s.position();
    }

    private static void order(Unit u, Soldier s, Vec3 want) {
        if (want == null) return;
        boolean idle = s.mode() != Soldier.Mode.ADVANCE || s.advanceTarget() == null || hdist(s.position(), s.advanceTarget()) < 2.2;
        if (u.lastOrder == null || hdist(u.lastOrder, want) > 3 || idle && hdist(s.position(), want) > 3) {
            s.advance(want);
            u.lastOrder = want;
        }
    }

    private static Soldier nearestSoldier(Soldier me) {
        Soldier best = null;
        double bd = 1e18;
        for (Unit o : UNITS) if (o.role == Role.TROOP && o.alive() && o.e != me && ((Soldier) o.e).kind() != Soldier.Kind.MEDIC && o.e.getVehicle() == null) {
            double d = o.e.distanceToSqr(me);
            if (d < bd) { bd = d; best = (Soldier) o.e; }
        }
        return best;
    }

    /** The highest open ground within 12 of a spot 70 out from the wall (left or right of the gate). */
    private static Vec3 perch(ServerLevel l, int k) {
        double lx = (k % 2 == 0 ? -1 : 1) * (28 + 8 * (k / 2)), lz = 174;
        Vec3 c = city(lx, 1, lz);
        Vec3 best = c;
        double by = -1e9;
        for (int dx = -12; dx <= 12; dx += 3) for (int dz = -12; dz <= 12; dz += 3) {
            double g = ground(l, c.x + dx, c.z + dz);
            if (Double.isNaN(g)) continue;
            if (g > by && g - c.y < 16) { by = g; best = new Vec3(c.x + dx, g, c.z + dz); }
        }
        return best;
    }

    /** Engineers: behind the nearest tank; after 4 minutes of the tanks failing (90 s with no tank left), to the gate with a charge. */
    private static Vec3 engineerSpot(ServerLevel l, Unit u, Soldier s, long now) {
        boolean tanksAlive = false;
        for (Unit o : UNITS) if ((o.role == Role.TANK || o.role == Role.BAY_TANK || o.role == Role.BIG_TANK) && o.alive()) { tanksAlive = true; break; }
        boolean charge = now - t0 > 20 * 60 * 4 || !tanksAlive && now - t0 > 20 * 90 || WarPlan.assault();   // the plan's assault: blow it now
        if (charge) {
            Vec3 g = city(0, 1, 107);
            if (hdist(s.position(), g) < 4) {
                if (u.stageAt == 0) { u.stageAt = now; System.out.println("[war] an engineer plants a charge at the gate"); }
                if (now - u.stageAt > 80 && !breached) {
                    Shooting.blast(l, s, portcullis(), 7f);
                    Shooting.blast(l, s, city(0, 3.5, 99), 6f);
                    chargesBlown++;
                    u.stageAt = 0;
                }
            }
            return g;
        }
        Unit best = null;
        double bd = 1e18;
        for (Unit o : UNITS) if ((o.role == Role.TANK || o.role == Role.BAY_TANK) && o.alive() && o.e.getVehicle() == null) {
            double d = o.e.distanceToSqr(s);
            if (d < bd) { bd = d; best = o; }
        }
        if (best == null) return lineSpot(u.line).add(city(0, 0, 10).subtract(city(0, 0, 0)));
        Vec3 behind = flat(gateOut().subtract(best.e.position()));
        behind = behind.lengthSqr() < 1e-3 ? Vec3.ZERO : behind.normalize().scale(-8);
        return best.e.position().add(behind);
    }

    private static void walkHome(Unit u, Soldier s) {
        if (s.getVehicle() != null || u.home == null) return;
        if (CLIMBING.containsKey(s)) return;
        // phase 14 (T-F4b, war run 9: a sniper stood at the foot of his watchtower after the war, his post 8 up, "cannot
        // reach": the soldiers' way-finding never goes up a ladder): near home with home 4+ above, he walks to the tower's
        // ladder and climbs it (2 s), then steps over to his post
        if (u.home.y - s.getY() >= 4 && hdist(s.position(), u.home) < 12 && s.onGround() && s.level() instanceof ServerLevel sl) {
            BlockPos lad = ladderNear(sl, s, u.home);
            if (lad != null) {
                Vec3 foot = new Vec3(lad.getX() + 0.5, s.getY(), lad.getZ() + 0.5);
                if (hdist(s.position(), foot) < 1.3) {
                    s.getNavigation().stop();
                    CLIMBING.put(s, new double[]{lad.getX() + 0.5, lad.getZ() + 0.5, u.home.y, u.home.x, u.home.z});
                    u.lastOrder = null;
                    climbs++;
                    return;
                }
                order(u, s, foot);
                return;
            }
        }
        if (hdist(s.position(), u.home) < 3) { restoreMode(u, s); u.done = !running; return; }
        // a jetpack man flies straight home when he can land there (open sky over it); else he walks the road
        if (s.jetpack() && (s.jetFlying() || hdist(s.position(), u.home) >= Soldier.JET_MIN && s.level() instanceof ServerLevel jl && Soldier.jetLandable(jl, u.home))) {
            if (!s.jetFlying()) order(u, s, u.home);
            return;
        }
        // far from home (the city, the road): the way the machines go, out of the gate and up the road (a straight line
        // home ends at the foot of the base's cliff)
        if (u.route.isEmpty() && hdist(s.position(), u.home) > 40) homeRoute(u);
        Vec3 want = u.home;
        if (!u.route.isEmpty()) {
            while (u.wp < u.route.size() - 1 && hdist(s.position(), u.route.get(u.wp)) < 5) u.wp++;
            want = u.route.get(Math.min(u.wp, u.route.size() - 1));
        }
        unstickWalker(u, s, want, s.level().getGameTime());
        order(u, s, want);
    }

    /** Phase 14: soldiers going up a ladder now: {ladder x, ladder z, the height of the top}. Self-test: climbs begun. */
    private static final Map<Soldier, double[]> CLIMBING = new WeakHashMap<>();
    public static int climbs;

    /** A ladder near home (within 6 of it, beside where he stands now) that goes up to home's height; null if none. */
    private static BlockPos ladderNear(ServerLevel l, Soldier s, Vec3 home) {
        BlockPos best = null;
        double bd = 1e9;
        int y0 = Mth.floor(s.getY());
        BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(home.x) - 6; x <= Mth.floor(home.x) + 6; x++) for (int z = Mth.floor(home.z) - 6; z <= Mth.floor(home.z) + 6; z++) {
            bp.set(x, y0, z);
            if (!l.hasChunkAt(bp) || !l.getBlockState(bp).is(net.minecraft.world.level.block.Blocks.LADDER)) continue;
            int top = y0;
            while (top < home.y + 1 && l.getBlockState(bp.set(x, top + 1, z)).is(net.minecraft.world.level.block.Blocks.LADDER)) top++;
            if (top + 1 < home.y - 1) continue;
            double d = s.distanceToSqr(x + 0.5, y0, z + 0.5);
            if (d < bd) { bd = d; best = new BlockPos(x, y0, z); }
        }
        return best;
    }

    /** Every tick: each climbing soldier goes 0.2 up his ladder; at the top he is let go (his way home walks him to his post). */
    private static void climbStep() {
        for (var it = CLIMBING.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Soldier s = en.getKey();
            double[] c = en.getValue();
            if (!s.isAlive() || s.isRemoved() || s.getVehicle() != null || hdist(s.position(), new Vec3(c[0], 0, c[1])) > 1.5) { it.remove(); continue; }
            double y = Math.min(c[2], s.getY() + 0.2);
            s.setPos(c[0], y, c[1]);
            s.setDeltaMovement(Vec3.ZERO);
            s.fallDistance = 0;
            if (y >= c[2]) {
                // at the top: one step off the ladder toward his post, onto the deck (so he does not slide back down)
                Vec3 d = new Vec3(c[3] - c[0], 0, c[4] - c[1]);
                if (d.lengthSqr() > 1e-4) {
                    Vec3 off = new Vec3(c[0], y, c[1]).add(d.normalize().scale(Math.min(1.2, d.length())));
                    if (s.level().noCollision(s, s.getBoundingBox().move(off.subtract(s.position())))) s.setPos(off);
                }
                it.remove();
            }
        }
    }

    /**
     * A soldier on his way somewhere who has not got closer for 45 s (15 s with no way there or a machine against him; a crater, a cave a shell opened under the ground,
     * a corner): a few steps on, to free ground; up to 7 up, else onto the ground's top there (out of a cave).
     */
    private static void unstickWalker(Unit u, Soldier s, Vec3 want, long now) {
        double dist = hdist(s.position(), want);
        if (u.progTarget == null || u.progTarget.distanceToSqr(want) > 1) { u.progTarget = want; u.progBest = dist; u.progAt = now; return; }
        if (dist < u.progBest - 1 || dist < 6) { u.progBest = Math.min(u.progBest, dist); u.progAt = now; return; }
        // phase 14 (war run 8): plainly stuck (no way there, or wedged against a truck) he is freed after 15 s, not 45
        var path = s.getNavigation().getPath();
        // (only while he is trying to walk: a man standing to fire has no path and is not stuck)
        boolean plain = path != null && (!path.canReach() || !s.getNavigation().isDone()
                && !s.level().getEntitiesOfClass(Machine.class, s.getBoundingBox().inflate(2.5), m -> m.isAlive()).isEmpty());
        if (now - u.progAt <= (plain ? 300 : 900)) return;
        long stuckFor = (now - u.progAt) / 20;
        u.progAt = now;
        u.lastOrder = null;
        Vec3 d = flat(want.subtract(s.position()));
        if (d.lengthSqr() < 1e-4) return;
        d = d.normalize();
        ServerLevel l = (ServerLevel) s.level();
        for (int step : new int[]{4, 8}) {
            Vec3 to = s.position().add(d.scale(step));
            List<Integer> ys = new ArrayList<>();
            for (int dy = 0; dy <= 7; dy++) ys.add((int) Math.floor(s.getY()) + dy);
            BlockPos col = BlockPos.containing(to);
            if (l.hasChunkAt(col)) { int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, col.getX(), col.getZ()); if (top - s.getY() < 30) ys.add(top); }
            for (int y : ys) {
                Vec3 p = new Vec3(to.x, y, to.z);
                if (onARoof(s, y)) continue;   // war run 8: inside the base a stuck man hopped 6 up onto a roof
                AABB b = s.getBoundingBox().move(p.subtract(s.position()));
                if (l.noCollision(s, b) && !l.noCollision(s, b.move(0, -0.3, 0)) && l.getFluidState(BlockPos.containing(p)).isEmpty()) {
                    if (hops < 60) {
                        StringBuilder near = new StringBuilder();
                        for (Entity o : l.getEntities(s, s.getBoundingBox().inflate(3), o -> !(o instanceof net.minecraft.world.entity.item.ItemEntity)))
                            near.append(near.length() == 0 ? "" : ", ").append(o.getType().toShortString());
                        BlockPos ahead = BlockPos.containing(s.position().add(d.scale(1.2)));
                        System.out.println("[war] hop: a soldier stuck " + stuckFor + " s at " + s.blockPosition().toShortString() + " going to " + BlockPos.containing(want).toShortString()
                                + " (" + (int) dist + " away, route point " + u.wp + "/" + u.route.size() + "), moved to " + BlockPos.containing(p).toShortString()
                                + "; " + s.debugState() + "; ahead " + l.getBlockState(ahead).getBlock().getDescriptionId() + " / " + l.getBlockState(ahead.above()).getBlock().getDescriptionId()
                                + " / " + l.getBlockState(ahead.above(2)).getBlock().getDescriptionId() + "; within 3: " + (near.length() == 0 ? "nothing" : near));
                    } else System.out.println("[war] hop: a soldier stuck " + stuckFor + " s at " + s.blockPosition().toShortString() + ", moved to " + BlockPos.containing(p).toShortString());
                    s.setPos(p);
                    hops++;
                    return;
                }
            }
        }
    }

    private static void restoreMode(Unit u, Soldier s) {
        BlockPos h = BlockPos.containing(u.home);
        s.setHome(h);
        String m = u.homeMode;
        float yaw = u.homeYaw;
        if (m.contains(":")) { try { yaw = Float.parseFloat(m.substring(m.indexOf(':') + 1)); } catch (RuntimeException ignored) {} m = m.substring(0, m.indexOf(':')); }
        s.setHoldYaw(yaw);
        s.setMode("HOLD".equals(m) ? Soldier.Mode.HOLD : Soldier.Mode.GUARD);
    }

    // ---- jets
    static final int J_WAIT = 0, J_ROLL = 1, J_CLIMB = 2, J_RUN = 3, J_PULL = 4, J_OUT = 5,
            J_HOME = 10, J_FINAL = 11, J_ROLLOUT = 12, J_HOLD = 13, J_PARKED = 14;

    private static float jetAlt(FighterJet j, double want, float max) {
        return (float) Mth.clamp((want - j.getY()) * 0.7, -max, max);
    }

    /**
     * Height of the ground (and buildings) ahead: every 12 blocks out to 96 along the way it flies. A jet at full speed
     * covers 96 blocks in 34 ticks, about the time it needs to pitch from a dive to a climb (it flew into the city's
     * back towers with a 36-block look).
     */
    private static double terrainAhead(ServerLevel l, FighterJet j, int samples) {
        Vec3 f = flat(j.noseDir());
        f = f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
        double top = -1e9;
        for (int k = 0; k <= samples; k++) {
            double g = ground(l, j.getX() + f.x * 12 * k, j.getZ() + f.z * 12 * k);
            if (!Double.isNaN(g)) top = Math.max(top, g);
        }
        return top < -1e8 ? j.getY() - 40 : top;
    }

    private static void jet(ServerLevel l, Unit u, FighterJet j, long now) {
        if (hasPlayer(j)) return;
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        double floor = WarBuild.cityCentre.getY();
        double ahead = terrainAhead(l, j, 8);
        float safety = (float) ((ahead + 22) - j.getY());   // > 0: too low for the ground ahead
        switch (u.stage) {
            case J_WAIT -> {
                Vec3 at = base(61, 1, 80);
                float yaw = WarBuild.worldYaw(180f);
                j.snapTo(at.x, at.y, at.z, yaw, 0f);
                j.setYBodyRot(yaw); j.setYHeadRot(yaw);
                j.setDeltaMovement(Vec3.ZERO);
                j.spd = 0;
                stage(u, J_ROLL, now);
                System.out.println("[war] a jet lines up on the runway");
            }
            case J_ROLL -> {
                float yaw = WarBuild.worldYaw(180f);
                j.autopilot(yaw, j.spd >= FighterJet.LIFTOFF ? 12f : 0f, 1f);
                if (!j.onGround() && j.getY() - ground(l, j.getX(), j.getZ()) > 10) stage(u, J_CLIMB, now);
            }
            case J_CLIMB -> {
                Vec3 d = flat(c.subtract(j.position()));
                j.autopilot(yawTo(d), Math.max(jetAlt(j, floor + 70, 18f), safety > 0 ? 20f : -90f), 0.8f);
                if (d.length() < 240) { pickJetTarget(u, j); stage(u, J_RUN, now); }
            }
            case J_RUN -> {
                if (!targetOk(u.target)) { pickJetTarget(u, j); if (u.target == null) { circle(j, c, floor + 70, safety); break; } }
                Vec3 tp = u.target.position();
                Vec3 d = tp.subtract(j.position());
                double dh = d.horizontalDistance();
                double agl = j.getY() - ground(l, j.getX(), j.getZ());
                float yaw = yawTo(d);
                float off = Math.abs(Mth.wrapDegrees(yaw - j.getYRot()));
                float pitch;
                if (dh > 200 || off > 35) pitch = jetAlt(j, tp.y + 45, 15f);
                else pitch = (float) Mth.clamp(Math.toDegrees(Math.atan2(tp.y + 1 - j.getY(), dh)), -24, 2);
                if (safety > 0) pitch = Math.max(pitch, 25f);
                pitch += separation(u, j);
                if (safety > 6) { u.rounds = 0; stage(u, J_PULL, now); break; }   // high ground or towers ahead: break the run off
                // never under 34 over the city's floor near it (its towers are 18 high, the keep higher): flew into a wall tower at 89
                if (j.getY() < floor + 40 && hdist(j.position(), c) < 170) pitch = Math.max(pitch, j.getY() < floor + 34 ? 20f : 0f);
                j.autopilot(yaw, pitch, dh > 200 ? 0.75f : 0.6f);
                Vec3 nose = j.noseDir();
                double ang = Math.toDegrees(Math.acos(Mth.clamp(nose.dot(d.normalize()), -1, 1)));
                if (dh < 160 && ang < 9 && agl > 25) {
                    j.aiFire(tp.add(0, u.target.getBbHeight() * 0.5, 0));
                    u.rounds++;
                    if ((u.target instanceof SiegeEngine || u.target instanceof net.minecraft.world.entity.animal.golem.IronGolem) && dh < 150 && dh > 40 && ang < 4) j.fireMissile(u.target);
                }
                if (agl < 32 || u.rounds >= 40 || dh < 28 && u.rounds > 0) {
                    if (u.rounds >= 5) { u.passes++; jetPasses++; maxJetPasses = Math.max(maxJetPasses, u.passes); }
                    u.rounds = 0;
                    stage(u, J_PULL, now);
                }
            }
            case J_PULL -> {
                j.autopilot(j.getYRot(), safety > 0 ? 32f : 24f, 1f);
                if (j.getY() > floor + 58 || now - u.stageAt > 90) stage(u, J_OUT, now);
            }
            case J_OUT -> {
                Vec3 away = flat(j.position().subtract(c));
                away = away.lengthSqr() < 1 ? new Vec3(0, 0, 1) : away.normalize();
                Vec3 e = c.add(away.scale(230));
                j.autopilot(yawTo(e.subtract(j.position())), Math.max(jetAlt(j, floor + 70, 15f), safety > 0 ? 20f : -90f), 0.85f);
                if (hdist(j.position(), c) > 205 || now - u.stageAt > 400) { pickJetTarget(u, j); stage(u, J_RUN, now); }
            }
            default -> {}
        }
    }

    private static void stage(Unit u, int st, long now) { u.stage = st; u.stageAt = now; }

    private static float separation(Unit u, FighterJet j) {
        float add = 0f;
        for (Unit o : UNITS) {
            if (o == u || o.role != Role.JET || !o.alive()) continue;
            if (o.e.distanceToSqr(j) < 30 * 30 && o.e.getId() < j.getId()) add += 8f;
        }
        return Math.min(add, 16f);
    }

    private static void circle(FighterJet j, Vec3 c, double alt, float safety) { circle(j, c, 150, alt, safety); }

    private static void circle(FighterJet j, Vec3 c, double rad, double alt, float safety) {
        Vec3 r = flat(j.position().subtract(c));
        r = r.lengthSqr() < 1 ? new Vec3(1, 0, 0) : r.normalize();
        Vec3 tangent = new Vec3(-r.z, 0, r.x);
        Vec3 want = c.add(r.scale(rad)).add(tangent.scale(rad * 0.4));
        j.autopilot(yawTo(want.subtract(j.position())), Math.max(jetAlt(j, alt, 15f), safety > 0 ? 20f : -90f), 0.7f);
    }

    private static void pickJetTarget(Unit u, FighterJet j) {
        // engines and golems first, then the biggest group; never villagers; within 160 of the city's part it heads for
        LivingEntity best = null;
        double bs = -1e18;
        Vec3 p = j.position();
        for (LivingEntity e : CITY) {
            if (!e.isAlive()) continue;
            double d = hdist(p, e.position());
            double s = (e instanceof SiegeEngine ? 300 : e instanceof net.minecraft.world.entity.animal.golem.IronGolem ? 200 : 0) - d * 0.5 + rnd.nextDouble() * 60;
            if (s > bs) { bs = s; best = e; }
        }
        u.target = best;
        u.rounds = 0;
    }

    // ---- gunships
    private static void heli(ServerLevel l, Unit u, Helicopter h, long now) {
        if (h.aiPilot() == null || hasPlayer(h)) return;
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        boolean hurt = h.getHealth() < h.getMaxHealth() * 0.4f;
        if (hurt && !u.retired) { u.retired = true; retiredHelis++; h.returnBase(); System.out.println("[war] a gunship is hit hard and goes home"); return; }
        if (u.retired) {
            // never parked for good: at home it is patched up (about 4 HP a second) and goes back to the fight
            if (h.mode() == Helicopter.Mode.PARKED) {
                if ((now + u.idx) % 20 == 0) h.heal(4f);
                if (h.getHealth() >= h.getMaxHealth() * 0.9f) {
                    u.retired = false; repairedHelis++;
                    // phase 11C: sent home in the middle of a drop (men still aboard) or after it: ready for another drop
                    if (u.dropped) {
                        if (!h.hasParatroopers() && h.reloadParatroopers(l, PARA_RELOAD) > 0) paraReloads++;
                        u.dropped = !h.hasParatroopers();
                    }
                    System.out.println("[war] a gunship is repaired and flies back to the fight");
                    stage(u, 0, now);
                }
            } else if (h.mode() == Helicopter.Mode.HOVER || h.mode() == Helicopter.Mode.ORBIT) h.returnBase();
            return;
        }
        Helicopter.Mode m = h.mode();
        switch (u.stage) {
            case 0 -> { if (h.home() == null) h.setHome(h.position()); h.scramble(Helicopter.Mode.HOVER); stage(u, 1, now); }
            case 1 -> {
                if (m == Helicopter.Mode.HOVER || now - u.stageAt > 600) {
                    Vec3 toBase = flat(Vec3.atCenterOf(WarBuild.baseCentre).subtract(c)).normalize();
                    Vec3 side = new Vec3(-toBase.z, 0, toBase.x).scale((u.idx % 3 - 1) * 25);
                    h.transit(c.add(toBase.scale(80)).add(side), 35, Helicopter.Mode.HOVER);
                    stage(u, 2, now);
                }
            }
            case 2 -> { if (m == Helicopter.Mode.HOVER || now - u.stageAt > 1200) { orbit(u, h); stage(u, 3, now); } }
            case 3 -> {
                if (m != Helicopter.Mode.ORBIT) { if (m == Helicopter.Mode.HOVER) orbit(u, h); else if (m == Helicopter.Mode.PARKED) stage(u, 0, now); break; }
                // the air assault on the keep: from 7 minutes on, one gunship a minute with its paratroopers still aboard
                // (phase 11 round 2: was every third gunship from 5:30; the 3 chosen ones were often shot down first,
                // and a win at 5:57 broke the 6-minute rule)
                // phase 11C: DROP_TOGETHER gunships go in together each minute (the first that is ready opens the minute,
                // the next ready ones within 10 s join it)
                boolean ready = !u.dropped && breached && now - t0 > 20 * DROP_FROM && War.flag() != null && h.hasParatroopers();
                // phase 11C: a gunship whose paratroopers were shot in its cabin goes home for fresh ones a minute before the
                // drops start (fair run 1 of the rope version: 3 gunships went in with 3 men between them)
                if (!u.dropped && !h.hasParatroopers() && now - t0 > 20 * (DROP_FROM - 60)) {
                    u.dropped = true;
                    h.returnBase();
                    System.out.println("[war] a gunship has lost its paratroopers and goes home for more");
                    stage(u, 4, now);
                    break;
                }
                if (ready && now - lastDrop >= 1200) { lastDrop = now; dropLeft = DROP_TOGETHER; }
                if (ready && dropLeft > 0 && now - lastDrop < 200) {
                    int k = DROP_TOGETHER - dropLeft;   // 0, 1, 2: down the main street from the keep's door
                    dropLeft--;
                    u.dropped = true;
                    paraDrops++;
                    for (Entity p : h.getPassengers())
                        if (p instanceof Soldier so && so.kind() == Soldier.Kind.PARATROOPER) PARA_HOME.put(so.getUUID(), h.home() != null ? h.home() : u.home);
                    // phase 11B: in front of the keep's door, not on its roof. Up on the roof they held the flag tower
                    // while the hall's guards 32 blocks below held the hall: neither side could reach the other and the
                    // keep stayed "contested" to the end; now they land, go in and fight for the hall
                    // phase 11C: each gunship of a drop has its own spot (round 1 sent two to the same point: they pushed
                    // each other off it and hardly ever stood still long enough to drop; 2 of 16 men came down). The spots
                    // are 20 apart: gunships keep 16 from each other (Helicopter's separation push, and one climbs 9 while
                    // the other sinks 9), so 9 apart (round 3) still kept all but one from hovering still at the drop
                    // height. With Ethan's fast-ropes (the gunship hovers 13 up) they are on the open main street that
                    // runs from the keep's door to the crossroads, 11, 31 and 51 from the door
                    h.drop(ropeSpot(k));
                    System.out.println("[war] a gunship goes in to drop its paratroopers on the keep (spot " + k + ")");
                    stage(u, 4, now);
                } else if ((now - u.stageAt) % 600 < 10) orbit(u, h);   // every 30 s: the quietest place to circle
            }
            case 4 -> { if (m == Helicopter.Mode.PARKED || m == Helicopter.Mode.LAND) stage(u, 5, now); }
            default -> {
                if (m == Helicopter.Mode.PARKED) {
                    // home again: back to the fight; phase 11C: with a full cabin of fresh paratroopers from the base for another drop
                    // (before, each gunship dropped once: 16 men for the whole war; 2 a gunship died one by one at the keep's door)
                    if (u.dropped && !h.hasParatroopers()) {
                        int n = h.reloadParatroopers(l, PARA_RELOAD);
                        if (n > 0) { u.dropped = false; paraReloads++; System.out.println("[war] a gunship takes " + n + " fresh paratroopers on board at the base"); }
                    }
                    stage(u, 0, now);
                }
            }
        }
    }

    private static void orbit(Unit u, Helicopter h) {
        Vec3[] spots = {city(0, 0, 0), city(0, 0, 60), city(-50, 0, 30), city(50, 0, 30), city(0, 0, -40)};
        Vec3 best = spots[0];
        int fewest = Integer.MAX_VALUE;
        int start = rnd.nextInt(spots.length);
        for (int k = 0; k < spots.length; k++) {
            Vec3 s = spots[(start + k) % spots.length];
            int n = 0;
            for (LivingEntity e : CITY) if (e instanceof ethan.warmachines.entity.VillageBallista && e.isAlive() && hdist(e.position(), s) < 55) n++;
            if (n < fewest) { fewest = n; best = s; }
        }
        if (u.orbitCentre != null && hdist(u.orbitCentre, best) < 1 && h.mode() == Helicopter.Mode.ORBIT) return;
        u.orbitCentre = best;
        h.orbit(best, 40, 30 + (u.idx % 4) * 5, u.idx * Math.PI * 2 / 10.0);
    }

    // ------------------------------------------------------------------ phase 11C: the reinforcement wave
    /*
     * Ethan's story arc (phase 11C): the army goes in strong, the city's engines, golems and walls turn it, and when the
     * army is really losing a big second wave comes from the base: two jets first, then two gunships whose paratroopers
     * fast-rope down outside the gate, then a column down the road (tanks, gun Humvees, troop trucks with 10 soldiers
     * each), with a horn call and "Reinforcements are coming in!" for everyone. Never before minute 3, at most once a
     * war, never for an army that is doing as well as the city or better.
     */
    public static final String REINF_TAG = "war_reinf";
    /** Not before this many seconds into the war. */
    public static final int REINF_FROM = 180;
    /** The army is losing when its attackers are under this share of its start and under the city's own share. */
    // phase 14 (fair runs with the city no longer slaughtered: the army stalled at 45 to 52% of its attackers, never under
    // 45%, and the city held to 12:00 with no wave): the wave comes under 55%
    public static final double REINF_RATIO = 0.55;
    /** The wave in the order it leaves the base: j jet, h gunship (4 paratroopers), t tank, g gun Humvee, r troop truck (10 soldiers). */
    public static final String REINF_PLAN = "jjhhtgrtgr";
    public static final int REINF_TRUCK = 10;
    public static volatile long reinfAt = -1, reinfAtSecs = -1;
    public static volatile String reinfWhy = "";
    public static volatile int reinfCalls, reinfSpawned, reinfArrived, reinfKills, attStart, reinfRemoved;
    public static volatile double reinfArmyShare = -1, reinfCityShare = -1;
    public static volatile int reinfFlagPct = -1;
    private static int reinfNext;
    private static long reinfLast;
    private static final Set<UUID> REINF_SEEN = new HashSet<>();

    /** Below this share of its own start the city is all but beaten: the army is winning and gets no help. */
    public static final double REINF_CITY_BEATEN = 0.10;

    /**
     * Why the army gets its reinforcements now, or null (no help): a pure rule, so the self-test can try it on numbers.
     * Winning (no help): the flag half taken or more, or the city down to a tenth of its fighters. Losing: the army's
     * attackers under REINF_RATIO of its start, or the gate still standing after 5 minutes. (Fair run 1 of the rope
     * version: the army fell to 36% but the city to 6%, so a rule that compared the two shares never called the wave,
     * and the city still held the keep to 12:00 with 7 men; how many are left is not who is winning.)
     */
    public static String reinforceWhy(long secs, int att, int start, int city, int cityMax, boolean breached, int flagPct) {
        if (secs < REINF_FROM || start <= 0 || cityMax <= 0 || att < 0 || city < 0) return null;
        double a = att / (double) start, c = city / (double) cityMax;
        if (flagPct >= 50 || c <= REINF_CITY_BEATEN) return null;   // winning: no help
        if (a < REINF_RATIO)
            return String.format(Locale.ROOT, "the army is down to %d of its %d attackers (%.0f%%) and the city holds (%d of %d fighters, the flag %d%%)", att, start, a * 100, city, cityMax, flagPct);
        if (secs >= 300 && !breached)
            return String.format(Locale.ROOT, "the gate still stands after %d s (the army at %.0f%%, the city at %.0f%%)", secs, a * 100, c * 100);
        return null;
    }

    /** Phase 11C, the self-test's wave picture only (BCTEST_WAVE=1): call the wave now, whatever the numbers (once a war). */
    public static void forceReinforcements(net.minecraft.server.MinecraftServer server, String why) {
        ServerLevel l = server.overworld();
        long now = l.getGameTime();
        if (reinfCalls > 0 || WarBuild.baseCentre == null || !War.active()) return;
        reinfCalls++;
        reinfAt = now;
        reinfAtSecs = (now - t0) / 20;
        reinfWhy = why;
        // the shares at the call, as the wave's own rule records them (T-F7 read -100% for a called wave)
        if (attStart > 0) reinfArmyShare = attackers / (double) attStart;
        if (citySeenMax > 0 && cityFighters >= 0) reinfCityShare = cityFighters / (double) citySeenMax;
        reinfFlagPct = Flag.progress * 100 / Flag.FULL;
        reinfLast = now - 1000;
        System.out.println("[war] reinforcements: " + why + " (" + reinfAtSecs / 60 + ":" + String.format(Locale.ROOT, "%02d", reinfAtSecs % 60) + " into the war, called)");
        server.getPlayerList().broadcastSystemMessage(net.minecraft.network.chat.Component.literal("Reinforcements are coming in!")
                .withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD), false);
        WarSounds.reinforcements(server, Vec3.atCenterOf(WarBuild.baseCentre));
    }

    private static void checkReinforce(ServerLevel l, long now) {
        long secs = (now - t0) / 20;
        if (secs <= 60) { attStart = Math.max(attStart, attackers); return; }   // the army's start: the most attackers in its first minute
        if (reinfCalls > 0 || cityFighters < 0 || WarBuild.baseCentre == null) return;
        int flagPct = Flag.progress * 100 / Flag.FULL;
        String why = reinforceWhy(secs, attackers, attStart, cityFighters, citySeenMax, breached, flagPct);
        if (why == null) return;
        reinfCalls++;
        reinfAt = now;
        reinfAtSecs = secs;
        reinfWhy = why;
        reinfArmyShare = attackers / (double) attStart;
        reinfCityShare = cityFighters / (double) citySeenMax;
        reinfFlagPct = flagPct;
        reinfNext = 0;
        reinfLast = now - 1000;
        System.out.println("[war] reinforcements: " + why + " (" + secs / 60 + ":" + String.format(Locale.ROOT, "%02d", secs % 60) + " into the war)");
        l.getServer().getPlayerList().broadcastSystemMessage(net.minecraft.network.chat.Component.literal("Reinforcements are coming in!")
                .withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD), false);
        WarSounds.reinforcements(l.getServer(), Vec3.atCenterOf(WarBuild.baseCentre));
    }

    /** The wave leaves the base one machine every 2.5 s (the road's start must be clear of the one before, up to 20 s). */
    private static void reinfSpawn(ServerLevel l, long now) {
        if (reinfAt < 0 || reinfNext >= REINF_PLAN.length() || now - reinfLast < 50) return;
        char c = REINF_PLAN.charAt(reinfNext);
        Vec3 gate = base(-40, 1, -114);
        double gy = ground(l, gate.x, gate.z);
        if (Double.isNaN(gy)) return;
        Vec3 first = road().get(0);
        Vec3 dir = flat(first.subtract(gate));
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        float yaw = yawTo(dir);
        Vec3 at = new Vec3(gate.x, gy + 0.1, gate.z);
        boolean air = c == 'j' || c == 'h';
        if (!air && now - reinfLast < 400)
            for (Unit u : UNITS) if (u.alive() && isGround(u) && hdist(u.e.position(), gate) < 9) return;   // the last one still at the start
        int k = 0;
        for (int i = 0; i < reinfNext; i++) if (REINF_PLAN.charAt(i) == c) k++;   // the k-th of its kind in the wave
        Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(k % 2 == 0 ? -14 : 14);
        double floor = WarBuild.cityCentre.getY();
        switch (c) {
            case 'j' -> {
                FighterJet j = ModEntities.FIGHTER_JET.create(l, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (j == null) break;
                Vec3 p = at.add(side).add(dir.scale(-30));
                j.snapTo(p.x, Math.max(gy + 50, floor + 70), p.z, yaw, 0f);
                j.setYBodyRot(yaw); j.setYHeadRot(yaw);
                l.addFreshEntity(j);
                pilotFor(l, j);
                j.spd = FighterJet.CRUISE;
                j.setDeltaMovement(dir.scale(FighterJet.CRUISE));
                Unit u = reinfAdd(j, Role.JET);
                stage(u, J_CLIMB, now);
            }
            case 'h' -> {
                Vec3 p = at.add(side).add(0, 30, 0);
                Helicopter h = Helicopter.spawnGunship(l, p, yaw, false, null);
                if (h == null) break;
                h.reloadParatroopers(l, 2);   // 4 paratroopers
                Vec3 pad = base(k % 2 == 0 ? -9 : 11, 1, -31);   // home: the parade ground (the drill rows have gone to the war)
                h.setHome(pad);
                Unit u = reinfAdd(h, Role.HELI);
                for (Entity e : h.getPassengers()) {
                    e.addTag(REINF_TAG);
                    if (e instanceof Soldier so && so.kind() == Soldier.Kind.PARATROOPER) PARA_HOME.put(so.getUUID(), pad);
                }
                // straight in: the men fast-rope down outside the gate, by the tanks' line; then home, 2 fresh men, the keep drops
                u.dropped = true;
                h.drop(city(k % 2 == 0 ? -25 : 25, 1, 145));
                stage(u, 4, now);
            }
            case 't' -> {
                Tank t = ModEntities.TANK.create(l, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (t == null) break;
                t.snapTo(at.x, at.y, at.z, yaw, 0f);
                t.setYBodyRot(yaw); t.setYHeadRot(yaw);
                l.addFreshEntity(t);
                reinfRoad(reinfAdd(t, Role.TANK));
            }
            case 'g' -> {
                Humvee hv = Humvee.spawn(l, at, yaw, true, k % 2 == 0 ? Humvee.TAN : Humvee.OLIVE, true, 0);
                if (hv == null) break;
                reinfRoad(reinfAdd(hv, Role.GUN_HUMVEE));
                for (Entity e : hv.getPassengers()) if (e instanceof Soldier so) reinfAdd(so, Role.TROOP);
            }
            case 'r' -> {
                TroopTruck tr = TroopTruck.spawn(l, at, yaw, 0);
                if (tr == null) break;
                Soldier.Kind[] kinds = {Soldier.Kind.RIFLEMAN, Soldier.Kind.GUNNER, Soldier.Kind.RIFLEMAN, Soldier.Kind.RIFLEMAN, Soldier.Kind.GUNNER,
                        Soldier.Kind.RIFLEMAN, Soldier.Kind.MEDIC, Soldier.Kind.RIFLEMAN, Soldier.Kind.GUNNER, Soldier.Kind.ENGINEER};
                List<Soldier> men = new ArrayList<>();
                for (int i = 0; i < REINF_TRUCK; i++) {
                    Soldier so = Soldier.spawn(l, at, kinds[i % kinds.length], BlockPos.containing(at));
                    if (so != null) men.add(so);
                }
                tr.load(men);
                reinfRoad(reinfAdd(tr, Role.TRANSPORT));
                for (Soldier so : men) { if (so.getVehicle() == null) so.discard(); else reinfAdd(so, Role.TROOP); }
            }
            default -> {}
        }
        reinfNext++;
        reinfLast = now;
        if (reinfNext == REINF_PLAN.length()) System.out.println("[war] reinforcements: the whole wave is out (" + reinfSpawned + " units)");
    }

    private static Unit reinfAdd(Entity e, Role r) {
        e.addTag(REINF_TAG);
        Unit u = add(e, r);
        if (r == Role.TROOP) u.line = lineNext++;   // phase 11D: a place in the squads and the bounding groups
        reinfSpawned++;
        return u;
    }

    /** A machine of the wave starts at the base's gate: straight down the road. */
    private static void reinfRoad(Unit u) {
        u.route.clear();
        u.route.addAll(road());
        u.wp = 0;
        u.stage = 0;
        // phase 11D, the pincer: the wave's machines come round the road's end by two routes, left and right in turn
        if (u.role == Role.TANK || u.role == Role.GUN_HUMVEE || u.role == Role.TRANSPORT) Tactics.pincer(u, u.e.level().getGameTime());
    }

    /** After the war the wave goes back where it came from: each of its units is taken off once no player is within 64. */
    private static void reinfGoHome(ServerLevel l) {
        for (Unit u : UNITS) {
            // phase 11E: a unit that got home (done) while a player was near is taken off too, once he has gone
            // (before, a done unit was skipped for good and stayed until the next war's start)
            if (u.e == null || !u.e.entityTags().contains(REINF_TAG)) continue;
            if (!u.alive()) {
                Entity e = l.getEntity(u.id);   // unloaded and loaded again as a new object
                if (e == null || !e.isAlive() || e.isRemoved()) continue;
                u.e = e;
            }
            Entity root = u.e.getRootVehicle();
            if (l.getNearestPlayer(root.getX(), root.getY(), root.getZ(), 64, false) != null) continue;
            reinfRemove(root);
            u.done = true;
        }
    }

    private static void reinfRemove(Entity e) {
        List<Entity> ps = new ArrayList<>();
        for (Entity p : e.getIndirectPassengers()) ps.add(p);
        for (Entity p : ps) if (!(p instanceof Player)) { p.discard(); reinfRemoved++; }
        if (!(e instanceof Player)) { e.discard(); reinfRemoved++; }
    }

    /** The wave's first machine on the road (for the self-test's picture), or null. */
    public static Entity reinfLead() {
        // a machine of the wave (tank, Humvee, truck) still on the road, more than 120 from the gate: the one with the most of the wave around it
        Entity best = null;
        int bn = -1;
        Vec3 go = gateOut();
        for (Unit u : UNITS) {
            if (!u.alive() || u.done || !(u.role == Role.TANK || u.role == Role.GUN_HUMVEE || u.role == Role.TRANSPORT) || !u.e.entityTags().contains(REINF_TAG)) continue;
            if (hdist(u.e.position(), go) < 120) continue;
            int n = 0;
            for (Unit o : UNITS) if (o != u && o.alive() && o.e.getVehicle() == null && o.e.entityTags().contains(REINF_TAG) && o.e.distanceTo(u.e) < 35) n++;
            if (n > bn) { bn = n; best = u.e; }
        }
        return best;
    }

    /** Phase 11C (the self-test's picture of the wave arriving): {middle, (count, machines, 0)} of the wave's machines and men on foot
     *  within 80 of the gate's outside (a man in a truck counts as his truck), or null if none. */
    public static Vec3[] reinfAtGate() {
        Vec3 go = gateOut(), m = Vec3.ZERO;
        int n = 0, mach = 0;
        for (Unit u : UNITS)
            if (u.alive() && !u.done && u.e.getVehicle() == null && u.e.entityTags().contains(REINF_TAG) && u.role != Role.JET && u.role != Role.HELI
                    && hdist(u.e.position(), go) < 80) { m = m.add(u.e.position()); n++; if (isGround(u)) mach++; }
        return n == 0 ? null : new Vec3[]{m.scale(1.0 / n), new Vec3(n, mach, 0)};
    }

    /** Phase 11C (the self-test's picture of the wave): {camera, look-at, (machines in clear view, 0, 0)}. Around each machine
     *  of the wave on the road (more than 120 from the gate), cameras 30 and 45 to either side of the road, 15 or 25 up (in
     *  the open air): the one that sees the most of the wave's machines within 70 (a clear line to each), looking at the
     *  middle of those; null if none of it is on the road. */
    public static Vec3[] reinfView(ServerLevel l) {
        List<Vec3> r = road();
        Vec3 go = gateOut();
        List<Entity> ms = new ArrayList<>();
        for (Unit u : UNITS)
            if (u.alive() && !u.done && u.e.getVehicle() == null && isGround(u) && u.e.entityTags().contains(REINF_TAG) && hdist(u.e.position(), go) >= 120) ms.add(u.e);
        if (ms.isEmpty()) return null;
        Vec3[] best = null;
        int bn = -1;
        for (Entity c : ms) {
            int bi = 0;
            for (int i = 1; i < r.size(); i++) if (hdist(r.get(i), c.position()) < hdist(r.get(bi), c.position())) bi = i;
            Vec3 dir = flat(r.get(Math.min(r.size() - 1, bi + 1)).subtract(r.get(Math.max(0, bi - 1))));
            dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            for (int sgn : new int[]{1, -1}) for (int off : new int[]{30, 45}) for (int up : new int[]{15, 25}) {
                Vec3 h = c.position().add(side.scale(off * sgn)).add(dir.scale(10));
                double g = ground(l, h.x, h.z);
                Vec3 cam = new Vec3(h.x, Math.max(c.getY() + up, Double.isNaN(g) ? 0 : g + 6), h.z);
                if (!l.getBlockState(BlockPos.containing(cam)).isAir()) continue;
                Vec3 m = Vec3.ZERO;
                int n = 0;
                for (Entity o : ms) {
                    if (o.distanceTo(c) > 70) continue;
                    Vec3 tp = o.position().add(0, o.getBbHeight() * 0.6, 0);
                    if (l.clip(new net.minecraft.world.level.ClipContext(cam, tp, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, o)).getType()
                            != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                    m = m.add(tp); n++;
                }
                if (n > bn) { bn = n; best = new Vec3[]{cam, m.scale(1.0 / Math.max(1, n)), new Vec3(n, 0, 0)}; }
            }
        }
        if (best != null && bn == 0) best[1] = ms.get(0).position().add(0, 1.5, 0);
        return best;
    }

    // ------------------------------------------------------------------ the city's fighters, targets, the end
    private static void refreshCity(ServerLevel l, long now) {
        BlockPos cc = WarBuild.cityCentre;
        if (!l.isPositionEntityTicking(cc) && !l.hasChunkAt(cc)) return;
        Vec3 c = Vec3.atCenterOf(cc);
        CITY.clear();
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(250, 90, 250), e -> e.isAlive() && !e.isSpectator()
                && Side.of(e) == Side.Team.CITY && !(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager)))
            if (hdist(e.position(), c) <= 250) CITY.add(e);
        cityFighters = CITY.size();
        citySeenMax = Math.max(citySeenMax, CITY.size());
        cityAt = now;
    }

    /** The city's fighter to shoot at within range of p: engines, golems, then the nearest (never a villager). */
    static LivingEntity pickCityTarget(Vec3 p, double range, boolean heavy) { return pickCityTarget(p, range, heavy, null); }

    static LivingEntity pickCityTarget(Vec3 p, double range, boolean heavy, java.util.Set<Integer> skip) {
        LivingEntity best = null;
        double bs = -1e18;
        for (LivingEntity e : CITY) {
            if (!e.isAlive() || skip != null && skip.contains(e.getId())) continue;
            double d = e.position().distanceTo(p);
            if (d > range) continue;
            double s = -d + (heavy ? (e instanceof SiegeEngine ? 200 : e instanceof net.minecraft.world.entity.animal.golem.IronGolem ? 120 : 0) : 0);
            if (warLevel != null && Tactics.revealed(e, warLevel.getGameTime())) s += 15;   // phase 11D: spotted by a jet, sniper or flare
            if (s > bs) { bs = s; best = e; }
        }
        return best;
    }

    private static int countNear(Vec3 p, double r) {
        int n = 0;
        for (LivingEntity e : CITY) if (e.isAlive() && e.position().distanceToSqr(p) < r * r) n++;
        return n;
    }

    /** The gate is breached when both the portcullis and the doors have a 3 x 3 hole (or are gone). */
    private static void checkBreach(ServerLevel l, long now) {
        if (breached) return;
        BlockPos pc = BlockPos.containing(portcullis());
        if (!l.hasChunkAt(pc)) return;
        if (hole(l, 105) && hole(l, 99)) {
            breached = true;
            breachAt = now;
            breachedBy = chargesBlown > 0 ? "an engineer's charge" : "tank fire";
            System.out.println("[war] the gate is breached (" + breachedBy + ") after " + (now - t0) / 20 + " s");
            l.getServer().getPlayerList().broadcastSystemMessage(net.minecraft.network.chat.Component.literal("The city's gate is breached!").withStyle(net.minecraft.ChatFormatting.GOLD), false);
        }
    }

    private static boolean hole(ServerLevel l, int lz) {
        for (int x0 = -4; x0 <= 2; x0++) {
            boolean open = true;
            for (int x = x0; x <= x0 + 2 && open; x++) for (int y = 1; y <= 3 && open; y++) {
                BlockPos p = BlockPos.containing(city(x, WarBuild.cityCentre.getY() == 0 ? y : y, lz).add(0, 0.01, 0));
                p = new BlockPos(p.getX(), WarBuild.cityCentre.getY() + y, p.getZ());
                if (!l.getBlockState(p).getCollisionShape(l, p).isEmpty()) open = false;
            }
            if (open) return true;
        }
        return false;
    }

    private static void checkEnd(MinecraftServer server, ServerLevel l, long now) {
        int att = 0, mil = 0;
        Vec3 go = reinfAt >= 0 ? gateOut() : null;
        for (Unit u : UNITS) {
            if (!u.alive()) continue;
            mil++;
            if (go != null && hdist(u.e.position(), go) < 150 && u.e.entityTags().contains(REINF_TAG) && REINF_SEEN.add(u.id)) reinfArrived = REINF_SEEN.size();
            switch (u.role) {
                case TANK, BAY_TANK, BIG_TANK -> att++;
                case TROOP, SNIPER -> att++;
                // phase 11E: a rider who is a unit of his own (the foot troops boarded at the start) is counted once, as a
                // troop above; only riders who are not units count with their machine (they were counted twice before)
                case GUN_HUMVEE -> { var g = ((Humvee) u.e).gunner(); if (g != null && !BY_ID.containsKey(g.getUUID())) att++; }
                case TRANSPORT -> { for (Soldier s : ((Transport) u.e).soldiersAboard()) if (!BY_ID.containsKey(s.getUUID())) att++; }
                default -> {}
            }
        }
        // soldiers that joined later (paratroopers, the big tank's crew on foot, reinforcements by radio)
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        for (Soldier s : l.getEntitiesOfClass(Soldier.class, new AABB(c, c).inflate(300, 120, 300), s -> s.isAlive() && s.kind() != Soldier.Kind.PILOT))
            if (!BY_ID.containsKey(s.getUUID()) && !(s.getVehicle() instanceof Helicopter)) {
                att++;
                // phase 11C: a paratrooper of a drop who is down joins the attack (before, nobody led him after landing:
                // he walked to the city unit nearest his landing spot and stood there); the manager sends him into the hall
                if (s.kind() == Soldier.Kind.PARATROOPER && s.landedAt >= 0 && s.getVehicle() == null && PARA_HOME.containsKey(s.getUUID())) joinAttack(s, PARA_HOME.get(s.getUUID()), now);
            }
        attackers = att;
        militaryAlive = mil;
        lastWarSecs = (now - t0) / 20;
        if (cityAt > 0 && now - cityAt < 60 && citySeenMax > 0 && cityFighters == 0 && now - t0 > 600) {
            War.victory(server, "Stonehaven's defenders are beaten.");
            return;
        }
        if (att == 0 && now - t0 > 600) {
            boolean playerFighting = false;
            for (var p : server.getPlayerList().getPlayers())
                if (p.isAlive() && !p.isSpectator() && !p.isCreative() && hdist(p.position(), c) < 300) playerFighting = true;
            if (!playerFighting) War.defeat(server, "The army's ground forces are destroyed.");
        }
    }

    /** Phase 11C: a landed paratrooper becomes one of the army's troops (home: his gunship's pad, where he goes after the war). */
    private static void joinAttack(Soldier s, Vec3 home, long now) {
        PARA_HOME.remove(s.getUUID());
        if (home == null) home = s.position();
        boolean tagged = false;
        for (String tag : s.entityTags()) if (tag.startsWith("warhome:")) tagged = true;
        if (!tagged) {
            s.addTag("war_unit");
            s.addTag(String.format(Locale.ROOT, "warhome:%.2f,%.2f,%.2f,%.1f,%s", home.x, home.y, home.z, 0f, "GUARD:0"));
        }
        Unit u = add(s, Role.TROOP);
        u.stageAt = now;
        u.musterUntil = now + PARA_MUSTER;
        parasJoined++;
        System.out.println("[war] a paratrooper is down and joins the attack on the keep (" + parasJoined + " so far) at " + s.blockPosition().toShortString());
    }

    private static void minuteLine(ServerLevel l, long now) {
        int[] n = new int[Role.values().length];
        for (Unit u : UNITS) if (u.alive()) n[u.role.ordinal()]++;
        String s = String.format(Locale.ROOT, "[war] minute %d: military %d (attackers %d: tanks %d, big tank %d, troops %d, jets %d, gunships %d), city fighters %d, breached %s, jet passes %d, flag %d%%",
                (now - t0) / 1200, militaryAlive, attackers, n[Role.TANK.ordinal()] + n[Role.BAY_TANK.ordinal()], n[Role.BIG_TANK.ordinal()], n[Role.TROOP.ordinal()] + n[Role.SNIPER.ordinal()],
                n[Role.JET.ordinal()], n[Role.HELI.ordinal()], cityFighters, breached, jetPasses, Flag.progress * 100 / Flag.FULL);
        // where the fight is: troops inside the walls, the nearest of ours to the flag, and who stands at the flag
        int inside = 0; double nearest = 1e9;
        Vec3 fl = War.flag() == null ? null : Vec3.atCenterOf(War.flag());
        for (Unit u : UNITS) {
            if (!u.alive() || u.e.getVehicle() != null || !(u.role == Role.TROOP || u.role == Role.SNIPER)) continue;
            double[] lc = local(false, u.e.position());
            if (Math.abs(lc[0]) < 99 && Math.abs(lc[1]) < 99) inside++;
            if (fl != null) nearest = Math.min(nearest, hdist(u.e.position(), fl));
        }
        s += String.format(Locale.ROOT, " | troops inside %d, nearest to the flag %.0f, at the flag ours %d / city %d, hops %d, keep guards %d (rallies %d)", inside, nearest > 1e8 ? -1 : nearest, Flag.lastMil, Flag.lastCity, hops,
                KeepDefence.guardsNow, KeepDefence.rallies);
        // where the first 6 troops on foot are (city frame) and what they do: for tuning the push into the city
        StringBuilder w = new StringBuilder();
        int shown = 0;
        for (Unit u : UNITS) {
            if (shown >= 6 || !u.alive() || u.role != Role.TROOP || u.e.getVehicle() != null) continue;
            double[] lc = local(false, u.e.position());
            Soldier so = (Soldier) u.e;
            w.append(String.format(Locale.ROOT, " (%s %.0f,%.0f y%.0f %s %s%s)", so.kind().name().toLowerCase(Locale.ROOT), lc[0], lc[1], u.e.getY(), u.why, so.mode(), so.advanceTarget() == null ? "" : String.format(Locale.ROOT, "->%.0f,%.0f", local(false, so.advanceTarget())[0], local(false, so.advanceTarget())[1])));
            shown++;
        }
        s += " | troops at" + w;
        s += " | paratrooper drops " + paraDrops + ", took a rope " + (Helicopter.drops - jumps0) + ", hit on the way down " + (Soldier.paraHurt - paraHurt0) + ", down " + (Soldier.paraLanded - paraLanded0) + ", joined " + parasJoined + ", gunships reloaded " + paraReloads + ", went in after gathering " + squadsIn;
        s += " | reinforcements " + (reinfAt < 0 ? "not called" : "called at " + (reinfAt - t0) / 1200 + ":" + String.format(Locale.ROOT, "%02d", (reinfAt - t0) / 20 % 60)
                + ", " + reinfSpawned + " out, " + reinfArrived + " at the city, their kills " + reinfKills);
        s += " | kills " + KILLS + " | city hits eased " + Shooting.cityBlastCapped;
        s += " | " + Tactics.counts();
        s += " | loose items settled " + ItemSweep.lastSeen + ", merged into fuller stacks " + ItemSweep.merged;
        s += " | path searches put off " + PathThrottle.recomputesDelayed + ", chase paths kept " + PathThrottle.chaseKept;
        minutes.add(s);
        lastLine = s;
        System.out.println(s);
    }

    /** Who killed whom in this war (the minute lines and the fairness report): "city:<killer>" and "army:<killer>". */
    public static final Map<String, Integer> KILLS = Collections.synchronizedMap(new TreeMap<>());
    public static void onDeath(LivingEntity dead, net.minecraft.world.damagesource.DamageSource src) {
        if (!running || dead instanceof net.minecraft.world.entity.npc.villager.AbstractVillager) return;
        Side.Team side = Side.of(dead);
        boolean ours = dead.entityTags().contains("war_unit") || dead instanceof Soldier;
        if (side != Side.Team.CITY && !ours) return;
        Entity k = src.getEntity() != null ? src.getEntity() : src.getDirectEntity();
        if (k != null && k.getVehicle() != null) k = k.getVehicle();
        if (!ours && (k != null && k.entityTags().contains(REINF_TAG) || src.getEntity() != null && src.getEntity().entityTags().contains(REINF_TAG))) reinfKills++;
        String who = k == null ? src.getMsgId() : k.getType().toShortString();
        if (k != null && src.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) who += " blast";
        KILLS.merge((ours ? "army:" : "city:") + who, 1, Integer::sum);
    }

    // ------------------------------------------------------------------ chunk tickets
    private static void ticket(ServerLevel l, double x, double z, int r, Set<Long> done) {
        int cx = Mth.floor(x) >> 4, cz = Mth.floor(z) >> 4;
        if (!done.add(ChunkPos.pack(cx, cz) * 31 + r)) return;
        l.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, new ChunkPos(cx, cz), r);
    }

    private static void cityTickets(ServerLevel l, Set<Long> done) {
        Vec3 c = Vec3.atCenterOf(WarBuild.cityCentre);
        ticket(l, c.x, c.z, 9, done);
        Vec3 g = city(0, 0, 150);
        ticket(l, g.x, g.z, 5, done);
    }

    private static void unitTicket(ServerLevel l, Unit u, Set<Long> done) {
        Entity e = u.e;
        if (e.getVehicle() != null) return;
        boolean moving = u.role == Role.JET ? u.stage != J_WAIT && u.stage != J_PARKED : u.role != Role.POST && u.role != Role.HOWITZER || running && u.role == Role.HOWITZER;
        if (!moving) return;
        if (u.role == Role.HELI) return;   // the helicopter holds its own
        ticket(l, e.getX(), e.getZ(), 3, done);
        if (u.role == Role.JET) {
            Vec3 a = e.position().add(flat(((FighterJet) e).noseDir()).scale(60));
            ticket(l, a.x, a.z, 3, done);
        }
    }

    // ------------------------------------------------------------------ the end: everyone home
    private static void end(ServerLevel l, long now) {
        running = false;
        KeepDefence.reset();
        WarPlan.end();
        System.out.println("[war] the war is over (" + War.lastResult + "): everyone goes home");
        for (Unit u : UNITS) {
            u.target = null;
            if (!u.alive()) continue;
            switch (u.role) {
                case JET -> { if (u.stage == J_WAIT) u.done = true; else stage(u, J_HOME, now); }
                case HELI -> { if (u.stage == 0 && ((Helicopter) u.e).mode() == Helicopter.Mode.PARKED) u.done = true; else ((Helicopter) u.e).returnBase(); u.stage = 20; }
                case TANK, BAY_TANK, BIG_TANK, TRANSPORT, GUN_HUMVEE -> { if (now < u.departAt) { u.done = true; dismount(u); } else homeRoute(u); }
                case TROOP, SNIPER, PILOT -> { u.lastOrder = null; u.stage = 20; u.route.clear(); u.wp = 0; u.progTarget = null; }
                default -> u.done = true;
            }
        }
    }

    /** The way back: out of the city by the gate if inside, the road, the base gate, then the machine's own way in. */
    private static void homeRoute(Unit u) {
        u.route.clear();
        u.wp = 0;
        double[] lc = local(false, u.e.position());
        if (Math.abs(lc[0]) < 99 && Math.abs(lc[1]) < 99) { u.route.add(gateIn()); u.route.add(gateOut()); }
        List<Vec3> r = road();
        Collections.reverse(r);
        double[] lb = local(true, u.e.position());
        boolean inBase = Math.abs(lb[0]) < 74 && Math.abs(lb[1]) < 99;
        if (!inBase) {
            // from the nearest road point on
            int k = 0;
            double bd = 1e18;
            for (int i = 0; i < r.size(); i++) { double d = hdist(r.get(i), u.e.position()); if (d < bd) { bd = d; k = i; } }
            u.route.addAll(r.subList(k, r.size()));
            if (!u.e.entityTags().contains(REINF_TAG)) {   // the wave's machines came from the base's gate: back there
                List<Vec3> in = baseExit(u.home, u.role == Role.BIG_TANK);
                Collections.reverse(in);
                u.route.addAll(in);
            }
        }
        u.route.add(u.home);
        u.stage = 20;
    }

    private static void homeStep(ServerLevel l, Unit u, int i, long now) {
        Entity e = u.e;
        switch (u.role) {
            case JET -> land(l, u, (FighterJet) e, now);
            case HELI -> {
                Helicopter h = (Helicopter) e;
                if (h.mode() == Helicopter.Mode.PARKED) u.done = true;
                else if ((now + i) % 200 == 0 && h.mode() != Helicopter.Mode.RETURN && h.mode() != Helicopter.Mode.TRANSIT && h.mode() != Helicopter.Mode.LAND) h.returnBase();
            }
            case TANK, BAY_TANK, BIG_TANK, TRANSPORT, GUN_HUMVEE -> {
                Machine m = (Machine) e;
                if (e.getVehicle() != null) { u.done = true; break; }   // docked
                if (u.route.isEmpty()) homeRoute(u);
                if (m instanceof BigTank bt && bt.aiDriver() == null) { u.done = true; break; }
                if (now % 2 == 0 && followRoute(u, m, 0.7f, now)) {
                    m.autopilot(u.homeYaw, 0f);
                    if (Math.abs(Mth.wrapDegrees(u.homeYaw - m.getYRot())) < 5 || now - u.stageAt > 200) {
                        if (u.stageAt == 0) u.stageAt = now;
                        if (u.role == Role.BAY_TANK) recall(l, u, (Tank) m);
                        else { u.done = true; dismount(u); }
                    } else if (u.stageAt == 0) u.stageAt = now;
                }
                if (u.progTarget != null && now - u.progAt > 20 * 60 && hdist(m.position(), u.home) < 60) { u.done = true; dismount(u); }   // close enough: parked where it stands
            }
            case TROOP, SNIPER, PILOT -> { if ((now + i) % 40 == 0) walkHome(u, (Soldier) e); }
            default -> u.done = true;
        }
    }

    /** Home again (or never left): the soldiers aboard a troop carrier or a gun Humvee get out and walk to their own posts. */
    private static void dismount(Unit u) {
        if (!(u.e instanceof Transport tr) || !u.alive()) return;
        int k = 0;
        for (Soldier s : tr.soldiersAboard()) {
            if (tr.driverOccupant() == s) continue;   // the driver stays at the wheel
            s.stopRiding();
            Vec3 p = s.position().add((k % 3 - 1) * 1.2, 0, (k / 3) * 1.2 - 2);
            if (s.level().noCollision(s, s.getBoundingBox().move(p.subtract(s.position())))) s.setPos(p);
            else if (!s.level().noCollision(s, s.getBoundingBox())) clearOfWalls(s, tr.position());   // never left inside a wall
            k++;
            Unit su = BY_ID.get(s.getUUID());
            if (su == null || su.done) { s.setHome(s.blockPosition()); s.setMode(Soldier.Mode.GUARD); }
            else su.lastOrder = null;
        }
    }

    /** Puts a soldier on free ground near a point: rings out to 6 blocks, a little up or down (first free spot with a floor). */
    static void clearOfWalls(Entity s, Vec3 near) {
        for (int r = 1; r <= 6; r++) for (int a = 0; a < 8; a++) for (int dy : new int[]{0, 1, -1, 2, -2}) {
            double ang = a * Math.PI / 4;
            Vec3 p = new Vec3(near.x + Math.cos(ang) * r * 1.5, Math.floor(near.y) + dy, near.z + Math.sin(ang) * r * 1.5);
            AABB b = s.getBoundingBox().move(p.subtract(s.position()));
            if (s.level().noCollision(s, b) && !s.level().noCollision(s, b.move(0, -0.3, 0))) { s.setPos(p); return; }
        }
    }

    private static void recall(ServerLevel l, Unit u, Tank t) {
        for (Unit o : UNITS) if (o.role == Role.BIG_TANK && o.alive() && o.e.distanceToSqr(t) < 60 * 60) {
            BigTank bt = (BigTank) o.e;
            if (bt.recallStage() < 0 && bt.bayCount() < 2) bt.recallTank(t);
            if (t.getVehicle() != null) u.done = true;
            return;
        }
        u.done = true;
    }

    /** Back to the base: a run-in to the runway from the city side, a 8-degree glide over the front wall, the roll-out; one at
     *  a time on the runway, the others circle the base at 60; after 5 minutes of circling (or 3 missed approaches) written off. */
    private static Unit runwayBy;

    private static void land(ServerLevel l, Unit u, FighterJet j, long now) {
        if (hasPlayer(j)) { u.done = true; return; }
        double floor = WarBuild.baseCentre.getY() + 1;
        Vec3 axis = base(61, 0, 10).subtract(base(61, 0, 0)).normalize();   // landing direction: local +z
        float rwYaw = yawTo(axis);
        Vec3 touch = base(61, 1, -30), approach = base(61, 1, -250);
        double ahead = terrainAhead(l, j, 3);   // the old 36-block look on the way home (the approach is over open ground)
        float safety = (float) ((ahead + 20) - j.getY());
        if (u.stage < J_HOME) stage(u, J_HOME, now);
        switch (u.stage) {
            case J_HOME -> {
                if (runwayBy != null && runwayBy != u && runwayBy.alive() && !runwayBy.done) { stage(u, J_HOLD, now); break; }
                Vec3 d = flat(approach.subtract(j.position()));
                j.autopilot(yawTo(d), Math.max(jetAlt(j, floor + 28, 12f), safety > 0 ? 18f : -90f), 0.6f);
                float off = Math.abs(Mth.wrapDegrees(rwYaw - j.getYRot()));
                if (d.length() < 30 || d.length() < 80 && off < 20) { runwayBy = u; stage(u, J_FINAL, now); }
                if (d.length() < 30 && off > 60) { /* overshot sideways: go round */ }
            }
            case J_FINAL -> {
                Vec3 rel = j.position().subtract(touch);
                double along = -(rel.x * axis.x + rel.z * axis.z);   // distance before the touchdown point
                double side = rel.x * -axis.z + rel.z * axis.x;
                double want = floor + Math.max(0, along) * Math.tan(Math.toRadians(8));
                Vec3 aimPt = touch.subtract(axis.scale(Math.max(0, along - 45)));
                float yaw = yawTo(flat(aimPt.subtract(j.position())));
                float pitch = (float) Mth.clamp(-8 + (want - j.getY()) * 1.2, -14, 6);
                j.autopilot(yaw, pitch, along > 60 ? 0.35f : 0.28f);
                if (along < 70 && along > 10 && (Math.abs(side) > 5 || j.getY() > want + 10)) {
                    u.attempts++;
                    runwayBy = null;
                    System.out.println("[war] a jet goes round (attempt " + u.attempts + ")");
                    if (u.attempts >= 3) { stage(u, J_HOLD, now); u.holdSince = now; }
                    else stage(u, J_HOME, now);
                    break;
                }
                if (j.onGround()) stage(u, J_ROLLOUT, now);
            }
            case J_ROLLOUT -> {
                j.autopilot(rwYaw, 0f, 0f);
                if (j.spd < 0.05 || now - u.stageAt > 400) {
                    // towed back to its hangar spot
                    j.snapTo(u.home.x, u.home.y, u.home.z, u.homeYaw, 0f);
                    j.setYBodyRot(u.homeYaw); j.setYHeadRot(u.homeYaw);
                    j.setDeltaMovement(Vec3.ZERO);
                    j.spd = 0;
                    j.autopilotStop();
                    landed++;
                    runwayBy = null;
                    u.done = true;
                    System.out.println("[war] a jet has landed and is back in its hangar");
                }
            }
            case J_HOLD -> {
                if (u.holdSince < 0) u.holdSince = now;
                Vec3 bc = Vec3.atCenterOf(WarBuild.baseCentre);
                circle(j, bc, floor + 60, safety);
                boolean free = runwayBy == null || !runwayBy.alive() || runwayBy.done;
                if (free && u.attempts < 3 && now - u.stageAt > 100) stage(u, J_HOME, now);
                if (now - u.holdSince > 20 * 300) {
                    writtenOff++;
                    System.out.println("[war] a jet could not land in 5 minutes: written off");
                    j.vanishSafely();
                    u.done = true;
                }
            }
            default -> stage(u, J_HOME, now);
        }
    }

    // ------------------------------------------------------------------ a restart in the middle of a war: home
    /** A war unit loads in peace away from home (the game was closed in a war): it goes home. */
    public static void onLoad(Entity e, ServerLevel l) {
        if (War.active() || running || !e.entityTags().contains("war_unit") || BY_ID.containsKey(e.getUUID())) return;
        if (WarBuild.baseCentre == null || WarBuild.cityCentre == null) return;
        Role r = e instanceof BigTank ? Role.BIG_TANK : e instanceof Tank ? Role.TANK : e instanceof Humvee hv ? (hv.getType() == ModEntities.HUMVEE_GUN ? Role.GUN_HUMVEE : Role.TRANSPORT)
                : e instanceof TroopTruck ? Role.TRANSPORT : e instanceof FighterJet ? Role.JET : e instanceof Helicopter ? Role.HELI : e instanceof Soldier ? Role.TROOP : null;
        if (r == null) return;
        if (e instanceof Soldier s && s.getVehicle() != null) return;
        Unit u = add(e, r);
        if (u.home == null || hdist(u.home, e.position()) < 4) { u.done = true; return; }
        long now = l.getGameTime();
        if (r == Role.JET) {
            if (e.onGround()) { u.done = true; return; }
            stage(u, J_HOME, now);
        } else if (r == Role.HELI) ((Helicopter) e).returnBase();
        else if (r != Role.TROOP) homeRoute(u);
        if (e instanceof Soldier s && s.mode() == Soldier.Mode.ADVANCE) s.setMode(Soldier.Mode.GUARD);
        System.out.println("[war] after a restart: a " + r.name().toLowerCase(Locale.ROOT) + " was away from home, sent back");
    }

    /** Self-test and /war status: per role, {alive, at home (within 8 of its place, or a jet landed / a gunship parked), still at war}. */
    public static Map<String, int[]> homeStats() {
        Map<String, int[]> m = new LinkedHashMap<>();
        for (Unit u : UNITS) {
            if (!u.alive()) continue;
            // a soldier at the wheel or the gun of one of the war's machines is its crew: he goes where it goes (it is counted)
            if (u.e instanceof Soldier && u.e.getVehicle() != null && BY_ID.get(u.e.getVehicle().getUUID()) != null) continue;
            int[] c = m.computeIfAbsent(u.role.name().toLowerCase(Locale.ROOT), k -> new int[3]);
            c[0]++;
            boolean home = u.home != null && hdist(u.e.position(), u.home) < 8 && Math.abs(u.e.getY() - u.home.y) < 6
                    || u.e.getVehicle() != null && u.role == Role.BAY_TANK
                    || u.role == Role.HELI && ((Helicopter) u.e).mode() == Helicopter.Mode.PARKED;
            if (home) c[1]++;
            boolean fighting = u.role == Role.JET ? u.stage >= J_ROLL && u.stage <= J_OUT
                    : u.role == Role.HELI ? !u.retired && u.stage > 0 && u.stage < 20
                    : u.e instanceof Soldier s && s.mode() == Soldier.Mode.ADVANCE && s.advanceTarget() != null && hdist(s.advanceTarget(), Vec3.atCenterOf(WarBuild.cityCentre)) < 200
                        && !(u.stage == 20 && u.route.contains(s.advanceTarget()));   // walking home out of the city's gate is not fighting
            if (fighting) c[2]++;
        }
        return m;
    }

    /** Self-test (T-F4b): the soldiers not home yet, where they are and what they are doing (up to 12). */
    public static List<String> soldiersNotHome() {
        List<String> out = new ArrayList<>();
        for (Unit u : UNITS) {
            if (!u.alive() || !(u.e instanceof Soldier s) || u.home == null || out.size() >= 12) continue;
            if (s.getVehicle() != null && BY_ID.get(s.getVehicle().getUUID()) != null) continue;   // crew of a war machine
            if (hdist(s.position(), u.home) < 8 && Math.abs(s.getY() - u.home.y) < 6) continue;
            out.add(u.role.name().toLowerCase(Locale.ROOT) + " at " + s.blockPosition().toShortString() + ", home " + BlockPos.containing(u.home).toShortString()
                    + " (" + (int) hdist(s.position(), u.home) + " away), route point " + u.wp + "/" + u.route.size() + (s.getVehicle() != null ? ", riding " + s.getVehicle().getType().toShortString() : "")
                    + ", " + s.debugState());
        }
        return out;
    }

    /** Self-test: where the flying jets are (the jets' picture). */
    public static List<Vec3> jetPositions() {
        List<Vec3> out = new ArrayList<>();
        for (Unit u : UNITS) if (u.role == Role.JET && u.alive() && u.e.getVehicle() == null) out.add(u.e.position());
        return out;
    }

    /** Self-test: the jets' stages (for the landing check): name of each alive jet's stage. */
    public static List<String> jetStages() {
        List<String> out = new ArrayList<>();
        String[] n = {"wait", "roll", "climb", "run", "pull", "out", "", "", "", "", "home", "final", "rollout", "hold", "parked"};
        for (Unit u : UNITS) if (u.role == Role.JET && u.alive()) out.add(u.done ? "home" : u.stage < n.length ? n[u.stage] : "?" + u.stage);
        return out;
    }

    /** Self-test: where the big tank is (null if none) and its stage (0 on the road, 1 at its place). */
    public static Entity bigTank() { for (Unit u : UNITS) if (u.role == Role.BIG_TANK && u.alive()) return u.e; return null; }
    public static int bigTankStage() { for (Unit u : UNITS) if (u.role == Role.BIG_TANK && u.alive()) return u.stage; return -1; }
    public static int count(String role) { int n = 0; for (Unit u : UNITS) if (u.alive() && u.role.name().equalsIgnoreCase(role)) n++; return n; }
    public static long warTicks(long now) { return running ? now - t0 : -1; }

    /** Self-test: forget everything (a fresh start). */
    public static void reset() {
        UNITS.clear(); BY_ID.clear(); running = false; runwayBy = null; roadDone = false; roadRow = 0;
        withHim = true; frontOpened = false; himState = ""; gateWho = null; gateStart = -1; warLevel = null; marchAt = -1; frontAt = -1;
    }
}
