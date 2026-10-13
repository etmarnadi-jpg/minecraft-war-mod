package ethan.bedrockcontrols;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.phys.HitResult;

// Bedrock-style combat for Java: hold Shift (sneak) to block with a shield, press the attack key
// (F) to hit while the shield stays up, release Shift to lower it.
public final class BedrockControls {
    // True while the shield is up because Shift is held (set by us, not by the use key).
    private static boolean raisedByShift;

    private BedrockControls() {}

    static ItemStack held(LocalPlayer p, InteractionHand h) {
        return p.getItemInHand(h);
    }

    static boolean isBlockItem(ItemStack s) {
        return s.getUseAnimation() == ItemUseAnimation.BLOCK;
    }

    /** Hand holding a blocking item (off hand first, like Bedrock), or null. */
    static InteractionHand shieldHand(LocalPlayer p) {
        if (isBlockItem(held(p, InteractionHand.OFF_HAND))) return InteractionHand.OFF_HAND;
        if (isBlockItem(held(p, InteractionHand.MAIN_HAND))) return InteractionHand.MAIN_HAND;
        return null;
    }

    public static boolean active(Minecraft mc) {
        return mc.player != null && mc.gameMode != null && mc.gui.screen() == null
                && !mc.gameMode.isSpectator();
    }

    /** Called every tick before the game reads its keys. */
    public static void tick(Minecraft mc, java.util.function.BooleanSupplier startAttack) {
        if (!active(mc)) { raisedByShift = false; return; }
        LocalPlayer p = mc.player;
        boolean sneak = mc.options.keyShift.isDown();
        InteractionHand hand = sneak ? shieldHand(p) : null;
        // Keep bridging possible: with a block in the main hand Shift just sneaks.
        if (hand != null && p.getMainHandItem().getItem() instanceof BlockItem) hand = null;
        if (hand == null) { raisedByShift = false; return; }

        // Hit with the attack key; the shield stays raised.
        while (mc.options.keyAttack.consumeClick()) {
            startAttack.getAsBoolean();
        }

        // Holding the attack key on a block means mining: lower the shield so mining works.
        boolean mining = mc.options.keyAttack.isDown()
                && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
        if (mining) {
            if (raisedByShift && p.isUsingItem()) mc.gameMode.releaseUsingItem(p);
            raisedByShift = false;
            return;
        }

        if (!p.isUsingItem() && !p.getCooldowns().isOnCooldown(held(p, hand))) {
            raisedByShift = mc.gameMode.useItem(p, hand).consumesAction();
        } else if (p.isUsingItem() && isBlockItem(p.getUseItem())) {
            raisedByShift = true;
        }
    }

    /** True while the game should think the use key is held, so it does not lower our shield. */
    public static boolean holdUse(Minecraft mc) {
        return raisedByShift && mc.player != null && mc.player.isUsingItem()
                && isBlockItem(mc.player.getUseItem()) && mc.options.keyShift.isDown();
    }
}
