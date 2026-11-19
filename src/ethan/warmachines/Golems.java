package ethan.warmachines;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The iron golems' war buff (war spec 06). Every iron golem that loads (spawned, built, or in a chunk that loads) gets
 * HP 500 (healed to full the first time), attack 40, armour 12, knockback resistance 1.0, speed 0.33, follow range 64,
 * once: it is marked with the tag {@code warbuffed}, and the attributes are saved with it.
 * <p>In war, golems within {@link #WAR_RADIUS} blocks of the city centre ({@link War#cityCentre()}) target the nearest
 * MILITARY unit within 64 blocks (players in creative or spectator excepted) and, with nothing to fight, walk to the
 * gate. With no city set, no golem joins the war. In peace the targets the war gave are dropped; the old rule stays
 * (hitting a golem makes the golems hunt that player, {@link Village#provoke}). Their hits on vehicles are scaled by
 * the vehicle ({@code Machine.golemScale}: tank x0.5, big tank x0.3).
 * <p>Cost: one look every 10 ticks per golem (staggered by id), only near the city, only in war.
 */
public final class Golems {
    private Golems() {}

    public static final String TAG = "warbuffed";
    public static final double HP = 500, ATTACK = 40, ARMOR = 12, KNOCKBACK = 1.0, SPEED = 0.33, FOLLOW = 64;
    public static final double WAR_RADIUS = 150, SEEK = 64;

    /** The golems loaded right now (weak: an unloaded golem drops out by itself). */
    private static final Map<IronGolem, Boolean> LOADED = new WeakHashMap<>();
    /** The target the war gave each golem (dropped again in peace). */
    private static final Map<IronGolem, LivingEntity> WAR_TARGET = new WeakHashMap<>();
    /** Self-test: golems buffed so far, war targets set, golems sent to the gate. */
    public static int buffed, warTargets, sentToGate, standDownLogs;

    public static void init() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof IronGolem g) { buff(g); synchronized (LOADED) { LOADED.put(g, Boolean.TRUE); } }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
            if (e instanceof IronGolem g) synchronized (LOADED) { LOADED.remove(g); WAR_TARGET.remove(g); }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(Golems::tick);
    }

    /** The buff, once per golem (the tag says it is done; the attributes are saved with the golem). */
    public static boolean buff(IronGolem g) {
        if (g.entityTags().contains(TAG)) return false;
        set(g, Attributes.MAX_HEALTH, HP);
        set(g, Attributes.ATTACK_DAMAGE, ATTACK);
        set(g, Attributes.ARMOR, ARMOR);
        set(g, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK);
        set(g, Attributes.MOVEMENT_SPEED, SPEED);
        set(g, Attributes.FOLLOW_RANGE, FOLLOW);
        g.setHealth(g.getMaxHealth());
        g.addTag(TAG);
        buffed++;
        return true;
    }

    private static void set(LivingEntity e, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, double v) {
        var inst = e.getAttribute(a);
        if (inst != null) inst.setBaseValue(v);
    }

    private static final List<IronGolem> work = new ArrayList<>();

    private static void tick(MinecraftServer server) {
        long t0 = System.nanoTime();
        work.clear();
        synchronized (LOADED) { work.addAll(LOADED.keySet()); }
        if (work.isEmpty()) return;
        BlockPos centre = War.cityCentre();
        boolean war = War.fighting() && centre != null;
        for (IronGolem g : work) {
            if (g.isRemoved() || !g.isAlive() || !(g.level() instanceof ServerLevel level)) continue;
            long now = level.getGameTime();
            // phase 14 (T-WH7): while the fight waits for him a golem stands down at once (every tick, its anger gone too),
            // so it never swings at a soldier or a tank in the wait; he himself it may still fight
            // (run 13's log: a golem hit by a soldier a tick before the pause kept that hit in mind, and the game's own "hit
            // back" rule picked the soldier again on its next tick and swung once: it forgets the hit as well)
            if (War.active() && !War.fighting() && g.getLastHurtByMob() != null && Side.of(g.getLastHurtByMob()) == Side.Team.MILITARY
                    && !(g.getLastHurtByMob() instanceof net.minecraft.world.entity.player.Player)) g.setLastHurtByMob(null);
            if (War.active() && !War.fighting() && g.getTarget() != null && Side.of(g.getTarget()) == Side.Team.MILITARY
                    && !(g.getTarget() instanceof net.minecraft.world.entity.player.Player)) {
                if (standDownLogs < 12) {
                    standDownLogs++;
                    LivingEntity t = g.getTarget();
                    System.out.println("[war] golem stand-down: " + g.blockPosition().toShortString() + " had " + t.getType().toShortString() + " " + Math.round(g.distanceTo(t))
                            + " away; hurt by " + (g.getLastHurtByMob() == null ? "none" : g.getLastHurtByMob().getType().toShortString() + " " + (g.tickCount - g.getLastHurtByMobTimestamp()) + " ticks ago")
                            + ", angry " + g.isAngry() + ", test " + Tactics.testOn + ", order " + Tactics.hasGolemOrder(g) + ", persistent " + g.getPersistentAngerTarget());
                }
                standDown(g);
            }
            if ((now + g.getId()) % 10 != 0) continue;
            // phase 11D: out on a sortie, or in the breach; phase 14: never while the fight waits for him (the self-test's
            // tactic checks run orders outside a war; in a war that waits, an order must not pick a soldier)
            if ((war || Tactics.testOn && !War.active()) && Tactics.golemOrder(level, g, now)) continue;
            if (!war) {
                // peace: the war's targets are dropped (a provoked golem keeps the player who hit it: Village.provoke)
                LivingEntity t = WAR_TARGET.remove(g);
                if (t != null && g.getTarget() == t) g.setTarget(null);
                // phase 14: while the fight waits for him, a golem drops any of the army it picked by itself (a swing back
                // at a soldier, vanilla's "hurt by" anger) as well
                if (War.active() && g.getTarget() != null && Side.of(g.getTarget()) == Side.Team.MILITARY) { g.setTarget(null); g.getNavigation().stop(); }
                continue;
            }
            if (g.distanceToSqr(centre.getX() + 0.5, g.getY(), centre.getZ() + 0.5) > WAR_RADIUS * WAR_RADIUS) continue;
            LivingEntity cur = g.getTarget();
            if (cur != null && cur.isAlive() && Side.of(cur) == Side.Team.MILITARY && fair(cur) && g.distanceToSqr(cur) < SEEK * SEEK) continue;
            LivingEntity best = nearestMilitary(level, g, SEEK);
            if (best != null) {
                g.setTarget(best);
                WAR_TARGET.put(g, best);
                warTargets++;
            } else if (cur == null || !cur.isAlive()) {
                // nothing to fight: walk to the gate and wait there (phase 11B tried waiting inside with the swordsmen: the
                // golems then met every soldier coming through the breach, and the city won 3 of 3 wars)
                BlockPos gate = War.cityGate();
                // phase 12: a golem already walking a path to the gate keeps it (a new path search every 2 s was the golems'
                // worst-tick cost: the flight recorder found it inside PathNavigation.createPath); a stopped or finished one gets a new one
                if (gate != null && (now + g.getId()) % 40 == 0 && g.distanceToSqr(gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5) > 36
                        && !(g.getNavigation().isInProgress() && gate.equals(g.getNavigation().getTargetPos()))) {
                    g.getNavigation().moveTo(gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5, 1.0);
                    sentToGate++;
                }
            }
        }
        PerfStats.SERVER.add("golems", t0);
    }

    /** Self-test and log: golem swings at the army stopped by the wait guard, and how many were logged. */
    public static int heldSwings, heldSwingLogs;

    /**
     * Phase 14 (T-WH7, withme run 16: 7 golem swings at soldiers while the fight waited, though {@link #tick} stood every
     * golem down each tick): the wait guard calls this the moment a golem's swing at the army is stopped. It logs what
     * the golem had in mind (the first 10) and stands it down right there, its target, anger, "hurt by" and path gone,
     * so it cannot swing again in the same tick or the next.
     */
    public static void heldSwing(IronGolem g, Entity victim) {
        heldSwings++;
        if (heldSwingLogs < 10) {
            heldSwingLogs++;
            boolean loaded;
            synchronized (LOADED) { loaded = LOADED.containsKey(g); }
            StringBuilder goals = new StringBuilder();
            try {
                var f = net.minecraft.world.entity.Mob.class.getDeclaredField("targetSelector");
                f.setAccessible(true);
                ((net.minecraft.world.entity.ai.goal.GoalSelector) f.get(g)).getAvailableGoals().forEach(w -> { if (w.isRunning()) goals.append(w.getGoal().getClass().getSimpleName()).append(' '); });
            } catch (ReflectiveOperationException | RuntimeException ex) { goals.append("?"); }
            System.out.println("[war] golem swing held: " + g.blockPosition().toShortString() + " at " + victim.getType().toShortString() + " " + Math.round(g.distanceTo(victim))
                    + " away; target " + (g.getTarget() == null ? "none" : g.getTarget().getType().toShortString() + (g.getTarget() == victim ? " (this one)" : ""))
                    + ", angry " + g.isAngry() + ", persistent " + g.getPersistentAngerTarget()
                    + ", hurt by " + (g.getLastHurtByMob() == null ? "none" : g.getLastHurtByMob().getType().toShortString())
                    + ", loaded " + loaded + ", order " + Tactics.hasGolemOrder(g) + ", target goals running: " + goals.toString().trim());
        }
        standDown(g);
        synchronized (LOADED) { LOADED.put(g, Boolean.TRUE); }
    }

    private static java.lang.reflect.Field targetSelector;
    /** Self-test: target goals stopped by a stand-down. */
    public static int goalsStopped;

    /** Stand down: no target, no anger, no "hurt by", no path, and the game's running target goals stopped (withme run 2:
     *  vanilla's HurtByTargetGoal, started by a tank's hit before the wait, kept its target and set it again every tick after
     *  it was cleared, so the golem swung at the tank 3 times in the wait). */
    static void standDown(IronGolem g) {
        g.setTarget(null); g.stopBeingAngry(); g.setLastHurtByMob(null); g.getNavigation().stop(); WAR_TARGET.remove(g);
        try {
            if (targetSelector == null) { targetSelector = net.minecraft.world.entity.Mob.class.getDeclaredField("targetSelector"); targetSelector.setAccessible(true); }
            for (var w : ((net.minecraft.world.entity.ai.goal.GoalSelector) targetSelector.get(g)).getAvailableGoals())
                if (w.isRunning()) { w.stop(); goalsStopped++; }
        } catch (ReflectiveOperationException | RuntimeException ex) { /* the target is cleared every tick anyway */ }
    }

    /** Players in creative or spectator are not fought. */
    static boolean fair(Entity e) {
        return !(e instanceof net.minecraft.world.entity.player.Player p) || (!p.isCreative() && !p.isSpectator());
    }

    /** The nearest living MILITARY unit within r of e (players in creative or spectator excepted). */
    public static LivingEntity nearestMilitary(ServerLevel level, Entity e, double r) {
        AABB box = e.getBoundingBox().inflate(r, r * 0.5, r);
        LivingEntity best = null;
        double bd = r * r;
        for (Entity c : level.getEntities(e, box, x -> x instanceof LivingEntity && x.isAlive() && !x.isSpectator() && Side.of(x) == Side.Team.MILITARY && fair(x))) {
            if (c.getRootVehicle() != c && c.getRootVehicle() instanceof LivingEntity v && Side.of(v) == Side.Team.MILITARY) c = v;   // riding: the vehicle is the target
            double d = e.distanceToSqr(c);
            if (d < bd) { bd = d; best = (LivingEntity) c; }
        }
        return best;
    }
}
