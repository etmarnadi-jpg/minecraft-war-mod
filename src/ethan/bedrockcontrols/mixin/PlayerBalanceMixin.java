package ethan.bedrockcontrols.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Ethan, 16 Oct 2026 ("find the sweet spot"): the hits he takes from golems and the King, scaled (PlayerBalance). */
@Mixin(Player.class)
public abstract class PlayerBalanceMixin {
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float warmachines$balance(float amount, ServerLevel level, DamageSource src) {
        return ethan.warmachines.PlayerBalance.taken((Player) (Object) this, src, amount);
    }
}
