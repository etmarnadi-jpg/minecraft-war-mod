package ethan.warmachines;

import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;

/**
 * Phase 14, lag (the flight recorder, a war with him at the front: path searches were the server's biggest cost). Two
 * limits, only in a war and only for the war's walkers (the city's fighters, golems and villagers, the army's soldiers):
 * a path re-search after blocks changed waits 3 s instead of 1 s; a melee chase of a target over 16 blocks away keeps
 * its path while the path still ends near the target, with a new search at most once a second.
 */
public final class PathThrottle {
    private PathThrottle() {}

    /** Self-test / log: searches skipped by each limit. */
    public static long recomputesDelayed, chaseKept;
    private static final Int2LongOpenHashMap LAST_CHASE = new Int2LongOpenHashMap();

    static boolean warWalker(Mob m) {
        return War.active() && (m instanceof ethan.warmachines.entity.VillageDefender || m instanceof IronGolem || m instanceof AbstractVillager
                || m instanceof ethan.warmachines.entity.Soldier);
    }

    /** True: the re-search after a block change waits (it is less than 3 s since the last one). */
    public static boolean slowRecompute(Mob m, long sinceLast) {
        if (sinceLast > 60 || m == null || m.level().isClientSide() || !warWalker(m)) return false;
        recomputesDelayed++;
        return true;
    }

    /** True: the melee chase keeps the path it has (the target is far, the path still ends near it, the last search was under 1 s ago). */
    public static boolean keepChasePath(Mob m, PathNavigation nav, Entity target) {
        if (target == null || m.level().isClientSide() || !warWalker(m)) return false;
        double d2 = m.distanceToSqr(target);
        if (d2 < 16 * 16) return false;
        long now = m.level().getGameTime();
        Path p = nav.getPath();
        if (p != null && !p.isDone()) {
            Node end = p.getEndNode();
            double slack = Math.sqrt(d2) * 0.25 + 3;
            if (end != null && target.distanceToSqr(end.x + 0.5, end.y, end.z + 0.5) < slack * slack) { chaseKept++; return true; }
        }
        synchronized (LAST_CHASE) {
            long last = LAST_CHASE.getOrDefault(m.getId(), Long.MIN_VALUE);
            if (now - last < 20 && p != null && !p.isDone()) { chaseKept++; return true; }
            LAST_CHASE.put(m.getId(), now);
            if (LAST_CHASE.size() > 4000) LAST_CHASE.clear();
        }
        return false;
    }
}
