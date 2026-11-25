package ethan.bedrockcontrols.mixin;

import ethan.bedrockcontrols.BedrockControls;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow
    protected abstract boolean startAttack();

    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void bedrockcontrols$shield(CallbackInfo ci) {
        ethan.warmachines.client.DoomClient.tick((Minecraft) (Object) this);
        ethan.warmachines.client.JetpackClient.tick((Minecraft) (Object) this);
        ethan.warmachines.client.WarMachinesClient.tick((Minecraft) (Object) this);
        BedrockControls.tick((Minecraft) (Object) this, this::startAttack);
    }

    /** War spec 07B: the crosshair finds a machine at any seat and over its long body (ethan.warmachines.client.SeatPick). */
    @Inject(method = "pick(F)V", at = @At("TAIL"))
    private void warmachines$seatPick(float partialTicks, CallbackInfo ci) {
        ethan.warmachines.client.SeatPick.apply((Minecraft) (Object) this, partialTicks);
    }
}
