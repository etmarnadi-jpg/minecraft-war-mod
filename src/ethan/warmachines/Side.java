package ethan.warmachines;

import net.minecraft.world.entity.Entity;

/**
 * Who fights whom (war spec 05, R18). The player, the soldiers and every war machine are MILITARY; villagers, iron
 * golems and (from phase 6) the city's defenders, cannons and catapults are CITY; everything else (zombies, cows) is
 * NONE and is not touched by the sides at all.
 * <p>Rules: in peace no unit picks a target on the other side (the old rule stays: hitting an iron golem makes the golems
 * hunt that player, see {@link Village#provoke}); in war each side may target the other; a unit never damages its own side
 * (checked in {@link Shooting.NoSelfHarm} for blasts, in {@link Shooting#shoot} for bullets and in the soldier itself).
 */
public final class Side {
    private Side() {}

    public enum Team { MILITARY, CITY, NONE }

    /** Anything that knows its own side (soldiers, machines, later the city's units and the military's cannons). */
    public interface Sided { Team team(); }

    public static Team of(Entity e) {
        if (e == null) return Team.NONE;
        if (e instanceof Sided s) return s.team();
        if (e instanceof net.minecraft.world.entity.player.Player) return Team.MILITARY;
        if (e instanceof net.minecraft.world.entity.npc.villager.Villager
                || e instanceof net.minecraft.world.entity.animal.golem.IronGolem) return Team.CITY;
        return Team.NONE;
    }

    /** Both on the same side, and that side is not NONE. */
    public static boolean friendly(Entity a, Entity b) {
        Team t = of(a);
        return t != Team.NONE && t == of(b);
    }

    /** On opposite sides (MILITARY against CITY). */
    public static boolean enemies(Entity a, Entity b) {
        Team ta = of(a), tb = of(b);
        return ta != Team.NONE && tb != Team.NONE && ta != tb;
    }
}
