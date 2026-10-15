package ethan.bctest;

import ethan.warmachines.client.JetView;
import ethan.warmachines.entity.FighterJet;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/**
 * War phase 8B, part 1 (SPEC-03B): the jet pilot's view. T-JV1 the jet's share of the middle 60% of the screen in first
 * person (new and the old view, six poses), T-JV2 the field of view (90 parked, wider at speed, back to normal on leaving),
 * T-JV3 chase and wide chase (distance, crosshair clear of the jet), T-JV4 the chase camera never ends up inside the ground,
 * T-JV5 the HUD strip's share of the screen, T-JV6 key C cycles the views, T-JV7 the hand is not drawn. Pictures phase8b-jet_*.
 */
public final class JetViewTests {
    private JetViewTests() {}

    static void log(String s) { System.out.println("[BCTEST] " + s); }
    static ServerPlayer gp(Minecraft mc) { return mc.getSingleplayerServer().getPlayerList().getPlayers().get(0); }
    static void hideHud(Minecraft mc, boolean hidden) { if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle(); }
    static void shot(Minecraft mc, String name) {
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, c -> log("shot " + name));
    }
    static void cmd(Minecraft mc, String c) {
        var server = mc.getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    // ------------------------------------------------------------------ frame capture and comparison
    /** The frames captured for the current pose: 0 new view, 1 new view without the jet, 2 old view, 3 old view without the
     *  jet, 4 new view again, 5 new view without the jet again. */
    static final int[][] frames = new int[6][];
    static volatile int fw, fh;
    static final boolean[] got = new boolean[6];

    static void capture(Minecraft mc, int slot) {
        got[slot] = false;
        net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), img -> {
            try {
                fw = img.getWidth(); fh = img.getHeight();
                frames[slot] = img.getPixelsABGR().clone();
                got[slot] = true;
            } finally { img.close(); }
        });
    }

    /** Share of the pixels in the middle box (fraction f of width and height, centred) that differ between two frames. */
    static double share(int[] a, int[] b, double f) {
        if (a == null || b == null || a.length != b.length) return -1;
        int x0 = (int) (fw * (0.5 - f / 2)), x1 = (int) (fw * (0.5 + f / 2)), y0 = (int) (fh * (0.5 - f / 2)), y1 = (int) (fh * (0.5 + f / 2));
        long diff = 0, all = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int p = a[y * fw + x], q = b[y * fw + x];
            int d = Math.abs((p & 255) - (q & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs(((p >> 16) & 255) - ((q >> 16) & 255));
            if (d > 48) diff++;
            all++;
        }
        return all == 0 ? -1 : diff / (double) all;
    }

    static int d3(int p, int q) {
        return Math.abs((p & 255) - (q & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs(((p >> 16) & 255) - ((q >> 16) & 255));
    }

    /** Share of the middle box where a and a2 (the same view at two times) agree with each other and both differ from b. */
    static double share3(int[] a, int[] a2, int[] b, double f) {
        if (a == null || a2 == null || b == null || a.length != b.length || a2.length != b.length) return -1;
        int x0 = (int) (fw * (0.5 - f / 2)), x1 = (int) (fw * (0.5 + f / 2)), y0 = (int) (fh * (0.5 - f / 2)), y1 = (int) (fh * (0.5 + f / 2));
        long diff = 0, all = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int i = y * fw + x;
            if (d3(a[i], a2[i]) <= 48 && d3(a[i], b[i]) > 48 && d3(a2[i], b[i]) > 48) diff++;
            all++;
        }
        return all == 0 ? -1 : diff / (double) all;
    }

    /**
     * Phase 11B: share of the middle box that is the jet, from two frames with it (a, a2) and two without (b, b2), taken
     * in turn: a pixel counts when both frames with the jet agree, both frames without it agree, and the two pairs differ.
     * Smoke, particles or a chunk that changes between the frames does not count (the phase 11 run counted 4.01% for the
     * right-hand look: a war smoke cloud drifting past). lastBox: where the counted pixels are (x0..x1, y0..y1 in the box).
     */
    static double share4(int[] a, int[] a2, int[] b, int[] b2, double f) {
        if (a == null || a2 == null || b == null || b2 == null || a.length != b.length || a2.length != b.length || b2.length != b.length) return -1;
        int x0 = (int) (fw * (0.5 - f / 2)), x1 = (int) (fw * (0.5 + f / 2)), y0 = (int) (fh * (0.5 - f / 2)), y1 = (int) (fh * (0.5 + f / 2));
        long diff = 0, all = 0;
        int bx0 = Integer.MAX_VALUE, bx1 = -1, by0 = Integer.MAX_VALUE, by1 = -1;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int i = y * fw + x;
            if (d3(a[i], a2[i]) <= 48 && d3(b[i], b2[i]) <= 48 && d3(a[i], b[i]) > 48 && d3(a2[i], b2[i]) > 48) {
                diff++;
                bx0 = Math.min(bx0, x - x0); bx1 = Math.max(bx1, x - x0); by0 = Math.min(by0, y - y0); by1 = Math.max(by1, y - y0);
            }
            all++;
        }
        lastBox = diff == 0 ? "none" : bx0 + ".." + bx1 + " x " + by0 + ".." + by1 + " of " + (x1 - x0) + " x " + (y1 - y0);
        return all == 0 ? -1 : diff / (double) all;
    }
    static String lastBox = "";

    // ------------------------------------------------------------------ the poses
    /** name, jet offset from the runway centre (x, y, z), jet pitch (+ = nose down), bank, speed, gear, look pitch (+ = down), look yaw offset. */
    record Pose(String name, double x, double y, double z, float pitch, float bank, double spd, boolean gear, float lookPitch, float lookYaw) {}
    static final Pose[] POSES = {
            new Pose("jet_fp_level", -40, 30, 0, 0f, 0f, 2.0, false, 0f, 0f),
            new Pose("jet_fp_down", -40, 30, 0, 0f, 0f, 2.0, false, 60f, 0f),
            new Pose("jet_fp_bank", -40, 30, 0, 0f, 60f, 2.0, false, 0f, 0f),
            new Pose("jet_fp_dive", -55, 30, 0, 35f, 0f, 2.6, false, 35f, 0f),
            new Pose("jet_fp_target", -60, 6, 0, 0f, 0f, 1.6, false, 7f, 0f),
            new Pose("jet_fp_runway", -80, 0, 0, 0f, 0f, 0.0, true, 0f, 0f),
            new Pose("jet_fp_left", -40, 30, 0, 0f, 0f, 2.0, false, 10f, -85f),
            new Pose("jet_fp_right", -40, 30, 0, 0f, 0f, 2.0, false, 10f, 85f),
    };
    /** The poses measured for T-JV1 (all of them). */
    static double maxNew, maxOld;
    static final StringBuilder shares = new StringBuilder();
    static float fovParked = -1, fovFast = -1, fovFoot0 = -1, fovFoot = -1, fovOption = -1;
    static int stage, t, handHidden0, camPresses0;
    static BlockPos rw;
    static FighterJet sj;   // the server's jet
    static net.minecraft.world.entity.Entity target;
    static String modes = "";
    static double chaseDist, wideDist, chaseCross = -1, wideCross = -1, chaseShare = -1, wideShare = -1, clipDist = -1;
    static boolean clipAir;
    static net.minecraft.client.CloudStatus clouds0;
    static String clipBlock = "";
    static final java.util.List<String> pics = new java.util.ArrayList<>();

    private static FighterJet cj(Minecraft mc) { return mc.player != null && mc.player.getVehicle() instanceof FighterJet j ? j : null; }

    /** Put the player in a fresh jet held still in a pose (server). */
    static void place(Minecraft mc, Pose p) {
        var np = gp(mc);
        if (np.getVehicle() != null) np.stopRiding();
        if (sj != null) sj.discard();
        var j = ethan.warmachines.ModEntities.FIGHTER_JET.create(np.level(), EntitySpawnReason.COMMAND);
        double x = rw.getX() + 0.5 + p.x, y = rw.getY() + p.y, z = rw.getZ() + 0.5 + p.z;
        j.snapTo(x, y, z, -90f, p.pitch);
        j.setNoGravity(p.y > 0.5);
        j.displayPose(p.gear ? 0f : 0.8f, p.bank, p.gear);
        np.level().addFreshEntity(j);
        np.teleportTo(x, y + 2, z);
        np.startRiding(j);
        sj = j;
    }

    /** Every client tick: hold the client's jet still in the pose (the pilot's game moves a ridden jet) and the look. */
    static void hold(Minecraft mc, Pose p) {
        var j = cj(mc);
        if (j == null) return;
        j.displayPose(p.gear ? 0f : 0.8f, p.bank, p.gear);
        j.setNoGravity(p.y > 0.5);
        j.setYRot(-90f); j.yRotO = -90f;
        j.setXRot(p.pitch); j.xRotO = p.pitch;
        j.spd = p.spd;
        j.setDeltaMovement(Vec3.ZERO);
        mc.player.setYRot(-90f + p.lookYaw); mc.player.yRotO = mc.player.getYRot();
        mc.player.setXRot(p.lookPitch); mc.player.xRotO = p.lookPitch;
    }

    /** Runs one tick of the checks; true when all are done. */
    public static boolean tick(Minecraft mc, BlockPos va) {
        var server = mc.getSingleplayerServer();
        t++;
        if (stage == 0) {
            if (t == 1) {
                rw = va.above(25);
                server.execute(() -> {
                    var np = gp(mc);
                    var l = np.level();
                    if (np.getVehicle() != null) np.stopRiding();
                    for (int x = -100; x <= 100; x++) for (int z = -7; z <= 7; z++) {
                        l.setBlock(rw.offset(x, -1, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                        for (int y = 0; y <= 40; y++) if (!l.getBlockState(rw.offset(x, y, z)).isAir()) l.setBlock(rw.offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    }
                    // white centre-line dashes so the runway reads as one in the pictures
                    for (int x = -96; x <= 96; x += 8) for (int dx = 0; dx < 4; dx++) l.setBlock(rw.offset(x + dx, -1, 0), net.minecraft.world.level.block.Blocks.QUARTZ_BLOCK.defaultBlockState(), 2);
                    np.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    np.setPermanentlyInvulnerable(true);
                    // the saved test player can still wear the Mask of Doom (200 HP, green aura, slow falling): off for the pictures
                    if (ethan.warmachines.Doom.isDoom(np)) { ethan.warmachines.Doom.deactivate(np, false); log("jet view: the Mask of Doom was on, taken off for the pictures"); }
                    np.removeAllEffects();
                    np.setHealth(np.getMaxHealth());
                    cmd(mc, "time set 6000");
                    cmd(mc, "weather clear");
                    // the target for the target-ahead picture: a tank on the runway 60 blocks ahead of the jet
                    var tk = ethan.warmachines.ModEntities.TANK.create(l, EntitySpawnReason.COMMAND);
                    tk.snapTo(rw.getX() + 0.5, rw.getY(), rw.getZ() + 0.5, 90f, 0f);
                    tk.setPermanentlyInvulnerable(true);
                    tk.setNoAi(true);
                    l.addFreshEntity(tk);
                    target = tk;
                    log("jet view runway at " + rw);
                });
                fovOption = mc.options.fov().get();
                handHidden0 = JetView.handHidden;
                camPresses0 = ethan.warmachines.client.WarMachinesClient.jetCamPresses;
                clouds0 = mc.options.cloudStatus().get();
                mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                maxNew = maxOld = 0;
                shares.setLength(0);
            }
            if (t >= 10) { stage = 1; t = 0; }
            return false;
        }
        // stages 1..POSES.length: one pose each, its four frames, its picture
        if (stage <= POSES.length) {
            Pose p = POSES[stage - 1];
            if (t == 1) server.execute(() -> place(mc, p));
            if (t >= 3) hold(mc, p);
            if (t == 3 && cj(mc) == null) { t = 2; return false; }   // wait until the client has the player in the jet
            if (t == 12) JetView.instantForTest = true;
            if (t == 20) { hideHud(mc, true); JetView.hideForTest = false; JetView.classicView = false; }
            if (t == 30) capture(mc, 0);
            if (t == 36) JetView.hideForTest = true;
            if (t == 46) capture(mc, 1);
            if (t == 50) JetView.hideForTest = false;
            if (t == 58) capture(mc, 4);
            if (t == 60) JetView.hideForTest = true;
            if (t == 70) capture(mc, 5);
            if (t == 72) { JetView.hideForTest = false; JetView.classicView = true; }
            if (t == 80) capture(mc, 2);
            if (t == 84) JetView.hideForTest = true;
            if (t == 92) capture(mc, 3);
            if (t == 98) { JetView.hideForTest = false; JetView.classicView = false; JetView.instantForTest = false; hideHud(mc, false); }
            if (t == 104 && p.name.equals("jet_fp_level")) fovFast = mc.gameRenderer.mainCamera().getFov();
            if (t == 104 && p.name.equals("jet_fp_runway")) fovParked = mc.gameRenderer.mainCamera().getFov();
            if (t == 110) { shot(mc, "phase8b-" + p.name + ".png"); pics.add(p.name); }
            if (t == 114) {
                if (!(got[0] && got[1] && got[2] && got[3] && got[4] && got[5])) {
                    log("FAIL T-JV1 frames for " + p.name + " not captured (" + got[0] + got[1] + got[2] + got[3] + got[4] + got[5] + ")");
                    maxNew = Math.max(maxNew, 1.0);
                } else {
                    // the new view: with, without, with, without the jet in turn; a pixel is the jet's when both frames with it
                    // agree, both without it agree, and the pairs differ (the world's own changes: chunks, water, war smoke,
                    // do not count). The phase 8B measure (with, without, with) is logged beside it.
                    double sNew = share4(frames[0], frames[4], frames[1], frames[5], 0.6), sNew3 = share3(frames[0], frames[4], frames[1], 0.6), sOld = share(frames[2], frames[3], 0.6);
                    maxNew = Math.max(maxNew, sNew); maxOld = Math.max(maxOld, sOld);
                    shares.append(String.format(" %s new %.2f%% (3-frame %.2f%%, where: %s) old %.1f%%;", p.name.substring(7), sNew * 100, sNew3 * 100, lastBox, sOld * 100));
                }
                stage++; t = 0;
            }
            return false;
        }
        int s = stage - POSES.length;
        Pose level = POSES[0];
        if (s == 1) {   // T-JV1 and T-JV7
            boolean ok = maxNew < 0.03;
            log((ok ? "PASS" : "FAIL") + " T-JV1: first person, the jet covers at most " + String.format("%.2f", maxNew * 100) + "% of the middle 60% of the screen (want under 3%; the old view covered up to "
                    + String.format("%.1f", maxOld * 100) + "%):" + shares);
            int hh = JetView.handHidden - handHidden0;
            log((hh > 100 ? "PASS" : "FAIL") + " T-JV7: no hand or held item drawn in the jet's first person (" + hh + " frames hidden)");
            stage++; t = 0;
            return false;
        }
        if (s == 2) {   // T-JV6: C cycles first person, chase, wide chase, first person; chase and wide pictures and checks
            if (t == 1) server.execute(() -> place(mc, level));
            if (t >= 3) hold(mc, level);
            if (t == 3 && cj(mc) == null) { t = 2; return false; }
            var C = com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.c");
            if (t == 10) { mc.options.setCameraType(CameraType.FIRST_PERSON); JetView.wide = false; modes = ""; }
            if (t == 14) modes += JetView.modeShown;
            if (t == 16) KeyMapping.click(C);
            if (t == 22) { modes += ">" + JetView.modeShown; chaseDist = JetView.lastDist; }
            if (t == 30) capture(mc, 0);
            if (t == 34) JetView.hideForTest = true;
            if (t == 42) capture(mc, 1);
            if (t == 46) JetView.hideForTest = false;
            if (t == 56) shot(mc, "phase8b-jet_chase.png");
            if (t == 60) {
                chaseCross = share(frames[0], frames[1], 0.06);
                chaseShare = share(frames[0], frames[1], 0.6);
                KeyMapping.click(C);
            }
            if (t == 66) { modes += ">" + JetView.modeShown; wideDist = JetView.lastDist; }
            if (t == 74) capture(mc, 0);
            if (t == 78) JetView.hideForTest = true;
            if (t == 86) capture(mc, 1);
            if (t == 90) JetView.hideForTest = false;
            if (t == 100) shot(mc, "phase8b-jet_wide.png");
            if (t == 104) {
                wideCross = share(frames[0], frames[1], 0.06);
                wideShare = share(frames[0], frames[1], 0.6);
                KeyMapping.click(C);
            }
            if (t == 110) {
                modes += ">" + JetView.modeShown;
                int presses = ethan.warmachines.client.WarMachinesClient.jetCamPresses - camPresses0;
                boolean ok = modes.equals("first>chase>wide>first") && presses == 3;
                log((ok ? "PASS" : "FAIL") + " T-JV6: key C cycles the jet's views: " + modes + " (" + presses + " presses)");
                double wantC = Math.hypot(JetView.CHASE_DIST, JetView.CHASE_UP), wantW = Math.hypot(JetView.WIDE_DIST, JetView.WIDE_UP);
                boolean ok3 = Math.abs(chaseDist - wantC) < 0.6 && Math.abs(wideDist - wantW) < 0.6 && chaseCross == 0 && wideCross == 0 && chaseShare >= 0 && wideShare >= 0 && wideShare < chaseShare;
                log((ok3 ? "PASS" : "FAIL") + " T-JV3: chase camera " + String.format("%.1f", chaseDist) + " blocks from the jet (want " + String.format("%.1f", wantC) + "), wide chase "
                        + String.format("%.1f", wideDist) + " (want " + String.format("%.1f", wantW) + "); the jet covers " + String.format("%.2f", chaseCross * 100) + "% and "
                        + String.format("%.2f", wideCross * 100) + "% of the crosshair box (middle 6%, want 0) and " + String.format("%.1f", chaseShare * 100) + "% and "
                        + String.format("%.1f", wideShare * 100) + "% of the middle 60% (wide smaller)");
                pics.add("jet_chase"); pics.add("jet_wide");
                stage++; t = 0;
            }
            return false;
        }
        if (s == 3) {   // T-JV4: parked on the runway, chase camera, looking up 40: the camera would be under the runway; it stays in the air
            Pose park = new Pose("park", -80, 0, 0, 0f, 0f, 0.0, true, -40f, 0f);
            if (t == 1) server.execute(() -> place(mc, park));
            if (t >= 3) hold(mc, park);
            if (t == 3 && cj(mc) == null) { t = 2; return false; }
            if (t == 8) { JetView.wide = false; mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
            if (t == 20) {
                Vec3 cp = mc.gameRenderer.mainCamera().position();
                var st = mc.level.getBlockState(BlockPos.containing(cp));
                clipAir = st.getCollisionShape(mc.level, BlockPos.containing(cp)).isEmpty();
                clipBlock = st.toString();
                clipDist = JetView.lastDist;
            }
            if (t == 24) shot(mc, "phase8b-jet_chase_lookup.png");
            if (t == 30) {
                boolean ok = clipAir && clipDist > 0 && clipDist < Math.hypot(JetView.CHASE_DIST, JetView.CHASE_UP) - 1;
                log((ok ? "PASS" : "FAIL") + " T-JV4: looking up from the runway the chase camera was pulled in to " + String.format("%.1f", clipDist) + " blocks and sits in " + clipBlock
                        + " (want air, not inside the ground); jet hidden while that close: " + JetView.camNear);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                pics.add("jet_chase_lookup");
                stage++; t = 0;
            }
            return false;
        }
        if (s == 4) {   // T-JV5 HUD share, T-JV2 field of view back to normal on leaving the jet
            if (t == 1) server.execute(() -> place(mc, level));
            if (t >= 3 && t < 40) hold(mc, level);
            if (t == 3 && cj(mc) == null) { t = 2; return false; }
            if (t == 20) shot(mc, "phase8b-jet_hud.png");
            if (t == 30) {
                float hs = ethan.warmachines.client.WarMachinesClient.jetHudShare;
                int[] b = ethan.warmachines.client.WarMachinesClient.jetHudBox;
                boolean ok = hs > 0 && hs < 0.04 && ethan.warmachines.client.WarMachinesClient.jetHudText.contains("SPD");
                log((ok ? "PASS" : "FAIL") + " T-JV5: the jet's HUD strip covers " + String.format("%.2f", hs * 100) + "% of the screen (want under 4%), box " + b[0] + "," + b[1] + " to " + b[2] + "," + b[3]
                        + " of " + mc.getWindow().getGuiScaledWidth() + "x" + mc.getWindow().getGuiScaledHeight() + ", no background; text \"" + ethan.warmachines.client.WarMachinesClient.jetHudText + "\"");
                pics.add("jet_hud");
            }
            if (t == 40) server.execute(() -> {
                var np = gp(mc);
                if (np.getVehicle() != null) np.stopRiding();
                if (sj != null) sj.discard();
                sj = null;
                np.teleportTo(rw.getX() + 0.5 - 70, rw.getY(), rw.getZ() + 4.5);
            });
            if (t == 46) fovFoot0 = mc.gameRenderer.mainCamera().getFov();
            if (t == 70) {
                fovFoot = mc.gameRenderer.mainCamera().getFov();
                float opt = fovOption;
                boolean ok = Math.abs(fovParked - 90f) < 1.0f && fovFast > 95f && fovFast <= 105.5f && Math.abs(fovFoot - opt) < 1.5f && cj(mc) == null;
                log((ok ? "PASS" : "FAIL") + " T-JV2: field of view parked in the jet " + String.format("%.1f", fovParked) + " (want 90), at speed 2.0 " + String.format("%.1f", fovFast)
                        + " (want 95 to 105), on foot after leaving " + String.format("%.1f", fovFoot0) + " then " + String.format("%.1f", fovFoot) + " (the option is " + String.format("%.0f", opt) + ")");
                server.execute(() -> {
                    if (target != null) target.discard();
                    target = null;
                    // the runway goes again: it hung 21 blocks over the open-vehicles arena (full runs 2 and 3, 13 Oct: it hid the
                    // helicopters in the "above" and "pads" pictures and roofed the helicopter checks)
                    var l = gp(mc).level();
                    if (rw != null) for (int x = -100; x <= 100; x++) for (int z = -7; z <= 7; z++) l.setBlock(rw.offset(x, -1, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                });
                var C =ethan.warmachines.PerfStats.CLIENT;
                double va1 = C.avgMs("jet-view"), vm = C.maxMs("jet-view"), ha = C.avgMs("jet-hud"), hm = C.maxMs("jet-hud");
                boolean pok = va1 >= 0 && va1 < 1.0 && ha >= 0 && ha < 1.0;
                log((pok ? "PASS" : "FAIL") + " T-JV perf (R33): jet camera avg " + String.format("%.4f", va1) + " max " + String.format("%.3f", vm) + " ms, jet HUD avg " + String.format("%.4f", ha) + " max " + String.format("%.3f", hm) + " ms (want avg under 1)");
                log("PASS T-JV pictures taken: " + String.join(", ", pics) + " (phase8b-*.png): the builder looks at each one");
                if (clouds0 != null) mc.options.cloudStatus().set(clouds0);
                stage = 0; t = 0;
                return true;
            }
            return false;
        }
        return true;
    }
}
