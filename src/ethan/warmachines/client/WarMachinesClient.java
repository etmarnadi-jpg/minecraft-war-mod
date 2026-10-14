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
    public static KeyMapping reloadKey;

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
            return mc.player != null && t.hasPassenger(mc.player);
        };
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
        ClientPlayNetworking.registerGlobalReceiver(ethan.warmachines.MilitiaPayload.TYPE, (payload, context) -> militiaWave = payload.wave());
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> militiaWave = 0);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "militia"), WarMachinesClient::drawMilitia);
        // the pilot helmet's visor, oxygen mask and hose in 3D on every person (players, zombies, later the AI pilots)
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer.getModel() instanceof net.minecraft.client.model.HumanoidModel<?>) registerGear(renderer, helper);
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(WarMachinesClient::endTick);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "jet"), WarMachinesClient::drawJet);
        reloadKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.warmachines.reload", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD,
                com.mojang.blaze3d.platform.InputConstants.KEY_V, CATEGORY));
        ClientPlayNetworking.registerGlobalReceiver(AmmoPayload.TYPE, (payload, context) -> ammo = payload);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> ammo = AmmoPayload.NONE);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "ammo"), WarMachinesClient::drawAmmo);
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
        var font = mc.font;
        int x = (g.guiWidth() - font.width(text)) / 2, y = 22;
        g.fill(x - 4, y - 3, x + font.width(text) + 4, y + font.lineHeight + 1, 0x80000000);
        g.text(font, text, x, y, 0xFFFFD060, true);
        militiaHudText = text;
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

    /** The flight display, left of the crosshair: speed, height, throttle (AB = afterburner), gun heat, warnings. */
    private static void drawJet(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        var jet = pilotedJet(mc);
        if (jet == null) return;
        var font = mc.font;
        int kmh = Math.round((float) jet.spd * 72f);
        int ground = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, jet.getBlockX(), jet.getBlockZ());
        int alt = Math.max(0, (int) Math.floor(jet.getY()) - ground);
        float thr = jet.throttle;
        float heat = jet.heatShown();
        int over = jet.overheatShown();
        boolean stall = !jet.onGround() && jet.spd < ethan.warmachines.entity.FighterJet.STALL;
        boolean gearDown = jet.gear > 0.5f;
        int x = g.guiWidth() / 2 - 150, y = g.guiHeight() / 2 - 34;
        g.fill(x - 4, y - 4, x + 104, y + 90, 0x70000000);
        int green = 0xFF8CFF8C;
        g.text(font, "SPD " + kmh + " km/h", x, y, green, true);
        g.text(font, "ALT " + alt + " m", x, y + 11, green, true);
        g.text(font, "THR", x, y + 22, green, true);
        int bx = x + 24, bw = 60;
        g.fill(bx, y + 23, bx + bw, y + 29, 0xFF203020);
        g.fill(bx, y + 23, bx + Math.round(bw * thr), y + 29, thr > 0.7f ? 0xFFFF9A1E : green);
        g.fill(bx + Math.round(bw * 0.7f), y + 22, bx + Math.round(bw * 0.7f) + 1, y + 30, 0xFFFFFFFF);
        if (thr > 0.7f) g.text(font, "AB", bx + bw + 4, y + 22, 0xFFFF9A1E, true);
        g.text(font, "GUN", x, y + 33, green, true);
        g.fill(bx, y + 34, bx + bw, y + 40, 0xFF203020);
        int hc = over > 0 ? 0xFFFF4040 : heat > 0.66f ? 0xFFFF9A1E : green;
        g.fill(bx, y + 34, bx + Math.round(bw * Math.min(1f, heat)), y + 40, hc);
        String warn = "";
        if (over > 0) warn = "OVERHEAT";
        if (stall) warn = warn.isEmpty() ? "STALL" : warn + " STALL";
        boolean blink = (mc.level.getGameTime() / 6) % 2 == 0;
        if (!warn.isEmpty() && (blink || over > 0)) g.text(font, warn, x, y + 44, 0xFFFF4040, true);
        if (gearDown) g.text(font, "GEAR DOWN", x, y + 55, 0xFFFFE070, true);
        // missiles: 4 pips (lit = on the rail), a reload bar while the 4 come back; the bomb: an icon and its countdown
        int msl = jet.missilesShown(), mr = jet.missileReloadShown(), bomb = jet.bombReloadShown();
        g.text(font, "MSL", x, y + 66, green, true);
        for (int i = 0; i < 4; i++) {
            int px = bx + i * 9;
            g.fill(px, y + 66, px + 7, y + 73, 0xFF203020);
            if (i < msl) g.fill(px + 1, y + 67, px + 6, y + 72, green);
        }
        if (mr > 0) {
            int rx = bx + 38, rw = 22;
            g.fill(rx, y + 68, rx + rw, y + 72, 0xFF203020);
            g.fill(rx, y + 68, rx + Math.round(rw * (1f - mr / (float) ethan.warmachines.entity.FighterJet.MISSILE_RELOAD)), y + 72, 0xFFFF9A1E);
        }
        int bc = bomb == 0 ? green : 0xFFFF9A1E;
        g.fill(x + 1, y + 79, x + 15, y + 84, bc);          // the bomb icon: body
        g.fill(x + 15, y + 78, x + 18, y + 85, bc);         // tail fins
        g.fill(x - 1, y + 80, x + 1, y + 83, bc);           // nose
        String bt = bomb == 0 ? "BOMB READY" : "BOMB " + (bomb + 19) / 20 + "s";
        g.text(font, bt, x + 22, y + 78, bc, true);
        jetHudText = "SPD " + kmh + " km/h | ALT " + alt + " m | THR " + Math.round(thr * 100) + "%" + (thr > 0.7f ? " AB" : "")
                + " | GUN " + Math.round(Math.min(1f, heat) * 100) + "%" + (warn.isEmpty() ? "" : " | " + warn) + (gearDown ? " | GEAR DOWN" : "")
                + " | MSL " + msl + (mr > 0 ? " RELOAD " + (mr + 19) / 20 + "s" : "") + " | " + bt;
        jetHudDrawnAt = System.currentTimeMillis();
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
        if (reloadKey != null) {
            boolean pressed = false;
            while (reloadKey.consumeClick()) pressed = true;
            if (pressed && mc.player != null && mc.gui.screen() == null && (mc.player.getMainHandItem().getItem() instanceof GunItem || heliGunSeat(mc) != null))
                ClientPlayNetworking.send(ReloadPayload.INSTANCE);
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
        ClientPlayNetworking.send(FirePayload.INSTANCE);
    }
}
