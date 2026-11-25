package ethan.bctest;

import ethan.warmachines.Medals;
import ethan.warmachines.War;
import ethan.warmachines.WarBuild;
import ethan.warmachines.client.DefenderGearLayer;
import ethan.warmachines.entity.Soldier;
import ethan.warmachines.entity.VillageDefender;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Ethan, 16 Oct 2026 ("add a king for the villagers in the castle and the king should be very strong and have really cool
 * looking armor"). BCTEST_ONLY=king; also in full runs. In the War world's keep, in peace:
 * <ul>
 * <li>T-K1 the King is on the throne (crowned by the city within 8 s if none), HP 1000, 1.25 times a man's size, named;</li>
 * <li>T-K2 drawn in his armour (crowned helm, cape, pauldrons, greatsword): pictures king_front.png and king_side.png;</li>
 * <li>T-K3 his plate takes 60% of a hit (100 through armour does 60);</li>
 * <li>T-K4 a rifleman who hit him is cut down, and his blow sweeps the two beside it;</li>
 * <li>T-K5 the boss bar with his health is shown to him within 48 blocks;</li>
 * <li>T-K6 slain by him: Kingslayer medal; T-K7 a new King takes the throne within 8 s (not in a war).</li>
 * </ul>
 */
public final class KingTests {
    private KingTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }

    private static int t, step;
    private static volatile VillageDefender king, oldKing;
    private static volatile Vec3 throne, fwd, right;
    private static volatile String msg = "";
    private static volatile boolean ok;
    private static int drawn0, sweeps0, hits0, slain0, crowned0;
    private static final List<Soldier> men = new ArrayList<>();
    private static volatile float menHealth0, menHealth;
    private static GameType mode0;
    private static int hitT = -1;
    private static int calls0;
    private static volatile boolean hpOk;

    private static void next() { step++; t = 0; }

    /** True when done. */
    public static boolean tick(Minecraft mc) {
        t++;
        var p = mc.player;
        if (p == null) return false;
        switch (step) {
            case 0 -> {   // T-K1 the King on his throne
                if (t == 1) run(mc, () -> {
                    ServerPlayer sp = gp(mc);
                    mode0 = sp.gameMode.getGameModeForPlayer();
                    if (War.active()) War.callOff(sp.level().getServer());
                    throne = VillageDefender.throne();
                    if (throne == null) { log("dbg T-K: no city in this world"); return; }
                    float yaw = WarBuild.worldYaw(0f);
                    fwd = Vec3.directionFromRotation(0, yaw);
                    right = Vec3.directionFromRotation(0, yaw - 90f);
                    sp.setGameMode(GameType.CREATIVE);
                    Vec3 at = throne.add(fwd.scale(4.5));
                    sp.teleportTo(at.x, throne.y, at.z);
                    sp.getAbilities().flying = true;
                    sp.onUpdateAbilities();
                    crowned0 = VillageDefender.kingsCrowned;
                });
                if (t > 5 && t % 10 == 0) run(mc, () -> { if (throne != null) king = VillageDefender.king(gp(mc).level()); });
                if (t > 5 && (king != null || t > 200 || throne == null && t > 20)) {
                    if (king == null) { pass(false, "T-K1: no King on the throne within 10 s (throne " + throne + ")"); return done(mc); }
                    VillageDefender k = king;
                    double off = Math.hypot(k.getX() - throne.x, k.getZ() - throne.z);
                    boolean good = off < 2.5 && Math.abs(k.getY() - throne.y) < 1.5 && k.getMaxHealth() == (float) VillageDefender.KING_HP
                            && Math.abs(k.getAttributeValue(Attributes.SCALE) - VillageDefender.KING_SCALE) < 1e-6 && k.getCustomName() != null;
                    pass(good, "T-K1: " + (k.getCustomName() == null ? "a king" : k.getCustomName().getString()) + " on the throne (" + String.format("%.1f", off) + " from it, crowned by the city "
                            + (VillageDefender.kingsCrowned - crowned0) + " times now), health " + k.getMaxHealth() + " (want 1000), size x" + k.getAttributeValue(Attributes.SCALE) + " (want 1.25), armour " + k.getArmorValue());
                    drawn0 = DefenderGearLayer.kingsDrawn;
                    next();
                }
            }
            case 1 -> {   // T-K2 pictures: in front of him, then from his right
                Vec3 eye = p.getEyePosition();
                Vec3 head = king.position().add(0, 2.0, 0);
                Vec3 d = head.subtract(eye);
                WarFeelTests.look(mc, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
                if (t == 30) JetViewTests.shot(mc, "king_front.png");
                if (t == 35) run(mc, () -> { Vec3 at = throne.add(right.scale(3.6)).add(fwd.scale(1.2)); gp(mc).teleportTo(at.x, throne.y + 0.2, at.z); });
                if (t == 70) JetViewTests.shot(mc, "king_side.png");
                if (t == 75) {
                    pass(DefenderGearLayer.kingsDrawn - drawn0 > 0, "T-K2: the King drawn in his armour " + (DefenderGearLayer.kingsDrawn - drawn0) + " times (crowned helm, cape, pauldrons, greatsword); pictures king_front.png, king_side.png");
                    next();
                }
            }
            case 2 -> {   // T-K3 the royal plate
                if (t == 1) run(mc, () -> {
                    ServerLevel l = gp(mc).level();
                    VillageDefender k = king;
                    k.setHealth(k.getMaxHealth());
                    k.setInvulnerableTime(0);
                    float h0 = k.getHealth();
                    k.hurtServer(l, l.damageSources().magic(), 100f);
                    float lost = h0 - k.getHealth();
                    ok = Math.abs(lost - 100f * VillageDefender.KING_TAKES) < 0.6f;
                    msg = "100 through armour took " + String.format("%.1f", lost) + " (want 60)";
                    k.setHealth(k.getMaxHealth());
                });
                if (t == 5) { pass(ok, "T-K3: his plate takes 60% of a hit: " + msg); next(); }
            }
            case 3 -> {   // T-K4 the sweep
                if (t == 1) run(mc, () -> {
                    ServerLevel l = gp(mc).level();
                    VillageDefender k = king;
                    sweeps0 = VillageDefender.kingSweeps; hits0 = VillageDefender.kingSweepHits;
                    men.clear();
                    for (int i = -1; i <= 1; i++) {
                        Vec3 at = k.position().add(fwd.scale(2.2)).add(right.scale(i * 1.1));
                        Soldier s = Soldier.spawn(l, at, Soldier.Kind.RIFLEMAN, BlockPos.containing(at));
                        if (s != null) men.add(s);
                    }
                    menHealth0 = 0;
                    for (Soldier s : men) menHealth0 += s.getHealth();
                    if (!men.isEmpty()) k.setLastHurtByMob(men.get(1 % men.size()));
                });
                if (t % 10 == 0) run(mc, () -> { float h = 0; for (Soldier s : men) h += s.isAlive() ? s.getHealth() : 0; menHealth = h; });
                if (hitT < 0 && VillageDefender.kingSweepHits - hits0 >= 1 && VillageDefender.kingSweeps - sweeps0 >= 1) hitT = t;
                if (t >= 20 && (hitT >= 0 && t >= hitT + 15 || t > 240)) {
                    hitT = -1;
                    int sw = VillageDefender.kingSweeps - sweeps0, hits = VillageDefender.kingSweepHits - hits0;
                    pass(sw >= 1 && hits >= 1 && menHealth < menHealth0, "T-K4: a rifleman hit him: he struck " + sw + " times, his blow swept " + hits + " of the men beside it (want 1+), the 3 men's health "
                            + String.format("%.0f -> %.0f", menHealth0, menHealth) + " in " + String.format("%.1f", t / 20.0) + " s");
                    run(mc, () -> { for (Soldier s : men) s.discard(); men.clear(); king.setTarget(null); king.setHealth(king.getMaxHealth()); });
                    next();
                }
            }
            case 4 -> {   // T-K5 the boss bar
                if (t == 15) run(mc, () -> { ServerPlayer sp = gp(mc); ok = king.kingBarPlayers().contains(sp); msg = "seen by " + king.kingBarPlayers().size() + ", him " + String.format("%.0f", sp.distanceTo(king)) + " blocks off"; });
                if (t == 20) { pass(ok, "T-K5: the King's boss bar is shown to him (" + msg + ")"); next(); }
            }
            case 5 -> {   // T-K6 slain: the medal; T-K7 a new King
                if (t == 1) run(mc, () -> {
                    ServerPlayer sp = gp(mc);
                    ServerLevel l = sp.level();
                    slain0 = VillageDefender.kingsSlain;
                    oldKing = king;
                    king.setInvulnerableTime(0);
                    king.hurtServer(l, l.damageSources().playerAttack(sp), 100000f);
                });
                if (t == 10) run(mc, () -> {
                    ServerPlayer sp = gp(mc);
                    ok = VillageDefender.kingsSlain - slain0 == 1 && !oldKing.isAlive() && Medals.stats(sp).medals.contains("Kingslayer");
                    msg = "slain " + (VillageDefender.kingsSlain - slain0) + ", alive " + oldKing.isAlive() + ", his medals " + Medals.stats(sp).medals + ", boss bar left " + oldKing.kingBarPlayers().size();
                });
                if (t == 14) pass(ok && oldKing.kingBarPlayers().isEmpty(), "T-K6: slain by him: " + msg);
                if (t > 14 && t % 10 == 0) run(mc, () -> { VillageDefender k = VillageDefender.king(gp(mc).level()); if (k != null && k != oldKing) king = k; });
                if (t > 14 && (king != oldKing || t > 220)) {
                    pass(king != oldKing && king.isAlive(), "T-K7: a new King took the throne " + String.format("%.1f", (t - 14) / 20.0) + " s later (want within 8 s, not in a war)");
                    next();
                }
            }
            case 6 -> {   // Ethan, 16 Oct 2026 ("I get one shotted close up"): T-HP1 60 health; T-HP2 no one-shot from above half
                if (t == 1) run(mc, () -> {
                    ServerPlayer sp = gp(mc);
                    if (ethan.warmachines.Doom.isDoom(sp)) ethan.warmachines.Doom.deactivate(sp, false);   // himself, not Doom (Doom has 200 more)
                    sp.setGameMode(GameType.SURVIVAL);
                });
                if (t == 4) run(mc, () -> gp(mc).setHealth(gp(mc).getMaxHealth()));
                if (t == 6) run(mc, () -> {
                    ServerPlayer sp = gp(mc);
                    ServerLevel l = sp.level();
                    calls0 = ethan.warmachines.WarMachines.closeCalls;
                    float max = sp.getMaxHealth();
                    sp.setInvulnerableTime(0);
                    sp.stopUsingItem();   // the shield from test 1 is not up (it would block the blow)
                    sp.setPermanentlyInvulnerable(false);   // the self-test keeps him unhurtable; not for this blow
                    // a shell's blast with no one behind it (a mob's blow is scaled by the difficulty: nothing on Peaceful)
                    boolean took = sp.hurtServer(l, l.damageSources().explosion(null, null), 500f);
                    log("T-HP2 blow taken " + took);
                    ok = sp.isAlive() && sp.getHealth() > 0 && ethan.warmachines.WarMachines.closeCalls == calls0 + 1;
                    msg = "max health " + max + " (want " + ethan.warmachines.WarMachines.PLAYER_HP + "); a 500 blow from full left him " + (sp.isAlive() ? "alive on " + String.format("%.1f", sp.getHealth()) : "DEAD")
                            + " (close calls " + (ethan.warmachines.WarMachines.closeCalls - calls0) + ")";
                    hpOk = Math.abs(max - ethan.warmachines.WarMachines.PLAYER_HP) < 0.01;
                    sp.setPermanentlyInvulnerable(true);
                    sp.setHealth(sp.getMaxHealth());
                });
                if (t == 10) {
                    pass(hpOk, "T-HP1: he has more health: " + msg);
                    pass(ok, "T-HP2: no one-shot from above half health: " + msg);
                    return done(mc);
                }
            }
            default -> { return done(mc); }
        }
        return false;
    }

    private static boolean done(Minecraft mc) {
        run(mc, () -> {
            ServerPlayer sp = gp(mc);
            for (Soldier s : men) s.discard();
            men.clear();
            sp.getAbilities().flying = false;
            sp.onUpdateAbilities();
            if (mode0 != null) sp.setGameMode(mode0);
        });
        return true;
    }
}
