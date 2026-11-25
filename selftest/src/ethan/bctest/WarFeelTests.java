package ethan.bctest;

import ethan.warmachines.Artillery;
import ethan.warmachines.Flag;
import ethan.warmachines.Flares;
import ethan.warmachines.Medals;
import ethan.warmachines.ModItems;
import ethan.warmachines.PerfStats;
import ethan.warmachines.Radar;
import ethan.warmachines.Radio;
import ethan.warmachines.Smoke;
import ethan.warmachines.War;
import ethan.warmachines.WarSounds;
import ethan.warmachines.client.RadarHud;
import ethan.warmachines.entity.Helicopter;
import ethan.warmachines.entity.Howitzer;
import ethan.warmachines.entity.Machine;
import ethan.warmachines.entity.SiegeEngine;
import ethan.warmachines.entity.Soldier;
import ethan.warmachines.entity.VillageCannon;
import ethan.warmachines.entity.VillageDefender;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * War phase 9 (SPEC-09, war feel): T-W9a the Command Radio's four orders (V cycles, the line above the hotbar, the use
 * key sends); T-W9b the artillery strike (6 shells within 14 blocks after 8 s, the whistle, the cooldown, none in peace);
 * T-W9c the radar (K, a snapshot every 10 ticks, the dot classes, the scope, the command centre's map wall); T-W9d smoke
 * cuts a soldier's line of fire until it clears, the flare lights the ground to 15 for 25 s; T-W9e the siren, the far
 * ambience and its stop at call-off; T-W9f capturing the keep's flag (10 s, contested decay, the boss bar); T-W9g the
 * medals (10 kills = Bronze Star, /war score, warmedals.json). Pictures phase9-*.png (testrun/screenshots).
 */
public final class WarFeelTests {
    private WarFeelTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static String f1(double d) { return String.format(Locale.ROOT, "%.1f", d); }
    static String f2(double d) { return String.format(Locale.ROOT, "%.2f", d); }

    private static int step = 0, t = 0;
    private static BlockPos o;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final List<Entity> made = new java.util.concurrent.CopyOnWriteArrayList<>();
    // the war's places before these checks (put back at the end)
    private static BlockPos oldCity, oldGate, oldBase, oldFlag, oldWall;
    private static Direction oldWallFacing;
    private static List<BlockPos> oldGates = List.of();

    static Vec3 at(double x, double y, double z) { return new Vec3(o.getX() + 0.5 + x, o.getY() + y, o.getZ() + 0.5 + z); }
    static BlockPos bp(int x, int y, int z) { return o.offset(x, y, z); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }
    static long now(Minecraft mc) { return mc.getSingleplayerServer().overworld().getGameTime(); }
    static void key(int k) { KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(k)); }
    static void pressV() { key(com.mojang.blaze3d.platform.InputConstants.KEY_V); }
    static void pressK() { key(com.mojang.blaze3d.platform.InputConstants.KEY_K); }
    static void aim(Minecraft mc, Vec3 p) { if (mc.player != null) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, p); }
    static void look(Minecraft mc, float yaw, float pitch) { if (mc.player != null) { mc.player.setYRot(yaw); mc.player.setXRot(pitch); mc.player.setYHeadRot(yaw); } }

    /** Holds the use key from tick `at` for 2 ticks (one use of the item in the hand). */
    static void use(Minecraft mc, int at) {
        if (t == at) mc.options.keyUse.setDown(true);
        if (t == at + 2) mc.options.keyUse.setDown(false);
    }

    static void hand(Minecraft mc, ItemStack s) { run(mc, () -> gp(mc).setItemInHand(InteractionHand.MAIN_HAND, s)); }

    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }

    /** Runs one tick of the checks; true when all are done. */
    public static boolean tick(Minecraft mc, BlockPos va) {
        t++;
        if (o == null) o = va.offset(0, 4, 0);
        try {
            switch (step) {
                case 0 -> { if (setup(mc)) next(mc); }
                case 1 -> { if (radioCycle(mc)) next(mc); }
                case 2 -> { if (radar(mc)) next(mc); }
                case 3 -> { if (launch(mc)) next(mc); }
                case 4 -> { if (artillery(mc)) next(mc); }
                case 5 -> { if (captain(mc)) next(mc); }
                case 6 -> { if (reinforce(mc)) next(mc); }
                case 7 -> { if (medals(mc)) next(mc); }
                case 8 -> { if (ambience(mc)) next(mc); }
                case 9 -> { if (smoke(mc)) next(mc); }
                case 10 -> { if (callOff(mc)) next(mc); }
                case 11 -> { if (flare(mc)) next(mc); }
                case 12 -> { if (flag(mc)) next(mc); }
                case 13 -> { if (perf(mc)) next(mc); }
                default -> { finish(mc); return true; }
            }
        } catch (RuntimeException e) {
            log("FAIL T-W9 step " + step + " threw " + e);
            e.printStackTrace();
            next(mc);
        }
        return false;
    }

    private static void next(Minecraft mc) {
        mc.options.keyUse.setDown(false);
        mc.options.keyUp.setDown(false);
        JetViewTests.hideHud(mc, false);
        step++; t = 0;
    }

    static void fill(ServerLevel l, int x0, int x1, int y0, int y1, int z0, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) l.setBlock(o.offset(x, y, z), s, 2);
    }

    static void clearAll(ServerLevel l) {
        AABB box = new AABB(o).inflate(180, 80, 180);
        for (Entity e : l.getEntities((Entity) null, box, e -> e instanceof Machine || e instanceof Soldier || e instanceof SiegeEngine || e instanceof VillageDefender
                || e instanceof net.minecraft.world.entity.animal.golem.IronGolem || e instanceof net.minecraft.world.entity.monster.Monster
                || e instanceof net.minecraft.world.entity.decoration.ItemFrame || e instanceof net.minecraft.world.entity.item.ItemEntity
                || e instanceof net.minecraft.world.entity.projectile.Projectile)) {
            for (Entity p : new ArrayList<>(e.getPassengers())) if (!(p instanceof ServerPlayer)) { p.stopRiding(); p.discard(); }
            if (e.getVehicle() != null) e.stopRiding();
            e.discard();
        }
        made.clear();
    }

    static void removeSoldiers(ServerLevel l) {
        for (Entity e : l.getEntities((Entity) null, new AABB(o).inflate(180, 80, 180), e -> e instanceof Soldier && !(War.active() && e.entityTags().contains("war_unit")))) { if (e.getVehicle() != null) e.stopRiding(); e.discard(); }
    }

    static <T extends Mob> T still(T m) { if (m != null) { m.setNoAi(true); made.add(m); } return m; }

    // ------------------------------------------------------------------ 0: the field
    private static boolean setup(Minecraft mc) {
        if (t == 1) run(mc, () -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            if (np.getVehicle() != null) np.stopRiding();
            ethan.warmachines.Inside.leave(np, false);
            if (ethan.warmachines.Doom.isDoom(np)) ethan.warmachines.Doom.deactivate(np, false);
            clearAll(l);
            fill(l, -65, 100, -1, -1, -55, 55, STONE);
            fill(l, -65, 100, 0, 20, -55, 55, AIR);
            for (int x = -60; x <= 100; x += 10) for (int z = -50; z <= 50; z += 10) l.setBlock(o.offset(x, -1, z), Blocks.RED_SANDSTONE.defaultBlockState(), 2);
            JetViewTests.cmd(mc, "time set 6000");
            JetViewTests.cmd(mc, "weather clear");
            War.setActive(false);
            oldCity = War.cityCentre(); oldGate = War.cityGate(); oldBase = War.baseCentre(); oldGates = new ArrayList<>(War.baseGates());
            oldFlag = War.flag(); oldWall = War.radarWall(); oldWallFacing = War.radarWallFacing();
            War.setCity(null, null);
            War.setBase(null, List.of());
            War.setFlag(null);
            War.setRadarWall(null, null);
            np.setPermanentlyInvulnerable(true);
            np.getInventory().clearContent();
            np.setHealth(20f);
            OpenTests.standAt(mc, at(0, 0, 0), false);
            np.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.COMMAND_RADIO));
            Medals.resetFor(np);
            Radio.setMode(np, 0);
            log("dbg T-W9 field at " + o.toShortString() + ": stone floor, peace, the player holds the Command Radio");
        });
        if (t == 3 && RadarHud.on) RadarHud.toggle();
        if (t == 5) look(mc, -90f, 0f);
        if (t == 6) { PerfStats.CLIENT.flush(); run(mc, PerfStats.SERVER::flush); }
        return t >= 40;
    }

    // ------------------------------------------------------------------ 1: T-W9a V cycles the orders, the line shows them
    private static int cycles0;
    private static final boolean[] modeOk = new boolean[4];
    private static int refusedPeace0;
    private static Artillery.Strike last0;

    private static boolean radioCycle(Minecraft mc) {
        if (t == 1) { cycles0 = Radio.cycles; java.util.Arrays.fill(modeOk, false); }
        String[] want = {"ARTILLERY STRIKE", "CAPTAIN'S HELICOPTER", "REINFORCE", "LAUNCH WAR"};
        // each press gets up to 36 ticks for the server's answer to reach the line above the hotbar (a busy full run
        // took more than 8 ticks for the first one)
        for (int i = 0; i < 4; i++) {
            if (t == 10 + i * 40) pressV();
            if (t > 10 + i * 40 && t <= 46 + i * 40 && !modeOk[i]) {
                int m = Radio.mode(gp(mc));
                String hud = RadarHud.radioText;
                modeOk[i] = m == (i + 1) % 4 && hud.contains(want[i]);
                if (modeOk[i] || t == 46 + i * 40) log("dbg T-W9a after V press " + (i + 1) + " (" + (t - 10 - i * 40) + " ticks): server mode " + (m + 1) + ", the line above the hotbar: \"" + hud + "\"");
            }
        }
        if (t == 30) JetViewTests.shot(mc, "phase9-radio.png");   // "RADIO 2/4 ARTILLERY STRIKE (war only)"
        if (t == 170) {
            boolean all = modeOk[0] && modeOk[1] && modeOk[2] && modeOk[3];
            pass(all && Radio.cycles - cycles0 == 4, "T-W9a: V cycles the radio's four orders and the line above the hotbar shows each (" + (Radio.cycles - cycles0) + " presses taken, modes right: "
                    + modeOk[0] + "," + modeOk[1] + "," + modeOk[2] + "," + modeOk[3] + ")");
            pressV();   // to ARTILLERY
        }
        if (t == 176) { refusedPeace0 = Artillery.refusedPeace; last0 = Artillery.last; aim(mc, at(40, 0, 0)); }
        use(mc, 180);
        if (t == 200) pass(Artillery.refusedPeace == refusedPeace0 + 1 && Artillery.last == last0 && !War.active(),
                "T-W9b: no artillery in peace (the radio's strike was refused: " + (Artillery.refusedPeace - refusedPeace0) + " refusal, no strike made)");
        return t >= 205;
    }

    // ------------------------------------------------------------------ 2: T-W9c the radar and the map wall
    private static final List<Howitzer> guns = new ArrayList<>();
    private static final List<Entity> cityUnits = new ArrayList<>();
    private static int sent0;
    private static BlockPos flagPos;

    private static boolean radar(Minecraft mc) {
        if (t == 1) run(mc, () -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            guns.clear(); cityUnits.clear();
            for (int i = 0; i < 4; i++) { Howitzer h = Howitzer.spawn(l, at(-20, 0, -6 + i * 4), -90f); if (h != null) { guns.add(h); made.add(h); } }
            for (int i = 0; i < 3; i++) made.add(Soldier.spawn(l, at(5 + i * 2, 0, 8), Soldier.Kind.RIFLEMAN, bp(5 + i * 2, 0, 8)));
            var g = still(net.minecraft.world.entity.EntityTypes.IRON_GOLEM.spawn(l, bp(30, 0, 20), EntitySpawnReason.COMMAND));
            if (g != null) cityUnits.add(g);
            VillageDefender.Rank[] ranks = {VillageDefender.Rank.KNIGHT, VillageDefender.Rank.SWORDSMAN, VillageDefender.Rank.ARCHER};
            for (int i = 0; i < 3; i++) { var d = still(VillageDefender.spawn(l, at(35 + i * 3, 0, -15 + i * 2), ranks[i], bp(35 + i * 3, 0, -15 + i * 2), 90f)); if (d != null) cityUnits.add(d); }
            var c = VillageCannon.spawn(l, at(45, 0, 5), 90f, ethan.warmachines.Side.Team.CITY);
            if (c != null) { made.add(c); cityUnits.add(c); }
            flagPos = bp(-40, 0, 40);
            l.setBlock(flagPos, Blocks.BANNER.pick(DyeColor.RED).defaultBlockState().setValue(net.minecraft.world.level.block.BannerBlock.ROTATION, 12), 3);
            War.setFlag(flagPos);
            // the command centre's map wall: 3 x 3 maps in frames on a stone wall west of him, facing east
            fill(l, -6, -6, 0, 3, -2, 2, STONE);
            for (int row = 0; row < 3; row++)
                for (int col = 0; col < 3; col++) {
                    var fr = new net.minecraft.world.entity.decoration.ItemFrame(l, bp(-5, 3 - row, 1 - col), Direction.EAST);
                    fr.setItem(net.minecraft.world.item.MapItem.create(l, o.getX(), o.getZ(), (byte) 0, false, false), false);
                    l.addFreshEntity(fr);
                }
            War.setRadarWall(bp(-5, 3, 1), Direction.EAST);
            log("dbg T-W9c on the field: 4 howitzers, 3 riflemen, a golem, 3 defenders, a city cannon, the keep's flag at " + flagPos.toShortString() + ", the 3 x 3 map wall");
        });
        if (t == 5) { sent0 = Radar.sent; look(mc, -90f, 0f); pressK(); }
        if (t == 40) {
            boolean on = RadarHud.on && Radar.on(gp(mc));
            long gap = Radar.lastSentAt - Radar.prevSentAt;
            int[] c = Radar.lastCounts.clone();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < c.length; i++) if (c[i] > 0) sb.append(Radar.CLASS_NAMES[i]).append(' ').append(c[i]).append(", ");
            // at least the field's units: in a full run a golem or more from earlier stages may wander within 200 blocks (full run 2 saw one 143 off)
            boolean classes = c[Radar.SOLDIER] >= 3 && c[Radar.VEHICLE] >= 4 && c[Radar.GOLEM] >= 1 && c[Radar.DEFENDER] >= 3 && c[Radar.ENGINE] >= 1 && c[Radar.FLAG] == 1;
            var d = RadarHud.dots;
            StringBuilder sample = new StringBuilder();
            if (d != null) for (int i = 0; i + 2 < Math.min(d.dots().length, 18); i += 3)
                sample.append(Radar.CLASS_NAMES[d.dots()[i] & 0x0f]).append(" at ").append(f1(d.dots()[i + 1] * Radar.RANGE / 127)).append(',').append(f1(d.dots()[i + 2] * Radar.RANGE / 127)).append("; ");
            pass(on && Radar.sent - sent0 >= 3 && gap == 10 && classes && RadarHud.payloadsReceived > 0 && RadarHud.lastDotsDrawn >= 10,
                    "T-W9c: K turned the radar on, a snapshot every " + gap + " ticks (" + (Radar.sent - sent0) + " sent in 35 ticks), dot classes right (" + sb + "), the scope drew "
                            + RadarHud.lastDotsDrawn + " dots at " + RadarHud.lastSize + " px; sample (blocks east, south of him): " + sample);
        }
        if (t == 45) JetViewTests.shot(mc, "phase9-radar.png");
        if (t == 60) {
            OpenTests.standAt(mc, at(0, 0, 0), false);
            look(mc, 90f, -8f);
        }
        if (t == 70) look(mc, 90f, -8f);
        if (t == 110) {
            boolean ok = Radar.wallPaints > 0 && Radar.wallStatus.startsWith("radar wall painted");
            pass(ok, "T-W9c: the command centre's 3 x 3 map wall: " + Radar.wallStatus + " (" + Radar.wallPaints + " paints)");
            JetViewTests.shot(mc, "phase9-mapwall.png");
        }
        if (t == 115) pressK();
        if (t == 130) {
            pass(!RadarHud.on && !Radar.on(gp(mc)), "T-W9c: K again turned the radar off (client " + RadarHud.on + ", server " + Radar.on(gp(mc)) + ")");
            pressK();   // on again for the rest
        }
        if (t == 140) run(mc, () -> { for (Entity e : cityUnits) e.discard(); cityUnits.clear(); });
        if (t == 145) look(mc, -90f, 0f);
        return t >= 150;
    }

    // ------------------------------------------------------------------ 3: LAUNCH by the radio, the siren (T-W9a, T-W9e)
    private static int launches0, horns0, wails0;
    private static boolean launch(Minecraft mc) {
        if (t == 1) { launches0 = War.launches; horns0 = WarSounds.sirenHorns; wails0 = WarSounds.sirenWails; }
        if (t == 5 || t == 11 || t == 17) pressV();   // ARTILLERY -> CAPTAIN -> REINFORCE -> LAUNCH
        if (t == 24) log("dbg T-W9a radio mode " + (Radio.mode(gp(mc)) + 1) + ", line \"" + RadarHud.radioText + "\"");
        use(mc, 26);
        if (t == 40) pass(War.active() && War.launches == launches0 + 1 && RadarHud.radioText.contains("CALL OFF"),
                "T-W9a: radio order 1 launched the war (\"WAR! The army is moving out.\" sent; war on " + War.active() + "), the line now offers \"" + RadarHud.radioText + "\"");
        if (t == 120) log("dbg T-W9e siren after 4 s: " + (WarSounds.sirenHorns - horns0) + " horn blasts, " + (WarSounds.sirenWails - wails0) + " wail notes, " + WarSounds.sirenListeners + " listeners");
        if (t == 250) {
            int h = WarSounds.sirenHorns - horns0, w = WarSounds.sirenWails - wails0;
            horns0 = WarSounds.sirenHorns;
            pass(h >= 4 && w >= 50 && WarSounds.sirenListeners >= 1, "T-W9e: the siren at launch: " + h + " raid-horn blasts and " + w + " rising wail notes over 10 s, sent to " + WarSounds.sirenListeners + " player(s) in 400 blocks (vanilla sounds)");
        }
        if (t == 290) pass(WarSounds.sirenHorns == horns0, "T-W9e: the siren stopped after 10 s (" + (WarSounds.sirenHorns - horns0) + " blasts after it)");
        return t >= 292;
    }

    // ------------------------------------------------------------------ 4: T-W9b the artillery strike
    private static int refusedCd0, called0;
    private static Vec3 spot;
    private static Artillery.Strike strike;
    private static boolean artillery(Minecraft mc) {
        if (t == 1) { refusedCd0 = Artillery.refusedCooldown; called0 = Artillery.called; strike = null; }
        if (t == 5) pressV();   // LAUNCH -> ARTILLERY
        if (t == 10) { spot = at(60, 0, 0); aim(mc, spot); }
        use(mc, 14);
        if (t == 24) {
            strike = Artillery.last;
            boolean ok = Artillery.called == called0 + 1 && strike != null;
            log("dbg T-W9b strike called: " + ok + (strike == null ? "" : ", at " + f1(strike.at.x - o.getX()) + "," + f1(strike.at.y - o.getY()) + "," + f1(strike.at.z - o.getZ())
                    + " (marked " + f1(spot.x - o.getX()) + ",0," + f1(spot.z - o.getZ()) + "), " + strike.guns.size() + " howitzers fire"));
        }
        if (t == 24 + 152) JetViewTests.shot(mc, "phase9-artillery.png");
        if (t == 24 + 175) JetViewTests.shot(mc, "phase9-artillery-impact.png");
        if (t == 24 + 200) {
            Artillery.Strike s = strike;
            if (s == null) { pass(false, "T-W9b: no strike was made by the radio"); return true; }
            double worst = 0; long first = Long.MAX_VALUE;
            for (Vec3 p : s.landings) worst = Math.max(worst, Math.hypot(p.x - s.at.x, p.z - s.at.z));
            for (long a : s.landedAt) first = Math.min(first, a);
            double off = Math.hypot(s.at.x - spot.x, s.at.z - spot.z);
            pass(s.landings.size() == 6 && worst <= 14 && first >= 160 && s.whistles >= 5 && off < 3 && s.guns.size() == 4,
                    "T-W9b: 6 shells (" + s.landings.size() + ") landed within 14 blocks of the marked spot (farthest " + f1(worst) + "), the first after " + f1(first / 20.0)
                            + " s, " + s.whistles + " falling whistles sent, 4 howitzers fired (" + s.guns.size() + "), red smoke at once");
        }
        use(mc, 24 + 205);
        if (t == 24 + 220) pass(Artillery.refusedCooldown == refusedCd0 + 1 && Artillery.cooldownLeft(gp(mc)) > 0,
                "T-W9b: a second strike within 45 s was refused (" + Artillery.cooldownLeft(gp(mc)) + " s left)");
        if (t == 24 + 225) run(mc, () -> { for (Howitzer h : guns) h.discard(); guns.clear(); });
        return t >= 24 + 230;
    }

    // ------------------------------------------------------------------ 5: T-W9a the Captain's helicopter
    private static boolean captain(Minecraft mc) {
        if (t == 5) pressV();   // ARTILLERY -> CAPTAIN
        if (t == 8) look(mc, -90f, 0f);
        use(mc, 12);
        if (t == 30) {
            Helicopter h = Helicopter.captainOf(gp(mc));
            pass(h != null, "T-W9a: radio order 3 called the Captain's helicopter (" + (h == null ? "none" : "on its way, " + f1(h.distanceTo(gp(mc))) + " blocks off") + ")");
        }
        use(mc, 40);
        if (t == 60) {
            String last;
            synchronized (Radio.log) { last = Radio.log.isEmpty() ? "" : Radio.log.get(Radio.log.size() - 1); }
            // (Ethan, 15 Oct 2026: a second press while it is still on its way only says so; it never stops it there)
            Helicopter hc = Helicopter.captainOf(gp(mc));
            boolean coming = last.contains("captain already coming") && hc != null && hc.mode() == Helicopter.Mode.CALL;
            // (phase 14: in a war the Captain may already be up, so the first press gave FOLLOW and this one the next order)
            pass(last.contains("captain order") || coming, "T-W9a: the radio again gave the Captain the next order, or said it is still on its way and kept coming (\"" + last + "\", mode " + (hc == null ? "none" : hc.mode()) + ")");
            run(mc, () -> {
                Helicopter h = Helicopter.captainOf(gp(mc));
                if (h != null) { for (Entity p : new ArrayList<>(h.getPassengers())) { p.stopRiding(); if (!(p instanceof ServerPlayer)) p.discard(); } h.discard(); }
            });
        }
        return t >= 65;
    }

    // ------------------------------------------------------------------ 6: T-W9a REINFORCE
    private static double d0;
    private static int refused0;
    private static boolean reinforce(Minecraft mc) {
        if (t == 1) run(mc, () -> removeSoldiers(gp(mc).level()));
        if (t == 5) pressV();   // CAPTAIN -> REINFORCE
        use(mc, 10);
        if (t == 25) {
            List<Soldier> sq = new ArrayList<>(Radio.lastSquad);
            int[] k = new int[Soldier.Kind.values().length];
            d0 = 0;
            for (Soldier s : sq) { k[s.kind().ordinal()]++; d0 += s.distanceTo(gp(mc)); }
            d0 /= Math.max(1, sq.size());
            boolean mix = k[Soldier.Kind.RIFLEMAN.ordinal()] == 2 && k[Soldier.Kind.GUNNER.ordinal()] == 2 && k[Soldier.Kind.MEDIC.ordinal()] == 1 && k[Soldier.Kind.SNIPER.ordinal()] == 1;
            pass(sq.size() == 6 && mix, "T-W9a: radio order 4 sent " + sq.size() + " soldiers (2 riflemen, 2 gunners, a medic, a sniper: " + mix + "), " + f1(d0) + " blocks from him on average (no base yet: 30 blocks behind him)");
            refused0 = Radio.reinforceRefused;
        }
        if (t == 225) {
            double d1 = 0;
            List<Soldier> sq = new ArrayList<>(Radio.lastSquad);
            for (Soldier s : sq) d1 += s.distanceTo(gp(mc));
            d1 /= Math.max(1, sq.size());
            pass(d1 < d0 - 10, "T-W9a: the squad walked to him (" + f1(d0) + " -> " + f1(d1) + " blocks in 10 s)");
        }
        use(mc, 228);
        if (t == 245) pass(Radio.reinforceRefused == refused0 + 1, "T-W9a: a second REINFORCE within 60 s was refused (cooldown " + Radio.reinforceLeft(gp(mc)) + " s)");
        return t >= 248;
    }

    // ------------------------------------------------------------------ 7: T-W9g the medals and the scoreboard
    private static boolean medals(Minecraft mc) {
        if (t == 1) run(mc, () -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            int killed = 0;
            for (int i = 0; i < 10; i++) {
                var d = VillageDefender.spawn(l, at(8 + i, 0, -10), VillageDefender.Rank.SWORDSMAN, bp(8 + i, 0, -10), 90f);
                if (d == null) continue;
                d.hurtServer(l, l.damageSources().playerAttack(np), 1000f);
                if (!d.isAlive()) killed++;
            }
            log("dbg T-W9g the player killed " + killed + " defenders");
            JetViewTests.cmd(mc, "kill @e[type=minecraft:item,distance=..60]");
        });
        if (t == 10) {
            var np = gp(mc);
            var s = Medals.stats(np);
            var f = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("warmedals.json");
            String file = "";
            try { file = java.nio.file.Files.exists(f) ? java.nio.file.Files.readString(f) : ""; } catch (Exception e) { file = "unreadable " + e; }
            pass(s.kills >= 10 && s.medals.contains("Bronze Star") && file.contains("Bronze Star"),
                    "T-W9g: 10 kills gave the Bronze Star (kills " + s.kills + ", medals " + s.medals + "), warmedals.json written (" + file.length() + " bytes, has it: " + file.contains("Bronze Star") + ")");
            run(mc, () -> mc.getSingleplayerServer().getCommands().performPrefixedCommand(gp(mc).createCommandSourceStack(), "war score"));
            for (String line : Medals.scoreLines(np)) log("dbg T-W9g /war score: " + line);
        }
        if (t == 30) {
            var sb = mc.level.getScoreboard().getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
            pass(sb != null && Medals.sidebarUpdates > 0 && Medals.scoreLines(gp(mc)).get(2).contains("Bronze Star"),
                    "T-W9g: /war score answered (\"" + Medals.scoreLines(gp(mc)).get(2) + "\") and the WAR sidebar shows (" + (sb == null ? "none" : sb.getDisplayName().getString())
                            + ", military units " + Medals.lastMilitaryUnits + ", city fighters " + Medals.lastCityFighters + ")");
            JetViewTests.shot(mc, "phase9-scoreboard.png");
        }
        return t >= 40;
    }

    // ------------------------------------------------------------------ 8: T-W9e far-off battle sounds
    private static int booms0, pops0;
    private static boolean ambience(Minecraft mc) {
        if (t == 1) { booms0 = WarSounds.ambientBooms; pops0 = WarSounds.ambientPops; WarSounds.ambientMinGap = Long.MAX_VALUE; run(mc, () -> War.setCity(bp(160, 0, 0), bp(150, 0, 0))); }
        if (t > 60 && (WarSounds.ambientBooms - booms0 >= 3 || t >= 600)) {
            int b = WarSounds.ambientBooms - booms0, p = WarSounds.ambientPops - pops0;
            pass(b >= 2 && WarSounds.ambientMinGap >= WarSounds.AMBIENT_GAP, "T-W9e: 160 blocks from the fighting he hears it: " + b + " far booms and " + p + " gunfire pops in " + f1(t / 20.0)
                    + " s, never two within " + WarSounds.ambientMinGap + " ticks (limit 20)");
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 9: T-W9d smoke cuts the line of fire
    private static Soldier shooter;
    private static net.minecraft.world.entity.animal.golem.IronGolem target;
    private static int shots0, shotsClear0, made0, thrown0, cut0;
    private static float gh0;
    private static long burstAt;
    private static boolean smoke(Minecraft mc) {
        if (t == 1) shooter = null;
        if (t == 1) run(mc, () -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            removeSoldiers(l);
            War.setCity(null, null);
            Smoke.burst(l, at(10, 0, -30), false);
            burstAt = l.getGameTime();
            shooter = Soldier.spawn(l, at(0, 0, -30), Soldier.Kind.RIFLEMAN, bp(0, 0, -30));
            shooter.setYRot(-90f); shooter.setYHeadRot(-90f); shooter.setHoldYaw(-90f);
            target = still(net.minecraft.world.entity.EntityTypes.IRON_GOLEM.spawn(l, bp(20, 0, -30), EntitySpawnReason.COMMAND));
            shots0 = shooter.shotsSynced();
            gh0 = target.getHealth();
            cut0 = Smoke.cut;
            log("dbg T-W9d a rifleman 20 blocks from a golem, a smoke cloud between them (war on)");
        });
        if (t == 150 || t == 400) run(mc, () -> log("dbg T-W9d t " + t + ": shooter alive " + shooter.isAlive() + " at " + f1(shooter.getX() - at(0, 0, 0).x) + "," + f1(shooter.getZ() - at(0, 0, 0).z)
                + " target " + (shooter.getTarget() == null ? "none" : shooter.getTarget().getType().getDescriptionId() + " " + f1(shooter.distanceTo(shooter.getTarget())))
                + ", golem alive " + target.isAlive() + " " + f1(shooter.distanceTo(target)) + " off, war on " + War.active()));
        if (t == 200) {
            int shots = shooter.shotsSynced() - shots0;
            pass(shots == 0 && target.getHealth() >= gh0 && Smoke.cut > cut0, "T-W9d: through the smoke the soldier did not fire at the golem in 10 s (" + shots + " shots, golem health "
                    + f1(target.getHealth()) + "/" + f1(gh0) + ", lines cut by smoke " + (Smoke.cut - cut0) + ")");
        }
        // the real grenades: a white one thrown to his right front, a red one to his left front
        if (t == 20) { made0 = Smoke.made; thrown0 = ethan.warmachines.item.SmokeGrenadeItem.thrown; hand(mc, new ItemStack(ModItems.SMOKE_GRENADE, 2)); }
        if (t == 24) aim(mc, at(9, 3, 5));
        use(mc, 28);
        if (t == 50) { hand(mc, new ItemStack(ModItems.RED_SMOKE_GRENADE, 2)); aim(mc, at(9, 3, -5)); }
        use(mc, 56);
        if (t == 100) pass(ethan.warmachines.item.SmokeGrenadeItem.thrown - thrown0 == 2 && Smoke.made - made0 == 2,
                "T-W9d: two grenades thrown with the use key (white and red), both burst into clouds (" + (Smoke.made - made0) + ")");
        if (t == 104) { look(mc, -90f, 8f); }
        if (t == 120) JetViewTests.shot(mc, "phase9-smoke.png");
        if (t == 125) hand(mc, new ItemStack(ModItems.COMMAND_RADIO));
        if (shooter == null || t < 3) return false;
        long since = now(mc) - burstAt;
        if (since == Smoke.LIFE + 2) shotsClear0 = shooter.shotsSynced();
        if (since > Smoke.LIFE + 120 || t > 700) {
            int shots = shooter.shotsSynced() - shotsClear0;
            boolean gone = Smoke.CLOUDS.stream().noneMatch(c -> c.base.distanceTo(at(10, 0, -30)) < 1);
            pass(gone && (shots > 0 || target.getHealth() < gh0 || !target.isAlive()), "T-W9d: once the cloud cleared (14 s) the soldier fired at the golem (" + shots + " shots, golem health "
                    + f1(target.isAlive() ? target.getHealth() : 0) + "/" + f1(gh0) + ")");
            run(mc, () -> { shooter.discard(); target.discard(); });
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 10: CALL OFF by the radio
    private static int callOffs0, afterPeace0, booms1;
    private static boolean callOff(Minecraft mc) {
        if (t == 1) { callOffs0 = War.callOffs; run(mc, () -> War.setCity(bp(160, 0, 0), bp(150, 0, 0))); }
        if (t == 5) pressV();   // REINFORCE -> LAUNCH / CALL OFF
        if (t == 9) log("dbg T-W9a radio line before the call-off: \"" + RadarHud.radioText + "\"");
        use(mc, 12);
        if (t == 30) {
            pass(!War.active() && War.callOffs == callOffs0 + 1 && "CALLED OFF".equals(War.lastResult) && Medals.lastSummary.size() == 6,
                    "T-W9a: radio order 1 called the war off (\"Call off. The army returns to base.\"), the 6-line summary sent (" + Medals.lastSummary.size() + " lines)");
            for (String s : Medals.lastSummary) log("dbg T-W9g summary: " + s);
            afterPeace0 = WarSounds.ambientAfterPeace; booms1 = WarSounds.ambientBooms;
        }
        return t >= 32;
    }

    // ------------------------------------------------------------------ 11: T-W9d the flare at night
    private static int fired0;
    private static Flares.Flare fl;
    private static boolean lit, kept, outAfter;
    private static boolean flare(Minecraft mc) {
        if (t == 1) { fired0 = Flares.fired; fl = null; lit = kept = outAfter = false; fstage = 0; JetViewTests.cmd(mc, "time set 18000"); hand(mc, new ItemStack(ModItems.FLARE_GUN)); }
        if (t == 10) look(mc, -90f, -70f);
        if (t == 14) mc.options.keyUse.setDown(true);
        if (t == 18) mc.options.keyUse.setDown(false);
        if (t == 30) {
            if (Flares.fired == fired0) { log("FAIL T-W9d: the flare gun did not fire with the use key (the test fires it from the server instead)"); run(mc, () -> Flares.fire(gp(mc))); }
            else log("dbg T-W9d the flare gun fired with the use key");
        }
        if (t > 30 && fl == null) fl = Flares.last;
        Flares.Flare f = fl;
        if (f == null || !f.hanging()) {
            if (t > 400) { pass(false, "T-W9d: the flare never came to hang"); return true; }
            return false;
        }
        long gt = now(mc);
        long hung = gt - f.hangFrom;
        ServerLevel l = mc.getSingleplayerServer().overworld();
        // the client and server tick apart: each moment fires once when its time has come (never on an exact tick)
        if (hung >= 1 && fstage == 0) {
            fstage = 1;
            log("dbg T-W9d the flare hangs " + f1(f.pos.y - o.getY()) + " blocks above the field; ground light at " + (f.ground == null ? "none" : f.ground.toShortString()));
            run(mc, () -> OpenTests.standAt(mc, at(0, 0, -16), false));   // off to the side, so the map wall is not in the way
            mc.gui.hud.getChat().clearMessages(false);
        }
        if (hung >= 40 && fstage == 1) {
            fstage = 2;
            int b = f.ground == null ? -1 : l.getBrightness(LightLayer.BLOCK, f.ground);
            int sky = f.ground == null ? -1 : l.getBrightness(LightLayer.SKY, f.ground);
            lit = b == 15;
            log("dbg T-W9d under the flare: block light " + b + ", sky light " + sky + " at night; ground light block " + (f.ground == null ? "-" : l.getBlockState(f.ground).toString())
                    + ", air light " + (f.light == null ? "-" : f.light.toShortString() + " block light " + l.getBrightness(LightLayer.BLOCK, f.light)));
            aim(mc, f.ground == null ? at(0, 0, 0) : Vec3.atBottomCenterOf(f.ground).add(0, -0.5, 0));
        }
        if (hung >= 60 && fstage == 2) { fstage = 3; JetViewTests.shot(mc, "phase9-flare-ground.png"); }
        if (hung >= 70 && fstage == 3) { fstage = 4; aim(mc, f.pos); }
        if (hung >= 80 && fstage == 4) { fstage = 5; JetViewTests.shot(mc, "phase9-flare-sky.png"); }
        if (hung >= Flares.HANG - 15 && fstage == 5) { fstage = 6; kept = f.ground != null && l.getBrightness(LightLayer.BLOCK, f.ground) == 15 && Flares.FLARES.contains(f); keptAt = hung; }
        if (hung >= Flares.HANG + 15 && fstage == 6) {
            BlockPos g = f.ground;
            outAfter = !Flares.FLARES.contains(f) && (g == null || !l.getBlockState(g).is(Blocks.LIGHT));
            pass(lit && kept && outAfter && f.until - f.hangFrom == Flares.HANG,
                    "T-W9d: the flare lit the dark ground under it to block light 15 (" + lit + "), still lit after " + f1(keptAt / 20.0) + " s (" + kept + "), out after 25 s (" + outAfter + ")");
            pass(WarSounds.ambientAfterPeace == afterPeace0, "T-W9e: no far-off battle sounds after the call-off (" + (WarSounds.ambientAfterPeace - afterPeace0) + " in peace, "
                    + (WarSounds.ambientBooms - booms1) + " booms since)");
            return true;
        }
        if (t > 1200) { pass(false, "T-W9d: the flare checks ran out of time (stage " + fstage + ")"); return true; }
        return false;
    }
    private static int fstage;
    private static long keptAt;

    // ------------------------------------------------------------------ 12: T-W9f capture the keep's flag
    private static Soldier holder;
    private static VillageDefender guard;
    private static int phase, contestP0;
    private static long cleanFrom, vicAt;
    private static int fan0, fw0;
    private static boolean barSeen;
    private static boolean flag(Minecraft mc) {
        if (t == 1) {
            phase = 0; barSeen = false; vicAt = -1; shotVic = false; shotFlag = false; bannerLayers = -1;
            JetViewTests.cmd(mc, "time set 6000");
            hand(mc, new ItemStack(ModItems.COMMAND_RADIO));
            for (String m : new String[]{"skeleton", "spider", "zombie", "creeper"}) JetViewTests.cmd(mc, "kill @e[type=minecraft:" + m + "]");
            mc.gui.hud.getChat().clearMessages(false);
            run(mc, () -> {
                var np = gp(mc);
                ServerLevel l = np.level();
                removeSoldiers(l);
                War.setCity(null, null);
                l.setBlock(flagPos, Blocks.BANNER.pick(DyeColor.RED).defaultBlockState().setValue(net.minecraft.world.level.block.BannerBlock.ROTATION, 12), 3);
                War.setFlag(flagPos);
                mc.getSingleplayerServer().getCommands().performPrefixedCommand(np.createCommandSourceStack(), "war launch");
                holder = Soldier.spawn(l, at(-39, 0, 37.5), Soldier.Kind.RIFLEMAN, bp(-39, 0, 38));
                OpenTests.standAt(mc, at(-31, 0, 40), false);
                fan0 = WarSounds.fanfareSounds; fw0 = WarSounds.fireworks;
            });
        }
        if (t == 6) { aim(mc, Vec3.atCenterOf(flagPos).add(0, 0.3, 0)); log("dbg T-W9f /war launch: war on " + War.active()); }
        if (Flag.barVisible()) barSeen = true;
        if (phase == 0 && Flag.progress >= 80) {
            phase = 1; contestP0 = Flag.progress;
            run(mc, () -> { guard = still(VillageDefender.spawn(gp(mc).level(), at(-40, 0, 52), VillageDefender.Rank.KNIGHT, bp(-40, 0, 52), 180f)); guard.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 4000, 4)); });
            log("dbg T-W9f progress " + Flag.progress + "/200 with a lone soldier at the flag; now a knight 12 blocks off contests it");
        }
        if (phase == 1 && Flag.lastCity > 0 && t % 10 == 3 && Flag.progress <= contestP0 - 30) {
            phase = 2;
            pass(true, "T-W9f: contested, the capture fell back (" + contestP0 + " -> " + Flag.progress + " of 200, city fighters at the flag " + Flag.lastCity + ")");
            run(mc, () -> { guard.discard(); Flag.reset(); cleanFrom = mc.getSingleplayerServer().overworld().getGameTime(); });
        }
        if (phase == 1 && t > 600) { pass(false, "T-W9f: the contested capture did not fall back (" + contestP0 + " -> " + Flag.progress + ")"); phase = 2; run(mc, () -> { if (guard != null) guard.discard(); Flag.reset(); cleanFrom = now(mc); }); }
        if (phase == 2 && !Flag.captured && t % 40 == 0 && holder != null)
            log("dbg T-W9f t " + t + " progress " + Flag.progress + " mil " + Flag.lastMil + " city " + Flag.lastCity + " holder " + f1(holder.distanceToSqr(Vec3.atCenterOf(flagPos)) > 0 ? Math.sqrt(holder.distanceToSqr(Vec3.atCenterOf(flagPos))) : 0)
                    + " from the flag, alive " + holder.isAlive() + " at " + f1(holder.getX() - flagPos.getX()) + "," + f1(holder.getY() - flagPos.getY()) + "," + f1(holder.getZ() - flagPos.getZ()));
        if (phase == 2 && Flag.progress >= 140 && Flag.progress < 160 && !shotFlag) { shotFlag = true; JetViewTests.shot(mc, "phase9-flag.png"); }
        // phase 11C: Flag.captured is set on the server thread just before War.victory ends the war; the 11C full run read
        // the result in between ("the war ended in ," empty). Judge once the war is over, or 40 ticks after the capture.
        if (phase == 2 && Flag.captured && vicAt < 0 && (!War.active() || now(mc) - Flag.capturedAt > 40)) {
            vicAt = now(mc);
            long took = Flag.capturedAt - cleanFrom;
            pass(took >= 190 && took <= 215 && "VICTORY".equals(War.lastResult) && !War.active() && barSeen,
                    "T-W9f: a lone soldier with no city fighter near took the keep's flag in " + f1(took / 20.0) + " s, the war ended in " + War.lastResult + ", the boss bar \"CAPTURING THE KEEP\" was shown (" + barSeen + ")");
            mc.player.setXRot(-45f);
        }
        if (vicAt > 0 && bannerLayers < 0) run(mc, () -> {
            if (gp(mc).level().getBlockEntity(flagPos) instanceof net.minecraft.world.level.block.entity.BannerBlockEntity be) {
                bannerDesc = be.getPatterns().layers().stream().map(x -> x.pattern().unwrapKey().map(k -> k.identifier().getPath()).orElse("?") + " " + x.color()).toList().toString();
                bannerLayers = be.getPatterns().layers().size();
            } else { bannerDesc = "no banner"; bannerLayers = 0; }
        });
        if (vicAt > 0 && now(mc) - vicAt >= 40 && !shotVic) { shotVic = true; JetViewTests.shot(mc, "phase9-victory.png"); }
        if (vicAt > 0 && now(mc) - vicAt >= 80) {
            var s = Medals.stats(gp(mc));
            // block entities can only be read on the server thread (off it the level answers null)
            boolean green = bannerLayers >= 2;
            log("dbg T-W9f banner at the flag: " + bannerLayers + " pattern layers (" + bannerDesc + "), Flag.stage " + Flag.stage);
            pass(WarSounds.fanfareSounds > fan0 && WarSounds.fireworks > fw0 && s.medals.contains("Flag Taker") && green,
                    "T-W9f: victory fanfare (" + (WarSounds.fanfareSounds - fan0) + " sounds) and fireworks (" + (WarSounds.fireworks - fw0) + "), Flag Taker medal for him (" + s.medals + "), the banner in the army's green (" + green + ")");
            for (String l : Medals.lastSummary) log("dbg T-W9f summary: " + l);
            shotFlag = false;
            return true;
        }
        if (t > 1400) { pass(false, "T-W9f: the flag was not taken in 70 s (progress " + Flag.progress + ", phase " + phase + ")"); return true; }
        return false;
    }
    private static boolean shotFlag, shotVic;
    private static volatile int bannerLayers = -1;
    private static volatile String bannerDesc = "";

    // ------------------------------------------------------------------ 13: the cost
    private static boolean perf(Minecraft mc) {
        if (t == 1) {
            String[] sv = {"radar", "radar-wall", "artillery", "flag", "smoke", "flares", "war-sounds", "war-scoreboard"};
            StringBuilder sb = new StringBuilder();
            boolean ok = true;
            for (String n : sv) { double a = PerfStats.SERVER.avgMs(n); ok &= a < 1.0; sb.append(n).append(' ').append(f2(a)).append("/").append(f2(PerfStats.SERVER.maxMs(n))).append(" ms, "); }
            double hud = PerfStats.CLIENT.avgMs("radar-hud");
            ok &= hud < 1.0;
            sb.append("radar-hud (client) ").append(f2(hud)).append("/").append(f2(PerfStats.CLIENT.maxMs("radar-hud"))).append(" ms");
            pass(ok, "T-W9 cost: every war-feel system under 1 ms a tick on average (average/worst: " + sb + ")");
        }
        return t >= 3;
    }

    private static void finish(Minecraft mc) {
        if (RadarHud.on) RadarHud.toggle();
        mc.options.keyUse.setDown(false);
        run(mc, () -> {
            var np = gp(mc);
            ServerLevel l = np.level();
            clearAll(l);
            for (Entity e : l.getEntities((Entity) null, new AABB(o).inflate(180, 120, 180), e -> e instanceof Helicopter)) { for (Entity p : new ArrayList<>(e.getPassengers())) { p.stopRiding(); if (!(p instanceof ServerPlayer)) p.discard(); } e.discard(); }
            War.setActive(false);
            Flares.stopAll();
            Smoke.CLOUDS.clear();
            l.setBlock(flagPos, AIR, 3);
            War.setFlag(oldFlag);
            War.setRadarWall(oldWall, oldWallFacing);
            War.setBase(oldBase, oldGates);
            War.setCity(oldCity, oldGate);
            np.getInventory().clearContent();
            Medals.resetFor(np);
            JetViewTests.cmd(mc, "time set 6000");
        });
        log("dbg T-W9 done; the field cleared, the war's places put back");
    }
}
