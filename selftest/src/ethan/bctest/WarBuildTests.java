package ethan.bctest;

import ethan.warmachines.War;
import ethan.warmachines.WarBuild;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * War phase 10 (SPEC-10): Stonehaven and Fort Iron. T-WB1 the build from the marker finishes (DONE, no stall over 2 s);
 * T-WB2 200 open columns of ground in each, no air within 3 below the floor; T-WB3 the city wall 10 (+-1) high and the
 * ditch 4 deep at 16 places; T-WB4 the red button launches the war, the blue one calls it off, the status sign says so,
 * the spawn is at the command centre's door; T-WB5 the units are there (each count within 10% of the spec), after 3
 * minutes at least 30 villagers have a profession and a bed, at least 20 golems; T-WB6 (second run, BCTEST_ONLY=warbuild2,
 * the same world kept) the same counts after the restart; T-WB7 the pictures phase10-*.png (testrun/screenshots).
 */
public final class WarBuildTests {
    private WarBuildTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static void pass(boolean ok, String what) { log((ok ? "PASS " : "FAIL ") + what); }
    static ServerPlayer gp(Minecraft mc) { return JetViewTests.gp(mc); }
    static void run(Minecraft mc, Runnable r) { mc.getSingleplayerServer().execute(r); }
    static long now(Minecraft mc) { return mc.getSingleplayerServer().overworld().getGameTime(); }

    private static int step = 0, t = 0, total = 0;
    private static long arrivedCity;
    private static boolean marker;
    private static final List<String> pics = new ArrayList<>();

    /** What the spec asks for (SPEC-10), the city's and the base's units by the names WarBuild.counts uses. */
    static final Map<String, Integer> CITY = new LinkedHashMap<>(), BASE = new LinkedHashMap<>();
    static {
        CITY.put("swordsman", 40); CITY.put("knight", 12); CITY.put("archer", 30); CITY.put("cleric", 6); CITY.put("golem", 20);
        CITY.put("cannon", 12); CITY.put("ballista", 16); CITY.put("catapult", 4); CITY.put("trebuchet", 2); CITY.put("horse", 4);   // villagers: at least 100 (T-WB5c)
        BASE.put("jet", 10); BASE.put("gunship", 10); BASE.put("big tank", 1); BASE.put("tank", 6); BASE.put("gun humvee", 6);
        BASE.put("troop humvee", 6); BASE.put("troop truck", 2); BASE.put("car", 2); BASE.put("howitzer", 4);
        BASE.put("rifleman", 14); BASE.put("gunner", 20); BASE.put("pistoleer", 6); BASE.put("sniper", 4); BASE.put("medic", 4); BASE.put("engineer", 3);
    }

    static Path countsFile(Minecraft mc) { return mc.gameDirectory.toPath().toAbsolutePath().getParent().resolve("selftest/warbuild-counts.txt"); }

    public static boolean tick(Minecraft mc, BlockPos va, boolean restart) {
        t++; total++;
        aim(mc);
        try {
            if (restart) return restartRun(mc);
            switch (step) {
                case 0 -> { if (start(mc)) next(); }
                case 1 -> { if (waitBuilt(mc)) next(); }
                case 2 -> { if (check(mc, true)) next(); }
                case 3 -> { if (buttons(mc)) next(); }
                case 4 -> { if (basePictures(mc)) next(); }
                case 5 -> { if (insidePictures(mc)) next(); }
                case 6 -> { if (cityPictures(mc)) next(); }
                case 7 -> { if (check(mc, false)) next(); }
                case 8 -> { if (finish(mc)) { next(); return true; } }
                default -> { return true; }
            }
        } catch (RuntimeException e) {
            log("FAIL T-WB step " + step + " threw " + e);
            e.printStackTrace();
            next();
        }
        return false;
    }

    private static void next() { step++; t = 0; }

    // ------------------------------------------------------------------ T-WB1: the build
    private static boolean start(Minecraft mc) {
        if (t == 1) {
            marker = WarBuild.running || WarBuild.done;
            log("dbg warbuild: " + (marker ? "the marker warbuild.once started the build on joining (" + WarBuild.status + ")" : "no build running: starting it like the marker does"));
            if (!marker) run(mc, () -> WarBuild.start(mc.getSingleplayerServer(), gp(mc), "both"));
        }
        return t > 5 && (WarBuild.running || WarBuild.done);
    }

    private static boolean waitBuilt(Minecraft mc) {
        if (t % 1200 == 1) log("dbg build " + (t / 20) + " s: " + WarBuild.status + " | blocks " + WarBuild.blocksSet + ", busiest tick " + f1(WarBuild.maxWorkMs) + " ms, longest gap " + f1(WarBuild.maxGapMs) + " ms");
        if (WarBuild.done) {
            long took = (WarBuild.finishedMs - WarBuild.startedMs) / 1000;
            log("dbg build: " + WarBuild.status);
            log("dbg city centre " + WarBuild.cityCentre + ", base centre " + WarBuild.baseCentre + ", turn " + WarBuild.cityRot + ", spawn " + WarBuild.spawn);
            pass(WarBuild.stalls == 0 && WarBuild.maxGapMs < 2000 && WarBuild.status.startsWith("DONE"),
                    "T-WB1 build finished (" + (marker ? "from the marker" : "started directly") + ") in " + took + " s, " + WarBuild.blocksSet + " blocks, busiest tick of building "
                            + f1(WarBuild.maxWorkMs) + " ms, longest gap between ticks " + f1(WarBuild.maxGapMs) + " ms, " + WarBuild.longTicks + " gaps over 100 ms, " + WarBuild.over25 + " ticks of building over 25 ms, " + WarBuild.stalls + " stalls over 2 s");
            return true;
        }
        if (t > 20 * 60 * 30) { pass(false, "T-WB1 the build did not finish in 30 minutes (" + WarBuild.status + ")"); return true; }
        return false;
    }

    // ------------------------------------------------------------------ T-WB2..5: /warcheck
    @SuppressWarnings("unchecked")
    private static boolean check(Minecraft mc, boolean first) {
        if (t == 1) run(mc, () -> WarBuild.check(mc.getSingleplayerServer(), null));
        if (t < 5 || !WarBuild.checkDone) {
            if (t > 20 * 60 * 6) { pass(false, "T-WB check did not finish in 6 minutes"); return true; }
            return false;
        }
        var c = WarBuild.CHECK;
        for (String l : WarBuild.CHECK_LINES) log("dbg check: " + l);
        int cityY = WarBuild.cityCentre.getY(), baseY = WarBuild.baseCentre.getY();
        if (first) {
            int cc = (int) c.get("cityColumns"), ch = (int) c.get("cityHoles"), bc = (int) c.get("baseColumns"), bh = (int) c.get("baseHoles");
            int cmin = (int) c.get("cityGroundMin"), cmax = (int) c.get("cityGroundMax"), bmin = (int) c.get("baseGroundMin"), bmax = (int) c.get("baseGroundMax");
            pass(cc >= 200 && bc >= 200 && ch == 0 && bh == 0 && cmin >= cityY - 1 && cmax <= cityY + 1 && bmin >= baseY - 1 && bmax <= baseY + 1,
                    "T-WB2 ground: city " + cc + " open columns, top " + cmin + ".." + cmax + " (floor " + cityY + "), " + ch + " with air within 3 below; base " + bc + " columns, top " + bmin + ".." + bmax + " (floor " + baseY + "), " + bh + " with air below");
            int wok = (int) c.get("wallOk"), dok = (int) c.get("ditchOk");
            pass(wok >= 15 && dok >= 15, "T-WB3 city wall 10+-1 high at " + wok + " of 16 places (" + c.get("wallMin") + ".." + c.get("wallMax") + "), ditch 4 deep at " + dok + " of 16 (" + c.get("ditchMin") + ".." + c.get("ditchMax") + ")");
            double sd = ((Number) c.get("spawnDist")).doubleValue();
            pass(Boolean.TRUE.equals(c.get("redButton")) && Boolean.TRUE.equals(c.get("blueButton")) && Boolean.TRUE.equals(c.get("statusSign")) && sd >= 0 && sd < 2,
                    "T-WB4a command centre: red button " + c.get("redButton") + ", blue button " + c.get("blueButton") + ", status sign " + c.get("statusSign") + " (\"" + WarBuild.signText() + "\"), world spawn " + f1(sd) + " from its door");
            Map<String, Integer> city = (Map<String, Integer>) c.get("city"), base = (Map<String, Integer>) c.get("base");
            pass(within(city, CITY, "city") & within(base, BASE, "base") & Boolean.TRUE.equals(c.get("flagBanner")),
                    "T-WB5a units (each within 10% of the spec): city " + city + "; base " + base + "; the keep's flag banner " + c.get("flagBanner"));
            int cd = (int) c.get("cityDark"), bd = (int) c.get("baseDark");
            log("dbg dark walkable spots (block light under 10, of about 400 sampled each): city " + cd + ", base " + bd);
            pass(cd <= 4 && bd <= 4, "T-WB2b light: walkable spots with block light under 10: city " + cd + ", base " + bd + " (of about 400 each)");
            int houses = (int) c.get("houses"), rooms = (int) c.get("rooms"), furnished = (int) c.get("roomsFurnished"), dark = (int) c.get("roomDark"), cells = (int) c.get("roomCells");
            int villagers = city.getOrDefault("villager", 0);
            pass(houses >= 100 && villagers >= 100, "T-WB5c Stonehaven has " + houses + " houses (" + c.get("shops") + " shops and " + c.get("inns") + " inns besides) and " + villagers + " villagers (at least 100 each)");
            pass(rooms >= 150 && furnished == rooms && dark == 0, "T-WB8 insides: " + rooms + " rooms on record, " + furnished + " with 6 or more kinds of furnishing (fewest " + c.get("roomMinKinds") + ", " + c.get("roomMinName")
                    + "), " + cells + " walkable inside spots, " + dark + " of them with block light under 8 (in " + c.get("roomsWithDark") + " rooms)");
        } else {
            int job = (int) c.get("villagersWithJob"), bed = (int) c.get("villagersWithBed");
            Map<String, Integer> city = (Map<String, Integer>) c.get("city");
            int golems = city.getOrDefault("golem", 0);
            pass(job >= 30 && bed >= 30 && golems >= 20, "T-WB5b after " + (now(mc) - arrivedCity) / 20 + " s near the city: " + job + " villagers with a profession, " + bed + " with a bed, " + golems + " golems");
        }
        return true;
    }

    static boolean within(Map<String, Integer> got, Map<String, Integer> want, String where) {
        boolean ok = true;
        for (var e : want.entrySet()) {
            int g = got.getOrDefault(e.getKey(), 0), w = e.getValue();
            if (Math.abs(g - w) > Math.max(0, (int) Math.floor(w * 0.1))) { ok = false; log("dbg " + where + " " + e.getKey() + ": " + g + ", the spec says " + w); }
        }
        return ok;
    }

    // ------------------------------------------------------------------ T-WB4: the buttons
    private static Vec3 standAt(BlockPos button) {
        var l = WarBuildTestsAccess.level();
        Direction f = l.getBlockState(button).getValue(ButtonBlock.FACING);
        BlockPos s = button.relative(f, 1).below(1);
        return new Vec3(s.getX() + 0.5, s.getY(), s.getZ() + 0.5);
    }

    private static Vec3 lookAt;
    private static net.minecraft.client.CloudStatus clouds0;
    /** Puts the player's feet at `from` (server side, the plain teleport the other picture tests use) and keeps his eyes on `to` (client side, every tick). */
    private static void face(Minecraft mc, Vec3 from, Vec3 to, GameType mode) {
        lookAt = to;
        run(mc, () -> {
            ServerPlayer p = gp(mc);
            // the saved test player can wear the Mask of Doom: it holds him 40 up and fills the pictures with green
            if (ethan.warmachines.Doom.isDoom(p)) { ethan.warmachines.Doom.deactivate(p, false); log("dbg T-WB the Mask of Doom was on: taken off for the pictures"); }
            if (p.gameMode.getGameModeForPlayer() != mode) p.setGameMode(mode);
            p.teleportTo(from.x, from.y, from.z);
            p.setDeltaMovement(Vec3.ZERO);
            log("dbg pose " + String.format(Locale.ROOT, "feet at %.1f %.1f %.1f, looking at %.1f %.1f %.1f", from.x, from.y, from.z, to.x, to.y, to.z));
        });
    }
    private static void aim(Minecraft mc) {
        if (lookAt == null || mc.player == null) return;
        if (mc.player.isSpectator()) { mc.player.getAbilities().flying = true; mc.player.setDeltaMovement(Vec3.ZERO); }
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, lookAt);
    }
    private static void camLog(Minecraft mc, String name) {
        var c = mc.gameRenderer.mainCamera().position();
        log("dbg camera for " + name + String.format(Locale.ROOT, ": client player %.1f %.1f %.1f, camera %.1f %.1f %.1f, yaw %.0f pitch %.0f",
                mc.player.getX(), mc.player.getY(), mc.player.getZ(), c.x, c.y, c.z, mc.player.getYRot(), mc.player.getXRot()));
    }

    private static boolean buttons(Minecraft mc) {
        BlockPos red = WarBuild.redButton(), blue = WarBuild.blueButton();
        if (red == null || blue == null) { pass(false, "T-WB4b no buttons on record"); return true; }
        if (t == 1) {
            WarBuildTestsAccess.server = mc.getSingleplayerServer();
            JetViewTests.cmd(mc, "time set 6000"); JetViewTests.cmd(mc, "weather clear");
            JetViewTests.cmd(mc, "gamerule advance_time false");
            // the picture from 3 blocks back (the panel, the sign and the button), then up close to press it
            Direction f = WarBuildTestsAccess.level().getBlockState(red).getValue(ButtonBlock.FACING);
            Vec3 back = Vec3.atCenterOf(red).add(f.getStepX() * 3.2, -1.3, f.getStepZ() * 3.2);
            face(mc, back, Vec3.atCenterOf(red).add(0, 0.3, 0), GameType.SURVIVAL);
        }
        if (t == 60) { JetViewTests.hideHud(mc, true); }
        if (t == 64) { camLog(mc, "phase10-red-button"); shot(mc, "phase10-red-button"); }
        if (t == 90) JetViewTests.hideHud(mc, false);
        if (t == 100) {
            face(mc, standAt(red), Vec3.atCenterOf(red), GameType.SURVIVAL);
            // Ethan presses it with a gun in hand: the pistol (it breaks blocks) must not fire at the console
            run(mc, () -> { var sp = mc.getSingleplayerServer().getPlayerList().getPlayers().get(0); sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(ethan.warmachines.ModItems.PISTOL)); });
        }
        if (t == 110) mc.options.keyUse.setDown(true);
        if (t == 113) mc.options.keyUse.setDown(false);
        if (t == 180) {
            log("dbg after the red button: war " + War.active() + ", presses " + WarBuild.presses + ", sign \"" + WarBuild.signText() + "\"");
            pass(War.active() && WarBuild.signText().contains("WAR"), "T-WB4b the red button (clicked with the use key) launched the war: active " + War.active() + ", the status sign \"" + WarBuild.signText() + "\"");
        }
        // the radar wall while the war is on (it paints every few seconds)
        if (t == 190) {
            BlockPos w = War.radarWall();
            if (w != null) {
                Direction f = War.radarWallFacing();
                Vec3 target = Vec3.atCenterOf(w.relative(f.getCounterClockWise(), 1).below(1));
                Vec3 from = target.add(f.getStepX() * 7.5, -2.6, f.getStepZ() * 7.5);
                face(mc, from, target, GameType.SPECTATOR);
            }
        }
        if (t == 330) { JetViewTests.hideHud(mc, true); }
        if (t == 334) { camLog(mc, "phase10-radar-wall"); shot(mc, "phase10-radar-wall"); }
        if (t == 360) { JetViewTests.hideHud(mc, false); face(mc, standAt(blue), Vec3.atCenterOf(blue), GameType.SURVIVAL); }
        if (t == 380) { face(mc, standAt(blue), Vec3.atCenterOf(blue), GameType.SURVIVAL); }
        if (t == 390) mc.options.keyUse.setDown(true);
        if (t == 393) mc.options.keyUse.setDown(false);
        if (t == 460) {
            pass(!War.active() && WarBuild.signText().contains("PEACE"), "T-WB4c the blue button called the war off: active " + War.active() + ", the status sign \"" + WarBuild.signText() + "\", presses " + WarBuild.presses);
            BlockPos r0 = red, b0 = blue;
            run(mc, () -> {
                var l = WarBuildTestsAccess.level();
                boolean ok = l.getBlockState(r0).getBlock() instanceof ButtonBlock && l.getBlockState(b0).getBlock() instanceof ButtonBlock
                        && !l.getBlockState(r0.relative(l.getBlockState(r0).getValue(ButtonBlock.FACING).getOpposite())).isAir();
                pass(ok, "T-WB4d both buttons and the panel behind them still stand after pressing them with a pistol in hand: " + ok);
            });
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ T-WB7: pictures
    static void shot(Minecraft mc, String name) { JetViewTests.shot(mc, name + ".png"); pics.add(name); }

    /** One picture: the camera at (lx, ly, lz) of the base's (or the city's) frame looking at (tx, ty, tz); `wait` ticks to load. */
    private static boolean picture(Minecraft mc, int at, int wait, boolean base, double lx, double ly, double lz, double tx, double ty, double tz, String name) {
        if (t == at) face(mc, WarBuild.world(base, lx, ly, lz), WarBuild.world(base, tx, ty, tz), GameType.SPECTATOR);
        if (t == at + wait) JetViewTests.hideHud(mc, true);
        if (t == at + wait + 4) { camLog(mc, name); shot(mc, name); }
        if (t == at + wait + 30) { JetViewTests.hideHud(mc, false); return true; }
        return false;
    }

    private static boolean basePictures(Minecraft mc) {
        // the aerial needs the whole base inside the fog line: 16 chunks for it, 12 for the rest
        if (t == 1) { mc.options.renderDistance().set(16); clouds0 = mc.options.cloudStatus().get(); mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF); }
        picture(mc, 2, 400, true, 0, 150, 80, 0, 0, -20, "phase10-base-aerial");
        if (t == 460) mc.options.renderDistance().set(12);
        picture(mc, 500, 160, true, -40, 7, -96, -40, 3, -66, "phase10-hangar-bigtank");
        picture(mc, 700, 160, true, 63, 12, -26, 36, 2, -12, "phase10-runway-jets");
        picture(mc, 900, 200, true, -6, 34, -40, -2, 0, 20, "phase10-helipads");
        return t >= 1140;
    }

    /** First-person pictures inside: the camera spots the builders put on record (bcamera / ccamera lines of warwar.sites). */
    private static final List<String[]> CAMS = new ArrayList<>();
    private static boolean insidePictures(Minecraft mc) {
        if (t == 1) {
            CAMS.clear();
            var m = WarBuild.readSites();
            for (String k : new String[]{"bcamera", "ccamera"}) if (m.containsKey(k)) CAMS.addAll(m.get(k));
            log("dbg inside pictures: " + CAMS.size() + " camera spots");
            if (CAMS.size() < 6) pass(false, "T-WB7 only " + CAMS.size() + " inside camera spots on record (want 6 or more)");
        }
        int i = (t - 2) / 220, k = (t - 2) % 220;
        if (t < 2) return false;
        if (i >= CAMS.size()) return true;
        String[] w = CAMS.get(i);
        if (k == 0) {
            Vec3 feet = new Vec3(Integer.parseInt(w[1]) + 0.5, Integer.parseInt(w[2]), Integer.parseInt(w[3]) + 0.5);
            Vec3 to = new Vec3(Integer.parseInt(w[4]) + 0.5, Integer.parseInt(w[5]) + 0.5, Integer.parseInt(w[6]) + 0.5);
            face(mc, feet, to, GameType.SPECTATOR);
        }
        if (k == 160) JetViewTests.hideHud(mc, true);
        if (k == 164) { camLog(mc, "phase10-interior-" + w[7]); shot(mc, "phase10-interior-" + w[7]); }
        if (k == 190) JetViewTests.hideHud(mc, false);
        return false;
    }

    private static boolean cityPictures(Minecraft mc) {
        if (t == 1) { arrivedCity = now(mc); mc.options.renderDistance().set(16); }
        picture(mc, 2, 400, false, 0, 180, 55, 0, 0, -5, "phase10-city-aerial");
        if (t == 460) mc.options.renderDistance().set(12);
        picture(mc, 500, 200, false, 0, 9, 140, 0, 6, 100, "phase10-gates");
        picture(mc, 760, 160, false, -2, 14, -28, 0, 16, -70, "phase10-keep");
        picture(mc, 960, 160, false, 70, 2.2, 0.5, 30, 3, 0.5, "phase10-street");
        picture(mc, 1160, 160, false, 26, 12, 50, 26, 2, 27, "phase10-market");
        // then wait near the city until 3 minutes have passed (the villagers take their beds and jobs)
        if (t == 1400) face(mc, WarBuild.world(false, 0, 60, 0), WarBuild.world(false, 0, 0, -40), GameType.SPECTATOR);
        if (t > 1400 && t % 600 == 0) log("dbg waiting near the city for the villagers: " + (now(mc) - arrivedCity) / 20 + " s");
        if (t > 1400 && now(mc) - arrivedCity >= 3600) { mc.options.renderDistance().set(8); if (clouds0 != null) mc.options.cloudStatus().set(clouds0); lookAt = null; return true; }
        return false;
    }

    // ------------------------------------------------------------------ T-WB6: the counts for the restart run
    @SuppressWarnings("unchecked")
    private static boolean finish(Minecraft mc) {
        if (t == 1) {
            var c = WarBuild.CHECK;
            List<String> out = new ArrayList<>();
            for (String k : new String[]{"city", "base"}) for (var e : ((Map<String, Integer>) c.get(k)).entrySet()) out.add(k + "|" + e.getKey() + "|" + e.getValue());
            try { Files.write(countsFile(mc), out); log("dbg counts for the restart check written: " + out.size() + " lines to " + countsFile(mc)); } catch (Exception e) { log("FAIL T-WB6 counts not written: " + e); }
            log("dbg pictures: " + String.join(", ", pics));
            JetViewTests.cmd(mc, "gamerule advance_time true");
            run(mc, () -> mc.getSingleplayerServer().saveEverything(true, true, true));
        }
        return t > 100;
    }

    @SuppressWarnings("unchecked")
    private static boolean restartRun(Minecraft mc) {
        if (step == 0) {
            if (t == 1) log("dbg restart run: the world from the last run, city " + WarBuild.cityCentre + ", base " + WarBuild.baseCentre + ", red button " + WarBuild.redButton());
            if (t == 40) run(mc, () -> WarBuild.check(mc.getSingleplayerServer(), null));
            if (t > 45 && WarBuild.checkDone) {
                for (String l : WarBuild.CHECK_LINES) log("dbg check: " + l);
                Map<String, Integer> before = new TreeMap<>();
                List<String> lines = List.of();
                try { lines = Files.readAllLines(countsFile(mc)); } catch (Exception e) { log("dbg no counts file: " + e); }
                boolean ok = !lines.isEmpty();
                StringBuilder diff = new StringBuilder();
                for (String l : lines) {
                    String[] w = l.split("\\|");
                    int was = Integer.parseInt(w[2]);
                    int now = ((Map<String, Integer>) WarBuild.CHECK.get(w[0])).getOrDefault(w[1], 0);
                    if (Math.abs(now - was) > Math.max(1, was / 10)) { ok = false; diff.append(" ").append(w[0]).append(" ").append(w[1]).append(" ").append(was).append("->").append(now); }
                }
                ok &= WarBuild.redButton() != null && War.radarWall() != null && War.flag() != null;
                pass(ok, "T-WB6 after closing and opening the world: " + lines.size() + " unit counts compared" + (diff.length() == 0 ? ", all the same (within 10%)" : ", different:" + diff)
                        + "; buttons " + (WarBuild.redButton() != null) + ", radar wall " + (War.radarWall() != null) + ", flag " + (War.flag() != null));
                step = 1;
            }
            if (t > 20 * 60 * 6) { pass(false, "T-WB6 the check did not finish"); step = 1; }
            return false;
        }
        return true;
    }

    static String f1(double d) { return String.format(Locale.ROOT, "%.1f", d); }
}

final class WarBuildTestsAccess {
    static net.minecraft.server.MinecraftServer server;
    static net.minecraft.server.level.ServerLevel level() { return server.overworld(); }
}
