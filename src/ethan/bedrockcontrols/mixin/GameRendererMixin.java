package ethan.bedrockcontrols.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** War spec 03B: no hand or held item in front of the jet pilot's eyes (clear air ahead). */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void warmachines$noHandInJet(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!ethan.warmachines.client.JetView.classicView && ethan.warmachines.client.JetView.jet(mc) != null) { ethan.warmachines.client.JetView.handHidden++; ci.cancel(); return; }
        // phase 11D: no hand in a vehicle seat where the hands are on the controls or a mounted gun
        if (ethan.warmachines.client.RiderView.hideHand(mc)) { ethan.warmachines.client.RiderView.handHidden++; ci.cancel(); }
    }
}
