package ethan.bedrockcontrols.mixin;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A player (or an AI pilot) flying the fighter jet is not drawn: the jet draws its own pilot (helmet, visor, oxygen mask, flight suit)
 *  in the cockpit instead, so no blocky body sticks out through the canopy. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void warmachines$hideJetPilot(E entity, Frustum frustum, double x, double y, double z, float partial,
                                                           CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof net.minecraft.world.entity.LivingEntity && entity.getVehicle() instanceof ethan.warmachines.entity.FighterJet)
            cir.setReturnValue(false);
    }
}
