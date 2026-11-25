package ethan.warmachines;

import ethan.warmachines.entity.VillageDefender;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.player.Player;

/**
 * Ethan, 16 Oct 2026 ("I get one shotted and sometimes can't do anything against the soldiers and golems and the other
 * side ... also not too much, not too little, find the sweet spot"). Every lever for HIM (a player) in one place; nothing
 * here touches the AI against the AI, so the fair wars stay as they were. Measured with the real damage code by
 * T-BAL1..T-BAL4 (BalanceTests, BCTEST_ONLY=balance), Normal difficulty, no armour on him:
 * <ul>
 * <li>his health {@link #HP} (three rows of hearts), and no single hit kills him from above half (WarMachines.closeCall);</li>
 * <li>an iron golem's punch (20 to 59 before this) and the King's blow (36) on him are scaled by {@link #TAKEN_FROM_GOLEM}
 *     and {@link #TAKEN_FROM_KING}: he lives through 3 of either, the 4th or 5th kills him;</li>
 * <li>his own guns on the city's defenders and golems are scaled by {@link #GUN_VS_DEFENDER} and {@link #GUN_VS_GOLEM}
 *     (before armour): with the AK an archer in about 5 hits, a swordsman in about 8, a golem in
 *     under one 45-round magazine (balance run 5: 5, 8 and 38); a knight takes rounds from the front on his shield (95), so
 *     he is flanked; the King (1000 health, armour 24) is left the boss he is. A soldier's AK round on him is about 3.6:
 *     about 17 kill him (unchanged).</li>
 * <li>Ethan, 16 Oct 2026 evening ("when I have the jetpack ... for ground soldiers it is over for them if I have the jetpack
 *     and guns"): up on his jetpack ({@link #flying}) his guns throw {@link #JET_SPREAD} degrees wide (a hovering man is no
 *     gun platform: close in he still hits, from far off half his rounds miss), the city's archers shoot him before anyone
 *     else, and the city's hits on him do {@link #FLYING_TAKEN} times as much (nowhere to take cover up there); the jetpack
 *     has fuel for {@link #JET_FUEL_TICKS} ticks in the air and refills on the ground (client JetpackClient).</li>
 * </ul>
 */
public final class PlayerBalance {
    private PlayerBalance() {}

    /** His most health (vanilla 20). */
    public static final double HP = 60;
    /** Damage he takes from an iron golem's punch and from the King's blows (and the King's sweep). */
    public static final float TAKEN_FROM_GOLEM = 0.33f, TAKEN_FROM_KING = 0.5f;
    /** His guns' damage on an iron golem and on the city's other defenders (archers, swordsmen, knights; not the King). */
    public static final float GUN_VS_GOLEM = 2.0f, GUN_VS_DEFENDER = 1.5f;

    /** His guns' extra spread (degrees) while he is up on his jetpack. */
    public static final float JET_SPREAD = 3f;
    /** The city's hits on him while he is up on his jetpack. */
    public static final float FLYING_TAKEN = 1.5f;
    /** The jetpack's fuel: ticks of flight from full (25 s); it refills JET_REFILL times as fast on the ground. */
    public static final int JET_FUEL_TICKS = 500, JET_REFILL = 4;

    /** Up on his jetpack: worn, on no vehicle, nothing solid within 1.5 blocks under his feet. */
    public static boolean flying(Player p) {
        if (p.getVehicle() != null || p.getAbilities().flying || !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ModItems.JETPACK)) return false;
        var l = p.level();
        for (double dy : new double[]{0.2, 0.8, 1.5}) {
            var b = net.minecraft.core.BlockPos.containing(p.getX(), p.getY() - dy, p.getZ());
            if (!l.getBlockState(b).getCollisionShape(l, b).isEmpty() || !l.getFluidState(b).isEmpty()) return false;
        }
        return true;
    }

    /** Self-test: the last hit on him before and after this scaling. */
    public static volatile float lastRaw, lastScaled;

    /** Every hit on him (Player.hurtServer, PlayerBalanceMixin). */
    public static float taken(Player p, DamageSource src, float amount) {
        Entity by = src.getEntity();
        float k = by instanceof IronGolem ? TAKEN_FROM_GOLEM
                : by instanceof VillageDefender d && d.rank() == VillageDefender.Rank.KING ? TAKEN_FROM_KING : 1f;
        if (by != null && Side.of(by) == Side.Team.CITY && flying(p)) k *= FLYING_TAKEN;
        lastRaw = amount;
        lastScaled = amount * k;
        return amount * k;
    }

    /** A round from his gun on this target (Shooting.shoot). */
    public static float dealt(Player shooter, Entity target, float dmg) {
        if (target instanceof IronGolem) return dmg * GUN_VS_GOLEM;
        if (target instanceof VillageDefender d && d.rank() != VillageDefender.Rank.KING) return dmg * GUN_VS_DEFENDER;
        return dmg;
    }
}
