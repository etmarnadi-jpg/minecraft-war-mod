package ethan.warmachines;

import ethan.warmachines.entity.VillageDefender;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * War phase 11B: the city defends its keep. In the phase 11 fairness wars the army took the keep's flag twice with 32 to
 * 58 city fighters still alive elsewhere: the knights left the hall to fight in the streets and nobody was in the hall
 * when the paratroopers came. Now, while a war runs (ticked by the war manager every 40 ticks):
 * <ul>
 * <li>a garrison of {@link #GARRISON} swordsmen and knights (the nearest to the hall) holds the keep's hall, each on its
 *     own spot round the flag's column ({@link VillageDefender#setGuardSpot}): they fight only invaders that come near
 *     their spot, and otherwise go back to it;</li>
 * <li>when an army unit on the ground comes within {@link #THREAT} blocks of the hall, or the flag starts to be taken,
 *     the city rallies: up to {@link #RALLY_MAX} guards in all, the nearest free swordsmen and knights within
 *     {@link #RALLY} blocks of the hall run to it; 30 s after the last threat the extra guards go back to the fight;</li>
 * <li>when the war ends every guard goes back to its own post (the spots are never saved).</li>
 * </ul>
 * Tuning (phase 11B round 3): 6 and 14 held the hall in all three test wars to the 12-minute end (the army never
 * got the flag past 0%), so 4 and 10. Phase 11C: 4 and 6 (with 10 the city still held all its fairness wars).
 * Cost: one box search of the keep and one of the city every 40 ticks, only during a war.
 */
public final class KeepDefence {
    private KeepDefence() {}

    public static final int GARRISON = 4, RALLY_MAX = 6, EVERY = 40, CALM = 600;
    /** Phase 11D, RETAKE: while the flag is being taken, this many more of the nearest defenders run to it. */
    public static final int RETAKE = 6;
    private static boolean taking;
    public static final double RALLY = 96, THREAT = 45;

    /** Spots round the flag's column in the city's frame (x across the hall, z along it): the carpet aisle, then the free
     *  rows between the tables and the pillars (the hall: x -7..6 of the keep, tables at x -3 and 2, pillars at -6 and 5). */
    private static final int[][] SPOTS = {{0, 0}, {1, 0}, {0, 4}, {1, -4}, {0, -4}, {1, 4}, {-4, 0}, {5, 0}, {-4, 4}, {5, -4},
            {-4, -4}, {5, 4}, {0, 8}, {1, -8}, {-4, 8}, {5, -8}};

    private static final Map<VillageDefender, Integer> GUARDS = new LinkedHashMap<>();
    private static long threatAt = -1;
    /** Self-test and the minute line: rallies called this war, guards now, the most at once, guards sent in all. */
    public static int rallies, guardsNow, maxGuards, sent;
    /** Ethan, 16 Oct 2026 ({@link WarPlan}): the city fell back to its keep: the hall's guard takes this many more (fair run 6: 4 more, 10 in all, and the army died at the keep door in all 3 wars, the city held all 3). */
    public static volatile boolean fallBack;
    public static final int FALL_BACK_MORE = 1;

    static void tick(ServerLevel l, long now) {
        if (now % EVERY != 7) return;
        BlockPos f = War.flag(), cc = WarBuild.cityCentre;
        if (f == null || cc == null) return;
        Vec3 hall = WarManager.keepHall();
        if (!l.hasChunkAt(BlockPos.containing(hall))) return;
        long t0 = System.nanoTime();
        GUARDS.keySet().removeIf(d -> !d.isAlive() || d.isRemoved() || !d.keepGuard());
        boolean threat = Flag.lastMil > 0 || Flag.progress > 0;
        String why = threat ? "the flag (ours " + Flag.lastMil + ", " + Flag.progress * 100 / Flag.FULL + "%)" : "";
        if (!threat) {
            AABB near = new AABB(hall.x - THREAT, hall.y - 8, hall.z - THREAT, hall.x + THREAT, hall.y + 40, hall.z + THREAT);
            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, near, e -> e.isAlive() && !e.isSpectator() && Side.of(e) == Side.Team.MILITARY)) {
                if (Flag.airborne(e) || !Golems.fair(e)) continue;
                double dx = e.getX() - hall.x, dz = e.getZ() - hall.z;
                if (dx * dx + dz * dz <= THREAT * THREAT) { threat = true; why = "a " + e.getType().toShortString() + " at " + e.blockPosition().toShortString(); break; }
            }
        }
        if (threat) {
            if (threatAt < 0 || now - threatAt > CALM) {
                rallies++;
                System.out.println("[war] keep: the city rallies to the keep: " + why + " (" + GUARDS.size() + " guards there; spot 0 " + spot(cc, f, 0).toShortString()
                        + ", the flag " + f.toShortString() + ")");
            }
            threatAt = now;
        }
        boolean alert = threatAt >= 0 && now - threatAt <= CALM;
        boolean take = Flag.progress > 0 || Flag.lastMil > 0;   // phase 11D: the army at the flag (or in the hall under it), contested or not
        int want = alert ? RALLY_MAX + (take ? RETAKE : 0) : GARRISON;
        if (fallBack) want = Math.max(want, RALLY_MAX + FALL_BACK_MORE);   // the plan: the city fell back to its keep
        int before = GUARDS.size();
        if (GUARDS.size() > want) {
            // calm again: the farthest extra guards go back to the fight
            List<VillageDefender> g = new ArrayList<>(GUARDS.keySet());
            g.sort(Comparator.comparingDouble((VillageDefender d) -> d.distanceToSqr(hall)).reversed());
            for (int i = 0; i < g.size() - want; i++) { g.get(i).setGuardSpot(null); GUARDS.remove(g.get(i)); }
        } else if (GUARDS.size() < want) {
            AABB box = new AABB(hall.x - RALLY, hall.y - 30, hall.z - RALLY, hall.x + RALLY, hall.y + 40, hall.z + RALLY);
            List<VillageDefender> free = l.getEntitiesOfClass(VillageDefender.class, box, d -> d.isAlive() && !d.archer() && !d.king() && !d.keepGuard()
                    && (alert || d.getTarget() == null || !d.getTarget().isAlive() || Side.of(d.getTarget()) != Side.Team.MILITARY));
            free.removeIf(d -> { double dx = d.getX() - hall.x, dz = d.getZ() - hall.z; return dx * dx + dz * dz > RALLY * RALLY; });
            free.sort(Comparator.comparingDouble(d -> d.distanceToSqr(hall)));
            for (VillageDefender d : free) {
                if (GUARDS.size() >= want) break;
                int k = freeSpot();
                if (k < 0) break;
                BlockPos at = spot(cc, f, k);
                d.setGuardSpot(at);
                if (d.getTarget() != null && d.getTarget().distanceToSqr(at.getX() + 0.5, d.getTarget().getY(), at.getZ() + 0.5) > VillageDefender.GUARD_REACH * VillageDefender.GUARD_REACH)
                    d.setTarget(null);
                d.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 1.1);
                GUARDS.put(d, k);
                sent++;
            }
        }
        guardsNow = GUARDS.size();
        if (take && !taking) Tactics.log(Tactics.RETAKE, (guardsNow - before) + " more defenders (" + guardsNow + " in the hall)",
                "run to retake the flag: the army is taking it (" + Flag.progress * 100 / Flag.FULL + "%, ours " + Flag.lastMil + " at it)", hall, now);
        taking = take;
        maxGuards = Math.max(maxGuards, guardsNow);
        PerfStats.SERVER.add("keep", t0);
    }

    private static int freeSpot() {
        boolean[] used = new boolean[SPOTS.length];
        for (int k : GUARDS.values()) if (k >= 0 && k < used.length) used[k] = true;
        for (int k = 0; k < used.length; k++) if (!used[k]) return k;
        return -1;
    }

    /** Spot k on the hall floor round the flag's column. */
    static BlockPos spot(BlockPos cc, BlockPos flag, int k) {
        double[] lf = WarManager.local(false, Vec3.atCenterOf(flag));
        int fx = (int) Math.floor(lf[0]), fz = (int) Math.floor(lf[1]);
        Vec3 w = WarManager.city(fx + SPOTS[k][0], 1, fz + SPOTS[k][1]);
        return new BlockPos((int) Math.floor(w.x), cc.getY() + 1, (int) Math.floor(w.z));
    }

    /** A new war, or the war is over: every guard goes back to its own post. */
    static void reset() {
        for (VillageDefender d : GUARDS.keySet()) if (d.isAlive()) d.setGuardSpot(null);
        GUARDS.clear();
        threatAt = -1;
        guardsNow = 0;
        taking = false;
    }

    /** The start of a war: the counts for this war. */
    static void newWar() {
        reset();
        rallies = 0;
        maxGuards = 0;
        sent = 0;
    }
}
