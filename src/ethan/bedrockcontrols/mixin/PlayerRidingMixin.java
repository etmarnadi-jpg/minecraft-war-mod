package ethan.bedrockcontrols.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** War phase 7: Shift does not drop you out of a helicopter high in the air (only on the ground or within 4 blocks of it;
 *  Shift+Space up high is the parachute jump), and never off a parachute. */
@Mixin(Player.class)
public abstract class PlayerRidingMixin {
    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void warmachines$heliShift(CallbackInfoReturnable<Boolean> cir) {
        var v = ((Player) (Object) this).getVehicle();
        if (v instanceof ethan.warmachines.entity.Parachute
                || v instanceof ethan.warmachines.entity.Helicopter h && !h.lowOrLanded()) cir.setReturnValue(false);
    }
}
