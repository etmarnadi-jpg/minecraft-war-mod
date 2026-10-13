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

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.TANK, ctx -> new MachineRenderer<>(ctx, MachineModel.tank(),
                Identifier.fromNamespaceAndPath("warmachines", "textures/entity/tank.png"), 1.6f));
        EntityRendererRegistry.register(ModEntities.CAR, ctx -> new MachineRenderer<>(ctx, MachineModel.car(),
                Identifier.fromNamespaceAndPath("warmachines", "textures/entity/car.png"), 1.1f));
        reloadKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.warmachines.reload", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD,
                com.mojang.blaze3d.platform.InputConstants.KEY_V, CATEGORY));
        ClientPlayNetworking.registerGlobalReceiver(AmmoPayload.TYPE, (payload, context) -> ammo = payload);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> ammo = AmmoPayload.NONE);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(
                net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("warmachines", "ammo"), WarMachinesClient::drawAmmo);
    }

    /** "AK 23/30" bottom right, just above the hotbar line; orange RELOADING while reloading, red when empty. */
    private static void drawAmmo(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        AmmoPayload a = ammo;
        if (mc.player == null || a.item().isEmpty()) return;
        // only while that gun is really in the hand (the server's note can be a tick behind)
        var heldId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem());
        if (!heldId.toString().equals(a.item())) return;
        String name = mc.player.getMainHandItem().getHoverName().getString();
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

    /** Rocket requests sent (self-test). */
    public static int altSent;

    /** Driving a tank with no menu open: F belongs to the tank's rockets. */
    public static boolean drivingTank(Minecraft mc) {
        return mc.player != null && mc.gui.screen() == null && mc.player.getVehicle() instanceof Tank t && t.getControllingPassenger() == mc.player;
    }

    /** Which keys the game must not see (read by KeyMappingMixin): the attack key while driving a tank. */
    public static boolean hides(Minecraft mc, KeyMapping k) {
        return mc != null && mc.options != null && k == mc.options.keyAttack && drivingTank(mc);
    }

    /** Called every tick from the game's key handling: holding the use key fires guns and the tank cannon. */
    private static boolean jumpWas;

    public static void tick(Minecraft mc) {
        if (mc.player != null && mc.gui.screen() == null) {
            boolean jump = mc.options.keyJump.isDown();
            if (jump && !jumpWas && mc.player.getVehicle() instanceof ethan.warmachines.entity.Machine)
                ClientPlayNetworking.send(ethan.warmachines.ExitPayload.INSTANCE);   // Space gets you out (Shift too)
            jumpWas = jump;
        }
        if (reloadKey != null) {
            boolean pressed = false;
            while (reloadKey.consumeClick()) pressed = true;
            if (pressed && mc.player != null && mc.gui.screen() == null && mc.player.getMainHandItem().getItem() instanceof GunItem)
                ClientPlayNetworking.send(ReloadPayload.INSTANCE);
        }
        // F while driving a tank: rockets. The game itself never sees F then (no hitting, no mining from the tank).
        if (drivingTank(mc)) {
            while (mc.options.keyAttack.consumeClick()) { /* eaten */ }
            if (DoomClient.raw(mc.options.keyAttack)) { ClientPlayNetworking.send(ethan.warmachines.AltFirePayload.INSTANCE); altSent++; }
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
