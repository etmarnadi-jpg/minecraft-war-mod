package ethan.bctest.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** War phase 12: the time of every frame for the performance measurement (PerfTests.frame; nothing is kept unless it records). */
@Mixin(Minecraft.class)
public abstract class FrameMixin {
    @Inject(method = "runTick", at = @At("HEAD"))
    private void bctest$frame(boolean advanceGameTime, CallbackInfo ci) { ethan.bctest.PerfTests.frame(); }
}
