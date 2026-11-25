package ethan.warmachines.client;

import ethan.warmachines.ModItems;
import ethan.warmachines.Radar;
import ethan.warmachines.RadarPayload;
import ethan.warmachines.RadarTogglePayload;
import ethan.warmachines.RadioPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * War spec 09, client side: the radar scope (top left, K turns it on and off) and the Command Radio's line above the hotbar.
 * The scope: a round dark-green face with range rings (drawn once as a picture, gen_warfeel.py), a green sweep turning
 * once every 2 s with its fading trail, heading-up (it turns with him), N on the rim; dots: blue = his units (vehicles
 * bigger, the big tank biggest), red = the city's (golems big, siege engines as squares, defenders small), yellow = the
 * flag, white = other players; his own white arrow in the middle. Range 200 blocks. 120 pixels across where the screen is
 * tall enough (never more than about a third of the screen's height).
 */
public final class RadarHud {
    private RadarHud() {}

    public static KeyMapping radarKey;
    public static volatile boolean on;
    public static volatile RadarPayload dots;
    public static volatile long dotsAt;
    public static volatile RadioPayload radio;
    // self-test
    public static int kPresses, radarFrames, payloadsReceived, lastDotsDrawn, radioFrames, spottedDrawn;
    public static volatile String radioText = "";
    public static volatile int lastSize;

    private static final Identifier FACE = Identifier.fromNamespaceAndPath("warmachines", "textures/gui/radar.png");
    private static final Identifier SWEEP = Identifier.fromNamespaceAndPath("warmachines", "textures/gui/radar_sweep.png");

    public static void init() {
        radarKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.warmachines.radar", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD,
                com.mojang.blaze3d.platform.InputConstants.KEY_K, WarMachinesClient.CATEGORY));
        ClientPlayNetworking.registerGlobalReceiver(RadarPayload.TYPE, (p, c) -> { dots = p; dotsAt = System.currentTimeMillis(); payloadsReceived++; });
        ClientPlayNetworking.registerGlobalReceiver(RadioPayload.TYPE, (p, c) -> radio = p);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> { dots = null; radio = null; });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((h, s, mc) -> { if (on) s.sendPacket(new RadarTogglePayload(true)); });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "radar"), RadarHud::draw);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "radio"), RadarHud::drawRadio);
    }

    /** Every client tick: K turns the radar on or off. */
    public static void tick(Minecraft mc) {
        if (radarKey == null) return;
        boolean pressed = false;
        while (radarKey.consumeClick()) pressed = true;
        if (pressed && mc.player != null && mc.gui.screen() == null) toggle();
    }

    public static void toggle() {
        on = !on;
        kPresses++;
        if (!on) dots = null;
        if (ClientPlayNetworking.canSend(RadarTogglePayload.TYPE)) ClientPlayNetworking.send(new RadarTogglePayload(on));
    }

    private static boolean hasRadio(Minecraft mc) {
        var p = mc.player;
        if (p == null) return false;
        if (p.getMainHandItem().is(ModItems.COMMAND_RADIO) || p.getOffhandItem().is(ModItems.COMMAND_RADIO)) return true;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ModItems.COMMAND_RADIO)) return true;
        return false;
    }

    // ------------------------------------------------------------------ the scope
    private static void draw(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!on || mc.player == null || !hasRadio(mc)) return;
        long t0 = System.nanoTime();
        int D = Math.min(120, (int) (g.guiHeight() * 0.34)) & ~1;
        lastSize = D;
        int x0 = 6, y0 = 6, cx = x0 + D / 2, cy = y0 + D / 2;
        float R = D / 2f - 3;
        // the face (rings, cross, bezel) and the sweep with its trail
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, FACE, x0, y0, 0f, 0f, D, D, 256, 256, 256, 256);
        float sweep = (float) ((System.currentTimeMillis() % 2000L) / 2000.0 * Math.PI * 2);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.rotate(sweep);
        pose.translate(-D / 2f, -D / 2f);
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SWEEP, 0, 0, 0f, 0f, D, D, 256, 256, 256, 256);
        pose.popMatrix();
        // N on the rim (heading-up: north turns as he turns)
        float yaw = (float) Math.toRadians(mc.player.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        {
            double f = -fz, r = -rz;   // north = (0, -1)
            int nx = cx + (int) Math.round(r * (R - 5)), ny = cy - (int) Math.round(f * (R - 5));
            g.centeredText(mc.font, "N", nx, ny - 4, 0xFFB8FFB8);
        }
        // the dots
        RadarPayload d = dots;
        int drawn = 0;
        if (d != null && System.currentTimeMillis() - dotsAt < 3000) {
            byte[] b = d.dots();
            double k = R / 127.0;
            for (int i = 0; i + 2 < b.length; i += 3) {
                int c = b[i] & 0x0f;
                boolean spotted = (b[i] & Radar.REVEALED) != 0;
                double dx = b[i + 1], dz = b[i + 2];
                double f = dx * fx + dz * fz, r = dx * rx + dz * rz;
                int sx = cx + (int) Math.round(r * k), sy = cy - (int) Math.round(f * k);
                if ((sx - cx) * (sx - cx) + (sy - cy) * (sy - cy) > (R - 1) * (R - 1)) continue;
                if (spotted) { g.outline(sx - 3, sy - 3, 7, 7, 0xFFFFA020); spottedDrawn++; }   // phase 11D: spotted by a jet, sniper or flare
                dot(g, c, sx, sy);
                drawn++;
            }
        }
        // me: a white arrow pointing up
        for (int row = 0; row < 6; row++) g.fill(cx - row / 2, cy - 3 + row, cx + row / 2 + 1, cy - 2 + row, 0xFFFFFFFF);
        // the label under it
        String label = "RADAR 200m" + (d != null ? "  " + drawn : "");
        int lw = mc.font.width(label);
        g.fill(cx - lw / 2 - 3, y0 + D + 1, cx + lw / 2 + 3, y0 + D + 11, 0x80000000);
        g.text(mc.font, label, cx - lw / 2, y0 + D + 2, 0xFF7CFF7C, false);
        lastDotsDrawn = drawn;
        radarFrames++;
        ethan.warmachines.PerfStats.CLIENT.add("radar-hud", t0);
    }

    private static void dot(GuiGraphicsExtractor g, int c, int x, int y) {
        switch (c) {
            case Radar.SOLDIER -> g.fill(x - 1, y - 1, x + 1, y + 1, 0xFF4AA0FF);
            case Radar.VEHICLE -> { g.fill(x - 2, y - 2, x + 2, y + 2, 0xFF2F7BFF); g.fill(x - 1, y - 1, x + 1, y + 1, 0xFF9CC8FF); }
            case Radar.BIG_VEHICLE -> { g.fill(x - 3, y - 3, x + 3, y + 3, 0xFF2266EE); g.fill(x - 1, y - 1, x + 1, y + 1, 0xFFB8D8FF); }
            case Radar.DEFENDER -> g.fill(x - 1, y - 1, x + 1, y + 1, 0xFFFF4A3C);
            case Radar.GOLEM -> { g.fill(x - 2, y - 2, x + 3, y + 3, 0xFFE02A20); g.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFF8A80); }
            case Radar.ENGINE -> g.outline(x - 2, y - 2, 5, 5, 0xFFFF5040);
            case Radar.FLAG -> { g.fill(x, y - 4, x + 1, y + 2, 0xFFFFE040); g.fill(x + 1, y - 4, x + 4, y - 1, 0xFFFFE040); }
            default -> { g.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFFFFFF); }
        }
    }

    // ------------------------------------------------------------------ the radio line
    private static void drawRadio(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.getMainHandItem().is(ModItems.COMMAND_RADIO)) { radioText = ""; return; }
        RadioPayload r = radio;
        int m = r == null ? 0 : r.mode();
        String what = switch (m) {
            case 0 -> r != null && r.war() ? "CALL OFF THE WAR" : "LAUNCH WAR";
            case 1 -> "ARTILLERY STRIKE" + (r != null && !r.war() ? "  (war only)" : r != null && r.artillery() > 0 ? "  reloading " + r.artillery() + " s" : "  ready");
            case 2 -> "CAPTAIN'S HELICOPTER" + (r == null || r.captain() < -1 ? "" : r.captain() == -1 ? "" : "  now: " + new String[]{"FOLLOW", "ATTACK CITY", "RETURN"}[Math.max(0, Math.min(2, r.captain()))]);
            default -> "REINFORCE (6 soldiers)" + (r != null && r.reinforce() > 0 ? "  " + r.reinforce() + " s" : "  ready");
        };
        String line = "RADIO " + (m + 1) + "/4  " + what;
        String hint = "V: next order    right-click: send";
        var font = mc.font;
        int w = Math.max(font.width(line), font.width(hint));
        int x = (g.guiWidth() - w) / 2, y = g.guiHeight() - 82;
        g.fill(x - 5, y - 4, x + w + 5, y + 2 * font.lineHeight + 4, 0x90000000);
        g.outline(x - 5, y - 4, w + 10, 2 * font.lineHeight + 8, 0xFF2E8B3A);
        g.text(font, line, x + (w - font.width(line)) / 2, y, 0xFF7CFF7C, true);
        g.text(font, hint, x + (w - font.width(hint)) / 2, y + font.lineHeight + 2, 0xFFB0D8B0, true);
        radioText = line;
        radioFrames++;
    }
}
