package ethan.bctest;

import ethan.warmachines.Doom;
import ethan.warmachines.DoomPayload;
import ethan.warmachines.Projectiles;
import ethan.warmachines.Shockwaves;
import ethan.warmachines.War;
import ethan.warmachines.client.DoomFx;
import ethan.warmachines.client.DoomLayer;
import ethan.warmachines.entity.Ordnance;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Ethan, 16 Oct 2026 ("the doom skin should look just like Avengers: Doomsday ... the power blasts and the balls of doom
 * and the attacks of doom should look like in Fortnite"). BCTEST_ONLY=doom; also in full runs (last: its blasts are far
 * from the base and the city). High over open ground beyond Fort Iron, seen from outside him:
 * <ul>
 * <li>T-D1 the suit drawn: hood, titanium mask, cloak, pauldrons, cuffs (doom_front.png, doom_back.png), health 200 + his own;</li>
 * <li>T-D2 Arcane Missiles: magic circles at his hands, three glowing missiles hand after hand, green blasts with shockwave rings
 *   (doom_missiles.png, doom_missile_blast.png);</li>
 * <li>T-D3 the Mystical Gigabomb: conjured over his head, thrown, a colossal blast (doom_gigabomb_charge.png, doom_gigabomb.png,
 *   doom_gigabomb_blast.png);</li>
 * <li>T-D4 the Foot Stomp: the green shockwave running out over the ground (doom_stomp.png).</li>
 * </ul>
 */
public final class DoomLookTests {
    private DoomLookTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }

    private static int t, step;
    private static GameType mode0;
    private static int head0, body0, fx0, drawn0, missiles0, conjured0, thrown0, slams0, waves0, exploded0;
    private static volatile float maxHp;
    private static final double X = 410, Z = -905, Y = 175;

    private static void next() { step++; t = 0; }

    public static boolean tick(Minecraft mc) {
        t++;
        if (mc.player == null) return false;
        switch (step) {
            case 0 -> {   // T-D1 the suit
                if (t == 1) run(mc, () -> {
                    ServerPlayer sp = gp(mc);
                    mode0 = sp.gameMode.getGameModeForPlayer();
                    if (War.active()) War.callOff(sp.level().getServer());
                    sp.setGameMode(GameType.SURVIVAL);
                    if (!Doom.isDoom(sp)) Doom.activate(sp, true);
                    sp.teleportTo(sp.level(), X, Y, Z, java.util.Set.of(), 180f, 0f, false);
                    sp.getAbilities().flying = true;
                    sp.onUpdateAbilities();
                    sp.setHealth(sp.getMaxHealth());
                    maxHp = sp.getMaxHealth();
                });
                WarFeelTests.look(mc, 180f, 0f);
                mc.player.setYBodyRot(180f); mc.player.yBodyRotO = 180f;   // his body square to the camera, not left turned from before
                if (t == 4) { JetViewTests.hideHud(mc, true); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); head0 = DoomLayer.drawnHead; body0 = DoomLayer.drawnBody; }
                if (t == 40) JetViewTests.shot(mc, "doom_front.png");
                if (t == 42) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (t == 70) JetViewTests.shot(mc, "doom_back.png");
                if (t == 72) {
                    int h = DoomLayer.drawnHead - head0, b = DoomLayer.drawnBody - body0;
                    pass(h > 0 && b > 0 && maxHp >= 199f + ethan.warmachines.WarMachines.PLAYER_HP - 20,
                            "T-D1: Doctor Doom drawn: hood, titanium mask and glowing eyes " + h + " times, cloak, pauldrons, cuffs " + b + " times; health " + maxHp
                                    + "; pictures doom_front.png, doom_back.png");
                    next();
                }
            }
            case 1 -> {   // T-D2 Arcane Missiles: on the ground, aimed a little down, so they land about 15 blocks ahead
                if (t == 1) run(mc, () -> ground(gp(mc)));
                // first a volley up into the sky (the balls seen in flight over his head), then one at the ground ahead
                WarFeelTests.look(mc, 180f, t < 40 ? -14f : 9f);
                mc.player.setYBodyRot(180f); mc.player.yBodyRotO = 180f;
                if (t == 10) run(mc, () -> {
                    missiles0 = Doom.missiles; fx0 = Ordnance.fx; exploded0 = Projectiles.exploded;
                    Doom.handle(gp(mc), DoomPayload.SINGLE);
                });
                if (t == 11) drawn0 = DoomFx.drawn;
                if (t == 18) JetViewTests.shot(mc, "doom_missiles.png");
                if (t == 42) run(mc, () -> Doom.handle(gp(mc), DoomPayload.SINGLE));
                if (t == 56) JetViewTests.shot(mc, "doom_missile_blast.png");
                if (t == 90) {
                    int m = Doom.missiles - missiles0, fx = Ordnance.fx - fx0, d = DoomFx.drawn - drawn0, ex = Projectiles.exploded - exploded0;
                    pass(m == 6 && fx >= 10 && d > 0 && ex >= 1, "T-D2: Arcane Missiles: " + m + " missiles in two volleys (want 6), " + fx + " glowing effects made (circles, balls, blasts, rings), drawn "
                            + d + " times, " + ex + " blew up; pictures doom_missiles.png, doom_missile_blast.png");
                    next();
                }
            }
            case 2 -> {   // T-D3 the Mystical Gigabomb
                WarFeelTests.look(mc, 180f, t < 12 ? -4f : 4f);   // the Gigabomb thrown about 25 blocks off
                mc.player.setYBodyRot(180f); mc.player.yBodyRotO = 180f;
                if (t == 3) run(mc, () -> {
                    conjured0 = Doom.conjured; thrown0 = Doom.thrown; waves0 = Shockwaves.started; exploded0 = Projectiles.exploded;
                    Doom.handle(gp(mc), DoomPayload.DOUBLE);
                });
                if (t == 13) JetViewTests.shot(mc, "doom_gigabomb_charge.png");
                if (t == 24) JetViewTests.shot(mc, "doom_gigabomb.png");
                if (t > 17 && t < 120 && Shockwaves.started > waves0 && blastT < 0) blastT = t;   // the Gigabomb's own quake: it hit
                if (blastT > 0 && t == blastT + 5) JetViewTests.shot(mc, "doom_gigabomb_blast.png");
                if (t == 130) {
                    pass(Doom.conjured - conjured0 == 1 && Doom.thrown - thrown0 == 1 && Shockwaves.started > waves0 && blastT > 0,
                            "T-D3: the Mystical Gigabomb conjured over his head (" + (Doom.conjured - conjured0) + "), thrown after " + Doom.GIGA_CHARGE + " ticks (" + (Doom.thrown - thrown0)
                                    + "), blew up " + (blastT > 0 ? String.format("%.1f", (blastT - 3) / 20.0) + " s after the double tap" : "NEVER") + "; pictures doom_gigabomb_charge.png, doom_gigabomb.png, doom_gigabomb_blast.png");
                    blastT = -1;
                    next();
                }
            }
            case 3 -> {   // T-D4 the Foot Stomp
                if (t == 1) run(mc, () -> ground(gp(mc)));
                WarFeelTests.look(mc, 180f, 20f);
                mc.player.setYBodyRot(180f); mc.player.yBodyRotO = 180f;
                if (t == 30) run(mc, () -> { slams0 = Doom.slams; fx0 = Ordnance.fx; Doom.handle(gp(mc), DoomPayload.SLAM); });
                if (t == 37) JetViewTests.shot(mc, "doom_stomp.png");
                if (t == 50) {
                    pass(Doom.slams - slams0 == 1 && Ordnance.fx - fx0 >= 2, "T-D4: the Foot Stomp: the shockwave ran out over the ground (" + (Doom.slams - slams0) + " stomp, "
                            + (Ordnance.fx - fx0) + " effects); picture doom_stomp.png");
                    return done(mc);
                }
            }
            default -> { return done(mc); }
        }
        return false;
    }

    private static int blastT = -1;

    /** On the ground, on open land beyond Fort Iron (the base is 300 blocks behind him). */
    private static void ground(ServerPlayer sp) {
        ServerLevel l = sp.level();
        double gx = X, gz = Z - 70;
        int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) gx, (int) gz);
        sp.getAbilities().flying = false;
        sp.onUpdateAbilities();
        // the tall grass round him cut, or it stands in front of the camera in every picture
        for (int dx = -8; dx <= 8; dx++)
            for (int dz = -12; dz <= 5; dz++)
                for (int dy = -1; dy <= 2; dy++) {
                    net.minecraft.core.BlockPos b = new net.minecraft.core.BlockPos((int) gx + dx, top + dy, (int) gz + dz);
                    var st = l.getBlockState(b);
                    if (!st.isAir() && st.canBeReplaced() && st.getFluidState().isEmpty()) l.setBlock(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
        sp.teleportTo(l, gx, top, gz, java.util.Set.of(), 180f, 0f, false);
    }

    private static boolean done(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        JetViewTests.hideHud(mc, false);
        run(mc, () -> {
            ServerPlayer sp = gp(mc);
            if (Doom.isDoom(sp)) Doom.deactivate(sp, false);
            sp.setHealth(sp.getMaxHealth());
            if (mode0 != null) sp.setGameMode(mode0);
        });
        return true;
    }
}
