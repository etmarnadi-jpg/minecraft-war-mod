package ethan.warmachines.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A vehicle with pintle or ring guns that riders fire (war phase 7 helicopter door guns, phase 8 gun Humvee). The player
 * at one fires with the use key (Weapons), a soldier gunner through {@link #doorGunFire}.
 */
public interface GunMount {
    /** True if this rider sits at a gun. */
    boolean isGunSeat(Entity e);
    /** The seat this rider sits in, or -1. */
    int seatOf(Entity e);
    /** The player at a gun fires: {muzzle, direction}, or null if he is not at one. */
    Vec3[] playerGun(Player p);
    /** A gunner's muzzle turned toward target (null = outside the gun's arc); fire = this is a real shot. */
    Vec3 doorGunFire(Entity gunner, Vec3 target, boolean fire);
    /** The driver's (pilot's) seat: no hand gun there. */
    default boolean isDriverSeat(Entity e) { return seatOf(e) == 0; }
    /** The name on the ammo line for a player at this gun. */
    default String gunName(Entity e) { return "Door gun"; }
}
