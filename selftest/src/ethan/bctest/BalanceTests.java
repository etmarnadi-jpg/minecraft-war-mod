package ethan.bctest;

import ethan.warmachines.Golems;
import ethan.warmachines.ModItems;
import ethan.warmachines.PlayerBalance;
import ethan.warmachines.Shooting;
import ethan.warmachines.War;
import ethan.warmachines.entity.VillageDefender;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ethan, 16 Oct 2026 ("I get one shotted and sometimes can't do anything against the soldiers and golems and the other side
 * ... also not too much, not too little, find the sweet spot"). BCTEST_ONLY=balance on "War world"; also in full runs.
 * The real blows and the real gun code on open ground beyond Fort Iron, him on Normal with no armour (the worst case):
 * <ul>
 * <li>T-BAL1 a war golem's punch (20 punches): he lives through his 3 worst ones; about 5 kill him (not unkillable);</li>
 * <li>T-BAL2 the King's blow (6 blows): he lives through 3, the 4th kills him;</li>
 * <li>T-BAL5 up on his jetpack his AK misses more from far off, and the city's hits on him do more;</li>
 * <li>T-BAL3 his AK against the city: an archer in about 5 rounds, a swordsman in 6 to 10, a golem in one 45-round magazine
 *     or less (and a knight logged);</li>
 * <li>T-BAL4 the defenders' own blows on him unchanged (a swordsman's and a knight's, logged with the hits that kill him).</li>
 * </ul>
 * The levers are in PlayerBalance; no AI against AI number changes.
 */
public final class BalanceTests {
    private BalanceTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }

    private static int t;
    private static volatile boolean done;

    public static boolean tick(Minecraft mc) {
        t++;
        if (mc.player == null) return false;
        if (t == 1) mc.getSingleplayerServer().execute(() -> {
            try { measure(gp(mc)); } catch (Throwable e) { log("FAIL T-BAL the balance checks threw " + e); e.printStackTrace(); }
            finally { done = true; }
        });
        return done && t > 3;
    }

    private static final double X = 410, Z = -975;

    private static void measure(ServerPlayer sp) {
        ServerLevel l = sp.level();
        if (War.active()) War.callOff(l.getServer());
        if (ethan.warmachines.Doom.isDoom(sp)) ethan.warmachines.Doom.deactivate(sp, false);   // himself, not Doom
        GameType mode0 = sp.gameMode.getGameModeForPlayer();
        Vec3 back = sp.position();
        sp.setGameMode(GameType.SURVIVAL);
        sp.stopUsingItem();
        sp.stopRiding();
        // no armour (the worst case): what he wears goes back afterwards
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};
        ItemStack[] worn = new ItemStack[slots.length];
        for (int i = 0; i < slots.length; i++) { worn[i] = sp.getItemBySlot(slots[i]).copy(); sp.setItemSlot(slots[i], ItemStack.EMPTY); }
        // balance run 2: far from where he was, the chunk was not loaded and the height came back as the world's floor (-64)
        for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) l.getChunk(((int) X >> 4) + cx, ((int) Z >> 4) + cz);
        int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) X, (int) Z);
        Vec3 here = new Vec3(X + 0.5, top, Z + 0.5);
        sp.teleportTo(l, here.x, here.y, here.z, java.util.Set.of(), 0f, 0f, false);
        float max = sp.getMaxHealth();
        List<LivingEntity> made = new ArrayList<>();
        // a mob's blow is scaled by the difficulty: measured on Normal (his worlds), the world's own put back afterwards
        net.minecraft.world.Difficulty diff0 = l.getDifficulty();
        l.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        try {
            sp.setPermanentlyInvulnerable(false);
            sp.getAbilities().invulnerable = false;
            sp.onUpdateAbilities();
            log(String.format(Locale.ROOT, "dbg balance: difficulty %s (was %s), mode %s, invulnerable %b/%b, health %.1f of %.1f, at %s", l.getDifficulty(), diff0,
                    sp.gameMode.getGameModeForPlayer(), sp.isInvulnerable(), sp.getAbilities().invulnerable, sp.getHealth(), max, sp.blockPosition().toShortString()));
            // ---- T-BAL1 the golem's punch
            IronGolem g = EntityTypes.IRON_GOLEM.create(l, EntitySpawnReason.COMMAND);
            g.snapTo(here.x, here.y, here.z + 2.5, 180f, 0f);
            l.addFreshEntity(g); made.add(g);
            Golems.buff(g);
            g.setNoAi(true);
            List<Float> gp = blows(sp, g, here, 20);
            float[] gs = sorted(gp);
            float worst3 = gs[0] + gs[1] + gs[2], avg = avg(gp);
            int toKill = (int) Math.ceil(max / Math.max(0.01f, avg));
            g.discard();   // balance run 3: left standing, it took the AK's rounds meant for the targets behind it
            pass(worst3 < max && toKill <= 6, String.format(Locale.ROOT, "T-BAL1 a war golem's punch on him (no armour, Normal): %d punches %.1f to %.1f, %.1f on average (x%.2f of the golem's %.0f-%.0f); his 3 worst %.1f of his %.0f (want under: he lives through 3), about %d average punches kill him (want 6 or fewer: not unkillable)",
                    gp.size(), gs[gs.length - 1], gs[0], avg, PlayerBalance.TAKEN_FROM_GOLEM, PlayerBalance.lastRaw > 0 ? 20f : 0f, 59f, worst3, max, toKill));
            // ---- T-BAL2 the King's blow
            VillageDefender k = VillageDefender.spawn(l, here.add(0, 0, 3), VillageDefender.Rank.KING, BlockPos.containing(here.add(0, 0, 3)), 180f);
            List<Float> kp = new ArrayList<>();
            if (k != null) {
                made.add(k);
                k.setNoAi(true);
                kp = blows(sp, k, here, 6);
                k.discard();
            }
            float kMax = kp.isEmpty() ? 0 : sorted(kp)[0], kMin = kp.isEmpty() ? 0 : sorted(kp)[kp.size() - 1];
            pass(k != null && kp.size() == 6 && 3 * kMax < max && 4 * kMin >= max, String.format(Locale.ROOT, "T-BAL2 the King's blow on him: %d blows %.1f to %.1f (x%.2f of his %.0f); 3 blows %.1f of his %.0f (want under), 4 blows %.1f (want %.0f or more: the 4th kills)",
                    kp.size(), kMin, kMax, PlayerBalance.TAKEN_FROM_KING, VillageDefender.KING_BLOW, 3 * kMax, max, 4 * kMin, max));
            // ---- T-BAL4 the swordsman's and the knight's blows (unchanged)
            StringBuilder melee = new StringBuilder();
            for (VillageDefender.Rank r : new VillageDefender.Rank[]{VillageDefender.Rank.SWORDSMAN, VillageDefender.Rank.KNIGHT}) {
                VillageDefender d = VillageDefender.spawn(l, here.add(0, 0, 2.5), r, BlockPos.containing(here.add(0, 0, 2.5)), 180f);
                if (d == null) continue;
                made.add(d);
                d.setNoAi(true);
                List<Float> dp = blows(sp, d, here, 4);
                float a = avg(dp);
                melee.append(String.format(Locale.ROOT, "%s %.1f a blow, %d blows kill him; ", r.name().toLowerCase(Locale.ROOT), a, (int) Math.ceil(max / Math.max(0.01f, a))));
                d.discard();
            }
            pass(melee.length() > 0, "T-BAL4 the defenders' own blows on him (unchanged): " + melee);
            // ---- T-BAL3 his AK
            sp.setHealth(max);
            sp.setPermanentlyInvulnerable(true);
            int golemRounds = rounds(sp, l, here, null);
            int archer = rounds(sp, l, here, VillageDefender.Rank.ARCHER), sword = rounds(sp, l, here, VillageDefender.Rank.SWORDSMAN), knight = rounds(sp, l, here, VillageDefender.Rank.KNIGHT);
            pass(archer > 0 && archer <= 7 && sword >= 6 && sword <= 10 && golemRounds > 0 && golemRounds <= 45,
                    String.format(Locale.ROOT, "T-BAL3 his AK (8 a round; x%.1f on defenders, x%.1f on golems, before their armour): an archer in %d rounds (want 7 or fewer), a swordsman in %d (want 6 to 10), a knight in %d, a war golem in %d (want 45 or fewer: one magazine)",
                            PlayerBalance.GUN_VS_DEFENDER, PlayerBalance.GUN_VS_GOLEM, archer, sword, knight, golemRounds));
            // ---- T-BAL5 up on his jetpack (Ethan, 16 Oct 2026 evening: "if I have the jetpack and guns it is over for them")
            int ground = 0, air = 0;
            for (int i = 0; i < 3; i++) ground += rounds(sp, l, here, VillageDefender.Rank.ARCHER, here, 24);
            boolean flyGround = PlayerBalance.flying(sp);
            sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ethan.warmachines.ModItems.JETPACK));
            Vec3 up = here.add(0, 10, 0);
            for (int i = 0; i < 3; i++) air += rounds(sp, l, here, VillageDefender.Rank.ARCHER, up, 24);
            sp.teleportTo(l, up.x, up.y, up.z, java.util.Set.of(), 0f, 0f, false);
            boolean flyAir = PlayerBalance.flying(sp);
            VillageDefender a = VillageDefender.spawn(l, here.add(0, 0, 24), VillageDefender.Rank.ARCHER, BlockPos.containing(here), 180f);
            float took = a == null ? -1 : PlayerBalance.taken(sp, l.damageSources().mobAttack(a), 7f);
            if (a != null) a.discard();
            sp.teleportTo(l, here.x, here.y, here.z, java.util.Set.of(), 0f, 0f, false);
            boolean flyBack = PlayerBalance.flying(sp);
            sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            pass(!flyGround && flyAir && !flyBack && ground > 0 && air >= ground * 3 / 2 && Math.abs(took - 7f * PlayerBalance.FLYING_TAKEN) < 0.01,
                    String.format(Locale.ROOT, "T-BAL5 up on his jetpack: his AK took %.1f rounds an archer 24 away from the air (10 up) against %.1f from the ground (want 1.5 times or more: %.0f degrees wider); an archer's 7 on him up there does %.1f (want %.1f); "
                            + "seen as flying on the ground %b, 10 up %b, back down %b", air / 3.0, ground / 3.0, PlayerBalance.JET_SPREAD, took, 7f * PlayerBalance.FLYING_TAKEN, flyGround, flyAir, flyBack));
        } finally {
            for (LivingEntity e : made) if (e.isAlive()) e.discard();
            for (int i = 0; i < slots.length; i++) sp.setItemSlot(slots[i], worn[i]);
            sp.setPermanentlyInvulnerable(true);
            sp.setHealth(sp.getMaxHealth());
            sp.teleportTo(l, back.x, back.y, back.z, java.util.Set.of(), sp.getYRot(), sp.getXRot(), false);
            sp.setGameMode(mode0);
            l.getServer().setDifficulty(diff0, true);
        }
    }

    /** n blows from this attacker's own melee code on him, each from full health; what each one took. */
    private static List<Float> blows(ServerPlayer sp, Mob by, Vec3 here, int n) {
        ServerLevel l = sp.level();
        List<Float> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            sp.teleportTo(l, here.x, here.y, here.z, java.util.Set.of(), 0f, 0f, false);
            sp.setDeltaMovement(Vec3.ZERO);
            sp.setHealth(sp.getMaxHealth());
            sp.setInvulnerableTime(0);
            sp.damageCooldownTime = 0;   // balance run 3: the blow cooldown (the 2nd blow in a row took only what it had over the 1st)
            float before = sp.getHealth();
            boolean hit = by.doHurtTarget(l, sp);
            out.add(before - sp.getHealth());
            if (i < 2) log(String.format(Locale.ROOT, "dbg balance: %s's blow: hit %b, took %.1f (raw %.1f, scaled %.1f), %.1f apart", by.getType().toShortString(), hit, before - sp.getHealth(),
                    PlayerBalance.lastRaw, PlayerBalance.lastScaled, by.distanceTo(sp)));
        }
        sp.setHealth(sp.getMaxHealth());
        return out;
    }

    /** His AK's rounds (the real gun code, no spread) into one of these 8 in front of him until it dies (null = a war golem). */
    private static int rounds(ServerPlayer sp, ServerLevel l, Vec3 here, VillageDefender.Rank r) { return rounds(sp, l, here, r, here, 8); }

    /** The same, him at `from`, the target `dist` in front of `here`. */
    private static int rounds(ServerPlayer sp, ServerLevel l, Vec3 here, VillageDefender.Rank r, Vec3 from0, double dist) {
        Vec3 at = here.add(0, 0, dist);
        LivingEntity e;
        if (r == null) {
            IronGolem g = EntityTypes.IRON_GOLEM.create(l, EntitySpawnReason.COMMAND);
            g.snapTo(at.x, at.y, at.z, 180f, 0f);
            l.addFreshEntity(g);
            Golems.buff(g);
            e = g;
        } else e = VillageDefender.spawn(l, at, r, BlockPos.containing(at), 180f);
        if (e == null) return -1;
        if (e instanceof Mob m) m.setNoAi(true);
        int n = 0;
        try {
            while (e.isAlive() && n < 300) {
                sp.teleportTo(l, from0.x, from0.y, from0.z, java.util.Set.of(), 0f, 0f, false);
                Vec3 from = sp.getEyePosition(), aim = e.getBoundingBox().getCenter().subtract(from).normalize();
                Vec3 hitAt = Shooting.shoot(sp, from, aim, ModItems.AK.range, 0f, ModItems.AK.damage, 0f, SoundEvents.FIREWORK_ROCKET_BLAST, 1.35f, 0.05f);
                n++;
                if (n == 1) log(String.format(Locale.ROOT, "dbg balance: AK round 1 on a %s: landed %s (it stands at %s), its health %.1f of %.1f", e.getType().toShortString(),
                        hitAt == null ? "nowhere" : String.format(Locale.ROOT, "%.1f %.1f %.1f", hitAt.x, hitAt.y, hitAt.z), e.position().toString(), e.getHealth(), e.getMaxHealth()));
            }
        } finally {
            boolean dead = !e.isAlive();
            e.discard();   // balance run 4: a dead golem's body still stood for its death fall and took the next target's rounds
            if (!dead) n = -1;
        }
        return n;
    }

    private static float[] sorted(List<Float> v) {
        float[] a = new float[v.size()];
        for (int i = 0; i < a.length; i++) a[i] = v.get(i);
        java.util.Arrays.sort(a);
        for (int i = 0; i < a.length / 2; i++) { float x = a[i]; a[i] = a[a.length - 1 - i]; a[a.length - 1 - i] = x; }
        return a;
    }

    private static float avg(List<Float> v) { float s = 0; for (float x : v) s += x; return v.isEmpty() ? 0 : s / v.size(); }
}
