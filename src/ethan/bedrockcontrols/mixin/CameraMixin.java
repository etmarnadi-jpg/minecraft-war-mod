package ethan.bedrockcontrols.mixin;

import ethan.warmachines.client.JetView;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** War spec 03B: the jet pilot's eye over the nose, the high far chase camera, and the wide eased field of view (all in JetView). */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPosition(Vec3 pos);
    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void warmachines$jetCamera(float partial, CallbackInfo ci) {
        Camera c = (Camera) (Object) this;
        int r = JetView.align(c.entity(), c.yRot(), c.xRot(), partial);
        if (r >= 1) setPosition(JetView.outPos);
        if (r == 2) setRotation(JetView.outYaw, JetView.outPitch);
        if (r == 0) {
            // phase 11D: the rider's eye lifted over a door top, the helicopter's panel or the Humvee gun
            Vec3 p = ethan.warmachines.client.RiderView.align(c.entity(), c.position(), partial);
            if (p != null) setPosition(p);
        }
    }

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void warmachines$jetFov(float partial, CallbackInfoReturnable<Float> cir) {
        float v = cir.getReturnValueF();
        float f = ethan.warmachines.client.RiderView.fov(partial, JetView.fov(partial, v));
        if (f != v) cir.setReturnValue(f);
    }
}
