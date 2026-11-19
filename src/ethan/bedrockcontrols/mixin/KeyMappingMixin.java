package ethan.bedrockcontrols.mixin;

import ethan.bedrockcontrols.BedrockControls;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    private void bedrockcontrols$holdUse(CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (!ethan.warmachines.client.DoomClient.RAW && (ethan.warmachines.client.DoomClient.hides(mc, (KeyMapping) (Object) this)
                || ethan.warmachines.client.WarMachinesClient.hides(mc, (KeyMapping) (Object) this)
                || ethan.warmachines.client.JetpackClient.hides(mc, (KeyMapping) (Object) this))) {
            cir.setReturnValue(false);
            return;
        }
        if (mc != null && mc.options != null && (Object) this == mc.options.keyUse && BedrockControls.holdUse(mc)) {
            cir.setReturnValue(true);
        }
    }
}
