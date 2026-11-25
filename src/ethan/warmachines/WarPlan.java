package ethan.warmachines;

import ethan.warmachines.entity.Soldier;
import ethan.warmachines.entity.VillageDefender;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Ethan, 16 Oct 2026 ("the gameplay with my military and theirs should be much more strategy, like how it is in war"):
 * both sides fight to a plan, as armies do, and he is told it as it happens (the army's HQ in gold, the scouts' reports of
 * what the city does in aqua). It runs only while the fight is on (he is at the front), so nothing of it happens without
 * him. The army:
 * <ol>
 * <li>MARCH: the army goes out and forms its line before the city (the war manager, as before);</li>
 * <li>BARRAGE: when the line is formed (or 2 minutes in) the infantry hold the line while the base's howitzers shell the
 *     city's walls where its archers stand thickest ({@link #STRIKES} fire missions, one every {@link #STRIKE_EVERY} ticks);
 *     the tanks fire at the city's fighters but leave the gate for the assault;</li>
 * <li>ASSAULT: the guns lift; a smoke screen is laid between the line and the gate (the city's archers cannot see through
 *     it, {@link Smoke}) and laid again while the gate stands; the infantry go for the gate by bounds (half moves, half
 *     covers) and the engineers go to blow it at once;</li>
 * <li>BREACH: the gate is down: the tanks go in first and the infantry behind them, for the keep;</li>
 * <li>KEEP: the army is at the keep: take the flag;</li>
 * <li>REGROUP (once a war, before the breach): the army has lost over 60% of its infantry: everyone falls back to the line
 *     for {@link #REGROUP_TICKS}, the reinforcements are called, then a shorter barrage and the assault again.</li>
 * </ol>
 * The city: when the army's line forms it masses up to {@link #RESERVE} swordsmen just inside the gate (they hold the
 * gate's mouth); 60 s after the breach they go to the fight in the streets; when its fighters are down to under
 * {@link #FALL_BACK} of the most it had after the breach, it falls back to the keep (the keep's guard takes more men,
 * {@link KeepDefence#fallBack}). The tactics already there (the sortie, the flank, the pincer, the plug, the retake) are
 * told to him as they happen.
 */
public final class WarPlan {
    private WarPlan() {}

    public enum Phase { MARCH, BARRAGE, ASSAULT, BREACH, KEEP, REGROUP }

    public static final int STRIKES = 3, STRIKE_EVERY = 200, REGROUP_STRIKES = 2, REGROUP_TICKS = 600, RESERVE = 6, SMOKES_MAX = 4,
            LINE_WAIT = 2400, RESERVE_HOLD = 1200, SMOKE_LIFE = 900;   // the screen stands 45 s (plan run 3: a grenade's 14 s was gone before the men crossed)
    public static final double FALL_BACK = 0.45, LINE_FORMED = 0.5, REGROUP_AT = 0.4;

    public static volatile Phase phase = Phase.MARCH;
    public static volatile long phaseAt = -1;
    /** Self-test and the report: this war's fire missions (and how many landed before the assault), smoke screens, regroups,
     *  the city's gate reserve (sent, most at once), its fall-back, and the order the phases came in. */
    public static int strikes, strikesBeforeAssault, smokes, regroups, reserveSent, fallBacks;
    public static volatile long barrageAt = -1, assaultAt = -1, breachSaidAt = -1, keepAt = -1, regroupAt = -1, reserveAt = -1, fallBackAt = -1;
    public static final List<String> ORDER = Collections.synchronizedList(new ArrayList<>());
    /** Everything said to him this war (HQ and the scouts), oldest first. */
    public static final List<String> SAID = Collections.synchronizedList(new ArrayList<>());
    public static volatile Vec3 lastStrikeAt, lastSmokeAt;
    /** Ever (never reset): for the full run's later checks. */
    public static int strikesEver, smokesEver;
    /** Self-test: the line was formed when the barrage began (not the 2-minute wait running out). */
    public static boolean lineFormed;

    private static int troops0, strikeGoal;
    private static boolean reinfDue;
    /** The reinforcement wave's earliest (WarManager's rule: 3 minutes into the war). */
    private static final long REINF_EARLIEST = WarManager.REINF_FROM * 20L;
    private static long nextStrike = -1, nextSmoke = -1;
    private static final Map<VillageDefender, BlockPos> RESERVE_MEN = new LinkedHashMap<>();
    private static final int[] SEEN = new int[Tactics.NAMES.length];
    private static final long[] SAID_TICK = new long[Tactics.NAMES.length];

    // ------------------------------------------------------------------ the keep: gather, then storm it together
    /** Ethan, 16 Oct 2026 (fair runs 6 and 7: inside the city each man walked to the keep alone; they reached its door one or
     *  two at a time and the hall's guards cut them down there, the city held 5 wars of 5): the men bound for the keep
     *  gather on the main street 20 in front of its door; when KEEP_SQUAD stand there (or KEEP_WAIT ticks since the first
     *  was bound for it, with whoever is there) smoke goes down at the door and they all go in together for STORM_TICKS; then they gather again. */
    public static final int KEEP_SQUAD = 8, KEEP_WAIT = 800, STORM_TICKS = 1200;
    public static int keepStorms, keepStormMen, pushes;
    private static long rallyFirst = -1, stormAt = -1;

    static Vec3 rallyPoint() { return WarManager.keepDoor().add(WarManager.city(0, 0, 20).subtract(WarManager.city(0, 0, 0))); }
    /** The men bound for the keep go in now (else they gather at the rally point). */
    static boolean storming(long now) { return stormAt >= 0 && now - stormAt < STORM_TICKS; }

    private static void keepTick(ServerLevel l, long now, List<WarManager.Unit> units) {
        if (!WarManager.breached || storming(now)) return;
        Vec3 r = rallyPoint();
        // fair round 9 (seed 1, minute 8: the city down to 12 fighters, 5 men stuck in a dip 20 from the point, counted
        // only within 12, so the storm never came and they stood there to the end): the men within 24 count, and once any
        // man has been bound for the point KEEP_WAIT ticks, they go in with whoever is there
        int n = 0, bound = 0;
        for (WarManager.Unit u : units)
            if (u.role == WarManager.Role.TROOP && u.alive() && u.e instanceof Soldier s && s.getVehicle() == null && s.kind() != Soldier.Kind.PARATROOPER) {
                if ("rally".equals(u.why)) bound++;
                if (WarManager.hdist(s.position(), r) < 24) n++;
            }
        // fair round 10 (all three wars: no man ever bound for the point; inside the walls every one hunted the city's
        // fighters within 40 as they came, the army had the upper hand from minute 6 to 9 and the city held to the end on
        // the clock): with more of the army left than of the city's fighters, KEEP_WAIT after the breach and after the last
        // storm, every man inside goes for the keep together (the push); on the way he shoots, but hunts only within 12
        boolean push = WarManager.cityFighters >= 0 && WarManager.attackers > WarManager.cityFighters
                && now - WarManager.breachAt >= KEEP_WAIT && (stormAt < 0 || now - stormAt >= STORM_TICKS + KEEP_WAIT);
        if (bound == 0 && !push) { rallyFirst = -1; return; }
        if (rallyFirst < 0) rallyFirst = now;
        if (push || n >= KEEP_SQUAD || now - rallyFirst >= KEEP_WAIT) {
            if (push) {
                int in = 0;
                for (WarManager.Unit u : units) if (u.role == WarManager.Role.TROOP && u.alive() && u.e instanceof Soldier s && s.getVehicle() == null && WarManager.insideCity(s.position())) in++;
                // fair round 11: a push with nobody inside the walls (0 and 1 men "stormed"): it waits for 3
                if (in >= 3) n = in;
                else if (n >= KEEP_SQUAD || bound > 0 && now - rallyFirst >= KEEP_WAIT) push = false;
                else return;
            }
            n = Math.max(n, bound);
            if (push) pushes++;
            stormAt = now; rallyFirst = -1;
            keepStorms++; keepStormMen += n;
            Vec3 door = WarManager.keepDoor();
            for (double dx : new double[]{-4, 4}) {
                Vec3 w = door.add(WarManager.city(dx, 0, 10).subtract(WarManager.city(0, 0, 0)));
                double g = WarManager.ground(l, w.x, w.z);
                Smoke.burst(l, new Vec3(w.x, Double.isNaN(g) ? WarBuild.cityCentre.getY() + 1 : g, w.z), false, 400);
            }
            hq(l, push ? "We outnumber them now (" + WarManager.attackers + " of ours, " + WarManager.cityFighters + " of theirs). Smoke on the keep's door: all " + n + " men in the city, to the keep together!"
                    : n + " men are together in front of the keep. Smoke on the door: everyone in, together!");
            System.out.println("[war] plan: " + n + " men storm the keep together (storm " + keepStorms + (push ? ", the push: army " + WarManager.attackers + ", city " + WarManager.cityFighters : "") + ")");
        }
    }

    /** The start of a war. */
    static void newWar() {
        keepStorms = keepStormMen = pushes = 0; rallyFirst = -1; stormAt = -1;
        releaseReserve();
        phase = Phase.MARCH;
        phaseAt = -1;
        strikes = strikesBeforeAssault = smokes = regroups = reserveSent = fallBacks = 0;
        barrageAt = assaultAt = breachSaidAt = keepAt = regroupAt = reserveAt = fallBackAt = -1;
        ORDER.clear();
        SAID.clear();
        lastStrikeAt = lastSmokeAt = null;
        troops0 = 0;
        lineFormed = false;
        reinfDue = false;
        strikeGoal = STRIKES;
        nextStrike = nextSmoke = -1;
        Arrays.fill(SEEN, 0);
        Arrays.fill(SAID_TICK, -10000);
        KeepDefence.fallBack = false;
    }

    /** The war is over: the gate reserve goes back to its posts. */
    static void end() {
        releaseReserve();
        KeepDefence.fallBack = false;
    }

    /** The infantry hold the line (the guns are firing, or they regroup there). */
    static boolean holdLine() { return phase == Phase.MARCH || phase == Phase.BARRAGE || phase == Phase.REGROUP; }
    /** The assault on the gate is on (before the breach). */
    static boolean assault() { return phase == Phase.ASSAULT; }
    static boolean regrouping() { return phase == Phase.REGROUP; }
    /** The tanks leave the gate alone until the assault (the plan is on: he is at the front). */
    static boolean holdGate() { return phaseAt >= 0 && holdLine(); }

    /** Every 20 ticks while the fight is on (he is at the front, or no one plays). */
    static void tick(ServerLevel l, long now, long t0, List<WarManager.Unit> units) {
        if (WarBuild.cityCentre == null) return;
        if (phaseAt < 0) {
            phaseAt = now; ORDER.add(Phase.MARCH.name());
            System.arraycopy(Tactics.COUNT, 0, SEEN, 0, SEEN.length);   // what the war did before the plan began is not news
            hq(l, "The plan: march out and form the line; the guns soften the walls; then smoke, and we take the gate; then the keep. Stay with the army!");
        }
        int troops = 0, atLine = 0;
        for (WarManager.Unit u : units)
            if (u.role == WarManager.Role.TROOP && u.alive() && !u.done && u.e instanceof Soldier s && s.kind() != Soldier.Kind.PILOT && s.kind() != Soldier.Kind.PARATROOPER) {
                troops++;
                // up at the front: on foot within 25 of his place in the line (taking cover or bounding near it counts; plan run
                // 3: within 10 counted 1 of 16, the men in cover beside their places left out)
                if (s.getVehicle() == null && u.line >= 0 && WarManager.hdist(s.position(), WarManager.lineSpot(u.line)) < 25) atLine++;
            }
        troops0 = Math.max(troops0, troops);
        if (WarManager.breached && phase != Phase.BREACH && phase != Phase.KEEP) {
            to(l, now, Phase.BREACH);
            breachSaidAt = now;
            hq(l, "The gate is down! Tanks in first, infantry behind them. On to the keep!");
        }
        switch (phase) {
            case MARCH -> {
                boolean formed = troops > 0 && atLine >= Math.max(6, Math.ceil(troops * LINE_FORMED));
                if (formed || now - t0 > LINE_WAIT) {
                    to(l, now, Phase.BARRAGE);
                    barrageAt = now;
                    strikeGoal = STRIKES;
                    nextStrike = now;
                    hq(l, (formed ? "The line is formed (" + atLine + " of " + troops + " men up)." : "The line is still forming (" + atLine + " of " + troops + " men up), no more waiting.")
                            + " Artillery: shell the walls! Infantry, hold the line until the guns lift.");
                    lineFormed = formed;
                    massReserve(l, now);
                }
            }
            case BARRAGE -> {
                if (regroupCheck(l, now, troops)) break;
                if (strikes < strikeGoal && now >= nextStrike) {
                    Vec3 at = barrageTarget(l, units);
                    LivingEntity stand = anyArmy(units);
                    if (at != null && stand != null && Artillery.hq(l, at, stand) != null) {
                        strikes++; strikesEver++;
                        lastStrikeAt = at;
                        System.out.println("[war] plan: fire mission " + strikes + " of " + strikeGoal + " on the walls at " + BlockPos.containing(at).toShortString());
                    }
                    nextStrike = now + STRIKE_EVERY;
                }
                // the last shells land 8 s after the call: then the assault
                if (strikes >= strikeGoal && now >= nextStrike - STRIKE_EVERY + Artillery.IMPACT + 20) {
                    strikesBeforeAssault = strikes;
                    to(l, now, Phase.ASSAULT);
                    assaultAt = now;
                    nextSmoke = now;
                    hq(l, "Guns lifting. Smoke out! Tanks: fire on the gate! Infantry: take it by bounds, half move while half cover. Engineers: blow it!");
                }
            }
            case ASSAULT -> {
                if (regroupCheck(l, now, troops)) break;
                if (now >= nextSmoke && smokes < SMOKES_MAX) {
                    smokeScreen(l);
                    nextSmoke = now + SMOKE_LIFE - 40;
                }
            }
            case REGROUP -> {
                if (now - regroupAt >= REGROUP_TICKS) {
                    to(l, now, Phase.BARRAGE);
                    strikeGoal = strikes + REGROUP_STRIKES;
                    nextStrike = now;
                    hq(l, "Regrouped. Artillery: again on the walls! Then we go in.");
                }
            }
            case BREACH -> {
                if (keepAt < 0 && armyNearKeep(l) >= 3) {
                    keepAt = now;
                    to(l, now, Phase.KEEP);
                    hq(l, "We are at the keep! Take the flag on its roof: stand by it until it is ours.");
                }
            }
            default -> {}
        }
        if (reinfDue && now - WarManager.t0() >= REINF_EARLIEST) {
            reinfDue = false;
            if (!WarManager.breached) WarManager.forceReinforcements(l.getServer(), "the plan: the army regrouped after heavy losses");
        }
        keepTick(l, now, units);
        cityTick(l, now);
        tellTactics(l, now);
    }

    private static void to(ServerLevel l, long now, Phase p) {
        System.out.println("[war] plan: " + phase + " -> " + p + " after " + (now - WarManager.t0()) / 20 + " s");
        phase = p;
        phaseAt = now;
        ORDER.add(p.name());
    }

    /** Before the breach: the infantry are down to under REGROUP_AT of the most there were: fall back, call the wave. */
    private static boolean regroupCheck(ServerLevel l, long now, int troops) {
        if (regroups > 0 || WarManager.breached || troops0 < 8 || troops >= troops0 * REGROUP_AT) return false;
        regroups++;
        regroupAt = now;
        to(l, now, Phase.REGROUP);
        hq(l, "Heavy losses (" + troops + " of " + troops0 + " men left)! Everyone fall back to the line and regroup. Reinforcements are coming.");
        // the wave's own rule holds: never before 3:00 (T-F7, plan run 4: called at 2:32): until then it is promised
        if (now - WarManager.t0() >= REINF_EARLIEST) WarManager.forceReinforcements(l.getServer(), "the plan: the army regroups after heavy losses");
        else reinfDue = true;
        return true;
    }

    /** The wall's archers where they stand thickest within 45 of the gate (up on the wall or a tower), else the gatehouse. */
    private static Vec3 barrageTarget(ServerLevel l, List<WarManager.Unit> units) {
        Vec3 gate = WarManager.portcullis();
        int floor = WarBuild.cityCentre.getY();
        List<LivingEntity> up = new ArrayList<>();
        for (LivingEntity e : WarManager.cityList())
            if (e.isAlive() && e instanceof VillageDefender d && d.archer() && e.getY() > floor + 4 && WarManager.hdist(e.position(), gate) < 45) up.add(e);
        LivingEntity best = null;
        int bn = -1;
        for (LivingEntity a : up) {
            int n = 0;
            for (LivingEntity b : up) if (a.distanceToSqr(b) < 14 * 14) n++;
            if (n > bn) { bn = n; best = a; }
        }
        // the shells are spread over 13.5 blocks: aimed a little inside the wall so the army's own line is never in it
        Vec3 at = best != null ? best.position() : WarManager.city(0, 9, 104);
        Vec3 in = WarManager.city(0, 0, 90).subtract(WarManager.city(0, 0, 100));
        return at.add(in.normalize().scale(4));
    }

    private static LivingEntity anyArmy(List<WarManager.Unit> units) {
        for (WarManager.Unit u : units) if (u.alive() && !u.done && u.e instanceof LivingEntity le) return le;
        return null;
    }

    /** Four clouds in a row across the open ground before the gate, between the line and the wall. */
    private static void smokeScreen(ServerLevel l) {
        smokes++; smokesEver++;
        for (double[] p : new double[][]{{-11, 128}, {-4, 125}, {4, 125}, {11, 128}}) {
            Vec3 w = WarManager.city(p[0], 0, p[1]);
            double g = WarManager.ground(l, w.x, w.z);
            Vec3 at = new Vec3(w.x, Double.isNaN(g) ? WarBuild.cityCentre.getY() + 1 : g, w.z);
            Smoke.burst(l, at, false, SMOKE_LIFE);
            lastSmokeAt = at;
        }
        System.out.println("[war] plan: smoke screen " + smokes + " laid before the gate");
    }

    private static int armyNearKeep(ServerLevel l) {
        Vec3 h = WarManager.keepHall();
        int n = 0;
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(h, h).inflate(KeepDefence.THREAT, 30, KeepDefence.THREAT),
                e -> e.isAlive() && !e.isSpectator() && Side.of(e) == Side.Team.MILITARY && !Flag.airborne(e))) n++;
        return n;
    }

    // ------------------------------------------------------------------ the city's plan
    /** The army's line is formed: the city's swordsmen nearest the gate (not the keep's guard, not the King) to its mouth. */
    private static void massReserve(ServerLevel l, long now) {
        releaseReserve();
        Vec3 gi = WarManager.gateIn();
        AABB box = new AABB(gi, gi).inflate(70, 30, 70);
        List<VillageDefender> free = l.getEntitiesOfClass(VillageDefender.class, box, d -> d.isAlive() && !d.archer() && !d.king() && !d.keepGuard());
        free.sort(Comparator.comparingDouble(d -> d.distanceToSqr(gi)));
        int y = WarBuild.cityCentre.getY() + 1, k = 0;
        int[][] spots = {{-4, 84}, {0, 84}, {4, 84}, {-2, 80}, {2, 80}, {-6, 80}, {6, 80}, {0, 78}};
        for (VillageDefender d : free) {
            if (k >= RESERVE || k >= spots.length) break;
            Vec3 w = WarManager.city(spots[k][0], 0, spots[k][1]);
            BlockPos at = new BlockPos((int) Math.floor(w.x), y, (int) Math.floor(w.z));
            d.setGuardSpot(at);
            d.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 1.1);
            RESERVE_MEN.put(d, at);
            k++;
        }
        reserveSent = k;
        reserveAt = now;
        if (k > 0) scout(l, "The city is massing " + k + " swordsmen just inside the gate to hold it.");
        System.out.println("[war] plan: the city masses " + k + " swordsmen inside the gate");
    }

    private static void releaseReserve() {
        for (VillageDefender d : RESERVE_MEN.keySet()) if (d.isAlive() && RESERVE_MEN.get(d).equals(d.guardSpot())) d.setGuardSpot(null);
        RESERVE_MEN.clear();
    }

    private static void cityTick(ServerLevel l, long now) {
        RESERVE_MEN.keySet().removeIf(d -> !d.isAlive() || d.isRemoved());
        if (!RESERVE_MEN.isEmpty() && WarManager.breached && WarManager.breachAt > 0 && now - WarManager.breachAt > RESERVE_HOLD) {
            scout(l, "The swordsmen at the gate are pulling back into the streets.");
            releaseReserve();
        }
        // the city falls back to its keep: after the breach, its fighters down to under FALL_BACK of the most it had
        if (fallBackAt < 0 && WarManager.breached && WarManager.citySeenMax > 0 && WarManager.cityFighters >= 0
                && WarManager.cityFighters < WarManager.citySeenMax * FALL_BACK) {
            fallBackAt = now;
            fallBacks++;
            KeepDefence.fallBack = true;
            scout(l, "The city is falling back to its keep (" + WarManager.cityFighters + " fighters left)! Expect a hard fight in the hall.");
            System.out.println("[war] plan: the city falls back to the keep (" + WarManager.cityFighters + " of " + WarManager.citySeenMax + ")");
        }
    }

    /** The tactics the war already had, told to him as they happen (the first of each, then at most one a minute). */
    private static void tellTactics(ServerLevel l, long now) {
        for (int k = 0; k < Tactics.NAMES.length; k++) {
            int c = Tactics.COUNT[k];
            if (c <= SEEN[k]) { SEEN[k] = c; continue; }
            SEEN[k] = c;
            if (now - SAID_TICK[k] < 1200) continue;
            String msg = switch (k) {
                case Tactics.SORTIE -> "Counter-attack! Swordsmen and golems are rushing out of the gate at us.";
                case Tactics.RETAKE -> "Defenders are running to the flag to take it back!";
                case Tactics.FLANK -> null;
                case Tactics.PINCER -> null;
                default -> null;
            };
            String hqMsg = switch (k) {
                case Tactics.FLANK -> "The front is stuck: a squad is going round the flank to hit the weakest stretch of the wall.";
                case Tactics.PINCER -> "Pincer: our gun trucks swing round both ends of the road to hit them from two sides at once.";
                default -> null;
            };
            if (msg == null && hqMsg == null) continue;
            SAID_TICK[k] = now;
            if (msg != null) scout(l, msg); else hq(l, hqMsg);
        }
    }

    // ------------------------------------------------------------------ telling him
    private static void hq(ServerLevel l, String s) { say(l, "[Army HQ] ", ChatFormatting.GOLD, s); }
    private static void scout(ServerLevel l, String s) { say(l, "[Scout] ", ChatFormatting.AQUA, s); }

    private static void say(ServerLevel l, String who, ChatFormatting c, String s) {
        SAID.add(who + s);
        System.out.println("[war] plan says: " + who + s);
        for (ServerPlayer p : l.getServer().getPlayerList().getPlayers()) {
            p.sendSystemMessage(Component.literal(who).withStyle(c, ChatFormatting.BOLD).append(Component.literal(s).withStyle(c)), false);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
        }
    }
}
