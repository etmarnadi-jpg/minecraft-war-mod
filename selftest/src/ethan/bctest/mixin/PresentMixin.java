package ethan.bctest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** War phase 12, test only: how long each frame waits while being handed to the screen (the swap waits for the graphics chip). */
@Mixin(targets = "com.mojang.renderpearl.frontend.FrontendGpuSurface")
public abstract class PresentMixin {
    @Unique private static long bctest$t0;
    @Inject(method = "present", at = @At("HEAD"))
    private void bctest$in(CallbackInfo ci) { bctest$t0 = System.nanoTime(); }
    @Inject(method = "present", at = @At("RETURN"))
    private void bctest$out(CallbackInfo ci) { ethan.bctest.PerfTests.presentNanos += System.nanoTime() - bctest$t0; }
}
