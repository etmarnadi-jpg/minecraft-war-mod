package ethan.bctest.mixin;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** War phase 12, test only: skip drawing entities for a few seconds to see what the slow view is made of (PerfTests.hide; 0 = draw everything as always). */
@Mixin(EntityRenderDispatcher.class)
public abstract class PerfCullMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void bctest$hide(E e, Frustum f, double x, double y, double z, float pt, CallbackInfoReturnable<Boolean> cir) {
        int h = ethan.bctest.PerfTests.hide;
        if (h == 0) return;
        if (e == net.minecraft.client.Minecraft.getInstance().player) return;
        if (h == 1 || "warmachines".equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace())) cir.setReturnValue(false);
    }
}
