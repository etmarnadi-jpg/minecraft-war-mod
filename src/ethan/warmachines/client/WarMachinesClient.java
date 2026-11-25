package ethan.warmachines.client;

import ethan.warmachines.AmmoPayload;
import ethan.warmachines.FirePayload;
import ethan.warmachines.ModEntities;
import ethan.warmachines.ReloadPayload;
import ethan.warmachines.entity.Tank;
import ethan.warmachines.item.GunItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public class WarMachinesClient implements ClientModInitializer {
    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("warmachines", "war_machines"));
    /** V reloads the gun in hand. */
    public static KeyMapping reloadKey, jetCamKey, swapSeatKey;
    public static int jetCamPresses;

    /** The ammo display the server last sent. */
    public static volatile AmmoPayload ammo = AmmoPayload.NONE;
    /** The text the ammo display last drew and when (for the self-test). */
    public static volatile String hudText = "";
    public static volatile long hudDrawnAt;
    public static volatile int hudColor;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerGear(net.minecraft.client.renderer.entity.LivingEntityRenderer renderer,
                                     net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.RegistrationHelper helper) {
        helper.register(new PilotGearLayer(renderer));
        helper.register(new CombatGearLayer(renderer));
        helper.register(new JetpackLayer(renderer));
        helper.register(new DoomLayer(renderer));
    }

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.TANK, ctx -> new MachineRenderer<>(ctx, MachineModel.tank(),
                Identifier.fromNamespaceAndPath("warmachines", "textures/entity/tank.png"), 1.6f));
        EntityRendererRegistry.register(ModEntities.CAR, ctx -> new MachineRenderer<>(ctx, MachineModel.car(),
                Identifier.fromNamespaceAndPath("warmachines", "textures/entity/car.png"), 1.1f));
        EntityRendererRegistry.register(ModEntities.FIGHTER_JET, JetRenderer::new);
        EntityRendererRegistry.register(ModEntities.BIG_TANK, BigTankRenderer::new);
        // build the big tank's model (about 24 000 triangles, 8 tread frames) once in the background while the game starts,
        // so the first time a big tank comes into view the game does not stall for it
        Thread prebuild = new Thread(BigTankMesh::triangles, "bigtank-mesh");
        prebuild.setDaemon(true);
        prebuild.start();
        // the big tank's rider sits inside its box: his own crosshair must pass through it (blocks and targets beyond)
        ethan.warmachines.entity.BigTank.hideFromLocalPick = t -> {
            var mc = Minecraft.getInstance();
            return mc.player != null && (t.hasPassenger(mc.player) || InsideTank.tank() == t
                    || mc.player.getVehicle() != null && mc.player.getVehicle().getVehicle() == t);
        };
        InsideTank.init();
        EntityRendererRegistry.register(ModEntities.ORDNANCE, OrdnanceRenderer::new);
        // the soldiers (war spec 05) and the guns as 3D items (soldiers' and the player's)
        EntityRendererRegistry.register(ModEntities.SOLDIER, SoldierRenderer::new);
        GunItemRenderer.register();
        SoldierRenderer.warmUp();
        // the helicopters and parachutes (war spec 07): meshes built now, not on the first frame one is seen
        EntityRendererRegistry.register(ModEntities.HELICOPTER, HeliRenderer::new);
        EntityRendererRegistry.register(ModEntities.PARACHUTE, ParachuteRenderer::new);
        HeliRenderer.warmUp();
        // the helicopter's crew sit inside its box: their crosshair passes through it
        ethan.warmachines.entity.Helicopter.hideFromLocalPick = h -> {
            var mc = Minecraft.getInstance();
            return mc.player != null && h.hasPassenger(mc.player);
        };
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "heli"), WarMachinesClient::drawHeli);
        // the city's defenders, cannon and catapult (war spec 06)
        EntityRendererRegistry.register(ModEntities.DEFENDER, DefenderRenderer::new);
        EntityRendererRegistry.register(ModEntities.VILLAGE_CANNON, SiegeRenderer::new);
        EntityRendererRegistry.register(ModEntities.VILLAGE_CATAPULT, SiegeRenderer::new);
        DefenderRenderer.warmUp();
        // war spec 08: the Humvees, the troop truck, the howitzer, the ballista, the trebuchet, the cleric; the militia's HUD line
        EntityRendererRegistry.register(ModEntities.HUMVEE_GUN, TransportRenderer::new);
        EntityRendererRegistry.register(ModEntities.HUMVEE_TROOP, TransportRenderer::new);
        EntityRendererRegistry.register(ModEntities.TROOP_TRUCK, TransportRenderer::new);
        EntityRendererRegistry.register(ModEntities.HOWITZER, EngineRenderer::new);
        EntityRendererRegistry.register(ModEntities.VILLAGE_BALLISTA, EngineRenderer::new);
        EntityRendererRegistry.register(ModEntities.VILLAGE_TREBUCHET, EngineRenderer::new);
        EntityRendererRegistry.register(ModEntities.VILLAGE_CLERIC, ClericRenderer::new);
        TransportRenderer.warmUp();
        RiderView.warmUp();
        ClientPlayNetworking.registerGlobalReceiver(ethan.warmachines.MilitiaPayload.TYPE, (payload, context) -> militiaWave = payload.wave());
        ClientPlayNetworking.registerGlobalReceiver(ethan.warmachines.WarPanelPayload.TYPE, (payload, context) -> panel = payload);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> panel = ethan.warmachines.WarPanelPayload.NONE);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> militiaWave = 0);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "militia"), WarMachinesClient::drawMilitia);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "captain"), WarMachinesClient::drawCaptain);
        // the pilot helmet's visor, oxygen mask and hose in 3D on every person (players, zombies, later the AI pilots)
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer.getModel() instanceof net.minecraft.client.model.HumanoidModel<?>) registerGear(renderer, helper);
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(WarMachinesClient::endTick);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "jet"), WarMachinesClient::drawJet);
        // war spec 03B: C cycles the jet's camera (first person, chase, wide chase); the mount's hearts give way to the jet strip's HP
        jetCamKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.warmachines.jet_camera", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD,
                com.mojang.blaze3d.platform.InputConstants.KEY_C, CATEGORY));
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.MOUNT_HEALTH,
                old -> (g, d) -> { if (JetView.jet(Minecraft.getInstance()) == null) old.extractRenderState(g, d); });
        // war spec 07B: B moves you to the next free seat (drive, gun, bench) in any machine with numbered seats
        swapSeatKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.warmachines.swap_seat", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD,
                com.mojang.blaze3d.platform.InputConstants.KEY_B, CATEGORY));
        reloadKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.warmachines.reload", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD,
                com.mojang.blaze3d.platform.InputConstants.KEY_V, CATEGORY));
        ClientPlayNetworking.registerGlobalReceiver(AmmoPayload.TYPE, (payload, context) -> ammo = payload);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> ammo = AmmoPayload.NONE);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "ammo"), WarMachinesClient::drawAmmo);
        // war spec 09: the radar scope (K), the radio's line, the thrown smoke grenade
        RadarHud.init();
        EntityRendererRegistry.register(ethan.warmachines.ModEntities.SMOKE_GRENADE, net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
    }

    /** War spec 08: the city militia's wave under way (0 = none), and the HUD line last drawn (self-test). */
    public static volatile int militiaWave;
    public static volatile String militiaHudText = "";

    /** "City militia: wave N" at the top centre while a war has a militia wave under way. */
    private static void drawMilitia(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        int w = militiaWave;
        if (mc.player == null || w <= 0) { militiaHudText = ""; return; }
        String text = "City militia: wave " + w;
        militiaHudText = text;
        if (panel.war()) return;   // phase 14: in a war it is a line of the war panel (drawn here it covered the panel's lines)
        var font = mc.font;
        int x = (g.guiWidth() - font.width(text)) / 2, y = 22;
        g.fill(x - 4, y - 3, x + font.width(text) + 4, y + font.lineHeight + 1, 0x80000000);
        g.text(font, text, x, y, 0xFFFFD060, true);
        militiaHudText = text;
    }

    /** Phase 11F: the HUD line last drawn aboard the Captain's helicopter (self-test). */
    public static volatile String captainHudText = "";

    /** Phase 11F (Ethan: "clearly the captain helicopter"): aboard it, a gold line at the top: "Captain's helicopter". */
    /** Phase 14: the war panel's facts from the server (once a second) and the lines last drawn (self-test). */
    public static volatile ethan.warmachines.WarPanelPayload panel = ethan.warmachines.WarPanelPayload.NONE;
    public static volatile String panelText = "";

    /**
     * Phase 14 (Ethan: "the UI is ass, I can't do anything"): one clear panel, top left: war or peace and its clock, the army's
     * and the city's strength and the flag, what he is in and which seat, the one thing to do now (yellow), and the keys that
     * work where he is. The Captain's line that used to sit under the boss bar is part of it now.
     */
    private static void drawCaptain(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) { captainHudText = ""; panelText = ""; return; }
        var pl = panel;
        java.util.List<String> lines = new java.util.ArrayList<>();
        java.util.List<Integer> cols = new java.util.ArrayList<>();
        var v = mc.player.getVehicle();
        boolean warMachine = v instanceof ethan.warmachines.entity.Machine;
        if (!pl.war() && !warMachine && pl.todo().isEmpty()) { captainHudText = ""; panelText = ""; return; }
        // the header
        if (pl.war()) {
            String clock = (pl.secs() / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", pl.secs() % 60);
            lines.add(pl.fighting() ? "WAR  " + clock : "WAR  -  the fight waits for you");
            cols.add(pl.fighting() ? 0xFFFF5050 : 0xFFFFA030);
            lines.add("Army " + pl.army() + "    City " + pl.city() + "    Flag " + pl.flagPct() + "%");
            cols.add(0xFFE0E0E0);
            if (militiaWave > 0) { lines.add("City militia: wave " + militiaWave); cols.add(0xFFFFD060); }
        } else { lines.add("PEACE"); cols.add(0xFF60E060); }
        // what he is in
        String you;
        String cap = "";
        if (v instanceof ethan.warmachines.entity.Helicopter h && h.isCaptain()) {
            int seat = h.seatOf(mc.player);
            you = "Captain's helicopter  -  " + (h.isRampSeat(seat) ? "your centre gun" : h.isGunSeat(mc.player) ? "a door gun" : "a cabin seat");
            cap = "Captain's helicopter" + (h.isRampSeat(seat) ? "  -  your gun is the ramp gun" : "") + "  -  Shift = get off";
        } else if (warMachine && v.getControllingPassenger() == mc.player) {
            // Ethan, 16 Oct 2026: the small tank he drives, the jet he flies
            you = v.getType().getDescription().getString() + "  -  " + (v instanceof ethan.warmachines.entity.FighterJet ? "you fly it" : "you drive it");
        } else if (warMachine) {
            String name = v.getType().getDescription().getString();
            boolean gun = v instanceof ethan.warmachines.entity.GunMount gm && gm.isGunSeat(mc.player);
            you = name + "  -  " + (gun ? "a gun seat" : "a passenger seat") + " (the crew drive)";
        } else if (v != null) you = v.getType().getDescription().getString();
        else you = JetpackClient.flying ? "flying (jetpack)" : "on foot";
        lines.add("You: " + you); cols.add(0xFFFFFFFF);
        if (!pl.todo().isEmpty()) { lines.add(pl.todo()); cols.add(0xFFFFE040); }
        // the keys that work here
        if (warMachine && v.getControllingPassenger() == mc.player) {
            lines.add(v instanceof ethan.warmachines.entity.FighterJet ? "Hold W take off   Mouse steer   Right-click guns   F missiles   Space bomb   Shift get out"
                    : "W A S D drive   Mouse aim   Left-click cannon   F rockets   Shift get out"); cols.add(0xFFB8C8FF);
        } else if (warMachine) {
            boolean gun = v instanceof ethan.warmachines.entity.GunMount gm && gm.isGunSeat(mc.player);
            lines.add((gun ? "Right-click fire   V reload   " : "") + "B change seat   Shift get off"); cols.add(0xFFB8C8FF);
        } else {
            lines.add("Right-click fire   V reload   K radar"); cols.add(0xFFB8C8FF);
            // Ethan, 16 Oct 2026: the jetpack's keys while he wears it
            if (JetpackClient.worn(mc.player)) { lines.add("Jetpack: hold Space up   Shift down   W A S D fly"); cols.add(0xFFFFB040); }
        }
        var font = mc.font;
        int max = Math.max(160, g.guiWidth() / 2);
        // a line too long for the panel wraps at a space (the yellow "do this now" line was cut off mid-word)
        for (int i = 0; i < lines.size(); i++) {
            String t = lines.get(i);
            if (font.width(t) <= max) continue;
            int cut = t.length();
            while (cut > 4 && font.width(t.substring(0, cut)) > max) cut--;
            int sp = t.lastIndexOf(' ', cut);
            if (sp > 4) cut = sp;
            lines.set(i, t.substring(0, cut));
            lines.add(i + 1, "  " + t.substring(cut).trim());
            cols.add(i + 1, cols.get(i));
        }
        int w = 0;
        for (String t : lines) w = Math.max(w, font.width(t));
        w = Math.min(w, max);
        int x = 6, y = 6, lh = font.lineHeight + 2;
        g.fill(x - 4, y - 4, x + w + 4, y + lines.size() * lh + 1, 0xB0101010);
        g.fill(x - 4, y - 4, x - 2, y + lines.size() * lh + 1, cols.get(0));   // the side stripe: red war, orange waiting, green peace
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            String t = lines.get(i);
            while (font.width(t) > w && t.length() > 4) t = t.substring(0, t.length() - 1);
            g.text(font, t, x, y + i * lh, cols.get(i), true);
            all.append(lines.get(i)).append(lines.get(i).startsWith("  ") ? ' ' : '|');
        }
        panelText = all.toString();
        captainHudText = cap;
    }

    /** "AK 23/30" bottom right, just above the hotbar line; orange RELOADING while reloading, red when empty. */
    private static void drawAmmo(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        AmmoPayload a = ammo;
        if (mc.player == null || a.item().isEmpty()) return;
        String name;
        var hg = heliGunSeat(mc);
        if (hg != null) {
            // at a helicopter's door gun (or the Captain's ramp gun): its belt, whatever is in the hand
            if (!a.item().equals("warmachines:machine_gun")) return;
            name = hg.gunName(mc.player);
        } else {
            // only while that gun is really in the hand (the server's note can be a tick behind)
            var heldId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem());
            if (!heldId.toString().equals(a.item())) return;
            name = mc.player.getMainHandItem().getHoverName().getString();
        }
        String text = name + " " + a.inMag() + "/" + a.magazine();
        int color = 0xFFFFFFFF;
        if (a.reloading()) { text += "  RELOADING"; color = 0xFFFF9A1E; }
        else if (a.inMag() <= 0) color = 0xFFFF4040;
        var font = mc.font;
        int x = g.guiWidth() - font.width(text) - 6;
        int y = g.guiHeight() - 34;
        g.fill(x - 3, y - 3, x + font.width(text) + 3, y + font.lineHeight + 1, 0x80000000);
        g.text(font, text, x, y, color, true);
        hudText = text;
        hudColor = color;
        hudDrawnAt = System.currentTimeMillis();
    }

    /** The helicopter whose gun this player is at (a door gun or the Captain's ramp gun), or null. */
    public static ethan.warmachines.entity.GunMount heliGunSeat(Minecraft mc) {
        return mc != null && mc.player != null && mc.player.getVehicle() instanceof ethan.warmachines.entity.GunMount h
                && h.isGunSeat(mc.player) ? h : null;
    }

    /** The helicopter this player is flying (null if none). */
    public static ethan.warmachines.entity.Helicopter pilotedHeli(Minecraft mc) {
        return mc != null && mc.player != null && mc.player.getVehicle() instanceof ethan.warmachines.entity.Helicopter h
                && h.getControllingPassenger() == mc.player ? h : null;
    }

    /** The helicopter display's last text (self-test), control messages sent, door-gun trigger messages sent. */
    public static volatile String heliHudText = "";
    public static int heliControlSent, heliFireSent;

    /** The helicopter's flight display, left of the crosshair: speed, height above the ground, hull strength, warnings. */
    private static void drawHeli(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        var h = pilotedHeli(mc);
        if (h == null) return;
        var font = mc.font;
        var v = h.getDeltaMovement();
        int kmh = Math.round((float) v.horizontalDistance() * 72f);
        int alt = (int) Math.floor(h.heightAboveGround());
        int vs = Math.round((float) v.y * 20f);
        float hp = h.getHealth() / h.getMaxHealth();
        int x = g.guiWidth() / 2 - 150, y = g.guiHeight() / 2 - 30;
        int green = 0xFF8CFF8C;
        g.fill(x - 4, y - 4, x + 104, y + 58, 0x70000000);
        g.text(font, "SPD " + kmh + " km/h", x, y, green, true);
        g.text(font, "ALT " + alt + " m", x, y + 11, green, true);
        g.text(font, "V/S " + (vs > 0 ? "+" : "") + vs + " m/s", x, y + 22, vs < -10 && alt < 12 ? 0xFFFF4040 : green, true);
        g.text(font, "HP", x, y + 33, green, true);
        int bx = x + 24, bw = 60;
        g.fill(bx, y + 34, bx + bw, y + 40, 0xFF203020);
        int hc = hp < ethan.warmachines.entity.Helicopter.CREW_SAFE ? 0xFFFF4040 : hp < 0.5f ? 0xFFFF9A1E : green;
        g.fill(bx, y + 34, bx + Math.round(bw * net.minecraft.util.Mth.clamp(hp, 0f, 1f)), y + 40, hc);
        String warn = hp < ethan.warmachines.entity.Helicopter.CREW_SAFE ? "DAMAGE" : h.lowOrLanded() ? "SHIFT: OUT" : "";
        if (!warn.isEmpty()) g.text(font, warn, x, y + 45, warn.equals("DAMAGE") ? 0xFFFF4040 : 0xFFFFE070, true);
        heliHudText = "SPD " + kmh + " km/h | ALT " + alt + " m | V/S " + vs + " | HP " + Math.round(hp * 100) + "%" + (warn.isEmpty() ? "" : " | " + warn);
    }

    /** The jet this player is flying (null if none). */
    public static ethan.warmachines.entity.FighterJet pilotedJet(Minecraft mc) {
        return mc != null && mc.player != null && mc.player.getVehicle() instanceof ethan.warmachines.entity.FighterJet j
                && j.getControllingPassenger() == mc.player ? j : null;
    }

    /** The jet display's last text (self-test) and how many control messages were sent. */
    public static volatile String jetHudText = "";
    public static volatile long jetHudDrawnAt;
    public static int jetControlSent, jetFireSent, jetMissileSent, jetBombSent;

    /** End of every client tick: the jet pilot's game tells the server throttle, speed, bank, gear and crash damage. */
    private static void endTick(Minecraft mc) {
        GunItemRenderer.tick(mc);
        JetView.tick(mc);
        RiderView.tick(mc);
        var jet = pilotedJet(mc);
        if (jet != null) {
            float impact = jet.pendingImpact;
            jet.pendingImpact = 0f;
            ClientPlayNetworking.send(new ethan.warmachines.JetControlPayload(jet.throttle, (float) jet.spd, jet.roll, jet.gearWanted(),
                    DoomClient.raw(mc.options.keyUse), impact));
            jetControlSent++;
        }
        var heli = pilotedHeli(mc);
        if (heli != null) {
            float impact = heli.pendingImpact;
            heli.pendingImpact = 0f;
            ClientPlayNetworking.send(new ethan.warmachines.HeliControlPayload(heli.roll, heli.rotor, impact));
            heliControlSent++;
        }
        ethan.warmachines.PerfStats.CLIENT.endTick();
    }

    /** The jet display's last on-screen box in GUI pixels (self-test: x0, y0, x1, y1) and the screen share it covers. */
    public static volatile int[] jetHudBox = new int[4];
    public static volatile float jetHudShare;

    /**
     * The flight display (war spec 03B): a narrow strip at the bottom left in small text with no background, three short lines:
     * speed, height, hull; throttle (AB = afterburner), gun heat; missiles, the bomb, gear and warnings. Plus a small green
     * nose marker where the nose points when it lags the look. The text line jetHudText (self-test) keeps the old order.
     */
    private static void drawJet(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        var jet = pilotedJet(mc);
        if (jet == null) return;
        long t0 = System.nanoTime();
        var font = mc.font;
        int kmh = Math.round((float) jet.spd * 72f);
        int ground = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, jet.getBlockX(), jet.getBlockZ());
        int alt = Math.max(0, (int) Math.floor(jet.getY()) - ground);
        float thr = jet.throttle;
        float heat = jet.heatShown();
        int over = jet.overheatShown();
        boolean stall = !jet.onGround() && jet.spd < ethan.warmachines.entity.FighterJet.STALL;
        boolean gearDown = jet.gear > 0.5f;
        int hp = Math.round(100f * jet.getHealth() / jet.getMaxHealth());
        int msl = jet.missilesShown(), mr = jet.missileReloadShown(), bomb = jet.bombReloadShown();
        String warn = "";
        if (over > 0) warn = "OVERHEAT";
        if (stall) warn = warn.isEmpty() ? "STALL" : warn + " STALL";
        String bt = bomb == 0 ? "BOMB READY" : "BOMB " + (bomb + 19) / 20 + "s";
        int green = 0xE08CFF8C, amber = 0xE0FFB040, red = 0xF0FF4040, yellow = 0xE0FFE070;
        boolean blink = (mc.level.getGameTime() / 6) % 2 == 0;

        final float sc = 0.6f;
        int lh = 9;
        int x0 = 4, y0 = g.guiHeight() - 4 - Math.round(3 * lh * sc);
        g.pose().pushMatrix();
        g.pose().translate(x0, y0);
        g.pose().scale(sc, sc);
        int w = 0, cx;
        // line 1: speed, height, hull
        String l1 = "SPD " + kmh + " km/h  ALT " + alt + " m  HP " + hp + "%";
        g.text(font, l1, 0, 0, hp < 35 ? red : green, true);
        w = Math.max(w, font.width(l1));
        // line 2: throttle (amber on afterburner) and gun heat
        String thrS = "THR " + Math.round(thr * 100) + "%" + (thr > 0.7f ? " AB" : "");
        g.text(font, thrS, 0, lh, thr > 0.7f ? amber : green, true);
        cx = font.width(thrS) + 8;
        String gunS = "GUN " + Math.round(Math.min(1f, heat) * 100) + "%";
        g.text(font, gunS, cx, lh, over > 0 ? red : heat > 0.66f ? amber : green, true);
        cx += font.width(gunS) + 8;
        if (!warn.isEmpty() && (blink || over > 0)) g.text(font, warn, cx, lh, red, true);
        w = Math.max(w, cx + font.width(warn));
        // line 3: missiles (reload countdown), the bomb, the gear
        String mslS = "MSL " + msl + (mr > 0 ? " " + (mr + 19) / 20 + "s" : "");
        g.text(font, mslS, 0, 2 * lh, mr > 0 ? amber : green, true);
        cx = font.width(mslS) + 8;
        g.text(font, bt, cx, 2 * lh, bomb == 0 ? green : amber, true);
        cx += font.width(bt) + 8;
        if (gearDown) { g.text(font, "GEAR", cx, 2 * lh, yellow, true); cx += font.width("GEAR"); }
        w = Math.max(w, cx);
        g.pose().popMatrix();
        int x1 = x0 + Math.round(w * sc) + 1, y1 = y0 + Math.round(3 * lh * sc);
        jetHudBox = new int[]{x0, y0, x1, y1};
        jetHudShare = (x1 - x0) * (float) (y1 - y0) / (g.guiWidth() * (float) g.guiHeight());

        // the nose marker: where the nose points, when it is more than 2 degrees off the look (the jet turns after the look)
        if (mc.options.getCameraType().isFirstPerson()) {
            float dy = net.minecraft.util.Mth.wrapDegrees(jet.getYRot() - mc.player.getYRot());
            float dp = jet.getXRot() - mc.player.getXRot();
            if (Math.abs(dy) > 2f || Math.abs(dp) > 2f) {
                float fov = mc.gameRenderer.mainCamera().getFov();
                double t = Math.tan(Math.toRadians(fov / 2f));
                double half = g.guiHeight() / 2.0;
                int mx = g.guiWidth() / 2 + (int) Math.round(Math.tan(Math.toRadians(net.minecraft.util.Mth.clamp(dy, -60f, 60f))) / t * half);
                int my = g.guiHeight() / 2 + (int) Math.round(Math.tan(Math.toRadians(net.minecraft.util.Mth.clamp(dp, -60f, 60f))) / t * half);
                int c = 0xB08CFF8C;
                g.fill(mx - 4, my, mx - 1, my + 1, c);
                g.fill(mx + 2, my, mx + 5, my + 1, c);
                g.fill(mx, my - 2, mx + 1, my - 1, c);
            }
        }
        jetHudText = "SPD " + kmh + " km/h | ALT " + alt + " m | THR " + Math.round(thr * 100) + "%" + (thr > 0.7f ? " AB" : "")
                + " | GUN " + Math.round(Math.min(1f, heat) * 100) + "%" + (warn.isEmpty() ? "" : " | " + warn) + (gearDown ? " | GEAR DOWN" : "")
                + " | MSL " + msl + (mr > 0 ? " RELOAD " + (mr + 19) / 20 + "s" : "") + " | " + bt + " | HP " + hp + "%";
        jetHudDrawnAt = System.currentTimeMillis();
        ethan.warmachines.PerfStats.CLIENT.add("jet-hud", t0);
    }

    /** Rocket requests sent (self-test). */
    public static int altSent;

    /** Driving a tank with no menu open: F belongs to the tank's rockets. */
    public static boolean drivingTank(Minecraft mc) {
        return mc.player != null && mc.gui.screen() == null && mc.player.getVehicle() instanceof Tank t && t.getControllingPassenger() == mc.player;
    }

    /** Which keys the game must not see (read by KeyMappingMixin): the attack key while driving a tank. */
    public static boolean hides(Minecraft mc, KeyMapping k) {
        if (mc == null || mc.options == null) return false;
        if (k == mc.options.keyAttack && drivingTank(mc)) return true;
        // at a helicopter's gun the use key is its trigger (no using what is in the hand)
        if (k == mc.options.keyUse && mc.gui.screen() == null && heliGunSeat(mc) != null) return true;
        // flying the jet: the use key is the trigger and F does nothing; the game sees neither
        return (k == mc.options.keyUse || k == mc.options.keyAttack) && mc.gui.screen() == null && pilotedJet(mc) != null;
    }

    /** Called every tick from the game's key handling: holding the use key fires guns and the tank cannon. */
    private static boolean jumpWas;
    /** Self-test: B presses sent to the server. */
    public static int seatSwapSent;

    public static void tick(Minecraft mc) {
        if (mc.player != null && mc.gui.screen() == null) {
            boolean jump = mc.options.keyJump.isDown();
            if (jump && !jumpWas && mc.player.getVehicle() instanceof ethan.warmachines.entity.Machine
                    && !(mc.player.getVehicle() instanceof ethan.warmachines.entity.FighterJet)   // in the jet Space is the bomb
                    && !(mc.player.getVehicle() instanceof ethan.warmachines.entity.Helicopter))   // in the helicopter Space climbs (Shift+Space: jump out)
                ClientPlayNetworking.send(ethan.warmachines.ExitPayload.INSTANCE);   // Space gets you out (Shift too)
            if (jump && !jumpWas && pilotedJet(mc) != null) { ClientPlayNetworking.send(ethan.warmachines.JetBombPayload.INSTANCE); jetBombSent++; }
            jumpWas = jump;
        }
        // the helicopter pilot: Space climbs, left Ctrl comes down (read here, before the helicopter moves this tick)
        boolean flying = mc.gui.screen() == null && pilotedHeli(mc) != null;
        ethan.warmachines.entity.Helicopter.clientClimb = flying && mc.options.keyJump.isDown();
        ethan.warmachines.entity.Helicopter.clientDescend = flying && mc.options.keySprint.isDown();
        if (swapSeatKey != null) {
            while (swapSeatKey.consumeClick())
                if (mc.player != null && mc.gui.screen() == null && mc.player.getVehicle() instanceof ethan.warmachines.entity.Machine m && m.seatPointMesh(0) != null) {
                    ClientPlayNetworking.send(ethan.warmachines.SeatSwapPayload.INSTANCE);
                    seatSwapSent++;
                } else if (mc.player != null && mc.gui.screen() == null && InsideTank.tank() != null) {
                    // walking inside the big tank: B tells the driver to drive where you look (or to stop)
                    InsideTank.driveOrder();
                }
        }
        if (jetCamKey != null) {
            boolean pressed = false;
            while (jetCamKey.consumeClick()) pressed = true;
            if (pressed && mc.gui.screen() == null && JetView.jet(mc) != null) { JetView.cycle(mc); jetCamPresses++; }
        }
        if (reloadKey != null) {
            boolean pressed = false;
            while (reloadKey.consumeClick()) pressed = true;
            if (pressed && mc.player != null && mc.gui.screen() == null && (mc.player.getMainHandItem().getItem() instanceof GunItem || heliGunSeat(mc) != null
                    || mc.player.getMainHandItem().is(ethan.warmachines.ModItems.COMMAND_RADIO)))   // war spec 09: V on the radio = next order
                ClientPlayNetworking.send(ReloadPayload.INSTANCE);
        }
        RadarHud.tick(mc);
        {
        }
        // F while driving a tank: rockets. The game itself never sees F then (no hitting, no mining from the tank).
        if (drivingTank(mc)) {
            while (mc.options.keyAttack.consumeClick()) { /* eaten */ }
            if (DoomClient.raw(mc.options.keyAttack)) { ClientPlayNetworking.send(ethan.warmachines.AltFirePayload.INSTANCE); altSent++; }
        }
        // the jet: the use key fires the twin cannons; its clicks and F never reach the game
        if (mc.gui.screen() == null && pilotedJet(mc) != null) {
            while (mc.options.keyUse.consumeClick()) { /* eaten */ }
            while (mc.options.keyAttack.consumeClick()) { /* eaten */ }
            if (DoomClient.raw(mc.options.keyUse)) { ClientPlayNetworking.send(FirePayload.INSTANCE); jetFireSent++; }
            if (DoomClient.raw(mc.options.keyAttack)) { ClientPlayNetworking.send(ethan.warmachines.AltFirePayload.INSTANCE); jetMissileSent++; }
            return;
        }
        // a helicopter's door gun (or the Captain's ramp gun): the use key fires it, whatever is in the hand
        if (mc.gui.screen() == null && heliGunSeat(mc) != null) {
            while (mc.options.keyUse.consumeClick()) { /* eaten */ }
            if (DoomClient.raw(mc.options.keyUse)) { ClientPlayNetworking.send(FirePayload.INSTANCE); heliFireSent++; }
            return;
        }
        if (mc.player == null || mc.gui.screen() != null || !mc.options.keyUse.isDown()) return;
        var p = mc.player;
        boolean tank = p.getVehicle() instanceof Tank;
        boolean gun = p.getMainHandItem().getItem() instanceof GunItem
                && !(p.getMainHandItem().getItem() instanceof ethan.warmachines.item.RocketLauncherItem);
        if (!tank && !gun) return;
        if (gun && !tank && usesBlock(mc)) return;   // war phase 10: right-clicking a button, door, chest... uses it, never shoots it
        ClientPlayNetworking.send(FirePayload.INSTANCE);
    }

    /** The crosshair is on a block that right-click uses (within reach): buttons (the command centre's red and blue), levers,
     *  doors, trapdoors, gates, chests, barrels, beds, crafting tables, furnaces. A gun in hand must not fire at it. */
    static boolean usesBlock(Minecraft mc) {
        if (!(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bh) || bh.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || mc.level == null) return false;
        var b = mc.level.getBlockState(bh.getBlockPos()).getBlock();
        return b instanceof net.minecraft.world.level.block.ButtonBlock || b instanceof net.minecraft.world.level.block.LeverBlock
                || b instanceof net.minecraft.world.level.block.DoorBlock || b instanceof net.minecraft.world.level.block.TrapDoorBlock
                || b instanceof net.minecraft.world.level.block.FenceGateBlock || b instanceof net.minecraft.world.level.block.ChestBlock
                || b instanceof net.minecraft.world.level.block.BarrelBlock || b instanceof net.minecraft.world.level.block.BedBlock
                || b instanceof net.minecraft.world.level.block.CraftingTableBlock || b instanceof net.minecraft.world.level.block.AbstractFurnaceBlock;
    }
}
