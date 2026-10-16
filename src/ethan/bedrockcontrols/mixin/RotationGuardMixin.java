package ethan.bedrockcontrols.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * War phase 11F: the guard behind "Invalid entity rotation: NaN, discarding." (192 lines in Ethan's 15 Oct play log).
 * A rotation that is not a finite number is ignored as the game does, but counted and, the first few times for each
 * caller, logged once with where it came from ({@link ethan.warmachines.RotationGuard}); one summary line a minute
 * instead of an error line per call.
 */
@Mixin(Entity.class)
public abstract class RotationGuardMixin {
    @Inject(method = "setYRot", at = @At("HEAD"), cancellable = true)
    private void warmachines$yaw(float v, CallbackInfo ci) {
        if (!Float.isFinite(v)) { ethan.warmachines.RotationGuard.bad((Entity) (Object) this, "yaw", v); ci.cancel(); }
    }

    @Inject(method = "setXRot", at = @At("HEAD"), cancellable = true)
    private void warmachines$pitch(float v, CallbackInfo ci) {
        if (!Float.isFinite(v)) { ethan.warmachines.RotationGuard.bad((Entity) (Object) this, "pitch", v); ci.cancel(); }
    }
}
