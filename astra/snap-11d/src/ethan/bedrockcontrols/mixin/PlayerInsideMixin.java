package ethan.bedrockcontrols.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * War phase 8C (SPEC-04B): a player walking inside a big tank moves without block collision (the ground under the tank,
 * a hill it climbs, would push him out of it); the tank's own floor, walls and furniture hold him instead
 * (client/InsideTank). Player.tick sets noPhysics = isSpectator() first thing; right after it, inside players get true.
 */
@Mixin(Player.class)
public abstract class PlayerInsideMixin {
    @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER, ordinal = 0))
    private void warmachines$inside(CallbackInfo ci) {
        Player p = (Player) (Object) this;
        if (!p.isPassenger() && ethan.warmachines.Inside.isInside(p)) p.noPhysics = true;
    }
}
