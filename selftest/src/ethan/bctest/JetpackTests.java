package ethan.bctest;

import ethan.warmachines.ModEntities;
import ethan.warmachines.ModItems;
import ethan.warmachines.WarMachines;
import ethan.warmachines.client.JetpackClient;
import ethan.warmachines.client.JetpackLayer;
import ethan.warmachines.entity.Helicopter;
import ethan.warmachines.entity.Parachute;
import ethan.warmachines.entity.Soldier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Ethan, 16 Oct 2026 ("give me a jetpack in the game, and give some other select soldiers on my team a jetpack and make sure
 * that there are no bugs with that"). BCTEST_ONLY=jetpack; also in full runs. On a stone deck 60 blocks up in open sky:
 * <ul>
 * <li>T-JP1 the kit puts the jetpack on him (what was on his chest goes to his bag);</li>
 * <li>T-JP2 a quick tap of Space is a plain jump (no take-off);</li>
 * <li>T-JP3 holding Space flies him up 8+ blocks; T-JP4 let go, he hovers (under 0.3 blocks of drift in 1.5 s);
 *     T-JP5 W flies him 8+ blocks along; T-JP6 Shift brings him down onto the deck, unhurt, the jetpack off;</li>
 * <li>T-JP7 off a helicopter 30 up with Shift and the jetpack on: no parachute, he hovers beside it;</li>
 * <li>T-JP8 three jetpack riflemen sent 36 blocks along the deck fly there (up 5+ over it) and land within 3 blocks,
 *     none timed out, none hurt; the jetpack and flames drawn on them and on him (third person), a picture;</li>
 * <li>T-JP10 the fuel: with 3 s left and Space held, it runs dry, lets him down onto the deck unhurt, and refills there.</li>
 * </ul>
 */
public final class JetpackTests {
    private JetpackTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }

    private static int t, step;
    private static BlockPos deck;
    private static final int LEN = 48, WID = 9, UP = 60;
    private static volatile boolean kitOk, heliBoarded, chuteSeen;
    private static volatile String kitMsg = "";
    private static double y0, yTop, hoverMin, hoverMax, x0, z0;
    private static int take0, land0, hov0, outs0, para0, flights0, landOk0, timeouts0, pDrawn0, sDrawn0, flames0;
    private static float health0;
    private static int dry0, landedAt = -1, fuelAt;
    private static boolean flyingAt12;
    private static GameType mode0;
    private static Helicopter heli;
    private static final List<Soldier> men = new ArrayList<>();
    private static volatile double menWorst = -1, menHurt;
    private static volatile int menFlew;
    private static GameType oldMode;

    private static void keys(Minecraft mc, boolean jump, boolean shift, boolean fwd) {
        mc.options.keyJump.setDown(jump);
        mc.options.keyShift.setDown(shift);
        mc.options.keyUp.setDown(fwd);
    }

    private static void buildDeck(ServerLevel l, boolean on) {
        for (int x = 0; x < LEN; x++) for (int z = 0; z < WID; z++)
            l.setBlock(deck.offset(x, 0, z), on ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
    }

    /** True when done. */
    public static boolean tick(Minecraft mc) {
        t++;
        var p = mc.player;
        if (p == null) return false;
        switch (step) {
            case 0 -> {   // the deck, him on it, survival, the kit
                if (t == 1) {
                    log("dbg jetpack checks start");
                    run(mc, () -> {
                        ServerPlayer sp = gp(mc);
                        ServerLevel l = sp.level();
                        if (sp.getVehicle() != null) sp.stopRiding();
                        if (ethan.warmachines.Doom.isDoom(sp)) { ethan.warmachines.Doom.deactivate(sp, false); log("dbg jetpack checks: the Mask of Doom was on, taken off"); }
                        oldMode = sp.gameMode();
                        sp.setGameMode(GameType.SURVIVAL);
                        int top = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, sp.getBlockX(), sp.getBlockZ());
                        deck = new BlockPos(sp.getBlockX() - 4, Math.min(top + UP, l.getMaxY() - 40), sp.getBlockZ() - 4);
                        buildDeck(l, true);
                        sp.teleportTo(deck.getX() + 4.5, deck.getY() + 1, deck.getZ() + 4.5);
                        sp.setYRot(-90f);   // facing +x, along the deck
                        sp.setHealth(sp.getMaxHealth());
                        // T-JP1: no jetpack anywhere, a vest on his chest: the kit puts the jetpack on, the vest into his bag
                        var inv = sp.getInventory();
                        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ModItems.JETPACK)) inv.setItem(i, ItemStack.EMPTY);
                        var ender = sp.getEnderChestInventory();
                        for (int i = 0; i < ender.getContainerSize(); i++) if (ender.getItem(i).is(ModItems.JETPACK)) ender.setItem(i, ItemStack.EMPTY);
                        sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.TACTICAL_VEST));
                        int vests0 = 0;
                        for (int i = 0; i < inv.getNonEquipmentItems().size(); i++) if (inv.getItem(i).is(ModItems.TACTICAL_VEST)) vests0 += inv.getItem(i).getCount();
                        for (int i = 0; i < ender.getContainerSize(); i++) if (ender.getItem(i).is(ModItems.TACTICAL_VEST)) vests0 += ender.getItem(i).getCount();
                        WarMachines.giveKit(sp);
                        int vests = 0;
                        for (int i = 0; i < inv.getNonEquipmentItems().size(); i++) if (inv.getItem(i).is(ModItems.TACTICAL_VEST)) vests += inv.getItem(i).getCount();
                        for (int i = 0; i < ender.getContainerSize(); i++) if (ender.getItem(i).is(ModItems.TACTICAL_VEST)) vests += ender.getItem(i).getCount();
                        boolean worn = sp.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.JETPACK);
                        kitOk = worn && vests == vests0 + 1;
                        kitMsg = "jetpack worn " + worn + ", the vest kept (" + vests0 + " -> " + vests + " in bag and ender chest), armour " + sp.getArmorValue();
                    });
                }
                if (t == 30) {
                    pass(kitOk && JetpackClient.worn(p) && p.getArmorValue() >= 6, "T-JP1: the kit puts the jetpack on him (" + kitMsg + "; his game sees it worn: " + JetpackClient.worn(p)
                            + ", armour now " + p.getArmorValue() + " (want 6+), keys line shown " + JetpackClient.hints + ")");
                    take0 = JetpackClient.takeOffs; land0 = JetpackClient.landings; hov0 = JetpackClient.airHovers;
                    health0 = p.getHealth();
                    mode0 = mc.gameMode == null ? null : mc.gameMode.getPlayerMode();
                }
                // T-JP2: a tap (2 ticks) is a plain jump
                if (t == 35) keys(mc, true, false, false);
                if (t == 37) keys(mc, false, false, false);
                if (t == 70) {
                    boolean ok = JetpackClient.takeOffs == take0 && !JetpackClient.flying && p.onGround();
                    pass(ok, "T-JP2: a tap of Space is a plain jump: take-offs " + (JetpackClient.takeOffs - take0) + " (want 0), on the deck again " + p.onGround() + ", y " + f2(p.getY() - deck.getY() - 1));
                    step = 1; t = 0;
                }
            }
            case 1 -> {   // T-JP3 up, T-JP4 hover, T-JP5 along, T-JP6 down
                if (t == 1) { y0 = p.getY(); keys(mc, true, false, false); }
                if (t == 41) {
                    keys(mc, false, false, false);
                    yTop = p.getY();
                    pass(JetpackClient.takeOffs - take0 == 1 && yTop - y0 >= 8, "T-JP3: holding Space 2 s flew him up " + f1(yTop - y0) + " blocks (want 8+), take-offs " + (JetpackClient.takeOffs - take0) + " (want 1), flames on " + (JetpackLayer.flames > 0));
                }
                if (t == 55) { hoverMin = p.getY(); hoverMax = p.getY(); }
                if (t > 55 && t <= 85) { hoverMin = Math.min(hoverMin, p.getY()); hoverMax = Math.max(hoverMax, p.getY()); }
                if (t == 86) {
                    pass(JetpackClient.flying && hoverMax - hoverMin < 0.3, "T-JP4: let go, he hovers: " + f2(hoverMax - hoverMin) + " blocks up and down in 1.5 s (want under 0.3), still flying " + JetpackClient.flying);
                    x0 = p.getX(); z0 = p.getZ();
                    keys(mc, false, false, true);
                }
                if (t == 116) {
                    keys(mc, false, false, false);
                    double d = Math.hypot(p.getX() - x0, p.getZ() - z0);
                    pass(d >= 8 && Math.abs(p.getY() - hoverMax) < 1.5, "T-JP5: W for 1.5 s flew him " + f1(d) + " blocks along (want 8+), height kept within " + f2(Math.abs(p.getY() - hoverMax)) + " (want under 1.5)");
                }
                if (t == 125) keys(mc, false, true, false);
                if (t > 125 && (p.onGround() && !JetpackClient.flying || t > 400)) {
                    keys(mc, false, false, false);
                    boolean ok = p.onGround() && !JetpackClient.flying && JetpackClient.landings - land0 >= 1 && p.getHealth() >= health0 && p.isAlive();
                    pass(ok, "T-JP6: Shift brought him down onto the deck in " + f1((t - 125) / 20.0) + " s (landed " + p.onGround() + ", jetpack off " + !JetpackClient.flying
                            + ", landings " + (JetpackClient.landings - land0) + "), health " + f1(health0) + " -> " + f1(p.getHealth()) + " (want no loss)");
                    step = 5; t = 0;
                }
            }
            case 5 -> {   // T-JP10 the fuel (Ethan, 16 Oct 2026 evening: with the jetpack and guns it was over for the men on the ground)
                if (t == 1) { dry0 = JetpackClient.dry; y0 = p.getY(); yTop = y0; health0 = p.getHealth(); keys(mc, true, false, false); }
                if (t == 12) { flyingAt12 = JetpackClient.flying; JetpackClient.fuel = 60; }   // lit by now (it lights after 6 ticks of Space): 3 s left
                if (t > 1) yTop = Math.max(yTop, p.getY());
                if (t > 40 && p.onGround() && !JetpackClient.flying && landedAt < 0) { keys(mc, false, false, false); landedAt = t; fuelAt = JetpackClient.fuel; }
                if (landedAt > 0 && t == landedAt + 40 || t > 600) {
                    keys(mc, false, false, false);
                    boolean ok = JetpackClient.dry - dry0 == 1 && yTop - y0 < 40 && landedAt > 0 && JetpackClient.fuel >= fuelAt + 120 && p.getHealth() >= health0;
                    pass(ok, "T-JP10 the fuel: Space held, 3 s of fuel left once lit (flying then " + flyingAt12 + "): it ran dry " + (JetpackClient.dry - dry0) + " time(s) (want 1), he went up " + f1(yTop - y0) + " (want under 40) and came down onto the deck "
                            + (landedAt > 0 ? "after " + f1((landedAt - 1) / 20.0) + " s" : "NEVER") + " with Space still held, health " + f1(health0) + " -> " + f1(p.getHealth()) + "; on the deck the fuel came back "
                            + fuelAt + " -> " + JetpackClient.fuel + " in 2 s (want +120); full is " + ethan.warmachines.PlayerBalance.JET_FUEL_TICKS + " ticks (25 s) in the air");
                    JetpackClient.fuel = ethan.warmachines.PlayerBalance.JET_FUEL_TICKS;
                    landedAt = -1;
                    step = 2; t = 0;
                }
            }
            case 2 -> {   // T-JP7 off a helicopter up high: no parachute, he hovers
                if (t == 1) {
                    outs0 = Helicopter.jetpackOuts; hov0 = JetpackClient.airHovers; chuteSeen = false;
                    run(mc, () -> {
                        ServerPlayer sp = gp(mc);
                        ServerLevel l = sp.level();
                        heli = ModEntities.HELICOPTER.create(l, EntitySpawnReason.COMMAND);
                        heli.snapTo(deck.getX() + 30, deck.getY() + 31, deck.getZ() + 4.5, -90f, 0f);
                        l.addFreshEntity(heli);
                        heli.displayPose(1f, 0f, 0f);
                        heli.setOnGround(false);
                        heliBoarded = heli.board(sp, 1);
                    });
                }
                if (t == 20) keys(mc, false, true, false);
                if (t == 28) keys(mc, false, false, false);
                if (t == 30) run(mc, () -> chuteSeen = gp(mc).getVehicle() instanceof Parachute);
                if (t == 32) { hoverMin = p.getY(); hoverMax = p.getY(); }
                if (t > 32 && t <= 60) { hoverMin = Math.min(hoverMin, p.getY()); hoverMax = Math.max(hoverMax, p.getY()); }
                if (t == 61) {
                    boolean ok = heliBoarded && Helicopter.jetpackOuts - outs0 == 1 && !chuteSeen && p.getVehicle() == null && JetpackClient.airHovers - hov0 == 1
                            && JetpackClient.flying && hoverMax - hoverMin < 0.5;
                    pass(ok, "T-JP7: Shift off a helicopter 30 up with the jetpack on: boarded " + heliBoarded + ", off without a parachute " + (Helicopter.jetpackOuts - outs0) + " (want 1, parachute " + chuteSeen
                            + "), hovering at once " + (JetpackClient.airHovers - hov0) + " (want 1), drift " + f2(hoverMax - hoverMin) + " in 1.4 s (want under 0.5)");
                    run(mc, () -> { if (heli != null) heli.discard(); });
                    keys(mc, false, true, false);   // down to the deck
                }
                if (t > 61 && (p.onGround() && !JetpackClient.flying || t > 600)) {
                    keys(mc, false, false, false);
                    if (!p.onGround()) log("dbg T-JP7: not down on the deck after 27 s (y " + f1(p.getY()) + ")");
                    step = 3; t = 0;
                }
            }
            case 3 -> {   // T-JP8 the jetpack riflemen
                if (t == 1) {
                    flights0 = Soldier.jetFlights; landOk0 = Soldier.jetLandedOk; timeouts0 = Soldier.jetTimeouts; Soldier.jetHighest = 0;
                    pDrawn0 = JetpackLayer.drawnPlayer; sDrawn0 = JetpackLayer.drawnSoldier; flames0 = JetpackLayer.flames;
                    menFlew = 0; menWorst = -1; menHurt = 0;
                    run(mc, () -> {
                        ServerPlayer sp = gp(mc);
                        ServerLevel l = sp.level();
                        sp.teleportTo(deck.getX() + 24.5, deck.getY() + 1, deck.getZ() + 1.5);
                        men.clear();
                        for (int i = 0; i < 3; i++) {
                            Vec3 at = new Vec3(deck.getX() + 2.5, deck.getY() + 1, deck.getZ() + 2.5 + i * 2);
                            Soldier s = Soldier.spawn(l, at, Soldier.Kind.RIFLEMAN, BlockPos.containing(at));
                            if (s == null) continue;
                            s.setJetpack(true);
                            men.add(s);
                        }
                    });
                }
                if (t == 10) run(mc, () -> { for (int i = 0; i < men.size(); i++) men.get(i).advance(new Vec3(deck.getX() + 40.5, deck.getY() + 1, deck.getZ() + 2.5 + i * 2)); });
                // he watches them from the middle of the deck, third person (his own jetpack in view too)
                if (t == 12) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (t >= 12 && t < 300) WarFeelTests.look(mc, (float) Math.toDegrees(Math.atan2(-(deck.getX() + 2.5 - p.getX()), deck.getZ() + 4.5 - p.getZ())) + (t > 60 ? 180f : 0f), t < 60 ? -15f : 10f);
                if (t == 40) JetViewTests.shot(mc, "jetpack_soldiers.png");
                if (t % 10 == 0 && t > 10) run(mc, () -> {
                    int f = 0;
                    double worst = 0, hurt = 0;
                    for (int i = 0; i < men.size(); i++) {
                        Soldier s = men.get(i);
                        if (s.jetFlying()) f++;
                        worst = Math.max(worst, Math.hypot(s.getX() - (deck.getX() + 40.5), s.getZ() - (deck.getZ() + 2.5 + i * 2)));
                        hurt += s.getMaxHealth() - s.getHealth();
                        if (Double.isNaN(s.getX() + s.getY() + s.getZ())) hurt += 1000;
                    }
                    menFlew = Math.max(menFlew, f);
                    menWorst = worst;
                    menHurt = hurt;
                });
                if (t >= 60 && t % 10 == 5 && (menWorst >= 0 && menWorst < 3 && Soldier.jetLandings - 0 >= 0 && allDown() || t > 600)) {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    int flights = Soldier.jetFlights - flights0, landed = Soldier.jetLandedOk - landOk0, to = Soldier.jetTimeouts - timeouts0;
                    boolean ok = flights >= 3 && landed >= 3 && to == 0 && menWorst < 3 && Soldier.jetHighest >= 5 && menHurt == 0;
                    pass(ok, "T-JP8: 3 jetpack riflemen sent 38 blocks: " + flights + " flights (want 3), " + landed + " landed on the spot (want 3), timed out " + to + " (want 0), the farthest ends "
                            + f1(menWorst) + " from his spot (want under 3), highest " + f1(Soldier.jetHighest) + " over the ground (want 5+), hurt " + f1(menHurt) + " (want 0), in " + f1(t / 20.0) + " s");
                    boolean drawn = JetpackLayer.drawnSoldier - sDrawn0 > 0 && JetpackLayer.drawnPlayer - pDrawn0 > 0 && JetpackLayer.flames - flames0 > 0;
                    pass(drawn, "T-JP8 drawn: the jetpack drawn on the soldiers " + (JetpackLayer.drawnSoldier - sDrawn0) + " times, on him " + (JetpackLayer.drawnPlayer - pDrawn0)
                            + ", flames " + (JetpackLayer.flames - flames0) + " (want each over 0); picture jetpack_soldiers.png");
                    run(mc, () -> {
                        for (Soldier s : men) s.discard();
                        men.clear();
                        ServerPlayer sp = gp(mc);
                        buildDeck(sp.level(), false);
                        // the jetpack back where the other checks expect it (the ender chest), his game mode back
                        var chest = sp.getItemBySlot(EquipmentSlot.CHEST);
                        if (chest.is(ModItems.JETPACK)) { sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY); sp.getEnderChestInventory().addItem(new ItemStack(ModItems.JETPACK)); }
                        if (oldMode != null) sp.setGameMode(oldMode);
                        sp.teleportTo(deck.getX() + 4.5, deck.getY() - UP + 2, deck.getZ() + 4.5);
                    });
                    step = 4; t = 0;
                }
            }
            default -> { keys(mc, false, false, false); return t > 40; }
        }
        return false;
    }

    private static volatile boolean down;
    private static boolean allDown() {
        boolean d = true;
        for (Soldier s : men) if (s.jetFlying() || !s.onGround()) d = false;
        down = d;
        return d && Soldier.jetLandings > 0;
    }

    static String f1(double v) { return String.format(java.util.Locale.ROOT, "%.1f", v); }
    static String f2(double v) { return String.format(java.util.Locale.ROOT, "%.2f", v); }
}
